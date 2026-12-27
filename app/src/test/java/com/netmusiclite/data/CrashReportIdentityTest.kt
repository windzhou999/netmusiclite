package com.netmusiclite.data

import org.junit.Assert.*
import org.junit.Test

class CrashReportIdentityTest {
    private fun report(at: Long = 123456L, pid: Int = 42, captured: String = "first") = """
        ===== WMusic 进程退出报告 =====
        退出时间: 2026-12-03 15:11:54.683 ($at)
        记录时间: $captured
        Reason: LOW_MEMORY (3)
        进程: com.netmusiclite pid=$pid
    """.trimIndent()

    @Test fun repeatedCaptureKeepsSameExitIdentity() {
        assertEquals(crashReportIdentity(report()), crashReportIdentity(report(captured = "later")))
        assertNotEquals(crashReportIdentity(report()), crashReportIdentity(report(at = 123457L)))
        assertNotEquals(crashReportIdentity(report()), crashReportIdentity(report(pid = 43)))
    }

    @Test fun javaCrashDedupeUsesExactBytes() {
        val text = "===== WMusic Java 崩溃 =====\n时间: 1\nIllegalStateException"
        assertEquals(crashReportIdentity(text), crashReportIdentity(text))
        assertNotEquals(crashReportIdentity(text), crashReportIdentity(text.replace("时间: 1", "时间: 2")))
    }

    @Test fun exitMemoryUsesKibibytesAndZeroMeansUnavailable() {
        assertEquals("175 MiB", formatExitMemory(179200L))
        assertEquals("512 KiB", formatExitMemory(512L))
        assertEquals("未采集", formatExitMemory(0L))
        assertEquals("未采集", formatExitMemory(null))
    }

    @Test fun mediaStoreSuffixDoesNotChangeBaseName() {
        assertEquals("WMusic-exit-example.txt", crashReportBaseName("WMusic-exit-example (1).txt"))
        assertEquals("WMusic-exit-example.txt", crashReportBaseName("WMusic-exit-example.txt"))
        assertNotEquals("WMusic-exit-example.txt", crashReportBaseName("WMusic-exit-example-extra.txt"))
    }
}
