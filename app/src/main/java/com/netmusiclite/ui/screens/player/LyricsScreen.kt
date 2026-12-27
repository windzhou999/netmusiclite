package com.netmusiclite.ui.screens.player

import com.netmusiclite.ui.components.WatchLoading

import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.nav.popBackStackSafely

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import androidx.compose.ui.zIndex
import androidx.navigation.NavHostController
import com.netmusiclite.data.AppearancePrefs
import com.netmusiclite.data.BackgroundStore
import com.netmusiclite.data.CoverBackdrop
import com.netmusiclite.data.DownloadStore
import com.netmusiclite.data.ImageBlur
import com.netmusiclite.data.LocalLyricMatch
import com.netmusiclite.data.LocalLyricStore
import com.netmusiclite.data.LyricLine
import com.netmusiclite.data.parseYrc
import com.netmusiclite.data.brokenLyrics
import com.netmusiclite.data.mergeWords
import com.netmusiclite.data.LyricWord
import com.netmusiclite.data.MusicGateway
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.ui.components.CircularSideProgress
import com.netmusiclite.ui.components.SongAmbient
import com.netmusiclite.ui.components.SwipeBackFader
import com.netmusiclite.ui.components.ambientSurfaceColor
import com.netmusiclite.ui.components.findActivity
import com.netmusiclite.ui.components.lyricRotary
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.Bg
import com.netmusiclite.ui.theme.PlayAccent
import com.netmusiclite.ui.theme.PlaySongAccent
import com.netmusiclite.ui.theme.PlayTextPrimary
import com.netmusiclite.ui.theme.PlayTextSecondary
import com.netmusiclite.ui.theme.PlayToneScope
import com.netmusiclite.ui.theme.lyricInk
import com.netmusiclite.ui.theme.LyricTypography
import com.netmusiclite.ui.theme.onColorFor
import com.netmusiclite.ui.theme.playLightTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

private val LRC_REGEX = Regex("\\[(\\d{1,2}):(\\d{1,2})(?:[.:](\\d{1,3}))?\\]")

private val LyricGlide = CubicBezierEasing(0.28f, 0f, 0.22f, 1f)
private const val LYRIC_GLIDE_MS = 630

private const val LYRIC_DIM_NEAR = 0.48f   // d=1（相邻行）
private const val LYRIC_DIM_FAR = 0.36f    // 渐变下限
private const val LYRIC_DIM_SPAN = 4f      // 从 d=1 衰减到 d=5

private fun lyricBrightness(distance: Float): Float {
    val d = abs(distance)
    if (d <= 0.001f) return 1f
    if (d <= 1f) return 1f + (LYRIC_DIM_NEAR - 1f) * d
    val t = ((d - 1f) / LYRIC_DIM_SPAN).coerceIn(0f, 1f)
    val s = t * t * (3f - 2f * t)
    return LYRIC_DIM_NEAR + (LYRIC_DIM_FAR - LYRIC_DIM_NEAR) * s
}

private const val LYRIC_SCALE_INNER = 2f    // |d| ≤ 2：恒等变换，不缩放
private const val LYRIC_SCALE_OUTER = 4.5f  // |d| ≥ 4.5：收到缩放下限
private const val LYRIC_SCALE_DEPTH = 0.125f // 缩放下限 = 1 - 0.125 = 0.875

 
private fun lyricScaleAmount(distance: Float): Float {
    val d = abs(distance)
    if (d <= LYRIC_SCALE_INNER) return 0f
    if (d >= LYRIC_SCALE_OUTER) return 1f
    val t = (d - LYRIC_SCALE_INNER) / (LYRIC_SCALE_OUTER - LYRIC_SCALE_INNER)
    return t * t * (3f - 2f * t) // smoothstep
}

private const val LYRIC_STRETCH_PEAK = 0.052f
private const val LYRIC_STRETCH_ATTACK_MS = 190
private const val LYRIC_STRETCH_RELEASE_MS = 470

private const val LYRIC_ANCHOR_SNAP_LINES = 8f

private const val LYRIC_EDGE_CORE_PX = 16f
private val LYRIC_EDGE_SPREAD = 55.dp

 
private const val LYRIC_SWEEP_BAND = 0.9f
 
private const val LYRIC_SWEEP_BASE = 0.30f
 
private const val LYRIC_SWEEP_PEAK = 0.82f
 
private const val LYRIC_SWEEP_RADIUS = 0.42f
 
private const val LYRIC_SWEEP_FALLBACK_MS = 4000f
 
private const val LYRIC_SWEEP_MIN_MS = 600f
private const val LYRIC_SWEEP_MAX_MS = 12000f

private const val LYRIC_FOCUS_DIM = 0.10f
 
private const val LIGHT_BACKDROP_LUM = 0.5f

// ════════════════════════════════════════════════════════════════════════════

// ════════════════════════════════════════════════════════════════════════════

private const val LYRIC_VEIL_PEAK_CAP = 0.10f

private const val LYRIC_VEIL_MAX = 0.55f

private fun lyricVeilAlpha(peak: Float): Float {
    if (peak <= LYRIC_VEIL_PEAK_CAP) return 0f
    val cT = LYRIC_VEIL_PEAK_CAP.pow(1f / 2.2f)
    val cL = peak.coerceIn(0f, 1f).pow(1f / 2.2f)
    if (cL <= 0.0005f) return 0f
    return (1f - cT / cL).coerceIn(0f, LYRIC_VEIL_MAX)
}

@Composable
private fun LyricReadabilityVeil(styleNeedsVeil: Boolean, inkIsLight: Boolean) {
    val peak = CoverBackdrop.current?.peakLuminance ?: 0f
    val target = if (styleNeedsVeil && inkIsLight) lyricVeilAlpha(peak) else 0f
    
    val veil by animateFloatAsState(target, tween(360), label = "lyricVeil")
    LaunchedEffect(target) {
        if (target > 0.01f) {
            android.util.Log.d(
                "LyricsBackdrop",
                "veil=${(target * 100).roundToInt() / 100f} peak=$peak cap=$LYRIC_VEIL_PEAK_CAP",
            )
        }
    }
    if (veil > 0.002f) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = veil)))
    }
}

private const val LYRIC_HALO_ALPHA = 0.62f
 
private const val LYRIC_HALO_RADIUS = 2.5f
 
private const val LYRIC_HALO_FADE_FROM = 0.10f
private const val LYRIC_HALO_FADE_TO = 0.80f

 
private val LYRIC_HALO_RING: Array<Offset> = arrayOf(
    Offset(2.5f, 0f), Offset(1.77f, 1.77f), Offset(0f, 2.5f), Offset(-1.77f, 1.77f),
    Offset(-2.5f, 0f), Offset(-1.77f, -1.77f), Offset(0f, -2.5f), Offset(1.77f, -1.77f),
)

// ════════════════════════════════════════════════════════════════════════════
//  逐字数据只控制明暗；所有主题共用整行扫光
// ════════════════════════════════════════════════════════════════════════════
/*
 * 本段参数取自《歌词动画分析/分析报告.md》（Apple Music 安卓/macOS 逐帧逆解），
 * 有逐字数据时用于已唱/未唱明暗，所有主题均生效，与扫光开关独立。
 *
 * 逐字点亮：未唱部分以 0.36 基态亮度显示，按实际词时间连续过渡到 1.0；没有时间轴的歌词
 * 保留均分兜底，在线/本地存在真实逐字数据时优先使用真实起止时间。
 *
 * ★ 2026-10-07 用户口径（本次改造）：「删除封面模糊特有的歌词动画，与封面取色的动画同步」。
 *   行切换的弹簧（cubic-bezier(0.3,1.08,0.42,1) × 820ms，过冲 1–2%）与 0.4s 预启动
 *   （原报告 §二/§八 方案）整体删除 —— 820ms 弹簧收尾时锚点回吐过冲的那一下，正好是
 *   用户报的「切换完成后刚静止出现一次像素偏移」的来源；且单独一套切换时长也违背
 *   「两个风格观感一致」的期望。现在封面模糊与取色共用同一套切换动画
 *   （LyricGlide 630ms / 零过冲 / 190+470 拉伸，与另一份参考录屏逐帧反解对齐的那套）。
 *   译文透明度仍保留各背景风格的设定。
 *   （原「行模糊梯队」已于 2026-10-16 整体删除，理由见下方常量区注释。）
 */

private const val LYRIC_KARAOKE_DIM: Float = LyricsDisplayMetrics.UNSUNG_BRIGHTNESS

// Keep the unplayed part legible without lifting it almost to full opacity on cover art.
private const val LYRIC_UNSUNG_MIN_CONTRAST = 2.1f

private fun karaokeDimFor(backdrop: Color, ink: Color): Float {
    if (unsungContrast(backdrop, ink, LYRIC_KARAOKE_DIM) >= LYRIC_UNSUNG_MIN_CONTRAST) {
        return LYRIC_KARAOKE_DIM
    }
    var alpha = LYRIC_KARAOKE_DIM
    while (alpha < 1f) {
        alpha = (alpha + 0.02f).coerceAtMost(1f)
        if (unsungContrast(backdrop, ink, alpha) >= LYRIC_UNSUNG_MIN_CONTRAST) return alpha
    }
    return 1f
}

 
private fun unsungContrast(backdrop: Color, ink: Color, alpha: Float): Float {
    val mixed = Color(
        red = ink.red * alpha + backdrop.red * (1f - alpha),
        green = ink.green * alpha + backdrop.green * (1f - alpha),
        blue = ink.blue * alpha + backdrop.blue * (1f - alpha),
    )
    val lm = mixed.luminance()
    val lb = backdrop.luminance()
    return (maxOf(lm, lb) + 0.05f) / (minOf(lm, lb) + 0.05f)
}

 
private const val LYRIC_SUB_ALPHA_COVER = 0.50f

 
private val LYRIC_ROW_PAD_V = 3.dp
private val LYRIC_ROW_PAD_H = LyricsDisplayMetrics.ROW_PADDING_DP.dp

private const val LYRIC_ROW_BLUR_SIGMA = 1.6f
private const val LYRIC_ROW_BLUR_SCALE = 0.625f

private const val LYRIC_BLUR_FADE_FROM = 0.45f
private const val LYRIC_BLUR_FADE_TO = 1f

