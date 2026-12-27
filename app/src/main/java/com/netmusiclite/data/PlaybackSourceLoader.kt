package com.netmusiclite.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

 
internal class PlaybackSourceLoader(
    private val fetch: suspend (Long, String) -> String? = { id, level -> SongRepository.songUrl(id, level) },
) {
    private val cache = PlaybackUrlCache()
    private var generation = 0L

    suspend fun resolve(ctx: Context, song: Song): String? {
        LocalMusic.localUri(song)?.let { return it.toString() }
        DownloadStore.localFile(ctx, song.id)?.let { return it.absolutePath }
        val level = QualityPrefs.level
        val uid = SessionStore.uid
        return cache.get(song.id, uid, level) ?: remote(song.id, level)
    }

    private suspend fun remote(id: Long, level: String): String? = withContext(Dispatchers.IO) {
        fetch(id, level)?.let { playbackUrl(it, false) }
    }

    suspend fun preload(ctx: Context, ids: List<Long>) {
        val ticket = ++generation
        val uid = SessionStore.uid
        val level = QualityPrefs.level
        for (id in ids) {
            if (generation != ticket) return
            if (cache.get(id, uid, level) != null || DownloadStore.localFile(ctx, id) != null) continue
            try {
                val url = remote(id, level) ?: continue
                if (generation == ticket) cache.put(id, uid, level, url)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                // A best-effort preload should never interrupt current playback.
            }
        }
    }

    fun resolveMediaUri(value: String): Uri {
        val uri = Uri.parse(value)
        return when (uri.scheme?.lowercase()) {
            "content", "file", "http", "https" -> uri
            else -> Uri.fromFile(java.io.File(value))
        }
    }
}

internal class PlaybackUrlCache(
    private val now: () -> Long = { android.os.SystemClock.elapsedRealtime() },
    private val limit: Int = 64,
    private val ttl: Long = 600_000L,
) {
    private data class Key(val id: Long, val uid: Long, val level: String)
    private data class Entry(val url: String, val expiry: Long)
    private val items = LinkedHashMap<Key, Entry>()

    fun get(id: Long, uid: Long, level: String): String? {
        val key = Key(id, uid, level)
        val item = items[key] ?: return null
        if (item.expiry > now()) return item.url
        items.remove(key)
        return null
    }

    fun put(id: Long, uid: Long, level: String, url: String) {
        val time = now()
        val key = Key(id, uid, level)
        items.remove(key)
        items[key] = Entry(url, time + ttl)
        while (items.size > limit) items.remove(items.keys.first())
    }
}

internal fun playbackUrl(url: String, keepHttp: Boolean): String =
    if (!keepHttp && url.startsWith("http://")) "https://" + url.removePrefix("http://") else url
