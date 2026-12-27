package com.netmusiclite.ui.screens.search

import com.netmusiclite.ui.components.rememberMusicListState
import com.netmusiclite.ui.components.rememberListValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.netmusiclite.ui.nav.LocalClassicIsPreviewLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.clickable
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
import com.netmusiclite.ui.m3e.AdaptiveLazyColumn as LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateMapOf
import androidx.navigation.NavHostController
import com.netmusiclite.data.DownloadStore
import com.netmusiclite.data.MusicGateway
import com.netmusiclite.data.PageCache
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.Song
import com.netmusiclite.ui.components.AlbumCardRow
import com.netmusiclite.ui.components.ArtistHeader
import com.netmusiclite.ui.components.FadingCover
import com.netmusiclite.ui.components.WatchLoading
import com.netmusiclite.ui.components.CenterHint
import com.netmusiclite.ui.components.CircleSvgButton
import com.netmusiclite.ui.components.CircleSvgButtonFilled
import com.netmusiclite.ui.components.CircularSideProgress
import com.netmusiclite.ui.components.DownloadSelectionBar
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.components.SongRow
import com.netmusiclite.ui.components.sinkFromCenter
import com.netmusiclite.ui.components.rotaryList
import com.netmusiclite.ui.components.estimateProgress
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.nav.NavMotionKind
import com.netmusiclite.ui.nav.NavMotionSpec
import com.netmusiclite.ui.nav.navigateWithMotion
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.screenBg
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@Composable
fun ArtistScreen(
    nav: NavHostController,
    artistId: Long,
) {
    val cached = remember(artistId) { PageCache.cachedArtistBundle(artistId) }
    var artist by remember { mutableStateOf(cached?.first) }
    var loading by remember(artistId) { mutableStateOf(cached == null) }
    var albums by remember { mutableStateOf(cached?.second.orEmpty()) }
    var tab by rememberListValue("artist_tab", 0)
    var following by remember { mutableStateOf(cached?.third ?: false) }
    val preview = LocalClassicIsPreviewLayer.current
    val pages = viewModel<ArtistPages>()
    var toast by remember { mutableStateOf<String?>(null) }
    val selected = remember { mutableStateMapOf<Long, Song>() }
    val scope = rememberCoroutineScope()
    val listState = rememberMusicListState()

    
    //   「歌曲列表左划切到专辑」的手势（AppNav 里挂的 onSwipeLeft 一并拿掉）。
    //   现在点「歌曲 / 专辑」文字就是原地直接换内容：没有位移、没有缩放、没有淡入淡出。
    fun switchTab(target: Int) {
        if (target != tab) tab = target
    }

    LaunchedEffect(artistId) {
        if (preview || cached != null) return@LaunchedEffect
        // 走 PageCache：进过一次的艺人页吃会话缓存 —— 从专辑详情返回时不重拉、列表不闪
        // 「加载中/暂无专辑」（与专辑详情/歌单详情同款缓存策略）。关注态一并缓存，
        // 页内点关注/取消时由 setArtistFollowing 写穿（见下），返回不会闪旧值。
        PageCache.artistBundle(artistId)?.let { (p, al, f) ->
            artist = p
            albums = al
            following = f
        }
        loading = false
    }
    if (loading) {
        WatchLoading(Modifier.fillMaxSize())
        return
    }

    var newest by rememberListValue("artist_newest", false)
    val first = if (newest) null else artist?.firstPage
    // 分页结果随艺人导航条目保留。仅恢复偏移会被第一页的长度截断。
    val saved = remember(artistId, newest) { pages.snapshot?.takeIf { it.newest == newest } }
    var songs by remember(artistId, newest) {
        mutableStateOf(saved?.songs ?: if (newest) emptyList() else artist?.songs.orEmpty().distinctBy { it.id })
    }
    var nextPage by remember(artistId, newest) { mutableStateOf(saved?.nextPage ?: if (first == null) 0 else 1) }
    var hasMore by remember(artistId, newest) { mutableStateOf(saved?.hasMore ?: first?.more ?: true) }
    var failed by remember(artistId, newest) { mutableStateOf(false) }
    var requestPage by remember(artistId, newest) { mutableStateOf(nextPage == 0) }
    if (!preview) androidx.compose.runtime.SideEffect {
        pages.snapshot = ArtistPages.Snapshot(newest, songs, nextPage, hasMore)
    }
    LaunchedEffect(artistId, newest, requestPage) {
        if (preview || !requestPage) return@LaunchedEffect
        val page = try {
            MusicGateway.artistSongPage(artistId, newest, nextPage)
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (_: Exception) { null }
        if (page == null) {
            failed = true
        } else {
            val previous = if (nextPage == 0) emptyList() else songs
            val merged = (previous + page.songs).distinctBy { it.id }
            hasMore = page.more && merged.size > previous.size
            songs = merged
            nextPage++
        }
        requestPage = false
    }
    val hasFanGroup = artist != null && !false
    val selectMode = selected.isNotEmpty()

    LaunchedEffect(toast) {
        if (toast != null) { kotlinx.coroutines.delay(2200); toast = null }
    }

    Box(Modifier.fillMaxSize().background(screenBg()).rotaryList(listState)) {
        
        //   根因：m3e 列表（NativeList）默认横向安全内距 9dp/16dp、顶部取 ScreenScaffold 的
        //   TimeText 内距，头图 item 被一起收窄 ⇒ 左右各露一条页面底色、顶部还有一道空带。
        //   edgeToEdge = 列表内容通宽（横向 0 / 顶部 0），头图铺满圆屏到 y=0；
        //   正文（歌曲行 / 专辑卡 / Tab）自己在下面补 16dp 水平内距，避开圆屏弧区。
        
        //   本页**保留 WEAR 形变（堆叠）**；只用 safeKeys 让头图与 Tab 行不参与形变 ——
        //   它们是不消费 SurfaceTransformation 的复合内容，形变只会压缩它们的占位高度、
        
        //   歌曲卡 / 专辑卡是 Material 组件，形变时内容与占位同步缩放，不会互相遮盖。
        val edgeToEdge = com.netmusiclite.data.AppearancePrefs.isM3e
        val contentInset = if (edgeToEdge) 16.dp else 0.dp
        val avatarUrl = artist?.artist?.avatarUrl
        FadingCover(avatarUrl, listState)
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = 90.dp),
            edgeToEdge = edgeToEdge,
            safeKeys = setOf("header", "tabs", "song_sort", "dl_hint", "songs_next"),
            
        ) {
            item(key = "header") {
                ArtistHeader(
                    title = artist?.artist?.name ?: "艺人信息获取失败",
                    subtitle = "${songs.size} 首歌曲 · ${albums.size} 张专辑",
                    height = 178.dp,
                    avatarUrl = avatarUrl,
                    actions = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (following) {
                                CircleSvgButtonFilled(AppIcons.HeartFill, size = 44.dp) {
                                    following = false
                                    PageCache.setArtistFollowing(artistId, false)
                                    scope.launch {

                                        val okUn = runCatching { MusicGateway.artistSub(artistId, false) }.getOrDefault(false)
                                        if (!okUn) {
                                            following = true
                                            PageCache.setArtistFollowing(artistId, true)
                                            toast = "取消关注失败，请重试"
                                        }
                                    }
                                }
                            } else {
                                CircleSvgButton(AppIcons.Heart, contentDesc = "关注", size = 44.dp) {
                                    following = true
                                    PageCache.setArtistFollowing(artistId, true)
                                    scope.launch {
                                        val okSub = runCatching { MusicGateway.artistSub(artistId, true) }.getOrDefault(false)
                                        if (!okSub) {
                                            following = false
                                            PageCache.setArtistFollowing(artistId, false)
                                            toast = "关注失败，请重试"
                                        }
                                    }
                                }
                            }

                            if (hasFanGroup) {
                                CircleSvgButton(
                                    AppIcons.Note, contentDesc = "乐迷团", size = 44.dp,
                                    container = Accent, tint = com.netmusiclite.ui.theme.OnAccent,
                                    navMotionKind = NavMotionKind.Circle,
                                ) {
                                    nav.navigateWithMotion("artist_fans/$artistId")
                                }
                            }
                        }
                    },
                )
            }
            item(key = "tabs") {
                Row(
                    Modifier.fillMaxWidth().sinkFromCenter().padding(top = 12.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    TabLabel("歌曲", tab == 0) { switchTab(0) }
                    Spacer(Modifier.height(0.dp).padding(horizontal = 14.dp))
                    TabLabel("专辑", tab == 1) { switchTab(1) }
                }
            }
            if (tab == 0) {
                item(key = "song_sort") {
                    SongOrderRow(newest) { newest = !newest }
                }
                if (selectMode) {
                    item(key = "dl_hint") {
                        Text(
                            "已选 ${selected.size} 首 · 点底部按钮下载",
                            fontSize = 9.sp, color = TextSecondary,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
                itemsIndexed(songs, key = { _, s -> s.id }, contentType = { _, _ -> "song" }) { i, song ->
                    
                    // 离屏幕横向中线越远的歌曲，缩放越小、越暗（中央一首最大最亮）。
                    // 歌曲行是通宽平铺样式，在行外包一层做图层变换即可；不动 SongRow 本体，
                    // 搜索/历史/歌单等同样用 SongRow 的页面不受影响。
                    Box(Modifier.sinkFromCenter().padding(horizontal = contentInset)) {
                        SongRow(
                            song = song,
                            isCurrent = PlayerEngine.current?.id == song.id,
                            selected = selected.containsKey(song.id),
                            selectMode = selectMode,
                            onClick = {
                                if (selectMode) {
                                    if (selected.containsKey(song.id)) selected.remove(song.id) else selected[song.id] = song
                                } else {
                                    PlayerEngine.playQueue(songs, i)
                                    nav.navigateWithMotion(Routes.PLAYER, NavMotionSpec(NavMotionKind.Pill))
                                }
                            },
                            onLongClick = {
                                if (selected.containsKey(song.id)) selected.remove(song.id) else selected[song.id] = song
                            },
                        )
                    }
                }
                if (hasMore) {
                    item(key = "songs_next") {
                        if (failed) {
                            Text("加载失败，点按重试", color = TextSecondary, fontSize = 11.sp,
                                modifier = Modifier.fillMaxWidth().clickable { failed = false; requestPage = true }.padding(12.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        } else {
                            LaunchedEffect(nextPage, newest) { requestPage = true }
                            WatchLoading(Modifier.fillMaxWidth().height(46.dp))
                        }
                    }
                } else if (songs.isEmpty()) {
                    item { CenterHint("暂无歌曲", Modifier.fillMaxWidth().height(100.dp)) }
                }
            } else {
                if (albums.isEmpty()) {
                    item { CenterHint("暂无专辑", Modifier.fillMaxWidth().height(160.dp)) }
                } else {
                    itemsIndexed(albums.sortedByDescending { it.publishTime }, key = { _, a -> a.id }, contentType = { _, _ -> "album" }) { _, album ->
                        
                        // 越小越淡，中央一张最大最亮。AlbumCardRow 本体不动，只在外面套一层图层变换。
                        Box(Modifier.sinkFromCenter().padding(horizontal = contentInset)) {
                            AlbumCardRow(album) {
                                nav.navigateWithMotion(
                                    Routes.albumDetail(album.id),
                                    NavMotionSpec(NavMotionKind.Pill),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (selectMode) {
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp)) {
                DownloadSelectionBar(
                    count = selected.size,
                    onDownload = {
                        val list = selected.values.filter { it.id > 0 && DownloadStore.states[it.id] != 2 }
                        if (list.isEmpty()) {
                            toast = "所选歌曲均已下载"
                            selected.clear()
                            return@DownloadSelectionBar
                        }
                        
                        com.netmusiclite.ui.components.DownloadStartNotice.show(list.size, null)
                        DownloadStore.enqueue(list) { okN, failN, reasons ->
                            toast = when {
                                failN == 0 -> "已下载 $okN 首，到本地音乐查看"
                                okN == 0 -> "下载失败：$reasons"
                                else -> "成功 $okN 首；失败 $failN 首（$reasons）"
                            }
                            selected.clear()
                        }
                    },
                    onClear = { selected.clear() },
                )
            }
        }

        val artistProgress by remember(tab, songs.size, albums.size) {
            derivedStateOf {
                val total = listState.layoutInfo.totalItemsCount
                estimateProgress(listState, total.coerceAtLeast(2)).coerceIn(0.15f, 1f)
            }
        }
        CircularSideProgress(progress = { artistProgress }, modifier = Modifier.fillMaxSize())
        toast?.let {
            Box(Modifier.align(Alignment.Center)) {
                val shown = com.netmusiclite.data.ReasonCode.decorate(it) ?: it
                Text(shown, fontSize = 11.sp, color = Color.White,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xCC2B2B33))
                        .padding(horizontal = 16.dp, vertical = 7.dp))
            }
        }
    }
}

@Composable
private fun SongOrderRow(newest: Boolean, onToggle: () -> Unit) {
    val labelSize = 11.sp
    val iconSize = with(LocalDensity.current) { labelSize.toDp() }
    val ink = TextPrimary
    Row(
        modifier = Modifier.fillMaxWidth().sinkFromCenter().padding(end = 20.dp),
        horizontalArrangement = Arrangement.End,
    ) {
        Row(
            modifier = Modifier.clip(RoundedCornerShape(50))
                .clickable(onClickLabel = if (newest) "按热度排序" else "按发布时间排序", onClick = onToggle)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Canvas(Modifier.size(iconSize)) {
                repeat(3) { line ->
                    val y = size.height * (0.14f + line * 0.36f)
                    val length = 0.95f - (if (newest) 2 - line else line) * 0.25f
                    drawLine(ink, Offset(0f, y), Offset(size.width * length, y), 0.9.dp.toPx(), StrokeCap.Round)
                }
            }
            Text(if (newest) "按发布时间" else "按热度", color = ink, fontSize = labelSize, maxLines = 1)
        }
    }
}

@Composable
private fun TabLabel(text: String, active: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text, fontSize = if (active) 13.sp else 11.sp,
            fontWeight = FontWeight.Normal,
            color = if (active) TextPrimary else TextSecondary,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 4.dp),
        )
    }
}

internal class ArtistPages : androidx.lifecycle.ViewModel() {
    data class Snapshot(val newest: Boolean, val songs: List<Song>, val nextPage: Int, val hasMore: Boolean)
    var snapshot: Snapshot? = null
}
