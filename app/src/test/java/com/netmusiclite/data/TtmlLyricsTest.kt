package com.netmusiclite.data

import org.junit.Assert.*
import org.junit.Test

class TtmlLyricsTest {
    @Test fun clocksAndOffsets() {
        assertEquals(62030L, TtmlLyrics.time("01:02.03"))
        assertEquals(3600123L, TtmlLyrics.time("01:00:00.1239"))
        assertEquals(2000L, TtmlLyrics.time("2s"))
        assertNull(TtmlLyrics.time("01:71"))
        assertNull(TtmlLyrics.time("12f"))
    }

    @Test fun nestedTimingWordsAndTranslation() {
        val xml = """<tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="urn:meta"><body begin="1s">
            <p begin="2s" dur="1s"><span begin="0s" dur="350ms">晨</span><span begin="350ms">光</span>
            <span ttm:role="x-translation">Light</span></p></body></tt>"""
        val (lines, translations) = LocalLyricStore.parse(xml)
        assertEquals("晨光", lines.single().text)
        assertEquals("Light", translations[3000L])
        assertEquals(listOf(LyricWord("晨", 3000, 350), LyricWord("光", 3350, 650)), lines.single().words)
    }

    @Test fun rejectsDoctypeBrokenAndUntimedDocuments() {
        for (xml in listOf("<!DOCTYPE tt><tt/>", "<tt>", "<tt><p>text</p></tt>", "<tt><p begin='1f'>X</p></tt>"))
            assertTrue(TtmlLyrics.parse(xml).first.isEmpty())
    }
}
