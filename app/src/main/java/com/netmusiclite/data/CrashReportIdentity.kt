package com.netmusiclite.data

import java.security.MessageDigest

private val exitTime = Regex("(?m)^退出时间: [^\r\n]*\\((\\d+)\\)\\s*$")
private val exitReason = Regex("(?m)^Reason: [^\r\n]*\\((-?\\d+)\\)\\s*$")
private val exitProcess = Regex("(?m)^进程: (.+?) pid=(-?\\d+)\\s*$")
private val mediaStoreSuffix = Regex(" \\(\\d+\\)(?=\\.txt$)")

internal fun crashReportIdentity(text: String): String {
    val event = if (text.startsWith("===== WMusic 进程退出报告 =====")) {
        val at = exitTime.find(text)?.groupValues?.get(1)
        val reason = exitReason.find(text)?.groupValues?.get(1)
        val process = exitProcess.find(text)?.destructured
        if (at != null && reason != null && process != null) {
            val (name, pid) = process
            "exit:$at:$reason:$name:$pid"
        } else null
    } else null
    return MessageDigest.getInstance("SHA-256").apply {
        update(if (event == null) 0.toByte() else 1.toByte())
    }.digest((event ?: text).toByteArray(Charsets.UTF_8)).joinToString("") {
        (it.toInt() and 0xff).toString(16).padStart(2, '0')
    }
}

internal fun crashReportBaseName(name: String): String = name.replace(mediaStoreSuffix, "")

internal fun formatExitMemory(kib: Long?): String = when {
    kib == null || kib <= 0 -> "未采集"
    kib < 1024 -> "$kib KiB"
    else -> "${kib / 1024} MiB"
}
