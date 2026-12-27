package com.netmusiclite.ui.screens.player

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsDisplayMetricsTest {
    @Test fun lyricSizesScaleTogether() = with(LyricsDisplayMetrics) {
        assertEquals(16.929f, MAIN_SP, 0.001f)
        assertEquals(0.80f, TRANSLATION_SP / MAIN_SP, 0.001f)
        assertEquals(9.025f, ROMA_SP, 0.001f)
        assertEquals(9.5f, ROMA_LINE_SP, 0.001f)
    }

    @Test fun widenEntireRowIncludingPaddingAndRoundingAllowance() = with(LyricsDisplayMetrics) {
        for (diameter in listOf(180f, 200f, 233f, 260f, 320f)) {
            val available = minOf(diameter * 0.96f - 16f, (diameter * 0.68f - 16f) * 1.44f)
            val previousWidth = 16f + available * 0.9f * 0.9f * (1f + TRACKING_EM) + 1.5f
            assertEquals(previousWidth * 1.10f, rowWidthDp(diameter), 0.001f)
        }
        assertEquals(0f, rowWidthDp(0f), 0.001f)
        assertEquals(9.6f, rowWidthDp(10f), 0.001f)
    }

    @Test fun lowPowerAlphaFollowsDistanceContinuously() {
        assertEquals(1f, LyricsDisplayMetrics.lowPowerAlpha(0f), 0.0001f)
        assertEquals(0.86f, LyricsDisplayMetrics.lowPowerAlpha(-0.5f), 0.0001f)
        assertEquals(0.72f, LyricsDisplayMetrics.lowPowerAlpha(2f), 0.0001f)
    }

    @Test fun unplayedTextDimsAndSungTextReachesFullBrightness() {
        assertEquals(0.36f, LyricsDisplayMetrics.characterAlpha(progress = 0f), 0.0001f)
        assertEquals(0.68f, LyricsDisplayMetrics.characterAlpha(progress = 0.5f), 0.0001f)
        assertEquals(1f, LyricsDisplayMetrics.characterAlpha(progress = 1f), 0.0001f)
    }

    @Test fun realWordProgressUsesItsSuppliedTimeWindow() {
        assertEquals(0f, LyricsDisplayMetrics.wordProgress(1_000L, 400L, 900f), 0.0001f)
        assertEquals(0.5f, LyricsDisplayMetrics.wordProgress(1_000L, 400L, 1_200f), 0.0001f)
        assertEquals(1f, LyricsDisplayMetrics.wordProgress(1_000L, 400L, 1_500f), 0.0001f)
    }

    @Test fun playbackProgressIsClampedToTheTrack() {
        assertEquals(0f, LyricsDisplayMetrics.trackProgress(positionMs = -1L, durationMs = 100L), 0.0001f)
        assertEquals(0.25f, LyricsDisplayMetrics.trackProgress(positionMs = 25L, durationMs = 100L), 0.0001f)
        assertEquals(1f, LyricsDisplayMetrics.trackProgress(positionMs = 120L, durationMs = 100L), 0.0001f)
        assertEquals(0f, LyricsDisplayMetrics.trackProgress(positionMs = 20L, durationMs = 0L), 0.0001f)
    }

    @Test fun seekHudThicknessFollowsPlaybackProgress() {
        
        assertEquals(1.6f, LyricsDisplayMetrics.seekHudStrokeDp(0f), 0.0001f)
        assertEquals(3.8f, LyricsDisplayMetrics.seekHudStrokeDp(0.5f), 0.0001f)
        assertEquals(6.0f, LyricsDisplayMetrics.seekHudStrokeDp(1f), 0.0001f)
        assertEquals(1.6f, LyricsDisplayMetrics.seekHudStrokeDp(-0.4f), 0.0001f)
        assertEquals(6f, LyricsDisplayMetrics.seekHudStrokeDp(2f), 0.0001f)
        // 已唱段恒比未唱段厚 1.2dp
        assertEquals(2.8f, LyricsDisplayMetrics.seekHudPlayedStrokeDp(0f), 0.0001f)
        assertEquals(7.2f, LyricsDisplayMetrics.seekHudPlayedStrokeDp(1f), 0.0001f)
    }
}
