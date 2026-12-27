package com.netmusiclite.data

import android.content.Context
import android.content.SharedPreferences

object GuideStore {
    private lateinit var prefs: SharedPreferences

     
    var done = false
        private set

    private var doneClassic = false
    private var doneM3e = false

    fun init(ctx: Context) {
        prefs = ctx.getSharedPreferences("ncm_guide", Context.MODE_PRIVATE)
        done = prefs.getBoolean("done", false)
        // 旧版本只有 done：视为「经典主题」看过；M3E 指南是新增内容，老用户仍需看
        doneClassic = prefs.getBoolean("done_classic", done)
        doneM3e = prefs.getBoolean("done_m3e", false)
        announcedVersion = prefs.getInt("announce_version", 0)
    }

     
    fun seen(style: String): Boolean = if (style == "m3e") doneM3e else doneClassic

    

    fun markDone(style: String = "classic") {
        if (style == "m3e") doneM3e = true else doneClassic = true
        done = true
        if (::prefs.isInitialized) {
            prefs.edit()
                .putBoolean("done", true)
                .putBoolean("done_classic", doneClassic)
                .putBoolean("done_m3e", doneM3e)
                .apply()
        }
    }

    
    

    private const val KEY_ANNOUNCE_VERSION = "announce_version"
    private var announcedVersion = 0

     
    fun shouldShowAnnounce(currentVersionCode: Int): Boolean =
        currentVersionCode > 0 && announcedVersion < currentVersionCode

     
    fun markAnnounced(currentVersionCode: Int) {
        if (currentVersionCode <= 0) return
        announcedVersion = currentVersionCode
        if (::prefs.isInitialized) {
            prefs.edit().putInt(KEY_ANNOUNCE_VERSION, currentVersionCode).apply()
        }
    }
}
