@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.netmusiclite.ui.m3e

import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.foundation.focusable
import androidx.compose.ui.text.style.TextAlign
import com.netmusiclite.ui.components.ListViewportRestorer
import com.netmusiclite.ui.components.RotaryScrollActivity
import com.netmusiclite.ui.components.pressStretch
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.ScrollInfoProvider
import androidx.wear.compose.foundation.requestFocusOnHierarchyActive
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnState
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.*
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.netmusiclite.data.AppearancePrefs
import com.netmusiclite.data.Song
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.components.SongCover
import com.netmusiclite.ui.components.rotaryScrollableState
import com.netmusiclite.ui.components.rotaryActivityFallback
import com.netmusiclite.ui.components.nativeWearRotaryScrollable
import java.util.WeakHashMap
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

val LocalItemTransformation = compositionLocalOf<SurfaceTransformation?> { null }

enum class M3eListMode { WEAR, SINK, COMMENTS }

@Composable
internal fun rememberReadableTransformationSpec(comments: Boolean = false): androidx.wear.compose.material3.lazy.TransformationSpec {
    val contentOpacity = androidx.wear.compose.material3.lazy.TransformationVariableSpec(1f)
    val edgeFade = androidx.wear.compose.material3.lazy.TransformationVariableSpec(0.78f)
    fun edgeScale(minimum: Float) = androidx.wear.compose.material3.lazy.TransformationVariableSpec(
        topValue = if (comments) 0.90f else minimum,
        transformationZoneExitFraction = if (comments) 0.65f else 0.82f,
    )
    return rememberTransformationSpec(
        androidx.wear.compose.material3.lazy.ResponsiveTransformationSpec.smallScreen(
            scale = edgeScale(0.70f), contentAlpha = contentOpacity, containerAlpha = edgeFade,
        ),
        androidx.wear.compose.material3.lazy.ResponsiveTransformationSpec.largeScreen(
            scale = edgeScale(0.60f), contentAlpha = contentOpacity, containerAlpha = edgeFade,
        ),
    )
}

@Composable
fun Modifier.m3eSinkFromCenter(comment: Boolean = false): Modifier {
    if (AppearancePrefs.lowPerformanceMode || (!comment && !AppearancePrefs.isM3e)) return this
    val density = LocalDensity.current
    val viewport = if (comment) com.netmusiclite.ui.components.screenHeightUiDp()
        else com.netmusiclite.ui.components.STACKED_VIEWPORT
    val half = with(density) { (viewport / 2).toPx() }
    var centerY by remember { mutableFloatStateOf(half) }
    return this
        .onGloballyPositioned { ic ->
            centerY = ic.positionInRoot().y + ic.size.height / 2f
        }
        .graphicsLayer {
            val t = if (comment && size.height >= half) 0f else kotlin.math.abs((centerY - half) / half).coerceIn(0f, 1f)
            val eased = com.netmusiclite.ui.components.cardEdgeProgress(t)
            scaleX = 1f - 0.12f * eased
            scaleY = scaleX
            alpha = 1f - 0.18f * eased
        }
}

