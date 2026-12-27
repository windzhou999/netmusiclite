package com.netmusiclite.data

import android.content.Context
import android.content.SharedPreferences

object MsgOrderStore {
    private var prefs: SharedPreferences? = null

    fun init(ctx: Context) {
        prefs = ctx.getSharedPreferences("ncm_msg_order", Context.MODE_PRIVATE)
    }

    fun record(uid: Long, msgId: Long, timeMs: Long) {
        if (uid <= 0L || msgId <= 0L || timeMs <= 0L) return
        prefs?.edit()?.putString("u$uid", "$msgId:$timeMs")?.apply()
    }

     
    fun realTime(uid: Long, lastMsgId: Long, serverTimeMs: Long): Long {
        if (uid <= 0L || serverTimeMs <= 0L) return serverTimeMs
        if (lastMsgId > 0L) {
            val parts = prefs?.getString("u$uid", null)?.split(':')
            val savedId = parts?.getOrNull(0)?.toLongOrNull() ?: 0L
            val savedTime = parts?.getOrNull(1)?.toLongOrNull() ?: 0L
            if (savedId == lastMsgId && savedTime > 0L) return savedTime
            record(uid, lastMsgId, serverTimeMs)
        }
        return serverTimeMs
    }
}
