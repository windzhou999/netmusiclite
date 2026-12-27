package com.netmusiclite.ui.screens.ipod

import com.netmusiclite.data.HistoryStore
import com.netmusiclite.data.PageCache
import com.netmusiclite.data.SessionStore
import com.netmusiclite.data.Song
import com.netmusiclite.ui.components.songCoverModel
import com.netmusiclite.ui.nav.Routes

enum class IpodSource(val label: String) {
    DAILY("每日推荐"),
    RECORD("听歌排行"),
    PLAYLISTS("我的歌单"),
    LIKED("我喜欢"),

    

    HISTORY("最近播放"),
}

object IpodRoutes {
    const val ARG = "source"
    const val PATTERN = "ipod/{source}"
    fun of(source: IpodSource) = "ipod/${source.name}"
    fun parse(raw: String?): IpodSource =
        IpodSource.entries.firstOrNull { it.name == raw } ?: IpodSource.DAILY
}

 
fun ipodSourceForHomeRoute(route: String?): IpodSource? = when (route) {
    Routes.DAILY_RECOMMEND -> IpodSource.DAILY
    Routes.RECORD -> IpodSource.RECORD
    Routes.MY_PLAYLISTS -> IpodSource.PLAYLISTS
    Routes.LIKED_SONGS -> IpodSource.LIKED
    Routes.PLAY_HISTORY -> IpodSource.HISTORY
    else -> null
}

data class IpodPick(
    val key: String,
    val song: Song?,
    val title: String,
    val subtitle: String,
    val cover: Any?,
    val playlistId: Long = 0L,
)

 
data class IpodPickPage(
    val picks: List<IpodPick>,
    val songs: List<Song>,
)

suspend fun loadIpodPickPage(source: IpodSource): IpodPickPage {
    if (source == IpodSource.PLAYLISTS) {
        val picks = PageCache.userPlaylists(SessionStore.uid).map { pl ->
            IpodPick(
                key = "pl:${pl.id}",
                song = null,
                title = pl.name,
                subtitle = "${pl.trackCount} 首歌曲",
                cover = pl.coverUrl,
                playlistId = pl.id,
            )
        }
        return IpodPickPage(picks, emptyList())
    }
    val songs = runCatching {
        when (source) {
            IpodSource.DAILY -> PageCache.dailyRecommend()
            IpodSource.LIKED -> PageCache.likedSongs(SessionStore.uid)
            IpodSource.RECORD -> {
                // 本周榜优先（更贴「最近在听」），空榜再回退全部时间
                val week = PageCache.userRecord(SessionStore.uid, 1)
                if (week.isNotEmpty()) week.map { it.song }
                else PageCache.userRecord(SessionStore.uid, 0).map { it.song }
            }
            
            //   在 Default 线程读取 Compose 快照列表并复制一份，避免持有可继续变化的列表引用。
            IpodSource.HISTORY -> HistoryStore.recent.toList()
            IpodSource.PLAYLISTS -> emptyList()
        }
    }.getOrDefault(emptyList())
    return IpodPickPage(songs.map(::pickOf), songs)
}

 
internal fun pickOf(song: Song): IpodPick = IpodPick(
    key = "s:${song.id}",
    song = song,
    title = song.title.ifBlank { "未知歌曲" },
    subtitle = listOf(song.artist.ifBlank { "未知歌手" }, song.album)
        .filter { it.isNotBlank() }
        .joinToString(" · "),
    cover = songCoverModel(song),
)

 
suspend fun IpodPick.resolvedSongs(): List<Song> {
    song?.let { return listOf(it) }
    if (playlistId == 0L) return emptyList()
    return runCatching { PageCache.playlistDetail(playlistId)?.second ?: emptyList() }
        .getOrDefault(emptyList())
}

fun playIpodShuffled(songs: List<Song>, start: Song) {
    val queue = ipodShuffleQueue(songs, start)
    if (queue.isEmpty()) return
    com.netmusiclite.data.PlayerEngine.playQueue(
        queue,
        0,
        mode = com.netmusiclite.data.PlayMode.SHUFFLE,
        roomSongs = songs,
    )
}

 
internal fun ipodShuffleQueue(songs: List<Song>, start: Song): List<Song> {
    if (songs.isEmpty()) return emptyList()
    val head = songs.firstOrNull { it.id == start.id } ?: start
    return listOf(head) + songs.filter { it.id != head.id }.shuffled()
}

 
private const val IPOD_PREWARM_NEAR = 2

 
private const val IPOD_PREWARM_FAR = 4

internal fun prewarmIpodCovers(
    context: android.content.Context,
    picks: List<IpodPick>,
    centerIndex: Int,
    requestSizePx: Int,
) {
    if (picks.isEmpty() || requestSizePx <= 0) return
    val loader = coil.Coil.imageLoader(context)
    for (distance in IPOD_PREWARM_NEAR..IPOD_PREWARM_FAR) {
        for (sign in intArrayOf(-1, 1)) {
            val pick = picks.getOrNull(centerIndex + sign * distance) ?: continue
            // 与 CoverImage 的网络分支同一条件：只有非空、非 local:// 的 String 才走 Coil
            val url = pick.cover as? String ?: continue
            if (url.isEmpty() || url.startsWith("local://")) continue
            runCatching {
                loader.enqueue(
                    coil.request.ImageRequest.Builder(context)
                        .data(url)
                        .size(requestSizePx)
                        .allowHardware(true)
                        .build(),
                )
            }
        }
    }
}