@Composable
internal fun M3ePressSurface(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.pressStretch(enabled = enabled), content = content)
}

 
@Composable
fun M3eTransformingItem(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val transformation = LocalItemTransformation.current
    Box(modifier.graphicsLayer {
        with(transformation ?: return@graphicsLayer) { applyContainerTransformation() }
    }) {
        // The parent now owns the transformation; nested Material surfaces must not apply it again.
        CompositionLocalProvider(LocalItemTransformation provides null) { content() }
    }
}

 
private class WearListScope(
    private val target: TransformingLazyColumnScope,
    private val spec: androidx.wear.compose.material3.lazy.TransformationSpec,
     
    private val mode: M3eListMode,
     
    private val safeKeys: Set<Any?> = emptySet(),
) : LazyListScope {
    private val itemScope = object : LazyItemScope {
        override fun Modifier.fillParentMaxSize(fraction: Float) = fillMaxSize(fraction)
        override fun Modifier.fillParentMaxWidth(fraction: Float) = fillMaxWidth(fraction)
        override fun Modifier.fillParentMaxHeight(fraction: Float) = height(233.dp * fraction)
    }
    override fun item(key: Any?, contentType: Any?, content: @Composable LazyItemScope.() -> Unit) {
        target.item(key, contentType) {
            if (mode != M3eListMode.SINK && !safeKeys.contains(key)) {
                val transformation = SurfaceTransformation(spec)
                Box(Modifier.fillMaxWidth().transformedHeight(this, spec)) {
                    CompositionLocalProvider(LocalItemTransformation provides transformation) { content(itemScope) }
                }
            } else {
                
                // 也不把 transformation 交给子级（Material 组件不做缩放形变）。
                // 下沉不在框架层做：SectionLabel / 加载提示 / footer 等非卡片条目不该一起缩放变暗，
                // 由页面给卡片自己声明 `Modifier.m3eSinkFromCenter()`。
                Box(Modifier.fillMaxWidth()) {
                    CompositionLocalProvider(LocalItemTransformation provides null) { content(itemScope) }
                }
            }
        }
    }
    override fun items(count: Int, key: ((Int) -> Any)?, contentType: (Int) -> Any?, itemContent: @Composable LazyItemScope.(Int) -> Unit) {
        target.items(count, key, contentType) { index ->
            if (mode != M3eListMode.SINK) {
                val transformation = SurfaceTransformation(spec)
                Box(Modifier.fillMaxWidth().transformedHeight(this, spec)) {
                    CompositionLocalProvider(LocalItemTransformation provides transformation) { itemContent(itemScope, index) }
                }
            } else {
                Box(Modifier.fillMaxWidth()) {
                    CompositionLocalProvider(LocalItemTransformation provides null) { itemContent(itemScope, index) }
                }
            }
        }
    }
}

// Keep legacy state-based pagination, restoration and chat autoscroll connected to the native list.
//

//   原来是 WeakHashMap：页面的派生状态（评论区的 endVisible）在**首次组合时**就要读它 —— 而
//   NativeList 是在 DisposableEffect 里才把 native 注册进来的，晚于派生状态求值，于是首次
//   读到 null、退回经典 LazyListState.layoutInfo（m3e 下经典 state 根本不被驱动，恒为 0 项）。
//   WeakHashMap 的 get 又**不是 snapshot 依赖** ⇒ derivedStateOf 把「看不到底」缓存下来永不重算，
//   翻页 Effect 再也不会触发（经典主题走原生 LazyColumn，没有这个问题）。
//   换成 mutableStateMapOf：native 注册/注销成为 snapshot 依赖，派生状态会重算并读到 native 的
//   真实 layoutInfo；之后滚动时 layoutInfo 变化照常让派生状态失效。
//   泄漏：NativeList 的 DisposableEffect onDispose 会 remove，与 WeakHashMap 语义等价。
private val nativeLists = mutableStateMapOf<LazyListState, TransformingLazyColumnState>()
fun listLayoutInfo(state: LazyListState): LazyListLayoutInfo {
    val native = if (AppearancePrefs.isM3e) nativeLists[state] else null
    val info = native?.layoutInfo ?: return state.layoutInfo
    return object : LazyListLayoutInfo {
        override val visibleItemsInfo = info.visibleItems.map { item -> object : LazyListItemInfo {
            override val index = item.index
            override val key = item.key
            override val offset = item.offset
            override val size = item.transformedHeight
            override val contentType = item.contentType
        } }
        override val viewportStartOffset = 0
        override val viewportEndOffset = info.viewportSize.height
        override val totalItemsCount = info.totalItemsCount
        override val viewportSize = info.viewportSize
        override val beforeContentPadding = info.beforeContentPadding
        override val afterContentPadding = info.afterContentPadding
    }
}
fun listFirstIndex(state: LazyListState) = if (AppearancePrefs.isM3e && nativeLists.containsKey(state)) listLayoutInfo(state).visibleItemsInfo.firstOrNull()?.index ?: 0 else state.firstVisibleItemIndex
fun listFirstOffset(state: LazyListState) = if (AppearancePrefs.isM3e && nativeLists.containsKey(state)) -(listLayoutInfo(state).visibleItemsInfo.firstOrNull()?.offset ?: 0) else state.firstVisibleItemScrollOffset
suspend fun LazyListState.adaptiveScrollToItem(index: Int, scrollOffset: Int = 0) {
    val native = if (AppearancePrefs.isM3e) nativeLists[this] else null
    if (native == null) scrollToItem(index, scrollOffset) else native.scrollToItem(index, scrollOffset)
}
suspend fun LazyListState.adaptiveAnimateScrollToItem(index: Int, scrollOffset: Int = 0) {
    val native = if (AppearancePrefs.isM3e) nativeLists[this] else null
    if (native == null) animateScrollToItem(index, scrollOffset) else native.animateScrollToItem(index, scrollOffset)
}
suspend fun LazyListState.adaptiveScrollBy(value: Float): Float {
    val target: androidx.compose.foundation.gestures.ScrollableState = if (AppearancePrefs.isM3e) nativeLists[this] ?: this else this
    return target.scrollBy(value)
}
fun LazyListState.adaptiveDispatchRawDelta(value: Float): Float {
    val target: androidx.compose.foundation.gestures.ScrollableState = if (AppearancePrefs.isM3e) nativeLists[this] ?: this else this
    return target.dispatchRawDelta(value)
}

