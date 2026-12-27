package com.netmusiclite.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.pow

class CoverBackdropLayer(
    val image: ImageBitmap,
    val luminance: Float,
    val rawLuminance: Float,
    

    val light: Boolean,
     
    val glassImage: ImageBitmap = image,
    

    val blurStrength: Float = AppearancePrefs.DEFAULT_COVER_BLUR_STRENGTH,
    

    val peakLuminance: Float = 0f,
)

object CoverBackdrop {

     
    var current by mutableStateOf<CoverBackdropLayer?>(null)
        private set

    

    private val autoLightState = derivedStateOf {
        val layer = current
        layer == null || layer.rawLuminance >= AUTO_LIGHT_THRESHOLD
    }

     
    val autoLight: Boolean
        get() = autoLightState.value

    

    var currentKey by mutableStateOf<Any?>(null)
        private set

     
    private var seq = 0

    var uiHidden by mutableStateOf(false)
        private set
    var trimGeneration by mutableStateOf(0)
        private set

    // Main-thread only, like pull's publication. Don't recycle images held by draw nodes.
    fun trimMemory() {
        if (uiHidden) return
        uiHidden = true
        trimGeneration++
        seq++
        current = null
        currentKey = null
    }

    fun onUiVisible() {
        uiHidden = false
    }

    

    suspend fun pull(ctx: Context, model: Any?, light: Boolean) {
        if (uiHidden) return
        val token = ++seq

        if (model == null || (model is String && model.isBlank())) {
            current = null
            currentKey = null
            return
        }
        val app = ctx.applicationContext
        val images = withContext(Dispatchers.IO) {
            runCatching {
                // size(192) 只解出小图；allowHardware(false) 才能 getPixels（硬件位图读不了像素）
                val req = ImageRequest.Builder(app)
                    .data(model)
                    .size(SRC_HINT)
                    .allowHardware(false)
                    .build()
                val src = (app.imageLoader.execute(req).drawable as? BitmapDrawable)?.bitmap
                    ?: return@runCatching null
                // build 同时产出两张：背景成图（96px 重糊）+ 卡片取样底（同源同 grade、少糊一档，
                
                build(src, light)
            }.getOrNull()
        }
        if (images != null && token == seq) {
            
            //   底图落库会让 autoLight 翻转 → isLightTheme 变化触发上层 LaunchedEffect
            //   重跑一次；而 build 已按 rawLum 自解明暗，这次重建的成图与库里那张逐像素
            //   一致。照旧换新实例 = 换掉 Crossfade 的目标态，白白多跑一段「两层同绘」的
            //   420ms 交叉淡化（图一模一样，纯浪费）。亮度两把尺子全等 = 输入与处理参数
            //   全等 = 成图一致（grade 是确定性的）。
            val prev = current
            if (prev != null && currentKey == model &&
                prev.rawLuminance == images.rawLuminance && prev.luminance == images.luminance &&
                

                prev.blurStrength == images.blurStrength &&
                
                //   换到另一首「均值相同、局部更亮」的封面时不能把新峰值吃掉。
                prev.peakLuminance == images.peakLuminance
            ) {
                return
            }
            current = images
            currentKey = model
        }
    }

     
    private const val SRC_HINT = 192

    
    

    private const val GLASS_SIGMA_FRAC = 25f / 466f
     
    private const val BLUR_SIDE = 96
    

    private const val BLUR_SIGMA_FRAC = 0.17f
    const val FLOW_BLUR_SCALE = 0.21f
     
    private const val LIGHT_TOP = 0.8f
    private const val LIGHT_BOTTOM = 1.1f
    

    private const val SAT_BOOST = 1.28f

    

    const val DARK_TARGET = 0.14f
    const val LIGHT_TARGET = 0.50f

    

    private const val AUTO_LIGHT_THRESHOLD = 0.22f

    private fun build(src: Bitmap, light: Boolean): CoverBackdropLayer? {
        val w = src.width
        val h = src.height
        if (w <= 0 || h <= 0) return null
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)

