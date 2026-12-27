package com.netmusiclite.data

import androidx.compose.runtime.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal fun orderLikedIds(ids: List<Long>, playlist: Set<Long>): List<Long> {
    val members = ids.toHashSet()
    return ids.filterNot { it in playlist } + playlist.filter { it in members }
}

internal fun mergeLikes(fresh: List<Long>, changed: Set<Long>, confirmed: Set<Long>): Set<Long> {
    val result = fresh.toMutableSet()
    for (id in changed) {
        if (id in confirmed) result.add(id) else result.remove(id)
    }
    return result
}

 
internal class LikeRepository(private val scope: CoroutineScope, private val notifyUser: (String) -> Unit) {
    var likedIds by mutableStateOf<Set<Long>>(emptySet())
        private set
     
    private var likedOwnerUid = -1L
    private var refreshJob: Job? = null
    private var refreshEpoch = -1
    private val changedDuringRefresh = mutableSetOf<Long>()
    private val saveMutex = Mutex()
    private var confirmed = emptySet<Long>()

    private suspend fun persist(uid: Long, epoch: Int) {
        val snapshot = confirmed
        saveMutex.withLock {
            if (uid != SessionStore.uid || epoch != SessionStore.epoch || snapshot !== confirmed) return
            withContext(Dispatchers.IO) { OfflineCache.saveLikedIds(uid, snapshot) }
        }
    }

    

    private val pendingLike = java.util.concurrent.ConcurrentHashMap<Long, Long>()

    

    fun refreshLikes() {
        val uid = SessionStore.uid
        if (uid <= 0L) { clearLikes(); return }
        val epoch = SessionStore.epoch
        if (likedOwnerUid == uid && refreshEpoch == epoch && refreshJob?.isActive == true) return
        refreshJob?.cancel()
        refreshEpoch = epoch
        refreshJob = scope.launch {
            // 切号第一帧就把旧账号集合踢掉，避免新账号短暂看到旧红心
            if (likedOwnerUid != uid) {
                confirmed = emptySet()
                likedIds = emptySet()
                likedOwnerUid = uid
                pendingLike.entries.removeAll { it.value != uid }
            }
            if (likedIds.isEmpty()) {
                // 红心 id 独立快照优先（likeList 成功时落盘，全歌单红心标识断网可用）；
                // 旧版依赖「我喜欢列表快照」的 id 作兜底；两者都按 uid 分区
                val cached = withContext(Dispatchers.IO) {
                    runCatching { OfflineCache.loadLikedIds(uid) }
                        .getOrNull()
                        ?: runCatching { OfflineCache.loadLiked(uid) }
                            .getOrNull()?.map { it.id }?.toSet()?.takeIf { it.isNotEmpty() }
                }
                if (SessionStore.uid != uid || SessionStore.epoch != epoch || likedOwnerUid != uid) return@launch
                if (likedIds.isEmpty() && pendingLike.isEmpty()) cached?.let {
                    confirmed = it
                    likedIds = it
                }
            }
            changedDuringRefresh.clear()
            val fresh = SongRepository.likedSongIds(uid) ?: return@launch   // null = 失败，保留旧集合/快照
            if (SessionStore.uid != uid || SessionStore.epoch != epoch || likedOwnerUid != uid) return@launch
            // 读取期间完成的写入已经离开 pendingLike，仍优先采用其确认结果。
            val updated = mergeLikes(fresh, changedDuringRefresh, confirmed)
            if (confirmed != updated) PageCache.invalidateLiked()
            confirmed = updated
            likedIds = mergeLikes(fresh, changedDuringRefresh + pendingLike.keys, likedIds)
            OfflineCache.checkRecentLikes(uid, confirmed, changedDuringRefresh + pendingLike.keys)
            persist(uid, epoch)
        }
    }

     
    fun clearLikes() {
        refreshJob?.cancel()
        confirmed = emptySet()
        likedOwnerUid = -1L
        likedIds = emptySet()
        pendingLike.clear()
        PageCache.invalidateLiked()
    }

    

    fun toggleLike(song: Song, cloudUserId: Long = 0L, onResult: ((Boolean) -> Unit)? = null) {
        val uid = SessionStore.uid
        if (!SessionStore.loggedIn || uid <= 0L) { notifyUser("请先登录当前音源"); onResult?.invoke(false); return }
        // 集合尚未绑定账号时先绑定，防止把新账号的点击写进旧集合
        if (likedOwnerUid != uid) {
            likedOwnerUid = uid
            confirmed = emptySet()
            likedIds = emptySet()
            pendingLike.entries.removeAll { it.value != uid }
        }
        

        if (pendingLike.containsKey(song.id)) { notifyUser("正在同步收藏"); return }
        val epoch = SessionStore.epoch
        val target = song.id !in likedIds
        likedIds = if (target) likedIds + song.id else likedIds - song.id
        pendingLike[song.id] = uid
        PageCache.invalidateLiked() // 我喜欢页缓存失效（下次进入重新拉取）
        scope.launch {
            // 协程真正执行前账号可能已切换：不要在此时把旧点击写进新账号
            if (SessionStore.uid != uid || SessionStore.epoch != epoch) {
                pendingLike.remove(song.id, uid)
                return@launch
            }
            val ok = if (cloudUserId > 0L) {
                MusicGateway.likeCloudSong(song.id, target, cloudUserId).ok
            } else {
                SongRepository.setLiked(song.id, target)
            }
            // 账号已切换：结果/回滚都不得落到新账号的集合上
            if (SessionStore.uid != uid || SessionStore.epoch != epoch) {
                pendingLike.remove(song.id, uid)
                return@launch
            }
            if (ok) {
                confirmed = if (target) confirmed + song.id else confirmed - song.id
                if (refreshJob?.isActive == true) changedDuringRefresh.add(song.id)
                OfflineCache.recordLike(uid, song.id, target)
            } else {
                notifyUser("收藏同步失败")
                likedIds = if (song.id in confirmed) likedIds + song.id else likedIds - song.id
            }
            pendingLike.remove(song.id, uid)
            PageCache.invalidateLiked()
            if (ok) persist(uid, epoch)
            if (SessionStore.uid != uid || SessionStore.epoch != epoch) return@launch
            onResult?.invoke(ok)
        }
    }

    fun isLiked(id: Long) = id in likedIds

}
