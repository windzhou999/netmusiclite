package com.netmusiclite.ui.nav

import android.os.Build
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalGraphicsContext
import com.netmusiclite.data.AppearancePrefs
import com.netmusiclite.data.CrashLogger
import com.netmusiclite.data.M3eBackgroundStyle
import com.netmusiclite.ui.m3e.m3eSwipeBackFallback
import androidx.wear.compose.foundation.LocalSwipeToDismissBackgroundScrimColor
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable as classicComposable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.WearNavigator
import androidx.wear.compose.navigation.composable as wearComposable

 
@Composable
internal fun rememberThemeNavController(material: Boolean): NavHostController {
    val previous = remember { arrayOfNulls<NavHostController>(1) }
    return key(material) {
        val snapshot = remember { previous[0]?.saveState() }
        val wearNavigator = remember { WearNavigator() }
        val controller = rememberNavController(wearNavigator)
        remember(controller) {
            snapshot?.let(controller::restoreState)
            previous[0] = controller
        }
        controller
    }
}

 
@Composable
internal fun ThemeNavHost(
    navController: NavHostController,
    startDestination: String,
    material: Boolean,
    modifier: Modifier = Modifier,
    enterTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition,
    exitTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition,
    popEnterTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition,
    popExitTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition,
    builder: NavGraphBuilder.() -> Unit,
) {
    var initialStackCreated by rememberSaveable { mutableStateOf(false) }
    // 双主题统一不变式：冷启动或清栈直达播放页时，底层必须先垫一层真实的 HOME。
    val effectiveStart = if (startDestination == Routes.PLAYER) Routes.HOME else startDestination
    if (material) {
        val entry by navController.currentBackStackEntryAsState()
        remember(entry?.id) {
            CrashLogger.step("m3e host dest=${entry?.destination?.route} bg=${AppearancePrefs.m3eBackgroundStyle}")
        }
        val start = effectiveStart
        
        //   这次右滑到底该由原生 dismiss 处理、还是由应用内兜底 pop（两者只能有一个动作，
        //   否则会一次退两层）。host 内部持有的 state 是 internal 的，所以这里自己建一份
        //   foundation state 再交给 host —— 行为与 host 内部 remember 完全等价。
        val swipeBoxState = androidx.wear.compose.foundation.rememberSwipeToDismissBoxState()
        val swipeHostState =
            androidx.wear.compose.navigation.rememberSwipeDismissableNavHostState(
                swipeToDismissBoxState = swipeBoxState,
            )

        val squareExitChamfer = !com.netmusiclite.ui.components.isRoundScreen() &&
            !swipeBoxState.offset.isNaN() && swipeBoxState.offset > 0.5f
        CompositionLocalProvider(
            LocalSwipeToDismissBackgroundScrimColor provides Color.Transparent,
            LocalSquareExitChamfer provides squareExitChamfer,
        ) {
        RetainedExitFade(entry?.id, navController.previousBackStackEntry?.id,
            AppearancePrefs.m3eBackgroundStyle != M3eBackgroundStyle.BLACK,
            slide = entry?.destination?.route in setOf(Routes.SEARCH, Routes.SEARCH_Q, Routes.SONG_BAIKE, Routes.ABOUT),
        ) {
        
        //   原先作为 host 的 modifier 传入，实际落在背景层；播放页底部按钮/控件覆盖的区域
        //   连 down 都进不了兜底的命中路径（x=15 空白边缘能收到，x=70 按钮上收不到）。
        //   包一层 fillMaxSize 的 Box，pointerInput 才是真正祖先，任意起手位置都能先观察。
        Box(
            modifier
                .fillMaxSize()
                .m3eSwipeBackFallback(navController, swipeBoxState),
        ) {
        SwipeDismissableNavHost(
            navController = navController,
            startDestination = start,
            // 三星类机型：Initial-pass 被动观测右滑，只有「原生 swipeable 没接手」时才 pop。
            
            //   userSwipeEnabled 整个关掉，等于把右滑返回**全部**推给平台 back —— 而
            //   Wear 1.5.6 在 API > 35 早就不再有应用内 swipeable，右滑 = 系统经典 back：
            //   系统先判定/播完自己的过渡，松手才派发 onBackPressed，应用到这时才 pop，
            //   中间那一段就是「顿一秒」。现在恢复原生 swipe（API > 35 = 平台预测返回，
            //   API ≤ 35 = 应用内 swipeable），两者都是跟手的；兜底只处理「列表把横向拖动
            //   吃掉、原生一点都没动」的场景。配套的 manifest 预测返回开关见 AndroidManifest。
            modifier = Modifier.fillMaxSize(),
            userSwipeEnabled = entry?.destination?.route != Routes.HOME,
            state = swipeHostState,
            builder = builder,
        )
        }
        }
        }
        EnsureHomeUnderPlayer(
            navController = navController,
            startDestination = startDestination,
            entry = entry,
            initialStackCreated = initialStackCreated,
            onInitialCreated = { initialStackCreated = true },
            instant = false,
        )
    } else {
        val entry by navController.currentBackStackEntryAsState()
        EnsureHomeUnderPlayer(
            navController = navController,
            startDestination = startDestination,
            entry = entry,
            initialStackCreated = initialStackCreated,
            onInitialCreated = { initialStackCreated = true },
            instant = true,
        )
        val backStack by navController.currentBackStack.collectAsState()
        val graphicsContext = LocalGraphicsContext.current
        val layerCache = remember { mutableMapOf<String, GraphicsLayer>() }
        var revealForEntryId by remember { mutableStateOf<String?>(null) }
        // pop 后目标页首帧可能晚于转场，用缓存层（或拖动预览）垫在 NavHost 下方。
        var underlayEntryId by remember { mutableStateOf<String?>(null) }
        val underlayReady = remember { booleanArrayOf(false) }
        var lastStackSize by remember { androidx.compose.runtime.mutableIntStateOf(-1) }
        
        //   预览已经把这一页完整露出来了，入场再叠一层自己的旧快照 + live 就是两份画面。
        var popTargetId by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(popTargetId) {
            val id = popTargetId ?: return@LaunchedEffect
            kotlinx.coroutines.delay(600L) // 转场 400ms，留余量
            if (popTargetId == id) popTargetId = null
        }
        
        //   pop 提交后 navController.previousBackStackEntry 会立刻变成「主页的父」，
        //   若直接读它，退场页还在滑出的那 400ms 里下层就空了（用户看到的
        //   「滑到一半露一片白，然后突然切」）。固定引用后，滑出全程垫的都是同一页。
        var revealedPrev by remember { mutableStateOf<androidx.navigation.NavBackStackEntry?>(null) }
        // 清理已出栈的 GraphicsLayer，避免手表内存堆积
        LaunchedEffect(backStack) {
            val activeIds = backStack.mapTo(HashSet(backStack.size)) { it.id }
            val it = layerCache.entries.iterator()
            while (it.hasNext()) {
                val e = it.next()
                if (e.key !in activeIds) {
                    runCatching { graphicsContext.releaseGraphicsLayer(e.value) }
                    it.remove()
                }
            }
            // 若当前栈顶已变化（pop 生效），自动撤掉快照露出，交给 NavHost 的 popEnterTransition
            if (revealForEntryId != null && entry?.id != revealForEntryId) {
                revealForEntryId = null
            }
            // 目标页被其它导航替换时，垫图不能继续引用已释放的图层。
            val currentUnderlayId = underlayEntryId
            if (currentUnderlayId != null && currentUnderlayId !in activeIds) {
                underlayEntryId = null
                underlayReady[0] = false
            }
            // 栈变短说明发生 pop；新栈顶要么有缓存图层可垫，要么正被拖动预览顶着 ——
            // 两种情况都要让它先别画（underlayActive），等它报「首帧可画」再交接。
            val newTopId = backStack.lastOrNull()?.id
            val newTopLayer = newTopId?.let { layerCache[it] }
            val layerUsable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                newTopLayer != null && newTopLayer.size.width > 0 && newTopLayer.size.height > 0
            if (lastStackSize >= 0 && backStack.size < lastStackSize && newTopId != null &&
                (layerUsable || revealedPrev != null)
            ) {
                underlayReady[0] = false
                underlayEntryId = newTopId
                popTargetId = if (revealedPrev != null) newTopId else null
            }
            if (revealForEntryId == null && underlayEntryId == null) revealedPrev = null
            lastStackSize = backStack.size
        }
        // 垫图撤除：目标页首次可绘制，或超时兜底
        LaunchedEffect(underlayEntryId) {
            val id = underlayEntryId ?: return@LaunchedEffect
            kotlinx.coroutines.withTimeoutOrNull(900L) {
                while (!underlayReady[0]) {
                    androidx.compose.runtime.withFrameNanos { }
                }
            }
            if (underlayEntryId == id) {
                underlayEntryId = null
                underlayReady[0] = false
                
                if (revealedPrev?.id == id) revealedPrev = null
            }
        }
        androidx.compose.runtime.DisposableEffect(Unit) {
            onDispose {
                layerCache.values.forEach { layer ->
                    runCatching { graphicsContext.releaseGraphicsLayer(layer) }
                }
                layerCache.clear()
            }
        }

        val currentEntryId = entry?.id
        val onSwipeReveal: (Boolean) -> Unit = remember(currentEntryId) {
            reveal@{ active ->
                // 快甩可能在首帧前已出栈。退场页不能再按新栈读取上一页。
                if (currentEntryId == null || navController.currentBackStackEntry?.id != currentEntryId) return@reveal
                if (active) {
                    if (revealForEntryId != currentEntryId) {
                        revealedPrev = navController.previousBackStackEntry
                    }
                    revealForEntryId = currentEntryId
                } else if (revealForEntryId == currentEntryId) {
                    revealForEntryId = null
                    if (underlayEntryId == null) revealedPrev = null
                }
            }
        }
        val underlayLayer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && revealedPrev == null) {
            underlayEntryId?.let { layerCache[it] }
        } else null
        // pop 的首帧早于 LaunchedEffect(backStack)，预览仍在时只让它绘制。
        val underlayIdNow = revealedPrev?.id ?: underlayEntryId
        val activeIdsNow = remember(backStack) { backStack.mapTo(HashSet(backStack.size)) { it.id } }
        val topIsSwipeNow = entry?.let { TransitionCoordinator.read(it).kind.isSwipe } == true

        CompositionLocalProvider(
            com.netmusiclite.ui.components.LocalClassicSwipeReveal provides onSwipeReveal,
            LocalClassicLayerRecorder provides { id, layer ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    layerCache[id] = layer
                }
            },
            LocalClassicLayerProvider provides { id -> layerCache[id] },
            LocalClassicTopEntryId provides currentEntryId,
            LocalClassicActiveEntryIds provides activeIdsNow,
            LocalClassicTopIsSwipe provides topIsSwipeNow,
            LocalClassicSwipeRevealing provides (revealForEntryId != null),
            LocalClassicPrevMounted provides (revealedPrev != null),
            LocalClassicPopTargetId provides popTargetId,
            LocalClassicUnderlayId provides underlayIdNow,
            LocalClassicUnderlayReady provides { id ->
                if (underlayEntryId == id) underlayReady[0] = true
            },
        ) {
            Box(modifier.fillMaxSize()) {
                if (underlayLayer != null) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .drawWithContent { drawLayer(underlayLayer) },
                    )
                }
                
                

                val prev = revealedPrev
                if (prev != null) {
                    val prevContent = prev.destination?.route?.let { ClassicRouteContent.map[it] }
                    if (prevContent != null) {
                        val stateHolder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
                        Box(
                            Modifier
                                .fillMaxSize()
                                // 露出的区域不接受点击：手势归上层当前页，预览层只负责显示
                                .pointerInput(Unit) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                                .changes.forEach { it.consume() }
                                        }
                                    }
                                },
                        ) {
                            CompositionLocalProvider(
                                androidx.lifecycle.compose.LocalLifecycleOwner provides prev,
                                androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner provides prev,
                                LocalClassicIsPreviewLayer provides true,
                            ) {
                                stateHolder.SaveableStateProvider(prev.id) {
                                    prevContent(prev)
                                }
                            }
                        }
                    }
                }
                NavHost(
                    navController = navController,
                    startDestination = effectiveStart,
                    modifier = Modifier.fillMaxSize(),
                    enterTransition = { if (AppearancePrefs.lowPerformanceMode) androidx.compose.animation.EnterTransition.None else enterTransition() },
                    exitTransition = { if (AppearancePrefs.lowPerformanceMode) androidx.compose.animation.ExitTransition.None else exitTransition() },
                    popEnterTransition = { if (AppearancePrefs.lowPerformanceMode) androidx.compose.animation.EnterTransition.None else popEnterTransition() },
                    popExitTransition = { if (AppearancePrefs.lowPerformanceMode) androidx.compose.animation.ExitTransition.None else popExitTransition() },
                    builder = builder,
                )
            }
        }
    }
}

