package com.netmusiclite.ui.components

import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.ui.nav.OverlayBackHandler
import com.netmusiclite.ui.theme.PlayAccent
import com.netmusiclite.ui.theme.PlaySongAccent
import com.netmusiclite.ui.theme.playLightTheme
import com.netmusiclite.ui.theme.PlayTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

internal object LinearSeekOverlay {

     
    var visible: Boolean by mutableStateOf(false)

    fun show() {
        visible = true
    }

    fun hide() {
        visible = false
    }
}

/* ==================== 外观参数 ==================== */

 
private const val BAR_WIDTH_RATIO = 0.86f

 
private val BAR_THICKNESS = 12.dp

 
private val BAR_HIT_HEIGHT = 56.dp

 
private const val EXIT_THRESHOLD_DP = 37f

 
private const val BACKDROP_DIM = 0.42f

private const val BACKDROP_DIM_LIGHT = 0.62f

 
private const val BACKDROP_TIMEOUT_MS = 300L

 
private const val BACKDROP_FADE_MS = 120

 
private const val EXIT_FADE_MS = 200L

 
private const val CLEAN_FRAMES = 2

private val READOUT_OFFSET_Y = 34.dp

@Composable
internal fun LinearSeekOverlayHost() {
    androidx.compose.runtime.DisposableEffect(PlayerEngine.current?.id) {
        onDispose { LinearSeekOverlay.hide() }
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var backdrop by remember { mutableStateOf<ImageBitmap?>(null) }
    // backdropReady：模糊底是否就绪（就绪前不画条，保证抓帧抓到干净底）
    var backdropReady by remember { mutableStateOf(false) }
    
    //   避免 AnimatedVisibility 的 LayoutNode 在页面转场同一帧被反复插入/移除。
    val overlayVisible = rememberStableVisibility(LinearSeekOverlay.visible)

    // 系统 back（含华为式被系统吃掉的右滑）：展示期间先关本浮层，不动导航
    OverlayBackHandler(enabled = overlayVisible) { LinearSeekOverlay.hide() }

    LaunchedEffect(overlayVisible) {
        if (!overlayVisible) {
            // 等退场动画放完再丢弃：退场期间继续显示上一张底图/长条
            delay(EXIT_FADE_MS)
            backdrop = null
            backdropReady = false
            return@LaunchedEffect
        }
        backdrop = null
        backdropReady = false
        // 抓帧期间整层透明；等两帧确保这一帧已上屏，避免把上一次浮层/压暗层截进底图
        repeat(CLEAN_FRAMES) { withFrameNanos { } }
        backdrop = withTimeoutOrNull(BACKDROP_TIMEOUT_MS) { captureBlurredBackdrop(ctx) }
        backdropReady = true
    }

    AnimatedVisibility(
        visible = overlayVisible,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(180)),
    ) {
        // 右滑退出（条外区域）：右向累计超过阈值松手 → 关闭，退场交给 AnimatedVisibility
        // 的 fadeOut。条的热区在更上层消费横向拖拽（seek），两层手势互不干扰。
        var swipeAccum by remember { mutableStateOf(0f) }
        val exitPx = with(androidx.compose.ui.platform.LocalDensity.current) {
            EXIT_THRESHOLD_DP.dp.toPx()
        }
        val contentAlpha by animateFloatAsState(
            targetValue = if (backdropReady) 1f else 0f,
            animationSpec = if (backdropReady) tween(BACKDROP_FADE_MS) else snap(),
            label = "seekContentAlpha",
        )
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = contentAlpha }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (swipeAccum >= exitPx) LinearSeekOverlay.hide()
                            swipeAccum = 0f
                        },
                        onDragCancel = { swipeAccum = 0f },
                    ) { change, amount ->
                        change.consume()
                        if (amount > 0f) swipeAccum += amount else swipeAccum = 0f
                    }
                },
        ) {
            // 1) 模糊底（抓帧 + 盒式模糊的位图，放大铺满）
            backdrop?.let { img ->
                Image(
                    bitmap = img,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            // 2) 压暗（按播放组明暗：深色压黑、浅色压白 —— 见 BACKDROP_DIM_LIGHT；
            //    条外的右滑手势也挂在这一层）
            Box(
                Modifier.fillMaxSize().background(
                    if (playLightTheme) Color.White.copy(alpha = BACKDROP_DIM_LIGHT)
                    else Color.Black.copy(alpha = BACKDROP_DIM)
                )
            )
            // 3) 长条（等模糊底就绪才画 —— 见上面抓帧顺序）
            if (backdropReady) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SeekBarContent()
                }
            }
        }
    }
}

