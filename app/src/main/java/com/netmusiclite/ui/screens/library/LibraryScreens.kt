package com.netmusiclite.ui.screens.library

import androidx.lifecycle.viewmodel.compose.viewModel
import com.netmusiclite.ui.components.rememberMusicListState
import com.netmusiclite.ui.components.rememberListValue
import com.netmusiclite.ui.nav.LocalClassicIsPreviewLayer
import com.netmusiclite.ui.components.WatchLoading

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextAlign
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.netmusiclite.ui.components.CoverArtwork
import coil.request.ImageRequest
import com.netmusiclite.data.AlbumItem
import com.netmusiclite.data.DailyDate
import com.netmusiclite.data.DailyHistory
import com.netmusiclite.data.AppearancePrefs
import com.netmusiclite.data.DownloadSource
import com.netmusiclite.data.DownloadStore
import com.netmusiclite.data.MusicGateway
import com.netmusiclite.data.PageCache
import com.netmusiclite.ui.components.WatchRefreshBox
import com.netmusiclite.data.PlayMode
import com.netmusiclite.data.PlaylistItem
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.SessionStore
import com.netmusiclite.data.Song
import com.netmusiclite.data.SongQuery
import com.netmusiclite.ui.components.SongAmbient
import com.netmusiclite.ui.components.songCoverModel
import com.netmusiclite.ui.components.PressStretchGroup
import com.netmusiclite.ui.components.pressStretch
import com.netmusiclite.ui.components.CenterHint
import com.netmusiclite.ui.components.CoverImage
import com.netmusiclite.ui.components.FadingCover
import com.netmusiclite.ui.components.DownloadStartNotice
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.components.SelectionDownloadCircles
import com.netmusiclite.ui.components.StackedCard
import com.netmusiclite.ui.components.StackedCardList
import com.netmusiclite.ui.components.StackedSongCard
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.m3e.M3eCollectionSongs
import com.netmusiclite.ui.m3e.rememberPlaybackColors
import com.netmusiclite.ui.m3e.PlaybackColors
import com.netmusiclite.ui.m3e.M3eCollectionCard
import com.netmusiclite.ui.m3e.M3eList
import com.netmusiclite.ui.nav.NavMotionKind
import com.netmusiclite.ui.nav.NavMotionSpec
import com.netmusiclite.ui.nav.navigateWithMotion
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.AccentSoft
import com.netmusiclite.ui.theme.OnAccent
import com.netmusiclite.ui.theme.SurfaceGlass
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.TextSecondary
import com.netmusiclite.ui.theme.isLightTheme
import com.netmusiclite.ui.components.ListFilterCard
import com.netmusiclite.ui.components.rememberAliasAwareSongs
import kotlinx.coroutines.delay

 
@Composable
fun DailyRecommendScreen(nav: NavHostController) {
    var today by remember { mutableStateOf(DailyDate.today()) }
    var history by remember(SessionStore.uid) { mutableStateOf<DailyDate?>(null) }
    var showPicker by remember(SessionStore.uid) { mutableStateOf(false) }
    val activity = LocalContext.current as? androidx.activity.ComponentActivity
    androidx.compose.runtime.DisposableEffect(activity) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_START) {
                today = DailyDate.today()
                history = null
                showPicker = false
            }
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }
    androidx.compose.runtime.key(SessionStore.uid, today, history) {
        DailySongs(nav, history, today) { showPicker = true }
    }
    if (showPicker) {
        DailyHistoryPicker(today, history, onDismiss = { showPicker = false }) { date ->
            history = date
            showPicker = false
        }
    }
}

