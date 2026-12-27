package com.netmusiclite.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf

object CrownVolumePrefs {
    private const val PREFS_NAME = "ncm_crown_volume"
    private const val KEY_DISABLED = "disabled"

    private var prefs: SharedPreferences? = null
    private val disabledState = mutableStateOf(false)

     
    var disabled: Boolean
        get() = disabledState.value
        set(value) {
            disabledState.value = value
            prefs?.edit()?.putBoolean(KEY_DISABLED, value)?.apply()
        }

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        disabledState.value = prefs?.getBoolean(KEY_DISABLED, false) ?: false
    }
}