private fun lyricBlurAmount(distance: Float): Float {
    val d = abs(distance)
    if (d <= LYRIC_BLUR_FADE_FROM) return 0f
    if (d >= LYRIC_BLUR_FADE_TO) return 1f
    val t = (d - LYRIC_BLUR_FADE_FROM) / (LYRIC_BLUR_FADE_TO - LYRIC_BLUR_FADE_FROM)
    return t * t * (3f - 2f * t)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLyricSweep(
    drawOriginal: () -> Unit,
    base: Float,
    peak: Float,
    cx: Float,
    radius: Float,
    cy: Float = size.height / 2f,
    vScale: Float = 1f,
    

    revealMask: (() -> Unit)? = null,
) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return
    
    // 深色主题下字是亮色/彩色，白光扫过 = 提亮；浅色主题下字是深色，白光扫过 = 字形被洗亮，
    // 同样是「一道白光扫过去」的观感，而且比叠黑看得清楚得多（叠黑等于黑字上再叠黑，什么也看不见）。
    // ⚠ 浅色主题下这一层的**底噪**由调用方置 0（见 LyricRow 的 drawWithContent）——
    //   光带之外不去动深色字，避免把对比度抹平。
    val ink = Color.White
    val canvas = drawContext.canvas

    canvas.saveLayer(Rect(0f, 0f, w, h), Paint())
    drawOriginal()
    // ① 非透明像素全部染成光色（alpha 保留 ⇒ 字形边缘的抗锯齿不丢）
    drawRect(ink, blendMode = BlendMode.SrcIn)
    // ② 移动光斑遮罩：TileMode.Clamp ⇒ 光斑半径之外自动落在「底噪」那一档上，
    //    这正是参考图里「光晕之外还有一层淡底光」的观感，不需要额外再画一层。
    val brush = Brush.radialGradient(
        colors = listOf(
            Color.White.copy(alpha = peak),
            Color.White.copy(alpha = base + (peak - base) * 0.72f),
            Color.White.copy(alpha = base + (peak - base) * 0.26f),
            Color.White.copy(alpha = base),
        ),
        center = Offset(cx, cy),
        radius = radius,
    )
    if (vScale >= 0.999f) {
        drawRect(brush = brush, blendMode = BlendMode.DstIn)
    } else {
        
        // ⚠ 缩放后矩形必须**放大到覆盖整块图层**：否则被压缩的矩形之外根本没有绘制，
        //   DstIn 不作用 ⇒ 图层那片区域保持「全亮白剪影」，整行会闪成一块白 —— 见下面的 2h/vScale。
        canvas.save()
        // 以 cy 为轴压扁（Canvas 只提供 scale(sx, sy)，没有带 pivot 的重载 ⇒ 手动平移过去再拉回来）
        canvas.translate(0f, cy)
        canvas.scale(1f, vScale)
        canvas.translate(0f, -cy)
        drawRect(
            brush = brush,
            topLeft = Offset(0f, cy - h / vScale),
            size = androidx.compose.ui.geometry.Size(w, 2f * h / vScale),
            blendMode = BlendMode.DstIn,
        )
        canvas.restore()
    }
    // ③ 未到达进度的字把光擦干净（光只跟着字走）：再乘一层「逐字进度」遮罩。
    //    必须画**每一个**字（进度 0 的写成 0），不能只画已唱的那些 ——
    //    DstIn 是乘法，没画的区域会保留上一层的底噪光。
    revealMask?.invoke()
    canvas.restore()
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFocusDim(
    drawOriginal: () -> Unit,
    amount: Float,
) {
    val w = size.width
    val h = size.height
    if (amount <= 0.004f || w <= 0f || h <= 0f) {
        drawOriginal()
        return
    }
    val canvas = drawContext.canvas
    canvas.saveLayer(Rect(0f, 0f, w, h), Paint())
    drawOriginal()
    // SrcAtop = 目标色 × (1 - amount)，alpha 不变 —— 这才是「亮度压 10%」；
    
    drawRect(Color.Black.copy(alpha = amount), blendMode = BlendMode.SrcAtop)
    canvas.restore()
}

private fun lyricHaloAmount(d: Float): Float {
    val a = abs(d)
    return when {
        a <= LYRIC_HALO_FADE_FROM -> 1f
        a >= LYRIC_HALO_FADE_TO -> 0f
        else -> (LYRIC_HALO_FADE_TO - a) / (LYRIC_HALO_FADE_TO - LYRIC_HALO_FADE_FROM)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFocusHalo(
    drawOriginal: () -> Unit,
    color: Color,
    k: Float,
) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return
    val canvas = drawContext.canvas
    // 图层外扩：给膨胀轮廓留边，避免行边缘的晕被图层边界裁出硬边
    val pad = LYRIC_HALO_RADIUS + 2f
    canvas.saveLayer(Rect(-pad, -pad, w + pad, h + pad), Paint())
    drawOriginal()
    LYRIC_HALO_RING.forEach { o ->
        canvas.save()
        canvas.translate(o.x, o.y)
        drawOriginal()
        canvas.restore()
    }
    // 整层染成晕色（alpha 场保留 ⇒ 膨胀轮廓的边缘保持抗锯齿的柔）
    drawRect(color, blendMode = BlendMode.SrcIn)
    // 按强度整体淡出：k 是绘制期延迟读的连续量 ⇒「渐变出现/消失」就落在这一行
    drawRect(Color.White.copy(alpha = k), blendMode = BlendMode.DstIn)
    canvas.restore()
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCharProgressMask(
    words: List<LyricWord>,
    posMs: Float,
    layout: TextLayoutResult,
    left: Float,
    top: Float,
    skipOpaque: Boolean,
    alphaOf: (Float) -> Float,
) {
    val textLength = layout.layoutInput.text.length
    var offset = 0
    words.forEach { word ->
        val fraction = LyricsDisplayMetrics.wordProgress(
            startMs = word.startMs,
            durationMs = word.durationMs,
            positionMs = posMs,
        )
        val end = (offset + word.text.length).coerceAtMost(textLength)
        for (index in offset until end) {
            val characterProgress = (fraction * word.text.length - (index - offset)).coerceIn(0f, 1f)
            val alpha = alphaOf(characterProgress).coerceIn(0f, 1f)
            if (skipOpaque && alpha >= 0.999f) continue
            val box = layout.getBoundingBox(index)
            drawRect(
                Color.White.copy(alpha = alpha),
                topLeft = Offset(left + box.left, top + box.top),
                size = androidx.compose.ui.geometry.Size(box.width, box.height),
                blendMode = BlendMode.DstIn,
            )
        }
        offset = end
    }
}

 
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawKaraokeDim(
    drawOriginal: () -> Unit,
    words: List<LyricWord>,
    posMs: Float,
    layout: TextLayoutResult,
    left: Float,
    top: Float,
    dim: Float,
) {
    val canvas = drawContext.canvas
    canvas.saveLayer(Rect(0f, 0f, size.width, size.height), Paint())
    drawOriginal()
    drawCharProgressMask(
        words = words,
        posMs = posMs,
        layout = layout,
        left = left,
        top = top,
        skipOpaque = true,
    ) { progress -> LyricsDisplayMetrics.characterAlpha(progress, dim) }
    canvas.restore()
}

internal data class LoadedLyrics(
    val lines: List<LyricLine>,
    val translations: Map<Long, String>,
    val pronunciation: Map<Long, String>,
    val source: String?,
)

internal suspend fun loadLyrics(
    ctx: android.content.Context,
    song: com.netmusiclite.data.Song,
    includePronunciation: Boolean = true,
): LoadedLyrics {
    val sid = song.id
    var newLines = emptyList<LyricLine>()
    var newTrans = emptyMap<Long, String>()
    var newRomaMap = emptyMap<Long, String>()
    var newLyricFrom: String? = null
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        val local = DownloadStore.localLyric(sid)?.takeUnless {
            sid > 0 && brokenLyrics(it.first, song.durationMs)
        }
        if (local != null) {
            val l = local.first; val t = local.second
            val localRoma = DownloadStore.localRomaText(sid)
            val rm = if (!includePronunciation) emptyMap() else if (localRoma != null) {
                parseLrc(localRoma).associate { it.timeMs to it.text }
            } else {
                runCatching {
                    val roma = MusicGateway.lyricV1(sid).roma
                    if (roma.isNullOrBlank()) null else {
                        DownloadStore.saveRoma(sid, roma)
                        parseLrc(roma).associate { it.timeMs to it.text }
                    }
                }.getOrNull() ?: emptyMap()
            }
            newLines = l; newTrans = t; newRomaMap = rm
        } else if (sid < 0) {
            

            
            //   现在分两级兜底：
            //   ① [LocalLyricStore] 读音频**旁边的同名 .lrc** 或**内嵌歌词帧**
            //      （MP3 ID3v2 USLT / FLAC VORBIS LYRICS / M4A ©lyr）；
            //   ② 都没有才用 [LocalLyricMatch] 按「标题 + 艺人」在线匹配一条
            //      （阈值收得紧，宁可没有也不乱配），并在歌名下标注来源。
            val own = LocalLyricStore.read(ctx, song)
            val parsed = own?.let { LocalLyricStore.parse(it.raw, song.durationMs) }
            if (own != null && parsed != null && parsed.first.isNotEmpty()) {
                val (l, t) = parsed
                newLines = l
                newTrans = t
                newLyricFrom = when (own.from) {
                    LocalLyricStore.Source.SIDECAR_TTML -> "本地 TTML 歌词"
                    LocalLyricStore.Source.SIDECAR_LRC -> "本地歌词文件"
                    LocalLyricStore.Source.EMBEDDED -> "歌曲内嵌歌词"
                }
            } else {
                val m = LocalLyricMatch.find(song)
                if (m != null) {
                    newLines = mergeWords(
                        parseLrc(m.bundle.lrc ?: ""),
                        parseYrc(m.bundle.yrc ?: ""),
                    )
                    newTrans = parseLrcTrans(m.bundle.trans ?: "")
                    newRomaMap = parseLrc(m.bundle.roma ?: "").associate { it.timeMs to it.text }
                    newLyricFrom = "本地匹配 · ${m.title} - ${m.artist}"
                }
            }
        } else {
            val bundle = MusicGateway.lyricV1(song)
            newLines = mergeWords(
                parseLrc(bundle.lrc ?: ""),
                parseYrc(bundle.yrc ?: ""),
            )
            newTrans = parseLrcTrans(bundle.trans ?: "")
            newRomaMap = parseLrc(bundle.roma ?: "").associate { it.timeMs to it.text }
        }
    }
    return LoadedLyrics(newLines, newTrans, newRomaMap, newLyricFrom)
}

@Composable
internal fun currentLyricInk(): Color {
    val coverBlur = AppearancePrefs.coverBlurStyle
    val lyricsFrost = AppearancePrefs.isM3e && !AppearancePrefs.coverBackground
    return lyricInk(
        backdrop = when {
            
            // CoverBackdrop.LIGHT_TARGET(0.50) / DARK_TARGET(0.14)，对应灰 = 0xBABABA / 0x696969
            
            //   标定灰必须跟着翻，否则墨色按「亮底」算却在暗底上出画面
            coverBlur || lyricsFrost -> if (playLightTheme) Color(0xFFBABABA)
            else Color(0xFF696969)
            !AppearancePrefs.playShowsWallpaper -> SongAmbient.color
            else -> Bg
        },
        
        //   改跟**专辑封面主题色**（SongAccent），不再被壁纸主色顶掉 —— 这两种风格的
        //   页面底本就跟着歌走（环境色 / 封面模糊底），底随歌、字也得随歌。
        //   自定义风格（透壁纸）仍然跟壁纸（Accent），与页面底一致。
        
        seed = if (AppearancePrefs.playShowsWallpaper) {
            PlayAccent
        } else {
            PlaySongAccent
        },
        light = playLightTheme,
        
        //   本页底是**归一化压平的定值亮度底**，放宽歌词对比度下限（4.5:1 → 3.5:1），
        //   让墨色保住封面色彩度、不再顶到近白 —— 白色扫光扫过时才有可见的亮度差。
        coverBlur = coverBlur || lyricsFrost,
    )
}

fun parseLrc(raw: String): List<LyricLine> {
    val out = mutableListOf<LyricLine>()
    raw.lines().forEach { line ->
        val matches = LRC_REGEX.findAll(line).toList()
        if (matches.isEmpty()) return@forEach
        val text = line.substringAfterLast(']').trim()
        if (text.isEmpty()) return@forEach
        matches.forEach { match ->
            val minutes = match.groupValues[1].toLong()
            val seconds = match.groupValues[2].toLong()
            val fraction = match.groupValues[3].ifEmpty { "0" }
            val fractionMs = when (fraction.length) {
                1 -> fraction.toLong() * 100
                2 -> fraction.toLong() * 10
                else -> fraction.take(3).toLong()
            }
            out.add(LyricLine(minutes * 60_000 + seconds * 1000 + fractionMs, text))
        }
    }
    return out.sortedBy { it.timeMs }
}

fun parseLrcTrans(raw: String): Map<Long, String> {
    val out = mutableMapOf<Long, String>()
    raw.lines().forEach { line ->
        val match = LRC_REGEX.find(line) ?: return@forEach
        val text = line.substringAfterLast(']').trim()
        if (text.isEmpty()) return@forEach
        val minutes = match.groupValues[1].toLong()
        val seconds = match.groupValues[2].toLong()
        val fraction = match.groupValues[3].ifEmpty { "0" }
        val fractionMs = when (fraction.length) {
            1 -> fraction.toLong() * 100
            2 -> fraction.toLong() * 10
            else -> fraction.take(3).toLong()
        }
        out[minutes * 60_000 + seconds * 1000 + fractionMs] = text
    }
    return out
}

internal fun singWindowMs(line: LyricLine, nextMs: Long?): Long {
    val gap = ((nextMs ?: (line.timeMs + LYRIC_SWEEP_FALLBACK_MS.toLong())) - line.timeMs)
        .coerceAtLeast(0L)
    val w = line.words
    if (!w.isNullOrEmpty()) {
        val last = w.last()
        val end = last.startMs + last.durationMs - line.timeMs
        if (end > 0L) return end.coerceAtMost(gap.coerceAtLeast(300L)).coerceAtLeast(300L)
    }
    return gap.coerceAtMost(fakeCharWindowMs(line.text)).coerceAtLeast(300L)
}

 
private fun fakeCharWindowMs(text: String): Long = 800L + text.length * 420L

internal fun fakeCharWords(text: String, startMs: Long, windowMs: Long): List<LyricWord> {
    val n = text.length
    if (n == 0) return emptyList()
    val span = windowMs.coerceAtLeast(n.toLong())
    val step = (span / n).coerceAtLeast(1L)
    return ArrayList<LyricWord>(n).apply {
        for (i in 0 until n) add(LyricWord(text[i].toString(), startMs + i * step, step))
    }
}

@Composable
private fun mainLyricStyle(fontScale: Float): TextStyle {
    val weight = AppearancePrefs.lyricWeight
    return remember(fontScale, weight) {
        val size = LyricsDisplayMetrics.MAIN_SP.sp * fontScale
        TextStyle(
            fontSize = size,
            lineHeight = size * 1.16f,
            letterSpacing = LyricsDisplayMetrics.TRACKING_EM.em,
            fontWeight = FontWeight(weight),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun LyricSettingsPreview(color: Color) = LyricTypography {
    val diameter = minOf(com.netmusiclite.ui.components.screenWidthUiDp(), com.netmusiclite.ui.components.screenHeightUiDp())
    val width = LyricsDisplayMetrics.rowWidthDp(diameter.value).dp
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(
            "此刻的旋律",
            modifier = Modifier.widthIn(max = width).fillMaxWidth().padding(horizontal = LYRIC_ROW_PAD_H, vertical = LYRIC_ROW_PAD_V),
            style = mainLyricStyle(LyricPlayback.scale(AppearancePrefs.lyricPercent)),
            color = color,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LyricsScreen(nav: NavHostController) = PlayToneScope { LyricsScreenContent(nav) }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LyricsScreenContent(nav: NavHostController) = LyricTypography {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val scope = rememberCoroutineScope()
        val song = PlayerEngine.current
        val lowPerformance = AppearancePrefs.lowPerformanceMode || AppearancePrefs.lowPerformanceLyrics
        
        val ctx = androidx.compose.ui.platform.LocalContext.current
        
        //   停留在歌词页且开关打开时给窗口挂 FLAG_KEEP_SCREEN_ON —— 只压住这一页的
        //   自动息屏；离开歌词页（离开组合）onDispose 必然清掉，播放页/其他页面不受影响。
        //   开关是 Compose 状态：在设置里切换后本组合自动重组、立即生效，无需重进歌词页。
        val keepScreenOn = AppearancePrefs.lyricKeepScreenOn
        com.netmusiclite.ui.components.KeepScreenOnEffect(
            token = "lyrics",
            enabled = keepScreenOn,
        )
        val viewportHeight = maxHeight
        val circleDiameter = minOf(maxWidth, maxHeight)
        // A centered text band stays inside the round screen's useful area and leaves room for
        // the right-edge progress arc. This is in Dp and follows the measured window constraints.
        val lyricSafeWidth = minOf(circleDiameter * 0.96f, (circleDiameter * 0.68f - 16.dp) * 1.44f + 16.dp)
        
        //   读的是 Compose 状态 ⇒ 用户在设置里换风格时本页自动重组、立即生效。
        val coverBlur = AppearancePrefs.coverBlurStyle
        

        val lyricsFrost = AppearancePrefs.isM3e && !AppearancePrefs.coverBackground
        
        //   歌词正文不再是恒定白，改用「自动取色」的强调色（见 theme/Theme.kt 的 lyricInk）。
        //   底色必须传**本页真实底色**，不是 Bg —— 环境色模式下本页铺的是歌曲环境色
        //   （封面主色向近黑压暗 75%，自带彩度、亮度随歌变化），对比度得按它算；
        //   只有「有自定义背景图且关了保留取色」时本页才透明透出背景图，那种情况按 Bg 标定
        //   （与全站文字同一个假设）。
        //   ⚠ 只在页面层算一次并逐行下传：LyricRow 的颜色必须是**重组周期内的常量**，
        //     行内逐帧改颜色会让 Paragraph 缓存整体失效（等价每帧重排版，见 LyricRow 注释）。
        
        

        
        //     而墨色是按平均档标定的 ⇒ 亮区对比度掉到 1.5:1。现在由本页的压暗遮罩
        //     （lyricVeilAlpha / LYRIC_VEIL_PEAK_CAP）把歌词带的 p90 收敛到 0.10，
        //     这个代表色才是**成立**的前提；两者是一套，不要单独调其中一个。
        val lyricInkColor = currentLyricInk()
        
        //   歌词可见性不足」。只作用于**浅色主题 + 自定义背景图垫在歌词后面**的透底场景 ——
        
        //   给字形垫一圈反向柔光（深墨配白晕）= 给聚焦行压一块局部底色。
        //   环境色模式（纯色底，lyricInk 已保证 4.5/3.2:1）不碰；**深色主题不做**
        
        //   晕色计算与整条绘制路径，halo 恒为 null）。推导见 LYRIC_HALO_ALPHA。
        //   只算「颜色」这一个常量（重组周期内不变）；强度/作用行由 LyricRow 在绘制期
        //   按与焦点行的距离渐变（二代口径：只有聚焦歌词有晕、且渐变出现），不进 TextStyle。
        
        //     （playShowsWallpaper 才等于「歌词底下是图像」）—— 封面模糊底自带压暗，
        //     且它底下的字是**近白墨**，不需要这圈反向柔光。
        val lyricHalo: Color? = if (!lowPerformance && playLightTheme &&
            AppearancePrefs.playShowsWallpaper
        ) {
            (if (lyricInkColor.luminance() > 0.5f) Color.Black else Color.White)
                .copy(alpha = LYRIC_HALO_ALPHA)
        } else null
        
        //   判定必须用**屏幕实际看到的底**，不能用封面原始主色：
        //   封面模糊/取色风格下页面底是「已压到固定亮度目标」的成图（深色 ≈0.14 / 浅色 ≈0.50），
        //   封面再亮也不代表实际底色亮。旧探针用 SongAmbient.rawColor，于是浅色封面
        //   （夜鹿夏草）在**深色**封面模糊底上被误判成浅底 ⇒ 10% 压暗落在本就只有
        //   ~0.4 透明度的未唱字上，整句发灰发黑（用户反馈的「变成暗色偏黑看不清」）。
        //   现在探针与上面 lyricInk 的 backdrop **同源**，逐档对应真实底色：
        //     · 封面模糊 → 曝光归一后的标定灰（深 0x696969 / 浅 0xBABABA）；
        //     · m3e → 纯黑 / 歌曲环境色（m3e 从不显示自定义壁纸）；
        //     · 自定义壁纸 → 壁纸主色叠上页面压暗层（Bg × dim）后的实际观感色；
        //     · 其余 → 歌曲环境色。
        val backdropProbe = when {
            coverBlur || lyricsFrost -> if (playLightTheme) Color(0xFFBABABA) else Color(0xFF696969)
            AppearancePrefs.isM3e -> when (AppearancePrefs.m3eBackgroundStyle) {
                com.netmusiclite.data.M3eBackgroundStyle.BLACK -> Color.Black
                else -> SongAmbient.colorFor(light = false)
            }
            !AppearancePrefs.playShowsWallpaper -> SongAmbient.color
            BackgroundStore.ready && BackgroundStore.seedColor != null -> {
                val s = BackgroundStore.seedColor!!
                val d = BackgroundStore.dim.coerceIn(0f, 1f)
                Color(
                    red = s.red * (1f - d) + Bg.red * d,
                    green = s.green * (1f - d) + Bg.green * d,
                    blue = s.blue * (1f - d) + Bg.blue * d,
                )
            }
            else -> Bg
        }
        val lightBackdrop = backdropProbe.luminance() > LIGHT_BACKDROP_LUM &&
            // 再加一道「墨色本身是亮的」：浅色主题下 lyricInk 会把墨色往黑压，
            // 那种情况本来就是深字浅底、再压 10% 只会把对比度做低（不是"太亮"）。
            // 两个条件同时成立 = 「浅底 + 亮字」这个真正刺眼的组合。
            lyricInkColor.luminance() > 0.5f
        
        //   近黑环境色底只微调（基本保持「未唱字与下方歌词同档」的旧口径）；
        //   中亮底（封面模糊 / 浅底）才会明显抬高 —— 那里旧口径的对比度已经不足，可读性优先。
        val karaokeDimBase = karaokeDimFor(backdropProbe, lyricInkColor)

        
        
        //   墨色落在亮区上只有 1.5:1 —— 纯白也救不回来（见 LYRIC_VEIL_PEAK_CAP 的推导）。
        //   实现收在独立的 [LyricReadabilityVeil] 里：它自己读 CoverBackdrop.current，
        //   换歌 / 底图晚到时只让那一层重组，不波及整页（本页铁律：可读带内零重排版）。
        
        //   adb logcat -s LyricsBackdrop
        LaunchedEffect(lightBackdrop, backdropProbe, karaokeDimBase) {
            android.util.Log.d(
                "LyricsBackdrop",
                "probe=$backdropProbe lum=${backdropProbe.luminance()} " +
                    "ink=${lyricInkColor.luminance()} karaokeDim=$karaokeDimBase " +
                    "→ dimFocus=$lightBackdrop",
            )
        }
        val m3e = AppearancePrefs.isM3e
        val previewOnly = com.netmusiclite.ui.nav.LocalClassicIsPreviewLayer.current
        val backFader = remember(density) {
            // SwipeBackFader 当前在 scaleMode=true 下为 1:1 纯右移 + 前景压暗（无缩放），与全局滑动返回一致。
            SwipeBackFader(with(density) { 34.dp.toPx() }, scope, scaleMode = true)
        }
        // 滑出目标 = 屏宽（松手速度接续滑出用）
        // ⚠ screenWidthUiDp = UI 坐标系屏宽（密度等比缩放后 LocalConfiguration.screenWidthDp 不再等于屏宽）
        val screenPx = with(density) {
            com.netmusiclite.ui.components.screenWidthUiDp().toPx()
        }
        var swipeLifted by remember { mutableStateOf(false) }
        val swipeRevealActive by remember {
            derivedStateOf { !m3e && !previewOnly && backFader.active && backFader.slidePx > 0f }
        }
        com.netmusiclite.ui.components.ClassicSwipeRevealEffect(
            revealing = swipeRevealActive,
            enabled = !m3e,
        )
        val exitShape = com.netmusiclite.ui.components.classicPageShape()
        var lines by remember(song?.id) { mutableStateOf<List<LyricLine>>(emptyList()) }
        var translations by remember(song?.id) { mutableStateOf<Map<Long, String>>(emptyMap()) }
        val trans = if (AppearancePrefs.lyricTranslation) translations else emptyMap()
        var romaMap by remember(song?.id) { mutableStateOf<Map<Long, String>>(emptyMap()) }
        var loading by remember(song?.id) { mutableStateOf(true) }
        
        
        var lyricFrom by remember(song?.id) { mutableStateOf<String?>(null) }
        var userScrolling by remember(song?.id) { mutableStateOf(false) }
        
        //   拖拽过程中每一次位移 / 表冠每一次输入都刷新它 —— 旧实现只在 onDragStart 置 true，
        //   长拖超过 3.5s 会在手指还按着时提前复位。用 longArray 而不是 State：这个值只被
        //   计时协程读，不需要触发任何重组。
        val lastScrollInputRt = remember { longArrayOf(0L) }
        fun markScrollInput() {
            lastScrollInputRt[0] = android.os.SystemClock.elapsedRealtime()
            userScrolling = true
        }
        
        //   LazyColumn 的初始滚动位置）。真机反馈：播放中进歌词页反而不能直接定位到当前行 ——
        //   初始下标是按「组合那一刻的进度快照」算的，而居中修正要等新列表真正量出来才做得到；
        //   初始位置一旦落在「当前行的顶边压在屏幕中线」那一档，修正又被 positionedForSong
        //   一次性吃掉，就停在上一句附近。退回原本那条链路：列表照常从头部组合，
        //   进页/切歌的首次定位统一交给下面 LaunchedEffect 的硬定位（scrollToItem + 居中修正）。
        //   ⚠ 只回退这一处：10-17 同期改的「标题与第一句之间不要半屏空行」（半屏 spacer 条目
        //     → contentPadding）与「置位挪到定位完成之后」保留 —— 前者是用户另外单独要的口径，
        //     后者只是把一次性硬定位做得更稳，都不影响本条回退的语义。
        val listState = remember(song?.id) { LazyListState() }
        val crownFocus = remember { FocusRequester() }
        LaunchedEffect(previewOnly) {
            if (!previewOnly) crownFocus.requestFocus()
        }
        
        //   列表自己的 scrollable 先消费竖向拖动，外层 Box 的 detectVerticalDragGestures
        //   收不到 onDragStart ⇒ 旧实现只有表冠能置 userScrolling。
        //   这里监听列表的交互源：只有**手指拖动**会发 DragInteraction（自动跟随滚动不发）。
        LaunchedEffect(listState) {
            listState.interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is DragInteraction.Start -> markScrollInput()
                    // 松手后还有惯性滑动：把计时起点刷新到松手时刻，
                    // 配合下面计时循环里的 isScrollInProgress 闸门，惯性期间模糊不会提前回来
                    is DragInteraction.Stop, is DragInteraction.Cancel ->
                        lastScrollInputRt[0] = android.os.SystemClock.elapsedRealtime()
                }
            }
        }

        LaunchedEffect(song?.id) {
            lines = emptyList()
            translations = emptyMap()
            romaMap = emptyMap()
            lyricFrom = null
            loading = true
            if (song != null) {
                

                val (newLines, newTrans, newRomaMap, newLyricFrom) = loadLyrics(ctx, song)
                // Publish one consistent list on Main after cancellation checks on dispatcher return.
                androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
                    lines = newLines
                    translations = newTrans
                    romaMap = newRomaMap
                    lyricFrom = newLyricFrom
                    loading = false
                }
            } else {
                loading = false
            }
        }

        val activeIdx by remember(lines) {
            derivedStateOf {
                val position = PlayerEngine.positionMs
                LyricPlayback.active(lines, position)
            }
        }
        
        //   打开时非当前句画预模糊位图（见 LyricRow 的 blurredRow），当前句保持清晰 + 扫光。
        val lyricBlurActive = AppearancePrefs.lyricBlur && !lowPerformance && !userScrolling &&
            activeIdx >= 0 && lines.isNotEmpty()
        LaunchedEffect(lyricBlurActive, userScrolling, lowPerformance, activeIdx, lines.size) {
            android.util.Log.i(
                "LyricBlur",
                "screen active=$lyricBlurActive user=$userScrolling low=$lowPerformance " +
                    "idx=$activeIdx lines=${lines.size}",
            )
        }
        
        
        //   预启动是为了给 820ms 弹簧抵掉 positionMs 500ms 采样颗粒度的滞后；弹簧删掉后
        //   它成了纯粹的提前量 —— 那会让高亮比人声早走，「与取色风格一致」也就无从谈起。
        //   滚动/高亮锚点重新只由 activeIdx（人声）驱动，两个风格逐帧同源。
        var showRoma by LyricsPronunciationState::enabled
        LaunchedEffect(song?.id, romaMap, loading) {
            if (!loading) {
                song?.id?.let { LyricsPronunciationState.record(it, romaMap.values.any { text -> text.isNotBlank() }) }
            }
        }

        
        // graphicsLayer{translationY}。只被 graphicsLayer 延迟读取 → 每帧写它不会引起任何重组合。
        var glideTy by remember(lines) { mutableStateOf(0f) }

        // Scroll to the measured center of the active row. If it was offscreen, first bring it
        // into the lazy list's viewport, then use its actual measured offset and height.
        
        var positionedForSong by remember(lines) { mutableStateOf(false) }
        
        // 每行的高亮强度由 |index - anchorPos| 推出 —— 因为 anchorPos 用与滚动完全相同的
        // 曲线/时长、在同一帧启动，整屏的明暗渐变就与滚动锁相，即参考界面的核心观感。
        // 注意：这是唯一的动画驱动源，LyricRow 内部只在 graphicsLayer 里读它（延迟读 →
        // 不触发任何行的重组合，也不触发任何文本重新排版）。
        // 初值 -1 = 「尚无当前行」（前奏期间），此时第一行处于半亮，唱到时滑到满亮。
        val anchorPos = remember(lines) { Animatable(-1f) }
        // 行距拉伸量（0=常态，1=峰值）。与 anchorPos 同帧启动、同缓动，各自衰减。
        // 同样只在 LyricRow 的 graphicsLayer 里被读（延迟读 → 零重组合）
        val stretchAnim = remember(lines) { Animatable(0f) }

        
        // 那套曲线（从参考录屏逐帧反解出来的，不要动）；封面模糊原有的 820ms 弹簧与
        

        
        //   1 = 已完全扫出行右端外侧；< 0 = 不扫光，只保留底噪提亮（前奏/暂停/已扫完）。
        //   ⚠ 只在 LyricRow 的 drawWithContent 里被读（延迟读）→ 每帧写它不引起任何重组。
        val sweepFrac = remember(lines) { mutableFloatStateOf(-1f) }
        val lyricPlaying = PlayerEngine.isPlaying
        
        
        //   不随扫光开关连带消失。开关本身是 Compose 状态，读在这里会让本组合自动订阅，
        //   切换开关时本 LaunchedEffect 重建、立即生效，无需重进歌词页。
        val sweepOn = !lowPerformance && AppearancePrefs.lyricSweep
        LaunchedEffect(lines, activeIdx, lyricPlaying, sweepOn) {
            val i = activeIdx
            if (!sweepOn || !lyricPlaying || i < 0 || i >= lines.size) {
                // 扫光开关关闭 / 暂停 / 前奏（还没有当前行）/ 歌词为空：不扫光（底噪提亮仍然保留）
                sweepFrac.floatValue = -1f
                return@LaunchedEffect
            }
            // 「同步该句速度」：扫光时长 = 这一句的**演唱窗口**（见 singWindowMs）——
            // 不是「到下一句的间隔」，否则间奏那一段光带会一直慢慢爬（用户 bug：
            // 「进入间奏的时候还在逐字/还在扫」）。
            val startMs = lines[i].timeMs
            val nextMs = lines.getOrNull(i + 1)?.timeMs
            val span = singWindowMs(lines[i], nextMs).toFloat()
                .coerceIn(LYRIC_SWEEP_MIN_MS, LYRIC_SWEEP_MAX_MS)
            // 连续播放进度 =「最近一次 positionMs 采样」+「按帧时间外推」。
            // PlayerEngine 的 ticker 是 500ms 一跳（见 PlayerEngine.ticker），直接拿 positionMs
            // 当光斑位置会得到 2fps 的台阶；外推后每帧连续，而每来一个新采样就重新锚定 ⇒
            // 与真实进度长期不漂移，seek 也能自动跟上。
            var sampleMs = PlayerEngine.positionMs
            var sampleRt = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val latest = PlayerEngine.positionMs
                if (latest != sampleMs) {
                    sampleMs = latest
                    sampleRt = now
                }
                val pos = sampleMs + (now - sampleRt) / 1_000_000f
                val f = (pos - startMs) / span
                if (f >= 1f) {
                    // 光斑已扫出行右端：停在「只提亮」状态，不再逐帧空转
                    sweepFrac.floatValue = -1f
                    break
                }
                sweepFrac.floatValue = f.coerceAtLeast(0f)
            }
        }

        
        //   与扫光同源：PlayerEngine 的 ticker 是 500ms 一跳，直接拿 positionMs 当逐字进度
        //   会一秒两跳；这里按帧时间外推、每来一个新采样就重新锚定（不漂、seek 自动跟上）。
        //   只在本句有逐字数据时发布；发布值只被 LyricRow 的绘制期读
        //   ⇒ 每帧写它不引起任何重组、不触发任何文本测量。整句唱完即停（停在满亮）。
        val karaokePosMs = remember(lines) {
            // 同 listState：组合期读快照，避免把本页注册成 positionMs 的重组依赖
            mutableFloatStateOf(PlayerEngine.positionSnapshot.toFloat())
        }
        
        //   逐字推进要对**每一句**都发布（不再要求这一句有 yrc）—— 优先用真实 YRC/LRC
        //   字时间；缺少逐字时间轴的句子才用 fakeCharWords 均分窗口作为兼容兜底。
        //   所以这里只按「有没有当前行」开闸，跟 yrc 无关。
        
        //   逐字推进（含假逐字）属于扫光这一套观感 —— 开关关掉就完全退回改动前：
        //   整句满亮、不压暗未唱字、也不做 10% 的聚焦压暗。所以这里跟 [sweepOn] 走，
        //   关掉后连逐帧位置都不用发布（省一条满帧循环）。

        val karaokeLineOn = sweepOn && activeIdx >= 0
        LaunchedEffect(lines, activeIdx, lyricPlaying, karaokeLineOn) {
            if (!karaokeLineOn) {
                karaokePosMs.floatValue = Float.NaN
                return@LaunchedEffect
            }
            // 本句的结束时刻 = 本句时间戳 + **演唱窗口**（见 singWindowMs）。
            
            //   这个循环会在整段间奏里满帧跑，而且逐字前沿的终点也被推到间奏末尾。
            val line = lines.getOrNull(activeIdx) ?: run {
                karaokePosMs.floatValue = Float.NaN
                return@LaunchedEffect
            }
            val endMs = (line.timeMs + singWindowMs(line, lines.getOrNull(activeIdx + 1)?.timeMs)).toFloat()
            if (!lyricPlaying) {
                // 暂停：定格在当前位置（不能置 NaN —— 那等于把已唱的进度整段抹掉）
                karaokePosMs.floatValue = PlayerEngine.positionMs.toFloat()
                return@LaunchedEffect
            }
            var sampleMs = PlayerEngine.positionMs
            var sampleRt = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val latest = PlayerEngine.positionMs
                if (latest != sampleMs) {
                    sampleMs = latest
                    sampleRt = now
                }
                val pos = sampleMs + (now - sampleRt) / 1_000_000f
                karaokePosMs.floatValue = pos
                if (pos > endMs + 80f) break
            }
        }

        // 正文行在 LazyColumn 里的条目起始下标：title(1) = 1；
        // 本地歌曲多一项「歌词来源」标注（lyric_from，是否挂载见 lyricBody 的硬不变量注释）⇒ 2。
        
        //   本地歌每次定位都整体差一行：聚焦行永远落在屏幕横向中轴下方一行
        //   （用户反馈「本地导入歌词聚焦进度歌词不在屏幕x轴上」），线上歌无此项不受影响。
        
        //   contentPadding（见 lyricBody）—— 条目表里不再有它们，起始下标由 2 变 1。
        val lyricStartIndex = 1 + if (lyricFrom != null) 1 else 0
        val browsing = userScrolling && !previewOnly && lines.isNotEmpty() && PlayerEngine.durationMs > 0
        val expand by animateFloatAsState(if (browsing) 1f else 0f, tween(300), label = "lyric browse")
        LaunchedEffect(lines, activeIdx, userScrolling, lyricStartIndex, lowPerformance,
            AppearancePrefs.lyricPercent, AppearancePrefs.lyricWeight, showRoma, viewportHeight, circleDiameter) {
            if (userScrolling) {
                glideTy = 0f
                stretchAnim.snapTo(0f)
                return@LaunchedEffect
            }
            // The expanded gaps change the target offset until the exit transition ends.
            if (expand > 0f) {
                while (expand > 0f) withFrameNanos { }
                withFrameNanos { }
            }
            val active = activeIdx
            val itemCount = lines.size
            if (itemCount == 0) return@LaunchedEffect

            // ① 本曲首次就位（进页 / 切歌 / 歌词刚解析出来）：只做一次硬定位。
            //    ⚠ 这里必须先判「是否已就位」，再判 activeIdx —— 早期版本把 `active < 0`
            //    提前返回写在前面，导致**前奏期间 positionedForSong 永远不置位**：
            //    用户在前奏点歌词跳转时，第一次激活恰好命中这个硬定位分支，
            
            
            //      这期间被 activeIdx 变化取消，重启后会误入 ② 的 animateScrollToItem ——
            
            if (AppearancePrefs.lowPerformanceMode || !positionedForSong || active < 0) {
                if (active < 0) {
                    // 前奏中：没有「当前行」可对齐，锚点置 -1（无高亮行）；第一句唱到时正常走曲线滑入。
                    // 列表初始位置是 contentPadding 顶部（标题会在屏幕正中），这里瞬时上滚半屏让
                    // 标题回到顶部 —— 与旧「列表停在顶部」观感一致，又不会在标题与第一句之间留空行。
                    listState.scrollToItem(0)
                    listState.scrollBy(with(density) { viewportHeight.toPx() } / 2f)
                    positionedForSong = true
                    anchorPos.snapTo(-1f)
                    stretchAnim.snapTo(0f)
                    return@LaunchedEffect
                }
                val target = active + lyricStartIndex // title + [本地歌词来源标注]
                
                //   旧版走 `scrollToItem`（挂起式滚动）—— 歌词刚解析出来那一帧会先按初始位置
                //   （标题/首句）布局并画出来，下一帧才滚到当前句，肉眼就是“先锁顶部再跳”。
                //   `requestScrollToItem` 不挂起，把目标下标写进下一次 measure 之前 ——
                //   带歌词的第一帧就已经是当前句，没有任何顶部闪帧。
                listState.requestScrollToItem(target)
                withFrameNanos { }
                var info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == target }
                if (info == null) {
                    // 兜底：首帧列表尚未 attach / 目标在惰性列表外时 request 可能被丢弃
                    listState.scrollToItem(target)
                    withFrameNanos { }
                    info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == target }
                }
                if (info != null) {
                    val viewport = listState.layoutInfo
                    val viewportCenter = (viewport.viewportStartOffset + viewport.viewportEndOffset) / 2f
                    val correction = ((info.offset + info.size / 2f) - viewportCenter).roundToInt().toFloat()
                    if (correction != 0f) listState.scrollBy(correction)
                }
                // 硬定位 → 高亮锚点与拉伸量必须一起瞬移，否则会看到一次从上行扫过来的假动画
                anchorPos.snapTo(active.toFloat())
                stretchAnim.snapTo(0f)
                glideTy = 0f   // 换歌是硬切，亚像素补偿必须清干净，不能留残值
                positionedForSong = true
                return@LaunchedEffect
            }

            // ② 之后每一次切换都走曲线；前奏期间没有切换可言
            val target = active + lyricStartIndex // title + [本地歌词来源标注]

            

            val gap = lines.getOrNull(active + 1)?.timeMs?.minus(lines[active].timeMs)
            val glideMs = minOf(LYRIC_GLIDE_MS, gap?.let { (it * 0.72f).toInt().coerceAtLeast(120) } ?: LYRIC_GLIDE_MS)
            suspend fun glideRowToCenter(
                durationMs: Int = glideMs,
                easing: androidx.compose.animation.core.Easing = if (lowPerformance) LinearEasing else LyricGlide,
            ) {
                val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == target }
                if (info == null) {
                    glideTy = 0f
                    return
                }
                val viewport = listState.layoutInfo
                val viewportCenter = (viewport.viewportStartOffset + viewport.viewportEndOffset) / 2f
                val total = ((info.offset + info.size / 2f) - viewportCenter).roundToInt()
                if (total == 0) {
                    glideTy = 0f
                    return
                }
                var applied = 0
                val t0 = withFrameNanos { it }
                while (true) {
                    val now = withFrameNanos { it }
                    val u = ((now - t0) / 1_000_000f / durationMs).coerceIn(0f, 1f)
                    val want = total * easing.transform(u)
                    val whole = want.roundToInt()
                    if (whole != applied) {
                        listState.scrollBy((whole - applied).toFloat())
                        applied = whole
                    }
                    // 余量 ≤ 0.5px，交给渲染层；终端帧 want == total ⇒ 余量归零
                    glideTy = applied - want
                    if (u >= 1f) break
                }
                if (applied != total) {
                    listState.scrollBy((total - applied).toFloat())
                }
                glideTy = 0f
            }

            // 目标行在视口外（大幅跳转/快进）：先把它卷进视口 —— 这一段不做曲线，
            // 距离可能几十行，套 630ms 曲线会变成慢速长滚。锚点照常动画（高亮不能僵在旧行）
            if (listState.layoutInfo.visibleItemsInfo.none { it.index == target }) {
                listState.animateScrollToItem(target)
                withFrameNanos { }
            }
            // 高亮锚点与滚动同一帧启动、同一曲线同时长 —— 两者锁相。
            // 但瞬移（跨度 > LYRIC_ANCHOR_SNAP_LINES 行）改为直接落位：见常量处的说明。
            val sweep = abs(active - anchorPos.value)
            if (sweep > LYRIC_ANCHOR_SNAP_LINES) {
                anchorPos.snapTo(active.toFloat())
                stretchAnim.snapTo(0f)
            } else {
                launch {
                    anchorPos.animateTo(active.toFloat(), tween(glideMs, easing = if (lowPerformance) LinearEasing else LyricGlide))
                }
                // 行距拉伸回弹：起跳到峰值，再长尾弹回（190 / 470ms，与取色风格共用同一缓动）。
                // 不做 snapTo(0) —— 连打时（一句还没弹完下一句就到了）从当前值继续拉起，避免跳变；
                // 新的 animateTo 会通过 Animatable 的 MutatorMutex 自动取消上一次动画
                if (lowPerformance) {
                    stretchAnim.snapTo(0f)
                } else {
                    launch {
                        stretchAnim.animateTo(1f, tween((glideMs * 0.30f).toInt(), easing = LyricGlide))
                        stretchAnim.animateTo(0f, tween((glideMs * 0.70f).toInt(), easing = LyricGlide))
                    }
                }
            }
            glideRowToCenter()
            
            //   真正的原因是上面 glideRowToCenter 注释里写的那条 —— LazyColumn 只能整数滚动，
            //   慢速尾段退化成 1px 台阶。现在由亚像素补偿根治，不需要残余校正，也不要再往回加。
        }
        LaunchedEffect(userScrolling) {
            if (userScrolling) {
                
                //   「开始滑动那一刻」。表冠/拖动连续输入会不断刷新 lastScrollInputRt。
                lastScrollInputRt[0] = android.os.SystemClock.elapsedRealtime()
                while (true) {
                    delay(120)
                    
                    if (LyricPlayback.resumeAfter(
                            android.os.SystemClock.elapsedRealtime() - lastScrollInputRt[0],
                            listState.isScrollInProgress,
                        )
                    ) {
                        userScrolling = false
                        break
                    }
                }
            }
        }

        val lyricEdgeCorePx = LYRIC_EDGE_CORE_PX
        val lyricEdgeSpreadPx = with(density) { LYRIC_EDGE_SPREAD.toPx() }
        
        
        // rotaryList / 拖动手势置位，3.5s 无操作后自动复位（见上方 LaunchedEffect）。
        //
        
        //   edgeK = 1 → 上下边缘淡出到全透明；edgeK = 0（浏览中）→ 渐变整体失效、全清晰。
        val edgeK by animateFloatAsState(
            targetValue = if (lowPerformance || userScrolling) 0f else 1f,
            animationSpec = tween(220),
            label = "lyricEdgeFade",
        )
        // 边缘渐隐层是否要参与离屏合成：edgeK 归零时渐变是恒等变换（画面完全一致），
        // 那一层 Offscreen 合成纯属浪费，直接不挂。
        // ⚠ 必须用 derivedStateOf 包成布尔：直接读 edgeK 会让 220ms 淡入淡出期间
        // **逐帧重组整个歌词页**，反而更卡；包成布尔后只在「开/关」翻转的那一帧重组。
        val edgeFadeOn by remember { derivedStateOf { edgeK > 0.001f } }
        val edgeFadeActive = !lowPerformance && lines.isNotEmpty() && edgeFadeOn

        
        // 见上方 LYRIC_EDGE_CORE_PX 的注释 —— 那个「两层条目表必须逐项对齐」的硬不变量
        // 随之作废，不再需要第二份列表与每帧 scrollToItem 同步）；modifier 由调用处决定
        // The mask is independent of distance and tint. Share it across upcoming focus changes.
        // Keep wraps and blur masks stable. Reserve room for the seek HUD in the layer only.
        // Allow for Android rounding each CJK advance to device pixels.
        val rowWidth = LyricsDisplayMetrics.rowWidthDp(circleDiameter.value).dp
        val textWidth = (rowWidth - LYRIC_ROW_PAD_H * 2f).value.coerceAtLeast(1f)
        val seekScale = ((circleDiameter.value - 88f) / textWidth).coerceIn(0.70f, 1f)
        val blurMix by animateFloatAsState(if (lyricBlurActive) 1f else 0f, tween(200), label = "lyric blur mix")
        val masks = remember(lines, rowWidth, density, showRoma, trans, romaMap,
            AppearancePrefs.lyricPercent, AppearancePrefs.lyricWeight, coverBlur, lowPerformance, AppearancePrefs.lyricBlur) {
            android.util.LruCache<Int, ImageBitmap>(12)
        }
        val lastVisible by remember(listState, lyricStartIndex) {
            derivedStateOf { (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1) - lyricStartIndex }
        }
        val target = remember(listState, lines, lyricStartIndex, density) {
            derivedStateOf { lyricSeekTarget(listState, lines, lyricStartIndex, with(density) { 3.dp.toPx() } + expand * with(density) { 6.dp.toPx() }) }
        }
        val selected by remember(target, browsing) {
            derivedStateOf { if (browsing) target.value?.index else null }
        }
        val lyricBody: @Composable (Modifier) -> Unit = { m ->
            CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
                LazyColumn(
                    state = listState,
                    modifier = m,
                    horizontalAlignment = Alignment.CenterHorizontally,
                    
                    //   原来首尾各有一个半屏 spacer **条目**（pad_top 夹在标题与第一句之间）——
                    //   列表滚到顶部时，标题下方就是半个屏幕的空白，正是用户看到的「空行」。
                    //   同样的半屏留白改放 contentPadding（列表两端之外、标题之上），
                    //   ⇒ 标题与第一句紧挨（只保留标题 8dp 的底边距/来源标注 6dp），
                    //   而「第一句也能滚到屏幕正中」的几何前提完全不变（首行居中所需滚动量
                    //   = 标题高度 + 半行高 > 0，不会被列表起点钳制）。
                    //   ⚠ 加载中/无歌词这两个兜底状态**不能**加半屏 padding：那里标题要贴顶、
                    //     提示文字在 30% 高度处（否则会被推到屏幕底部），所以按 lines 是否为空分流。
                    contentPadding = if (lines.isEmpty()) {
                        PaddingValues(0.dp)
                    } else {
                        PaddingValues(top = viewportHeight / 2f, bottom = viewportHeight / 2f)
                    },
                ) {
                item(key = "title") {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            song?.title ?: "歌词",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = PlayTextPrimary,
                            modifier = Modifier
                                .widthIn(max = lyricSafeWidth)
                                .fillMaxWidth()
                                .padding(top = 52.dp, bottom = 8.dp),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                
                
                //
                
                //   两层靠「条目下标」同步 ⇒ 这一项只挂一侧就会让整列错位（本地歌「两层歌词」bug）。
                
                val srcText = lyricFrom
                if (srcText != null) {
                    item(key = "lyric_from") {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(
                                srcText,
                                fontSize = 8.5.sp,
                                color = PlayTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .widthIn(max = lyricSafeWidth)
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                if (loading) {
                    item(key = "loading") {
                        WatchLoading(Modifier.fillMaxWidth().padding(top = viewportHeight * 0.30f))
                    }
                } else if (lines.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            
                            //   两条都没命中时说「未找到本地歌词」比笼统的「暂无歌词」更准确
                            if ((song?.id ?: 0L) < 0) "未找到本地歌词" else "暂无歌词",
                            fontSize = 11.sp,
                            color = PlayTextSecondary,
                            modifier = Modifier.fillMaxWidth().padding(top = viewportHeight * 0.30f),
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    // 半屏首尾留白已由上面的 contentPadding 提供（不再用 pad_top/pad_bottom 条目，
                    // 否则标题与第一句之间会多出半个屏幕的空行 —— 见 contentPadding 处注释）。
                    itemsIndexed(
                        lines,
                        key = { index, line -> "l:${line.timeMs}:$index:${line.text}" },
                        contentType = { _, _ -> "lyric" },
                    ) { index, line ->
                        
                        //   fakeCharWords 按字数均分本句时长。其它行保持原样（不改它们的明暗）。
                        val ownerRow = index == activeIdx
                        val nextMs = lines.getOrNull(index + 1)?.timeMs
                        val revealWords = remember(index, line.text, line.words, line.timeMs, nextMs, ownerRow) {
                            when {
                                // 非当前句不需要逐字（明暗由 graphicsLayer 的 alpha 负责）
                                !ownerRow -> emptyList()
                                !line.words.isNullOrEmpty() -> line.words!!
                                
                                //   间奏那一段没有新歌词，按间隔均分会让人一个字一个字亮十几秒。
                                else -> fakeCharWords(line.text, line.timeMs, singWindowMs(line, nextMs))
                            }
                        }
                        val highlighted = selected == index
                        val cardAlpha by animateFloatAsState(
                            if (highlighted) 0.18f else 0f, tween(if (listState.isScrollInProgress) 0 else 140),
                            label = "lyric seek selection",
                        )
                        Box(
                            Modifier.widthIn(max = rowWidth).fillMaxWidth().padding(vertical = 6.dp * expand),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(Modifier.matchParentSize()
                                .background(lyricInkColor.copy(alpha = cardAlpha), RoundedCornerShape(16.dp)))
                            LyricRow(
                                modifier = Modifier.fillMaxWidth(),
                                browseProgress = { expand },
                                browseScale = seekScale,
                                browseAlpha = if (highlighted) 1f else 0.72f,
                                masks = masks,
                                prepareBlur = lyricBlurActive,
                                seekTimeMs = line.timeMs,
                                onSeek = { ms ->
                                    PlayerEngine.seekTo(ms)
                                    // 点歌词 = 一次明确的定位意图：立刻结束「手动游览」态，
                                    // 让下面的跟随 effect 把锚点/进度动画切到这一句。
                                    lastScrollInputRt[0] = 0L
                                    userScrolling = false
                                },
                                // 延迟读：距离只在 graphicsLayer 阶段求值，anchorPos 每帧变化
                                // 不会引起本行重组合，也不会让文本重新测量/排版
                                // 有符号：正 = 在当前行下方（行距拉伸要靠符号决定推开方向）
                                signedDistance = { index - anchorPos.value },
                                stretchAmount = { stretchAnim.value },
                                glideOffset = { glideTy },
                                // 白色扫光进度（延迟读：只在绘制期求值，见 drawLyricSweep）。
                                
                                sweepFrac = { sweepFrac.floatValue },
                                
                                //   所在的那一行会画移动光带，换行瞬间不会在上一行重头扫一遍。
                                lineIndex = index,
                                sweepOwner = activeIdx,
                                
                                
                                focusDim = if (lightBackdrop && sweepOn) LYRIC_FOCUS_DIM else 0f,
                                
                                //   （近黑底 = 原常量；中亮底抬高到可读下限，见 karaokeDimFor）。
                                karaokeDimBase = karaokeDimBase,
                                // 歌词取色：页面层算好的常量（已按本页底色做对比度限幅）
                                tint = lyricInkColor,
                                mainText = line.text,
                                translation = trans.translationFor(line),
                                roma = romaMap.nearFor(line.timeMs),
                                showRoma = showRoma,
                                // 字形光晕：透底场景的局部保底（页面层算好，null = 环境色模式不加）
                                halo = lyricHalo,
                                
                                //   要压到「与下方歌词同档」，唱到的字保持满亮。
                                //   扫光关闭时整句保持原有亮度（不传逐字表即可）。
                                words = if (ownerRow) revealWords else line.words,
                                karaokeOn = sweepOn && ownerRow && revealWords.isNotEmpty(),
                                lowPerformance = lowPerformance,
                                
                                //   交叉淡入模糊（见 lyricBlurAmount）；滑动中这里恒 0 = 全清晰。
                                //   绘制期延迟读 ⇒ 换句渐变不触发任何重组/重排版。
                                blurAlpha = { blurMix },
                                linePosMs = { karaokePosMs.floatValue },
                                // 罗马音/译文层透明度：封面模糊按报告 §一「恒定 0.50」
                                subAlpha = if (coverBlur) LYRIC_SUB_ALPHA_COVER else 0.70f,
                            )
                        }
                    }
                }
                }
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .zIndex(if (swipeLifted || swipeRevealActive) 2f else 0f)
                .graphicsLayer {
                    if (!m3e) {
                        alpha = backFader.alpha
                        translationX = backFader.slidePx
                        scaleX = backFader.scale
                        scaleY = backFader.scale
                        if (swipeRevealActive) {
                            shape = exitShape
                            clip = true
                        }
                    }
                }
                .pointerInput(listState) {
                    detectVerticalDragGestures(onDragStart = { markScrollInput() }) { change, amount ->
                        change.consume()
                        lastScrollInputRt[0] = android.os.SystemClock.elapsedRealtime()
                        listState.dispatchRawDelta(-amount)
                    }
                }
                .pointerInput(m3e) {
                    if (m3e) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { backFader.onDragStart(); swipeLifted = true },
                        onDragEnd = {
                            val goBack = backFader.passedThreshold
                            backFader.onDragEnd(goBack)
                            if (goBack) {
                                val ms = backFader.flingOutDuration(screenPx)
                                val popped = com.netmusiclite.ui.nav.TransitionCoordinator.withGesturePop(ms) {
                                    nav.popBackStackSafely()
                                }
                                if (popped) {
                                    com.netmusiclite.ui.nav.SystemBackRouter.noteInternalPop()
                                    backFader.flingOut(screenPx, ms)
                                } else {
                                    backFader.onDragCancel()
                                    swipeLifted = false
                                }
                            } else {
                                swipeLifted = false
                            }
                        },
                        onDragCancel = { backFader.onDragCancel(); swipeLifted = false },
                    ) { change, amount ->
                        change.consume()
                        backFader.onDrag(change, amount)
                    }
                }
                .then(if (previewOnly) Modifier else Modifier
                    .lyricRotary(listState) { markScrollInput() }
                    .focusRequester(crownFocus)
                    .focusable()),
        ) {
            // 默认主题背景由 AppRoot 全局层负责；m3e 仍由页面自带；右滑拖动或下层预览仍挂载期间保留遮底，杜绝回弹结束帧闪出下层播放器。
            val keepRevealBackdrop = swipeRevealActive || (!previewOnly && com.netmusiclite.ui.nav.LocalClassicPrevMounted.current)
            if (m3e || keepRevealBackdrop) {
                com.netmusiclite.ui.components.AppBackground(route = Routes.LYRICS, prepareResources = false)
            }
            val lyricBg = ambientSurfaceColor()
            if (lyricBg != Color.Transparent) {
                Box(Modifier.fillMaxSize().background(lyricBg))
            }
            
            //   位置很关键：① 在背景之上、歌词之下；② 在**本页的滑动层内部**（外层
            //   Box 的 graphicsLayer 由 backFader 驱动）—— 所以歌词页 ⇄ 播放页的横向滑动
            //   会把遮罩和文字一起带走，观感上是"渐渐出现/消失"，而不是全局背景层上
            
            LyricReadabilityVeil(
                styleNeedsVeil = coverBlur || lyricsFrost,
                inkIsLight = lyricInkColor.luminance() > 0.5f,
            )
            // 禁用列表边缘 stretch 拉伸（Android 12+ 果冻回弹）：歌词页高频触边（自动跟随+表冠滚），
            // 拉伸回弹在圆表上被放大观感且费 GPU —— 关闭后到边即停，回弹彻底消失
            //
            
            //   旧结构 = 底层整屏模糊歌词 + 上层清晰歌词用 DstIn 擦掉上下边缘露出底层
            //   （模糊层走 GPU 的 Modifier.blur，API 31+ 才生效 —— 三星表就是它整屏发糊）。
            //   现在只剩一层：直接把**歌词自己**在上下边缘用垂直渐变淡出（DstIn 乘 alpha）。
            //   渐变关键点：距边框 16px 内为完全透明，之后 55dp 内渐变过渡到全不透明。
            //   edgeK→0（手动浏览中）时边缘 alpha→1，等于完全不淡出，歌词全清晰。
            //   「发音」胶囊在下面最后绘制，不受这层影响。
            //   edgeFadeActive 在上方定义（淡出量归零时整层退出组合，省一次离屏合成）。
            // Measure without placement: pre-render only two upcoming masks, with no hit targets.
            val ahead = LyricPlayback.prefetch(activeIdx, lastVisible, lines.size, lyricBlurActive && !previewOnly)
            if (!ahead.isEmpty()) {
                Layout(
                    modifier = Modifier.clearAndSetSemantics { },
                    content = {
                        for (i in ahead) androidx.compose.runtime.key(i) {
                            val line = lines[i]
                            LyricRow(
                                modifier = Modifier.widthIn(max = rowWidth).fillMaxWidth(),
                                masks = masks, prepareBlur = true, seekTimeMs = line.timeMs,
                                signedDistance = { 0f }, stretchAmount = { 0f }, glideOffset = { 0f },
                                sweepFrac = { -1f }, lineIndex = i, tint = lyricInkColor,
                                mainText = line.text, translation = trans.translationFor(line),
                                roma = romaMap.nearFor(line.timeMs), showRoma = showRoma,
                                subAlpha = if (coverBlur) LYRIC_SUB_ALPHA_COVER else 0.70f,
                            )
                        }
                    },
                ) { children, constraints ->
                    children.forEach { it.measure(constraints.copy(minWidth = 0, minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity)) }
                    layout(0, 0) {}
                }
            }
            lyricBody(
                Modifier
                    .fillMaxSize()
                    .then(
                        // 淡出量归零时渐变是恒等变换，做与不做画面完全一致，但离屏合成是实打实的开销。
                        if (!edgeFadeActive) Modifier
                        else Modifier
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                val end = ((lyricEdgeCorePx + lyricEdgeSpreadPx) / size.height)
                                    .coerceIn(0.02f, 0.49f)
                                // DstIn：src.alpha 直接乘进目标 alpha —— 边缘 alpha 越接近 0 淡得越干净。
                                // edgeK=1 → 最外沿 alpha=0（完全淡出）；edgeK=0 → 边缘 alpha=1（不淡出）。
                                val edgeAlpha = 1f - edgeK
                                drawRect(
                                    Brush.verticalGradient(
                                        0f to Color.Black.copy(alpha = edgeAlpha),
                                        end to Color.Black,
                                        1f - end to Color.Black,
                                        1f to Color.Black.copy(alpha = edgeAlpha),
                                    ),
                                    blendMode = BlendMode.DstIn,
                                )
                            }
                    ),
            )

            LyricSeekControls(
                modifier = Modifier.align(Alignment.Center),
                browsing = browsing,
                target = target,
                durationMs = PlayerEngine.durationMs,
                color = PlayTextPrimary,
            ) { ms ->
                PlayerEngine.seekTo(ms)
                lastScrollInputRt[0] = 0L
                userScrolling = false
            }

            if (m3e && !previewOnly && lines.isNotEmpty()) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = userScrolling || listState.isScrollInProgress,
                    modifier = Modifier.align(Alignment.CenterEnd),
                    enter = fadeIn(tween(150)),
                    exit = fadeOut(tween(250)),
                ) {
                    androidx.wear.compose.material3.ScrollIndicator(state = listState)
                }
            } else if (!m3e) CircularSideProgress(
                progress = {
                    val count = lines.size
                    val active = activeIdx
                    if (count == 0) 0.15f else ((active + 1).toFloat() / (count + 1)).coerceIn(0.15f, 1f)
                },
                modifier = Modifier.fillMaxSize(),
                // 与歌词墨色同源：取色 / 封面模糊风格跟专辑封面主题色，自定义风格跟壁纸
                
                accent = if (AppearancePrefs.playShowsWallpaper) {
                    PlayAccent
                } else {
                    PlaySongAccent
                },
            )
            
            //   之前是按钮恒在、没有罗马音时置灰 —— 置灰仍然占着顶部那条位置。
            //   现在这首歌没有 roma 数据就整个不画，顶部干净。
            if (!AppearancePrefs.isM3e && romaMap.values.any { it.isNotBlank() }) {
                ArcPill(
                    label = "发音",
                    active = showRoma,
                    onToggle = { showRoma = !showRoma },
                    modifier = Modifier.align(Alignment.TopCenter).offset(y = 10.5.dp),
                    
                    //   风格，与歌词墨色/边弧同源）；自定义风格（透壁纸）仍然跟壁纸。
                    
                    activeColor = if (AppearancePrefs.playShowsWallpaper) {
                        PlayAccent
                    } else {
                        PlaySongAccent
                    },
                )
            }
            if (!m3e && swipeRevealActive) {
                com.netmusiclite.ui.components.ClassicSwipeScrimOverlay(backFader)
            }
        }
    }
}