@Composable
private fun SeekBarContent() {
    val durationMs = PlayerEngine.durationMs.coerceAtLeast(1L)
    // 拖动中的绝对进度（0..1）；null = 未拖动（跟播放位置走）
    var drag by remember { mutableStateOf<Float?>(null) }
    // 读播放位置（State）：显示期间每 500ms 刷新一次进度，浮层重组范围只有本组件
    val posMs = PlayerEngine.positionMs
    val fraction = drag ?: ((posMs.toFloat() / durationMs).coerceIn(0f, 1f))
    val displayMs = (fraction * durationMs).toLong().coerceAtLeast(0L)

    val light = playLightTheme
    // 轨道底色：浅色模糊底偏亮，白轨道会消失 —— 主题感知
    val trackColor = if (light) Color.Black.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.16f)
    // ⚠ 拖动状态在手势回调里要读最新值：Kotlin 属性委托闭包天然读委托，无需 rememberUpdatedState
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // ---- 条本体（含热区）：正好压屏幕中心，不受下方读数影响 ----
        Box(
            Modifier
                .width(screenWidthUiDp() * BAR_WIDTH_RATIO)
                .height(BAR_HIT_HEIGHT),
            contentAlignment = Alignment.Center,
        ) {
            // 点击和拖动覆盖整个热区，轨道仍然保持 12dp。
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(BAR_HIT_HEIGHT)
                    .pointerInput(durationMs) {
                        fun applyAt(x: Float) {
                            if (size.width > 0) drag = (x / size.width).coerceIn(0f, 1f)
                        }
                        detectHorizontalDragGestures(
                            onDragStart = { off -> applyAt(off.x) },
                            onDragEnd = {
                                // 松手落地一次 seek（拖动中不 seek，避免逐帧打断解码器）
                                drag?.let { PlayerEngine.seekTo((it * durationMs).toLong()) }
                                drag = null
                            },
                            onDragCancel = { drag = null },
                        ) { change, _ ->
                            change.consume()
                            applyAt(change.position.x)
                        }
                    }
                    // 点击定位：点条上任意处直接跳到该位置
                    .pointerInput(durationMs) {
                        detectTapGestures { off ->
                            if (size.width > 0) {
                                val f = (off.x / size.width).coerceIn(0f, 1f)
                                PlayerEngine.seekTo((f * durationMs).toLong())
                            }
                        }
                    }
                    .wrapContentHeight()
                    .height(BAR_THICKNESS)
                    .clip(RoundedCornerShape(50))
                    .background(trackColor),
            ) {
                
                // 主题色**（SongAccent），自定义风格跟壁纸（Accent）—— 与同页进度弧、
                // 歌词墨色同源，下面那条注释里的撕裂感就是这么消掉的
                val fill = if (com.netmusiclite.data.AppearancePrefs.playShowsWallpaper) {
                    PlayAccent
                } else {
                    PlaySongAccent
                }
                Box(
                    Modifier
                        .fillMaxWidth(fraction.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(fill),
                )
            }
        }
        // ---- 时间读数：往下让位，拖动时实时跟随 ----
        Text(
            formatMs(displayMs) + " / " + formatMs(durationMs),
            fontSize = 9.sp,
            color = PlayTextSecondary,
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = READOUT_OFFSET_Y),
        )
    }
}
