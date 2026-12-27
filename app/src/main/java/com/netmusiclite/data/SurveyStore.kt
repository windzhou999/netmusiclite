package com.netmusiclite.data

import android.content.Context
import android.content.SharedPreferences

object SurveyStore {
    private lateinit var sp: SharedPreferences

    var done = false
        private set

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("ncm_survey", Context.MODE_PRIVATE)
        done = sp.getBoolean("done", false)
    }

    fun markDone() {
        if (done) return
        sp.edit().putBoolean("done", true).apply()
        done = true
    }
}