@Composable
private fun LyricRow(
    browseProgress: () -> Float = { 0f },
    browseScale: Float = 1f,
    browseAlpha: Float = 0.72f,
    masks: android.util.LruCache<Int, ImageBitmap>,
    prepareBlur: Boolean,
    modifier: Modifier,
    seekTimeMs: Long,
    

    onSeek: (Long) -> Unit = { PlayerEngine.seekTo(it) },
    signedDistance: () -> Float,
    stretchAmount: () -> Float,
     
    glideOffset: () -> Float,
    

    sweepFrac: () -> Float,
    

    lineIndex: Int = -1,
    sweepOwner: Int = -1,
    

    focusDim: Float = 0f,
    

    karaokeDimBase: Float = LYRIC_KARAOKE_DIM,
    

    tint: Color,
    mainText: String,
    translation: String? = null,
    roma: String? = null,
    showRoma: Boolean,
    

    halo: Color? = null,
     
    words: List<LyricWord>? = null,
     
    karaokeOn: Boolean = false,
    lowPerformance: Boolean = false,
    

    blurAlpha: () -> Float = { 0f },
    

    linePosMs: () -> Float = { Float.NaN },
     
    subAlpha: Float = 0.70f,
) {
    // 逐字明暗使用主歌词的真实字符框，兼容换行和居中排版。
    // 只有需要逐字的行才登记回调 —— 其余行连这次 lambda 分配都不做。
    // 存的是**可空**列表本身（而不是「非空 + 布尔」两件套）：绘制期那条 `!= null` 判定
    // 才拿得到智能转换，逐帧路径上不用再写一次 !! 或局部兜底。
    val karaokeWords = if (karaokeOn) words else null
    val fontScale = LyricPlayback.scale(AppearancePrefs.lyricPercent)
    val mainStyle = mainLyricStyle(fontScale)
    val translationSize = LyricsDisplayMetrics.TRANSLATION_SP.sp * fontScale
    var layoutRes by remember { mutableStateOf<TextLayoutResult?>(null) }
    
    //   CompositionLocal 只能在组合上下文里读，绘制 lambda 里读不了（见扫光底噪分支）
    val sweepLight = playLightTheme
    
    //   不能走 RenderEffect（API 31+）；也**不能**用 GraphicsLayer.toImageBitmap ——
    //   真机日志实证它在 API 30 上对 RenderNode 层抓出来是全透明图（snap 尺寸正常但无像素）。
    //   这里改为：直接用本行**真实的 TextLayoutResult**（主文/罗马音/译文各自的排版结果）
    //   画进一张透明位图，再对字形的 alpha 做高斯 —— 同源同排版，与清晰版逐像素对齐。
    
    //     初版用 GlassBlur（Blurry/RenderScript）糊整张 RGBA 图，真机出现两个问题：
    
    //     ② RenderScript 上下文是进程级的，Blurry 每次 `releaseAllContexts()`，多行并发
    //        会互相销毁上下文 → libRSDriver 空指针原生崩溃（22:37 真机 crash 栈实证）。
    //     现在位图里只有**白色字形**，高斯只作用在 alpha（覆盖度）上，颜色绘制期用
    //     `ColorFilter.tint(tint, SrcIn)` 上 —— 既不黑、也彻底绕开 RenderScript。
    //   同源同排版，字形与清晰版逐像素对齐。
    
    //   低性能模式不建图；手动滑动时只是不画（blurAlpha=0），不销毁缓存。
    val rowDensity = androidx.compose.ui.platform.LocalDensity.current
    val rowLayoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
    var rowSize by remember { mutableStateOf(IntSize.Zero) }
    var romaLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var transLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var blurredRow by remember(
        masks, lineIndex,
        mainText, translation, roma, showRoma, subAlpha,
        rowSize, layoutRes, romaLayout, transLayout,
    ) { mutableStateOf<ImageBitmap?>(masks.get(lineIndex)) }
    // 模糊位图是白色字形遮罩：颜色在绘制期用它上色（SrcIn 只取 alpha），永不发黑
    val blurTint = remember(tint) { ColorFilter.tint(tint, BlendMode.SrcIn) }
    LaunchedEffect(
        masks, lineIndex, prepareBlur, AppearancePrefs.lyricBlur, lowPerformance, rowSize, mainText, translation, roma, showRoma, subAlpha,
        layoutRes, romaLayout, transLayout,
    ) {
        if (!prepareBlur || blurredRow != null || !AppearancePrefs.lyricBlur || lowPerformance ||
            rowSize.width <= 0 || rowSize.height <= 0
        ) return@LaunchedEffect
        val main = layoutRes ?: return@LaunchedEffect
        val showRomaNow = showRoma && !roma.isNullOrEmpty()
        val transNow = translation?.takeIf { it.isNotBlank() && it.trim() != mainText.trim() }
        if (showRomaNow && romaLayout == null) return@LaunchedEffect
        if (transNow != null && transLayout == null) return@LaunchedEffect
        val w = rowSize.width
        val h = rowSize.height
        val padH = with(rowDensity) { LYRIC_ROW_PAD_H.toPx() }
        val padV = with(rowDensity) { LYRIC_ROW_PAD_V.toPx() }
        // 与 LyricRow 的 Column 完全同源：主文 → 罗马音 → 译文，横向居中、无额外间距
        val full = ImageBitmap(w, h)
        // 新位图内容按文档不保证可用：先清成透明，杜绝残留像素被糊成暗块
        full.asAndroidBitmap().eraseColor(android.graphics.Color.TRANSPARENT)
        val canvas = androidx.compose.ui.graphics.Canvas(full)
        androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(
            rowDensity, rowLayoutDirection, canvas,
            androidx.compose.ui.geometry.Size(w.toFloat(), h.toFloat()),
        ) {
            var y = padV
            // 只画**白色**字形：模糊后只保留 alpha（覆盖度），颜色由绘制期的 tint 决定
            fun drawCentered(l: TextLayoutResult, alpha: Float) {
                val x = padH + ((w - padH * 2f - l.size.width) / 2f)
                drawText(l, color = Color.White.copy(alpha = alpha), topLeft = Offset(x, y))
                y += l.size.height
            }
            drawCentered(main, 1f)
            if (showRomaNow) romaLayout?.let { drawCentered(it, subAlpha) }
            if (transNow != null) transLayout?.let { drawCentered(it, subAlpha) }
        }
        val out = withContext(Dispatchers.Default) {
            runCatching {
                val src = full.asAndroidBitmap()
                // 62.5% 分辨率再糊：σ=1.6 ≈ 全分辨率 σ2.6，比上一版轻约 20%
                val sw = (src.width * LYRIC_ROW_BLUR_SCALE).roundToInt().coerceAtLeast(1)
                val sh = (src.height * LYRIC_ROW_BLUR_SCALE).roundToInt().coerceAtLeast(1)
                val small = if (sw < src.width) {
                    android.graphics.Bitmap.createScaledBitmap(src, sw, sh, true)
                } else src

                val blurred = ImageBlur.alphaMaskGaussian(small, LYRIC_ROW_BLUR_SIGMA)
                if (small !== src) small.recycle()
                blurred?.asImageBitmap()
            }.getOrNull()
        } ?: return@LaunchedEffect
        android.util.Log.i("LyricBlur", "row=$lineIndex ready ${out.width}x${out.height}")
        masks.put(lineIndex, out)
        blurredRow = out
    }
    // 流畅度专项（骁龙 W5）：
    
    //    既不产生换句时的重排版，也保证折行点/每行字数恒定。
    //    连续动画仍只走 graphicsLayer。
    
    //    TextStyle，会让 Paragraph 缓存整体失效，等价于每帧重排版。现在文字颜色全部为常量，
    //    明暗完全由图层 alpha 承担，并且随「与当前行的连续距离」连续变化。
    // ③ 同二代：行距拉伸回弹也走 translationY —— 只推间距、不动字形、不触发布局。
    
    //    drawWithContent 的调用点），强度逐帧渐变也不触发任何文本测量/排版。
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .onSizeChanged { rowSize = it }
            .clickable(
                enabled = seekTimeMs >= 0 && seekTimeMs < PlayerEngine.durationMs,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onSeek(seekTimeMs) }
            .graphicsLayer {
                // 唯一每帧变化的状态在这里求值（延迟读）：只失效本行图层，
                // 不触发重组合，也不触发任何文本测量/排版
                val d = signedDistance()
                val mix = browseProgress()
                val normalScale = if (lowPerformance) 1f else 1f - LYRIC_SCALE_DEPTH * lyricScaleAmount(d)
                val scale = normalScale + (browseScale - normalScale) * mix
                scaleX = scale
                scaleY = scale
                val normalAlpha = if (lowPerformance) LyricsDisplayMetrics.lowPowerAlpha(d)
                    else lyricBrightness(d) * (1f - 0.18f * d.coerceIn(0f, 1f))
                alpha = normalAlpha + (browseAlpha - normalAlpha) * mix
                val stretch = if (lowPerformance) 0f else d * size.height * LYRIC_STRETCH_PEAK * stretchAmount()
                translationY = (stretch + glideOffset()) * (1f - mix)
            }
            
            //   放在 graphicsLayer 之后、padding 之前：绘制范围 = 整行（含内边距），
            //   光斑可以完整地从行左端扫到右端，不会被内边距提前截断。
            .drawWithContent {
                if (lowPerformance) {
                    drawContent()
                    return@drawWithContent
                }
                val d = signedDistance()
                val f = sweepFrac()
                // 与焦点行的连续距离（1 = 焦点行，0 = 焦点带外）：扫光与逐字点亮共用。
                // 延迟读（绘制期求值）⇒ anchorPos 逐帧变化不引起任何重组合/重排版。
                val focusK = (1f - abs(d) / LYRIC_SWEEP_BAND).coerceIn(0f, 1f)
                
                //   只在背景为浅色触发」）：强度跟着 anchorPos 走同一条连续曲线，
                //   换行时和歌词光晕一起滑过去，不会 10% 硬跳。实现见 drawFocusDim。
                val dimK = focusDim * lyricHaloAmount(d)
                
                //   渐变出现」）：先在本行内容**底下**铺一层晕 —— 强度 hk 由与焦点行的
                //   连续距离 d 在绘制期求值（延迟读，零重组/零重排版）：
                //     静止时 |d| ∈ {0,1,2…} ⇒ 恰好只有聚焦那一行 hk = 1；
                //     切换歌词 d 连续滑动 0⇄1 ⇒ 光晕随整列滑动渐变出现/消失。
                //   NaN = 边缘模糊镜像层（只在屏幕最上下缘露出）不做，省一次离屏合成。
                if (halo != null && !f.isNaN()) {
                    val hk = lyricHaloAmount(d)
                    if (hk > 0.01f) {
                        // 光晕只取字形**轮廓**，走原始内容（不带压暗层 —— 那会变成 9 层离屏）
                        drawFocusHalo(drawOriginal = { drawContent() }, color = halo, k = hk)
                    }
                }
                // 逐字只决定已唱/未唱的明暗；扫光始终复用下面的整行时间轴。
                // 用每个字符的排版框做遮罩，自动换行和译文不再被水平前沿误伤。
                val kw = karaokeWords
                val lr = layoutRes
                val pos = if (kw != null && focusK > 0.01f) linePosMs() else Float.NaN
                val karaokeNow = kw != null && lr != null && !pos.isNaN() && focusK > 0.01f
                val textLeft = if (lr != null) (size.width - lr.size.width) / 2f else 0f
                val textTop = LYRIC_ROW_PAD_V.toPx()
                val drawLine: () -> Unit = {
                    if (karaokeNow) {
                        drawKaraokeDim(
                            drawOriginal = { drawContent() },
                            words = kw!!,
                            posMs = pos,
                            layout = lr!!,
                            left = textLeft,
                            top = textTop,
                            dim = 1f - (1f - karaokeDimBase) * focusK,
                        )
                    } else {
                        drawContent()
                    }
                }
                
                //   （底噪 + 光带都擦掉），已唱到的字保持原有亮度（"逐字效果亮度不变"）。
                val revealMask: (() -> Unit)? = if (karaokeNow) {
                    {
                        drawCharProgressMask(
                            words = kw!!,
                            posMs = pos,
                            layout = lr!!,
                            left = textLeft,
                            top = textTop,
                            skipOpaque = false,
                        ) { p -> p }
                    }
                } else null
                // NaN = 本层不做扫光（边缘模糊镜像层用，见调用处：那层只在屏幕最上下缘露出，
                // 而焦点行恒在屏幕中央，画了也看不见，白费一次离屏合成 + 一次文本重绘）
                //
                
                //   旧版这里是「所有进入焦点带的行走 × focusK」—— 换行瞬间上一行 focusK 仍是 1、
                //   却拿到**新一句**刚归零的 f，于是光带在上一行左端又亮一次，再淡出、再在新行
                //   从左端重扫 ⇒ 「同一句歌词在不同行串行扫」。现在逐行判定归属：
                //     · owns = 本行就是当前句所在的行 ⇒ 画光带、强度**不再乘 focusK**
                //       （本行自己的 graphicsLayer alpha 已经在做「进入/离开」的渐变）；
                //     · 非 owns 行 ⇒ 只有底噪（浅色主题恒 0），一次光带都不画。
                val owns = lineIndex >= 0 && lineIndex == sweepOwner
                val bandOn = f >= 0f && owns
                
                //   所以浅色主题下底噪置 0，只保留**移动光带**那一下（瞬时白光扫过字形）。
                
                //   两个主题共用同一条光带、同一套位置/时长，观感完全同步。
                val base = if (sweepLight) 0f else LYRIC_SWEEP_BASE * focusK
                // 归属行不乘 focusK：那句歌词一开口光带就该在它自己身上，
                // 不能等 630ms 的锚点滑到位才显形（旧版正是靠上一层行「借」了这 630ms 的亮度）
                val peak = if (bandOn) LYRIC_SWEEP_PEAK else base
                // 本行要不要画扫光层：f 为 NaN（低性能/无逐字）或底噪/峰值都归零时整层不做。
                // 旧版这里走的是「paint(); return」，现在改成布尔量 —— 因为内容只画一遍、
                // 最后统一过「聚焦压暗」（见下面的 drawRow）。
                val sweepOn2 = !f.isNaN() && peak > 0.01f
                val w = size.width
                val h = size.height
                
                // · 单行句子：一条横贯整行的径向光带 —— 与改动前**完全一致**（零回归）。
                // · 折成多行的句子：光带**按显示行逐行推进** ——
                //     f 先按各显示行的行宽加权分段（短行分到的时长按比例少 ⇒ 光的"字速"恒定），
                //     光斑只落在当前这一行的行框内（径向按行高纵向压扁成椭圆，别行只剩底噪），
                //     行内仍然走「行左端外侧 → 行右端外侧」的同一套几何。
                //   ⇒ 观感是光沿着字一行一行走下来，而不是一根竖光柱同时压过好几行。
                val lrp = lr
                var radius = (w * LYRIC_SWEEP_RADIUS).coerceAtLeast(1f)
                var cx = -radius + f.coerceIn(0f, 1f) * (w + radius * 2f)
                var cy = h / 2f
                var vScale = 1f
                if (bandOn && lrp != null && lrp.lineCount > 1) {
                    val count = lrp.lineCount
                    val textLeft = (w - lrp.size.width) / 2f
                    val textTop = LYRIC_ROW_PAD_V.toPx()
                    // 每行的行进宽度（不取整行宽：短行光斑同比缩小，扫得快些才对得上"字速"）
                    val widths = FloatArray(count) { i ->
                        (lrp.getLineRight(i) - lrp.getLineLeft(i)).coerceAtLeast(1f)
                    }
                    var total = 0f
                    for (i in widths.indices) total += widths[i]
                    var acc = f.coerceIn(0f, 1f) * total
                    var li = 0
                    var local = 0f
                    while (li < count) {
                        val last = li == count - 1
                        if (acc <= widths[li] || last) {
                            local = (acc / widths[li]).coerceIn(0f, 1f)
                            break
                        }
                        acc -= widths[li]
                        li++
                    }
                    val lineW = widths[li]
                    val left = textLeft + lrp.getLineLeft(li)
                    val top = textTop + lrp.getLineTop(li)
                    val bottom = textTop + lrp.getLineBottom(li)
                    radius = (lineW * LYRIC_SWEEP_RADIUS).coerceAtLeast(1f)
                    cx = left - radius + local * (lineW + radius * 2f)
                    cy = (top + bottom) / 2f
                    // 纵向压扁：竖直半径 ≈ 0.62 行高 ⇒ 光只盖住本行，不会糊到上下邻行
                    vScale = (((bottom - top) * 0.62f) / radius).coerceIn(0.04f, 1f)
                } else {
                    // 光斑半径与中心：frac = 0 时整个光斑在行左端外侧，= 1 时已扫出右端外侧
                    radius = (w * LYRIC_SWEEP_RADIUS).coerceAtLeast(1f)
                    cx = -radius + f.coerceIn(0f, 1f) * (w + radius * 2f)
                }
                
                //   背景光晕（BlendMode.Plus 的径向白光）已整体删除 —— 光只经下面的
                //   drawLyricSweep 以 SrcIn 剪影落在字形不透明像素上，行的底色不再发光。
                //
                
                //   压在最后是因为它必须作用在"最终观感"上 —— 塞在扫光层里面的话，
                
                //   顺带把每帧的文本绘制从 3 遍降到 2 遍（扫光层本来就要重画一遍剪影）。
                val drawRow: () -> Unit = {
                    drawLine()
                    if (sweepOn2) {
                        // ── 字形提亮 + 白色光线扫过（画在文字之上，见 drawLyricSweep）──
                        drawLyricSweep(
                            drawOriginal = { drawLine() },
                            base = base,
                            peak = peak,
                            cx = cx,
                            radius = radius,
                            cy = cy,
                            vScale = vScale,
                            revealMask = revealMask,
                        )
                    }
                }
                if (dimK > 0.004f) {
                    drawFocusDim(drawOriginal = drawRow, amount = dimK)
                } else {
                    drawRow()
                }
            }
            
            //   （见 lyricBlurAmount）。三种状态：
            //     · 0      → 清晰原文（滑动中/当前行/前奏）；
            //     · 1      → 只画预模糊位图（一张 quad，比文字更便宜）；
            //     · 0~1    → 清晰层与模糊层交叉淡化（换句的 630ms 渐变，绝不硬切）。
            //   两层同源于本行真实 TextLayoutResult、逐像素对齐，过渡中不会出现重影位移。
            .drawWithContent {
                val b = blurredRow
                val k = blurAlpha() * lyricBlurAmount(signedDistance())
                when {
                    b == null || k <= 0.003f -> drawContent()
                    k >= 0.997f -> drawImage(
                        image = b,
                        colorFilter = blurTint,
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                        filterQuality = FilterQuality.Medium,
                    )
                    else -> {
                        // 清晰层整体乘 α=(1-k)：单次小图层，只有正在换句的那两行会走到这里
                        drawIntoCanvas { canvas ->
                            canvas.saveLayer(
                                Rect(0f, 0f, size.width, size.height),
                                Paint().apply { alpha = 1f - k },
                            )
                            drawContent()
                            canvas.restore()
                        }
                        drawImage(
                            image = b,
                            alpha = k,
                            colorFilter = blurTint,
                            dstOffset = IntOffset.Zero,
                            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                            filterQuality = FilterQuality.Medium,
                        )
                    }
                }
            }
            .padding(horizontal = LYRIC_ROW_PAD_H, vertical = LYRIC_ROW_PAD_V),
    ) {
        Text(
            mainText,
            style = mainStyle,
            
            
            //   明暗分层仍由外层 graphicsLayer 的 alpha 承担，这里只定色相。
            color = tint,
            // 逐字明暗用排版结果定位每个字符：
            // 只在有逐字数据的行登记回调。写的是**只被绘制期读**的状态 ⇒ 只让本行重绘，
            // 不引起重组、不触发第二次测量（本页铁律见 LyricRow 顶部注释）。
            
            //   getLineTop… 拿到每个显示行的行框；没有这份排版就只能退回"竖光柱压整块"。
            //   回调只在文本重新测量时触发（本页文本排版是常量），写入的 state 只被绘制期读。
            onTextLayout = { l: TextLayoutResult -> layoutRes = l },
        )
        if (showRoma && !roma.isNullOrEmpty()) {
            Text(
                roma,
                fontSize = LyricsDisplayMetrics.ROMA_SP.sp * fontScale,
                lineHeight = LyricsDisplayMetrics.ROMA_LINE_SP.sp * fontScale,
                color = tint.copy(alpha = subAlpha),
                textAlign = TextAlign.Center,
                // 模糊行位图复用同一份排版结果（见 blurredRow），保证字形逐像素同源
                onTextLayout = { romaLayout = it },
            )
        }
        
        //   本地 lrc 有两种常见写法会让**译文与主歌词内容完全相同** ——
        //   ① 同一时间戳把原文行重复写了两遍；② 一行里挂两个相同的时间标签。
        //   两者都会被解析成「主歌词 + 内容一模一样的译文」，上下两行同样的字 = 重影。
        //   这里做最后一道兜底：译文与主歌词（去空白后）相同就不画。
        val transShown = translation?.takeIf { it.isNotBlank() && it.trim() != mainText.trim() }
        if (transShown != null) {
            Text(
                transShown,
                fontSize = translationSize,
                letterSpacing = 0.012.em,
                lineHeight = translationSize * 1.20f,
                color = tint.copy(alpha = subAlpha),
                textAlign = TextAlign.Center,
                onTextLayout = { transLayout = it },
            )
        }
    }
}

