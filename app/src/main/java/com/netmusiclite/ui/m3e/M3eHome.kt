package com.netmusiclite.ui.m3e

import com.netmusiclite.ui.components.WatchLoading

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.sp
import com.netmusiclite.ui.theme.LocalClockFontScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavHostController
import androidx.wear.compose.foundation.requestFocusOnHierarchyActive
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnState
import androidx.wear.compose.material3.*
import coil.compose.AsyncImage
import com.netmusiclite.ui.components.WatchRefreshBox
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.SessionStore
import com.netmusiclite.data.Song
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.nav.SystemBackRouter
import com.netmusiclite.ui.nav.OverlayBackHandler
import com.netmusiclite.ui.nav.navigateWithMotion
import com.netmusiclite.ui.screens.home.rememberHomeAction
import com.netmusiclite.ui.components.PressStretchGroup
import com.netmusiclite.ui.components.pressStretch
import com.netmusiclite.ui.components.rotaryScrollableState
import com.netmusiclite.ui.components.nativeWearRotaryScrollable
import com.netmusiclite.ui.components.rotaryActivityFallback
import com.netmusiclite.ui.components.observeRotaryInput
import com.netmusiclite.ui.screens.ipod.IpodRoutes
import com.netmusiclite.ui.screens.ipod.ipodSourceForHomeRoute
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.roundToInt

