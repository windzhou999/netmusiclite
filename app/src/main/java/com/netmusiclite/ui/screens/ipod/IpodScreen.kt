package com.netmusiclite.ui.screens.ipod

import com.netmusiclite.ui.components.WatchLoading

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.netmusiclite.data.Song
import com.netmusiclite.ui.components.CenterHint
import com.netmusiclite.ui.components.CoverImage
import com.netmusiclite.ui.components.rotaryList
import com.netmusiclite.ui.components.nativeWearRotaryScrollable
import com.netmusiclite.ui.components.rotaryActivityFallback
import com.netmusiclite.ui.nav.NavMotionKind
import com.netmusiclite.ui.nav.NavMotionSpec
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.nav.navigateWithMotion
import com.netmusiclite.ui.nav.popBackStackSafely
import com.netmusiclite.ui.screens.ipod.coverflow.CoverFlow
import com.netmusiclite.ui.screens.ipod.coverflow.CoverFlowParams
import com.netmusiclite.ui.screens.ipod.coverflow.CoverFlowState
import com.netmusiclite.ui.screens.ipod.coverflow.rememberCoverFlowState
import kotlin.math.abs
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import com.netmusiclite.ui.components.RotaryScrollActivity
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun IpodCoverFlowScreen(
    nav: NavHostController,
    source: IpodSource,
    onExitRequest: (() -> Unit)? = null,
) {
    var picks by remember { mutableStateOf<List<IpodPick>>(emptyList()) }
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // 系统返回键（实体返回 / 华为式系统级右滑派发的 back）：m3e 下先播退出动画再 pop。
    // ⚠ 只在本层拦截：onExitRequest == null（经典主题）时禁用，交给 NavHost 原生 popExit。
    androidx.activity.compose.BackHandler(enabled = onExitRequest != null) {
        onExitRequest?.invoke()
    }

    // 「随机抽取」：每次进入都重新洗牌。
    // 为什么整个拉取都放 Default：网络/缓存 suspend 返回后，liked 这类上千首的 map（每首都要
    // 解析封面来源）+ shuffle 会一次性压在主线程上；挪到 Default 后首帧不被占住。
    LaunchedEffect(source) {
        loading = true
        val loaded = runCatching {
            withContext(Dispatchers.Default) {
                val page = loadIpodPickPage(source)
                page to page.picks.shuffled()
            }
        }.getOrNull()
        // 三次写在同一段无挂起代码里 → 同帧生效，只触发一次重组
        picks = loaded?.second.orEmpty()
        songs = loaded?.first?.songs.orEmpty()
        loading = false
    }

    // 点封面：歌曲来源 → 直接用该来源全集随机播放；歌单来源 → 先拉歌单曲目再随机起播。
    
    fun start(pick: IpodPick) {
        if (busy) return
        val direct = pick.song
        if (direct != null && songs.isNotEmpty()) {
            playIpodShuffled(songs, direct)
            nav.navigateWithMotion(Routes.PLAYER, NavMotionSpec(NavMotionKind.Pill))
            return
        }
        busy = true
        scope.launch {
            val list = pick.resolvedSongs()
            busy = false
            if (list.isEmpty()) return@launch
            playIpodShuffled(list, list.random())
            nav.navigateWithMotion(Routes.PLAYER, NavMotionSpec(NavMotionKind.Pill))
        }
    }

    Box(Modifier.fillMaxSize()) {
        when {
            // 数据未到：先出页面骨架（占位封面 + 进度），比整屏转圈体感快
            loading && picks.isEmpty() -> IpodLoadingSkeleton()
            picks.isEmpty() -> CenterHint(
                "暂时没有可抽取的封面\n检查登录态与网络后重进",
                Modifier.fillMaxSize(),
            )
            else -> IpodCoverFlowPage(
                source = source,
                picks = picks,
                onPick = ::start,
                // 上滑返回：m3e 先播退出转场再 pop；经典主题直接 pop（NavHost 自带 popExit）
                onBackHome = { if (onExitRequest != null) onExitRequest() else nav.popBackStackSafely() },
            )
        }
        if (busy) {
            WatchLoading(Modifier.align(Alignment.Center).size(28.dp))
        }
    }
}

 
@Composable
private fun IpodLoadingSkeleton() {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val coverSize = minOf(maxWidth, maxHeight) * .5f
        Box(
            Modifier
                .size(coverSize)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)),
        )
        WatchLoading(Modifier.size(26.dp), size = 26.dp)
    }
}

