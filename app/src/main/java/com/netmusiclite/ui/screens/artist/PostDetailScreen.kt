package com.netmusiclite.ui.screens.artist

import com.netmusiclite.ui.components.ClassicCommunityCard
import com.netmusiclite.ui.components.CommunityInk
import com.netmusiclite.ui.components.WatchLoading

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import com.netmusiclite.ui.m3e.AdaptiveLazyColumn as LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.netmusiclite.data.ArtistPost
import com.netmusiclite.data.CommentItem
import com.netmusiclite.data.MusicGateway
import com.netmusiclite.ui.components.CenterHint
import com.netmusiclite.ui.components.CircleIconButton
import com.netmusiclite.ui.components.CoverImage
import com.netmusiclite.ui.components.FanRoundActions
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.components.AppNoticeToast
import com.netmusiclite.ui.components.TextInputDialog
import com.netmusiclite.ui.components.rotaryList
import com.netmusiclite.ui.theme.Bg
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.TextSecondary
import com.netmusiclite.ui.theme.authorNameStyle
import com.netmusiclite.ui.theme.messageBodyStyle
import kotlinx.coroutines.launch

 
private const val EVENT_RESOURCE_TYPE = 2

private val HEAD_SCRIM_TOP = Color(0xFF23233A)

object FanPostBus {
    var post: ArtistPost? = null
}

