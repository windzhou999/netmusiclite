package com.netmusiclite.ui.m3e

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.netmusiclite.ui.screens.player.FloatingLyrics
import com.netmusiclite.ui.components.WatchLoading

import com.netmusiclite.ui.components.pressStretch

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.wear.compose.material3.*
import com.netmusiclite.data.*
import com.netmusiclite.ui.screens.player.LyricsPronunciationState
import com.netmusiclite.ui.components.PressMotion
import com.netmusiclite.ui.components.TextInputDialog
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.nav.navigateWithMotion
import com.netmusiclite.ui.nav.popBackStackSafely
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun M3eMore(nav: NavHostController) {
    val song = PlayerEngine.current
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(song?.id) {
        song?.let { LyricsPronunciationState.ensureAvailable(context, it) }
    }
    val mode = PlayerEngine.playMode
    val epoch = SessionStore.epoch
    val loggedIn = epoch >= 0 && SessionStore.loggedIn
    var message by remember { mutableStateOf<String?>(null) }
    val downloading = song != null && DownloadStore.states[song.id] == 1
    val downloaded = song != null && DownloadStore.states[song.id] == 2
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        FloatingLyrics.enabled = Settings.canDrawOverlays(context)
        message = if (FloatingLyrics.enabled) "退出应用后显示歌词" else "需要允许在其他应用上层显示"
    }
    M3eList(title = "更多") {
        item(key = "mode") {
            PlayerActionButton(mode.label, when (mode) {
                PlayMode.SHUFFLE -> Icons.Rounded.Shuffle
                PlayMode.SINGLE -> Icons.Rounded.RepeatOne
                PlayMode.HEART -> Icons.Rounded.Favorite
                else -> Icons.Rounded.Repeat
            }) {
                val next = mode.next()
                

                

                if (next == PlayMode.HEART && !loggedIn) PlayerEngine.setMode(PlayMode.LOOP)
                else PlayerEngine.setMode(next)
            }
        }
        item(key = "floatingLyrics") {
            MoreActionSurface { interactions ->
                SwitchButton(
                    checked = FloatingLyrics.enabled,
                    onCheckedChange = { checked ->
                        if (!checked || Settings.canDrawOverlays(context)) {
                            FloatingLyrics.enabled = checked
                            if (checked) message = "退出应用后显示歌词"
                        } else {
                            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:" + context.packageName))
                            runCatching { permission.launch(intent) }.recoverCatching {
                                permission.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
                            }.onFailure { message = "请在手表设置中授予悬浮窗权限" }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    interactionSource = interactions,
                    transformation = LocalItemTransformation.current,
                    label = { Text("悬浮窗歌词", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                )
            }
        }
        item(key = "download") {
            PlayerActionButton(when { downloaded -> "已下载"; downloading -> "下载中…"; else -> "下载" },
                Icons.Rounded.Download, enabled = song != null && song.id > 0 && !downloaded) {
                song?.let {
                    when {
                        DownloadStore.states[it.id] == 1 -> message = "正在下载中"
                        DownloadStore.pendingCopy().any { pending -> pending.id == it.id } -> message = "已在下载队列"
                        else -> { DownloadStore.enqueue(listOf(it)); message = "开始下载" }
                    }
                }
            }
        }
        if (song != null && LyricsPronunciationState.hasData(song.id)) {
            item(key = "pronunciation") {
                MoreActionSurface { interactions ->
                    SwitchButton(
                        checked = LyricsPronunciationState.enabled,
                        onCheckedChange = { LyricsPronunciationState.enabled = it },
                        modifier = Modifier.fillMaxWidth(),
                        interactionSource = interactions,
                        transformation = LocalItemTransformation.current,
                        label = { Text("开启发音", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                    )
                }
            }
        }
        item(key = "queue") { PlayerActionButton("播放列表", Icons.Rounded.QueueMusic) { nav.navigateWithMotion(Routes.QUEUE) } }
        item(key = "sleep") { PlayerActionButton("睡眠定时", Icons.Rounded.Bedtime) { nav.navigateWithMotion(Routes.SLEEP_TIMER) } }
        if (loggedIn) {
            item(key = "collect") { PlayerActionButton("收藏到歌单", Icons.Rounded.LibraryAdd, enabled = song != null && song.id > 0) { nav.navigateWithMotion(Routes.COLLECT) } }
        }
        item(key = "share") {
            PlayerActionButton("分享", Icons.Rounded.Share, enabled = song != null && song.id > 0) {
                nav.navigateWithMotion(Routes.SHARE_PICK)
            }
        }
    }
    PlayerMessage(message) { message = null }
}

@Composable
private fun MoreActionSurface(content: @Composable (MutableInteractionSource) -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = PressMotion.targetScale(pressed),
        animationSpec = PressMotion.spec(pressed),
        label = "moreActionPress",
    )
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val buttonWidth = ((maxWidth - 22.dp) * 1.10f).coerceIn(0.dp, maxWidth)
        Box(Modifier.width(buttonWidth).graphicsLayer {
            scaleX = scale.coerceAtMost(1f)
            scaleY = scaleX
        }) {
            content(interactions)
        }
    }
}

@Composable
private fun PlayerActionButton(title: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) {
    MoreActionSurface { interactions ->
        Button(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            interactionSource = interactions,
            transformation = LocalItemTransformation.current,
            icon = { Icon(icon, null) },
            label = { Text(title, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
        )
    }
}

@Composable
private fun CollectActionButton(title: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp).pressStretch(enabled = enabled), enabled = enabled,
        transformation = LocalItemTransformation.current, icon = { Icon(icon, null) },
        label = { Text(title, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) })
}

@Composable
fun M3eSleepTimer() {
    M3eList(title = "睡眠定时") {
        itemsIndexed(SleepMode.entries, key = { _, mode -> mode.name }) { _, mode ->
            val selected = SleepTimer.mode == mode
            RadioButton(selected = selected, onSelect = { SleepTimer.start(mode) },
                modifier = Modifier.fillMaxWidth().pressStretch(), transformation = LocalItemTransformation.current,
                secondaryLabel = if (selected && mode != SleepMode.OFF) ({
                    Text(if (mode == SleepMode.END_OF_SONG) "播完暂停" else {
                        val sec = SleepTimer.remainingSec
                        "${sec / 60}:${(sec % 60).toString().padStart(2, '0')}"
                    }, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                }) else null, label = { Text(mode.label, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) })
        }
    }
}

@Composable
fun M3eQueue(nav: NavHostController) {
    val queue = PlayerEngine.queue
    
    //   m3e 的真实滚动在 TransformingLazyColumnState 上，经典 state 是空挂的 —— 定位必须等
    //   NativeList 把原生状态注册进来后再做（见 adaptiveScrollToItemWhenReady）。
    //   列表首项是列表头（title = "播放列表" → NativeList 自动插 "m3e-heading"），
    //   所以歌曲下标要 +1；rememberViewport = false 关掉位置记忆，避免与本次定位抢滚动。
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val targetIndex = PlayerEngine.index
    LaunchedEffect(Unit) {
        if (targetIndex !in queue.indices) return@LaunchedEffect
        listState.adaptiveScrollToItemWhenReady(targetIndex + 1)
    }
    M3eList(title = "播放列表", state = listState, rememberViewport = false) {
        if (queue.isEmpty()) item(key = "empty") {
            Text("队列为空", modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp), textAlign = TextAlign.Center)
        }
        itemsIndexed(queue, key = { index, song -> "q$index-${song.id}" }) { index, song ->
            M3eSongCard(song, onClick = { playFromQueue(nav, index) },
                isCurrent = index == PlayerEngine.index)
        }
    }
}

private fun playFromQueue(nav: NavHostController, index: Int) {
    PlayerEngine.playAt(index)
    if (!nav.popBackStackSafely(Routes.PLAYER, false)) {
        nav.navigateWithMotion(Routes.PLAYER)
    }
}

@Composable
fun M3eCollect() {
    val epoch = SessionStore.epoch
    val loggedIn = epoch >= 0 && SessionStore.loggedIn
    var playlists by remember { mutableStateOf(emptyList<PlaylistItem>()) }
    var loaded by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    suspend fun load() {
        failed = false
        val result = runCatching { PageCache.userPlaylists(SessionStore.uid).filter { it.isMine && it.specialType != 5 } }
        result.onSuccess { playlists = it }.onFailure { failed = true }
        loaded = true
    }
    LaunchedEffect(loggedIn) { if (loggedIn) load() }
    M3eList(title = "收藏到歌单") {
        if (!loggedIn) item { Text("请先登录账号", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }
        else {
            item(key = "create") { CollectActionButton("新建歌单", Icons.Rounded.Add) { creating = true } }
            if (!loaded) item { WatchLoading(Modifier.fillMaxWidth().height(48.dp), size = 24.dp) }
            else if (failed) item { CollectActionButton("重试加载歌单", Icons.Rounded.Refresh) { scope.launch { load() } } }
            else if (playlists.isEmpty()) item { Text("暂无可收藏的歌单", modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp), textAlign = TextAlign.Center) }
            itemsIndexed(playlists, key = { _, playlist -> playlist.id }) { _, playlist ->
                CollectActionButton(playlist.name, Icons.Rounded.PlaylistAdd) {
                    val songId = PlayerEngine.current?.id
                    if (songId == null || songId <= 0) message = "没有可收藏的歌曲"
                    else scope.launch {
                        

                        val outcome = runCatching { MusicGateway.addToPlaylist(playlist.id, songId) }
                            .getOrDefault(MusicGateway.PlaylistEditOutcome.FAILED)
                        if (outcome != MusicGateway.PlaylistEditOutcome.FAILED) {
                            PageCache.invalidatePlaylistDetail(playlist.id)
                            PageCache.invalidatePlaylists()
                        }
                        message = when (outcome) {
                            MusicGateway.PlaylistEditOutcome.APPLIED -> "已收藏到「${playlist.name}」"
                            MusicGateway.PlaylistEditOutcome.ALREADY -> "「${playlist.name}」里已经有这首歌了"
                            MusicGateway.PlaylistEditOutcome.FAILED -> "收藏失败"
                        }
                    }
                }
            }
        }
    }
    
    if (creating) TextInputDialog(title = "新建歌单", onConfirm = { name ->
        creating = false
        scope.launch {
            val id = runCatching { MusicGateway.createPlaylist(name) }.getOrNull()
            if (id == null) message = "创建失败"
            else { PageCache.invalidatePlaylists(); load(); message = "已创建「$name」" }
        }
    }, onDismiss = { creating = false })
    PlayerMessage(message) { message = null }
}

@Composable
private fun PlayerMessage(message: String?, onDismiss: () -> Unit) {
    LaunchedEffect(message) {
        if (message != null) {
            delay(1800)
            onDismiss()
        }
    }
    ConfirmationDialog(visible = message != null, onDismissRequest = onDismiss,
        text = {
            
            Text(com.netmusiclite.data.ReasonCode.decorate(message).orEmpty(), maxLines = 3, textAlign = TextAlign.Center)
        }) {
        Icon(Icons.Rounded.Info, null, modifier = Modifier.size(ConfirmationDialogDefaults.SmallIconSize))
    }
}