@Composable
private fun DailySongs(nav: NavHostController, history: DailyDate?, today: DailyDate, onHistory: () -> Unit) {
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var failed by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }
    val selected = remember { mutableStateMapOf<Long, Song>() }
    val selectMode = selected.isNotEmpty()

    suspend fun loadDaily(forceRefresh: Boolean) {
        val fresh = try {
            if (history == null) PageCache.dailyRecommend(forceRefresh) else DailyHistory.songs(history)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }
        if (fresh.isNotEmpty()) songs = fresh
        failed = songs.isEmpty()
        if (forceRefresh && fresh.isEmpty()) toast = "日推刷新失败"
    }
    LaunchedEffect(Unit) { loadDaily(false) }
    LaunchedEffect(toast) { if (toast != null) { delay(3500); toast = null } }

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

    val listState = remember { androidx.compose.foundation.lazy.LazyListState() }
    val cover = remember(songs) {
        songCoverModel(songs.filter { !it.coverUrl.isNullOrBlank() }.randomOrNull() ?: songs.randomOrNull())
    }
    val emptyMessage = if (history == null) "今日推荐获取失败，请检查登录态与网络" else "该日推荐暂不可用，请检查账号权限或下拉重试"
    val header: @Composable () -> Unit = {
        DailyCalendar(history ?: today, today, enabled = !selectMode, onHistory = onHistory)
    }
    WatchRefreshBox(enabled = !selectMode && (songs.isNotEmpty() || failed), onRefresh = { loadDaily(true) }) {
        FadingCover(cover, listState)
        if (AppearancePrefs.isM3e) {
            M3eCollectionSongs(
                title = "每日推荐", cover = cover, songs = songs, state = listState, header = header,
                showFilter = false,
                fallback = AppIcons.DailyRec, loading = songs.isEmpty() && !failed,
                emptyMessage = emptyMessage,
                status = toast, selected = selected.keys.toSet(),
                onToggleSelection = { song -> if (selected.containsKey(song.id)) selected.remove(song.id) else selected[song.id] = song },
                onClearSelection = { selected.clear() }, onDownload = { downloadSelected() },
                onPlay = { queue, index ->
                    PlayerEngine.playQueue(queue, index, roomSongs = songs)
                    nav.navigateWithMotion(Routes.PLAYER, NavMotionSpec(NavMotionKind.Pill))
                },
            )
            return@WatchRefreshBox
        }

        Box(Modifier.fillMaxSize()) {
            StackedCardList(
                state = listState, progressTotal = songs.size + 1, cardHeight = 56.dp,
                horizontalInsetPx = 10, rememberViewport = false, topPadding = 0.dp,
            ) {
                item(key = "daily_calendar") { header() }
                if (failed && songs.isEmpty()) {
                    item { CenterHint(emptyMessage, Modifier.fillMaxWidth().height(104.dp)) }
                } else if (songs.isEmpty()) {
                    item { WatchLoading(Modifier.fillMaxWidth().height(240.dp)) }
                } else {
                    itemsIndexed(songs, key = { _, s -> s.id }, contentType = { _, _ -> "song" }) { i, song ->
                        StackedSongCard(
                            song = song,
                            isCurrent = PlayerEngine.current?.id == song.id,
                            selectMode = selectMode,
                            selected = selected.containsKey(song.id),
                            onClick = {
                                if (selectMode) {
                                    if (selected.containsKey(song.id)) selected.remove(song.id) else selected[song.id] = song
                                } else {
                                    PlayerEngine.playQueue(songs, i, roomSongs = songs)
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
                    modifier = Modifier.align(Alignment.TopCenter),
                )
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

 
@Composable
fun LikedSongsScreen(nav: NavHostController, savedHandle: androidx.lifecycle.SavedStateHandle) {
    val uid = SessionStore.uid
    var original by remember(uid) { mutableStateOf(PageCache.cachedLikedSongs(uid).orEmpty()) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("liked_order", 0) }
    val orderKey = "reversed_$uid"
    var reversed by remember(uid) { mutableStateOf(prefs.getBoolean(orderKey, false)) }
    val toggleOrder = {
        reversed = !reversed
        prefs.edit().putBoolean(orderKey, reversed).apply()
    }
    val songs = remember(original, reversed) { if (reversed) original.reversed() else original }
    var loading by remember(uid) { mutableStateOf(original.isEmpty()) }
    var toast by remember { mutableStateOf<String?>(null) }
    val selected = remember { mutableStateMapOf<Long, Song>() }
    val selectMode = selected.isNotEmpty()
    
    // 歌曲未加载完前不渲染列表，首次布局即落在原进度，无顶部→跳转的闪现
    val savedIdx = remember { savedHandle.get<Int>("list_restore_index") }
    val restoring = savedIdx != null
    
    //   裸调用会每次重组新建实例——选中歌曲/toast/切歌等任何重组都会让列表弹回顶部
    val listState = remember {
        androidx.compose.foundation.lazy.LazyListState(
            savedIdx ?: 0,
            savedHandle.get<Int>("list_restore_offset") ?: 0,
        )
    }

    LaunchedEffect(uid) {
        original = PageCache.likedSongs(uid)
        loading = false
    }
    LaunchedEffect(toast) { if (toast != null) { delay(3500); toast = null } }

    fun downloadSelected() {
        val list = selected.values.filter { it.id > 0 && DownloadStore.states[it.id] != 2 }
        if (list.isEmpty()) { toast = "所选歌曲均已下载"; selected.clear(); return }
        
        //   同时把「我喜欢的音乐」记成来源歌单（本地音乐「歌单」一级分组用）
        DownloadStartNotice.show(list.size, DownloadSource.LIKED.name)
        DownloadStore.enqueue(list, source = DownloadSource.LIKED) { okN, failN, reasons ->
            toast = when {
                failN == 0 -> "已下载 $okN 首，到本地音乐查看"
                okN == 0 -> "下载失败：$reasons"
                else -> "成功 $okN 首；失败 $failN 首（$reasons）"
            }
            selected.clear()
        }
    }

    fun addSelectedToNext() {
        // 顺序按列表顺序取（不是点选顺序），符合「列表怎么排就怎么播」的直觉
        val picked = songs.filter { selected.containsKey(it.id) }
        if (picked.isEmpty()) return
        PlayerEngine.playNextInQueue(picked)
        toast = "已添加 ${picked.size} 首到下一首播放"
        selected.clear()
    }

    WatchRefreshBox(enabled = !selectMode && !loading, onRefresh = {
        original = PageCache.likedSongs(uid, forceRefresh = true)
        PlayerEngine.refreshLikes()
    }) {
        if (AppearancePrefs.isM3e) {
            M3eCollectionSongs(
                title = "我喜欢的音乐", cover = songCoverModel(songs.firstOrNull()), songs = songs,
                sortReversed = reversed, onToggleSort = toggleOrder,
                fallback = AppIcons.HeartFill, loading = loading, state = listState,
                emptyMessage = "还没有红心歌曲，播放时收藏即可加入", status = toast,
                selected = selected.keys.toSet(),
                onToggleSelection = { song -> if (selected.containsKey(song.id)) selected.remove(song.id) else selected[song.id] = song },
                onClearSelection = { selected.clear() }, onDownload = { downloadSelected() },
                onSelectAll = { songs.forEach { selected[it.id] = it } }, onAddNext = { addSelectedToNext() },
                onCloud = { nav.navigateWithMotion(Routes.CLOUD, NavMotionSpec(NavMotionKind.Pill)) },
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

        Box(Modifier.fillMaxSize()) {
            val n = songs.size
            var filter by remember(savedHandle) { mutableStateOf(savedHandle.get<String>("liked_filter").orEmpty()) }
            // 预览与正式页面共享列表条目，预览只读，避免覆盖离开时的位置。
            if (!com.netmusiclite.ui.nav.LocalClassicIsPreviewLayer.current && songs.isNotEmpty()) {
                LaunchedEffect(listState, savedHandle) {
                    androidx.compose.runtime.snapshotFlow {
                        listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
                    }.collect { (index, offset) ->
                        savedHandle["list_restore_index"] = index
                        savedHandle["list_restore_offset"] = offset
                    }
                }
                androidx.compose.runtime.SideEffect { savedHandle["liked_filter"] = filter }
            }

            val visible = rememberAliasAwareSongs(songs, filter)
            // 恢复进度等待期不渲染列表：避免先按顶部布局再跳转的闪现
            if (restoring && loading && songs.isEmpty()) {
                WatchLoading(Modifier.fillMaxSize())
            } else {
            StackedCardList(state = listState, title = "我喜欢的音乐", progressTotal = n + 2, cardHeight = 56.dp, horizontalInsetPx = 10) {
                if (!loading && songs.isNotEmpty()) {
                    item(key = "liked_cover_header") { LikedCoverHeader(songs.first(), songs.size) }
                }
                
                item(key = "liked_actions") {
                    LikedActionRow(
                        tones = rememberPlaybackColors(songCoverModel(songs.firstOrNull())),
                        reversed = reversed, onToggleSort = toggleOrder,
                        onPlay = {
                            if (visible.isNotEmpty()) {
                                PlayerEngine.playQueue(visible, 0, roomSongs = songs)
                                nav.currentBackStackEntry?.savedStateHandle?.apply {
                                    set("list_restore_index", listState.firstVisibleItemIndex)
                                    set("list_restore_offset", listState.firstVisibleItemScrollOffset)
                                }
                                nav.navigateWithMotion(Routes.PLAYER, NavMotionSpec(NavMotionKind.Pill))
                            }
                        },
                        onCloud = { nav.navigateWithMotion(Routes.CLOUD, NavMotionSpec(NavMotionKind.Pill)) },
                    )
                }
                if (loading) {
                    item { WatchLoading(Modifier.fillMaxWidth().height(240.dp)) }
                } else if (songs.isEmpty()) {
                    item { CenterHint("还没有红心歌曲\n播放时点亮 ♥ 即可收藏", Modifier.fillMaxWidth().height(240.dp)) }
                } else {
                    item(key = "filter") { ListFilterCard(query = filter, onQuery = { filter = it }) }
                    itemsIndexed(visible, key = { _, s -> s.id }, contentType = { _, _ -> "song" }) { i, song ->
                        StackedSongCard(
                            song = song,
                            isCurrent = PlayerEngine.current?.id == song.id,
                            aliasHint = SongQuery.matchedAlias(song, filter),
                            selectMode = selectMode,
                            selected = selected.containsKey(song.id),
                            onClick = {
                                if (selectMode) {
                                    if (selected.containsKey(song.id)) selected.remove(song.id) else selected[song.id] = song
                                } else {
                                    PlayerEngine.playQueue(visible, i, roomSongs = songs)
                                    // 进播放页前保存列表视口进度，返回时复用（savedStateHandle）
                                    nav.currentBackStackEntry?.savedStateHandle?.apply {
                                        set("list_restore_index", listState.firstVisibleItemIndex)
                                        set("list_restore_offset", listState.firstVisibleItemScrollOffset)
                                    }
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
            }
            if (selectMode) {
                SelectionDownloadCircles(
                    count = selected.size,
                    onDownload = { downloadSelected() },
                    onCancel = { selected.clear() },
                    selectAll = { songs.forEach { selected[it.id] = it } }, // 全选
                    onAddNext = { addSelectedToNext() },                    // ＋：添加到下一首播放
                    modifier = Modifier.align(Alignment.TopCenter),
                )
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

 
@Composable
private fun LikedActionRow(tones: PlaybackColors, reversed: Boolean, onToggleSort: () -> Unit, onPlay: () -> Unit, onCloud: () -> Unit) {
    val tint = tones.secondary
    val ink = tones.onSecondary
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        StackedCard(
            modifier = Modifier.weight(1.65f),
            containerColor = tones.primary,
            onClick = onPlay, height = 42.dp,
            contentPadding = PaddingValues(horizontal = 2.dp),
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Play, null, tint = tones.onPrimary, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("播放", fontSize = 11.sp, color = tones.onPrimary, maxLines = 1)
                }
            }
        }
        StackedCard(
            modifier = Modifier.weight(1f),
            containerColor = tint,
            onClick = {
                PlayerEngine.setMode(when (PlayerEngine.playMode) {
                    PlayMode.LOOP, PlayMode.SINGLE -> PlayMode.SHUFFLE
                    PlayMode.SHUFFLE -> PlayMode.HEART
                    PlayMode.HEART -> PlayMode.LOOP
                })
            },
            height = 42.dp,
            contentPadding = PaddingValues(horizontal = 2.dp),
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Icon(
                    when (PlayerEngine.playMode) {
                        PlayMode.SHUFFLE -> AppIcons.Shuffle
                        PlayMode.HEART -> AppIcons.HeartMode
                        PlayMode.SINGLE -> AppIcons.SingleLoop
                        else -> AppIcons.Repeat
                    },
                    PlayerEngine.playMode.label,
                    tint = ink,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
        StackedCard(
            modifier = Modifier.weight(1f),
            containerColor = tint,
            onClick = onCloud, height = 42.dp,
            contentPadding = PaddingValues(horizontal = 2.dp),
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Icon(AppIcons.Cloud, "云盘", tint = ink, modifier = Modifier.size(15.dp))
            }
        }
        StackedCard(
            modifier = Modifier.weight(1f),
            containerColor = tint,
            onClick = onToggleSort, height = 42.dp,
            contentPadding = PaddingValues(horizontal = 2.dp),
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Icon(AppIcons.Sort, if (reversed) "倒序，切换正序" else "正序，切换倒序",
                    tint = ink, modifier = Modifier.size(15.dp).graphicsLayer { scaleY = if (reversed) 1f else -1f })
            }
        }
    }
}

 
@Composable
private fun LikedCoverHeader(song: Song, count: Int) {
    val ctx = LocalContext.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(118.dp)
            .clip(RoundedCornerShape(30.dp)),
    ) {
        val fadeOut = com.netmusiclite.data.BackgroundStore.ready ||
            com.netmusiclite.data.AppearancePrefs.coverBlurOuter // 封面模糊外观：底 = 模糊封面，须渐隐（同 BlurHeader）
        // 图像层：启用背景图时用 DstIn 沿高度擦除 alpha = 真渐隐
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    if (fadeOut) {
                        drawRect(
                            Brush.verticalGradient(
                                0f to Color.Black,
                                0.45f to Color.Black.copy(alpha = 0.7f),
                                
                                1f to Color.Transparent,
                            ),
                            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                        )
                    }
                }
        ) {
            val model = songCoverModel(song)
            CoverArtwork(
                model = if (model is String) ImageRequest.Builder(ctx).data(model).size(466).build() else model,
                modifier = Modifier.matchParentSize(),
            )
        }
        if (!fadeOut) {
            // 纯色模式：顶部轻压暗 → 底部融入页面底色。
            
            //   全局底 = 歌曲环境色，终止色用主题纯色 Bg 会留一道色界，必须用 SongAmbient。
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0x400A0A0C),
                            0.45f to Color(0x0F0A0A0C),
                            1f to SongAmbient.color,
                        )
                    )
            )
        }
        Row(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AppIcons.HeartFill, contentDescription = "最新收藏", tint = Accent, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text("$count 首", fontSize = 10.sp, fontWeight = FontWeight.Normal, color = Color.White.copy(alpha = 0.85f))
        }
    }
}

@Composable
fun MyPlaylistsScreen(nav: NavHostController) {
    var tab by rememberListValue("library_tab", 0)
    val snapshot = viewModel<LibraryLists>()
    val preview = LocalClassicIsPreviewLayer.current
    var playlists by remember { mutableStateOf(snapshot.playlists.orEmpty()) }
    var albums by remember { mutableStateOf(snapshot.albums.orEmpty()) }
    var albumsLoaded by remember { mutableStateOf(snapshot.albums != null) }
    var subPlaylists by remember { mutableStateOf(snapshot.subscribed.orEmpty()) }
    var subPlaylistsLoaded by remember { mutableStateOf(snapshot.subscribed != null) }
    var loading by remember { mutableStateOf(snapshot.playlists == null) }

    suspend fun loadTab(index: Int, forceRefresh: Boolean) {
        when (index) {
            0 -> {
                val all = PageCache.userPlaylists(SessionStore.uid, forceRefresh)
                playlists = all.filter { it.isMine }.ifEmpty { all }
                snapshot.playlists = playlists
                loading = false
            }
            1 -> {
                albums = PageCache.albumSublist(SessionStore.uid, forceRefresh)
                snapshot.albums = albums
                albumsLoaded = true
            }
            2 -> {
                subPlaylists = MusicGateway.playlistSublist()
                snapshot.subscribed = subPlaylists
                subPlaylistsLoaded = true
            }
        }
    }
    val tabReady = when (tab) {
        0 -> !loading
        1 -> albumsLoaded
        else -> subPlaylistsLoaded
    }
    LaunchedEffect(tab) {
        if (!preview) loadTab(tab, false)
    }

    val total = when (tab) {
        0 -> playlists.size
        1 -> albums.size
        else -> subPlaylists.size
    }
    
    //   列表自身垂直间距 5dp / 8dp，这里补足到 25 物理像素（按 density 折算，密度无关）。
    val m3eGapToCards = with(LocalDensity.current) {
        (25f - 5.dp.toPx()).coerceAtLeast(0f).toDp()
    }
    val stackGapToCards = with(LocalDensity.current) {
        (25f - 8.dp.toPx()).coerceAtLeast(0f).toDp()
    }
    WatchRefreshBox(enabled = tabReady, onRefresh = { loadTab(tab, true) }) {
        if (AppearancePrefs.isM3e) {
            
            //   m3e 列表是 Wear 的 TransformingLazyColumn —— 默认会把每个 item 的**布局高度压缩**，
            //   再用 graphicsLayer 放大画到视觉高度。tab 行本身又被 playlistSwitchScale 二次缩小，
            //   两层压缩叠加后 Button 的布局高度不够放下一行 labelSmall，Button 的圆角 shape 会把
            //   文字上下裁掉（经典主题没有形变，所以只有 m3e 出问题）。
            //   修法：把这个 item 的 key 放进 safeKeys ⇒ tab 行不参与形变、占真实高度；
            //   同时给文字显式字号/行高并允许溢出绘制，双保险。
            M3eList(safeKeys = setOf("switch")) {
                item(key = "switch") {
                    Box(Modifier.fillMaxWidth().padding(bottom = m3eGapToCards), contentAlignment = Alignment.Center) {
                    PressStretchGroup {
                    androidx.wear.compose.material3.ButtonGroup(
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                        
                        //   按压反馈由每个 tab 的 pressStretch 承担（布局/命中区不动）。
                        expansionWidth = 0.dp,
                        modifier = Modifier.playlistSwitchScale(.75f).fillMaxWidth(),
                    ) {
                        listOf(0 to "创建的歌单", 1 to "收藏的专辑", 2 to "收藏的歌单").forEach { (index, label) ->
                            val interaction = remember { MutableInteractionSource() }
                            androidx.wear.compose.material3.Button(
                                onClick = { tab = index }, interactionSource = interaction,
                                modifier = Modifier.weight(1f).pressStretch(interactionSource = interaction),
                                // 4dp → 2dp：三栏均分时把空间让给文字（圆屏宽度本来就紧）
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp, vertical = 3.dp),
                                colors = androidx.wear.compose.material3.ButtonDefaults.buttonColors(
                                    containerColor = if (tab == index) androidx.wear.compose.material3.MaterialTheme.colorScheme.primaryContainer
                                    else androidx.wear.compose.material3.MaterialTheme.colorScheme.surfaceContainer,
                                    contentColor = if (tab == index) androidx.wear.compose.material3.MaterialTheme.colorScheme.onPrimaryContainer
                                    else androidx.wear.compose.material3.MaterialTheme.colorScheme.onSurface,
                                ),
                            ) {
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    androidx.wear.compose.material3.Text(
                                        label,
                                        
                                        //   保证在 Button 的最小高度里垂直完整；overflow 允许溢出而不是裁切。
                                        style = androidx.wear.compose.material3.MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp, lineHeight = 13.sp,
                                        ),
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Visible,
                                    )
                                }
                            }
                        }
                    }
                    }
                }
                }
                if (!tabReady) {
                    item { WatchLoading() }
                } else if (total == 0) {
                    item {
                        androidx.wear.compose.material3.Text(
                            when (tab) {
                                0 -> "还没有创建歌单"
                                1 -> "还没有收藏专辑"
                                else -> "还没有收藏的歌单"
                            },
                        )
                    }
                } else if (tab == 0) {
                    itemsIndexed(playlists, key = { _, playlist -> playlist.id }, contentType = { _, _ -> "playlist" }) { _, playlist ->
                        M3eCollectionCard(playlist.name, "${playlist.trackCount} 首歌曲", playlist.coverUrl, compact = true) {
                            nav.navigateWithMotion(Routes.playlistDetail(playlist.id), NavMotionSpec(NavMotionKind.Pill))
                        }
                    }
                } else if (tab == 1) {
                    itemsIndexed(albums, key = { _, album -> "album_${album.id}" }, contentType = { _, _ -> "album" }) { _, album ->
                        M3eCollectionCard(album.name,
                            listOf(album.artist, if (album.songCount > 0) "${album.songCount} 首歌曲" else "").filter { it.isNotBlank() }.joinToString(" · "),
                            album.coverUrl, compact = true,
                        ) {
                            nav.navigateWithMotion(Routes.albumDetail(album.id), NavMotionSpec(NavMotionKind.Pill))
                        }
                    }
                } else {
                    
                    itemsIndexed(subPlaylists, key = { _, playlist -> "sub_${playlist.id}" }, contentType = { _, _ -> "playlist" }) { _, playlist ->
                        M3eCollectionCard(playlist.name, "${playlist.trackCount} 首歌曲", playlist.coverUrl, compact = true) {
                            nav.navigateWithMotion(Routes.playlistDetail(playlist.id), NavMotionSpec(NavMotionKind.Pill))
                        }
                    }
                }
            }
            return@WatchRefreshBox
        }
        StackedCardList(
            state = rememberMusicListState(),
            title = when (tab) {
                0 -> "我创建的歌单"
                1 -> "收藏的专辑"
                else -> "我收藏的歌单"
            },
            progressTotal = total + 2,
            
            // 两页并排看宽度对不齐（主页/我喜欢/每日推荐等均为 10）。
            horizontalInsetPx = 10,
        ) {
            item(key = "switch") {
                Box(Modifier.fillMaxWidth().padding(bottom = stackGapToCards), contentAlignment = Alignment.Center) {
                Row(
                    
                    //   这个开关整体由 playlistSwitchScale 统一缩放（默认 0.6 = 原始尺寸的 60%，
                    //   当初是为了把三栏塞进圆屏才压这么小）。这里 0.6 → 0.78 = 正好放大 30%，
                    //   字号/内距/高度一起等比变大；三栏总宽约 126dp，仍在圆屏可用宽度内。
                    Modifier.playlistSwitchScale(.78f).fillMaxWidth().padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    
                    //   11sp + 13dp 内距，原始测量宽约 3×81dp=243dp > 圆屏可用宽（约 200dp），会被裁掉；
                    //   故字号降到 10sp、内距 5dp（3×约 64dp=192dp），整体再经 playlistSwitchScale 缩小。
                    listOf(0 to "创建的歌单", 1 to "收藏的专辑", 2 to "收藏的歌单").forEach { (t, label) ->
                        val selected = tab == t
                        
                        
                        val light = isLightTheme
                        Text(
                            label,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            fontSize = 10.sp,
                            color = if (selected) {
                                if (light) OnAccent else Accent
                            } else TextPrimary,
                            fontWeight = FontWeight.Normal,
                            modifier = Modifier
                                .padding(horizontal = 3.dp)
                                .pressStretch()
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (selected) {
                                        if (light) Accent else AccentSoft
                                    } else {
                                        if (light) Color.White else SurfaceGlass
                                    }
                                )
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { tab = t }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                        )
                    }
                }
                }
            }
            if (tab == 0) {
                if (loading) {
                    item { WatchLoading(Modifier.fillMaxWidth().height(240.dp)) }
                } else if (playlists.isEmpty()) {
                    item { CenterHint("还没有创建歌单\n播放页 · 更多 · 收藏 可新建", Modifier.fillMaxWidth().height(240.dp)) }
                } else {
                    itemsIndexed(playlists, key = { _, p -> p.id }, contentType = { _, _ -> "playlist" }) { _, pl ->
                        StackedCard(
                            onClick = { nav.navigateWithMotion(Routes.playlistDetail(pl.id)) },
                            navMotionKind = NavMotionKind.Pill,
                        ) {
                            CoverImage(pl.coverUrl, 44.dp, shape = RoundedCornerShape(11.dp))
                            Spacer(Modifier.width(11.dp))
                            Column(Modifier.weight(1f)) {
                                Text(pl.name, fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Medium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${pl.trackCount} 首", fontSize = 9.sp, color = TextSecondary)
                            }
                            Icon(
                                AppIcons.ChevronRight, null,
                                tint = Color.White.copy(alpha = 0.35f),
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            } else if (tab == 1) {
                if (!albumsLoaded) {
                    item { WatchLoading(Modifier.fillMaxWidth().height(240.dp)) }
                } else if (albums.isEmpty()) {
                    item { CenterHint("还没有收藏专辑\n专辑页点收藏即可加入这里", Modifier.fillMaxWidth().height(240.dp)) }
                } else {
                    itemsIndexed(albums, key = { _, a -> "al_${a.id}" }, contentType = { _, _ -> "album" }) { _, al ->
                        StackedCard(
                            onClick = {
                                nav.navigateWithMotion(Routes.albumDetail(al.id), NavMotionSpec(NavMotionKind.Pill))
                            },
                            navMotionKind = NavMotionKind.Pill,
                        ) {
                            CoverImage(al.coverUrl, 44.dp, shape = RoundedCornerShape(11.dp))
                            Spacer(Modifier.width(11.dp))
                            Column(Modifier.weight(1f)) {
                                Text(al.name, fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Medium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOf(al.artist, if (al.songCount > 0) "${al.songCount} 首" else "")
                                        .filter { it.isNotBlank() }.joinToString(" · "),
                                    fontSize = 9.sp, color = TextSecondary,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                AppIcons.ChevronRight, null,
                                tint = Color.White.copy(alpha = 0.35f),
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            } else {
                
                if (!subPlaylistsLoaded) {
                    item { WatchLoading(Modifier.fillMaxWidth().height(240.dp)) }
                } else if (subPlaylists.isEmpty()) {
                    item { CenterHint("还没有收藏的歌单\n歌单详情页点「收藏歌单」即可加入这里", Modifier.fillMaxWidth().height(240.dp)) }
                } else {
                    itemsIndexed(subPlaylists, key = { _, p -> "sub_${p.id}" }, contentType = { _, _ -> "playlist" }) { _, pl ->
                        StackedCard(
                            onClick = { nav.navigateWithMotion(Routes.playlistDetail(pl.id)) },
                            navMotionKind = NavMotionKind.Pill,
                        ) {
                            CoverImage(pl.coverUrl, 44.dp, shape = RoundedCornerShape(11.dp))
                            Spacer(Modifier.width(11.dp))
                            Column(Modifier.weight(1f)) {
                                Text(pl.name, fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Medium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${pl.trackCount} 首", fontSize = 9.sp, color = TextSecondary)
                            }
                            Icon(
                                AppIcons.ChevronRight, null,
                                tint = Color.White.copy(alpha = 0.35f),
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

 
private fun Modifier.playlistSwitchScale(scale: Float = .6f): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout((placeable.width * scale).roundToInt(), (placeable.height * scale).roundToInt()) {
        placeable.placeRelativeWithLayer(0, 0) {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}

internal class LibraryLists : androidx.lifecycle.ViewModel() {
    var playlists: List<PlaylistItem>? = null
    var albums: List<AlbumItem>? = null
    var subscribed: List<PlaylistItem>? = null
}
