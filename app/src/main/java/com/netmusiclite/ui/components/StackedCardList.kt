package com.netmusiclite.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.netmusiclite.ui.m3e.AdaptiveLazyColumn as LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import com.netmusiclite.data.Song
import com.netmusiclite.ui.theme.Bg
import com.netmusiclite.ui.theme.screenBg
import com.netmusiclite.ui.theme.SurfaceGlass
import com.netmusiclite.ui.theme.SurfaceStrong
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.TextSecondary
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.TextTertiary
import com.netmusiclite.ui.nav.NavMotionKind
import com.netmusiclite.ui.nav.TransitionCoordinator

val STACKED_VIEWPORT = 233.dp

private val EDGE_REBOUND = tween<Float>(320, easing = CubicBezierEasing(0.30f, 1.42f, 0.52f, 1f))

internal fun cardEdgeProgress(distance: Float): Float {
    val edge = ((distance - 0.32f) / 0.68f).coerceIn(0f, 1f)
    return edge * edge * (3f - 2f * edge)
}

@Composable
fun Modifier.sinkFromCenter(): Modifier {
    if (com.netmusiclite.data.AppearancePrefs.isM3e || com.netmusiclite.data.AppearancePrefs.lowPerformanceMode) return this
    val density = LocalDensity.current
    val half = with(density) { (STACKED_VIEWPORT / 2).toPx() }
    var centerY by remember { mutableFloatStateOf(half) }
    return this
        .onGloballyPositioned { ic ->
            centerY = ic.positionInRoot().y + ic.size.height / 2f
        }
        .graphicsLayer {
            val t = kotlin.math.abs((centerY - half) / half).coerceIn(0f, 1f)
            val eased = cardEdgeProgress(t)
            scaleX = 1f - 0.12f * eased
            scaleY = scaleX
            alpha = 1f - 0.18f * eased
        }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StackedCardList(
    modifier: Modifier = Modifier,
    
    //   离开时的真实位置起画，不再先闪一帧列表顶部（见 rememberRememberedLazyListState）。
    state: LazyListState = rememberRememberedLazyListState(),
    title: String? = null,
    titleSubtitle: String? = null,
    cardHeight: Dp = 62.dp,
    cardSpacing: Dp = 8.dp,
    viewportHeight: Dp = STACKED_VIEWPORT,
    progressTotal: Int = -1,
    progressOverride: Float? = null,
     
    horizontalInsetPx: Int = 0,
    

    rememberViewport: Boolean = true,
    topPadding: Dp? = null,
    content: LazyListScope.() -> Unit,
) {
    if (com.netmusiclite.data.AppearancePrefs.isM3e) {
        com.netmusiclite.ui.m3e.M3eList(
            title = title, modifier = modifier, state = state,
            rememberViewport = rememberViewport, content = content,
        )
        return
    }
    // 上下各留 (视口 - 卡高)/2：首尾卡片也能滚动到正中
    val centerPad = (viewportHeight - cardHeight) / 2
    val insetDp = with(LocalDensity.current) { horizontalInsetPx.toFloat().toDp() }
    
    val titleLiftDp = with(LocalDensity.current) { 10f.toDp() }
    // 卡片横向宽度：收窄 10% 后按用户要求加宽 6% → 净宽 95.4% 屏宽（每边收窄 2.3%）
    // ⚠ 用 screenWidthUiDp（UI 坐标系屏宽）：密度被 AppTheme 等比缩放后，
    //   LocalConfiguration.screenWidthDp 不再等于屏宽，收窄量会算错（见 Common.kt 注释）
    val screenWidthDp = screenWidthUiDp().value
    val widthShrink = (screenWidthDp * 0.023f).dp

    // 零分配进度估算：只用 snapshot int（index+offset），滚动中不产生 layoutInfo 分配，避免 GC 抖动
    val density2 = LocalDensity.current
    val pitchPx = with(density2) { (cardHeight + cardSpacing).toPx() }
    val progress by remember(state, progressTotal, pitchPx) {
        derivedStateOf {
            if (progressTotal <= 1) 0.15f
            else {
                val idx = com.netmusiclite.ui.m3e.listFirstIndex(state) +
                    (com.netmusiclite.ui.m3e.listFirstOffset(state) / pitchPx).coerceAtMost(1f)
                ((idx - 0.5f) / (progressTotal - 1)).coerceIn(0.15f, 1f)
            }
        }
    }

    
    //   试机后补充「顶端也要」）。滚到头后继续同向拖拽，内容按橡胶带阻尼继续位移
    //   （越拉越沉，非线性渐近上限），松手用带过冲的弹簧弹回。
    //   真机录屏里轻舟的列表只有单调减速停止、**没有**触底回弹，所以这是按用户要求新增的效果。
    //
    //   符号约定：sinkPx > 0 = 内容被向下拉（顶端越界）；< 0 = 内容被向上推（底端越界）。
    
    //   **post** 阶段、必须等 LazyColumn 自己的 fling 动画彻底跑完才回调。
    
    //   而在 onPostScroll 撞边时把整段越界量 `return Offset(0f, available.y)` 标成已消费：
    //   LazyColumn 内建 fling 的默认实现只要发现「本帧 delta 没被消费完」就立刻取消动画，
    //   我们把账全认了，它就以为还没到边，惯性继续按 spline 衰减空跑约 1 秒 —— 下沉早已
    //   卡在极限不动，onPostFling / isScrollInProgress / 去抖计时器全在等它跑完。
    //   现在位移照常写进 sinkPx、但返回 Offset.Zero（不再「认账」）：fling 撞边当帧即被取消，
    //   onPostFling 同帧回调，回弹当帧起跳；原先 70ms 去抖计时器随之失去存在意义，一并移除。
    val bounceMaxPx = with(LocalDensity.current) { 26.dp.toPx() }
    val sinkPx = remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    var reboundJob by remember { mutableStateOf<Job?>(null) }
     
    val fingerDown = remember { mutableStateOf(false) }

    

    val rebound: () -> Unit = {
        reboundJob?.cancel()
        if (sinkPx.floatValue != 0f) {
            reboundJob = scope.launch {
                animate(
                    initialValue = sinkPx.floatValue,
                    targetValue = 0f,
                    animationSpec = EDGE_REBOUND,
                ) { v, _ -> sinkPx.floatValue = v }
            }
        }
    }

    val edgeBounce = remember(state, bounceMaxPx) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (com.netmusiclite.data.AppearancePrefs.lowPerformanceMode) return Offset.Zero
                val cur = sinkPx.floatValue
                // 阻尼：跟手系数随已越界量线性衰减到 0 ⇒ 位移呈 1-exp 型渐近饱和
                val grip = 0.62f * (1f - abs(cur) / bounceMaxPx)
                // 底端：手指继续上推（available.y < 0）且已无内容可滚
                if (available.y < 0f && !state.canScrollForward) {
                    sinkPx.floatValue = (cur + available.y * grip).coerceIn(-bounceMaxPx, 0f)
                    // 惯性撞边（手指已离开）→ 当帧即弹（fling 也已在返回 Zero 后被取消）
                    if (!fingerDown.value) rebound()
                    
                    //   还没到边、继续空跑约 1 秒 —— 这正是「回弹迟一秒」的根因。
                    return Offset.Zero
                }
                // 顶端：手指继续下拉（available.y > 0）且已在列表最前
                if (available.y > 0f && !state.canScrollBackward) {
                    sinkPx.floatValue = (cur + available.y * grip).coerceIn(0f, bounceMaxPx)
                    if (!fingerDown.value) rebound()
                    return Offset.Zero
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                // fling 撞边被取消后同帧回调到这里，回弹立即起跳
                // （available 是被取消时剩余的惯性速度，一律吞掉不再上抛）
                rebound()
                return Velocity.Zero
            }
        }
    }
    // 回弹的四条触发路径（全部收敛到 rebound()，重复调用无害）：
    //   ① 惯性撞边 → onPostScroll 当帧直接 rebound()
    //   ② fling 撞边被取消 → onPostFling 同帧 rebound()
    //   ③ 手指抬起 → pointerInput 直接调 rebound()（按住时下沉的 case）
    //   ④ isScrollInProgress 翻 false → 兜底（表冠滚动、程序滚动等非手势来源）
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }.collect { scrolling ->
            if (!scrolling) rebound()
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .background(screenBg())
            .nestedScroll(edgeBounce)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Final)
                        val down = e.changes.any { it.pressed }
                        fingerDown.value = down
                        // 手指一离屏就回弹（Final 阶段只读不消费，不干扰列表手势）
                        if (!down) rebound()
                    }
                }
            }
            .rotaryList(state),
    ) {
        LazyColumn(
            state = state,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = kotlin.math.round(sinkPx.floatValue) },
            contentPadding = PaddingValues(
                start = insetDp + widthShrink, end = insetDp + widthShrink,
                top = topPadding ?: centerPad, bottom = centerPad,
            ),
            verticalArrangement = Arrangement.spacedBy(cardSpacing),
            horizontalAlignment = Alignment.CenterHorizontally,
            rememberViewport = rememberViewport,
        ) {
            content()
        }

        // 顶部悬浮标题（不属于列表项，不参与吸附）
        if (title != null) {
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 20.dp - titleLiftDp)
                    .clip(RoundedCornerShape(50))
                    
                    //   会彻底糊死，必须反向量标定为 72% 白底。
                    .background(
                        if (com.netmusiclite.ui.theme.isLightTheme)
                            Color.White.copy(alpha = 0.72f)
                        else Color.Black.copy(alpha = 0.34f)
                    )
                    .padding(horizontal = 11.7.dp, vertical = 3.6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(title, fontSize = 9.9.sp, fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1)
                if (titleSubtitle != null) {
                    Text(titleSubtitle, fontSize = 8.1.sp, color = TextSecondary, maxLines = 1)
                }
            }
        }

        if (progressOverride != null) {
            CircularSideProgress(progress = { progressOverride }, modifier = Modifier.fillMaxSize())
        } else if (progressTotal > 1) {
            CircularSideProgress(progress = { progress }, modifier = Modifier.fillMaxSize())
        }
    }
}

 
@Composable
fun ListFilterCard(query: String, onQuery: (String) -> Unit, modifier: Modifier = Modifier) {
    var editing by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    if (!editing) {
        StackedCard(modifier = modifier, onClick = { editing = true }, height = 46.dp) {
            Icon(AppIcons.Search, null, tint = TextSecondary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                if (query.isEmpty()) "搜索歌曲 / 艺人" else query,
                fontSize = 11.sp, color = if (query.isEmpty()) TextSecondary else TextPrimary,
                maxLines = 1, modifier = Modifier.weight(1f),
            )
            if (query.isNotEmpty()) {
                // 命中区 32dp：外层整卡点击=进入编辑，× 命中区太小会串成「进入编辑」。
                Box(
                    Modifier
                        .size(32.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onQuery("") },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        AppIcons.Close, "清除", tint = TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    } else {
        StackedCard(modifier = modifier, height = 46.dp) {
            Icon(AppIcons.Search, null, tint = TextSecondary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = TextStyle(fontSize = 11.sp, color = TextPrimary),
                cursorBrush = SolidColor(Accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { keyboard?.hide(); editing = false }),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
                
                decorationBox = { inner ->
                    Box {
                        if (query.isEmpty()) {
                            Text("搜点什么", fontSize = 11.sp, color = TextSecondary)
                        }
                        inner()
                    }
                },
            )
            // 收起键同样给 32dp 命中区，避免指尖偏一点落到输入框里。
            Box(
                Modifier
                    .size(32.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        keyboard?.hide()
                        editing = false
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    AppIcons.Close, "收起", tint = TextSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StackedCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    navMotionKind: NavMotionKind? = null,
    height: Dp = 62.dp,
    cornerRadius: Dp = 30.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
    containerColor: Color? = null,
    content: @Composable RowScope.() -> Unit,
) {
    if (com.netmusiclite.data.AppearancePrefs.isM3e) {
        com.netmusiclite.ui.m3e.M3eRowCard(modifier, onClick, onLongClick, height, contentPadding, content)
        return
    }

    val shape = RoundedCornerShape(cornerRadius)
    val src = remember { MutableInteractionSource() }
    val coordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val pressed = !com.netmusiclite.data.AppearancePrefs.lowPerformanceMode && src.collectIsPressedAsState().value
    val s by animateFloatAsState(
        targetValue = PressMotion.targetScale(pressed),
        animationSpec = PressMotion.spec(pressed),
        label = "stackedCard",
    )
    
    //   Compose 的 Text 默认 includeFontPadding = true，行盒按字体 top/bottom 撑（≈ 上 1.06em、
    //   下 0.32em），而中文字形是坐基线的（墨迹只占 0.88em）⇒ 行盒顶到字顶只差 ≈0.18em，
    //   字底到行盒底却有 ≈0.32em。卡片垂直居中的是这个**行盒**，不是字形，
    //   于是 14sp 标题看起来上紧下松约 2dp、9~11sp 约 1dp，单行卡最明显。
    //   修法：卡片内部统一关掉 font padding，行盒收紧到 ascent/descent，上下留白回到对称
    //   （残留偏差 < 1dp，肉眼不可辨）。
    //   ⚠ 只包在卡片内部：StackedIconCard / StackedSongCard / ListFilterCard 的文本都在
    //     StackedCard 的 content 里，自动继承；评论正文、歌词这类多行文本的行距一律不动。
    CompositionLocalProvider(
        LocalTextStyle provides LocalTextStyle.current.copy(
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        ),
    ) {
        Row(
            modifier = modifier
                .onGloballyPositioned { coordinates.value = it }
                .fillMaxWidth()
                
                //   固定 height 在系统字体放大 / 中文字体行盒偏大时会把第二行裁掉一半。
                //   改 heightIn(min = height)：正常字号下高度不变，内容更高时让卡片跟着长高。
                .heightIn(min = height)
                .sinkFromCenter()
                .graphicsLayer {
                    // 按压缩放走图层属性延迟读取：动画期间零重组（W5 流畅度）
                    scaleX = PressMotion.stretchX(s)
                    scaleY = PressMotion.stretchY(s)
                }
                .clip(shape)
                .then(
                    if (containerColor == null) Modifier.frostedGlass(shape).glassEdgeHighlight(shape)
                    else Modifier.background(containerColor)
                )
                .then(
                    when {
                        onClick != null && onLongClick != null ->
                            Modifier.combinedClickable(
                                interactionSource = src, indication = null,
                                onClick = {
                                    if (navMotionKind == null) onClick()
                                    else TransitionCoordinator.withSource(navMotionKind, coordinates.value, onClick)
                                },
                                onLongClick = onLongClick,
                            )
                        onClick != null ->
                            Modifier.clickable(interactionSource = src, indication = null) {
                                if (navMotionKind == null) onClick()
                                else TransitionCoordinator.withSource(navMotionKind, coordinates.value, onClick)
                            }
                        else -> Modifier
                    }
                )
                .padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) { content() }
    }
}

 
@Composable
fun StackedIconCard(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    iconTint: Color = TextPrimary,
    iconBg: Color = SurfaceStrong,
    height: Dp = 62.dp,
    navMotionKind: NavMotionKind? = null,
    containerColor: Color? = null,
    onClick: () -> Unit = {},
) {
    if (com.netmusiclite.data.AppearancePrefs.isM3e) {
        com.netmusiclite.ui.m3e.M3eIconCard(title, icon, subtitle, modifier, containerColor, onClick)
        return
    }

    val ink = containerColor?.let { com.netmusiclite.ui.theme.onColorFor(it) }
    StackedCard(modifier = modifier, onClick = onClick, navMotionKind = navMotionKind, height = height, containerColor = containerColor) {
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(ink?.copy(alpha = 0.08f) ?: iconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = title, tint = ink ?: iconTint, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(11.dp))
        // weight(1f)：文字区吃满剩余宽度，长标题走省略号而不是顶出卡片被圆角裁掉
        Column(Modifier.weight(1f)) {
            Text(
                title, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                color = ink ?: TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(subtitle, fontSize = 10.sp, color = ink ?: TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun StackedSongCard(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isCurrent: Boolean = false,
    height: Dp = 56.dp,
    selectMode: Boolean = false,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
     
    aliasHint: String? = null,
     
    revealPlayNext: Boolean = true,
    containerColor: Color? = null,
) {
    if (com.netmusiclite.data.AppearancePrefs.isM3e) {
        com.netmusiclite.ui.m3e.M3eSongCard(
            song, onClick, modifier, isCurrent, onLongClick, selectMode, selected, aliasHint,
            revealPlayNext = revealPlayNext,
        )
        return
    }

    val ink = containerColor?.let { com.netmusiclite.ui.theme.onColorFor(it) }
    val secondary = ink?.copy(alpha = .70f) ?: TextSecondary
    val accent = containerColor?.let { com.netmusiclite.ui.theme.ensureContrast(com.netmusiclite.ui.theme.Accent, it, minContrast = 4.5f) }
        ?: com.netmusiclite.ui.theme.Accent
    SongPlayNextReveal(
        modifier = modifier,
        enabled = revealPlayNext && !selectMode,
        onAddNext = { com.netmusiclite.data.PlayerEngine.playNextInQueue(song) },
    ) { cardModifier ->
        StackedCard(
            modifier = cardModifier,
            onClick = onClick,
            onLongClick = onLongClick,
            height = height,
            containerColor = containerColor,
            contentPadding = PaddingValues(horizontal = 13.dp),
        ) {
            Box {
                SongCover(song, 38.dp, shape = RoundedCornerShape(8.dp))
                if (isCurrent) {
                    Box(
                        Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        // 固定白：这层是压在封面图（黑 45%）上的播放标识，
                        // 与主题文字色无关 —— 浅色主题下 TextPrimary 是深色，会看不见
                        Icon(AppIcons.Play, null, tint = Color.White, modifier = Modifier.size(15.dp))
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    song.title, fontSize = 12.sp,
                    color = if (isCurrent) accent else ink ?: TextPrimary,
                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(songSubtitle(song, aliasHint), fontSize = 9.sp, color = secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (selectMode) {
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .size(19.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, if (selected) com.netmusiclite.ui.theme.Accent else TextTertiary, CircleShape)
                        .background(if (selected) com.netmusiclite.ui.theme.Accent else Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) Icon(AppIcons.Check, null, tint = com.netmusiclite.ui.theme.OnAccent, modifier = Modifier.size(12.dp))
                }
            } else {
                Spacer(Modifier.width(6.dp))
                Text(formatMs(song.durationMs.toLong()), fontSize = 9.sp, color = ink?.copy(alpha = .62f) ?: TextTertiary)
            }
        }
    }
}
