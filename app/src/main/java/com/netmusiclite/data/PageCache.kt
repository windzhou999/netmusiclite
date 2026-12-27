package com.netmusiclite.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object PageCache {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // ---------- 我喜欢 ----------
    private data class LikedPage(val uid: Long, val songs: List<Song>)
    private val likedMutex = Mutex()
    @Volatile private var liked: LikedPage? = null
    @Volatile private var likedRevision = 0L

    @Synchronized
    fun invalidateLiked() {
        likedRevision++
        liked = null
    }

    

    fun clearAccountScoped() {
        invalidateLiked()
        playlists = null; playlistsUid = -1L
        albums = null; albumsUid = -1L
        synchronized(details) { details.clear() }
        synchronized(records) { records.clear() }
    }

    internal fun cachedLikedSongs(uid: Long): List<Song>? =
        liked?.takeIf { uid > 0 && uid == it.uid }?.songs

    suspend fun likedSongs(uid: Long, forceRefresh: Boolean = false): List<Song> {
        val epoch = SessionStore.epoch
        fun currentAccount() = uid > 0 && uid == SessionStore.uid && epoch == SessionStore.epoch
        val before = liked
        return likedMutex.withLock {
            while (currentAccount()) {
                if (!forceRefresh || liked !== before) cachedLikedSongs(uid)?.let { return@withLock it }
                val revision = likedRevision
                val fresh = MusicGateway.likedSnapshot(uid)
                if (!currentAccount()) break
                if (revision != likedRevision) continue
                if (fresh?.complete == true) {
                    withContext(Dispatchers.IO) {
                        if (revision == likedRevision && currentAccount()) OfflineCache.saveLiked(uid, fresh.songs)
                    }
                    synchronized(this@PageCache) {
                        if (revision == likedRevision && currentAccount()) {
                            liked = LikedPage(uid, fresh.songs)
                            return@withLock fresh.songs
                        }
                    }
                    continue
                }
                // 部分结果及离线回退只用于本次显示，下次打开仍会尝试联网。
                val fallback = fresh?.songs ?: cachedLikedSongs(uid)
                    ?: withContext(Dispatchers.IO) { OfflineCache.loadLiked(uid) }
                if (revision == likedRevision && currentAccount()) return@withLock fallback.orEmpty()
            }
            emptyList()
        }
    }

    // ---------- 每日推荐（按自然日缓存）----------
    @Volatile private var dailyDay = ""
    @Volatile private var daily: List<Song>? = null

    suspend fun dailyRecommend(forceRefresh: Boolean = false): List<Song> {
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            .format(java.util.Date())
        if (!forceRefresh && today == dailyDay) daily?.let { return it }
        val fresh = MusicGateway.dailyRecommend()
        if (fresh.isNotEmpty()) { daily = fresh; dailyDay = today }
        return fresh
    }

    // ---------- 歌单列表（新建/收藏后失效）----------
    @Volatile private var playlistsUid = -1L
    @Volatile private var playlists: List<PlaylistItem>? = null

    fun invalidatePlaylists() { playlists = null }

    suspend fun userPlaylists(uid: Long, forceRefresh: Boolean = false): List<PlaylistItem> {
        if (uid <= 0L) return emptyList()
        if (!forceRefresh && uid == playlistsUid) playlists?.let { return it }
        val fresh = runCatching { MusicGateway.userPlaylistsOrNull(uid) }.getOrNull()
        if (fresh != null) {
            playlists = fresh; playlistsUid = uid
            withContext(Dispatchers.IO) { OfflineCache.savePlaylists(uid, fresh) }
            return fresh
        }
        if (playlistsUid == uid) playlists?.let { return it }
        if (playlistsUid != uid) playlists = null
        val cached = withContext(Dispatchers.IO) { OfflineCache.loadPlaylists(uid) }
        if (cached != null) { playlists = cached; playlistsUid = uid; return cached }
        return emptyList()
    }

    
    // 与歌单列表同款会话级缓存：进过一次就吃缓存，收藏/取消收藏后由 invalidate 清理
    @Volatile private var albumsUid = -1L
    @Volatile private var albums: List<AlbumItem>? = null

    fun invalidateAlbumSublist() { albums = null }

    suspend fun albumSublist(uid: Long, forceRefresh: Boolean = false): List<AlbumItem> {
        if (uid <= 0L) return emptyList()
        if (!forceRefresh && uid == albumsUid) albums?.let { return it }
        val fresh = runCatching { MusicGateway.albumSublistOrNull() }.getOrNull()
        if (fresh != null) {
            albums = fresh; albumsUid = uid
            withContext(Dispatchers.IO) { OfflineCache.saveAlbums(uid, fresh) }
            return fresh
        }
        if (albumsUid == uid) albums?.let { return it }
        if (albumsUid != uid) albums = null
        val cached = withContext(Dispatchers.IO) { OfflineCache.loadAlbums(uid) }
        if (cached != null) { albums = cached; albumsUid = uid; return cached }
        return emptyList()
    }

    // ---------- 专辑 / 歌单详情（LRU，最多 12 条）----------
     
    private fun accountUid(): Long = SessionStore.uid
    private const val DETAIL_MAX = 12
    private val details = object : LinkedHashMap<String, Any>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Any>?): Boolean =
            size > DETAIL_MAX
    }

    @Suppress("UNCHECKED_CAST")
    internal fun cachedAlbumDetail(id: Long): MusicGateway.AlbumDetail? =
        synchronized(details) { details["al:${accountUid()}:$id"] as? MusicGateway.AlbumDetail }

    suspend fun albumDetail(id: Long): MusicGateway.AlbumDetail? {
        val uid = accountUid()
        val key = "al:$uid:$id"
        cachedAlbumDetail(id)?.let { return it }
        val fresh = MusicGateway.albumDetail(id)
        if (fresh != null) {
            synchronized(details) { details[key] = fresh }
            // 离线缓存：点开过的专辑自动落盘（与歌单详情同一口径），断网可再进
            OfflineCache.saveAlbumDetail(uid, id, fresh)
            return fresh
        }
        // 断网/失败兜底：只吃当前账号上次点开时落盘的快照
        return OfflineCache.loadAlbumDetail(uid, id)?.also { cached ->
            synchronized(details) { details[key] = cached }
        }
    }

     
    fun invalidateAlbumDetail(id: Long) {
        synchronized(details) { details.remove("al:${accountUid()}:$id") }
    }

    @Suppress("UNCHECKED_CAST")
    internal fun cachedPlaylistDetail(id: Long): Pair<PlaylistItem, List<Song>>? =
        synchronized(details) { details["pl:${accountUid()}:$id"] as? Pair<PlaylistItem, List<Song>> }

    suspend fun playlistDetail(id: Long): Pair<PlaylistItem, List<Song>>? {
        val uid = accountUid()
        val key = "pl:$uid:$id"
        cachedPlaylistDetail(id)?.let { return it }
        val fresh = MusicGateway.playlistDetail(id)
        if (fresh != null) {
            synchronized(details) { details[key] = fresh }
            // 离线缓存：点击过的歌单自动落盘（仅列表数据，非音频），断网可再进
            OfflineCache.savePlaylistDetail(uid, id, fresh.first, fresh.second)
            return fresh
        }
        // 断网/失败兜底：只吃当前账号上次点击时落盘的快照（红心标识由 PlayerEngine.likedIds 离线恢复）
        return OfflineCache.loadPlaylistDetail(uid, id)?.also { cached ->
            synchronized(details) { details[key] = cached }
        }
    }

    
    
    // 返回时吃缓存原样还原（tab 由 rememberSaveable 恢复、数据由这里恢复），
    // 不重拉、列表不闪「加载中/暂无专辑」。与专辑/歌单详情同款 LRU 策略。
    // 关注态写穿：用户在艺人页点关注/取消后由 [setArtistFollowing] 同步覆盖，
    // 返回不会闪旧值；拉取失败（page == null）不落缓存，下次进入重试。
    @Suppress("UNCHECKED_CAST")
    internal fun cachedArtistBundle(id: Long): Triple<MusicGateway.ArtistPage?, List<AlbumItem>, Boolean>? =
        synchronized(details) { details["ar:${accountUid()}:$id"] as? Triple<MusicGateway.ArtistPage?, List<AlbumItem>, Boolean> }

    suspend fun artistBundle(id: Long): Triple<MusicGateway.ArtistPage?, List<AlbumItem>, Boolean>? {
        val key = "ar:${accountUid()}:$id"
        cachedArtistBundle(id)?.let { return it }
        val page = runCatching { MusicGateway.artistHot(id) }.getOrNull()
        val albums = runCatching { MusicGateway.artistAlbums(id) }.getOrDefault(emptyList())
        // 关注红心真实状态（旧版固定 false，已关注的艺人也显示未关注）
        val following = runCatching { MusicGateway.artistFollowed(id) }.getOrDefault(false)
        val fresh = Triple(page, albums, following)
        if (page != null) synchronized(details) { details[key] = fresh }
        return fresh
    }

     
    fun setArtistFollowing(id: Long, following: Boolean) {
        val key = "ar:${accountUid()}:$id"
        synchronized(details) {
            @Suppress("UNCHECKED_CAST")
            val cur = details[key] as? Triple<MusicGateway.ArtistPage?, List<AlbumItem>, Boolean> ?: return
            details[key] = Triple(cur.first, cur.second, following)
        }
    }

    // ---------- 听歌排行（10 分钟 TTL：页面秒开，又不至于「听完歌次数不变」。
    //  旧版 12 小时 + scrobble 后不失效 → 刚听完进排行页次数纹丝不动，像统计坏了） ----------
    private const val RECORD_TTL_MS = 10L * 60 * 1000
    private val records = HashMap<String, Pair<Long, List<PlayRecord>>>()

    suspend fun userRecord(uid: Long, type: Int): List<PlayRecord> {
        // key 用自愈后的 uid：uid=0 期间 heal 成功的话，缓存直接挂到真实 uid 名下
        val u = MusicGateway.ensureUid().takeIf { it > 0L } ?: uid
        val key = "${u}_$type"
        val hit = synchronized(records) { records[key] }
        if (hit != null && System.currentTimeMillis() - hit.first < RECORD_TTL_MS) return hit.second
        val fresh = MusicGateway.userRecord(u, type)
        if (fresh.isNotEmpty()) synchronized(records) { records[key] = System.currentTimeMillis() to fresh }
        return fresh
    }

     
    fun invalidateRecord() { synchronized(records) { records.clear() } }

    // ---------- 热搜榜（会话级缓存） ----------
    @Volatile private var hotSearch: List<HotSearch>? = null

    suspend fun searchHot(): List<HotSearch> {
        hotSearch?.let { return it }
        val fresh = MusicGateway.searchHot()
        if (fresh.isNotEmpty()) hotSearch = fresh
        return fresh
    }

     
    fun invalidatePlaylistDetail(id: Long) { synchronized(details) { details.remove("pl:${accountUid()}:$id") } }


    private const val SOCIAL_TTL_MS = 30L * 1000
    @Volatile private var friendsUid = -1L
    @Volatile private var friendsAt = 0L
    @Volatile private var friendsList: List<FriendInfo> = emptyList()
    @Volatile private var sessionsAt = 0L
    @Volatile private var sessionsList: List<ChatSession> = emptyList()

     
    fun cachedFriends(uid: Long): List<FriendInfo>? =
        friendsList.takeIf { uid == friendsUid && it.isNotEmpty() }

    fun cachedSessions(): List<ChatSession>? = sessionsList.takeIf { it.isNotEmpty() }

     
    fun invalidateMsgSessions() { sessionsList = emptyList(); sessionsAt = 0L }

     
    fun markSessionRead(uid: Long) {
        sessionsList = sessionsList.map { if (it.userId == uid) it.copy(unread = 0) else it }
        sessionsAt = 0L
    }

    suspend fun friends(uid: Long): List<FriendInfo> {
        if (uid == friendsUid && friendsList.isNotEmpty() &&
            System.currentTimeMillis() - friendsAt < SOCIAL_TTL_MS) return friendsList
        val fresh = MusicGateway.friends(uid)
        if (fresh.isNotEmpty()) {
            friendsList = fresh; friendsUid = uid; friendsAt = System.currentTimeMillis()
        }
        return fresh.ifEmpty { friendsList }
    }

     
    suspend fun msgSessionsRaw(): List<ChatSession>? {
        val fresh = MusicGateway.msgSessions()
        if (fresh != null) { sessionsList = fresh; sessionsAt = System.currentTimeMillis() }
        return fresh
    }

    suspend fun msgSessions(): List<ChatSession> {
        if (sessionsList.isNotEmpty() && System.currentTimeMillis() - sessionsAt < SOCIAL_TTL_MS) {
            return sessionsList
        }
        return msgSessionsRaw().orEmpty().ifEmpty { sessionsList }
    }

    

    fun trimMemory(aggressive: Boolean = false) {
        synchronized(details) { details.clear() }
        synchronized(records) { records.clear() }
        if (!aggressive) return
        // These three have account-scoped offline snapshots. Daily/social have none;
        // preserve their existing first-paint and offline behavior.
        invalidateLiked()
        invalidatePlaylists()
        invalidateAlbumSublist()
    }

     
    fun prefetch() {
        val uid = SessionStore.uid
        if (uid <= 0L) return
        scope.launch {
            runCatching { likedSongs(uid) }
            runCatching { userPlaylists(uid) }
            runCatching { dailyRecommend() }
        }
    }
}