suspend fun LazyListState.adaptiveScrollToItemWhenReady(
    index: Int,
    scrollOffset: Int = 0,
    timeoutMs: Long = 1000L,
) {
    if (!AppearancePrefs.isM3e) {
        scrollToItem(index, scrollOffset)
        return
    }
    val self = this
    if (nativeLists[self] == null) {
        withTimeoutOrNull(timeoutMs) {
            snapshotFlow { nativeLists[self] != null }.first { it }
        }
    }
    val native = nativeLists[self]
    if (native != null) native.scrollToItem(index, scrollOffset) else scrollToItem(index, scrollOffset)
}

@Composable
fun M3eList(
    title: String? = null,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    mode: M3eListMode = M3eListMode.WEAR,
    

    safeKeys: Set<Any?> = emptySet(),
     
    rememberViewport: Boolean = true,
    content: LazyListScope.() -> Unit,
) {
    NativeList(
        modifier.fillMaxSize(), state, title = title, mode = mode, safeKeys = safeKeys,
        rememberViewport = rememberViewport, content = content,
    )
}

 
@Composable
fun AdaptiveLazyColumn(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    reverseLayout: Boolean = false,
    verticalArrangement: Arrangement.Vertical = if (!reverseLayout) Arrangement.Top else Arrangement.Bottom,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    flingBehavior: FlingBehavior = ScrollableDefaults.flingBehavior(),
    userScrollEnabled: Boolean = true,
     
    mode: M3eListMode = M3eListMode.WEAR,
     
    edgeToEdge: Boolean = false,
     
    safeKeys: Set<Any?> = emptySet(),
     
    rememberViewport: Boolean = true,
    content: LazyListScope.() -> Unit,
) {
    if (!AppearancePrefs.isM3e) {
        
        //   放在这个桥接里而不是逐页改：所有用 `AdaptiveLazyColumn as LazyColumn` 的页面
        //   （歌手页 / 歌单详情 / 播放列表 / 搜索 / 设置 / 评论 / 私信…）以及 StackedCardList、
        //   AppListPage 的经典路径都会经过这里，一处生效全站受益。
        //   （首页 M3eHome 用的是 LazyStaggeredGrid，不走这里，见交付报告。）
        
        //   否则本次进页的瞬时定位会被上次浏览位置顶回去。
        if (rememberViewport) ListViewportRestorer(state)
        LazyColumn(modifier, state, contentPadding, reverseLayout, verticalArrangement, horizontalAlignment, flingBehavior, userScrollEnabled, content = content)
    } else {
        NativeList(modifier, state, extraPadding = contentPadding, userScrollEnabled = userScrollEnabled,
            mode = mode, edgeToEdge = edgeToEdge, safeKeys = safeKeys,
            rememberViewport = rememberViewport, content = content)
    }
}