private data class M3eHomeEntry(val title: String, val icon: ImageVector, val route: String)

 
@Composable
fun M3eHome(nav: NavHostController) {
    val epoch = SessionStore.epoch
    val loggedIn = epoch >= 0 && SessionStore.loggedIn
    var sidebarOpen by remember { mutableStateOf(false) }
    val reveal by animateFloatAsState(if (sidebarOpen) 1f else 0f,
        animationSpec = if (com.netmusiclite.data.AppearancePrefs.lowPerformanceMode) androidx.compose.animation.core.snap()
            else MaterialTheme.motionScheme.defaultSpatialSpec(), label = "homeSidebarReveal")
    
    //   derivedStateOf 只在“侧栏层是否可见”这个布尔真正翻转时通知组合，动画期间零重组；
    //   缩放/位移/透明度仍在各自的 graphicsLayer / draw 块里逐帧延迟读取，视觉不变。
    val sidebarLayerVisible by remember {
        derivedStateOf { sidebarOpen || reveal > .001f }
    }
    
    //   左侧缩小的主内容也从圆形裁切改成方形（圆角方框）。
    val roundScreen = com.netmusiclite.ui.components.isRoundScreen()
    val contentShape = if (roundScreen) CircleShape else RoundedCornerShape(24.dp)
    val context = LocalContext.current
    val onHomeBack by rememberUpdatedState {
        if (sidebarOpen) sidebarOpen = false
        else (context as? android.app.Activity)?.moveTaskToBack(true)
    }
    DisposableEffect(context) {
        SystemBackRouter.homeExit = {
            onHomeBack()
        }
        onDispose { SystemBackRouter.homeExit = null }
    }
    OverlayBackHandler(enabled = sidebarOpen) { sidebarOpen = false }
    androidx.activity.compose.BackHandler(enabled = sidebarOpen) { sidebarOpen = false }
    // 记录横向推荐栏目 LazyRow 的可见区域，避免横向滑动卡片时误触发侧栏或右滑退出
    val horizontalSwipeRegions = remember { mutableStateMapOf<String, androidx.compose.ui.geometry.Rect>() }
    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) {
        
        //   旧实现只要横向累计位移 >2px 就 consume() 每一个 move 事件 —— 而 consume 发生在
        //   **Initial pass**（早于子节点），TransformingLazyColumn 的 scrollable 在
        //   awaitDragOrCancellation 里看到 change.isConsumed 就直接判定手势取消，
        //   于是竖滑永远起不来（手指稍微带一点横向抖动就 >2px）。列表卡死根因即此。
        // 现在改为「先判向、后消费」：只有证明是横滑（|dx| > touchSlop 且 |dx| > |dy|）
        // 才开始 consume；竖滑一律放行给列表，手势结束也不会误触发侧边栏。
        
        //   主页右滑 = 退到后台（与经典主页一致，退出只在主页生效）；左滑打开侧栏。
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!sidebarOpen && horizontalSwipeRegions.values.any { it.contains(down.position) }) {
                return@awaitEachGesture
            }
            val openThreshold = 28.dp.toPx()
            val closeThreshold = 20.dp.toPx()
            val slop = viewConfiguration.touchSlop
            var dx = 0f
            var dy = 0f
            var horizontal: Boolean? = null
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                val delta = change.positionChange()
                dx += delta.x
                dy += delta.y
                if (horizontal == null && (kotlin.math.abs(dx) > slop || kotlin.math.abs(dy) > slop)) {
                    // 斜滑（两轴差距不足 1.5 倍）暂不判定，继续累积；判不出方向就什么都不做 ——
                    // 宁可放弃一次侧边栏，也不误吞一次竖滑
                    if (kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.5f) horizontal = true
                    else if (kotlin.math.abs(dy) > kotlin.math.abs(dx) * 1.5f) horizontal = false
                }
                if (horizontal == true) change.consume()
            }
            if (horizontal == true) {
                if (sidebarOpen) {
                    if (dx >= closeThreshold) sidebarOpen = false
                } else if (dx <= -openThreshold) {
                    sidebarOpen = true
                } else if (dx >= openThreshold) {
                    // 右滑退出（仅主页）：与经典主题 HomeScreen 的 exitAppOnBack 同义 ——
                    // 收不到系统返回的机型靠这一下退到后台；子页不参与（子页右滑仍是返回）
                    onHomeBack()
                }
            }
        }
    }) {
        val viewportWidth = maxWidth
        val viewportHeight = maxHeight
        
        //   页面底色从「会跟着抽屉缩放的内容层」里搬出来，常驻整屏 —— 侧栏展开时只有内容
        //   （卡片/列表）缩小左移，底色（纯黑 / 取色柔光 / 自定义壁纸）保持主页原样，
        //   侧栏五颗按钮看到的就是页面自己的底色，不再浮在一块异色面板上。
        com.netmusiclite.ui.components.AppBackground(route = Routes.HOME, prepareResources = false)
        Box(Modifier.fillMaxSize().graphicsLayer {
            
            //   与缩小后的主内容圆（0.62 屏径、左移 15%）相切重叠 ≈3dp。抽屉式收得更深：
            //   0.62 → 0.55、左移 15% → 20%，极端按钮与内容圆之间留出 ≈13dp 空隙
            //   （方表同理：内容方框右缘 17dp，侧栏竖列左缘 ≈67dp）。
            scaleX = 1f - reveal * .45f
            scaleY = 1f - reveal * .45f
            translationX = -size.width * .20f * reveal
            
            //   去掉旧版 +4% 屏高的下移，缩小的内容圆以水平中线为中心。
            translationY = 0f
            
            
            //   主内容层本身不透明、底下是纯黑窗口 ⇒ 把同样的压暗改成层内黑色蒙版
            //   （见 drawWithContent 末尾的 drawRect），像素等价但不再触发离屏层。
            shape = contentShape
            clip = reveal > .001f
        }.drawWithContent {
            drawContent()
            if (reveal > .001f) {
                val stroke = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx())
                val color = androidx.compose.ui.graphics.Color.White.copy(alpha = .3f * reveal)
                if (roundScreen) {
                    drawCircle(
                        color = color,
                        radius = size.minDimension / 2f - 1.dp.toPx(),
                        style = stroke,
                    )
                } else {
                    // 方表：与裁切形状一致的圆角方框
                    val inset = 1.dp.toPx()
                    drawRoundRect(
                        color = color,
                        topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                        size = androidx.compose.ui.geometry.Size(
                            size.width - inset * 2, size.height - inset * 2,
                        ),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(24.dp.toPx()),
                        style = stroke,
                    )
                }
                // 与旧图层 alpha 完全等价的压暗（黑底窗口下）：轮廓先画，再压暗整层
                drawRect(androidx.compose.ui.graphics.Color.Black, alpha = reveal * .32f)
            }
        }) {
            val recommendations = rememberHomeRecommendations(loggedIn)
            WatchRefreshBox(
                enabled = loggedIn && !sidebarOpen,
                onRefresh = {
                    PlayerEngine.refreshLikes()
                    recommendations.refresh()
                },
            ) {
                M3eHomeFeed(
                    nav = nav,
                    loggedIn = loggedIn,
                    recommendationState = recommendations,
                    interactive = !sidebarOpen,
                    viewportHeight = viewportHeight,
                    onHorizontalBoundsChanged = { key, bounds ->
                        if (bounds == null) horizontalSwipeRegions.remove(key)
                        else horizontalSwipeRegions[key] = bounds
                    },
                )
            }
        }
        if (sidebarLayerVisible) {
            Box(Modifier.fillMaxSize().graphicsLayer {
                alpha = reveal.coerceIn(0f, 1f)
                translationX = size.width * .2f * (1f - reveal)
            }) {
                M3eHomeSidebar(
                    nav, loggedIn, viewportWidth, viewportHeight,
                    vertical = !roundScreen,
                ) { sidebarOpen = false }
            }
        }
    }
}