@Composable
fun PostDetailScreen(nav: NavHostController) {
    var post by remember { mutableStateOf(FanPostBus.post) }
    var hot by remember { mutableStateOf<List<CommentItem>>(emptyList()) }
    var latest by remember { mutableStateOf<List<CommentItem>>(emptyList()) }
    var offset by remember { mutableStateOf(0) }
    var endReached by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var inputting by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val threadId = post?.threadId.orEmpty()

     
    fun load(at: Int, replace: Boolean) {
        scope.launch {
            val r = MusicGateway.commentsByThread(threadId, at)
            if (r == null) {
                if (replace) failed = true
                loadingMore = false
                loading = false
                return@launch
            }
            if (replace) hot = r.first
            latest = if (replace) r.second else latest + r.second
            offset = if (replace) r.second.size else offset + r.second.size
            if (r.second.size < 20) endReached = true
            loading = false
            loadingMore = false
        }
    }

    LaunchedEffect(threadId) {
        if (threadId.isEmpty()) {
            loading = false
            failed = true
            return@LaunchedEffect
        }
        load(0, replace = true)
    }

    val endVisible by remember {
        derivedStateOf {
            val info = com.netmusiclite.ui.m3e.listLayoutInfo(listState)
            info.totalItemsCount > 0 &&
                (info.visibleItemsInfo.lastOrNull()?.index ?: -1) >= info.totalItemsCount - 2
        }
    }
    LaunchedEffect(endVisible, latest.size) {
        if (endVisible && !loading && !loadingMore && !endReached && latest.isNotEmpty() && !failed) {
            loadingMore = true
            load(offset, replace = false)
        }
    }
    LaunchedEffect(toast) {
        if (toast != null) {
            kotlinx.coroutines.delay(2200)
            toast = null
        }
    }

     
    fun toggleLike() {
        val p = post ?: return
        if (p.threadId.isEmpty()) {
            android.util.Log.i("LTDiag", "detail like ignored: threadId empty id=${p.id}")
            return
        }
        val target = !p.liked
        // 注意每次从**当前**状态算，不能闭包捕获旧 post（连点会算错计数）
        fun apply(on: Boolean) {
            val cur = post ?: return
            post = cur.copy(
                liked = on,
                likeCount = (cur.likeCount + if (on) 1 else -1).coerceAtLeast(0L),
            )
            FanPostBus.post = post
        }
        apply(target)
        scope.launch {
            val good = runCatching { MusicGateway.likeEvent(p.threadId, target) }.getOrDefault(false)
            android.util.Log.i("LTDiag", "detail like id=${p.id} target=$target ok=$good")
            if (good) toast = if (target) "已点赞" else "已取消赞" else {
                apply(!target)
                "点赞失败，请检查登录态"
            }
        }
    }

     
    fun toggleCommentLike(c: CommentItem, isHot: Boolean) {
        if (c.id <= 0L || threadId.isEmpty()) return
        val target = !c.mine
        fun apply(on: Boolean) {
            fun upd(list: List<CommentItem>) = list.map {
                if (it.id == c.id) it.copy(
                    mine = on,
                    liked = (it.liked + if (on) 1 else -1).coerceAtLeast(0),
                ) else it
            }
            if (isHot) hot = upd(hot) else latest = upd(latest)
        }
        apply(target)
        scope.launch {
            val good = runCatching { MusicGateway.likeComment(threadId, c.id, target) }.getOrDefault(false)
            if (!good) apply(!target)
        }
    }

    fun send(text: String) {
        val p = post ?: return
        sending = true
        scope.launch {
            val good = runCatching {
                MusicGateway.addComment(p.threadId, p.resourceId, EVENT_RESOURCE_TYPE, text)
            }.getOrDefault(false)
            sending = false
            if (good) {
                toast = "评论已发布"
                post = p.copy(commentCount = p.commentCount + 1)
                FanPostBus.post = post
                loading = true
                endReached = false
                load(0, replace = true)
            } else {
                toast = "评论失败，请检查登录态"
            }
        }
    }

    val title = if (post?.author.isNullOrEmpty()) "乐迷团帖子" else "${post?.author}的动态"

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .rotaryList(listState),
            
            //   （m3e 由 NativeList 固定 16dp 侧距 + COMMENTS 模式 4dp 行距；经典此前是 12dp / 6dp）。
            verticalArrangement = Arrangement.spacedBy(4.dp),
            mode = com.netmusiclite.ui.m3e.M3eListMode.COMMENTS,
            safeKeys = setOf("post_title", "head", "nolink", "hot_label", "latest_label", "footer", null),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 16.dp, end = 16.dp, top = if (com.netmusiclite.data.AppearancePrefs.isM3e) 0.dp else 40.dp, bottom = 30.dp,
            ),
        ) {
            if (com.netmusiclite.data.AppearancePrefs.isM3e) item(key = "post_title") {
                androidx.wear.compose.material3.ListHeader(modifier = Modifier.fillMaxWidth()) {
                    androidx.wear.compose.material3.Text(title, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (post == null) {
                item(key = "nolink") { CenterHint("帖子数据已过期\n请返回列表重新进入", Modifier.fillMaxWidth().height(150.dp)) }
            } else {
                item(key = "head") {
                    val p = post
                    if (p != null) {
                        PostHeader(p, onLike = { toggleLike() }, onWrite = { inputting = true })
                    }
                }

                if (loading) {
                    item(key = "cLoading") { WatchLoading(Modifier.fillMaxWidth().height(110.dp)) }
                } else if (failed) {
                    item(key = "cFailed") { CenterHint("评论获取失败\n请检查登录态与网络", Modifier.fillMaxWidth().height(110.dp)) }
                } else {
                    if (hot.isNotEmpty()) {
                        item(key = "hotLabel") { SectionLabel("热门评论") }
                        itemsIndexed(hot, key = { i, _ -> "hot_$i" }) { _, c ->
                            CommentRow(c, true) { toggleCommentLike(c, true) }
                        }
                    }
                    item(key = "latestLabel") {
                        SectionLabel("最新评论 ${if (latest.isEmpty()) "" else "(${latest.size})"}")
                    }
                    itemsIndexed(latest, key = { i, _ -> "latest_$i" }) { _, c ->
                        CommentRow(c, false) { toggleCommentLike(c, false) }
                    }
                    if (latest.isEmpty()) {
                        item(key = "noComment") {
                            CenterHint("还没有人评论，来抢沙发", Modifier.fillMaxWidth().height(100.dp))
                        }
                    }
                    item(key = "footer") {
                        if (sending || loadingMore) WatchLoading(size = 22.dp) else Text(
                            if (endReached) "到底啦" else "",
                            fontSize = 9.sp, color = TextSecondary, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        )
                    }
                }
            }
        }


        if (!com.netmusiclite.data.AppearancePrefs.isM3e) Column(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0f to HEAD_SCRIM_TOP,
                        0.62f to Bg.copy(alpha = 0.86f),
                        1f to Color.Transparent,
                    )
                )
                .padding(top = 7.dp, bottom = 13.dp, start = 46.dp, end = 46.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                title,
                fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextPrimary,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            )
        }

        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp),
        ) {
            AppNoticeToast(toast)
        }
    }

    if (inputting) {
        TextInputDialog(
            title = "写评论",
            
            confirmText = "发送",
            onConfirm = {
                inputting = false
                send(it)
            },
            onDismiss = { inputting = false },
        )
    }
}

 
@Composable
private fun PostHeader(p: ArtistPost, onLike: () -> Unit, onWrite: () -> Unit) {
    if (com.netmusiclite.data.AppearancePrefs.isM3e) {
        com.netmusiclite.ui.m3e.FanPostCard(p, relTime(p.timeMs), true, onLike, onWrite)
        return
    }
    ClassicCommunityCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CoverImage(p.avatarUrl, 30.dp, shape = CircleShape)
            Spacer(Modifier.width(7.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    p.author, fontSize = 13.sp, style = authorNameStyle(CommunityInk.primary),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(relTime(p.timeMs), fontSize = 10.sp, color = CommunityInk.secondary)
            }
        }
        if (p.text.isNotEmpty()) {
            Text(
                p.text, style = messageBodyStyle, fontSize = 13.sp, color = CommunityInk.primary, lineHeight = 18.sp,
                modifier = Modifier.padding(top = 7.dp),
            )
        }
        if (p.images.isNotEmpty()) {
            Column(Modifier.padding(top = 7.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                p.images.take(4).chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        row.forEach { url -> CoverImage(url, 84.dp, shape = RoundedCornerShape(10.dp), musicPlaceholder = false) }
                    }
                }
            }
        }
        
        //   旧版是「心形 + 赞/计数」和「气泡 + 计数」两段图标文字；现在改成同侧（左侧）并排的
        //   两个无文字圆形，右侧「写评论」+ 圆钮不变（经典主题的评论圆圈沿旧行为不可点，只作展示）。
        Row(
            Modifier.fillMaxWidth().padding(top = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FanRoundActions(
                liked = p.liked,
                onLike = onLike,
                onComment = null,
                commentDesc = "评论",
            )
            Spacer(Modifier.weight(1f))
            CircleIconButton(
                AppIcons.Plus, "写评论", onWrite,
                size = 30.dp, iconSize = 14.dp, container = CommunityInk.accent,
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = TextSecondary,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 2.dp),
    )
}

 
@Composable
private fun CommentRow(c: CommentItem, isHot: Boolean, onLike: () -> Unit) {
    
    //   经典主题不再走另一套白卡样式 —— FanCommentCard 内部按主题分流，两套主题同布局同尺寸
    //   （m3e = Wear Card + homeCardSurface，经典 = BgElevated 卡片 + 经典色板，见 FanCards.kt）。
    com.netmusiclite.ui.m3e.FanCommentCard(c, isHot, onLike)
}

 
private fun relTime(raw: Long): String {
    if (raw <= 0L) return ""
    val ms = if (raw in 1L..9_999_999_999L) raw * 1000L else raw
    val d = System.currentTimeMillis() - ms
    return when {
        d < 0L -> ""
        d < 60_000L -> "刚刚"
        d < 3_600_000L -> "${d / 60_000L} 分钟前"
        d < 86_400_000L -> "${d / 3_600_000L} 小时前"
        d < 30L * 86_400_000L -> "${d / 86_400_000L} 天前"
        else -> {
            val c = java.util.Calendar.getInstance()
            c.timeInMillis = ms
            "%d-%02d-%02d".format(
                c.get(java.util.Calendar.YEAR),
                c.get(java.util.Calendar.MONTH) + 1,
                c.get(java.util.Calendar.DAY_OF_MONTH),
            )
        }
    }
}
