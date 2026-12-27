package com.netmusiclite.data

import org.json.JSONArray
import org.json.JSONObject

@Suppress("UNUSED_PARAMETER")
object MusicGateway {
    data class VipGrowth(val growthPoint: Long, val level: Int)

    data class VipCheckInState(val signedToday: Boolean, val recordId: Long)

    data class VipSignResult(val ok: Boolean, val message: String)

    data class VipMaxScore(val unGetAllScore: Long, val gap: Long)

    data class SearchResult(val songs: List<Song>, val artists: List<ArtistItem>, val albums: List<AlbumItem>)

    data class DownloadUrlResult(val url: String?, val reason: String? = null)

    data class LyricBundle(
            val lrc: String?,
            val trans: String?,
            val roma: String?,
            val yrc: String? = null,
        )

    data class CloudLikeResult(val ok: Boolean, val privateCloudStored: Boolean)

    internal data class LikedSnapshot(val songs: List<Song>, val complete: Boolean)

    data class CloudPage(
            val songs: List<CloudSong>,
            val cursor: String?,
            val hasMore: Boolean,
            val code: Int,
            val nextOffset: Int? = null,
        )

    enum class PlaylistEditOutcome { APPLIED, ALREADY, FAILED }

    data class AlbumDetail(
            val name: String,
            val coverUrl: String?,
            val songs: List<Song>,
            val subscribed: Boolean = false,
        )

    data class ArtistTracks(val songs: List<Song>, val more: Boolean)

    data class ArtistPage(val artist: ArtistItem, val songs: List<Song>, val firstPage: ArtistTracks? = null)

    data class UserRelationPage(val users: List<FriendInfo>, val more: Boolean)

    data class MsgSendResult(val ok: Boolean, val code: Int, val reason: String?)

    data class FanPage(val posts: List<ArtistPost>, val hasMore: Boolean)

    data class CommentReplies(
            val total: Int,
            val items: List<CommentItem>,
            val hasMore: Boolean = false,
            val nextTime: Long = 0L,
        )

    fun error(): String? = null

    suspend fun scrobble(songId: Long, timeSec: Int, withStart: Boolean = true): Boolean = false

    suspend fun account(): JSONObject? = null

    suspend fun ensureUid(): Long = 0L

    suspend fun vipExpire(uid: Long): Long? = null

    suspend fun vipGrowth(): VipGrowth? = null

    suspend fun vipCheckInState(): VipCheckInState? = null

    suspend fun vipCheckIn(): VipSignResult = VipSignResult(false, "")

    suspend fun vipMaxScore(): VipMaxScore? = null

    suspend fun vipClaimAll(): VipSignResult = VipSignResult(false, "")

    suspend fun search(kw: String, limit: Int = 20): SearchResult = SearchResult(emptyList(), emptyList(), emptyList())

    suspend fun searchSongs(kw: String, limit: Int = 10): List<Song> = emptyList()

    suspend fun searchPlaylists(kw: String, limit: Int = 6): List<PlaylistItem> = emptyList()

    suspend fun songDetail(ids: List<Long>): List<Song> = emptyList()

    suspend fun songArtists(id: Long): List<ArtistItem> = emptyList()

    suspend fun songUrl(id: Long, level: String = "standard"): String? = null

    suspend fun downloadUrl(id: Long, level: String = "standard"): DownloadUrlResult = DownloadUrlResult(null)

    suspend fun lyricV1(id: Long): LyricBundle = LyricBundle(null, null, null)

    suspend fun lyricV1(song: Song): LyricBundle = LyricBundle(null, null, null)

    suspend fun lyric(id: Long): Pair<String?, String?> = (null to null)

    suspend fun userDetail(uid: Long): UserDetail? = null

    suspend fun accountSecuritySummary(): AccountSecuritySummary = AccountSecuritySummary()

    suspend fun likeSong(id: Long, like: Boolean): Boolean = false

    suspend fun likeCloudSong(id: Long, like: Boolean, cloudUserId: Long): CloudLikeResult = CloudLikeResult(false, false)

    suspend fun likeList(uid: Long): List<Long>? = null

    fun noteAlbumSub(id: Long, sub: Boolean) { }

    fun albumSubOverride(id: Long): Boolean? = null

    fun notePlaylistSub(pid: Long, sub: Boolean) { }

    fun playlistSubOverride(pid: Long): Boolean? = null

    fun invalidateAlbumSubIds() { }

    suspend fun isAlbumSubscribed(id: Long): Boolean? = null

    suspend fun likedSongs(uid: Long): List<Song> = emptyList()

    suspend fun likedSongsOrNull(uid: Long): List<Song>? = null

    internal suspend fun likedSnapshot(uid: Long): LikedSnapshot? = null

    suspend fun cloudSongs(cursor: String? = null, offset: Int = 0, limit: Int = 50): CloudPage = CloudPage(emptyList(), null, false, 0)

    suspend fun expandQueryKeys(query: String, limit: Int = 8): List<String> = emptyList()

    suspend fun aliasCandidates(keyword: String, limit: Int = 5): List<Pair<String, List<String>>> = emptyList()

