package com.netmusiclite.data

import android.content.Context
import android.os.SystemClock

 
internal object ListeningTotal {
    private fun key() = ("ncm/") + SessionStore.uid
    private fun prefs(c: Context) = c.getSharedPreferences("listening_totals_v1", Context.MODE_PRIVATE)
    private var active: String? = null
    private var start = 0L

    @Synchronized fun update(context: Context, playing: Boolean) {
        val now = SystemClock.elapsedRealtime()
        val next = if (playing) key() else null
        active?.let { previous ->
            val elapsed = (now - start).coerceAtLeast(0L)
            if (previous == next && elapsed < 30_000L) return
            val p = prefs(context)
            p.edit().putLong(previous, p.getLong(previous, 0L) + elapsed).apply()
        }
        active = next
        start = now
    }

    @Synchronized fun seconds(context: Context): Long {
        val current = key()
        val live = if (active == current) (SystemClock.elapsedRealtime() - start).coerceAtLeast(0L) else 0L
        return (prefs(context).getLong(current, 0L) + live) / 1000L
    }
}