@Composable
private fun ArcPill(
    label: String,
    active: Boolean,
    
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    

    activeColor: Color = Accent,
    onToggle: () -> Unit = {},
) {
    
    //   而浅色板 TextSecondary = 70% 黑，深字压深玻璃。按已定规范「浅色未选中 = 纯白 + 深字」
    //   （与排行页胶囊一致）单独做一套；深色主题维持原玻璃底 + 浅灰字。
    //   选中态两主题统一：Accent 实底 + 反色字（Accent/OnAccent 本身随主题自适应）。
    
    //   （activeColor 在作用域内是翻过的专辑主题色，用全局 OnAccent 会与之脱钩）。
    val light = playLightTheme
    val foreground = when {
        active -> onColorFor(activeColor)
        !enabled -> PlayTextSecondary.copy(alpha = 0.4f)
        light -> PlayTextPrimary
        else -> PlayTextSecondary
    }
    Text(
        label,
        fontSize = 10.sp,
        color = foreground,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) activeColor else if (light) Color.White else Color(0xB3202020))
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onToggle,
            )
            .padding(horizontal = 11.dp, vertical = 4.dp),
    )
}

private data class LyricSeekPoint(val index: Int?, val timeMs: Long)

private fun lyricSeekTarget(
    state: LazyListState,
    lines: List<LyricLine>,
    headerCount: Int,
    inset: Float,
): LyricSeekPoint? {
    val layout = state.layoutInfo
    // LazyColumn offsets exclude the half-screen content padding.
    val center = (layout.viewportStartOffset + layout.viewportEndOffset) / 2f
    var previous: LyricLine? = null
    var previousEnd = 0f
    for (row in layout.visibleItemsInfo) {
        val index = row.index - headerCount
        val line = lines.getOrNull(index) ?: continue
        val pad = inset.coerceAtMost(row.size / 3f)
        val top = row.offset + pad
        val bottom = row.offset + row.size - pad
        if (center < top) {
            val from = previous?.timeMs ?: return LyricSeekPoint(null, line.timeMs)
            val fraction = ((center - previousEnd) / (top - previousEnd)).coerceIn(0f, 1f)
            return LyricSeekPoint(null, from + ((line.timeMs - from) * fraction).toLong())
        }
        if (center <= bottom) return LyricSeekPoint(index, line.timeMs)
        previous = line
        previousEnd = bottom
    }
    return previous?.let { LyricSeekPoint(null, it.timeMs) }
}

