package com.netmusiclite.ui.screens.detail

import com.netmusiclite.ui.components.rememberMusicListState
import com.netmusiclite.ui.components.rememberListValue
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import com.netmusiclite.ui.components.WatchLoading
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.netmusiclite.ui.components.CoverArtwork
import coil.request.ImageRequest
import com.netmusiclite.data.DownloadStore
import com.netmusiclite.data.AppearancePrefs
import com.netmusiclite.data.MusicGateway
import com.netmusiclite.data.PageCache
import com.netmusiclite.ui.components.WatchRefreshBox
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.Song
import com.netmusiclite.data.SongQuery
import com.netmusiclite.ui.components.CircularSideProgress
import com.netmusiclite.ui.components.CenterHint
import com.netmusiclite.ui.components.DownloadStartNotice
import com.netmusiclite.ui.components.ListFilterCard
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.components.SelectionDownloadCircles
import com.netmusiclite.ui.components.SongRow
import com.netmusiclite.ui.components.rememberAliasAwareSongs
import com.netmusiclite.ui.components.rotaryList
import com.netmusiclite.ui.components.estimateProgress
import com.netmusiclite.ui.components.formatCount
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.m3e.M3eCollectionSongs
import com.netmusiclite.ui.nav.NavMotionKind
import com.netmusiclite.ui.nav.NavMotionSpec
import com.netmusiclite.ui.nav.navigateWithMotion
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.screenBg
import com.netmusiclite.ui.theme.SurfaceStrong
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SharpCoverHeader(
    coverUrl: String?,
    title: String,
    subtitle: String? = null,
     
    footer: (@Composable () -> Unit)? = null,
) {
    val ctx = LocalContext.current
    // 有壁纸、或「封面模糊外观」下（外围页整页底 = 模糊封面）→ 渐隐到透明；
    
    val fadeOut = com.netmusiclite.data.BackgroundStore.ready ||
        com.netmusiclite.data.AppearancePrefs.coverBlurOuter
    Box(Modifier.fillMaxWidth().height(176.dp)) {
        // 图像层：启用背景图时用 DstIn 沿高度擦除 alpha = 真渐隐
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    if (fadeOut) {
                        drawRect(
                            Brush.verticalGradient(
                                0f to Color.Black,
                                0.45f to Color.Black.copy(alpha = 0.8f),
                                
                                1f to Color.Transparent,
                            ),
                            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                        )
                    }
                }
        ) {
            if (coverUrl == null && AppearancePrefs.isM3e) {
                Box(Modifier.fillMaxSize().background(Color(0xFF1C1C2A)))
            } else {
                CoverArtwork(
                    model = coverUrl?.let { ImageRequest.Builder(ctx).data(it).size(520).build() },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        if (!fadeOut) {
            

            val fadeEnd = com.netmusiclite.ui.components.SongAmbient.color
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.42f to Color.Black.copy(alpha = 0.30f),
                        0.78f to fadeEnd,
                        1f to fadeEnd,
                    )
                )
            )
        }
        Column(
            Modifier.align(Alignment.BottomCenter).padding(horizontal = 22.dp).padding(bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary,
                textAlign = TextAlign.Center, maxLines = 2)
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, fontSize = 9.sp, color = TextSecondary, maxLines = 1, textAlign = TextAlign.Center)
            }
            if (footer != null) footer()
        }
    }
}

