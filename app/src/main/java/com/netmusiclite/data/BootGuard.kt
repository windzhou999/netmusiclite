package com.netmusiclite.data

import android.content.Context

object BootGuard {
    private const val PREFS = "ncm_boot_guard"
    private const val KEY_LAST_CRASH_STYLE = "last_crash_style"

     
    fun noteCrashStyle(ctx: Context) {
        runCatching {
            val style = if (AppearancePrefs.isM3e) "m3e" else "classic"
            ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_LAST_CRASH_STYLE, style).commit()
        }
    }

     
    fun fallbackIfM3eCrashed(ctx: Context): Boolean = runCatching {
        val sp = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val crashedInM3e = sp.getString(KEY_LAST_CRASH_STYLE, null) == "m3e"
        if (sp.contains(KEY_LAST_CRASH_STYLE)) sp.edit().remove(KEY_LAST_CRASH_STYLE).commit()
        if (crashedInM3e) {
            AppearancePrefs.setInterfaceStyle("classic")
            CrashLogger.step("boot guard → m3e crash, fallback classic")
        }
        crashedInM3e
    }.getOrDefault(false)
}
