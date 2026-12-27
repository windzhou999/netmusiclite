package com.netmusiclite.data

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LocalLyricsTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun brokenTtmlFallsBackToLrcAndValidTtmlWins() {
        folder.newFile("music.lrc").writeText("[00:01.1]A")
        val file = folder.newFile("music.ttml")
        file.writeText("<tt>")
        assertEquals(LocalLyricStore.Source.SIDECAR_LRC, LocalLyricStore.readSidecar(folder.root, "music")?.from)
        file.writeText("<tt><body><p begin='1s'>B</p></body></tt>")
        assertEquals(LocalLyricStore.Source.SIDECAR_TTML, LocalLyricStore.readSidecar(folder.root, "music")?.from)
        assertNull(LocalLyricStore.readSidecar(folder.root, "absent"))
    }

    @Test fun sortAndMergeTranslation() {
        val (lines, trans) = LocalLyricStore.parse("[00:02.10]B\n[00:01.1]A\n[00:01.10]甲")
        assertEquals(listOf(1100L, 2100L), lines.map { it.timeMs })
        assertEquals("甲", trans[1100L])
    }

    @Test fun plainTextUsesDuration() {
        assertEquals(5000L, LocalLyricStore.parse("One\nTwo", 10000).first.last().timeMs)
    }
}
