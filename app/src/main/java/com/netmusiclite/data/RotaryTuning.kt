package com.netmusiclite.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object RotaryTuning {
    private const val SP = "ncm_rotary_tuning"
    private const val K_LIST = "list_reversed"
    private const val K_VOLUME = "volume_reversed"

    private var sp: SharedPreferences? = null

    private val sensitivityRange = 50..400

    var sensitivityPercent by mutableStateOf(100)
        private set

    fun adjustSensitivity(delta: Int) {
        sensitivityPercent = (sensitivityPercent + delta).coerceIn(sensitivityRange)
        sp?.edit()?.putInt("sensitivity_percent", sensitivityPercent)?.apply()
    }

    val scrollFactor: Float get() = listSign * sensitivityPercent / 100f

    var listReversed: Boolean by mutableStateOf(false)
        private set

     
    var volumeReversed: Boolean by mutableStateOf(false)
        private set

     
    val listSign: Float get() = if (listReversed) -1f else 1f

     
    val volumeSign: Float get() = if (volumeReversed) -1f else 1f

    fun init(ctx: Context) {
        val p = ctx.applicationContext.getSharedPreferences(SP, Context.MODE_PRIVATE)
        sp = p
        sensitivityPercent = p.getInt("sensitivity_percent", 100).coerceIn(sensitivityRange)
        listReversed = p.getBoolean(K_LIST, false)
        volumeReversed = p.getBoolean(K_VOLUME, false)
    }

    fun applyListReversed(v: Boolean) {
        listReversed = v
        sp?.edit()?.putBoolean(K_LIST, v)?.apply()
    }

    fun applyVolumeReversed(v: Boolean) {
        volumeReversed = v
        sp?.edit()?.putBoolean(K_VOLUME, v)?.apply()
    }

     
    fun label(): String =
        "方向 · 列表灵敏度 $sensitivityPercent%"
}
