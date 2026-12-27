package com.netmusiclite.data

import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadStorePolicyTest {

    @Test
    fun mimeTypeForAudioAndCoverExtensions() {
        assertEquals("audio/flac", DownloadStore.mimeTypeFor("ncm_123.flac"))
        assertEquals("audio/mp4", DownloadStore.mimeTypeFor("ncm_123.m4a"))
        assertEquals("audio/mpeg", DownloadStore.mimeTypeFor("ncm_123.mp3"))
        assertEquals("audio/aac", DownloadStore.mimeTypeFor("ncm_123.aac"))
        assertEquals("audio/ogg", DownloadStore.mimeTypeFor("ncm_123.ogg"))
        assertEquals("image/jpeg", DownloadStore.mimeTypeFor("ncm_123.jpg"))
    }

    @Test
    fun mimeTypeForLyricsUsesOctetStreamToPreventTxtRename() {
        assertEquals("application/octet-stream", DownloadStore.mimeTypeFor("ncm_123.lrc"))
        assertEquals("application/octet-stream", DownloadStore.mimeTypeFor("ncm_123.roma"))
    }
}
