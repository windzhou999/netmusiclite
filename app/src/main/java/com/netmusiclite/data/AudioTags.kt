package com.netmusiclite.data

import android.media.MediaMetadataRetriever
import java.io.File


internal object AudioTags {
    fun read(file: File, field: String): String? = LocalLyricStore.textTags(file)[field]

    fun cover(file: File): ByteArray? = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            retriever.embeddedPicture
        } finally {
            runCatching { retriever.release() }
        }
    }.getOrNull()

    fun write(file: File, song: Song, lyrics: String?, roma: String?, yrc: String?, cover: ByteArray?) {
        // 公开版不内嵌修改音频容器标签，歌词由 DownloadStore 同步写入私有 sidecar 文件。
    }
}