@Composable
private fun IpodCoverFlowPage(
    source: IpodSource,
    picks: List<IpodPick>,
    onPick: (IpodPick) -> Unit,
    onBackHome: () -> Unit,
) {
    // engine 的 remember 闭包只建一次，回调里改读 rememberUpdatedState 的快照，避免捕获旧值
    val picksRef = rememberUpdatedState(picks)
    val pickRef = rememberUpdatedState(onPick)
    val stateRef = remember { mutableStateOf<CoverFlowState?>(null) }
    val context = LocalContext.current
    // 「随机出现」：进页落点在这里一次定好（每次 picks 变化重掷一次），
    // 既作为 LazyRow 的初始列表位置（首帧就靠近随机卡，不闪第 0 张），
    // 也作为后面像素级居中的目标（见 BoxWithConstraints 里的 jumpToItem）。
    // 不放在 LaunchedEffect 里再掷：避免「先画第 0 张、再跳」的一帧闪烁。
    val initialCard = remember(picks) {
        if (picks.size > 1) Random.nextInt(picks.size) else 0
    }

    val state = rememberCoverFlowState(
        onItemClick = { index ->
            val list = picksRef.value
            if (index == stateRef.value?.nearestCoverIndex()) {
                list.getOrNull(index)?.let(pickRef.value)
            } else {
                stateRef.value?.scrollToItem(index.coerceIn(0, (list.size - 1).coerceAtLeast(0)))
            }
        },
        // 列表首尾各有一个 spacer（见 coverflow/CoverFlow.kt），列表下标 = 卡片下标 + 1
        initialIndex = initialCard + 1,
    )
    SideEffect { stateRef.value = state }

    
    // · 非小米 → 原生 rotaryScrollable 主通道（cnwearoverlay 接管）+ 自研惯性兜底；
    // · 小米 → 原自研平滑管道（rotaryList），保持原手感与方向不变。
    val nativeRotary = com.netmusiclite.data.DeviceCompat.useNativeWearRotary
    val rotaryModifier: Modifier = if (nativeRotary) {
        Modifier
            .nativeWearRotaryScrollable(state.lazyListState)
            .rotaryActivityFallback(state.lazyListState, onUserInput = state::cancelSnap)
    } else {
        Modifier.rotaryList(state.lazyListState, onUserInput = state::cancelSnap)
    }

    // dispatchRawDelta 不开启滚动会话，标题直接跟随实际布局，吸附同时观察表冠惯性。
    val centered = remember(state, initialCard) {
        derivedStateOf { state.nearestCoverIndex() ?: initialCard }
    }
    LaunchedEffect(state, picks) {
        snapshotFlow {
            state.lazyListState.isScrollInProgress || RotaryScrollActivity.drives(state.lazyListState)
        }.collectLatest { scrolling ->
            if (scrolling) return@collectLatest
            delay(130)
            val index = state.nearestCoverIndex() ?: return@collectLatest
            val distance = state.scrollDeltaToCenter(index + 1)
            if (abs(distance) > 3f) state.flingSnap(distance)
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .then(rotaryModifier)
            // 「上滑动直接返回主页」：竖直上滑超过阈值松手即回（覆盖层图标见页面底部）
            .pointerInput(source) {
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragCancel = { total = 0f },
                    onVerticalDrag = { _, dy -> total += dy },
                    onDragEnd = { if (total < -56.dp.toPx()) onBackHome() },
                )
            },
    ) {
        val coverSize = minOf(maxWidth, maxHeight) * .5f
        // 首帧几何：BoxWithConstraints 已经给出容器尺寸，换算成 px 直接交给 CoverFlow ——
        // 否则要等「首测 → onGloballyPositioned 回写 → 重组」一轮才组合列表项，进页随机位置
        // 只能第二帧生效，会先闪一下第 0 张。
        val initialFlowSize = with(LocalDensity.current) {
            IntSize(maxWidth.roundToPx(), maxHeight.roundToPx())
        }

        // 「随机出现」的像素级居中：初始列表位置只把随机卡摆到视口左缘附近（首帧不闪第 0 张），
        // 这里等 LazyRow 首帧布局完成后再瞬时对齐到正中，并预热其后几张封面。
        // 旧实现用带弹簧的 scrollToItem：从第 0 张动画滚到随机第 N 张 = 连续组合/解码
        // 几百张封面（「我喜欢」上千首时的进页卡顿主因）；瞬时定位只组合最终视口内的几张。
        LaunchedEffect(picks, state) {
            if (picks.size > 1) {
                snapshotFlow { state.lazyListState.layoutInfo.totalItemsCount }.first { it > 2 }
                state.jumpToItem(initialCard)
                

                delay(350)
                prewarmIpodCovers(
                    context = context,
                    picks = picks,
                    centerIndex = initialCard,
                    requestSizePx = coverSize.value.toInt() * 2,
                )
            }
        }

        CoverFlow(
            modifier = Modifier.fillMaxSize(),
            state = state,
            params = CoverFlowParams(),
            initialSize = initialFlowSize,
        ) {
            items(picks.size) { index ->
                CoverImage(
                    picks[index].cover,
                    coverSize,
                    Modifier.fillMaxSize(),
                    RoundedCornerShape(10.dp),
                )
            }
        }

        // 底部：小字号标题（完整显示优先）+ 上滑返回图标
        IpodBottomBar(
            scrollTitle = source == IpodSource.LIKED && com.netmusiclite.data.AppearancePrefs.isM3e,
            picks = picks,
            // 传 lambda 而不是当前值：centered 的读取发生在 IpodBottomBar 内部，
            // 滚动停稳换选中卡时只重组这一小段，不再带着整页（含 LazyRow）一起重组。
            centeredIndex = { centered.value },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

 
@Composable
private fun IpodBottomBar(
    scrollTitle: Boolean,
    picks: List<IpodPick>,
    centeredIndex: () -> Int,
    modifier: Modifier = Modifier,
) {
    val current = picks.getOrNull(centeredIndex())
    Column(
        modifier = modifier.padding(bottom = 10.dp, start = 30.dp, end = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (current != null) {
            Text(
                current.title,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 13.sp),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = if (scrollTitle) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier,
                maxLines = if (scrollTitle) 1 else 2,
                softWrap = !scrollTitle,
                overflow = if (scrollTitle) TextOverflow.Clip else TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Text(
                current.subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
        UpSwipeHint(
            Modifier.padding(top = 4.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

 
@Composable
private fun UpSwipeHint(modifier: Modifier = Modifier, color: androidx.compose.ui.graphics.Color) {
    Canvas(modifier.width(18.dp).height(10.dp)) {
        val stroke = 1.6.dp.toPx()
        val w = size.width
        val h = size.height
        val topY = h * .12f
        val bottomY = h * .88f
        val tipX = w / 2f
        drawLine(
            color = color.copy(alpha = .65f),
            start = Offset(w * .08f, bottomY),
            end = Offset(tipX, topY),
            strokeWidth = stroke, cap = StrokeCap.Round,
        )
        drawLine(
            color = color.copy(alpha = .65f),
            start = Offset(tipX, topY),
            end = Offset(w * .92f, bottomY),
            strokeWidth = stroke, cap = StrokeCap.Round,
        )
    }
}