private class ExitFrameBuffer {
    var key: String? = null
    var index: Int = 0
    var initialized = false
    var enabled = false
}

@Composable
private fun SimpleRouteFade(routeKey: String?, enabled: Boolean, content: @Composable () -> Unit) {
    val seenEntries = remember { HashSet<String>() }
    val previousKey = remember { arrayOfNulls<String>(1) }
    // 在组合期算出「这一帧是否从黑开始」，避免先以透明画一帧再 snapTo(1f) 的闪光。
    val fadeInFromBlack = remember(routeKey) {
        val key = routeKey ?: return@remember false
        val hadPrevious = previousKey[0] != null
        previousKey[0] = key
        enabled && hadPrevious && seenEntries.add(key)
    }
    val scrim = remember(routeKey) { Animatable(if (fadeInFromBlack) 1f else 0f) }
    LaunchedEffect(routeKey) {
        if (fadeInFromBlack) scrim.animateTo(0f, tween(250))
    }
    Box(Modifier.fillMaxSize().drawWithContent {
        drawContent()
        if (scrim.value > 0f) drawRect(Color.Black, alpha = scrim.value)
    }) { content() }
}

@Composable
private fun RetainedExitFade(routeKey: String?, previousEntryId: String?, enabled: Boolean, slide: Boolean, content: @Composable () -> Unit) {
    val lowPerformance = AppearancePrefs.lowPerformanceMode
    remember(routeKey) {
        CrashLogger.step("m3e fade route=$routeKey prev=$previousEntryId enabled=$enabled")
    }
    
    
    //   CD_Watch_A）在转场时 ViewGroup.dispatchGetDisplayList 读到 null 子 View，直接 NPE 崩主线程。
    //   低版本改用纯 Canvas 黑色遮罩淡出：不建图层、不增删 View。
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        SimpleRouteFade(routeKey, enabled && !lowPerformance, content)
        return
    }
    val first = rememberGraphicsLayer()
    val second = rememberGraphicsLayer()
    val buffers = remember { ExitFrameBuffer() }
    val transition = remember(routeKey) {
        val hasPrevious = buffers.initialized && buffers.key != routeKey
        val isForwardPush = hasPrevious && buffers.key != null && previousEntryId == buffers.key
        val fadePrevious = !lowPerformance && isForwardPush && (slide || enabled || buffers.enabled)
        if (hasPrevious) buffers.index = 1 - buffers.index
        buffers.key = routeKey
        buffers.initialized = true
        buffers.enabled = enabled
        buffers.index to fadePrevious
    }
    val fade = remember(routeKey) { Animatable(if (transition.second) 1f else 0f) }
    LaunchedEffect(routeKey) {
        if (transition.second) {
            fade.snapTo(1f)
            fade.animateTo(0f, tween(420))
        } else fade.snapTo(0f)
    }
    val current = if (transition.first == 0) first else second
    val previous = if (transition.first == 0) second else first
    Box(Modifier.fillMaxSize().drawWithContent {
        if (lowPerformance) {
            drawContent()
            return@drawWithContent
        }
        current.alpha = 1f
        current.record { this@drawWithContent.drawContent() }
        val offset = if (slide) size.width * fade.value else 0f
        current.translationX = offset
        drawLayer(current)
        if (transition.second && fade.value > 0f) {
            previous.translationX = if (slide) offset - size.width else 0f
            previous.alpha = if (slide) 1f else fade.value
            drawLayer(previous)
        }
    }) { content() }
}

