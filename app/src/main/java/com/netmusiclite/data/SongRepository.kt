package com.netmusiclite.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

object SongRepository {
    data class Page(val results: MusicGateway.SearchResult, val playlists: List<PlaylistItem>)

    suspend fun searchPage(query: String, playlistLimit: Int): Page = coroutineScope {
        val tracks = async { search(query) }
        val playlists = async {
            try {
                searchPlaylists(query, playlistLimit).filter { it.id > 0L }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
        }
        Page(tracks.await(), playlists.await())
    }

    suspend fun recommendations(current: List<Song>): List<Song> {
        val daily = if (current.isEmpty()) try {
            dailyRecommendations()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        } else emptyList()
        currentCoroutineContext().ensureActive()
        val batch = daily.ifEmpty { personalRecommendations() }
        currentCoroutineContext().ensureActive()
        return freshSongs(current, batch)
    }

    internal fun freshSongs(current: List<Song>, batch: List<Song>): List<Song> {
        val seen = current.mapTo(HashSet()) { it.id }
        return batch.filter { it.id > 0L && seen.add(it.id) }
    }

    suspend fun search(query: String, limit: Int = 20) =
        MusicGateway.search(query, limit)

    suspend fun searchPlaylists(query: String, limit: Int = 6): List<PlaylistItem> =
        MusicGateway.searchPlaylists(query, limit)

    suspend fun dailyRecommendations(): List<Song> =
        MusicGateway.dailyRecommend()

    suspend fun personalRecommendations(): List<Song> =
        MusicGateway.personalFM()

    suspend fun songUrl(id: Long, level: String = "standard"): String? =
        MusicGateway.songUrl(id, level)

    suspend fun likedSongIds(uid: Long): List<Long>? =
        MusicGateway.likeList(uid)

    suspend fun setLiked(id: Long, liked: Boolean): Boolean =
        MusicGateway.likeSong(id, liked)
}
