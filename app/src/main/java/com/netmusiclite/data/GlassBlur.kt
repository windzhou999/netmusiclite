package com.netmusiclite.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.widget.ImageView

object GlassBlur {

     
    const val MAX_RADIUS = 25

    

    private val rsLock = Any()

    

    fun blur(ctx: Context, src: Bitmap, radius: Int = MAX_RADIUS, sampling: Int = 1): Bitmap? {
        if (src.isRecycled || src.width <= 0 || src.height <= 0) return null
        val r = radius.coerceIn(1, MAX_RADIUS)
        val s = sampling.coerceIn(1, minOf(src.width, src.height))
        // 并发调用会把彼此的 RenderScript 上下文互相释放 —— 必须串行（见 rsLock 注释）
        return synchronized(rsLock) {
            runCatching {
                val holder = ImageView(ctx)
                jp.wasabeef.blurry.Blurry.with(ctx)
                    .radius(r)
                    .sampling(s)
                    .from(src)
                    .into(holder)          // 未调 .async() ⇒ 同步执行
                (holder.drawable as? BitmapDrawable)?.bitmap
            }.getOrNull()
        }
    }
}
