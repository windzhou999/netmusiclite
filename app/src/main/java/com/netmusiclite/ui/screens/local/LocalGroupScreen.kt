package com.netmusiclite.ui.screens.local

import com.netmusiclite.ui.components.rememberMusicListState
import com.netmusiclite.ui.components.rememberListValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.netmusiclite.ui.nav.LocalClassicIsPreviewLayer
import com.netmusiclite.ui.components.WatchLoading

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.netmusiclite.data.DownloadStore
import com.netmusiclite.data.LocalMusic
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.Song
import com.netmusiclite.data.SongQuery
import com.netmusiclite.ui.components.CenterHint
import com.netmusiclite.ui.components.ListFilterCard
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.components.StackedCardList
import com.netmusiclite.ui.components.StackedIconCard
import com.netmusiclite.ui.components.StackedSongCard
import com.netmusiclite.ui.components.rememberAliasAwareSongs
import com.netmusiclite.ui.nav.NavMotionKind
import com.netmusiclite.ui.nav.NavMotionSpec
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.nav.navigateWithMotion
import com.netmusiclite.ui.components.songCoverModel
import com.netmusiclite.ui.m3e.rememberPlaybackColors

@Composable
fun LocalGroupScreen(nav: NavHostController, groupKey: String) {
    val ctx = LocalContext.current
    val snapshot = viewModel<LocalSongsSnapshot>()
    val preview = LocalClassicIsPreviewLayer.current
    var songs by remember { mutableStateOf(snapshot.songs.orEmpty()) }
    var loading by remember { mutableStateOf(snapshot.songs == null) }
    if (!preview && !loading) androidx.compose.runtime.SideEffect { snapshot.songs = songs }
    val listState = rememberMusicListState()

    // 下载状态 / 来源变化都要重算分组（下载完成后二级页立刻补齐新歌）
    val srcVer = DownloadStore.sourceVersion
    val dlTick by remember {
        derivedStateOf { DownloadStore.states.values.sumOf { it } + DownloadStore.states.size }
    }

    LaunchedEffect(dlTick) {
        if (preview) return@LaunchedEffect
        songs = LocalMusic.scan(ctx)
        loading = false
    }

    val group = remember(songs, srcVer, dlTick, groupKey) {
        groupLocalSongs(songs).firstOrNull { it.key == groupKey }
    }
    val groupSongs = group?.songs.orEmpty()
    
    //   否则从播放页/其它二级页返回后列表内容突变，滚动位置记忆也跟着错位。
    var filter by rememberListValue("filter", "")
    val visible = rememberAliasAwareSongs(groupSongs, filter)
    // 有筛选时「播放全部」只播筛出来的这一段（与歌单详情页同一口径）
    val playList = if (filter.isEmpty()) groupSongs else visible

    fun play(queue: List<Song>, index: Int) {
        if (queue.isEmpty()) return
        PlayerEngine.playQueue(queue, index)
        nav.navigateWithMotion(Routes.PLAYER, NavMotionSpec(NavMotionKind.Pill))
    }

    Box(Modifier.fillMaxSize()) {
        StackedCardList(
            state = listState,
            title = group?.name ?: "歌单",
            progressTotal = visible.size + 2,
            cardHeight = 56.dp,
            horizontalInsetPx = 10,
        ) {
            if (group != null && groupSongs.isNotEmpty()) {
                // 组头：播放全部（整组入队，点歌则从该首播起）
                item(key = "grp_head") {
                    StackedIconCard(
                        title = "播放全部",
                        subtitle = "${playList.size} 首 · ${groupDurationText(playList)} · ${group.kind.label}",
                        icon = AppIcons.Play,
                        containerColor = rememberPlaybackColors(songCoverModel(groupSongs.firstOrNull())).primary,
                        navMotionKind = NavMotionKind.Pill,
                        onClick = { play(playList, 0) },
                    )
                }
                item(key = "grp_filter") { ListFilterCard(query = filter, onQuery = { filter = it }) }
            }
            when {
                loading -> item(key = "grp_loading") {
                    WatchLoading(Modifier.fillMaxWidth().height(200.dp))
                }
                group == null || groupSongs.isEmpty() -> item(key = "grp_empty") {
                    CenterHint(
                        "这个歌单暂时没有歌曲\n可能已删除，或本地音乐正在重新扫描",
                        Modifier.fillMaxWidth().height(200.dp),
                    )
                }
                visible.isEmpty() -> item(key = "grp_no_match") {
                    CenterHint("没有匹配的歌曲", Modifier.fillMaxWidth().height(180.dp))
                }
                else -> itemsIndexed(visible, key = { _, s -> s.id }, contentType = { _, _ -> "song" }) { i, song ->
                    StackedSongCard(
                        song = song,
                        isCurrent = PlayerEngine.current?.id == song.id,
                        aliasHint = SongQuery.matchedAlias(song, filter),
                        onClick = { play(visible, i) },
                    )
                }
            }
        }
    }
}
