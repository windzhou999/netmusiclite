package com.netmusiclite.ui.screens.player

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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.netmusiclite.ui.m3e.AdaptiveLazyColumn as LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.netmusiclite.ui.components.WatchLoading
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.navigation.NavHostController
import com.netmusiclite.data.MusicGateway
import com.netmusiclite.data.PageCache
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.SessionStore
import com.netmusiclite.data.SleepMode
import com.netmusiclite.data.SleepTimer
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.components.StackedCardList
import com.netmusiclite.ui.components.StackedSongCard
import com.netmusiclite.ui.components.TextInputDialog
import com.netmusiclite.ui.components.rotaryList
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.nav.popBackStackSafely
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.screenBg
import com.netmusiclite.ui.theme.SurfaceGlass
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.PlayTextSecondary
import com.netmusiclite.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ================= 睡眠定时（模式选择 + 实时倒计时） =================

@Composable
fun SleepTimerScreen(nav: NavHostController) {
    if (com.netmusiclite.data.AppearancePrefs.isM3e) {
        com.netmusiclite.ui.m3e.M3eSleepTimer()
        return
    }
    val current = SleepTimer.mode
    StackedCardList(title = "睡眠定时", progressTotal = SleepMode.entries.size) {
        itemsIndexed(SleepMode.entries, key = { _, m -> m.name }, contentType = { _, _ -> "sleep" }) { _, m ->
            com.netmusiclite.ui.components.StackedCard(onClick = {
                SleepTimer.start(m)
            }) {
                Text(
                    m.label,
                    fontSize = 12.sp,
                    color = if (current == m) Accent else TextPrimary,
                    fontWeight = FontWeight.Normal,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                if (current == m) {
                    SleepCountdownLabel(fontSize = 9.sp)
                    Icon(
                        AppIcons.Check, null,
                        tint = Accent,
                        modifier = Modifier.padding(horizontal = 16.dp).size(14.dp),
                    )
                }
            }
        }
    }
}

 
@Composable
fun SleepCountdownLabel(
    fontSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier,
) {
    val mode = SleepTimer.mode
    val text = when {
        mode == SleepMode.OFF -> ""
        mode == SleepMode.END_OF_SONG -> "播完暂停"
        else -> {
            val m = SleepTimer.remainingSec / 60
            val s = SleepTimer.remainingSec % 60
            "%d:%02d".format(m, s)
        }
    }
    if (text.isNotEmpty()) {
        // 播放组作用域内跟随明暗对调（作用域外 = 原 TextSecondary）
        Text(text, fontSize = fontSize, color = PlayTextSecondary, modifier = modifier)
    }
}

// ================= 列表播放（当前队列，歌曲行卡片堆叠） =================

@Composable
fun QueueScreen(nav: NavHostController) {
    if (com.netmusiclite.data.AppearancePrefs.isM3e) {
        com.netmusiclite.ui.m3e.M3eQueue(nav)
        return
    }
    val queue = PlayerEngine.queue
    val currentId = PlayerEngine.current?.id
    

    val listState = rememberLazyListState()
    val targetIndex = PlayerEngine.index
    LaunchedEffect(Unit) {
        if (targetIndex !in queue.indices) return@LaunchedEffect
        if (listState.firstVisibleItemIndex == targetIndex && listState.firstVisibleItemScrollOffset == 0) {
            return@LaunchedEffect
        }
        listState.requestScrollToItem(targetIndex)
        androidx.compose.runtime.withFrameNanos { }
        if (listState.layoutInfo.visibleItemsInfo.none { it.index == targetIndex }) {
            listState.scrollToItem(targetIndex)
        }
    }
    StackedCardList(
        title = "列表播放", progressTotal = queue.size, cardHeight = 56.dp,
        state = listState, rememberViewport = false,
    ) {
        if (queue.isEmpty()) {
            item(key = "empty") {
                Text("队列为空", fontSize = 11.sp, color = TextSecondary,
                    modifier = Modifier.fillMaxWidth().padding(top = 140.dp), textAlign = TextAlign.Center)
            }
        } else {
            
            //   重复 id（旧版「下一首播放」会复制一份、房间同步也可能回重复项），
            //   LazyColumn 直接抛 IllegalArgumentException 让整页崩溃。复合键恒唯一。
            itemsIndexed(queue, key = { i, s -> "q$i-${s.id}" }, contentType = { _, _ -> "song" }) { i, s ->
                StackedSongCard(song = s, isCurrent = s.id == currentId, onClick = {
                    PlayerEngine.playAt(i)
                    nav.popBackStackSafely() // 回到播放页
                })
            }
        }
    }
}

// ================= 收藏到歌单（新建 + 列表） =================

@Composable
fun CollectScreen(nav: NavHostController) {
    if (com.netmusiclite.data.AppearancePrefs.isM3e) {
        com.netmusiclite.ui.m3e.M3eCollect()
        return
    }
    var playlists by remember { mutableStateOf<List<com.netmusiclite.data.PlaylistItem>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var showCreate by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        
        playlists = PageCache.userPlaylists(SessionStore.uid)
            .filter { it.isMine && it.specialType != 5 }
        loaded = true
    }
    LaunchedEffect(toast) { if (toast != null) { delay(1800); toast = null } }

    Box(Modifier.fillMaxSize().background(screenBg()).rotaryList(listState)) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "收藏到歌单",
                fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary,
                modifier = Modifier.padding(top = 6.dp),
            )
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(horizontal = 34.dp)
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(50))
                    .background(SurfaceGlass)
                    .clickable { showCreate = true }
                    .padding(horizontal = 13.dp),
            ) {
                Icon(AppIcons.Plus, null, tint = Accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("新建歌单", fontSize = 11.sp, color = TextPrimary)
            }
            Spacer(Modifier.height(6.dp))
            // 余下整屏都给歌单
            LazyColumn(Modifier.weight(1f), state = listState, horizontalAlignment = Alignment.CenterHorizontally) {
                if (!loaded) {
                    item(key = "loading") { WatchLoading(Modifier.fillMaxWidth().padding(vertical = 20.dp)) }
                } else if (playlists.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            "还没有歌单\n点上方「新建歌单」创建一个",
                            fontSize = 10.sp, color = TextSecondary, lineHeight = 15.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
                        )
                    }
                }
                itemsIndexed(playlists, key = { _, p -> p.id }, contentType = { _, _ -> "playlist" }) { _, pl ->
                    Text(
                        pl.name,
                        fontSize = 11.sp, color = TextPrimary,
                        modifier = Modifier
                            .padding(horizontal = 34.dp, vertical = 4.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                            .background(SurfaceGlass)
                            .clickable {
                                val sid = PlayerEngine.current?.id
                                if (sid == null) {
                                    toast = "没有正在播放的歌曲"
                                } else scope.launch {
                                    

                                    val outcome = MusicGateway.addToPlaylist(pl.id, sid)
                                    if (outcome != MusicGateway.PlaylistEditOutcome.FAILED) {
                                        PageCache.invalidatePlaylistDetail(pl.id)
                                        PageCache.invalidatePlaylists()
                                    }
                                    toast = when (outcome) {
                                        MusicGateway.PlaylistEditOutcome.APPLIED -> "已收藏到「${pl.name}」"
                                        MusicGateway.PlaylistEditOutcome.ALREADY -> "「${pl.name}」里已经有这首歌了"
                                        MusicGateway.PlaylistEditOutcome.FAILED -> "收藏失败"
                                    }
                                }
                            }
                            .padding(horizontal = 13.dp, vertical = 9.dp),
                        maxLines = 1,
                    )
                }
            }
        }

        if (showCreate) {
            TextInputDialog(
                title = "新建歌单",
                
                onConfirm = { name ->
                    showCreate = false
                    scope.launch {
                        val id = MusicGateway.createPlaylist(name)
                        if (id != null) {
                            toast = "已创建「$name」"
                            PageCache.invalidatePlaylists()
                            playlists = PageCache.userPlaylists(SessionStore.uid)
                                .filter { it.isMine && it.specialType != 5 }
                        } else toast = "创建失败"
                    }
                },
                onDismiss = { showCreate = false },
            )
        }
        toast?.let { msg ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                
                val shown = com.netmusiclite.data.ReasonCode.decorate(msg) ?: msg
                Text(shown, fontSize = 11.sp, color = Color.White,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xCC2B2B33))
                        .padding(horizontal = 16.dp, vertical = 7.dp))
            }
        }
    }
}
