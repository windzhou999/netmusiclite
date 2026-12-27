package com.netmusiclite.ui.screens.player

import com.netmusiclite.data.LyricLine
import com.netmusiclite.data.LocalLyricStore
import org.junit.Assert.*
import org.junit.Test

class PlaybackLyricsTest {
    @Test fun backwardSeekAndDuplicateTimes() {
        val lines = listOf(LyricLine(100, "A"), LyricLine(200, "B"), LyricLine(200, "C"))
        assertEquals(2, LyricPlayback.active(lines, 200))
        assertEquals(0, LyricPlayback.active(lines, 199))
        assertEquals(-1, LyricPlayback.active(lines, 99))
        assertEquals(-1, LyricPlayback.active(emptyList(), 10000))
    }

    @Test fun translationUsesClosestTimestampAndSkipsDuplicateText() {
        val line = LyricLine(1000, "Hello")
        assertEquals("你好", mapOf(900L to "早", 1000L to "你好").translationFor(line))
        assertEquals("你好", mapOf(850L to "早", 1100L to "你好").translationFor(line))
        assertEquals("你好", mapOf(1150L to "你好").translationFor(line))
        assertNull(mapOf(1151L to "过晚").translationFor(line))
        assertNull(mapOf(1000L to " Hello ").translationFor(line))
        assertNull(mapOf(1000L to " ").translationFor(line))
    }

    @Test fun playbackSelectsParsedLine() {
        val lines = LocalLyricStore.parse("[00:00]A\n[00:03.5]B").first
        assertEquals("B", lines[LyricPlayback.active(lines, 3500)].text)
    }
}

class LyricsFollowTest {
    @Test fun waitsForInertiaAndIdleTimeout() {
        assertFalse(LyricPlayback.resumeAfter(2999, false))
        assertFalse(LyricPlayback.resumeAfter(6000, true))
        assertTrue(LyricPlayback.resumeAfter(3000, false))
    }
}

class LyricBlurPrefetchTest {
    @Test fun twoUpcomingRowsOnly() {
        assertEquals(5..6, LyricPlayback.prefetch(2, 4, 10, true))
        assertEquals(9..9, LyricPlayback.prefetch(7, 8, 10, true))
        assertTrue(LyricPlayback.prefetch(2, 2, 3, true).isEmpty())
    }

    @Test fun skipDisabledMissingOrStaleViewport() {
        assertTrue(LyricPlayback.prefetch(0, 2, 10, false).isEmpty())
        assertTrue(LyricPlayback.prefetch(-1, 0, 10, true).isEmpty())
        assertTrue(LyricPlayback.prefetch(6, 2, 10, true).isEmpty())
    }
}

class LyricsRenderingTest {
    @Test fun typographyBoundsPreserveDefaultSize() {
        assertEquals(1f, LyricPlayback.scale(100), 0f)
        assertEquals(0.8f, LyricPlayback.scale(50), 0f)
        assertEquals(1.4f, LyricPlayback.scale(200), 0f)
    }

    @Test fun ttmlFeedsKaraokeProgress() {
        val xml = """<tt><p begin="1s"><span begin="0s" dur="1s">A</span><span begin="1s">B</span></p></tt>"""
        val word = LocalLyricStore.parse(xml).first.single().words!!.first()
        assertEquals(0.5f, LyricsDisplayMetrics.wordProgress(word.startMs, word.durationMs, 1500f), 0f)
    }
}