@Composable
private fun LyricSeekControls(
    modifier: Modifier,
    browsing: Boolean,
    target: androidx.compose.runtime.State<LyricSeekPoint?>,
    durationMs: Long,
    color: Color,
    onSeek: (Long) -> Unit,
) {
    val available by remember(target) { derivedStateOf { target.value != null } }
    val visible = browsing && available
    val edge = with(androidx.compose.ui.platform.LocalDensity.current) { 12.dp.roundToPx() }
    androidx.compose.animation.AnimatedVisibility(
        visible = visible, modifier = modifier,
        enter = fadeIn(tween(200)), exit = fadeOut(tween(200)),
    ) {
        val seconds by remember(target, durationMs) {
            derivedStateOf { (target.value?.timeMs ?: 0L).coerceIn(0L, durationMs.coerceAtLeast(0L)) / 1000L }
        }
        val gap by remember(target) { derivedStateOf { target.value?.index == null } }
        val lineAlpha by animateFloatAsState(if (visible && gap) 0.7f else 0f, tween(150), label = "seek gap")
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}",
                modifier = Modifier.animateEnterExit(
                    enter = slideInHorizontally(tween(300)) { -it - edge },
                    exit = slideOutHorizontally(tween(300)) { -it - edge },
                ),
                color = color.copy(alpha = 0.72f), fontSize = 11.sp, fontWeight = FontWeight.Normal,
                maxLines = 1,
            )
            Box(Modifier.weight(1f).padding(horizontal = 10.dp).height(2.dp)
                .background(color.copy(alpha = lineAlpha), RoundedCornerShape(50)))
            Box(
                Modifier.animateEnterExit(
                    enter = slideInHorizontally(tween(300)) { it + edge },
                    exit = slideOutHorizontally(tween(300)) { it + edge },
                ).size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable(enabled = visible) {
                    target.value?.let { onSeek(it.timeMs.coerceIn(0L, durationMs)) }
                },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.PlayArrow, "跳转到歌词时间", Modifier.size(24.dp), tint = color)
            }
        }
    }
}
