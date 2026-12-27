package com.netmusiclite.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf

 
object EqualizerPrefs {
    const val BAND_COUNT = 8
    const val MIN_DB = -12
    const val MAX_DB = 12

     
    val BAND_FREQUENCIES = intArrayOf(62, 125, 250, 500, 1_000, 2_000, 4_000, 8_000)
    val BAND_LABELS = arrayOf("62", "125", "250", "500", "1k", "2k", "4k", "8k")

    private const val PREFS_NAME = "ncm_equalizer"
    private const val KEY_GAINS = "gains"

    private var preferences: SharedPreferences? = null
    private val gainsState = mutableStateOf(List(BAND_COUNT) { 0 })

    val gains: List<Int>
        get() = gainsState.value

    val isFlat: Boolean
        get() = gainsState.value.all { it == 0 }

    fun init(context: Context) {
        preferences = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        gainsState.value = parse(preferences?.getString(KEY_GAINS, null))
    }

    fun setBand(index: Int, db: Int) {
        if (index !in 0 until BAND_COUNT) return
        val clamped = db.coerceIn(MIN_DB, MAX_DB)
        val next = gainsState.value.toMutableList()
        if (next[index] == clamped) return
        next[index] = clamped
        gainsState.value = next
        persist(next)
    }

    fun reset() {
        if (isFlat) return
        val flat = List(BAND_COUNT) { 0 }
        gainsState.value = flat
        persist(flat)
    }

    fun summary(): String {
        val active = gains.count { it != 0 }
        return if (active == 0) "平直 · 八段可调" else "$active 段已调节 · ±12 dB"
    }

    fun dbText(db: Int): String = if (db > 0) "+$db" else db.toString()

    private fun persist(values: List<Int>) {
        preferences?.edit()?.putString(KEY_GAINS, values.joinToString(","))?.apply()
    }

    private fun parse(raw: String?): List<Int> {
        if (raw.isNullOrBlank()) return List(BAND_COUNT) { 0 }
        val parsed = raw.split(',')
            .take(BAND_COUNT)
            .map { it.trim().toIntOrNull()?.coerceIn(MIN_DB, MAX_DB) ?: 0 }
        return parsed + List(BAND_COUNT - parsed.size) { 0 }
    }
}
