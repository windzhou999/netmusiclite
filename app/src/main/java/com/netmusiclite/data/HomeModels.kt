package com.netmusiclite.data

import androidx.compose.runtime.Immutable

data class HomePlaylistItem(
    val id: Long,
    val title: String,
    val coverUrl: String?,
)

data class HomeSection(
    val blockCode: String,
    val title: String,
    val playlists: List<HomePlaylistItem> = emptyList(),
    val songs: List<Song> = emptyList(),
) {
    val isEmpty: Boolean get() = playlists.isEmpty() && songs.isEmpty()
}


internal suspend fun fetchHomepageSections(maxPages: Int = 3): List<HomeSection> = emptyList()
