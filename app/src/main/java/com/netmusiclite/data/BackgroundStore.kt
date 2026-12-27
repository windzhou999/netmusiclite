package com.netmusiclite.data

import android.content.ContentResolver
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

object BackgroundStore {
    private lateinit var prefs: SharedPreferences

    

    private const val CARD_BLUR_CACHE = "bg_blur_cards_v4.jpg"

     
    private val LEGACY_CARD_BLUR_CACHES =
        listOf("bg_blur_cards_v3.jpg", "bg_blur_cards_v2.jpg")

     
    private const val BG_BLUR_CACHE = "bg_blur_bg.jpg"

    

    private const val STARTUP_DEFER_MS = 4_000L

     
    private const val WALLPAPER_DECODE_TARGET = 1024

    var ready by mutableStateOf(false)
        private set

    

    var version by mutableStateOf(0)
        private set

     
    var blurredImage by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
        private set

     
    var cardBlur by mutableStateOf(1f)
        private set

    

    var cardGlass by mutableStateOf(true)
        private set

    

    var cardTransparency by mutableStateOf(0.28f)
        private set

     
    var bgBlur by mutableStateOf(0f)
        private set
    var blurredBgImage by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
        private set
    var dim by mutableStateOf(0.5f)      // 背景压暗系数(0~0.85)，保证文字可读
        private set
    var blur by mutableStateOf(true)     // 高斯模糊开关(API31+ 生效)
        private set

     
    var keepAmbient by mutableStateOf(true)
        private set

    

    var seedColor by mutableStateOf<Color?>(null)
        private set

    val file: File get() = File(ctx0.filesDir, "bg.jpg")
    private lateinit var ctx0: Context

    fun init(ctx: Context) {
        ctx0 = ctx.applicationContext
        prefs = ctx0.getSharedPreferences("ncm_bg", Context.MODE_PRIVATE)
        dim = prefs.getFloat("bg_dim", 0.5f)
        cardBlur = prefs.getFloat("card_blur", 1f)
        cardGlass = prefs.getBoolean("card_glass", true)
        cardTransparency = prefs.getFloat("card_transparency", 0.28f)
        bgBlur = prefs.getFloat("bg_blur_v", 0f)
        keepAmbient = prefs.getBoolean("bg_keep_ambient", true)
        ready = prefs.getBoolean("bg_on", false) && file.exists() && file.length() > 0
        if (ready) {
            loadCachedBlurred()
            extractSeed()
        }
    }

    

    private fun loadCachedBlurred() {
        // trim 后回前台可能连续触发 onResume；同一时刻只允许一条解码链，避免重复分配。
        if (cachedLoadInFlight) return
        cachedLoadInFlight = true
        genExecutor.execute {
            try {
                val srcTime = file.lastModified()
                val cards = java.io.File(ctx0.cacheDir, CARD_BLUR_CACHE)
                if (cards.exists() && cards.lastModified() >= srcTime) {
                    decodeInto(cards) { blurredImage = it }
                } else {
                    // 上一版引擎的底图先顶上：观感与新版只差「盒式近似 vs 真高斯」，肉眼几乎不可分，
                    // 但省掉了一整个重算链路 —— 这是升级后首启不再卡的关键一步。
                    val legacy = LEGACY_CARD_BLUR_CACHES
                        .map { java.io.File(ctx0.cacheDir, it) }
                        .firstOrNull { it.exists() && it.lastModified() >= srcTime }
                    if (legacy != null) decodeInto(legacy) { blurredImage = it }
                    uiHandler.postDelayed({ regenerateBlurred() }, STARTUP_DEFER_MS)
                }
                if (bgBlur > 0.01f) {
                    val bgf = java.io.File(ctx0.cacheDir, BG_BLUR_CACHE)
                    if (bgf.exists() && bgf.lastModified() >= srcTime) {
                        decodeInto(bgf) { blurredBgImage = it }
                    } else {
                        val strength = bgBlur
                        uiHandler.postDelayed({ regenerateBgBlurred(strength) }, STARTUP_DEFER_MS)
                    }
                }
            } finally {
                cachedLoadInFlight = false
            }
        }
    }

