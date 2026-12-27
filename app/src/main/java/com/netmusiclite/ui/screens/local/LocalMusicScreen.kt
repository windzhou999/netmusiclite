package com.netmusiclite.ui.screens.local

import com.netmusiclite.ui.components.rememberMusicListState
import com.netmusiclite.ui.components.rememberListValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.netmusiclite.ui.nav.LocalClassicIsPreviewLayer
import com.netmusiclite.ui.components.WatchLoading

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.netmusiclite.data.DownloadStore
import com.netmusiclite.data.ImportStore
import com.netmusiclite.data.LocalMusic
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.Song
import com.netmusiclite.data.SongQuery
import com.netmusiclite.ui.components.CenterHint
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.TextSecondary
import com.netmusiclite.ui.theme.TextTertiary
import com.netmusiclite.ui.components.ListFilterCard
import com.netmusiclite.ui.components.MediaPermissions
import com.netmusiclite.ui.components.rememberAliasAwareSongs
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.components.StackedIconCard
import com.netmusiclite.ui.components.SelectionDeleteCircles
import com.netmusiclite.ui.components.StackedCard
import com.netmusiclite.ui.components.StackedCardList
import com.netmusiclite.ui.components.StackedSongCard
import com.netmusiclite.ui.components.SongCover
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.nav.NavMotionKind
import com.netmusiclite.ui.nav.NavMotionSpec
import com.netmusiclite.ui.nav.navigateWithMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun LocalMusicScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val snapshot = viewModel<LocalSongsSnapshot>()
    val preview = LocalClassicIsPreviewLayer.current
    var songs by remember { mutableStateOf(snapshot.songs.orEmpty()) }
    var loading by remember { mutableStateOf(snapshot.songs == null) }
    if (!preview && !loading) androidx.compose.runtime.SideEffect { snapshot.songs = songs }
    var toast by remember { mutableStateOf<String?>(null) }
    val selected = remember { mutableStateMapOf<Long, Song>() }
    val selectMode = selected.isNotEmpty()

    // 下载状态变化（0→1→2）即重扫，让刚下载完的歌立刻出现
    val dlTick by remember {
        derivedStateOf { DownloadStore.states.values.sumOf { it } + DownloadStore.states.size }
    }

    suspend fun rescan() {
        songs = LocalMusic.scan(ctx)
        loading = false
        
        //   扫描完成后在**后台**把每首本地歌的歌词查找跑一遍（旁挂 .lrc / 内嵌帧），
        //   结果记进 LocalLyricStore 的 memo —— 之后进歌词页秒出，查找成本不再落在
        //   打开歌词页那一刻。read 自带 memo 检查：查过的歌这里零成本跳过，只有新增 /
        //   未查过的才真正读文件；全程 IO 线程，不与本页任何 UI 状态交互。
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.netmusiclite.data.LocalLyricStore.warmup(ctx, songs)
        }
    }
    LaunchedEffect(dlTick) { if (!preview) rescan() }
    LaunchedEffect(toast) { if (toast != null) { delay(3500); toast = null } }

    
    //   媒体库查询会**静默返回空**（queryMediaStore 里的 runCatching 吞掉了异常）——
    //   列表看起来就像「之前导入的歌全没了」。这里显式检测权限，缺失时在列表顶部给出
    //   可点的授权卡片，授权成功后立刻重扫，不必退出重进。
    val audioPerm = remember { MediaPermissions.audio() }
    var permOk by remember { mutableStateOf(MediaPermissions.granted(ctx, audioPerm)) }
    val permScope = rememberCoroutineScope()
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { ok ->
        permOk = ok
        if (ok) permScope.launch { rescan() }
        else toast = "没有音频读取权限，只能看到应用内下载与导入的歌曲"
    }

    
    // 本页「导入本地音乐」卡片改为导航进入该页。
    fun deleteSelected() {
        val downloaded = selected.values.filter { DownloadStore.songOf(it.id) != null }
        val importedIds = selected.keys.filter { ImportStore.isImported(ctx, it) }
        // 媒体库扫描来的系统文件不属于应用资产：既删不了文件，也无「移出列表」的意义
        val skipped = selected.size - downloaded.size - importedIds.size
        downloaded.forEach { DownloadStore.delete(it.id) }
        ImportStore.remove(ctx, importedIds)
        val removedIds = downloaded.map { it.id }.toSet() + importedIds
        songs = songs.filterNot { it.id in removedIds }
        selected.clear()
        toast = when {
            removedIds.isEmpty() -> "仅支持删除应用内下载或导入的歌曲"
            skipped > 0 -> "已移除 ${removedIds.size} 首；$skipped 首为系统媒体文件不可移除"
            else -> "已移除 ${removedIds.size} 首"
        }
    }

    Box(Modifier.fillMaxSize()) {
        val n = songs.size
        
        //   筛选词与「歌曲 / 歌单」栏目都必须跨导航返回保留 —— 旧版用 remember，
        //   从二级页（LocalGroupScreen）返回时页面重建，栏目直接掉回「歌曲」、筛选被清空，
        //   列表位置记忆（ListViewportRestorer）也随之对不上条目，看起来就是「退出后回到顶部」。
        var filter by rememberListValue("filter", "")
        
        //   「歌单」视图 = 一级菜单只显示歌曲在的歌单，点进去（二级页 LocalGroupScreen）才是完整歌曲。
        var viewMode by rememberListValue("local_mode", "song")
        
        val visible = rememberAliasAwareSongs(songs, filter)
        // 一级分组的数据：过滤后按「来源歌单 → 无来源按专辑兜底」归类（见 groupLocalSongs）；
        // 下载完成（dlTick）与来源表变化（sourceVersion）都要重算
        val srcVer = DownloadStore.sourceVersion
        val groups = remember(visible, dlTick, srcVer) { groupLocalSongs(visible) }
        StackedCardList(
            state = rememberMusicListState(),
            title = "本地音乐",
            // 权限缺失时列表里多一张授权卡（见上方 permLauncher 说明）；
            // 歌单视图的条目数按「一级分组数」算，不再按歌曲数（进度弧才准）
            progressTotal = (if (viewMode == "playlist") groups.size else n) + if (permOk) 4 else 5,
            cardHeight = 56.dp,
            horizontalInsetPx = 10,
        ) {
            
            //   用户看到的就是「歌全没了」——给一个当场就能恢复的入口，而不是让人以为数据丢了。
            if (!permOk) {
                item(key = "perm") {
                    StackedIconCard(
                        title = "需要音频读取权限",
                        subtitle = "点此授权后重新扫描设备音乐",
                        icon = AppIcons.Refresh,
                        iconTint = Accent,
                        navMotionKind = NavMotionKind.Pill,
                        onClick = { permLauncher.launch(audioPerm) },
                    )
                }
            }
            
            //   排在下载管理之上，是列表第一条；点击进入内置导入页（扫描/多选/单选，见 ImportLocalScreen），
            //   权限在点「扫描本地音乐」那一刻申请，不在进页时弹窗。
            item(key = "import") {
                StackedIconCard(
                    title = "导入本地音乐",
                    subtitle = "扫描设备歌曲，选择后仅在本页显示",
                    icon = AppIcons.Plus,
                    iconTint = Accent,
                    navMotionKind = NavMotionKind.Pill,
                    onClick = { nav.navigateWithMotion(Routes.LOCAL_IMPORT) },
                )
            }
            item(key = "dl_mgr") {
                StackedIconCard(
                    title = "下载管理",
                    subtitle = dlSummaryLine(),
                    icon = AppIcons.Download,
                    iconTint = Accent,
                    navMotionKind = NavMotionKind.Pill,
                    onClick = { nav.navigateWithMotion(Routes.DOWNLOAD_MGR) },
                )
            }
            if (com.netmusiclite.data.AppearancePrefs.isM3e) {
                // 顶部压缩时相邻条目的缩放中心不同。让切换栏和搜索框共用一次变换和固定间距。
                item(key = "view_mode") {
                    com.netmusiclite.ui.m3e.M3eTransformingItem(Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            DownloadViewToggle(viewMode) { viewMode = it }
                            ListFilterCard(query = filter, onQuery = { filter = it })
                        }
                    }
                }
            } else {
                item(key = "view_mode") { DownloadViewToggle(viewMode) { viewMode = it } }
                item(key = "filter") { ListFilterCard(query = filter, onQuery = { filter = it }) }
            }
            if (loading) {
                item { WatchLoading(Modifier.fillMaxWidth().height(240.dp)) }
            } else if (songs.isEmpty()) {
                item { CenterHint("设备上没有本地音乐\n下载的歌曲会出现在这里", Modifier.fillMaxWidth().height(240.dp)) }
            } else if (viewMode == "playlist") {
                
                //   卡上只给名字/类型/首数/最新下载时间；点卡进二级页看这个歌单里的完整歌曲列表。
                groups.forEach { group ->
                    item(key = "grp_${group.key}") { GroupCard(group) { nav.navigateWithMotion(Routes.localGroup(group.key), NavMotionSpec(NavMotionKind.Pill)) } }
                }
                if (groups.isEmpty()) {
                    item { CenterHint("没有匹配的歌单", Modifier.fillMaxWidth().height(200.dp)) }
                }
            } else {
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
                                PlayerEngine.playQueue(visible, i)
                                nav.navigateWithMotion(Routes.PLAYER, NavMotionSpec(NavMotionKind.Pill))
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
            SelectionDeleteCircles(
                count = selected.size,
                onDelete = { deleteSelected() },
                onCancel = { selected.clear() },
                selectAll = {
                    songs.forEach { selected[it.id] = it }
                },
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
        if (toast != null) {
            Box(Modifier.align(Alignment.Center)) {
                Text(
                    
                    com.netmusiclite.data.ReasonCode.decorate(toast) ?: toast!!,
                    fontSize = 11.sp, color = Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xCC2B2B33))
                        .padding(horizontal = 16.dp, vertical = 7.dp),
                )
            }
        }
    }
}

 
@Composable
private fun dlSummaryLine(): String {
    val dl = DownloadStore.currentDownload != null
    val pd = DownloadStore.pendingQueue.size
    val fl = DownloadStore.failed.size
    if (!dl && pd == 0 && fl == 0) return "没有进行中的任务"
    return listOfNotNull(
        if (dl) "下载中 1" else null,
        if (pd > 0) "排队 $pd" else null,
        if (fl > 0) "失败 $fl" else null,
    ).joinToString(" · ")
}

