package com.netmusiclite.data

import android.content.Context
import android.content.SharedPreferences

 
object QualityPrefs {
    private var prefs: SharedPreferences? = null

    fun init(ctx: Context) { prefs = ctx.getSharedPreferences("quality_prefs", Context.MODE_PRIVATE) }

    var level: String
        get() = prefs?.getString("level", "standard")?.takeIf { it in setOf("standard", "exhigh", "lossless") } ?: "standard"
        set(v) = prefs?.edit()?.putString("level", v)?.apply() ?: Unit

    fun label(): String = when (level) {
        "exhigh" -> "较高"
        "lossless" -> "无损"
        else -> "标准"
    }
}
