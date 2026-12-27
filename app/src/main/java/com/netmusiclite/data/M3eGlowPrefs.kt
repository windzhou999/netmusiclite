package com.netmusiclite.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf

object M3eGlowPrefs {
    private const val PREFS_NAME = "ncm_m3e_glow"
    private const val KEY_ENABLED = "enabled"

    private var prefs: SharedPreferences? = null
    private val enabledState = mutableStateOf(true)

    var enabled: Boolean
        get() = enabledState.value
        set(value) {
            enabledState.value = value
            prefs?.edit()?.putBoolean(KEY_ENABLED, value)?.apply()
        }

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        enabledState.value = prefs?.getBoolean(KEY_ENABLED, true) ?: true
    }
}
