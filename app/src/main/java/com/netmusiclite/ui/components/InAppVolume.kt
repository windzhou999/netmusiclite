package com.netmusiclite.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.PixelCopy
import android.view.Window
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.netmusiclite.data.ImageBlur
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.ui.nav.OverlayBackHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt

object InAppVolume {
     
    var visible: Boolean by mutableStateOf(false)

    

    var fraction: Float by mutableStateOf(0f)

     
    val percent: Int get() = (fraction * 100f).roundToInt().coerceIn(0, 100)

     
    const val ENTER_DETENTS = 1.5f

     
    const val ENTER_IDLE_MS = 400L

     
    const val CROWN_DETENTS_FULL_RANGE = 18f

     
    const val HIDE_MS = 1300L

     
    internal var lastActiveAt: Long = SystemClock.uptimeMillis()

     
    internal var interacting: Boolean = false

     
    @Volatile
    private var maxVol = 15

     
    private var lastAppliedIndex = -1

    // 音量落地放到后台线程 + CONFLATED 队列：拖动事件只更新 UI 状态，
    // 不和 AudioManager 的 binder 调用抢主线程；积压时只保留最新档位。
    private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val volumeWrites = Channel<Int>(Channel.CONFLATED)

    init {
        writeScope.launch {
            for (index in volumeWrites) {
                val max = maxVol.coerceAtLeast(1)
                PlayerEngine.setVolumeFraction(
                    index.toFloat() / max,
                    android.media.AudioManager.FLAG_PLAY_SOUND,
                )
            }
        }
    }

     
    fun show() {
        if (!visible) syncFromAudio()
        lastActiveAt = SystemClock.uptimeMillis()
        visible = true
    }

    fun hide() {
        visible = false
        interacting = false
    }

     
    fun enter(initialDelta: Float) {
        if (!visible) syncFromAudio()
        push((fraction + initialDelta).coerceIn(0f, 1f))
    }

     
    fun nudge(delta: Float) {
        if (delta == 0f) return
        push((fraction + delta).coerceIn(0f, 1f))
    }

     
    fun setTo(f: Float) {
        push(f.coerceIn(0f, 1f))
    }

     
    fun beginDrag() {
        interacting = true
        lastActiveAt = SystemClock.uptimeMillis()
    }

    fun endDrag() {
        interacting = false
        lastActiveAt = SystemClock.uptimeMillis()
    }

     
    fun adjust(steps: Int) {
        if (steps == 0) return
        val max = PlayerEngine.maxVolume().coerceAtLeast(1)
        if (!visible) syncFromAudio()
        push((fraction + steps.toFloat() / max).coerceIn(0f, 1f))
    }

     
    private fun push(f: Float) {
        fraction = f
        lastActiveAt = SystemClock.uptimeMillis()
        val max = maxVol.coerceAtLeast(1)
        val index = (f * max + 0.5f).toInt().coerceIn(0, max)
        if (index != lastAppliedIndex) {
            lastAppliedIndex = index
            volumeWrites.trySend(index)
        }
        visible = true
    }

     
    private fun syncFromAudio() {
        maxVol = PlayerEngine.maxVolume().coerceAtLeast(1)
        fraction = PlayerEngine.volumeFraction().coerceIn(0f, 1f)
        lastAppliedIndex = (fraction * maxVol + 0.5f).toInt().coerceIn(0, maxVol)
    }
}

/* ==================== 外观参数（截图实测，改这里即可调外觀） ==================== */

 
private const val BAR_WIDTH_RATIO = 0.311f
private const val BAR_HEIGHT_RATIO = 0.691f

 
private const val TRACK_WHITE = 0.10f
private const val FILL_WHITE = 0.55f

 
private const val EXIT_THRESHOLD_DP = 37f

 
private const val BACKDROP_SIDE = 132
private const val BACKDROP_BLUR_RADIUS = 12
private const val BACKDROP_BLUR_PASSES = 3

 
private const val BACKDROP_DIM = 0.42f

 
private const val BACKDROP_TIMEOUT_MS = 300L

 
private const val AUTO_HIDE_POLL_MS = 100L

 
private const val EXIT_FADE_MS = 200L

 
private const val CLEAN_FRAMES = 2

