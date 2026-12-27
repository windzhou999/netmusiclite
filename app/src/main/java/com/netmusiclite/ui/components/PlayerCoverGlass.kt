package com.netmusiclite.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import com.netmusiclite.data.AppearancePrefs
import com.netmusiclite.data.CoverBackdrop
import com.netmusiclite.data.M3eBackgroundStyle
import kotlin.math.pow

internal fun playerCoverGlassMatchesBackground(): Boolean =
    AppearancePrefs.isM3e && !AppearancePrefs.playerCover && AppearancePrefs.m3eBackgroundStyle == M3eBackgroundStyle.COVER_BLUR

internal data class PlayerControlShade(val fill: Color, val stroke: Color)

 
private const val LIGHT_BACKDROP_THRESHOLD = 0.5f
private const val CONTRAST_ALPHA = 0.15f
private const val STROKE_ALPHA = 0.30f

 
internal fun playerBackdropSrgbLuminance(): Float {
    val layer = CoverBackdrop.current ?: return 0.5f
    return layer.luminance.coerceIn(0f, 1f).pow(1f / 2.2f)
}

/*
 * ★ 2026-10-17 二次修正：15% 必须按**控件所在位置**的局部背景算。
 *   第一版用整张成图的平均亮度反算 shade，深/浅渐变的封面上（本机播放页顶部亮、底部暗）
 *   把同一个 alpha 盖到所有位置，实测局部只差 2~6%，达不到用户要的 15%。
 *   这里直接对页面正在画的那张模糊底图（CoverBackdrop.current.image）按
 *   `Image(fillMaxSize, ContentScale.Crop)` 的同一映射取像素，逐控件算局部亮度。
 *   PixelMap 按底图实例缓存（底图只有 96px 级），只在主线程读。
 */
private var sampledImage: androidx.compose.ui.graphics.ImageBitmap? = null
private var sampledPixels: androidx.compose.ui.graphics.PixelMap? = null

internal fun clearPlayerCoverSample() {
    sampledImage = null
    sampledPixels = null
}

 
internal fun playerBackdropSrgbLuminanceAt(
    xPx: Float,
    yPx: Float,
    viewportW: Float,
    viewportH: Float,
): Float {
    val layer = CoverBackdrop.current ?: return 0.5f
    if (viewportW <= 1f || viewportH <= 1f) return playerBackdropSrgbLuminance()
    val image = layer.image
    val pixels = if (image === sampledImage) {
        sampledPixels ?: image.toPixelMap().also { sampledImage = image; sampledPixels = it }
    } else {
        image.toPixelMap().also { sampledImage = image; sampledPixels = it }
    }
    val scale = maxOf(viewportW / pixels.width, viewportH / pixels.height)
    val offX = (viewportW - pixels.width * scale) / 2f
    val offY = (viewportH - pixels.height * scale) / 2f
    val ix = ((xPx - offX) / scale).toInt().coerceIn(0, pixels.width - 1)
    val iy = ((yPx - offY) / scale).toInt().coerceIn(0, pixels.height - 1)
    val c = pixels[ix, iy]
    return (0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue).coerceIn(0f, 1f)
}

 
internal fun contrastShadeFor(backdropSrgb: Float): PlayerControlShade {
    val c = backdropSrgb.coerceIn(0.02f, 0.98f)
    val light = c >= LIGHT_BACKDROP_THRESHOLD
    val fill = if (light) {
        Color.Black.copy(alpha = CONTRAST_ALPHA)
    } else {
        // 亮 15%：sRGB 合成 c' = c(1-a)+a = 1.15c
        val a = (CONTRAST_ALPHA * c / (1f - c)).coerceIn(0.02f, 0.30f)
        Color.White.copy(alpha = a)
    }
    val stroke = if (light) Color.Black.copy(alpha = STROKE_ALPHA)
    else Color.White.copy(alpha = STROKE_ALPHA)
    return PlayerControlShade(fill, stroke)
}

 
internal fun playerControlShade(): PlayerControlShade =
    contrastShadeFor(playerBackdropSrgbLuminance())
