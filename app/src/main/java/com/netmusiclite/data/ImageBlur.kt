package com.netmusiclite.data

import android.graphics.Bitmap
import kotlin.math.ceil
import kotlin.math.exp

object ImageBlur {

     
    fun scaleToSide(src: Bitmap, side: Int): Bitmap {
        val maxSide = maxOf(src.width, src.height)
        if (maxSide <= side) return src
        val scale = side.toFloat() / maxSide
        val w = (src.width * scale).toInt().coerceAtLeast(1)
        val h = (src.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }

    

    fun gaussian(src: Bitmap, sigma: Float): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= 1 || h <= 1 || sigma < 0.5f) return src
        val radius = ceil(sigma * 2.5f).toInt().coerceAtLeast(1)
        val kernel = FloatArray(radius * 2 + 1)
        val denom = 2.0 * sigma * sigma
        var sum = 0.0
        for (i in -radius..radius) {
            val v = exp(-(i * i) / denom)
            kernel[i + radius] = v.toFloat()
            sum += v
        }
        for (i in kernel.indices) kernel[i] = (kernel[i] / sum).toFloat()

        val n = w * h
        val px = IntArray(n)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val rp = FloatArray(n)
        val gp = FloatArray(n)
        val bp = FloatArray(n)
        for (i in 0 until n) {
            val p = px[i]
            rp[i] = ((p shr 16) and 0xFF).toFloat()
            gp[i] = ((p shr 8) and 0xFF).toFloat()
            bp[i] = (p and 0xFF).toFloat()
        }
        // 横趟结果 → rp/gp/bp（覆盖原值），竖趟结果 → tr/tg/tb，最后合回 rp/gp/bp
        val tr = FloatArray(n)
        val tg = FloatArray(n)
        val tb = FloatArray(n)
        convolve(rp, tr, w, h, kernel, radius, true)
        convolve(gp, tg, w, h, kernel, radius, true)
        convolve(bp, tb, w, h, kernel, radius, true)
        convolve(tr, rp, w, h, kernel, radius, false)
        convolve(tg, gp, w, h, kernel, radius, false)
        convolve(tb, bp, w, h, kernel, radius, false)
        val out = IntArray(n)
        for (i in 0 until n) {
            out[i] = (0xFF shl 24) or
                (rp[i].toInt().coerceIn(0, 255) shl 16) or
                (gp[i].toInt().coerceIn(0, 255) shl 8) or
                bp[i].toInt().coerceIn(0, 255)
        }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.setPixels(out, 0, w, 0, 0, w, h)
        return bmp
    }

    

    fun alphaMaskGaussian(src: Bitmap, sigma: Float): Bitmap {
        val w = src.width
        val h = src.height
        val n = w * h
        val px = IntArray(n)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val a = FloatArray(n)
        for (i in 0 until n) a[i] = ((px[i] ushr 24) and 0xFF).toFloat()
        if (w > 1 && h > 1 && sigma >= 0.5f) {
            val radius = ceil(sigma * 2.5f).toInt().coerceAtLeast(1)
            val kernel = FloatArray(radius * 2 + 1)
            val denom = 2.0 * sigma * sigma
            var sum = 0.0
            for (i in -radius..radius) {
                val v = exp(-(i * i) / denom)
                kernel[i + radius] = v.toFloat()
                sum += v
            }
            for (i in kernel.indices) kernel[i] = (kernel[i] / sum).toFloat()
            val tmp = FloatArray(n)
            convolve(a, tmp, w, h, kernel, radius, true)
            convolve(tmp, a, w, h, kernel, radius, false)
        }
        val out = IntArray(n)
        for (i in 0 until n) {
            out[i] = (a[i].toInt().coerceIn(0, 255) shl 24) or 0x00FFFFFF
        }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.setPixels(out, 0, w, 0, 0, w, h)
        return bmp
    }

         private fun convolve(
        src: FloatArray, dst: FloatArray, w: Int, h: Int,
        kernel: FloatArray, r: Int, horizontal: Boolean,
    ) {
        val len = if (horizontal) w else h
        val other = if (horizontal) h else w
        val step = if (horizontal) 1 else w
        for (o in 0 until other) {
            val base = if (horizontal) o * w else o
            for (x in 0 until len) {
                var acc = 0f
                for (k in -r..r) {
                    var s = x + k
                    if (s < 0) s = 0 else if (s >= len) s = len - 1
                    acc += src[base + s * step] * kernel[k + r]
                }
                dst[base + x * step] = acc
            }
        }
    }

     
    fun blur(src: Bitmap, radius: Int, passes: Int = 3): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= 1 || h <= 1) return src
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val tmp = IntArray(px.size)
        repeat(passes.coerceAtLeast(1)) {
            blurDir(px, tmp, w, h, radius, true)
            blurDir(tmp, px, w, h, radius, false)
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

     
    fun blurScaled(src: Bitmap, side: Int = 220, radius: Int = 7, passes: Int = 2): Bitmap =
        blur(scaleToSide(src, side), radius, passes)

    

    fun dominantColor(src: Bitmap): androidx.compose.ui.graphics.Color {
        val bmp = scaleToSide(src, 48)
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        var r = 0L; var g = 0L; var b = 0L; var n = 0
        for (p in px) {
            val pr = (p shr 16) and 0xFF; val pg = (p shr 8) and 0xFF; val pb = p and 0xFF
            val mx = maxOf(pr, pg, pb); val mn = minOf(pr, pg, pb)
            val sat = if (mx == 0) 0 else (mx - mn) * 255 / mx
            if (mx < 40 || sat < 30) continue // 跳过暗部与灰部，避免光晕发浊
            r += pr; g += pg; b += pb; n++
        }
        if (n == 0) return androidx.compose.ui.graphics.Color.White
        val rr = (r / n).toInt(); val gg = (g / n).toInt(); val bb = (b / n).toInt()
        val peak = maxOf(rr, gg, bb).coerceAtLeast(1)
        val boost = (200f / peak).coerceIn(1f, 2.4f)
        return androidx.compose.ui.graphics.Color(
            (rr * boost).toInt().coerceIn(0, 255),
            (gg * boost).toInt().coerceIn(0, 255),
            (bb * boost).toInt().coerceIn(0, 255),
        )
    }

    private fun blurDir(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val len = if (horizontal) w else h
        val other = if (horizontal) h else w
        val win = r * 2 + 1
        for (o in 0 until other) {
            var aS = 0; var rS = 0; var gS = 0; var bS = 0
            for (i in -r..r) {
                val c = i.coerceIn(0, len - 1)
                val p = if (horizontal) src[o * w + c] else src[c * w + o]
                aS += p ushr 24; rS += (p shr 16) and 0xFF; gS += (p shr 8) and 0xFF; bS += p and 0xFF
            }
            for (x in 0 until len) {
                dst[if (horizontal) o * w + x else x * w + o] =
                    ((aS / win) shl 24) or ((rS / win) shl 16) or ((gS / win) shl 8) or (bS / win)
                val outP = if (horizontal) src[o * w + (x - r).coerceIn(0, len - 1)]
                else src[(x - r).coerceIn(0, len - 1) * w + o]
                val inP = if (horizontal) src[o * w + (x + r + 1).coerceIn(0, len - 1)]
                else src[(x + r + 1).coerceIn(0, len - 1) * w + o]
                aS += (inP ushr 24) - (outP ushr 24)
                rS += ((inP shr 16) and 0xFF) - ((outP shr 16) and 0xFF)
                gS += ((inP shr 8) and 0xFF) - ((outP shr 8) and 0xFF)
                bS += (inP and 0xFF) - (outP and 0xFF)
            }
        }
    }
}
