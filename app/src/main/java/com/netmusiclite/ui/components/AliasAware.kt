package com.netmusiclite.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.netmusiclite.data.MusicGateway
import com.netmusiclite.data.Song
import com.netmusiclite.data.SongAliasStore
import com.netmusiclite.data.SongQuery

@Composable
fun rememberAliasAwareSongs(songs: List<Song>, filter: String): List<Song> {
    val ctx = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    var extraKeys by remember(filter) { mutableStateOf<List<String>?>(null) }

    val withAlias = remember(songs, tick) { SongAliasStore.inject(ctx, songs) }
    val visible = remember(withAlias, filter, extraKeys) {
        if (filter.isEmpty()) {
            withAlias
        } else {
            val keys = extraKeys
            withAlias.filter { s ->
                SongQuery.matches(s, filter) || keys?.any { SongQuery.matches(s, it) } == true
            }
        }
    }

    LaunchedEffect(filter, songs) {
        if (filter.isBlank() || songs.isEmpty()) return@LaunchedEffect
        // ① 直接匹配（含已缓存译名）命中就不折腾
        if (SongAliasStore.inject(ctx, songs).any { SongQuery.matches(it, filter) }) return@LaunchedEffect

        val keys = runCatching { MusicGateway.expandQueryKeys(filter) }.getOrDefault(emptyList())
        if (keys.isNotEmpty()) {
            extraKeys = keys
            if (songs.any { s -> keys.any { SongQuery.matches(s, it) } }) return@LaunchedEffect
        }
        // ③ 逐首别名反查兜底
        var rounds = 0
        while (rounds < 3) {
            if (SongAliasStore.resolveMissing(ctx, songs).isEmpty()) break
            tick++
            rounds++
        }
    }
    return visible
}

 
fun List<Song>.filterByQuery(query: String): List<Song> =
    if (query.isEmpty()) this else filter { SongQuery.matches(it, query) }