@Composable
internal fun M3eHomeFeed(
    nav: NavHostController,
    loggedIn: Boolean,
    interactive: Boolean,
    viewportHeight: Dp,
    // Kept only so existing diagnostic callers compile; production scroll uses the grid state.
    @Suppress("UNUSED_PARAMETER") state: TransformingLazyColumnState? = null,
    recommendationState: HomeRecommendations = rememberHomeRecommendations(loggedIn),
    gridState: LazyStaggeredGridState = rememberLazyStaggeredGridState(),
    onHorizontalBoundsChanged: (key: String, bounds: androidx.compose.ui.geometry.Rect?) -> Unit = { _, _ -> },
) {
    val spec = rememberReadableTransformationSpec()
    val capsuleSpec = rememberHomeCapsuleSpec()
    val scrollInfo = rememberHomeGridScrollInfo(gridState)
    
    //   该页面滑动时不再有震动」）：
    //   上一版把「卡片冒头震动」挂在可见区尾部的变化上 —— 手指滑动、惯性滑行、表冠转动
    //   全都会震。现在**只保留表冠来源**：
    //   · 表冠输入进管道时记一个时间戳（onUserInput 回调，见下方 rotaryScrollableState）；
    //   · 只有「距上次表冠输入 < CROWN_HAPTIC_WINDOW_MS」时，卡片冒头才震；
    //   · 手指滑动（以及它带出的惯性）跟这个时间戳无关 ⇒ 完全不震。
    //   同时把管道自带的「每格一记」关掉（haptic = false），否则表冠转动会双震。
    //   震动力度仍是表冠那一档（AppHaptics.cardReveal），符合"震动强度不变"。
    val crownAtMs = remember { longArrayOf(0L) }
    LaunchedEffect(gridState) {
        
        //   旧判据只认「可见尾部 index 变大」，那只覆盖"向下滚 = 新卡从下方露出来"；
        //   反向转表冠时列表是往回滚，尾部 index 不变或变小 ⇒ 永远不震（用户体感：
        //   正转有震动、反转完全没反应）。
        //   改成**双向冒头判定**：
        //     · 向下滚（正转表冠）→ 尾部 index 变大（新卡从下方露出）；
        //     · 向上滚（反转表冠）→ 首部 index 变小（新卡从上方露出）。
        //   两者任一成立、且这次滚动处于表冠输入窗口内 → 震一记；手指滑动仍不震。
        var lastBottom = gridState.layoutInfo.visibleItemsInfo.maxOfOrNull { it.index } ?: -1
        var lastTop = gridState.layoutInfo.visibleItemsInfo.minOfOrNull { it.index } ?: -1
        snapshotFlow {
            val info = gridState.layoutInfo.visibleItemsInfo
            (info.maxOfOrNull { it.index } ?: -1) to (info.minOfOrNull { it.index } ?: -1)
        }.collect { (bottom, top) ->
            val fromCrown = android.os.SystemClock.uptimeMillis() - crownAtMs[0] <
                CROWN_HAPTIC_WINDOW_MS
            val revealed = bottom > lastBottom || top < lastTop
            if (revealed && fromCrown) {
                if (!com.netmusiclite.ui.components.AppHaptics.isXiaomi) {
                    com.netmusiclite.ui.components.AppHaptics.cardReveal()
                }
            }
            lastBottom = bottom
            lastTop = top
        }
    }
    
    //   谷歌/三星 → Wear 原生 rotaryScrollable；其他设备（OPPO/华为等）→ 默认主题平滑管道。
    val nativeRotary = com.netmusiclite.data.DeviceCompat.useNativeWearRotary
    val recommendationTextInset = with(LocalDensity.current) { 5f.toDp() }
    val gridInset = (com.netmusiclite.ui.components.screenWidthUiDp() - 25.dp) * ((1f - cardScale) / 2f)
    val openEntry = rememberHomeAction(nav, loggedIn)
    val entries = remember(loggedIn) {
        if (loggedIn) listOf(
            M3eHomeEntry("播放列表", Icons.Rounded.QueueMusic, Routes.QUEUE),
            M3eHomeEntry("我喜欢", Icons.Rounded.Favorite, Routes.LIKED_SONGS),
            M3eHomeEntry("我的歌单", Icons.Rounded.LibraryMusic, Routes.MY_PLAYLISTS),
            M3eHomeEntry("每日推荐", Icons.Rounded.Today, Routes.DAILY_RECOMMEND),
            M3eHomeEntry("听歌排行", Icons.Rounded.BarChart, Routes.RECORD),
            M3eHomeEntry("最近播放", Icons.Rounded.History, Routes.PLAY_HISTORY),
            M3eHomeEntry("私人漫游", Icons.Rounded.Explore, Routes.PRIVATE_ROAM),
        ) else listOf(
            M3eHomeEntry("听本地音乐", Icons.Rounded.MusicNote, Routes.LOCAL_MUSIC),
            M3eHomeEntry("听歌排行", Icons.Rounded.BarChart, Routes.RECORD),
            M3eHomeEntry("最近播放", Icons.Rounded.History, Routes.PLAY_HISTORY),
        )
    }
    var recommendations by recommendationState
    val topics = remember { listOf("华语经典", "流行新歌", "轻音乐", "粤语金曲", "民谣", "摇滚", "电子音乐", "国风") }
    var retryGeneration by remember(loggedIn) { mutableIntStateOf(0) }
    var loading by remember(loggedIn) { mutableStateOf(false) }
    var manualRetryAvailable by remember(loggedIn) { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val homeSections = recommendationState.sections
    LaunchedEffect(recommendationState) {
        recommendationState.loadSections()
    }
    val tailVisible by remember(gridState) {
        derivedStateOf {
            val layout = gridState.layoutInfo
            layout.visibleItemsInfo.any {
                it.key == "recommendation_tail" && it.offset.y < layout.viewportEndOffset &&
                    it.offset.y + it.size.height > layout.viewportStartOffset
            }
        }
    }
    LaunchedEffect(loggedIn, recommendationState, interactive, tailVisible, recommendations.size, retryGeneration, lifecycle) {
        if (!loggedIn || !interactive || !tailVisible) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // An old blocking IO call may finish cancellation late. Keep the next load serial.
            recommendationState.songMutex.withLock {
                retryRecommendationsUntilProgress(
                    fetch = {
                        var fresh = com.netmusiclite.data.SongRepository.recommendations(recommendations)
                        fun unseen(songs: List<Song>) = com.netmusiclite.data.SongRepository.freshSongs(recommendations, songs)
                        Unit
                        if (fresh.isNotEmpty()) recommendations = recommendations + fresh
                        fresh.isNotEmpty()
                    },
                    onLoading = { loading = it },
                    onManualRetryAvailable = { manualRetryAvailable = it },
                )
            }
        }
    }
    // The grid starts item 0 after this padding. Native saveable per-lane positions restore
    // both waterfall columns when returning, alongside the saved recommendation pages.
    val searchTopPadding = ((viewportHeight - 45.dp) / 2f).coerceAtLeast(0.dp)
    ScreenScaffold(scrollInfoProvider = scrollInfo, contentPadding = PaddingValues(
        top = searchTopPadding,
        bottom = ScreenScaffoldDefaults.contentPadding.calculateBottomPadding(),
    ),
        
        //   这个「自定义 ScrollInfoProvider」重载的 scrollIndicator 默认是 null（Wear M3 没有
        
        //   弧形指示条（见 HomeScrollIndicator.kt）：圆屏沿右缘画弧、不会被表盘弧度裁切；
        //   只占最右 ~7.5dp，卡片 end 内边距 16dp ⇒ 不和卡片重叠。
        scrollIndicator = { M3eHomeScrollIndicator(gridState) },
    ) { padding ->
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(2),
            state = gridState,
            modifier = Modifier.fillMaxSize().testTag("m3e_home_list").then(
                when {
                    !interactive -> Modifier
                    // 非小米（API >= 26）：cnwearoverlay 接管的 Wear 原生 rotaryScrollable + 自研惯性兜底
                    nativeRotary -> {
                        Modifier
                            .observeRotaryInput {
                                crownAtMs[0] = android.os.SystemClock.uptimeMillis()
                            }
                            .nativeWearRotaryScrollable(gridState, hapticFeedback = false)
                            .rotaryActivityFallback(
                                gridState,
                                onUserInput = { crownAtMs[0] = android.os.SystemClock.uptimeMillis() },
                                haptic = false,
                            )
                    }
                    // 小米 / API < 26：复用默认主题的平滑管道**真正驱动**瀑布流滚动
                    //（前馈+位置伺服+惯性滑行+AppHaptics 刻度+方向开关+华为 RotaryFallback 兜底）。
                    // 主页的弧形滚动进度条/Material 形变读的都是同一个 gridState 的真实进度，
                    
                    else -> Modifier.requestFocusOnHierarchyActive()
                        .rotaryScrollableState(
                            gridState,
                            // 每次表冠输入都记时间戳：冒头震动据此判断"这次滚动是不是表冠引起的"
                            onUserInput = { crownAtMs[0] = android.os.SystemClock.uptimeMillis() },
                            // 关掉管道自带的逐格震动（改由页面按表冠输入的卡片冒头震，避免双震）
                            haptic = com.netmusiclite.ui.components.AppHaptics.isXiaomi,
                        )
                },
            ),
            contentPadding = PaddingValues(start = 9.dp + gridInset, end = 16.dp + gridInset,
                top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()),
            horizontalArrangement = Arrangement.spacedBy(3.dp * gapScale),
            
            verticalItemSpacing = 4.dp * gapScale,
            userScrollEnabled = interactive,
        ) {
            item(key = "search_play", span = StaggeredGridItemSpan.FullLine) {
                // Balance the asymmetric card insets so the search baseline stays screen-centered.
                Box(Modifier.fillMaxWidth().offset(x = 3.5.dp),
                    contentAlignment = Alignment.Center) {
                PressStretchGroup {
                ButtonGroup(
                    modifier = Modifier.width(141.dp).testTag("m3e_home_search_row"),
                    contentPadding = PaddingValues(0.dp),
                    spacing = 6.dp,
                    
                    //  （按下会挤动另一颗键），按压联动由 PressStretchGroup 的缩放承担。
                    expansionWidth = 0.dp,
                ) {
                    val searchInteraction = remember { MutableInteractionSource() }
                    val playerInteraction = remember { MutableInteractionSource() }
                    Button(
                        onClick = { nav.navigateWithMotion(if (loggedIn) Routes.SEARCH else Routes.LOCAL_MUSIC) },
                        enabled = interactive,
                        modifier = Modifier.weight(2f).pressStretch(interactionSource = searchInteraction).height(45.dp),
                        interactionSource = searchInteraction,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Search, "搜索", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(5.dp))
                            Text(if (loggedIn) "搜索" else "本地", maxLines = 1, textAlign = TextAlign.Center)
                        }
                    }
                    FilledIconButton(
                        onClick = { nav.navigateWithMotion(Routes.PLAYER) },
                        enabled = interactive,
                        modifier = Modifier.weight(1f).pressStretch(interactionSource = playerInteraction).height(45.dp),
                        interactionSource = playerInteraction,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.primary,
                        ),
                    ) { Icon(Icons.Rounded.GraphicEq, "正在播放") }
                }
                }
                }
            }
            entries.forEach { entry ->
                item(key = entry.route, span = StaggeredGridItemSpan.FullLine) {
                    val transformation = rememberHomeGridTransformation(gridState, entry.route, capsuleSpec)
                    
                    //   ①「长按主题卡片进入随机选择页面的时长改成 0.8 秒」；
                    //   ② 修 bug「在带长按的卡片上按住并上下滑动列表，会直接进入抽取歌曲界面」。
                    val ipodSource = ipodSourceForHomeRoute(entry.route)
                    // 用「触发时刻」而不是残留布尔记录长按：长按跳转后，本次手势松手时 Button 仍会
                    // 补发一次 onClick —— 只要还有触发时刻就吞掉；下一次按下（awaitFirstDown）
                    // 会清零，所以从抽取页回到主页后的第一次点击不会被误吞。
                    var longPressFiredAt by remember { mutableStateOf(0L) }
                    val subtitle = when (entry.route) {
                        Routes.QUEUE -> "${PlayerEngine.queue.size} 首歌曲"
                        Routes.LIKED_SONGS -> PlayerEngine.likedIds.takeIf { it.isNotEmpty() }?.let { "${it.size} 首歌曲" }
                        else -> null
                    }
                    M3ePressSurface(
                        Modifier.fillMaxWidth().animateItem().then(
                            if (ipodSource != null && interactive) Modifier.pointerInput(ipodSource) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                    longPressFiredAt = 0L
                                    val slop = viewConfiguration.touchSlop
                                    // true = 松手/滑动 → 取消；null = 800ms 超时 → 长按成立
                                    val cancelled = withTimeoutOrNull(800L) {
                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Final)
                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                            if (!change.pressed) break
                                            val dx = change.position.x - down.position.x
                                            val dy = change.position.y - down.position.y
                                            if (dx * dx + dy * dy > slop * slop) break
                                        }
                                        true
                                    }
                                    if (cancelled == null) {
                                        longPressFiredAt = android.os.SystemClock.uptimeMillis()
                                        nav.navigateWithMotion(IpodRoutes.of(ipodSource))
                                    }
                                }
                            } else Modifier,
                        ),
                        enabled = interactive,
                    ) {
                        ScaledHomeCard {
                            M3eHomeCapsule(
                                entry = entry,
                                subtitle = subtitle,
                                enabled = interactive,
                                transformation = transformation,
                                onClick = {
                                    // 长按已触发 → 本次手势松手补发的 onClick 吞掉（旗标由下一次按下清零）
                                    if (longPressFiredAt == 0L) openEntry(entry.route)
                                },
                            )
                        }
                    }
                }
                // 保持原有从上到下顺序：「本地音乐」胶囊紧跟在「每日推荐」下方，复用同一套传送带动画。
                if (entry.route == Routes.DAILY_RECOMMEND && loggedIn) {
                    item(key = M3E_LOCAL_CARD_KEY, span = StaggeredGridItemSpan.FullLine) {
                        val localEntry = remember { M3eHomeEntry("本地音乐", Icons.Rounded.MusicNote, Routes.LOCAL_MUSIC) }
                        val transformation = rememberHomeGridTransformation(gridState, M3E_LOCAL_CARD_KEY, capsuleSpec)
                        M3ePressSurface(Modifier.fillMaxWidth().animateItem(), enabled = interactive) {
                            ScaledHomeCard {
                                M3eHomeCapsule(
                                    entry = localEntry,
                                    subtitle = null,
                                    enabled = interactive,
                                    transformation = transformation,
                                    onClick = { nav.navigateWithMotion(localEntry.route) },
                                )
                            }
                        }
                    }
                }
            }
            if (loggedIn) {
                // 横向方形推荐栏目（位于胶囊入口下方、推荐歌曲瀑布流上方）
                homeSections.forEach { section ->
                    item(
                        key = "home_section_${section.blockCode}",
                        span = StaggeredGridItemSpan.FullLine,
                    ) {
                        val transformation = rememberHomeGridTransformation(
                            gridState,
                            "home_section_${section.blockCode}",
                            spec,
                        )
                        M3eHomeSectionRow(
                            section = section,
                            interactive = interactive,
                            transformation = transformation,
                            onHorizontalBoundsChanged = onHorizontalBoundsChanged,
                            onPlaylistClick = { item ->
                                nav.navigateWithMotion(Routes.playlistDetail(item.id))
                            },
                            onSongClick = { songs, index ->
                                // 歌曲点击直接播放，不进入播放页
                                PlayerEngine.playQueue(songs, index)
                            },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
                items(recommendations, key = { "recommended_${it.id}" }, contentType = { "recommendation" }) { song ->
                    val transformation = rememberHomeGridTransformation(gridState, "recommended_${song.id}", spec)
                    M3ePressSurface(Modifier.fillMaxWidth().animateItem(), enabled = interactive) {
                    Card(
                        onClick = {
                            PlayerEngine.playQueue(recommendations, recommendations.indexOf(song))
                            nav.navigateWithMotion(Routes.PLAYER)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = interactive,
                        colors = CardDefaults.cardColors(
                            containerColor = homeCardSurface(),
                        ),
                        contentPadding = PaddingValues(8.dp),
                        transformation = transformation,
                    ) {
                        AsyncImage(song.coverUrl, null, Modifier.fillMaxWidth().aspectRatio(1f)
                            .clip(MaterialTheme.shapes.medium), contentScale = ContentScale.Crop)
                        Spacer(Modifier.height(5.dp))
                        val titleDensity = LocalDensity.current
                        CompositionLocalProvider(LocalDensity provides Density(titleDensity.density, LocalClockFontScale.current)) {
                            Text(song.title, modifier = Modifier.fillMaxWidth().padding(start = recommendationTextInset),
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp, lineHeight = 12.sp,
                                maxLines = Int.MAX_VALUE, softWrap = true, overflow = TextOverflow.Clip)
                        }
                        Text(song.artist, modifier = Modifier.padding(start = recommendationTextInset),
                            style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    }
                }
                item(key = "recommendation_tail", span = StaggeredGridItemSpan.FullLine) {
                    Box(
                        Modifier.fillMaxWidth().height(52.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (manualRetryAvailable) {
                            Button(
                                onClick = { retryGeneration += 1 },
                                enabled = interactive && !loading,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp)
                                    .pressStretch(enabled = interactive && !loading),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                            ) {
                                if (loading) WatchLoading(size = 24.dp) else Text(
                                    "重试加载推荐",
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                )
                            }
                        } else {
                            WatchLoading(size = 24.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun M3eHomeSidebar(nav: NavHostController, loggedIn: Boolean,
    viewportWidth: androidx.compose.ui.unit.Dp, viewportHeight: androidx.compose.ui.unit.Dp,
    vertical: Boolean, onClose: () -> Unit) {
    val entries = remember(loggedIn) {
        val base = if (loggedIn) listOf(
            M3eHomeEntry("播放列表", Icons.Rounded.QueueMusic, Routes.QUEUE),
            M3eHomeEntry("好友私信", Icons.Rounded.Forum, Routes.MESSAGES),
            M3eHomeEntry("一起听", Icons.Rounded.Headphones, Routes.LISTEN_TOGETHER),
            M3eHomeEntry("设置", Icons.Rounded.Settings, Routes.SETTINGS),
        ) else listOf(
            M3eHomeEntry("播放列表", Icons.Rounded.QueueMusic, Routes.QUEUE),
            M3eHomeEntry("本地音乐", Icons.Rounded.MusicNote, Routes.LOCAL_MUSIC),
            M3eHomeEntry("最近播放", Icons.Rounded.History, Routes.PLAY_HISTORY),
            M3eHomeEntry("设置", Icons.Rounded.Settings, Routes.SETTINGS),
        )
        
        //   插在 4 项的正中间 = 第 3 项，配合下面的 etc. 均匀步进，5 颗按钮关于水平轴对称。
        
        //   主页搜索行那颗「正在播放」用的是 GraphicEq + FilledIconButton
        //   （surfaceContainerHigh 底 / primary 图标），侧栏这颗改成同款，不再用 PlayArrow。
        base.toMutableList().apply {
            add(2, M3eHomeEntry("播放页", Icons.Rounded.GraphicEq, Routes.PLAYER))
        }
    }
    val density = LocalDensity.current
    
    //  · 圆表：38→46dp / 图标 20→24dp；排布由「竖直等步进」改为**等角弧线** ——
    //    旧排法外侧相邻两卡的实际弦长被拉到 ≈65dp、中间只有 ≈43dp，看起来上疏下密；
    //  · 方表：右侧竖直一列，等距；一屏要放 5 颗，卡片按格高收缩（233dp 屏 ≈41dp）。
    val compact = entries.size >= 5
    val arcCardSize = if (compact) 46.dp else 48.dp
    val arcIconSize = if (compact) 24.dp else 26.dp
    val columnSlot = (viewportHeight - 12.dp) / entries.size
    val columnCardSize = minOf(46.dp, columnSlot - 3.dp).coerceAtLeast(28.dp)
    val cardSize = if (vertical) columnCardSize else arcCardSize
    val iconSize = if (vertical) columnCardSize * 0.52f else arcIconSize
    // 圆表弧线：半径留出「卡片半径 + 边距」；步进角由「相邻圆心弦长 = 卡片直径 + 5dp
    // 视觉间隙」反解，上限 36°（两端各 72°）保证最外一颗的外角仍在圆屏内。
    val radiusPx = with(density) {
        (minOf(viewportWidth, viewportHeight).toPx() / 2f - 34.dp.toPx()).coerceAtLeast(1f)
    }
    val halfChordPx = with(density) { (arcCardSize.toPx() + 5.dp.toPx()) / 2f }
    val stepAngle = minOf(
        2f * asin((halfChordPx / radiusPx).coerceIn(0f, 1f)),
        (72.0 * kotlin.math.PI / 180.0 / 2.0).toFloat(),
    )
    // 方表竖列：贴右缘（留 8dp 边距），与缩小后的方形主内容（右缘 ≈17dp）至少隔 50dp。
    val columnXPx = with(density) { (viewportWidth / 2f - cardSize / 2f - 8.dp).toPx() }
    val centerIndex = (entries.size - 1) / 2f
    // NO-NATIVE: Wear has no arc-positioned drawer. Native Cards use symmetric fixed positions
    // around the horizontal screen axis; no scrolling transformation shifts the endpoints.
    Box(Modifier.fillMaxSize()) {
        entries.forEachIndexed { index, entry ->
            val xPx: Float
            val yPx: Float
            if (vertical) {
                xPx = columnXPx
                yPx = with(density) { (columnSlot * (index - centerIndex)).toPx() }
            } else {
                val angle = (index - centerIndex) * stepAngle
                xPx = radiusPx * cos(angle)
                yPx = radiusPx * sin(angle)
            }
            Box(Modifier.align(Alignment.Center).offset {
                IntOffset(xPx.roundToInt(), yPx.roundToInt())
            }.size(cardSize)) {
                
                //   与主页搜索行的「正在播放」完全同款 —— FilledIconButton +
                //   surfaceContainerHigh 底 / primary 图标（GraphicEq）。
                //   只换组件与配色，格位/尺寸/弧线排布不动，5 颗按钮的几何完全保持。
                if (entry.route == Routes.PLAYER) {
                    FilledIconButton(
                        onClick = { onClose(); nav.navigateWithMotion(entry.route) },
                        modifier = Modifier.fillMaxSize().pressStretch(),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.primary,
                        ),
                    ) {
                        Icon(entry.icon, entry.title, Modifier.size(iconSize))
                    }
                } else {
                    Card(
                        onClick = { onClose(); nav.navigateWithMotion(entry.route) },
                        modifier = Modifier.fillMaxSize().pressStretch(),
                        shape = IconButtonDefaults.shape,
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(entry.icon, entry.title, Modifier.size(iconSize))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun M3eHomeCapsule(
    entry: M3eHomeEntry,
    subtitle: String?,
    enabled: Boolean,
    transformation: SurfaceTransformation?,
    onClick: () -> Unit,
) {
    val container = MaterialTheme.colorScheme.surfaceContainerHigh
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth()
            .layout { measurable, constraints ->
                // 按单行或双行胶囊的自然高度增加 5%，让按钮和网格共享同一占位。
                val naturalHeight = measurable.minIntrinsicHeight(constraints.maxWidth)
                val height = constraints.constrainHeight((naturalHeight * 1.05f).roundToInt())
                val button = measurable.measure(constraints.copy(minHeight = height))
                layout(button.width, button.height) { button.placeRelative(0, 0) }
            }
            .heightIn(min = 54.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = container.m3eSongSurface(.05f),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        transformation = transformation,
        icon = {
            Icon(
                imageVector = entry.icon,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        label = {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        secondaryLabel = subtitle?.let {
            {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
    )
}

private const val CROWN_HAPTIC_WINDOW_MS = 1200L

private const val cardScale = 1.0032f
private const val gapScale = 0.8f

// 局部密度同步缩放卡片测量、内距、图标与字体，外层网格单独控制间距。
@Composable
internal fun ScaledHomeCard(content: @Composable () -> Unit) {
    val base = LocalDensity.current
    val scaled = remember(base) { Density(base.density * cardScale, base.fontScale) }
    CompositionLocalProvider(LocalDensity provides scaled, content = content)
}
