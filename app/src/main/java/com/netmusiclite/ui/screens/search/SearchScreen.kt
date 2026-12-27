package com.netmusiclite.ui.screens.search

import com.netmusiclite.ui.components.WatchLoading

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.wear.compose.foundation.ScrollInfoProvider
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.ScrollIndicator
import com.netmusiclite.data.DeviceCompat
import com.netmusiclite.ui.components.ListViewportRestorer
import com.netmusiclite.ui.components.RotaryScrollActivity
import com.netmusiclite.ui.m3e.AdaptiveLazyColumn
import com.netmusiclite.ui.m3e.M3eListMode
import com.netmusiclite.ui.m3e.m3eSinkFromCenter
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.netmusiclite.data.AppearancePrefs
import com.netmusiclite.data.HotSearch
import com.netmusiclite.data.MusicGateway
import com.netmusiclite.data.PageCache
import com.netmusiclite.data.PlaylistItem
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.SearchHistoryStore
import com.netmusiclite.data.Song
import com.netmusiclite.ui.components.CircularSideProgress
import com.netmusiclite.ui.components.circleSafeInsetPx
import com.netmusiclite.ui.components.CoverImage
import com.netmusiclite.ui.components.DialogScrim
import com.netmusiclite.ui.components.AppNoticeToast
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.components.StackedSongCard
import com.netmusiclite.ui.components.StackedCard
import com.netmusiclite.ui.components.estimateProgress
import com.netmusiclite.ui.components.ArtistCapsule
import com.netmusiclite.ui.components.rotaryList
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.nav.NavMotionKind
import com.netmusiclite.ui.nav.NavMotionSpec
import com.netmusiclite.ui.nav.navigateWithMotion
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.BgElevated
import com.netmusiclite.ui.theme.screenBg
import com.netmusiclite.ui.theme.SurfaceGlass
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.TextSecondary
import kotlinx.coroutines.delay

//   口径已**整条删除** —— 手表上的手写/九宫格输入每打完一个字就是一次完整 commit
//   （composition 立刻变 null），只要用户停下来看屏幕超过 350ms，那句「只打了一个字」
//   的文本就会被当成输完发出去真搜，列表刷新把正在输入的节奏打断。
//   现在改为**显式提交**，见 SearchScreen 里 searchTick/submitSearch 的注释。

private object SearchSnapshot {
    var kw: String = ""
    var result: MusicGateway.SearchResult? = null
    var playlists: List<PlaylistItem> = emptyList()

    fun save(query: String, r: MusicGateway.SearchResult, pls: List<PlaylistItem>) {
        kw = query
        result = r
        playlists = pls
    }

