package com.netmusiclite.ui.screens.library

import com.netmusiclite.ui.components.WatchLoading

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.netmusiclite.data.AppearancePrefs
import com.netmusiclite.data.CloudSong
import com.netmusiclite.data.MusicGateway
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.SessionStore
import com.netmusiclite.ui.components.CenterHint
import com.netmusiclite.ui.components.ListFilterCard
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.components.SongCover
import com.netmusiclite.ui.components.SongRow
import com.netmusiclite.ui.components.StackedCard
import com.netmusiclite.ui.components.StackedCardList
import com.netmusiclite.ui.m3e.M3eList
import com.netmusiclite.ui.m3e.M3eTransformingItem
import com.netmusiclite.ui.nav.NavMotionKind
import com.netmusiclite.ui.nav.NavMotionSpec
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.nav.navigateWithMotion
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.TextSecondary
import com.netmusiclite.ui.theme.TextTertiary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun CloudSongsScreen(nav: NavHostController) {
    var items by remember { mutableStateOf<List<CloudSong>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var hasMore by remember { mutableStateOf(false) }
    var cursor by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableStateOf(0) }
    var toast by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        val page = runCatching { MusicGateway.cloudSongs(null) }.getOrNull()
        if (page == null || page.code != 200) failed = true
        page?.let { items = it.songs; hasMore = it.hasMore; cursor = it.cursor }
        loading = false
    }
    LaunchedEffect(toast) { if (toast != null) { delay(3500); toast = null } }

    fun loadMore() {
        if (loadingMore || !hasMore) return
        loadingMore = true
        scope.launch {
            // v3 用 cursor；v1 兜底用 offset（cursor 为 null 也可继续翻页）
            val page = runCatching { MusicGateway.cloudSongs(cursor, offset) }.getOrNull()
            page?.let { p ->
                items = items + p.songs
                hasMore = p.hasMore
                cursor = p.cursor
                offset = p.nextOffset ?: offset
            }
            loadingMore = false
        }
    }

    val visibleItems = remember(items, filter) {
        val f = filter.trim()
        if (f.isEmpty()) items
        else items.filter { cs ->
            cs.song.title.contains(f, true) || cs.song.artist.contains(f, true) ||
                cs.song.album.contains(f, true) || cs.song.aliases.any { it.contains(f, true) }
        }
    }

    fun playAt(i: Int) {
        if (visibleItems.isEmpty()) return
        PlayerEngine.playQueue(visibleItems.map { it.song }, i)
        nav.navigateWithMotion(Routes.PLAYER, NavMotionSpec(NavMotionKind.Pill))
    }

    Box(Modifier.fillMaxSize()) {
        if (AppearancePrefs.isM3e) {
            M3eList(title = "我的云盘") {
                item(key = "filter") { ListFilterCard(query = filter, onQuery = { filter = it }) }
                when {
                    loading -> item(key = "cloud_loading") {
                        M3eTransformingItem(Modifier.fillMaxWidth()) {
                            WatchLoading(Modifier.fillMaxWidth().padding(14.dp))
                        }
                    }
                    failed && items.isEmpty() -> item(key = "cloud_failed") {
                        M3eTransformingItem(Modifier.fillMaxWidth()) {
                            androidx.wear.compose.material3.Text(
                                com.netmusiclite.data.ReasonCode.decorate("云盘获取失败，请检查登录态与网络")
                                    ?: "云盘获取失败，请检查登录态与网络",
                                style = androidx.wear.compose.material3.MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                            )
                        }
                    }
                    items.isEmpty() -> item(key = "cloud_empty") {
                        M3eTransformingItem(Modifier.fillMaxWidth()) {
                            androidx.wear.compose.material3.Text(
                                "云盘还是空的",
                                style = androidx.wear.compose.material3.MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                            )
                        }
                    }
                    else -> {
                        itemsIndexed(
                            visibleItems,
                            key = { i, cs -> if (cs.pcId > 0L) "pc_${cs.pcId}" else "s_${cs.song.id}_$i" },
                            contentType = { _, _ -> "song" },
                        ) { i, cs ->
                            SongRow(
                                song = cs.song,
                                isCurrent = PlayerEngine.current?.id == cs.song.id,
                                onClick = { playAt(i) },
                                trailing = { CloudHeart(cs) { toast = it } },
                            )
                        }
                        if (hasMore) item(key = "cloud_more") {
                            M3eTransformingItem(Modifier.fillMaxWidth()) {
                                androidx.wear.compose.material3.Button(
                                    onClick = { loadMore() },
                                    enabled = !loadingMore,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                                ) {
                                    if (loadingMore) WatchLoading(size = 22.dp)
                                    else androidx.wear.compose.material3.Text("加载更多（已加载 ${items.size} 首）")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            StackedCardList(title = "我的云盘", progressTotal = items.size + 2, cardHeight = 56.dp, horizontalInsetPx = 10) {
                item(key = "filter") { ListFilterCard(query = filter, onQuery = { filter = it }) }
                when {
                    loading -> item { WatchLoading(Modifier.fillMaxWidth().height(240.dp)) }
                    failed && items.isEmpty() -> item { CenterHint("云盘获取失败\n请检查登录态与网络", Modifier.fillMaxWidth().height(240.dp)) }
                    items.isEmpty() -> item { CenterHint("云盘还是空的", Modifier.fillMaxWidth().height(240.dp)) }
                    else -> {
                        itemsIndexed(
                            visibleItems,
                            key = { i, cs -> if (cs.pcId > 0L) "pc_${cs.pcId}" else "s_${cs.song.id}_$i" },
                            contentType = { _, _ -> "song" },
                        ) { i, cs ->
                            val isCurrent = PlayerEngine.current?.id == cs.song.id
                            StackedCard(
                                onClick = { playAt(i) },
                                height = 56.dp,
                                contentPadding = PaddingValues(horizontal = 13.dp),
                            ) {
                                SongCover(cs.song, 38.dp, shape = RoundedCornerShape(8.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        cs.song.title,
                                        fontSize = 12.sp,
                                        color = if (isCurrent) Accent else TextPrimary,
                                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        listOf(cs.song.artist, cs.song.album)
                                            .filter { it.isNotBlank() }.joinToString(" · "),
                                        fontSize = 9.sp, color = TextSecondary,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                CloudHeart(cs) { toast = it }
                            }
                        }
                        if (hasMore) item(key = "cloud_more") {
                            StackedCard(onClick = { loadMore() }, height = 46.dp) {
                                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                    if (loadingMore) WatchLoading(size = 22.dp) else Text(
                                        "加载更多（已加载 ${items.size} 首）",
                                        fontSize = 11.sp, color = TextSecondary, maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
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

 
@Composable
private fun CloudHeart(cs: CloudSong, onToast: (String) -> Unit) {
    val liked = cs.song.id in PlayerEngine.likedIds
    
    //   手指落在图标外几像素就穿透到整行（点收藏变成播歌）。这里给红心一个 36dp 的
    //   独立命中盒：盒内全部归收藏、盒外才归行点击，图标仍 20dp 不变。
    Box(
        modifier = Modifier
            .size(36.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                if (!SessionStore.loggedIn) { onToast("请先登录"); return@clickable }
                PlayerEngine.toggleLike(cs.song, cloudUserId = cs.cloudUserId) { ok ->
                    onToast(
                        if (!ok) "收藏失败，请稍后重试"
                        else if (cs.song.id in PlayerEngine.likedIds) "已收藏到「我喜欢」"
                        else "已取消收藏"
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (liked) AppIcons.HeartFill else AppIcons.Heart,
            contentDescription = if (liked) "取消收藏" else "收藏到我喜欢",
            tint = if (liked) Accent else TextTertiary,
            modifier = Modifier.size(20.dp),
        )
    }
}