@Composable
private fun SubPill(subscribed: Boolean?, label: String, onClick: () -> Unit) {
    if (subscribed == null) return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            // 与 RoundIconAction 同高（22dp）：头部按钮行视觉重量一致，Y 轴中心对齐
            .height(22.dp)
            .clip(RoundedCornerShape(50))
            .background(SurfaceStrong)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
    ) {
        Icon(
            if (subscribed) AppIcons.HeartFill else AppIcons.Heart, null,
            tint = Accent, modifier = Modifier.size(11.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(if (subscribed) "已收藏" else label, fontSize = 9.sp, color = TextPrimary)
    }
}

@Composable
private fun RoundIconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(28.6.dp)
            .clip(CircleShape)
            .background(SurfaceStrong)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = Accent, modifier = Modifier.size(15.6.dp))
    }
}

 
@Composable
fun AlbumScreen(nav: NavHostController, albumId: Long) {
    val cached = remember(albumId) { PageCache.cachedAlbumDetail(albumId) }
    var name by remember { mutableStateOf(cached?.name.orEmpty()) }
    var cover by remember { mutableStateOf(cached?.coverUrl) }
    var songs by remember { mutableStateOf(cached?.songs.orEmpty()) }
    var subscribed by remember { mutableStateOf(MusicGateway.albumSubOverride(albumId) ?: cached?.subscribed ?: false) }
    var subscribeBusy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }
    

    var filter by rememberListValue("filter", "")
    val visible = rememberAliasAwareSongs(songs, filter)
    val selected = remember { mutableStateMapOf<Long, Song>() }
    val selectMode = selected.isNotEmpty()
    val listState = rememberMusicListState()
    val scope = rememberCoroutineScope()

    suspend fun loadAlbum(forceRefresh: Boolean) {
        if (forceRefresh) PageCache.invalidateAlbumDetail(albumId)
        val r = PageCache.albumDetail(albumId)
        if (r == null) {
            failed = songs.isEmpty()
            if (forceRefresh) toast = "刷新失败，请稍后重试"
        } else {
            failed = false
            name = r.name; cover = r.coverUrl; songs = r.songs
            

            subscribed = MusicGateway.albumSubOverride(albumId) ?: r.subscribed
            if (!subscribed) {
                val exact = MusicGateway.isAlbumSubscribed(albumId)
                
                //   否则旧读回会把刚写的状态覆盖回去（竞态）。
                if (exact != null && MusicGateway.albumSubOverride(albumId) == null) subscribed = exact
            }
        }
    }
    LaunchedEffect(albumId) { loadAlbum(false) }
    LaunchedEffect(toast) { if (toast != null) { delay(3500); toast = null } }

    fun toggleSubscribe() {
        

        if (subscribeBusy) return
        subscribeBusy = true
        scope.launch {
            try {
                val target = !subscribed
                toast = if (target) "收藏中…" else "取消中…"
                val okv = MusicGateway.subAlbum(albumId, target)
                if (okv) {
                    subscribed = target
                    
                    MusicGateway.noteAlbumSub(albumId, target)
                    PageCache.invalidateAlbumSublist()
                    PageCache.invalidateAlbumDetail(albumId)
                }
                toast = when {
                    okv && target -> "已收藏专辑，到「收藏的专辑」查看"
                    okv -> "已取消收藏"
                    target -> "收藏失败"
                    else -> "取消失败"
                }
            } finally {
                subscribeBusy = false
            }
        }
    }

    fun downloadSelected() {
        val list = selected.values.filter { it.id > 0 && DownloadStore.states[it.id] != 2 }
        if (list.isEmpty()) { toast = "所选歌曲均已下载"; selected.clear(); return }
        
        DownloadStartNotice.show(list.size, null)
        DownloadStore.enqueue(list) { okN, failN, reasons ->
            toast = when {
                failN == 0 -> "已下载 $okN 首，到本地音乐查看"
                okN == 0 -> "下载失败：$reasons"
                else -> "成功 $okN 首；失败 $failN 首（$reasons）"
            }
            selected.clear()
        }
    }

    WatchRefreshBox(enabled = !selectMode && !subscribeBusy && (name.isNotEmpty() || failed),
        onRefresh = { loadAlbum(true) },
    ) {
        if (AppearancePrefs.isM3e) {
            M3eCollectionSongs(
                title = name.ifEmpty { "专辑" }, cover = cover, songs = songs, state = listState,
                loading = name.isEmpty() && !failed,
                emptyMessage = if (failed) "专辑加载失败" else "暂无歌曲",
                status = toast, subscribed = if (name.isEmpty()) null else subscribed,
                onSubscribe = { toggleSubscribe() }, selected = selected.keys.toSet(),
                onToggleSelection = { song -> if (selected.containsKey(song.id)) selected.remove(song.id) else selected[song.id] = song },
                onClearSelection = { selected.clear() }, onDownload = { downloadSelected() },
                
                onSelectAll = { songs.forEach { selected[it.id] = it } },
                onPlay = { queue, index ->
                    PlayerEngine.playQueue(queue, index, roomSongs = songs)
                    nav.navigateWithMotion(Routes.PLAYER, NavMotionSpec(NavMotionKind.Pill))
                },
            )
            return@WatchRefreshBox
        }

        if (name.isEmpty() && songs.isEmpty() && !failed) {
            WatchLoading(Modifier.fillMaxSize())
            return@WatchRefreshBox
        }
        Box(Modifier.fillMaxSize().background(screenBg()).rotaryList(listState)) {
            LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 90.dp)) {
                item(key = "header") {
                    SharpCoverHeader(cover, name.ifEmpty { "专辑" }, detailCountLabel(songs.size, visible.size, filter),
                        footer = if (name.isEmpty()) null else ({ SubPill(subscribed, "收藏专辑") { toggleSubscribe() } }),
                    )
                }
                item(key = "filter") {
                    ListFilterCard(query = filter, onQuery = { filter = it }, modifier = Modifier.padding(horizontal = 10.dp))
                }
                if (filter.isNotEmpty() && visible.isEmpty()) {
                    item(key = "no_match") {
                        CenterHint(
                            "没有匹配「${filter.take(8)}」的歌\n外文歌可直接输中文译名（如「向夜晚奔去」）",
                            Modifier.fillMaxWidth().height(160.dp),
                        )
                    }
                }
                itemsIndexed(visible, key = { _, s -> s.id }, contentType = { _, _ -> "song" }) { i, song ->
                    SongRow(
                        song = song,
                        isCurrent = PlayerEngine.current?.id == song.id,
                        aliasHint = SongQuery.matchedAlias(song, filter),
                        selected = selected.containsKey(song.id),
                        selectMode = selectMode,
                        onClick = {
                            if (selectMode) {
                                if (selected.containsKey(song.id)) selected.remove(song.id) else selected[song.id] = song
                            } else {
                            // 筛选态下播放**筛出来的这一段**（与每日推荐/我喜欢的页一致：visible, i）
                            PlayerEngine.playQueue(visible, i, roomSongs = songs)
                            nav.navigateWithMotion(Routes.PLAYER, NavMotionSpec(NavMotionKind.Pill)) // 点歌即播并进入播放页
                        }
                        },
                        onLongClick = {
                            if (selected.containsKey(song.id)) selected.remove(song.id) else selected[song.id] = song
                        },
                    )
                }
            }
            if (selectMode) {
                SelectionDownloadCircles(
                    count = selected.size,
                    onDownload = { downloadSelected() },
                    onCancel = { selected.clear() },
                    
                    selectAll = { visible.forEach { selected[it.id] = it } },
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
            // 返回 = 全局左缘滑动
            val pageProgress by remember(songs.size, visible.size) {
                derivedStateOf { estimateProgress(listState, (visible.size + 2).coerceAtLeast(2)).coerceIn(0.15f, 1f) }
            }
            CircularSideProgress(progress = { pageProgress }, modifier = Modifier.fillMaxSize())
            if (name.isEmpty() && !failed) WatchLoading(Modifier.fillMaxSize())
            if (failed) {
                Box(Modifier.align(Alignment.Center)) {
                    Text(
                        com.netmusiclite.data.ReasonCode.append("专辑加载失败", com.netmusiclite.data.ReasonCode.UNKNOWN),
                        fontSize = 12.sp, color = TextSecondary)
                }
            }
            if (toast != null) {
                Box(Modifier.align(Alignment.Center)) {
                    val shown = com.netmusiclite.data.ReasonCode.decorate(toast) ?: toast!!
                    Text(shown, fontSize = 11.sp, color = Color.White,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xCC2B2B33))
                            .padding(horizontal = 16.dp, vertical = 7.dp))
                }
            }
        }
    }
}

