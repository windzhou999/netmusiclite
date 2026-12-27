package com.netmusiclite.ui.components

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.netmusiclite.data.AppearancePrefs
import com.netmusiclite.data.M3eBackgroundStyle
import com.netmusiclite.data.BackgroundStore
import com.netmusiclite.data.CoverBackdrop
import com.netmusiclite.data.CoverBackdropLayer
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.ThemeMode
import com.netmusiclite.data.dominantColorOf
import com.netmusiclite.ui.theme.Bg
import com.netmusiclite.ui.theme.isLightTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.pow
import kotlin.math.sqrt

object SongAmbient {
    

    private fun base(): Color =
        if (com.netmusiclite.ui.theme.isLightTheme) Color(0xFFEFEFF3) else Color(0xFF0A0A0C)

    

    fun colorFor(light: Boolean): Color {
        val b = if (light) Color(0xFFEFEFF3) else Color(0xFF0A0A0C)
        val c = rawColor ?: return b
        return lerp(c, b, if (light) 0.86f else 0.75f)
    }

    var color by mutableStateOf(Color(0xFF0A0A0C))
        private set

    

    var rawColor by mutableStateOf<Color?>(null)
        private set

    suspend fun pull(model: Any?) {
        val b = base()
        if (model == null) {
            color = b
            return
        }
        val c = withContext(Dispatchers.IO) {
            runCatching {
                val req = ImageRequest.Builder(AppContextHolder.app).data(model).size(64).allowHardware(false).build()
                (AppContextHolder.app.imageLoader.execute(req).drawable as? BitmapDrawable)?.bitmap
                    ?.let { dominantColorOf(it, Bg) }
            }.getOrNull()
        }
        // 封面网络/解码失败：保留上一首颜色（不退默认），快速切歌不再“失效”
        // 浅色主题插值系数加大到 0.86：浅底上需要更弱的彩度才不刺眼
        if (c != null) {
            rawColor = c
            color = lerp(c, b, if (com.netmusiclite.ui.theme.isLightTheme) 0.86f else 0.75f)
        }
    }
}

 
object AppContextHolder {
    @Volatile
    lateinit var app: android.content.Context
}

@Composable
fun ambientSurfaceColor(): Color {
    
    //   评论页不在 AMBIENT_SURFACE_ROUTES 里，导航一开始路由就切换 ⇒ active 立刻翻 false。
    //   旧实现 !active 分支把页面自身底无脑翻成不透明环境色：封面模糊风格下页面本是透明的
    //   （底由全局背景层画），这一翻 = 滑出中的播放页整页渐变成黑（深色主题），就是黑屏来源。
    
    //   离场途中透出的仍是同一张全局底（模糊封面 / 壁纸），与右滑跟手半透明、转场缝隙的
    //   既有口径一致。取色风格原两个分支同值（环境色），合并后行为不变。
    val target = when {
        AppearancePrefs.isM3e -> Color.Transparent
        AppearancePrefs.coverBackground -> Color.Transparent
        AppearancePrefs.playerCover && AmbientSurface.route == com.netmusiclite.ui.nav.Routes.PLAYER -> Color.Transparent
        AppearancePrefs.coverBlurStyle -> Color.Transparent
        AppearancePrefs.playShowsWallpaper -> Color.Transparent
        else -> SongAmbient.color
    }
    // 220ms：颜色动画每帧触发含背景色的节点重绘，W5 上 450ms 的重绘窗口在切歌瞬间可感拖尾
    return animateColorAsState(target, tween(220), label = "ambientSurface").value
}

object AmbientSurface {
    var active by mutableStateOf(false)

     
    var route: String? by mutableStateOf(null)

     
    val onLyricsPage: Boolean
        get() = route == com.netmusiclite.ui.nav.Routes.LYRICS
}

internal fun backdropScrim(luminance: Float, light: Boolean): Color =
    if (light) {
        val target = CoverBackdrop.LIGHT_TARGET
        val cT = target.pow(1f / 2.2f)
        val cL = luminance.coerceIn(0f, 1f).pow(1f / 2.2f)
        val a = if (cL >= cT) 0f else ((cT - cL) / (1f - cL)).coerceAtMost(0.72f)
        Color.White.copy(alpha = a)
    } else {
        val target = CoverBackdrop.DARK_TARGET
        val a = (1f - (target / luminance.coerceAtLeast(0.0005f)).pow(1f / 2.2f)).coerceIn(0f, 0.9f)
        Color.Black.copy(alpha = a)
    }