private val LocalSquareExitChamfer = compositionLocalOf { false }
 

private object ClassicRouteContent {
    val map = HashMap<String, @Composable (NavBackStackEntry) -> Unit>()
}
private val LocalClassicLayerRecorder = compositionLocalOf<((String, GraphicsLayer) -> Unit)?> { null }
private val LocalClassicLayerProvider = compositionLocalOf<((String) -> GraphicsLayer?)?> { null }
private val LocalClassicTopEntryId = compositionLocalOf<String?> { null }
private val LocalClassicActiveEntryIds = compositionLocalOf<Set<String>> { emptySet() }
private val LocalClassicTopIsSwipe = compositionLocalOf { false }
internal val LocalClassicSwipeRevealing = compositionLocalOf { false }
 
internal val LocalClassicIsPreviewLayer = compositionLocalOf { false }
 
internal val LocalClassicPrevMounted = compositionLocalOf { false }
 
private val LocalClassicPopTargetId = compositionLocalOf<String?> { null }
 
private val LocalClassicUnderlayId = compositionLocalOf<String?> { null }
private val LocalClassicUnderlayReady = compositionLocalOf<((String) -> Unit)?> { null }

 
internal fun NavGraphBuilder.themeComposable(
    material: Boolean,
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    backgroundInContent: Boolean = false,
    content: @Composable (NavBackStackEntry) -> Unit,
) {
    if (material) {
        wearComposable(route, arguments) { entry ->
            DestinationSurface(route, backgroundInContent, material = true, chamfered = LocalSquareExitChamfer.current) {
                content(entry)
            }
        }
    } else {
        
        //   本次会话从未组合过（冷启动直接落在播放页时的主页）也能被真实组合」，
        //   所以不能等页面首次组合再登记（旧实现用 SideEffect，见 ClassicRouteContent 注释）。
        ClassicRouteContent.map[route] = content
        classicComposable(route, arguments) { entry ->
            val animating = transition.currentState != transition.targetState
            val isExiting = transition.targetState == androidx.compose.animation.EnterExitState.PostExit
            
            //   EnterExitState 只有 PreEnter / Visible / PostExit 三个值：
            //   正在入场 = 目标态 Visible；正在退场 = 目标态 PostExit（见 isExiting）。
            val isEntering = transition.targetState == androidx.compose.animation.EnterExitState.Visible
            val underlayId = LocalClassicUnderlayId.current
            val isUnderlayTop = underlayId != null && underlayId == entry.id
            // 手势返回的落点：拖动预览已经把这一页完整露出来了，入场再垫自己的旧快照
            // 会与 live 叠成两份（半透明卡片叠加 = 发白一闪），这里关掉。
            val isPopTarget = LocalClassicPopTargetId.current == entry.id
            val notifyUnderlayReady = LocalClassicUnderlayReady.current
            // 垫图期间暂停本页 record：同一图层既是垫图来源又被写入会产生反馈。
            val isTopIdle = !animating &&
                LocalClassicTopEntryId.current == entry.id &&
                !isUnderlayTop &&
                !LocalClassicSwipeRevealing.current
            val recorder = LocalClassicLayerRecorder.current
            val provider = LocalClassicLayerProvider.current
            val graphicsContext = LocalGraphicsContext.current
            // 本 entry 是否**在之前就被组合过**（= 这次是「回来」而不是首次推入）
            // 主页透明卡片不能与旧快照叠画。手势走真实预览，普通返回直接画主页。
            val cachePage = route != Routes.HOME
            val existingLayer = if (cachePage && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                provider?.invoke(entry.id)
            } else null
            val cachedLayer = if (cachePage && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                remember(entry.id) {
                    existingLayer ?: graphicsContext.createGraphicsLayer().also {
                        recorder?.invoke(entry.id, it)
                    }
                }
            } else null

            // 默认主题：页面自身不再画背景（由 AppRoot 的全局背景层承担，与 1.24-r2 一致）；
            // 仅在退场动画期间垫一层实体背景，避免缩小过程中与下层入场页重叠产生重影。
            val motionSpec = TransitionCoordinator.read(entry)
            val isGesturePopExit = isExiting && TransitionCoordinator.isGesturePop(entry)
            val inBackStack = entry.id in LocalClassicActiveEntryIds.current
            val isPopExit = animating && isExiting && !inBackStack
            val isForwardExit = animating && isExiting && inBackStack
            val isSwipeEnter = animating && isEntering && motionSpec.kind.isSwipe && !isPopTarget
            val isNonGesturePopExit = isPopExit && !isGesturePopExit
            val isSwipeCoveredExit = isForwardExit && LocalClassicTopIsSwipe.current && !isGesturePopExit
            
            // · 滑动入场（如左滑进歌词/播放页）与非手势 popExit 退场：无论圆/方屏统一裁为 CircleShape / 24dp 圆角；
            // · 点击缩放入场：保持方屏 24dp 倒角，圆屏不动；
            // · 手势退场：内层 SwipeBackBox/PlayerScreen/LyricsScreen 自带平移裁切，外层不原地切角。
            val clipShape: androidx.compose.ui.graphics.Shape? = when {
                isGesturePopExit -> null
                isSwipeEnter || isNonGesturePopExit -> com.netmusiclite.ui.components.classicPageShape()
                animating && !com.netmusiclite.ui.components.isRoundScreen() -> RoundedCornerShape(24.dp)
                else -> null
            }
            // 滑动入场页与非手势 popExit 退场页自带本页完整背景一起平移；
            // 点击进页/前进退场仍由 AppRoot 全局底兜着（背景不动）；手势退场由内层自带遮底背景。
            val drawBackdropForSurface = isSwipeEnter || isNonGesturePopExit
            val swipeDimBehind = isSwipeCoveredExit
            val recordLayer = if (isTopIdle) cachedLayer else null
            val revealLayer = if (!isUnderlayTop && !isPopTarget && animating && isEntering && existingLayer != null) {
                cachedLayer
            } else null
            DestinationSurface(
                route = route,
                backgroundInContent = backgroundInContent,
                material = false,
                clipShape = clipShape,
                drawBackdropForSurface = drawBackdropForSurface,
                swipeEdgeBorder = isSwipeEnter,
                swipeDimBehind = swipeDimBehind,
                recordLayer = recordLayer,
                
                //   而是播完退出动画后硬切」：
                //   退场页缩小/淡出的这段时间里，被揭示的目标页**自己的首帧**往往还没画出来
                //   （入场页是重新组合的：rememberSaveable 恢复、列表首帧度量、页面自己的
                //   LaunchedEffect 都在这一帧之后才落地），于是用户看到的是「一圈全局背景」，
                //   动画收尾、目标页内容就绪后才整块出现 —— 观感就是「硬切」。
                //   现在返回时把目标页**上一次的成帧**（图层缓存，见 LocalClassicLayerRecorder）
                //   垫在它自己内容的下方：动画期间露出的每一寸都是目标页的真实画面，
                //   等入场动画结束（animating=false）快照自动撤掉，不参与日常绘制。
                //   只对「之前组合过」的 entry 生效（existingLayer != null）= 返回路径；
                //   首次推入没有快照，行为不变。API < 29 不建图层，沿用原样。
                revealLayer = revealLayer,
                underlayActive = isUnderlayTop,
                onUnderlayReady = if (isUnderlayTop) {
                    { notifyUnderlayReady?.invoke(entry.id) }
                } else null,
            ) {
                // 退场页仍会重组，不能借用新栈顶的预览回调。
                val reveal = com.netmusiclite.ui.components.LocalClassicSwipeReveal.current
                CompositionLocalProvider(
                    com.netmusiclite.ui.components.LocalClassicSwipeReveal provides
                        (if (LocalClassicTopEntryId.current == entry.id) reveal else null),
                ) {
                    content(entry)
                }
            }
        }
    }
}

