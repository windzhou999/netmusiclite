package com.netmusiclite.ui.screens.local

import com.netmusiclite.data.DownloadStore
import com.netmusiclite.data.Song

internal enum class LocalGroupKind(val label: String) {
    Playlist("歌单"),
    Album("专辑"),
    Single("单曲"),
}

 
internal data class LocalGroup(
    val key: String,
    val name: String,
    val kind: LocalGroupKind,
     
    val songs: List<Song>,
     
    val latest: Long,
)

internal fun groupLocalSongs(list: List<Song>): List<LocalGroup> {
    if (list.isEmpty()) return emptyList()
    data class Seed(val key: String, val name: String, val kind: LocalGroupKind)
    
    //   旧实现写进 sortedByDescending 的选择器里——Kotlin 的 sortedBy 每次比较都重算 key，
    
    val tsById = HashMap<Long, Long>(list.size)
    list.forEach { tsById[it.id] = DownloadStore.downloadedAt(it.id) }
    val groups = LinkedHashMap<String, Pair<Seed, MutableList<Song>>>()
    list.forEach { s ->
        val src = if (s.id > 0L) DownloadStore.sourceOf(s.id) else null
        val seed = when {
            src != null -> Seed("p${src.id}", src.name, LocalGroupKind.Playlist)
            s.albumId > 0L -> Seed("a${s.albumId}", s.album.ifBlank { "未知专辑" }, LocalGroupKind.Album)
            s.album.isNotBlank() -> Seed("h${s.album.hashCode()}", s.album, LocalGroupKind.Album)
            else -> Seed("s${s.id}", s.title, LocalGroupKind.Single)
        }
        groups.getOrPut(seed.key) { seed to mutableListOf() }.second.add(s)
    }
    return groups.map { (_, pair) ->
        val (seed, songs) = pair
        val sorted = songs.sortedByDescending { tsById[it.id] ?: 0L }
        LocalGroup(
            key = seed.key,
            name = seed.name,
            kind = seed.kind,
            songs = sorted,
            latest = songs.maxOf { tsById[it.id] ?: 0L },
        )
    }.sortedWith(compareByDescending<LocalGroup> { it.latest }.thenBy { it.name })
}

 
internal fun groupTimeText(ms: Long): String =
    if (ms > 0L) java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.US)
        .format(java.util.Date(ms)) else ""

 
internal fun groupDurationText(songs: List<Song>): String {
    val total = songs.sumOf { it.durationMs.toLong().coerceAtLeast(0L) } / 1000L
    val h = total / 3600L
    val m = (total % 3600L) / 60L
    return if (h > 0L) "${h}小时${m}分" else "${m}分"
}