@Composable
fun VolumeHost() {
    val ctx = LocalContext.current
    var backdrop by remember { mutableStateOf<ImageBitmap?>(null) }
    // backdropReady：模糊底是否已就绪（就绪前整层透明，保证抓帧抓到干净底）
    var backdropReady by remember { mutableStateOf(false) }
    
    //   每次翻转 AnimatedVisibility 都会增删一层 LayoutNode；与页面转场叠在一起时，
    //   Android 9 低端表上可能撞出「LayoutNode Owner 已清空仍被绘制」的崩溃。
    val overlayVisible = rememberStableVisibility(InAppVolume.visible)

    // 系统 back（含华为式被系统吃掉的右滑）：展示期间先关本浮层，不动导航
    OverlayBackHandler(enabled = overlayVisible) { InAppVolume.hide() }

    // 抓帧：只跟 visible 走。调节事件再多也不再取消它。
    LaunchedEffect(overlayVisible) {
        if (!overlayVisible) {
            // 等退场动画放完再丢弃：退场期间继续显示上一张底图/胶囊
            delay(EXIT_FADE_MS)
            backdrop = null
            backdropReady = false
            return@LaunchedEffect
        }
        backdrop = null
        backdropReady = false
        // 等「全透明浮层」这一帧真正上屏再抓（快速连开时上一轮浮层可能还在退场）
        repeat(CLEAN_FRAMES) { withFrameNanos { } }
        backdrop = withTimeoutOrNull(BACKDROP_TIMEOUT_MS) { captureBlurredBackdrop(ctx) }
        backdropReady = true
    }

    // 自动隐藏：不依赖 Compose 状态自增，按住胶囊期间也不收
    LaunchedEffect(InAppVolume.visible) {
        if (!InAppVolume.visible) return@LaunchedEffect
        while (InAppVolume.visible) {
            delay(AUTO_HIDE_POLL_MS)
            if (!InAppVolume.interacting &&
                SystemClock.uptimeMillis() - InAppVolume.lastActiveAt >= InAppVolume.HIDE_MS
            ) {
                InAppVolume.hide()
            }
        }
    }

    AnimatedVisibility(
        visible = overlayVisible,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(180)),
    ) {
        // 抓帧期间整层 alpha=0（不是不组合，而是不绘制），既不污染截图也不打断手势；
        // 底图就绪后 120ms 淡入。目标为 0 时必须 snap —— 快速连开时旧内容不能残留一帧。
        val contentAlpha by animateFloatAsState(
            targetValue = if (backdropReady) 1f else 0f,
            animationSpec = if (backdropReady) tween(120) else snap(),
            label = "volumeContentAlpha",
        )
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = contentAlpha }
                .pointerInput(Unit) {
                    // 右滑退出：右向累计超阈值松手 → 关闭；左滑清零（不穿透成「打开歌词页」）。
                    // 手势约定与 PlayerSeekOverlay 完全相同。
                    var accum = 0f
                    val exitPx = EXIT_THRESHOLD_DP.dp.toPx()
                    detectHorizontalDragGestures(
                        onDragStart = { accum = 0f },
                        onDragEnd = { if (accum >= exitPx) InAppVolume.hide() },
                        onDragCancel = { accum = 0f },
                    ) { change, amount ->
                        change.consume()
                        if (amount > 0f) accum += amount else accum = 0f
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
            // 2) 压暗（截图背景是中灰，底不压成死黑、也不让亮封面色透出来）
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = BACKDROP_DIM)))
            // 3) 胶囊（等模糊底就绪才画 —— 见上面抓帧顺序）
            if (backdropReady) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    VolumeBar()
                }
            }
        }
    }
}