@Composable
private fun EnsureHomeUnderPlayer(
    navController: NavHostController,
    startDestination: String,
    entry: NavBackStackEntry?,
    initialStackCreated: Boolean,
    onInitialCreated: () -> Unit,
    instant: Boolean,
) {
    LaunchedEffect(navController) {
        if (!initialStackCreated && startDestination == Routes.PLAYER &&
            navController.currentDestination?.route == Routes.HOME &&
            navController.previousBackStackEntry == null
        ) {
            navController.navigateWithMotion(Routes.PLAYER, force = true, instant = instant)
        }
        onInitialCreated()
    }
    LaunchedEffect(entry?.id) {
        if (entry?.destination?.route == Routes.PLAYER &&
            navController.previousBackStackEntry == null
        ) {
            navController.navigateWithMotion(Routes.HOME, force = true, instant = instant) {
                popUpTo(0) { inclusive = true }
            }
            navController.navigateWithMotion(Routes.PLAYER, force = true, instant = instant)
        }
    }
}

 
@Composable
private fun DestinationSurface(
    route: String,
    backgroundInContent: Boolean,
    material: Boolean,
    chamfered: Boolean = false,
    clipShape: androidx.compose.ui.graphics.Shape? = if (chamfered) RoundedCornerShape(24.dp) else null,
    drawBackdropForSurface: Boolean = false,
    swipeEdgeBorder: Boolean = false,
    swipeDimBehind: Boolean = false,
    recordLayer: GraphicsLayer? = null,
     
    revealLayer: GraphicsLayer? = null,
     
    underlayActive: Boolean = false,
    onUnderlayReady: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    var mod = if (clipShape != null) Modifier.fillMaxSize().clip(clipShape) else Modifier.fillMaxSize()
    // 入场快照：size 为 0 = 这一页还没成过帧（刚组合出来），没有可垫的画面，走正常绘制。
    val reveal = revealLayer?.takeIf { it.size.width > 0 && it.size.height > 0 }
    if (underlayActive) {
        // 只画 host 垫图：本页若同时绘制，半透明卡片会二次合成、整页发暗。
        mod = mod.drawWithContent { onUnderlayReady?.invoke() }
    } else if (reveal != null) {
        
        //   跨节点绘制在本版本画不出内容（见 ThemeNavHost 里真实组合那段说明），于是入场
        
        //   「上一级完整退出后才出现下一级内容」。
        //   现在改为 live 为主、快照垫底：快照若有效能填首帧，无效也只当透明。
        //   代价：快照有效时半透明卡片会二次合成略深一档，但仅限入场 350ms。
        mod = mod.drawWithContent {
            drawLayer(reveal)
            this@drawWithContent.drawContent()
        }
    } else if (recordLayer != null) {
        mod = mod.drawWithContent {
            recordLayer.record {
                this@drawWithContent.drawContent()
            }
            drawLayer(recordLayer)
        }
    }
    Box(mod) {
        // m3e 由页面各自承担背景；经典主题正常走 AppRoot 全局底，仅滑动切入与非手势整窗退场时自绘随行背景。
        if ((material && !backgroundInContent) || (!material && drawBackdropForSurface)) {
            com.netmusiclite.ui.components.AppBackground(route = route, prepareResources = false)
        }
        content()
        if (swipeDimBehind) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.24f)))
        }
        if (swipeEdgeBorder && clipShape != null) {
            Box(Modifier.fillMaxSize().border(1.dp, Color.Black.copy(alpha = 0.22f), clipShape))
        }
    }
}
