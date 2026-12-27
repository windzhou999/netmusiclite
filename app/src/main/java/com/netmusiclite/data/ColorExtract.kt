package com.netmusiclite.data

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.google.android.material.color.utilities.Hct

internal fun dominantColorOf(bmp: Bitmap, fallback: Color): Color {
    val w = bmp.width
    val h = bmp.height
    val n = w * h
    if (n == 0) return fallback
    val px = IntArray(n)
    bmp.getPixels(px, 0, w, 0, 0, w, h)
    val count = IntArray(4096)
    val sumR = IntArray(4096)
    val sumG = IntArray(4096)
    val sumB = IntArray(4096)
    var used = 0L
    var allR = 0L
    var allG = 0L
    var allB = 0L
    for (p in px) {
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        allR += r
        allG += g
        allB += b
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val sat = if (max == 0) 0 else (max - min) * 255 / max
        if (max < 36 || sat < 26 || (max > 232 && sat < 40)) continue
        val key = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
        count[key]++
        sumR[key] += r
        sumG[key] += g
        sumB[key] += b
        used++
    }
    var best = -1
    for (i in 0 until 4096) if (count[i] > (if (best < 0) 0 else count[best])) best = i
    if (best >= 0 && used > 0 && count[best] * 8 >= used) {
        return monetSeedOf(
            Color(
                red = sumR[best] / count[best],
                green = sumG[best] / count[best],
                blue = sumB[best] / count[best],
            ),
        )
    }
    if (used > 0) {
        return monetSeedOf(
            Color(
                red = (allR / used).toInt(),
                green = (allG / used).toInt(),
                blue = (allB / used).toInt(),
            ),
        )
    }
    return monetSeedOf(
        Color(
            red = (allR / n).toInt(),
            green = (allG / n).toInt(),
            blue = (allB / n).toInt(),
        ),
    )
}

private fun monetSeedOf(color: Color): Color {
    val hct = Hct.fromInt(color.toArgb())
    val chroma = if (hct.chroma < 6.0) hct.chroma else hct.chroma.coerceIn(18.0, 48.0)
    val tone = hct.tone.coerceIn(20.0, 80.0)
    return Color(Hct.from(hct.hue, chroma, tone).toInt())
}