private fun detailCountLabel(total: Int, shown: Int, filter: String): String =
    if (filter.isEmpty()) "$total 首" else "匹配 $shown / $total 首"

 
@Composable
fun PlaylistDetailScreen(nav: NavHostController, playlistId: Long) {
    val cached = remember(playlistId) { PageCache.cachedPlaylistDetail(playlistId) }
    var info by remember { mutableStateOf(cached?.first) }
    var songs by remember { mutableStateOf(cached?.second.orEmpty()) }
    var failed by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }
    var subscribeBusy by remember { mutableStateOf(false) }
    
    var filter by rememberListValue("filter", "")
    val visible = rememberAliasAwareSongs(songs, filter)
    val selected = remember { mutableStateMapOf<Long, Song>() }
    val selectMode = selected.isNotEmpty()
    val listState = rememberMusicListState()
    val scope = rememberCoroutineScope()

    suspend fun loadPlaylist(forceRefresh: Boolean) {
        if (forceRefresh) PageCache.invalidatePlaylistDetail(playlistId)
        val r = PageCache.playlistDetail(playlistId)
        if (r == null) {
            failed = songs.isEmpty()
            if (forceRefresh) toast = "刷新失败，请稍后重试"
        } else {
            failed = false
            

            info = (MusicGateway.playlistSubOverride(playlistId)?.let { r.first.copy(subscribed = it) }) ?: r.first
            songs = r.second
        }
    }
    LaunchedEffect(playlistId) { loadPlaylist(false) }
    LaunchedEffect(toast) { if (toast != null) { delay(3500); toast = null } }

    

    fun sourceOfInfo(): com.netmusiclite.data.DownloadSource? = info?.let {
        if (it.specialType == 5) com.netmusiclite.data.DownloadSource.LIKED
        else com.netmusiclite.data.DownloadSource(it.id, it.name)
    }

    fun downloadSelected() {
        val list = selected.values.filter { it.id > 0 && DownloadStore.states[it.id] != 2 }
        if (list.isEmpty()) { toast = "所选歌曲均已下载"; selected.clear(); return }
        
        DownloadStartNotice.show(list.size, info?.name)
        // 来源歌单记进下载索引：本地音乐「歌单」视图按它做一级分组
        DownloadStore.enqueue(list, source = sourceOfInfo()) { okN, failN, reasons ->
            toast = when {
                failN == 0 -> "已下载 $okN 首，到本地音乐查看"
                okN == 0 -> "下载失败：$reasons"
                else -> "成功 $okN 首；失败 $failN 首（$reasons）"
            }
            selected.clear()
        }
    }

    

    fun downloadAll() {
        val list = songs.filter { it.id > 0 && DownloadStore.states[it.id] != 2 && DownloadStore.states[it.id] != 1 }
        if (list.isEmpty()) { toast = "歌单歌曲均已下载"; return }
        DownloadStartNotice.show(list.size, info?.name)
        DownloadStore.enqueue(list, source = sourceOfInfo()) { okN, failN, reasons ->
            toast = when {
                failN == 0 -> "已下载 $okN 首，到本地音乐查看"
                okN == 0 -> "下载失败：$reasons"
                else -> "成功 $okN 首；失败 $failN 首（$reasons）"
            }
        }
    }

     
    fun removeSelected() {
        val pid = info?.id ?: return
        val ids = selected.keys.filter { it > 0 }
        if (ids.isEmpty()) { selected.clear(); return }
        scope.launch {
            toast = "移除中…"
            

            val outcome = MusicGateway.removeFromPlaylist(pid, ids)
            if (outcome != MusicGateway.PlaylistEditOutcome.FAILED) {
                songs = songs.filterNot { it.id in ids }
                PageCache.invalidatePlaylistDetail(pid)
                toast = "已移出歌单 ${ids.size} 首"
            } else toast = "移除失败（只能移除自己创建的歌单）"
            selected.clear()
        }
    }

     
    fun toggleSubscribe() {
        val cur = info ?: return
        
        if (subscribeBusy) return
        subscribeBusy = true
        scope.launch {
            try {
                val target = !cur.subscribed
                toast = if (target) "收藏中…" else "取消中…"
                val okv = MusicGateway.subPlaylist(cur.id, target)
                if (okv) {
                    info = cur.copy(subscribed = target)
                    
                    MusicGateway.notePlaylistSub(cur.id, target)
                    PageCache.invalidatePlaylists()
                    PageCache.invalidatePlaylistDetail(cur.id)
                }
                toast = when {
                    okv && target -> "已收藏歌单"
                    okv -> "已取消收藏"
                    target -> "收藏失败"
                    else -> "取消失败"
                }
            } finally {
                subscribeBusy = false
            }
        }
    }

    WatchRefreshBox(enabled = !selectMode && !subscribeBusy && (info != null || failed),
        onRefresh = { loadPlaylist(true) },
    ) {
        if (AppearancePrefs.isM3e) {
            val playlist = info
            M3eCollectionSongs(
                title = playlist?.name ?: "歌单", cover = playlist?.coverUrl, songs = songs, state = listState,
                loading = playlist == null && !failed,
                emptyMessage = if (failed) "歌单加载失败" else "暂无歌曲",
                status = toast,
                subscribed = if (playlist == null || playlist.isMine || playlist.specialType == 5) null else playlist.subscribed,
                onSubscribe = { toggleSubscribe() }, selected = selected.keys.toSet(),
                onToggleSelection = { song -> if (selected.containsKey(song.id)) selected.remove(song.id) else selected[song.id] = song },
                onClearSelection = { selected.clear() }, onDownload = { downloadSelected() },
                
                onSelectAll = { songs.forEach { selected[it.id] = it } },
                
                onDownloadAll = { downloadAll() },
                onRemove = if (playlist?.isMine == true && playlist.specialType != 5) ({ removeSelected() }) else null,
                onPlay = { queue, index ->
                    PlayerEngine.playQueue(queue, index, roomSongs = songs)
                    nav.currentBackStackEntry?.savedStateHandle?.apply {
                        set("list_restore_index", com.netmusiclite.ui.m3e.listFirstIndex(listState))
                        set("list_restore_offset", com.netmusiclite.ui.m3e.listFirstOffset(listState))
                    }
                    nav.navigateWithMotion(Routes.PLAYER, NavMotionSpec(NavMotionKind.Pill))
                },
            )
            return@WatchRefreshBox
        }

        Box(Modifier.fillMaxSize().background(screenBg()).rotaryList(listState)) {
            // 恢复进度等待期不渲染列表：避免先按顶部布局再跳转的闪现
            if (info != null || failed) {
            LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 90.dp)) {
                item(key = "header") {

                    val pl = info
                    SharpCoverHeader(
                        pl?.coverUrl, pl?.name ?: "歌单",
                        detailCountLabel(songs.size, visible.size, filter) + " · 播放 ${formatCount(pl?.playCount ?: 0)}",
                        
                        //   与收藏胶囊同排、同一视觉重量（22dp 圆形 vs 胶囊），只在数据就绪后出现；
                        //   自己的歌单 / 「我喜欢的音乐」不显示收藏胶囊，但**保留下载钮**（一键下载对它们同样有用）。
                        footer = if (pl == null) null else ({
                            
                            //   两个控件原先各自带 top=5dp，且高度一个是 22dp、一个由文字撑到 ~21dp，
                            //   叠在一起既不同高也不同基线。现在统一：上边距只加在 Row 上，
                            //   行内垂直居中，两个控件都固定 22dp 高，圆心/胶囊中心落在同一水平线。
                            Row(
                                modifier = Modifier.padding(top = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (!pl.isMine && pl.specialType != 5) {
                                    SubPill(pl.subscribed, "收藏歌单") { toggleSubscribe() }
                                }
                                RoundIconAction(AppIcons.Download, "下载全部歌曲") { downloadAll() }
                            }
                        }),
                    )
                }
                item(key = "filter") {
                    ListFilterCard(query = filter, onQuery = { filter = it }, modifier = Modifier.padding(horizontal = 10.dp))
                }
                if (filter.isNotEmpty() && visible.isEmpty()) {
                    item(key = "no_match") {
                        CenterHint(
                            "没有匹配「${filter.take(8)}」的歌\n外文歌可直接输中文译名（如「向夜晚奔去」）",
                            Modifier.fillMaxWidth().height(160.dp),
                        )
                    }
                }
                itemsIndexed(visible, key = { _, s -> s.id }, contentType = { _, _ -> "song" }) { i, song ->
                    SongRow(
                        song = song,
                        isCurrent = PlayerEngine.current?.id == song.id,
                        aliasHint = SongQuery.matchedAlias(song, filter),
                        cardEdge = true,
                        selected = selected.containsKey(song.id),
                        selectMode = selectMode,
                        onClick = {
                            if (selectMode) {
                                if (selected.containsKey(song.id)) selected.remove(song.id) else selected[song.id] = song
                            } else {
                            // 筛选态下播放筛出来的这一段（与每日推荐/我喜欢的页一致）
                            PlayerEngine.playQueue(visible, i, roomSongs = songs)
                            // 进播放页前保存列表视口进度，返回时复用（savedStateHandle）
                            nav.navigateWithMotion(Routes.PLAYER, NavMotionSpec(NavMotionKind.Pill)) // 点歌即播并进入播放页
                        }
                        },
                        onLongClick = {
                            if (selected.containsKey(song.id)) selected.remove(song.id) else selected[song.id] = song
                        },
                    )
                }
            }
            }
            if (selectMode) {
                SelectionDownloadCircles(
                    count = selected.size,
                    onDownload = { downloadSelected() },
                    onCancel = { selected.clear() },
                    
                    selectAll = { visible.forEach { selected[it.id] = it } },
                    // 移出歌单只对自己创建的歌单开放（「我喜欢的音乐」走播放页红心，不在这删）
                    onRemove = if (info?.isMine == true && info?.specialType != 5) ({ removeSelected() }) else null,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
            // 返回 = 全局左缘滑动
            val pageProgress by remember(songs.size, visible.size) {
                derivedStateOf { estimateProgress(listState, (visible.size + 2).coerceAtLeast(2)).coerceIn(0.15f, 1f) }
            }
            CircularSideProgress(progress = { pageProgress }, modifier = Modifier.fillMaxSize())
            if (info == null && !failed) WatchLoading(Modifier.fillMaxSize())
            if (failed) {
                Box(Modifier.align(Alignment.Center)) {
                    Text(
                        com.netmusiclite.data.ReasonCode.append("歌单加载失败", com.netmusiclite.data.ReasonCode.PLAYLIST),
                        fontSize = 12.sp, color = TextSecondary)
                }
            }
            if (toast != null) {
                Box(Modifier.align(Alignment.Center)) {
                    val shown = com.netmusiclite.data.ReasonCode.decorate(toast) ?: toast!!
                    Text(shown, fontSize = 11.sp, color = Color.White,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xCC2B2B33))
                            .padding(horizontal = 16.dp, vertical = 7.dp))
                }
            }
        }
    }
}

 