@Composable
private fun NativeList(
    modifier: Modifier,
    state: LazyListState,
    title: String? = null,
    extraPadding: PaddingValues = PaddingValues(0.dp),
    userScrollEnabled: Boolean = true,
    mode: M3eListMode = M3eListMode.WEAR,
     
    edgeToEdge: Boolean = false,
     
    safeKeys: Set<Any?> = emptySet(),
     
    rememberViewport: Boolean = true,
    content: LazyListScope.() -> Unit,
) {
    
    //   不能直接把 `state.firstVisibleItemIndex` 传进 rememberTransformingLazyColumnState：
    //   它内部是 `rememberSaveable(inputs = [index, offset], saver = Saver)` —— inputs 一变就会
    //   丢掉当前原生滚动状态重新初始化。而下面 M3eListPositionKeeper 会把真实锚点回写进这个
    //   经典 state（正是为了让页面的「加载中先保视口」判断生效），若这里把 state 值当 inputs，
    //   每次滚动停止都会重置一次原生列表（位置/预取/形变全重来）。
    //   首次组合时 state 已由页面 rememberLazyListState 的 saveable 恢复完成，用 remember 固定即可。
    
    //   初始锚点恒为 0；定位由页面在 native 注册后自己 scrollToItem。
    val initialAnchorIndex = remember { if (rememberViewport) state.firstVisibleItemIndex else 0 }
    val initialAnchorOffset = remember { if (rememberViewport) state.firstVisibleItemScrollOffset else 0 }
    val native = rememberTransformingLazyColumnState(initialAnchorIndex, initialAnchorOffset)
    
    if (rememberViewport) M3eListPositionKeeper(state, native)
    val transformMode = if (AppearancePrefs.lowPerformanceMode) M3eListMode.SINK else mode
    val spec = rememberReadableTransformationSpec(comments = mode == M3eListMode.COMMENTS)
    DisposableEffect(state, native) {
        nativeLists[state] = native
        onDispose { if (nativeLists[state] === native) nativeLists.remove(state) }
    }
    // 仅关闭 Wear 触感仍会让内置处理器先消费事件。自定义表冠直接驱动同一个列表状态，
    // 显式传 null 也避免没有 Wear SDK 的系统初始化默认触感实现。
    val useNativeRotary = com.netmusiclite.data.DeviceCompat.useNativeWearRotary
    val rotaryBehavior = null
    val rotaryModifier = if (userScrollEnabled && !useNativeRotary) {
        Modifier.requestFocusOnHierarchyActive().rotaryScrollableState(native).focusable()
    } else if (userScrollEnabled) {
        // 主：原生 rotaryScrollable（支持列表反向开关，触觉经 cnwearoverlay 接管）；
        // 兜底：只接未被主路径消费的 Activity / 原始滚轮事件，驱动真实 native 状态。
        Modifier.nativeWearRotaryScrollable(native)
            .rotaryActivityFallback(native)
    } else Modifier
    
    //   Wear M3 的 ScreenScaffold 用 ScrollInfoProvider.isScrollInProgress 决定「是否在滚动」，
    //   据此显示滑动进度条、把 TimeText 卷走。原生 rotaryScrollable 走 scroll 会话 ⇒ 该值为 true；
    //   而 OPPO/华为等用的自定义平滑管道是逐帧 dispatchRawDelta（没有 scroll 会话）⇒ 恒 false，
    //   于是表冠滚动时 Scaffold 误判 Idle、进度条自动隐藏。这里包一层 provider：
    //   只把「表冠活跃」并入 isScrollInProgress（**纯显示口径**），滚动本身仍由真实 state 提供，
    //   Material 组件只读真实进度做外观（空挂载思路不变）。
    val baseProvider = remember(native) { ScrollInfoProvider(native) }
    val crownAwareProvider = remember(baseProvider) {
        object : ScrollInfoProvider {
            override val isScrollAwayValid: Boolean get() = baseProvider.isScrollAwayValid
            override val isScrollable: Boolean get() = baseProvider.isScrollable
            override val isScrollInProgress: Boolean
                get() = baseProvider.isScrollInProgress || RotaryScrollActivity.active
            override val anchorItemOffset: Float get() = baseProvider.anchorItemOffset
            override val lastItemOffset: Float get() = baseProvider.lastItemOffset
        }
    }
    ScreenScaffold(
        modifier = modifier,
        scrollInfoProvider = crownAwareProvider,
        // 与「ScreenScaffold(scrollState = native)」的默认值保持一致：显式重挂同款进度条。
        scrollIndicator = { ScrollIndicator(native) },
    ) { padding ->
        
        val layoutDirection = LocalLayoutDirection.current
        val horizontalInset = if (edgeToEdge) 0.dp else maxOf(
            9.dp, 16.dp,
            extraPadding.calculateStartPadding(layoutDirection),
            extraPadding.calculateEndPadding(layoutDirection),
        )
        val safePadding = PaddingValues(
            start = horizontalInset,
            end = horizontalInset,
            top = if (edgeToEdge) 0.dp
            else maxOf(padding.calculateTopPadding(), extraPadding.calculateTopPadding()),
            bottom = maxOf(padding.calculateBottomPadding(), extraPadding.calculateBottomPadding()),
        )
        TransformingLazyColumn(state = native, modifier = Modifier.fillMaxSize().then(rotaryModifier), contentPadding = safePadding,
            verticalArrangement = Arrangement.spacedBy(if (mode == M3eListMode.COMMENTS) 4.dp else 5.dp), userScrollEnabled = userScrollEnabled,
            rotaryScrollableBehavior = rotaryBehavior) {
            if (!title.isNullOrBlank()) item(key = "m3e-heading") {
                if (transformMode != M3eListMode.WEAR || safeKeys.contains("m3e-heading")) {
                    // 禁形变模式：标题也不参与形变（否则列表头被压缩、顶部标题与首项贴死）
                    ListHeader(modifier = Modifier.fillMaxWidth(), transformation = null) { Text(title) }
                } else {
                    ListHeader(modifier = Modifier.fillMaxWidth().transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) { Text(title) }
                }
            }
            content(WearListScope(this, spec, transformMode, safeKeys))
        }
    }
}