        // ① scale-to-fill 方形中心裁切 → 96：**面积平均**（不是最近邻）——
        //    最近邻是丢像素，边缘/纹理区会出噪点，噪点再被模糊混淆成脏色
        val side = minOf(w, h)
        val x0 = (w - side) / 2
        val y0 = (h - side) / 2
        val small = IntArray(BLUR_SIDE * BLUR_SIDE)
        for (y in 0 until BLUR_SIDE) {
            val sy0 = y0 + y * side / BLUR_SIDE
            val sy1 = (y0 + (y + 1) * side / BLUR_SIDE).coerceAtLeast(sy0 + 1)
            for (x in 0 until BLUR_SIDE) {
                val sx0 = x0 + x * side / BLUR_SIDE
                val sx1 = (x0 + (x + 1) * side / BLUR_SIDE).coerceAtLeast(sx0 + 1)
                var a = 0
                var rr = 0
                var gg = 0
                var bb = 0
                var cnt = 0
                for (yy in sy0 until sy1) {
                    val row = yy * w
                    for (xx in sx0 until sx1) {
                        val p = px[row + xx]
                        a += p ushr 24
                        rr += (p shr 16) and 0xFF
                        gg += (p shr 8) and 0xFF
                        bb += p and 0xFF
                        cnt++
                    }
                }
                small[y * BLUR_SIDE + x] =
                    ((a / cnt) shl 24) or ((rr / cnt) shl 16) or ((gg / cnt) shl 8) or (bb / cnt)
            }
        }
        val base = Bitmap.createBitmap(BLUR_SIDE, BLUR_SIDE, Bitmap.Config.ARGB_8888)
        base.setPixels(small, 0, BLUR_SIDE, 0, 0, BLUR_SIDE, BLUR_SIDE)
        // ② 真高斯重模糊（播放页 / 歌词页共用同一张底）
        val strength = blurStrengthNow()
        val blurred = ImageBlur.gaussian(base, BLUR_SIDE * BLUR_SIGMA_FRAC * strength)
        base.recycle()
        
        //   那两步是本应用的画面处理（把底拉到主题目标亮度），量成图等于用「我们想让它
        //   多亮」反推「封面多亮」，会自证循环；封面本身（模糊后）的亮度才是判据的定义。
        val rawLum = meanLuminance(blurred)
        // ③ 打光 + 曝光归一 + 饱和增益（不蒙白/蒙黑，颜色全留住）
        
        //   外观模式 = 封面模糊时，明暗本来就由这张底的 rawLum 决定（见 autoLight）。
        //   但首轮 pull 发生在 current 还是 null 的时刻 —— autoLight 默认亮，传进来的
        //   light 也是亮。照它出图，会先产出一张按「亮」标定的底；落库后 autoLight 按
        //   真实亮度翻转 → 主题变 → LaunchedEffect 以 light=false 重建出「暗」标定的底。
        //   两张底先后落库互相替换，观感就是「闪一下才对」。这里直接按 rawLum 自解明暗：
        //   第一张就是终稿；后续主题翻转触发的重建也产出同一张（幂等，pull 里同参数的
        //   重复结果直接跳过，不再换实例触发交叉淡化）。
        val lightResolved = when {
            AppearancePrefs.isM3e -> false
            AppearancePrefs.mode == ThemeMode.COVER_BLUR -> rawLum >= AUTO_LIGHT_THRESHOLD
            
            //   （开关只在「不确定明暗的方向」时隐藏，见 AppearancePrefs.coverBlurToneFlip）
            AppearancePrefs.coverBlurToneFlip -> !light
            else -> light
        }
        val graded = grade(blurred, lightResolved, lighting = true)
        blurred.recycle()
        
