package com.netmusiclite.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

@Suppress("UNUSED_PARAMETER")
object GroupSession {
    var active: Boolean by mutableStateOf(false)

    var isHost: Boolean by mutableStateOf(false)

    var roomId: String? by mutableStateOf(null)

    var chatRoomId: String? by mutableStateOf(null)

    var creatorId: String? by mutableStateOf(null)

    var members: List<FriendInfo> by mutableStateOf(emptyList())

    var curUsers: Long by mutableStateOf(0L)

    var totalUsers: Long by mutableStateOf(0L)

    var roomListenMs: Long by mutableStateOf(0L)

    fun liveUserCount(): Long = 0L

    var statusText: String by mutableStateOf("")

    var connected: Boolean by mutableStateOf(true)

    var fltMode: Boolean by mutableStateOf(false)

    var fltTitle: String by mutableStateOf("")

    var fltLocalPause: Boolean by mutableStateOf(false)

    fun onFltUserResume() { }

    val isFltRoom: Boolean get() = false

    val canControlRoom: Boolean get() = false

    var roomType: String by mutableStateOf("")

    var fltUsers: Long by mutableStateOf(0L)

    var fltCurUsers: Long by mutableStateOf(0L)

    var lastCommandText: String? by mutableStateOf(null)

    var syncedSongIds: List<Long> by mutableStateOf(emptyList())

    var rcmdSongIds: List<Long> by mutableStateOf(emptyList())
        private set

    var rcmdUpdatedAt: Long by mutableStateOf(0L)
        private set

    enum class RcmdSource { NONE, OFFICIAL, LOCAL }

    var rcmdSource by mutableStateOf(RcmdSource.NONE)
        private set

    var sessionStartWallMs = 0L

    var memberRoomSecs: Map<Long, Long> by mutableStateOf(emptyMap())

    var serverTimeUids: Set<Long> by mutableStateOf(emptySet())

    fun init(ctx: android.content.Context) { }

    fun deferLocalAdvance() { }

    fun catchUpForHeadsetResume() { }

    fun parseInvite(raw: String): Pair<String, String?> = ("" to null)

    suspend fun create(): Boolean = false

    suspend fun joinDiscovered(): Boolean = false

    suspend fun join(code: String): Boolean = false

    suspend fun createFlt(artistId: Long, inviteUids: List<Long> = emptyList()): Boolean = false

    var queueSyncState: String by mutableStateOf("")

    var queueSyncNote: String by mutableStateOf("")

    suspend fun pullRoomQueueNow(): Boolean = false

    suspend fun tryRestore(): Boolean = false

    fun requestTailExtension(): Boolean = false

    enum class RcmdResult { UPDATED, UNCHANGED, EMPTY, FAILED }

    var recommendNote: String by mutableStateOf("")
        private set

    var recommendBusy: Boolean by mutableStateOf(false)
        private set

    suspend fun syncRcmdOnce() { }

    suspend fun refreshRecommendationDetailed(): RcmdResult = RcmdResult.FAILED

    suspend fun refreshRecommendation(): Boolean = false

    suspend fun recommendSongs(): List<Song> = emptyList()

    suspend fun recommendSongsOrNull(): List<Song>? = null

    enum class AddResult { ADDED, DUPLICATE, FAILED }

    var queueReportRejected: Boolean by mutableStateOf(false)
        private set

    fun addToRoomQueue(song: Song): Boolean = false

    fun addToRoomQueueResult(song: Song): AddResult = AddResult.FAILED

    fun addMultiToRoomQueue(songs: List<Song>): Pair<Int, Int> = (0 to 0)

    fun inQueue(songId: Long): Boolean = false

    fun removeFromRoomQueue(i: Int): Boolean = false

    const val ROOM_SEED_SIZE = 5

    fun refillRoomQueueAsync() { }

    fun reportCommand(commandType: String, targetSongId: Long, progressMs: Long) { }

    fun reportSwitch(
        commandType: String,
        targetSongId: Long,
        progressMs: Long,
        formerSongId: Long,
        auto: Boolean,
    ) { }

    fun reportSeek(progressMs: Long) { }

    fun onLocalPlayModeChanged() { }

    fun syncPlaylist(songs: List<Song>) { }

    fun syncPlaylistIfHost(songs: List<Song>) { }

    fun shareLink(): String? = null

    enum class InviteResult { DELIVERED, LINK_ONLY, FAILED }

    suspend fun invite(uid: Long): InviteResult = InviteResult.FAILED

    suspend fun inviteAll(uids: List<Long>): Int = 0

    fun end(notice: String? = null, silent: Boolean = false) { active = false; connected = false; roomId = null }

}