@Composable
private fun M3eListPositionKeeper(state: LazyListState, native: TransformingLazyColumnState) {
    val savedIndex = rememberSaveable { mutableIntStateOf(0) }
    val savedOffset = rememberSaveable { mutableIntStateOf(0) }
    var userScrolled by remember { mutableStateOf(false) }

    // ① 回写：进入组合时对齐一次（native 可能已从 saveable 恢复、经典 state 还是 0），
    //    离开组合时补最后一次（用户滚到某处直接点歌离开，滚动停止事件可能已过）。
    DisposableEffect(native, state) {
        state.requestScrollToItem(native.anchorItemIndex, native.anchorItemScrollOffset)
        onDispose {
            val index = native.anchorItemIndex
            // 离开前补记最后一次位置（rememberSaveable 的保存顺序不保证在 onDispose 之后，
            // 但 native 自己的 Saver 也存了同一锚点，两条路互为兜底）
            if (native.layoutInfo.totalItemsCount > index) {
                savedIndex.intValue = index
                savedOffset.intValue = native.anchorItemScrollOffset
            }
            state.requestScrollToItem(index, native.anchorItemScrollOffset)
        }
    }

    // ② 滚动停止后回写 + 记忆
    LaunchedEffect(native, state) {
        snapshotFlow { native.isScrollInProgress || RotaryScrollActivity.drives(native) }.collect { scrolling ->
            if (scrolling) {
                userScrolled = true
            } else {
                state.requestScrollToItem(native.anchorItemIndex, native.anchorItemScrollOffset)
                if (userScrolled) {
                    val index = native.anchorItemIndex
                    if (native.layoutInfo.totalItemsCount > index) {
                        savedIndex.intValue = index
                        savedOffset.intValue = native.anchorItemScrollOffset
                    }
                }
            }
        }
    }

    // ③ 延迟恢复：只尝试一次
    LaunchedEffect(native) {
        val target = savedIndex.intValue
        val targetOffset = savedOffset.intValue
        if (target <= 0 && targetOffset <= 0) return@LaunchedEffect
        // native 自己已经从 saveable 恢复到同一位置（数据充足时常见）→ 无需再滚
        if (native.anchorItemIndex == target && native.anchorItemScrollOffset == targetOffset) {
            return@LaunchedEffect
        }
        val restored = withTimeoutOrNull(2000L) {
            snapshotFlow {
                native.layoutInfo.totalItemsCount to (native.isScrollInProgress || RotaryScrollActivity.drives(native))
            }
                .first { (total, scrolling) -> scrolling || total > target }
            !native.isScrollInProgress && !RotaryScrollActivity.drives(native)
        } ?: false
        if (restored) native.scrollToItem(target, targetOffset)
    }
}