        val glass = buildGlassSample(src) ?: graded.image.asImageBitmap()
        return CoverBackdropLayer(
            graded.image.asImageBitmap(), graded.luminance, rawLum, lightResolved, glass, strength,
            bandPeakLuminance(graded.image),
        )
    }

    

    private fun blurStrengthNow(): Float =
        if (AppearancePrefs.coverBlurFlow) FLOW_BLUR_SCALE else AppearancePrefs.coverBlurStrength

    

    private fun buildGlassSample(src: Bitmap): ImageBitmap? {
        val side = minOf(src.width, src.height)
        if (side <= 1) return null
        val square = if (src.width == side && src.height == side) src else
            Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
        val blurred = ImageBlur.gaussian(square, side * GLASS_SIGMA_FRAC)
        // square 是我们新建的临时图，blurred 之后就没用了；blurred 本身要留给 ImageBitmap 包装
        if (square !== src && blurred !== square) square.recycle()
        return blurred.asImageBitmap()
    }

     
    private fun meanLuminance(src: Bitmap): Float {
        val n = src.width * src.height
        if (n <= 0) return 1f
        val px = IntArray(n)
        src.getPixels(px, 0, src.width, 0, 0, src.width, src.height)
        var sum = 0.0
        for (p in px) {
            sum += luminanceOf(
                ((p shr 16) and 0xFF) / 255f,
                ((p shr 8) and 0xFF) / 255f,
                (p and 0xFF) / 255f,
            )
        }
        return (sum / n).toFloat()
    }

    

    private fun bandPeakLuminance(src: Bitmap): Float {
        val w = src.width
        val h = src.height
        if (w <= 0 || h <= 0) return 0f
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val x0 = (w * 0.16f).toInt()
        val x1 = (w * 0.84f).toInt().coerceAtMost(w)
        val y0 = (h * 0.12f).toInt()
        val y1 = (h * 0.88f).toInt().coerceAtMost(h)
        val hist = IntArray(PEAK_BUCKETS)
        var n = 0
        for (y in y0 until y1) {
            val row = y * w
            for (x in x0 until x1) {
                val p = px[row + x]
                val l = luminanceOf(
                    ((p shr 16) and 0xFF) / 255f,
                    ((p shr 8) and 0xFF) / 255f,
                    (p and 0xFF) / 255f,
                )
                hist[(l * (PEAK_BUCKETS - 1)).toInt().coerceIn(0, PEAK_BUCKETS - 1)]++
                n++
            }
        }
        if (n <= 0) return 0f
        val target = (n * 0.90f).toInt().coerceAtLeast(1)
        var acc = 0
        for (i in hist.indices) {
            acc += hist[i]
            if (acc >= target) return i / (PEAK_BUCKETS - 1f)
        }
        return 1f
    }

    private const val PEAK_BUCKETS = 64

     
    private class Graded(val image: Bitmap, val luminance: Float)

    

    private fun grade(src: Bitmap, light: Boolean, lighting: Boolean): Graded {
        val w = src.width
        val h = src.height
        val n = w * h
        val px = IntArray(n)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val rp = FloatArray(n)
        val gp = FloatArray(n)
        val bp = FloatArray(n)
        var lumSum = 0.0
        for (y in 0 until h) {
            val f = if (lighting) LIGHT_TOP + (LIGHT_BOTTOM - LIGHT_TOP) * y / (h - 1) else 1f
            for (x in 0 until w) {
                val i = y * w + x
                val p = px[i]
                val r = (((p shr 16) and 0xFF) * f / 255f).coerceIn(0f, 1f)
                val g = (((p shr 8) and 0xFF) * f / 255f).coerceIn(0f, 1f)
                val b = ((p and 0xFF) * f / 255f).coerceIn(0f, 1f)
                rp[i] = r
                gp[i] = g
                bp[i] = b
                lumSum += luminanceOf(r, g, b)
            }
        }
        val target = if (light) LIGHT_TARGET else DARK_TARGET
        val mean = (lumSum / n).toFloat()
        // 上界给到 3.0：深色封面（平均亮度 0.05 上下）也能被拉到目标，而不是被夹住后
        // 再吃一层兜底白纱（白纱一上来颜色就没了，正是旧版不通透的原因）
        val k = if (mean <= 0.0005f) 1f else {
            (target.pow(1f / 2.2f) / mean.pow(1f / 2.2f)).coerceIn(0.45f, 3.0f)
        }
        var sR = 0L
        var sG = 0L
        var sB = 0L
        val out = IntArray(n)
        for (i in 0 until n) {
            val r0 = (rp[i] * k).coerceIn(0f, 1f)
            val g0 = (gp[i] * k).coerceIn(0f, 1f)
            val b0 = (bp[i] * k).coerceIn(0f, 1f)
            // 围绕灰度轴外推 = 加饱和；luma 权重用 sRGB 常用系数（与 HSL/HSV 无关，
            // 这里只要「亮度感」一致）
            val gray = 0.299f * r0 + 0.587f * g0 + 0.114f * b0
            val r = (gray + (r0 - gray) * SAT_BOOST).coerceIn(0f, 1f)
            val g = (gray + (g0 - gray) * SAT_BOOST).coerceIn(0f, 1f)
            val b = (gray + (b0 - gray) * SAT_BOOST).coerceIn(0f, 1f)
            val rI = (r * 255f).toInt()
            val gI = (g * 255f).toInt()
            val bI = (b * 255f).toInt()
            sR += rI
            sG += gI
            sB += bI
            out[i] = (0xFF shl 24) or (rI shl 16) or (gI shl 8) or bI
        }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.setPixels(out, 0, w, 0, 0, w, h)
        return Graded(
            bmp,
            luminanceOf(sR / n / 255f, sG / n / 255f, sB / n / 255f),
        )
    }

     
    private fun luminanceOf(r: Float, g: Float, b: Float): Float {
        fun ch(v: Float): Float =
            if (v <= 0.03928f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
        return 0.2126f * ch(r) + 0.7152f * ch(g) + 0.0722f * ch(b)
    }
}