/*
 * 切歌等待期（★ 2026-11-29 用户口径「切换歌曲未加载出下一张背景时保留上一张的背景效果」）：
 * 新歌的底图还没到库（封面解码 / 网络下载中）时，**保留上一张底图继续显示**，不再限时收回。
 *
 * 旧实现到此最多再挂 900ms，到点淡出回环境色底、新底到了再淡入 —— 未下载歌曲的封面
 * 要走网络，经常超过这个窗口，就是用户看到的「切歌有概率闪一下」；流动开着时更糟：
 * 收回瞬间 flowEnabled 翻 false，底还会从流动帧（旋转 + 1.38x 放大）跳成静止裁切帧，
 * 取景突变主要露在屏幕边缘（用户口径「边缘细微」）。
 * 现在只有「新歌根本没有封面源（空 model）」或「离开播放器组」才收回；新底到库由
 * Crossfade 交叉淡化接上，底层的流动全程连续（见 CoverBlurBackdropLayer 的 shown）。
 */

private const val FLOW_PERIOD_A_MS = 17_284
private const val FLOW_PERIOD_B_MS = 22_839

private const val FLOW_SPIN_MS = 51_400

private const val FLOW_RANGE_SCALE = 1.35f

 
private const val FLOW_BASE_SCALE_BOTTOM = 1.38f
private const val FLOW_BASE_SCALE_TOP = 1.48f

private fun flowSquareBaseScale(w: Float, h: Float, top: Boolean): Float {
    val fallback = if (top) FLOW_BASE_SCALE_TOP else FLOW_BASE_SCALE_BOTTOM
    if (w <= 0f || h <= 0f) return fallback
    // 与 Draw 里的 dx/dy 同源：比例 × FLOW_RANGE_SCALE（底层 0.06/0.03，顶层 0.07/0.05）
    val tx = (if (top) 0.07f else 0.06f) * FLOW_RANGE_SCALE
    val ty = (if (top) 0.05f else 0.03f) * FLOW_RANGE_SCALE
    // 呼吸幅度（与 Draw 里的 ±0.05/±0.06 × FLOW_RANGE_SCALE 一致）
    val breath = (if (top) 0.06f else 0.05f) * FLOW_RANGE_SCALE
    val a = (0.5f + tx) * w
    val b = (0.5f + ty) * h
    val need = 2f * sqrt(a * a + b * b) / minOf(w, h)
    return need + breath + 0.01f
}

private const val FLOW_FRAME_INTERVAL_MS = 41L

internal class CoverFlowClockState {
    private val _elapsedMs = mutableLongStateOf(0L)
    val elapsedMsState: State<Long> get() = _elapsedMs

    private var activeConsumers by mutableIntStateOf(0)
    val hasActiveConsumers: Boolean get() = activeConsumers > 0

    fun register() {
        activeConsumers += 1
    }

    fun unregister() {
        activeConsumers = (activeConsumers - 1).coerceAtLeast(0)
    }

    fun advance(deltaMs: Long) {
        if (deltaMs > 0L) {
            _elapsedMs.longValue += deltaMs
        }
    }
}

private suspend fun runCoverFlowClockLoop(clock: CoverFlowClockState) {
    var lastMs = android.os.SystemClock.uptimeMillis()
    while (kotlin.coroutines.coroutineContext.isActive) {
        delay(FLOW_FRAME_INTERVAL_MS)
        val now = android.os.SystemClock.uptimeMillis()
        val dt = (now - lastMs).coerceIn(0L, 200L)
        lastMs = now
        clock.advance(dt)
    }
}

private val LocalCoverFlowClock = compositionLocalOf<CoverFlowClockState?> { null }

// 退场与手势背景必须和全局底图同相位，否则缩小边缘会露出另一帧。
@Composable
internal fun CoverFlowClock(content: @Composable () -> Unit) {
    val clock = remember { CoverFlowClockState() }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var isStarted by remember(lifecycleOwner) {
        mutableStateOf(
            lifecycleOwner.lifecycle.currentState.isAtLeast(
                androidx.lifecycle.Lifecycle.State.STARTED,
            ),
        )
    }
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_START -> isStarted = true
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> isStarted = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val isWindowFocused = LocalWindowInfo.current.isWindowFocused
    val running = isStarted && isWindowFocused && clock.hasActiveConsumers
    LaunchedEffect(clock, running) {
        if (running) runCoverFlowClockLoop(clock)
    }
    CompositionLocalProvider(LocalCoverFlowClock provides clock, content = content)
}