@Composable
private fun VolumeBar() {
    val shape = RoundedCornerShape(50)
    // ⚠ 胶囊尺寸按「UI 坐标系屏宽/屏高」的比例算（screenWidthUiDp / screenHeightUiDp）：
    //   密度被 AppTheme 等比缩放后，LocalConfiguration.screenWidthDp 不再等于屏宽，
    //   直接乘比例会让胶囊在非 233dp 屏上偏小/偏大（见 Common.kt 的 screenWidthUiDp 注释）。
    val screenW = screenWidthUiDp()
    val screenH = screenHeightUiDp()
    var dragging by remember { mutableStateOf(false) }
    // 拖动中必须 snap：90ms 补间 = 手指已经在上面、白条还在后面追，观感就是「不跟手」。
    // 转冠/点击仍保留 90ms 平滑（离散增量需要一点过渡）。
    val fill by animateFloatAsState(
        targetValue = InAppVolume.fraction,
        animationSpec = if (dragging) snap() else tween(90),
        label = "volumeFill",
    )
    Box(
        modifier = Modifier
            .width(screenW * BAR_WIDTH_RATIO)
            .height(screenH * BAR_HEIGHT_RATIO)
            .clip(shape)
            .background(Color.White.copy(alpha = TRACK_WHITE))
            .pointerInput(Unit) {
                // 绝对定位：手指落在胶囊的哪个高度就是哪个档位（真·无极，无步进感）
                fun applyAt(y: Float) {
                    val h = size.height.toFloat()
                    if (h > 0f) InAppVolume.setTo(1f - y / h)
                }
                detectVerticalDragGestures(
                    onDragStart = { off ->
                        dragging = true
                        InAppVolume.beginDrag()
                        applyAt(off.y)
                    },
                    onDragEnd = {
                        dragging = false
                        InAppVolume.endDrag()
                    },
                    onDragCancel = {
                        dragging = false
                        InAppVolume.endDrag()
                    },
                ) { change, _ ->
                    change.consume()
                    applyAt(change.position.y)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // 从底部向上生长的填充
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(fill.coerceIn(0f, 1f))
                .background(Color.White.copy(alpha = FILL_WHITE)),
        )
        Icon(
            AppIcons.Volume,
            contentDescription = "音量",
            tint = Color.White,
            modifier = Modifier.size(26.dp),
        )
    }
}

/* ==================== 抓帧 + 模糊 ==================== */

internal suspend fun captureBlurredBackdrop(ctx: Context): ImageBitmap? {
    val win = ctx.findActivity()?.window ?: return null
    val shot = captureOnce(win) ?: return null
    return withContext(Dispatchers.Default) {
        runCatching {
            val small = ImageBlur.scaleToSide(shot, BACKDROP_SIDE)
            val blurred = ImageBlur.blur(small, BACKDROP_BLUR_RADIUS, BACKDROP_BLUR_PASSES)
            if (blurred !== small) small.recycle()
            if (shot !== small) shot.recycle()
            blurred.asImageBitmap()
        }.getOrNull()
    }
}

 
internal suspend fun captureOnce(window: Window): Bitmap? {
    val view = window.decorView ?: return null
    val w = view.width
    val h = view.height
    if (w <= 0 || h <= 0) return null
    if (android.os.Build.VERSION.SDK_INT < 26) {
        // 只绘制应用自己的视图，直接按目标尺寸取样，避免额外的全屏位图。
        if (Looper.myLooper() != Looper.getMainLooper() || !view.isAttachedToWindow) return null
        val scale = (BACKDROP_SIDE.toFloat() / maxOf(w, h)).coerceAtMost(1f)
        val small = runCatching {
            Bitmap.createBitmap(maxOf(1, (w * scale).toInt()), maxOf(1, (h * scale).toInt()), Bitmap.Config.ARGB_8888)
        }.getOrNull() ?: return null
        return runCatching {
            val canvas = android.graphics.Canvas(small)
            canvas.scale(small.width.toFloat() / w, small.height.toFloat() / h)
            view.draw(canvas)
            small
        }.getOrElse {
            small.recycle()
            null
        }
    }
    val bmp = runCatching { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) }.getOrNull() ?: return null
    return suspendCancellableCoroutine { cont ->
        try {
            PixelCopy.request(
                window,
                bmp,
                { result ->
                    if (result == PixelCopy.SUCCESS) {
                        if (cont.isActive) cont.resumeWith(Result.success(bmp)) else bmp.recycle()
                    } else {
                        bmp.recycle()
                        if (cont.isActive) cont.resumeWith(Result.success(null))
                    }
                },
                Handler(Looper.getMainLooper()),
            )
        } catch (t: Throwable) {
            bmp.recycle()
            if (cont.isActive) cont.resumeWith(Result.success(null))
        }
    }
}

internal fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}