@Composable
fun M3eRowCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    height: androidx.compose.ui.unit.Dp = 62.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 13.dp),
    content: @Composable RowScope.() -> Unit,
) {
    M3ePressSurface(modifier.fillMaxWidth(), enabled = onClick != null || onLongClick != null) {
    Card(onClick = onClick ?: {}, onLongClick = onLongClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = height),
        contentPadding = contentPadding, shape = MaterialTheme.shapes.large,
        transformation = LocalItemTransformation.current) {
        Row(Modifier.fillMaxWidth().heightIn(min = height), verticalAlignment = Alignment.CenterVertically, content = content)
    }
    }
}

@Composable
fun M3eIconCard(
    title: String,
    icon: ImageVector,
    subtitle: String?,
    modifier: Modifier,
    containerColor: androidx.compose.ui.graphics.Color? = null,
    onClick: () -> Unit,
) {
    val colors = if (containerColor == null) ButtonDefaults.filledTonalButtonColors() else {
        val ink = com.netmusiclite.ui.theme.onColorFor(containerColor)
        ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = ink,
            secondaryContentColor = ink,
            iconColor = ink,
        )
    }
    M3ePressSurface(modifier.fillMaxWidth()) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth(),
        colors = colors, transformation = LocalItemTransformation.current,
        icon = { Icon(icon, null) }, secondaryLabel = subtitle?.let { { Text(it, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 2) } },
        label = { Text(modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, text = title, maxLines = 2) })
    }
}

@Composable
fun M3eSongCard(song: Song, onClick: () -> Unit, modifier: Modifier = Modifier, isCurrent: Boolean = false,
    onLongClick: (() -> Unit)? = null, selectMode: Boolean = false, selected: Boolean = false,
    aliasHint: String? = null, trailing: (@Composable () -> Unit)? = null,
     
    revealPlayNext: Boolean = true) {
    

    val currentLongClick by rememberUpdatedState(onLongClick)
    var longPressFiredAt by remember { mutableStateOf(0L) }
    val longPressModifier = if (onLongClick == null) Modifier else Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            longPressFiredAt = 0L
            val slop = viewConfiguration.touchSlop
            val cancelled = withTimeoutOrNull(500L) {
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
                currentLongClick?.invoke()
            }
        }
    }
    com.netmusiclite.ui.components.SongPlayNextReveal(
        modifier = modifier,
        enabled = revealPlayNext && !selectMode,
        onAddNext = { com.netmusiclite.data.PlayerEngine.playNextInQueue(song) },
    ) { cardModifier ->
    M3ePressSurface(cardModifier.fillMaxWidth().then(longPressModifier)) {
    Button(onClick = {
        // 长按已触发 → 吞掉本次手势松手后补发的 onClick（旗标在下一次按下时由观察器清零）
        if (longPressFiredAt == 0L) onClick()
    },
        onLongClick = null,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceContainer.m3eSongSurface(),
            contentColor = MaterialTheme.colorScheme.onSurface),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        transformation = LocalItemTransformation.current) {
        SongCover(song, 40.dp, shape = MaterialTheme.shapes.small)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleSmall,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(song.artist, aliasHint).joinToString(" · "),
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (selectMode) Icon(if (selected) AppIcons.Check else AppIcons.Plus, if (selected) "已选择" else "未选择", modifier = Modifier.size(16.dp))
        else if (isCurrent) Icon(AppIcons.NowPlaying, "正在播放", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
        trailing?.invoke()
    }
    }
    }
}