@Composable
private fun CoverBlurBackdropLayer(active: Boolean, coverModel: Any?, allowLight: Boolean = false) {
    // Forget the previous-song/crossfade image as well as the singleton's current image.
    if (CoverBackdrop.uiHidden) return
    
    //   圆屏仍走 1.38 / 1.48 原值，一个像素不动。
    val roundScreen = isRoundScreen()
    // A cached light classic backdrop must not flash behind Material's light text.
    
    //   （LyricsScreen 的 lyricVeilAlpha）。旧行为在封面偏亮时把整张模糊底撤掉，
    //   歌词页回落到环境色/纯黑，用户看到的就是「背景模糊主题没了」（主题不足）。
    //   其余页（播放页/更多页）维持原保护：m3e 的浅色文字压不住一张亮底。
    val current = CoverBackdrop.current?.takeUnless {
        AppearancePrefs.isM3e && it.light && !allowLight
    }
    val currentKey = CoverBackdrop.currentKey
    // 「库里这张底属不属于当前这首歌」：空 model（无封面）恒不属；否则比对取图 key
    // （切歌后新底没落库前 key 还是旧歌的 ⇒ false，进入下面的等待期）
    val belongs = current != null && coverModel != null &&
        !(coverModel is String && coverModel.isBlank()) &&
        currentKey == coverModel
    // 这首歌有没有可期待的封面源：空 model（本地歌封面还没提取出来 / 压根没封面）不等待 ——
    // 否则上一首的模糊底会永久粘在这首歌上。
    val coverExpected = coverModel != null && !(coverModel is String && coverModel.isBlank())
    // 最近一张到过库里的底：切歌等待期与退场淡出都靠它续命（终态由下面的 shown 收敛）
    var last by remember { mutableStateOf(current) }
    LaunchedEffect(current) { if (current != null) last = current }
    
    //   新歌的底还没落库（未下载歌曲的封面要走网络，经常超过旧的 900ms 宽限窗）时，
    //   旧底继续原样显示、流动继续跑，新底到库由 Crossfade 交叉淡化接上。
    //   旧实现「宽限到点收回」= 底先淡出到环境色、新图到了再淡入，就是切歌闪屏的来源；
    //   收回瞬间 flowEnabled 还会翻 false，底从流动帧（旋转 + 1.38x 放大）跳成静止裁切帧，
    //   取景突变主要露在屏幕边缘。现在只有离开播放器组 / 新歌没有封面源才收回。
    val shown = when {
        !active -> null
        belongs -> current
        coverExpected -> last
        else -> null
    }
    // Visibility owns a permanent image layer. Never crossfade the image to null on a route
    // change: retain its bitmap and fade the entire image+scrim together, including an
    // interrupted exit. Image replacement and route visibility have independent timelines.
    val image = shown ?: current ?: last
    val visibilityState = animateFloatAsState(
        targetValue = if (shown != null) 1f else 0f,
        animationSpec = tween(420, easing = LinearEasing),
        label = "coverBlurVisibility",
    )
    val visibility by visibilityState

    // 流动要求「底还在画」：shown != null 是常规情况；退场淡出的 420ms 里 shown 已为 null
    // 但可见度还没到 0，这期间必须继续流动 —— 否则底会从流动帧（旋转 + 放大）跳回静止
    // 裁切帧，边缘先闪一道。淡到全透明后 derivedStateOf 翻 false（只在阈值翻转时通知，
    // 不逐帧重组），时钟订阅注销，后台/非流光页零帧率消耗。
    val layerVisible by remember(visibilityState) {
        derivedStateOf { visibilityState.value > 0.001f }
    }
    val flowEnabled = !AppearancePrefs.lowPerformanceMode && AppearancePrefs.coverBlurFlow &&
        (shown != null || (image != null && layerVisible))
    val sharedClock = LocalCoverFlowClock.current
    val fallbackClock = remember { CoverFlowClockState() }
    val clock = sharedClock ?: fallbackClock
    DisposableEffect(clock, flowEnabled) {
        if (!flowEnabled) return@DisposableEffect onDispose { }
        clock.register()
        onDispose { clock.unregister() }
    }
    // 独立预览或测试环境未包裹 CoverFlowClock 时的局部兜底驱动
    val isWindowFocused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(sharedClock, fallbackClock, flowEnabled, isWindowFocused) {
        if (sharedClock == null && flowEnabled && isWindowFocused) {
            runCoverFlowClockLoop(fallbackClock)
        }
    }
    val elapsedMsState = clock.elapsedMsState

    // Keep this node mounted even before a slow cover arrives, so its first appearance
    // also animates. On exit the cached image remains attached at zero opacity.
    Crossfade(
        targetState = image,
        modifier = Modifier.fillMaxSize().graphicsLayer { alpha = visibility },
        animationSpec = tween(420),
        label = "coverBlurBackdrop",
    ) { layer ->
        if (layer != null) {
            if (flowEnabled) {
                Canvas(modifier = Modifier.fillMaxSize().clipToBounds()) {
                    
                    //   失效（invalidate draw），不触发任何 composition 重组。
                    //   淡出到完全透明时直接跳过两次 drawImage（仍在 Draw 阶段读，不回升重组）。
                    if (visibility <= 0.001f) return@Canvas
                    val elapsedMs = elapsedMsState.value
                    val twoPi = (2.0 * PI).toFloat()
                    val phaseA = ((elapsedMs % FLOW_PERIOD_A_MS).toFloat() / FLOW_PERIOD_A_MS) * twoPi
                    val phaseB = ((elapsedMs % FLOW_PERIOD_B_MS).toFloat() / FLOW_PERIOD_B_MS) * twoPi
                    
                    //   位移/缩放全部是 phase 的整谐波 ⇒ 任何周期回绕处位置与速度都连续，
                    //   不会再有「6 秒突变一次」。
                    val spin = ((elapsedMs % FLOW_SPIN_MS).toFloat() / FLOW_SPIN_MS) * twoPi
                    val dstSize = IntSize(
                        size.width.toInt().coerceAtLeast(1),
                        size.height.toInt().coerceAtLeast(1),
                    )
                    // 底层：放大 1.38x 防旋转露边 + 缓慢公转漂移与微旋
                    
                    //   纵向漂移用 sin(phaseA)（整谐波，单边幅度取半 ⇒ 总行程与原 sin(phaseA/2) 相同）。
                    val r = FLOW_RANGE_SCALE
                    
                    //   圆屏保持 1.38 原值。每帧只多一次 sqrt，远低于 drawImage 本身的开销。
                    val base1 = if (roundScreen) {
                        FLOW_BASE_SCALE_BOTTOM
                    } else {
                        flowSquareBaseScale(size.width, size.height, top = false)
                    }
                    val scale1 = base1 + 0.05f * r * sin(phaseA)
                    val dx1 = size.width * 0.06f * r * cos(phaseA)
                    val dy1 = size.height * 0.03f * r * sin(phaseA)
                    val rot1 = spin * 180f / PI.toFloat()

                    withTransform({
                        translate(left = dx1, top = dy1)
                        rotate(degrees = rot1, pivot = center)
                        scale(scaleX = scale1, scaleY = scale1, pivot = center)
                    }) {
                        drawImage(
                            image = layer.image,
                            dstSize = dstSize,
                            filterQuality = FilterQuality.Low,
                        )
                    }

                    // 顶层：反向错相流体叠加，营造柔和交融感
                    
                    //   前者在 0 / 2π 处是 +1 / -1，每圈回绕都会让顶层竖直跳 2 倍幅度，
                    //   正是「突变」的另一个来源；现在回绕处连续。
                    val base2 = if (roundScreen) {
                        FLOW_BASE_SCALE_TOP
                    } else {
                        flowSquareBaseScale(size.width, size.height, top = true)
                    }
                    val scale2 = base2 + 0.06f * r * cos(phaseB)
                    val dx2 = -size.width * 0.07f * r * sin(phaseB)
                    val dy2 = size.height * 0.05f * r * sin(phaseB)
                    val rot2 = -(spin * 180f / PI.toFloat())

                    withTransform({
                        translate(left = dx2, top = dy2)
                        rotate(degrees = rot2, pivot = center)
                        scale(scaleX = scale2, scaleY = scale2, pivot = center)
                    }) {
                        drawImage(
                            image = layer.image,
                            dstSize = dstSize,
                            alpha = 0.42f,
                            filterQuality = FilterQuality.Low,
                        )
                    }
                }
            } else {
                Image(
                    bitmap = layer.image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            
            //   明暗对调时成图与全局主题相反（见 CoverBackdropLayer.light）。
            
            val scrim = remember(layer) { backdropScrim(layer.luminance, layer.light) }
            if (scrim.alpha > 0.01f) {
                Box(Modifier.fillMaxSize().background(scrim))
            }
        }
    }
}

private fun coverBlurGlobal(active: Boolean = AmbientSurface.active): Boolean {
    if (AppearancePrefs.isM3e) return !active &&
        !AppearancePrefs.m3eBackgroundPlayerOnly &&
        AppearancePrefs.m3eBackgroundStyle == M3eBackgroundStyle.COVER_BLUR
    if (active) return false
    return AppearancePrefs.coverBlurOuter ||
        (AppearancePrefs.coverBlurStyle && !BackgroundStore.ready)
}

internal val LocalHomeGlass = androidx.compose.runtime.staticCompositionLocalOf { false }

internal fun wallpaperShown(active: Boolean = AmbientSurface.active): Boolean =
    !AppearancePrefs.isM3e && !AppearancePrefs.coverBackground && BackgroundStore.ready &&
        (!active || AppearancePrefs.playShowsWallpaper) &&
        !coverBlurGlobal(active)

private fun coverBlurOnNow(active: Boolean = AmbientSurface.active): Boolean =
    (active && AppearancePrefs.coverBlurStyle) || coverBlurGlobal(active)

internal fun darkCardCoverBlur(): Boolean =
    !AppearancePrefs.isM3e && !com.netmusiclite.ui.theme.isLightTheme && !BackgroundStore.ready &&
        AppearancePrefs.coverBlurStyle

internal fun coverBlurSampleImage(active: Boolean = AmbientSurface.active): ImageBitmap? =
    if (coverBlurOnNow(active) || darkCardCoverBlur() ||
        (AppearancePrefs.isM3e && AppearancePrefs.m3eBackgroundStyle != M3eBackgroundStyle.BLACK))
        CoverBackdrop.current?.glassImage
    else null

internal fun coverBackdropNeeded(): Boolean =
    if (AppearancePrefs.isM3e) {
        
        //   所以人在歌词页时即使背景样式不是封面模糊也要把这张底算出来。
        AppearancePrefs.m3eBackgroundStyle != M3eBackgroundStyle.BLACK ||
            AmbientSurface.onLyricsPage
    } else coverBlurOnNow() || AppearancePrefs.mode == ThemeMode.COVER_BLUR || darkCardCoverBlur()

@Composable
fun PrepareNcmBackground() {
    val song = PlayerEngine.current
    val ctx = LocalContext.current
    remember { AppContextHolder.app = ctx.applicationContext }
    // 取色源与封面同源（已下载用落盘文件，断网也能取色；设备本地歌解析为媒体库 Uri，
    // 旧版直接把 local:// 串丢给取色必然失败、环境色永远是上一首——顺带修掉）
    val coverModel = songCoverModel(song)
    
    //   m3e 分支以前是「画一块黑底 + return」——SongAmbient.pull 永远不执行 ⇒ rawColor 恒 null
    //   ⇒ Theme.kt 的 EffectiveSeed 永远回落预设种子色 ⇒ M3eTheme 的 primary/secondary/
    
    //   取色始终在背景风格分支之前执行：纯黑背景下主题色也随歌曲封面实时变化。
    LaunchedEffect(song?.id, coverModel, com.netmusiclite.ui.theme.isLightTheme) {
        SongAmbient.pull(coverModel)
    }
    // 封面模糊底图：只在「封面模糊风格 + 站在播放器组」时取 —— 其余风格完全不付
    // 这份解码 + 模糊成本（切回该风格再进播放器组时现算，一次几毫秒）。
    // 判据与 AppRoot 启动预取（coverBackdropNeeded）同源，见其注释。
    
    //   决定，所以任何播放页面风格下都要这张底 —— 只取它的 rawLuminance 做判据，
    //   不参与显示（显示仍只由上面的 coverBlurOn 决定，取色/自定义风格不被改变）。
    
    //   （= 底图在显示 ∪ 外观模式=封面模糊 ∪ 深色主题无壁纸要当卡片取样底）。
    //   旧版在这里自己拼 `coverBlurOn || autoTone`，漏掉「深色 + 无壁纸」那一档 ——
    
    val needBackdrop = coverBackdropNeeded()
    val uiHidden = CoverBackdrop.uiHidden
    val trimGeneration = CoverBackdrop.trimGeneration
    // 主题也是 key：曝光归一的目标亮度随明暗主题不同，换主题必须重算底图。
    
    //   旧 key 不重跑，pull 的「切歌必重取」时序保障就断了 —— 用 song.id 兜住
    //   （bug③：切歌后歌词页仍是上一首的模糊效果）。
    
    //   （pull 的重复判定也加了强度，两处配合才不会把新图当旧图丢掉）。
    LaunchedEffect(song?.id, coverModel, needBackdrop, uiHidden, trimGeneration, AppearancePrefs.interfaceStyle, com.netmusiclite.ui.theme.isLightTheme,
        AppearancePrefs.coverBlurToneFlip, AppearancePrefs.coverBlurFlow, AppearancePrefs.coverBlurStrength) {
        if (needBackdrop && !uiHidden) CoverBackdrop.pull(ctx, coverModel, com.netmusiclite.ui.theme.isLightTheme)
    }
}

@Composable
fun AppBackground(
    modifier: Modifier = Modifier,
    route: String? = null,
    prepareResources: Boolean = true,
) {
    if (prepareResources) PrepareNcmBackground()
    val ctx = LocalContext.current
    val coverModel = songCoverModel(PlayerEngine.current)
    val pageRoute = route ?: AmbientSurface.route
    val active = if (route == null) AmbientSurface.active else
        route == com.netmusiclite.ui.nav.Routes.PLAYER ||
            route == com.netmusiclite.ui.nav.Routes.LYRICS ||
            route == com.netmusiclite.ui.nav.Routes.MORE
    val coverBlurOn = coverBlurOnNow(active)
    
    //   m3e 的歌词页在纯黑/取色背景样式下也铺这张**预模糊**封面底（CoverBackdrop 走
    //   Blurry 真高斯，API 26+；Android 11 / API 30 不依赖 RenderEffect），压暗目标由
    //   CoverBlurBackdropLayer 的 backdropScrim 统一归一化，歌词可读性按同亮度标定。
    val lyricsFrostOn = AppearancePrefs.isM3e && !AppearancePrefs.coverBackground && active &&
        pageRoute == com.netmusiclite.ui.nav.Routes.LYRICS
    // 显示自定义壁纸：设置了背景图，且当前不在播放器组，或用户在播放器组选了「自定义」。
    
    //   模糊层画在壁纸层之上本就会盖住它，这里直接把壁纸层关掉省一次全屏绘制；
    //   播放器组不受影响（coverBlurGlobal 已排除该场合）。
    val showImage = wallpaperShown(active)
    
    //   （模糊底图未就绪的窗口 / 无封面时露出的就是这层底，墨色已翻、底必须同向）；
    //   外围页与未开对调时走原 SongAmbient.color，零差异。进出播放器组由 220ms 颜色动画承接。
    val playToneFlipNow = AppearancePrefs.coverBlurToneFlip && active
    // Both themes use the same ambient-color transition and CoverBlurBackdropLayer below.
    // Material only selects the scope/style; its light foreground needs the dark exposure.
    
    val m3eBgApplies = !AppearancePrefs.m3eBackgroundPlayerOnly || active
    // m3e 中心柔光（可在 主题 → 背景样式 → 中心柔光 关掉），见 M3eCenterGlow。
    // 生效范围 =「本页底色实际是纯黑」的两种情形：
    //  ① 背景样式 = 纯黑（全 App）；
    //  ② 背景样式 = 取色 / 封面模糊，但开了「仅在播放器生效」—— 那么外围页（主页等）
    
    //     `!m3eBgApplies` 正好表示"本页不在生效范围内"，即底色走的是 Color.Black 那一支。
    
    //   纯黑档那个开关是隐藏的（黑底恒定），存量值可能是 true，叠了会让主页丢光。
    val m3eBlackGlow = !AppearancePrefs.lowPerformanceMode && AppearancePrefs.isM3e && com.netmusiclite.data.M3eGlowPrefs.enabled &&
        (AppearancePrefs.m3eBackgroundStyle == M3eBackgroundStyle.BLACK || !m3eBgApplies)
    val ambientBase = when {
        AppearancePrefs.isM3e -> {
            if (m3eBgApplies && AppearancePrefs.m3eBackgroundStyle != M3eBackgroundStyle.BLACK)
                SongAmbient.colorFor(light = false)
            else Color.Black
        }
        playToneFlipNow -> SongAmbient.colorFor(!com.netmusiclite.ui.theme.isLightTheme)
        else -> SongAmbient.color
    }
    
    //   420ms 是 m3e 目的地背景的配套值，m3e 保持不动。
    val base = animateColorAsState(
        if (showImage) Bg else ambientBase,
        tween(if (AppearancePrefs.isM3e) 420 else 220),
        label = "ambientBase",
    ).value
    Box(modifier.fillMaxSize().clipToBounds().drawWithContent {
        drawContent()
        val brightness = AppearancePrefs.backgroundBrightness
        if (brightness < 1f) drawRect(Color.Black, alpha = 1f - brightness)
        if (brightness > 1f) drawRect(Color.White, alpha = brightness - 1f)
    }.background(base)) {
        val useCover = AppearancePrefs.coverBackground && (!AppearancePrefs.isM3e || m3eBgApplies)
        val playerCover = AppearancePrefs.playerCover && pageRoute == com.netmusiclite.ui.nav.Routes.PLAYER
        if ((useCover || playerCover) && coverModel != null) {
            AsyncImage(
                model = remember(ctx, coverModel) {
                    ImageRequest.Builder(ctx).data(coverModel).size(560).allowHardware(false).build()
                },
                onSuccess = { result ->
                    (result.result.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap?.let {
                        PlayerCoverSample.publish(coverModel, it)
                    }
                },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
            val centerDim = playerCoverCenterDim()
            Box(Modifier.matchParentSize().drawWithCache {
                val gradient = Brush.radialGradient(
                    0f to Color.Black.copy(alpha = centerDim),
                    0.48f to Color.Black.copy(alpha = centerDim),
                    1f to Color.Black.copy(alpha = 0.86f),
                    radius = size.minDimension.coerceAtLeast(1f) / 2f,
                )
                onDrawBehind { drawRect(gradient) }
            })
            return@Box
        }
        
        //   画在纯黑底之上、壁纸 / 封面模糊层之下 —— 那两层在黑色底色下本来就不画，
        //   所以这一层是唯一的"底"，卡片之间的缝隙里透出的就是它。
        //   颜色走 [com.netmusiclite.ui.theme.Accent]（当前主题色，动态取色时跟随封面），
        //   换歌由 M3eCenterGlow 内部做 600ms 线性过渡。
        if (m3eBlackGlow) {
            M3eCenterGlow(com.netmusiclite.ui.theme.Accent)
        }
        if (BackgroundStore.ready) {
            // 图层随 showImage 淡入淡出（与环境色底交叉溶解），alpha=0 时整层跳过绘制
            val imgAlpha by animateFloatAsState(if (showImage) 1f else 0f, tween(220), label = "bgImgAlpha")
            if (imgAlpha > 0.01f) {
                Box(Modifier.matchParentSize().graphicsLayer { alpha = imgAlpha }) {
                    val bgBitmap = if (BackgroundStore.bgBlur > 0.01f) BackgroundStore.blurredBgImage else null
                    if (bgBitmap != null) {
                        // 背景模糊开启：画模糊底图（滑杆控制强度）
                        Image(
                            bitmap = bgBitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize(),
                        )
                    } else {
                        // 默认：清晰原图（按需解码防大图卡顿）
                        
                        //   932 是 2 倍冗余：4 倍像素的解码 + GPU 纹理上传全挤在启动首次绘制那一下。
                        
                        
                        val bgVer = BackgroundStore.version
                        AsyncImage(
                            model = ImageRequest.Builder(ctx)
                                .data(BackgroundStore.file)
                                .memoryCacheKey("bg:${bgVer}")
                                .diskCacheKey("bg:${bgVer}")
                                .size(480)
                                .build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize(),
                        )
                    }
                    

                    val lyricsFrost = active && pageRoute == com.netmusiclite.ui.nav.Routes.LYRICS
                    val frostAlpha by animateFloatAsState(
                        if (lyricsFrost) 1f else 0f, tween(420), label = "lyricsFrost",
                    )
                    val frost = BackgroundStore.blurredImage
                    if (frostAlpha > 0.01f && frost != null) {
                        Image(
                            bitmap = frost,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .matchParentSize()
                                .graphicsLayer { alpha = frostAlpha },
                        )
                    }
                    // 压暗层：滑杆可调，兼顾玻璃质感与可读性
                    Box(Modifier.matchParentSize().background(Bg.copy(alpha = BackgroundStore.dim)))
                }
            }
        }
        // 封面模糊层（播放页面风格 = 封面模糊）：画在壁纸层之上、页面内容之下。
        // 传 coverModel：底图层据此判定「当前的底是不是这首歌的」—— 不是时保留旧底，
        
        // allowLight 只在歌词页开：那里有压暗遮罩兜底，亮底可以留下来（见 CoverBlurBackdropLayer）。
        key(CoverBackdrop.trimGeneration) {
            CoverBlurBackdropLayer(
                coverBlurOn || lyricsFrostOn,
                coverModel,
                allowLight = pageRoute == com.netmusiclite.ui.nav.Routes.LYRICS,
            )
        }
    }
}


@Composable
private fun M3eCenterGlow(color: Color) {
    // 换歌：线性过渡，避免"啪一下"换色（与封面模糊层 420ms 同一节奏量级）
    val animated by animateColorAsState(color, tween(600, easing = LinearEasing), label = "m3eGlow")
    // 色标只随颜色变化重建（动画期每帧一次；13 个 Pair 的小分配，静止时零成本）
    val stops = remember(animated) {
        Array(GLOW_STOP_POSITIONS.size) { i ->
            GLOW_STOP_POSITIONS[i] to animated.copy(alpha = GLOW_STOP_ALPHAS[i])
        }
    }
    // 抖动 tile：一次生成，失败（预览/无 Android 图形环境）就退化为「只有多色标」的旧观感
    val dither = remember { runCatching { buildGlowDitherTile() }.getOrNull() }
    Canvas(Modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height * 0.46f
        val radius = size.width * GLOW_RADIUS_RATIO
        drawRect(
            Brush.radialGradient(
                *stops,
                center = Offset(cx, cy),
                radius = radius,
            )
        )
        if (dither != null) {
            // 只抖动柔光圆内：圆外保持纯黑（1/255 的白在 OLED 纯黑区也是可避免的抬灰）
            val r = radius * 1.02f
            val clip = Path().apply {
                addOval(Rect(cx - r, cy - r, cx + r, cy + r))
            }
            clipPath(clip) {
                // 整像素平移 + FilterQuality.None ⇒ 1:1 平铺，噪声不会被双线性插值抹平
                var y = 0
                while (y < size.height.toInt()) {
                    var x = 0
                    while (x < size.width.toInt()) {
                        drawImage(
                            dither,
                            dstOffset = IntOffset(x, y),
                            filterQuality = FilterQuality.None,
                        )
                        x += dither.width
                    }
                    y += dither.height
                }
            }
        }
    }
}

 
private const val GLOW_RADIUS_RATIO = 0.62f

private val GLOW_STOP_POSITIONS = floatArrayOf(
    0.0000f, 0.0833f, 0.1667f, 0.2500f, 0.3333f, 0.4167f, 0.5000f,
    0.5833f, 0.6667f, 0.7500f, 0.8333f, 0.9167f, 1.0000f,
)

private val GLOW_STOP_ALPHAS = floatArrayOf(
    0.50000f, 0.44200f, 0.38124f, 0.32123f, 0.26525f, 0.21660f, 0.17740f,
    0.14334f, 0.11269f, 0.08428f, 0.05685f, 0.02915f, 0.00000f,
)

private val GLOW_BAYER8 = intArrayOf(
    0, 32, 8, 40, 2, 34, 10, 42,
    48, 16, 56, 24, 50, 18, 58, 26,
    12, 44, 4, 36, 14, 46, 6, 38,
    60, 28, 52, 20, 62, 30, 54, 22,
    3, 35, 11, 43, 1, 33, 9, 41,
    51, 19, 59, 27, 49, 17, 57, 25,
    15, 47, 7, 39, 13, 45, 5, 37,
    63, 31, 55, 23, 61, 29, 53, 21,
)

 
private const val GLOW_DITHER_TILE = 128

private fun buildGlowDitherTile(): ImageBitmap {
    val px = IntArray(GLOW_DITHER_TILE * GLOW_DITHER_TILE)
    var i = 0
    for (y in 0 until GLOW_DITHER_TILE) {
        val row = (y and 7) * 8
        for (x in 0 until GLOW_DITHER_TILE) {
            px[i++] = if (GLOW_BAYER8[row + (x and 7)] < 32) 0x01FFFFFF else 0x00000000
        }
    }
    return Bitmap.createBitmap(px, GLOW_DITHER_TILE, GLOW_DITHER_TILE, Bitmap.Config.ARGB_8888)
        .asImageBitmap()
}