@Composable
private fun DownloadViewToggle(mode: String, onChange: (String) -> Unit) {
    if (com.netmusiclite.data.AppearancePrefs.isM3e) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf("song" to "歌曲", "playlist" to "歌单").forEach { (key, label) ->
                val selected = mode == key
                val labelContent: @Composable () -> Unit = {
                    androidx.wear.compose.material3.Text(
                        label,
                        style = androidx.wear.compose.material3.MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                val shape = Modifier.weight(1f).height(32.dp)
                val padding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                if (selected) {
                    androidx.wear.compose.material3.Button(
                        onClick = { onChange(key) },
                        modifier = shape,
                        contentPadding = padding,
                        content = { labelContent() },
                    )
                } else {
                    androidx.wear.compose.material3.FilledTonalButton(
                        onClick = { onChange(key) },
                        modifier = shape,
                        contentPadding = padding,
                        content = { labelContent() },
                    )
                }
            }
        }
    } else {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf("song" to "歌曲", "playlist" to "歌单").forEach { (key, label) ->
                val selected = mode == key
                Box(
                    Modifier
                        .weight(1f)
                        .background(if (selected) Accent else com.netmusiclite.ui.theme.SurfaceStrong, RoundedCornerShape(50))
                        .clickable { onChange(key) }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label, fontSize = 10.sp,
                        color = if (selected) com.netmusiclite.ui.theme.OnAccent else TextSecondary,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupCard(group: LocalGroup, onClick: () -> Unit) {
    val latestText = groupTimeText(group.latest)
    StackedCard(height = 50.dp, onClick = onClick, navMotionKind = NavMotionKind.Pill) {
        SongCover(group.songs.first(), 32.dp, shape = RoundedCornerShape(8.dp))
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(
                group.name, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = TextPrimary,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                buildString {
                    append(group.kind.label).append(" · ").append(group.songs.size).append(" 首")
                    if (latestText.isNotEmpty()) append(" · 最新下载 ").append(latestText)
                },
                fontSize = 8.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(6.dp))
        Icon(AppIcons.ChevronRight, null, tint = TextTertiary, modifier = Modifier.size(14.dp))
    }
}

// 仅随本次导航条目存活。返回首帧沿用上次扫描结果，随后再合并文件变化。
internal class LocalSongsSnapshot : androidx.lifecycle.ViewModel() {
    var songs: List<Song>? = null
}