    @Volatile
    private var cachedLoadInFlight = false

     
    private fun decodeInto(
        f: java.io.File,
        assign: (androidx.compose.ui.graphics.ImageBitmap) -> Unit,
    ) {
        android.graphics.BitmapFactory.decodeFile(f.absolutePath)?.let {
            val ib = it.asImageBitmap()
            uiHandler.post { assign(ib) }
        }
    }

     
    fun setFrom(uri: Uri, resolver: ContentResolver): Boolean = runCatching {
        resolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        } ?: return false
        file.length() > 0
    }.getOrDefault(false).also { ok ->
        if (ok) {
            prefs.edit().putBoolean("bg_on", true).apply()
            ready = true
            version++          // 通知背景层换 key 重载（否则命中 Coil 旧缓存）
            regenerateBlurred()
            extractSeed()      // 换图后同步刷新主色（Android 11 动态取色的种子来源）
            if (bgBlur > 0.01f) regenerateBgBlurred(bgBlur)
        }
    }

    fun updateDim(v: Float) {
        dim = v.coerceIn(0f, 0.85f)
        prefs.edit().putFloat("bg_dim", dim).apply()
    }

    fun updateCardBlur(v: Float) {
        cardBlur = v.coerceIn(0f, 1f)
        prefs.edit().putFloat("card_blur", cardBlur).apply()
    }

     
    fun updateCardGlass(v: Boolean) {
        cardGlass = v
        prefs.edit().putBoolean("card_glass", v).apply()
    }

     
    fun updateCardTransparency(v: Float) {
        cardTransparency = v.coerceIn(0f, 0.85f)
        prefs.edit().putFloat("card_transparency", cardTransparency).apply()
    }

    private val uiHandler = android.os.Handler(android.os.Looper.getMainLooper())

    

    private val bgBlurTask = Runnable { regenerateBgBlurred(bgBlur) }

     
    fun updateBgBlur(v: Float) {
        bgBlur = v.coerceIn(0f, 1f)
        prefs.edit().putFloat("bg_blur_v", bgBlur).apply()
        uiHandler.removeCallbacks(bgBlurTask)
        if (bgBlur <= 0.01f) { blurredBgImage = null; return }
        uiHandler.postDelayed(bgBlurTask, 160)
    }

    fun updateBlur(v: Boolean) {
        blur = v
        prefs.edit().putBoolean("bg_blur", v).apply()
    }

    fun updateKeepAmbient(v: Boolean) {
        keepAmbient = v
        prefs.edit().putBoolean("bg_keep_ambient", v).apply()
    }

     
    fun clear() {
        file.delete()
        prefs.edit().putBoolean("bg_on", false).apply()
        ready = false
        version++
        blurredImage = null
        blurredBgImage = null
        seedColor = null      // 无图即无种子，主题回落预设种子色
    }

    

    fun trimMemory() {
        blurredImage = null
        blurredBgImage = null
    }

     
    fun reloadIfNeeded() {
        if (!ready) return
        val needCards = blurredImage == null
        val needBg = bgBlur > 0.01f && blurredBgImage == null
        if (needCards || needBg) loadCachedBlurred()
    }

    private val genExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()

    

    private fun extractSeed() {
        if (!ready) {
            seedColor = null
            return
        }
        val f = file
        genExecutor.execute {
            runCatching {
                val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 }
                val bmp = android.graphics.BitmapFactory.decodeFile(f.absolutePath, opts)
                    ?: return@execute
                
                val c = dominantColorOf(bmp, Color(0xFFDA5353))
                bmp.recycle()
                uiHandler.post { seedColor = c }
            }
        }
    }

    

    fun regenerateBlurred() = generateInto(
        radius = GlassBlur.MAX_RADIUS,
        engine = BlurEngine.BLURRY,
        cacheName = CARD_BLUR_CACHE,
    ) { ib -> blurredImage = ib }

     
    fun regenerateBgBlurred(strength: Float) {
        val radius = (2 + strength * strength * 12).toInt().coerceIn(2, 14)
        generateInto(radius = radius, cacheName = BG_BLUR_CACHE) { ib -> blurredBgImage = ib }
    }

     
    private enum class BlurEngine { BOX, BLURRY }

    private fun generateInto(
        radius: Int,
        cacheName: String,
        passes: Int = 2,
        engine: BlurEngine = BlurEngine.BOX,
        assign: (androidx.compose.ui.graphics.ImageBitmap) -> Unit,
    ) {
        genExecutor.execute {
            runCatching {
                val src = decodeWallpaper() ?: return@execute
                try {
                    val side = minOf(src.width, src.height)
                    val square = android.graphics.Bitmap.createBitmap(
                        src, (src.width - side) / 2, (src.height - side) / 2, side, side)
                    val scaled = android.graphics.Bitmap.createScaledBitmap(square, 466, 466, true)
                    if (scaled != square) square.recycle()
                    
                    //   库返回 null（RenderScript 与 stack 兜底都失败）时回落盒式近似，不空转。
                    val out = when (engine) {
                        BlurEngine.BLURRY ->
                            GlassBlur.blur(ctx0, scaled, radius) ?: boxBlurred(scaled, radius, passes)
                        BlurEngine.BOX -> boxBlurred(scaled, radius, passes)
                    }
                    if (out == null) {
                        // 模糊失败也必须把 466px 中间图还掉，否则每次失败都留 0.83MB 等 GC。
                        scaled.recycle()
                        return@execute
                    }
                    
                    //   旧实现漏了这一行，每次重算都留一张 466×466 ARGB（约 0.83MB）等 GC。
                    if (out !== scaled) scaled.recycle()
                    java.io.FileOutputStream(java.io.File(ctx0.cacheDir, cacheName)).use {
                        out.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, it)
                    }
                    AppCache.requestCheck()
                    val ib = out.asImageBitmap()
                    uiHandler.post { assign(ib) }
                } finally {
                    src.recycle()
                }
            }
        }
    }

    

    private fun decodeWallpaper(): android.graphics.Bitmap? {
        val path = file.absolutePath
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= WALLPAPER_DECODE_TARGET) {
            sample *= 2
        }
        val opts = android.graphics.BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
        }
        return android.graphics.BitmapFactory.decodeFile(path, opts)
    }

     
    private fun boxBlurred(
        src: android.graphics.Bitmap,
        radius: Int,
        passes: Int,
    ): android.graphics.Bitmap? {
        val w = src.width; val h = src.height
        if (w <= 0 || h <= 0) return null
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        boxBlur(px, w, h, radius = radius, passes = passes)
        val out = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

     
    private fun boxBlur(px: IntArray, w: Int, h: Int, radius: Int, passes: Int) {
        val tmp = IntArray(px.size)
        repeat(passes) {
            blurDir(px, tmp, w, h, radius, true)
            blurDir(tmp, px, w, h, radius, false)
        }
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
