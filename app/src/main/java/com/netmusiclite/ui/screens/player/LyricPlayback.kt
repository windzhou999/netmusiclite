package com.netmusiclite.ui.screens.player

import com.netmusiclite.data.LyricLine
import kotlin.math.abs

internal object LyricPlayback {
    fun active(lines: List<LyricLine>, position: Long): Int {
        var lo = 0
        var hi = lines.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].timeMs <= position) lo = mid + 1 else hi = mid
        }
        return lo - 1
    }

    fun resumeAfter(idleMs: Long, scrolling: Boolean) = idleMs >= 3000 && !scrolling

    fun prefetch(active: Int, lastVisible: Int, count: Int, enabled: Boolean): IntRange {
        if (!enabled || active !in 0 until count || lastVisible !in active until count) return IntRange.EMPTY
        return (lastVisible + 1)..minOf(lastVisible + 2, count - 1)
    }

    fun scale(percent: Int) = percent.coerceIn(80, 140) / 100f
}

private const val LYRIC_TRANS_TOLERANCE_MS = 150L

internal fun Map<Long, String>.translationFor(line: LyricLine): String? =
    nearFor(line.timeMs)?.takeIf { it.isNotBlank() && it.trim() != line.text.trim() }

internal fun Map<Long, String>.nearFor(timeMs: Long): String? =
    this[timeMs] ?: entries.filter { abs(it.key - timeMs) <= LYRIC_TRANS_TOLERANCE_MS }
        .minByOrNull { abs(it.key - timeMs) }?.value
