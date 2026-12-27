package com.netmusiclite.data

import kotlinx.coroutines.launch

fun songCoverModel(song: Song?): Any? {
    song ?: return null
    val localAudioUri = LocalMusic.localUri(song)
    if (localAudioUri != null) {
        LocalCoverStore.ensure(song.id, localAudioUri)
        LocalCoverStore.coverFileIfReady(song.id)?.let { return it }
        return null
    }
    if (DownloadStore.states[song.id] == 2) {
        DownloadStore.coverFile(song.id)?.let { return it }
        DownloadStore.fileFor(song.id)?.let { file ->
            EmbeddedCovers.load(song.id, file)?.let { return it }
        }
    }
    return song.coverUrl
}

// Keep downloaded artwork in a bounded in-memory cache only. Never export a JPG.
private object EmbeddedCovers {
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO.limitedParallelism(1))
    private val images = object : android.util.LruCache<Long, ByteArray>(3 * 1024 * 1024) {
        override fun sizeOf(key: Long, value: ByteArray) = value.size.coerceAtLeast(1024)
    }
    private val pending = java.util.concurrent.ConcurrentHashMap.newKeySet<Long>()
    private val generations = androidx.compose.runtime.mutableStateMapOf<Long, Int>()
    fun load(id: Long, file: java.io.File): ByteArray? {
        generations[id]
        images.get(id)?.let { return it.takeIf { data -> data.isNotEmpty() } }
        if (pending.add(id)) scope.launch {
            try {
                val bytes = AudioTags.cover(file)?.takeIf { it.size <= images.maxSize() } ?: byteArrayOf()
                images.put(id, bytes)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    generations[id] = (generations[id] ?: 0) + 1
                }
            } finally { pending.remove(id) }
        }
        return null
    }
}