    fun clear() {
        kw = ""
        result = null
        playlists = emptyList()
    }
}

 
private const val SEARCH_PLAYLIST_LIMIT = 6

 
private const val PLAYLIST_CARDS_SHOWN = 3

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    nav: NavHostController,
    initialQuery: String? = null,
    

    onInputFocusChange: ((Boolean) -> Unit)? = null,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    
    var kw by rememberSaveable { mutableStateOf(initialQuery ?: "") }
    
    var result by remember { mutableStateOf(if (kw.isBlank()) null else SearchSnapshot.result) }
     
    var playlists by remember {
        mutableStateOf(if (kw.isBlank()) emptyList() else SearchSnapshot.playlists)
    }
    var loading by remember { mutableStateOf(false) }
    

    var composing by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf(SearchHistoryStore.load(ctx)) }
    var hotList by remember { mutableStateOf<List<HotSearch>>(emptyList()) }
    var loadingHot by remember { mutableStateOf(true) }
    val listState = rememberLazyListState()
    // 长按歌曲弹出的操作目标（null = 不显示操作浮层）
    var actionSong by remember { mutableStateOf<Song?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(toast) { if (toast != null) { delay(1800); toast = null } }

    LaunchedEffect(Unit) {
        hotList = PageCache.searchHot()
        loadingHot = false
    }

    

    var searchTick by remember { mutableIntStateOf(0) }
    var searchKw by remember { mutableStateOf("") }

     
    fun submitSearch(raw: String) {
        val q = raw.trim()
        if (q.isEmpty()) {
            result = null
            playlists = emptyList()
            loading = false
            searchKw = ""
            return
        }
        composing = false
        searchKw = q
        searchTick++
    }

    // 输入框被清空 → 立即回到空态（不等任何提交）
    LaunchedEffect(kw) {
        if (kw.isBlank()) {
            result = null
            playlists = emptyList()
            loading = false
            SearchSnapshot.clear()
        }
    }

    LaunchedEffect(Unit) {
        val q0 = initialQuery?.trim().orEmpty()
        if (q0.isNotEmpty() && searchTick == 0) {
            searchKw = q0
            searchTick++
        }
    }

    
    LaunchedEffect(searchTick) {
        if (searchTick == 0) return@LaunchedEffect
        val q = searchKw
        if (q.isEmpty()) return@LaunchedEffect
        loading = true
        try {

            val (r, validPls) = com.netmusiclite.data.SongRepository.searchPage(q, SEARCH_PLAYLIST_LIMIT)
            result = r
            
            playlists = validPls
            
            SearchSnapshot.save(q, r, validPls)
            // 搜索成功（有结果）才写历史：最新在前、去重、上限 10 条
            if (r.songs.isNotEmpty() || playlists.isNotEmpty()) {
                SearchHistoryStore.add(ctx, q)
                history = SearchHistoryStore.load(ctx)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            // 被新的提交打断属于正常取消，不能吞（否则协程作用域状态会错）
            throw e
        } catch (e: Exception) {
            // 网络异常静默降级：**不清空上一次结果**，界面不闪空、不弹错窗。
            // （MusicGateway 内部已把网络异常吞成空 JSON，正常路径走不到这里，属兜底。）
        } finally {
            loading = false
        }
    }

    val songs = result?.songs ?: emptyList()
    val artists = result?.artists ?: emptyList()
    // 「相关歌单」分组实际展示的卡片（最多 PLAYLIST_CARDS_SHOWN 张）
    val shownPlaylists = playlists.take(PLAYLIST_CARDS_SHOWN)

    // 空结果 → 「历史 + 热搜」组合页；有结果 → 结果列表。
    
    //   输入文字但尚未提交、或正在搜索时都保持空态（搜索中另有「搜索中…」分支），
    //   列表不会在打字过程中闪空，输入框焦点也不受影响。
    val emptyState = result == null

    // 侧缘进度环：按当前列表实际条目数动态估算，不写死
    
    
    
    val listItemCount = when {
        emptyState -> 1 + (if (history.isNotEmpty()) 3 else 0) + 1 + hotList.size
        result != null -> 1 + songs.size + (if (artists.isNotEmpty()) 1 else 0) +
            (if (shownPlaylists.isNotEmpty()) shownPlaylists.size + 2 else 0)
        else -> 1
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(screenBg())
            .rotaryList(listState),
    ) {
        // 单图层纵向流：搜索框 → 历史 → 热搜/结果，互不重叠
        Column(Modifier.fillMaxSize()) {
            
            //   旧版顶距 10dp + 通宽输入框 —— 466px 方屏的圆表圈在 y≈20px 处的弦宽只剩
            //   ≈189px，输入框左右两端（中高处最宽）被弧边吃掉近 18dp/侧（真机表现就是
            //   「两头被裁」）。修法两步：
            //   ① 头部下移到 28dp：该高度的圆内可用宽度足够放下 42dp 高的输入框；
            //   ② 按输入框纵向中心算圆内安全内缩（circleSafeInsetPx，margin 加大到 14px
            //      让圆角肩部也不越界），只收窄横向、不改纵向 —— 不产生测量回环。
            // 28dp 顶距 + 42dp 输入框的半高。滚动时不按坐标反复写入状态。
            val fieldInsetDp = with(androidx.compose.ui.platform.LocalDensity.current) {
                circleSafeInsetPx(49.dp.toPx(), marginPx = 14f).toDp()
            }
            SearchList(listState) {
                
                //   旧版空态把搜索框挂在外层固定头部，一旦输入首字符（kw 由空转非空），
                //   emptyState 立刻翻转 ⇒ 输入框从外层 Column 搬到 LazyColumn 首条。
                //   跨父节点搬家时 Compose 会销毁旧节点、新建节点不带焦点 ⇒ 键盘收起、
                //   列表转空，用户看到的就是「按一下键就进了搜索、回不去继续输入」。
                //   现在搜索框**无条件**作为列表首条（key 恒定），空态/结果态共用同一个
                //   组合节点，输入首字符不再触发搬家，焦点与键盘全程保持。
                //   顶距 26dp + 列表 contentPadding 2dp = 28dp 静置位（与原固定头部一致）；
                item(key = "search_field") {
                    Column(Modifier.m3eSinkFromCenter().padding(top = 26.dp, bottom = 4.dp)) {
                        SearchField(
                            kw = kw,
                            onQuery = { kw = it },
                            
                            onComposingChange = { composing = it },
                            
                            onSearch = { submitSearch(kw) },
                            // 输入焦点上报（AppNav 据此在输入期间禁用左滑手势）
                            onFocusChange = onInputFocusChange,
                            horizontalInset = fieldInsetDp,
                        )
                    }
                }
                if (loading && result == null) {
                    item { WatchLoading(Modifier.fillMaxWidth().height(180.dp)) }
                } else if (emptyState) {
                if (history.isNotEmpty()) {
                    item(key = "history_label") {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("搜索历史", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = TextSecondary)
                            Spacer(Modifier.weight(1f))
                            Text(
                                "清空",
                                fontSize = 9.sp, color = TextSecondary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable(
                                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        SearchHistoryStore.clear(ctx)
                                        history = emptyList()
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    item(key = "history_chips") {
                        FlowRow(
                            modifier = Modifier.padding(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            history.forEach { h ->
                                Text(
                                    h,
                                    fontSize = 10.sp, color = TextPrimary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(SurfaceGlass)
                                        .clickable(
                                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                            indication = null,
                                        ) {
                                            // 用户显式选词：写回输入框并**立刻提交搜索**
                                            kw = h
                                            submitSearch(h)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                    item(key = "hot_gap") { Spacer(Modifier.height(14.dp)) }
                }
                item(key = "hot_label") {
                    Text(
                        "热搜榜",
                        fontSize = 9.sp, fontWeight = FontWeight.Bold, color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 6.dp),
                    )
                }
                if (hotList.isEmpty()) {
                    item(key = "hot_empty") {
                        if (loadingHot) WatchLoading(Modifier.fillMaxWidth().height(80.dp))
                        else Text("暂无热搜", fontSize = 10.sp, color = TextSecondary)
                    }
                } else {
                    itemsIndexed(hotList, key = { i, _ -> "hot_$i" }, contentType = { _, _ -> "hot" }) { i, h ->
                        HotRow(i, h, maxScore = hotList.maxOf { it.score }) {
                            // 同上：显式点热词 = 写回输入框并立刻提交搜索
                            kw = h.word
                            submitSearch(h.word)
                        }
                    }
                }
            } else if (result == null) {
                item {}
            } else {
                if (artists.isNotEmpty()) {
                    item(key = "artist_card") {
                        ArtistCapsule(artists.first()) {
                            nav.navigateWithMotion(
                                Routes.artistDetail(artists.first().id),
                                NavMotionSpec(NavMotionKind.Pill),
                            )
                        }
                    }
                    item(key = "artist_gap") { Spacer(Modifier.height(4.dp)) }
                }
                
                
                //   歌单结果走 MusicGateway.searchPlaylists（type=1000），与单曲结果**并行**拉取。
                //   放在艺人卡下方、歌曲列表上方 —— 圆屏首屏就能看到「相关歌单」入口，
                //   不必滚到底；点卡片进歌单详情（Routes.PLAYLIST_DETAIL = playlist/{id}，
                //   AppNav 已注册，无需新增路由）。
                if (shownPlaylists.isNotEmpty()) {
                    item(key = "playlist_label") {
                        Text(
                            "相关歌单",
                            fontSize = 9.sp, fontWeight = FontWeight.Bold, color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 6.dp),
                        )
                    }
                    itemsIndexed(
                        shownPlaylists,
                        key = { _, p -> "pl_${p.id}" },
                        contentType = { _, _ -> "playlist" },
                    ) { _, pl ->
                        SearchPlaylistCard(pl) {
                            nav.navigateWithMotion(
                                Routes.playlistDetail(pl.id),
                                NavMotionSpec(NavMotionKind.Pill),
                            )
                        }
                    }
                    item(key = "playlist_gap") { Spacer(Modifier.height(6.dp)) }
                }
                if (songs.isEmpty() && shownPlaylists.isEmpty()) {
                    // 单曲与歌单都空才算「没有找到」（有歌单时不该弹「没有找到相关歌曲」）
                    item { Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                        Text("没有找到相关内容", fontSize = 12.sp, color = TextSecondary)
                    } }
                } else if (songs.isNotEmpty()) {
                    itemsIndexed(songs, key = { _, s -> s.id }, contentType = { _, _ -> "song" }) { i, song ->
                        StackedSongCard(
                            containerColor = Color.White,
                            modifier = if (AppearancePrefs.isM3e) Modifier else Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            song = song,
                            isCurrent = PlayerEngine.current?.id == song.id,
                            // 跨语言搜索：中文词命中日文歌时，把命中的译名标出来
                            aliasHint = com.netmusiclite.data.SongQuery.matchedAlias(song, kw.trim()),
                            onClick = {
                                PlayerEngine.playQueue(songs, i)
                                nav.navigateWithMotion(Routes.PLAYER, NavMotionSpec(NavMotionKind.Pill))
                            },
                            
                            onLongClick = { actionSong = song },
                        )
                    }
                }
            }
        }
        }

        val scrollProgress by remember(listItemCount) {
            derivedStateOf { estimateProgress(listState, listItemCount.coerceAtLeast(2)) }
        }
        CircularSideProgress(
            progress = { scrollProgress },
            modifier = Modifier.fillMaxSize(),
        )

        
        actionSong?.let { s ->
            DialogScrim(onDismiss = { actionSong = null }) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(BgElevated)
                        
                        //   旧版纵向排两行时整块比圆屏可用高度还高，Column 把最后一个按钮的
                        //   高度分到 0dp —— 按钮文字整段消失（用户反馈「看不到按钮上的字」）。
                        //   现按用户要求只留「下一首播放」一项，整块 ≈80dp，稳稳落在圆内。
                        .padding(horizontal = 13.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        s.title, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        s.artist, fontSize = 8.5.sp, color = TextSecondary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(10.dp))
                    // 只保留「下一首播放」——「添加到列表」按用户要求移除
                    SongActionRow("下一首播放", Accent) {
                        PlayerEngine.playNextInQueue(s)
                        actionSong = null
                        toast = "已设为下一首 · ${s.title}"
                    }
                }
            }
        }

        AppNoticeToast(toast, Modifier.align(Alignment.Center))
    }
}

// 自定义表冠直接驱动普通列表，首行输入框与后续结果使用相同的像素坐标。
@Composable
private fun SearchList(state: LazyListState, content: LazyListScope.() -> Unit) {
    if (!AppearancePrefs.isM3e || DeviceCompat.useNativeWearRotary) {
        AdaptiveLazyColumn(
            state = state,
            contentPadding = PaddingValues(top = 2.dp, bottom = 12.dp),
            mode = M3eListMode.SINK,
            content = content,
        )
        return
    }
    ListViewportRestorer(state)
    val provider = remember(state) {
        val list = ScrollInfoProvider(state)
        object : ScrollInfoProvider by list {
            override val isScrollInProgress: Boolean
                get() = list.isScrollInProgress || RotaryScrollActivity.active
        }
    }
    ScreenScaffold(scrollInfoProvider = provider, scrollIndicator = { ScrollIndicator(state) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = state,
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = maxOf(2.dp, padding.calculateTopPadding()),
                bottom = maxOf(12.dp, padding.calculateBottomPadding()),
            ),
            verticalArrangement = Arrangement.spacedBy(5.dp),
            content = content,
        )
    }
}

@Composable
private fun SongActionRow(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Text(
        label,
        fontSize = 10.sp, color = color, fontWeight = FontWeight.Normal,
        textAlign = TextAlign.Center,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(SurfaceGlass)
            .border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(50))
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
            ) { onClick() }
            .padding(vertical = 8.dp),
    )
}

@Composable
private fun SearchPlaylistCard(pl: PlaylistItem, onClick: () -> Unit) {
    // 横向内距：经典主题里本页列表项都自带 18dp 左右内距（艺人胶囊 / 歌曲行），卡片取同值
    // 才与上下行对齐；m3e 的 AdaptiveLazyColumn（NativeList/ScreenScaffold）已经统一给
    // 16dp 横向安全内距，这里再加会双重收窄 ⇒ m3e 传 0。
    val horizontalPad = if (AppearancePrefs.isM3e) 0.dp else 18.dp
    StackedCard(
        modifier = Modifier.m3eSinkFromCenter().padding(horizontal = horizontalPad),
        onClick = onClick,
        navMotionKind = NavMotionKind.Pill,
        height = 52.dp,
        contentPadding = PaddingValues(horizontal = 13.dp),
    ) {
        CoverImage(pl.coverUrl, 38.dp, shape = RoundedCornerShape(10.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                pl.name, fontSize = 11.sp, color = TextPrimary, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                playlistSubtitle(pl), fontSize = 8.5.sp, color = TextSecondary,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(AppIcons.ChevronRight, null, tint = TextSecondary, modifier = Modifier.size(13.dp))
    }
}

 
private fun playlistSubtitle(pl: PlaylistItem): String = buildList {
    add("歌单")
    if (pl.trackCount > 0) add("${pl.trackCount} 首")
    if (pl.playCount > 0L) add("${playCountText(pl.playCount)}播放")
}.joinToString(" · ")

 
private fun playCountText(n: Long): String = when {
    n >= 100_000_000L -> "%.1f 亿".format(n / 100_000_000.0)
    n >= 10_000L -> "%.1f 万".format(n / 10_000.0)
    else -> "$n"
}

@Composable
private fun SearchField(
    kw: String,
    onQuery: (String) -> Unit,
    

    onComposingChange: (Boolean) -> Unit,
    

    onSearch: () -> Unit,
    

    onFocusChange: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier,
     
    horizontalInset: androidx.compose.ui.unit.Dp = 0.dp,
) {
    // 软键盘控制器：提交搜索后收起键盘，让结果列表露出来（手表屏幕小，键盘占掉大半）
    val keyboard = LocalSoftwareKeyboardController.current
    // TextFieldValue 状态重载：光标/选区由调用方持有，
    // 避免按删除键时光标状态在重组中丢失（表现为跳到上一个字而非删字）
    var textState by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(kw))
    }
    // 外部改动（点 × 清空 / 点历史词或热搜词）时同步回输入框
    LaunchedEffect(kw) {
        if (kw != textState.text) {
            textState = TextFieldValue(kw, TextRange(kw.length))
        }
    }
    // 离开页面/搜索框被回收时补发一次「失焦」：否则 AppNav 里的 inputFocused 会残留 true，
    // 下次进搜索页时左滑手势莫名失效。
    DisposableEffect(Unit) {
        onDispose { onFocusChange?.invoke(false) }
    }
    Row(
        modifier = modifier
            .padding(horizontal = maxOf(horizontalInset, 18.dp))
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(50))
            .background(SurfaceGlass)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        
        //   手表输入法（手写/九宫格）不一定带「搜索」键，没有这个显式入口，用户会觉得
        //   「打完字没反应、搜索坏了」。点它 = 提交当前输入并收起键盘；空输入时无副作用。
        val searchSrc = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        Box(
            Modifier
                .size(20.dp)
                .androidxClickable(searchSrc) {
                    keyboard?.hide()
                    onSearch()
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                AppIcons.Search, "搜索",
                tint = if (kw.isNotEmpty()) Accent else TextSecondary,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(Modifier.width(6.dp))
        BasicTextField(
            value = textState,
            onValueChange = {
                textState = it
                
                onComposingChange(it.composition != null)
                onQuery(it.text)
            },
            singleLine = true,
            
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                keyboard?.hide()
                onSearch()
            }),
            textStyle = TextStyle(fontSize = 13.sp, color = TextPrimary),
            cursorBrush = SolidColor(Accent),
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { onFocusChange?.invoke(it.isFocused) },
            
            decorationBox = { inner ->
                Box {
                    if (textState.text.isEmpty()) {
                        Text("搜点什么", fontSize = 13.sp, color = TextSecondary)
                    }
                    inner()
                }
            },
        )
        if (kw.isNotEmpty()) {
            val clearSrc = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            Icon(
                AppIcons.Close, "清空", tint = TextSecondary,
                modifier = Modifier
                    .size(14.dp)
                    .androidxClickable(clearSrc) {
                        // 清空是程序化改写：显式复位组词标记，否则可能残留 true 挡住后续搜索
                        onComposingChange(false)
                        onQuery("")
                    },
            )
        }
    }
}

private fun Modifier.androidxClickable(
    src: androidx.compose.foundation.interaction.MutableInteractionSource,
    onClick: () -> Unit,
): Modifier = this.then(
    Modifier.clickable(interactionSource = src, indication = null, onClick = onClick)
)

 
@Composable
private fun HotRow(index: Int, h: HotSearch, maxScore: Int, onClick: () -> Unit) {
    val top3 = index < 3
    val material = AppearancePrefs.isM3e
    val surface = if (material) Modifier.m3eSinkFromCenter()
        .clip(RoundedCornerShape(22.dp))
        .background(androidx.wear.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.68f))
    else Modifier
    Row(
        surface
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null, onClick = onClick,
            )
            .padding(horizontal = if (material) 14.dp else 22.dp, vertical = if (material) 12.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "${index + 1}",
            fontSize = 12.sp, fontWeight = FontWeight.Normal,
            color = if (top3) Accent else TextSecondary,
            modifier = Modifier.width(22.dp),
        )
        Text(
            h.word,
            fontSize = 12.sp, color = TextPrimary,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        if (maxScore > 0) {
            val frac = (h.score.toFloat() / maxScore).coerceIn(0.06f, 1f)
            Box(
                Modifier
                    .width((12 + 46 * frac).dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Accent.copy(alpha = if (top3) 0.85f else 0.35f)),
            )
        }
    }
}