    suspend fun userRecord(uid: Long, type: Int): List<PlayRecord> = emptyList()

    suspend fun songPlayAboutBlocks(songId: Long): JSONArray? = null

    suspend fun songBaike(song: Song, uid: Long): SongBaikeData = SongBaikeData(null, null, emptyList(), emptyList(), null, emptyList())

    suspend fun comments(songId: Long, offset: Int, limit: Int = 20): Pair<List<CommentItem>, List<CommentItem>>? = null

    suspend fun searchHot(): List<HotSearch> = emptyList()

    suspend fun dailyRecommend(): List<Song> = emptyList()

    suspend fun personalFM(): List<Song> = emptyList()

    suspend fun fmBatch(rounds: Int = 3): List<Song> = emptyList()

    suspend fun roomSeedSongs(count: Int = 5): List<Song> = emptyList()

    suspend fun heartModeList(seedSongId: Long, count: Int = 30): List<Song> = emptyList()

    suspend fun localRcmdPool(seedSongId: Long, exclude: Set<Long>, want: Int = 10): List<Song> = emptyList()

    suspend fun userPlaylists(uid: Long): List<PlaylistItem> = emptyList()

    suspend fun userPlaylistsOrNull(uid: Long): List<PlaylistItem>? = null

    suspend fun playlistDetail(id: Long): Pair<PlaylistItem, List<Song>>? = null

    suspend fun playlistSublist(limit: Int = 100, offset: Int = 0): List<PlaylistItem> = emptyList()

    suspend fun createPlaylist(name: String): Long? = null

    suspend fun addToPlaylist(pid: Long, trackIds: List<Long>): PlaylistEditOutcome = PlaylistEditOutcome.FAILED

    suspend fun addToPlaylist(pid: Long, trackId: Long): PlaylistEditOutcome = PlaylistEditOutcome.FAILED

    suspend fun removeFromPlaylist(pid: Long, trackIds: List<Long>): PlaylistEditOutcome = PlaylistEditOutcome.FAILED

    suspend fun subPlaylist(pid: Long, sub: Boolean): Boolean = false

    suspend fun albumDetail(id: Long): AlbumDetail? = null

    suspend fun subAlbum(id: Long, sub: Boolean): Boolean = false

    suspend fun artistSongPage(id: Long, newest: Boolean, page: Int): ArtistTracks? = null

    suspend fun artistHot(id: Long): ArtistPage? = null

    suspend fun artistAlbums(id: Long): List<AlbumItem> = emptyList()

    suspend fun albumSublist(limit: Int = 100, offset: Int = 0): List<AlbumItem> = emptyList()

    suspend fun albumSublistOrNull(): List<AlbumItem>? = null

    suspend fun artistSub(id: Long, sub: Boolean): Boolean = false

    suspend fun artistFollowed(id: Long): Boolean = false

    suspend fun friends(uid: Long): List<FriendInfo> = emptyList()

    suspend fun userRelation(
        uid: Long,
        fans: Boolean,
        offset: Int,
        limit: Int = 30,
    ): UserRelationPage? = null

    suspend fun artistMsgSessions(): List<ChatSession>? = null

    suspend fun kickDevice(deviceKey: String): Boolean = false

    suspend fun msgSessions(limit: Int = 30): List<ChatSession>? = null

    suspend fun msgHistory(uid: Long, before: Long = 0L, limit: Int = 30): List<ChatMessage>? = null

    suspend fun msgMarkRead(uid: Long): Boolean = false

    suspend fun msgSendDetailed(uid: Long, text: String): MsgSendResult = MsgSendResult(false, 0, null)

    suspend fun msgSend(uid: Long, text: String): Boolean = false

    suspend fun msgSendCode(uid: Long, text: String): Int = 0

    suspend fun msgSendSong(uid: Long, songId: Long, msg: String = ""): Boolean = false

    suspend fun shareSongToDetailed(uid: Long, song: Song): MsgSendResult = MsgSendResult(false, 0, null)

    suspend fun shareSongTo(uid: Long, song: Song): Boolean = false

    suspend fun artistDynamic(artistId: Long, limit: Int = 30, restart: Boolean = false): FanPage? = null

    suspend fun artistCircleEntrance(artistId: Long): JSONObject? = null

    suspend fun likeEvent(threadId: String, like: Boolean): Boolean = false

    suspend fun likeComment(threadId: String, commentId: Long, like: Boolean): Boolean = false

    const val DIAG_ON: Boolean = false

    private fun logDiag(name: String, j: JSONObject) { }

    suspend fun diagCommentLike(songId: Long) { }

    suspend fun commentsByThread(
        threadId: String,
        offset: Int,
        limit: Int = 20,
    ): Pair<List<CommentItem>, List<CommentItem>>? = null

    suspend fun commentReplies(
        threadId: String,
        commentId: Long,
        limit: Int = 20,
        time: Long = 0L,
    ): CommentReplies = CommentReplies(0, emptyList())

    suspend fun addComment(
        threadId: String,
        resourceId: Long,
        resourceType: Int,
        content: String,
        replyCommentId: Long = 0L,
    ): Boolean = false

}