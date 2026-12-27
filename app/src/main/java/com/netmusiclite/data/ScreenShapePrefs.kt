package com.netmusiclite.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object ScreenShapePrefs {
     
    const val MODE_AUTO = 0
     
    const val MODE_ROUND = 1
     
    const val MODE_SQUARE = 2

    private lateinit var sp: SharedPreferences

    private var _mode by mutableStateOf(MODE_AUTO)

     
    val mode: Int
        get() = _mode

    

    val chosen: Boolean
        get() = _mode != MODE_AUTO

    

    val forcedRound: Boolean?
        get() = when (_mode) {
            MODE_ROUND -> true
            MODE_SQUARE -> false
            else -> null
        }

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("ncm_screen_shape", Context.MODE_PRIVATE)
        _mode = sp.getInt("mode", MODE_AUTO).coerceIn(MODE_AUTO, MODE_SQUARE)
    }

    
    fun confirmInitialShape(round: Boolean): Boolean {
        val selected = if (round) MODE_ROUND else MODE_SQUARE
        if (!sp.edit().putInt("mode", selected).commit()) return false
        _mode = selected
        return true
    }

    fun setMode(m: Int) {
        val c = m.coerceIn(MODE_AUTO, MODE_SQUARE)
        _mode = c
        if (::sp.isInitialized) sp.edit().putInt("mode", c).apply()
    }

     
    fun label(): String = when (_mode) {
        MODE_ROUND -> "圆形表盘"
        MODE_SQUARE -> "方形表盘"
        else -> "自动判定"
    }
}
