package com.netmusiclite.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal data class DailyDate(val iso: String, val historyName: String = "") {
    val year get() = iso.take(4).toInt()
    val month get() = iso.substring(5, 7).toInt()
    val day get() = iso.takeLast(2).toInt()

    companion object {
        fun today() = DailyDate(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()))
    }
}

internal object DailyHistory {
    suspend fun dates(today: DailyDate): List<DailyDate> = emptyList()

    internal fun parseDates(response: org.json.JSONObject, today: DailyDate): List<DailyDate> = emptyList()

    suspend fun songs(date: DailyDate): List<Song> = emptyList()
}
