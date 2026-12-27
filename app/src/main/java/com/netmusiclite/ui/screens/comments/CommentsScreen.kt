package com.netmusiclite.ui.screens.comments

import com.netmusiclite.data.AppearancePrefs
import com.netmusiclite.ui.components.Pressable
import com.netmusiclite.ui.components.WatchLoading

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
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
import com.netmusiclite.ui.m3e.AdaptiveLazyColumn as LazyColumn
import com.netmusiclite.ui.m3e.M3eListMode
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import kotlinx.coroutines.launch
import com.netmusiclite.data.CommentItem
import com.netmusiclite.data.MusicGateway
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.ui.components.CenterHint
import com.netmusiclite.ui.components.CoverImage
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.components.rotaryList
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.BgElevated
import com.netmusiclite.ui.theme.Gold
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.TextSecondary
import com.netmusiclite.ui.theme.commentAuthorStyle
import com.netmusiclite.ui.theme.messageBodyStyle
import com.netmusiclite.ui.theme.replyText

@Composable
fun CommentsScreen(nav: NavHostController, songId: Long) {
    val song = PlayerEngine.current ?: com.netmusiclite.data.DownloadStore.songOf(songId)
    val threadId = remember(songId) { "R_SO_4_$songId" }
    var hot by remember { mutableStateOf<List<CommentItem>>(emptyList()) }
    var latest by remember { mutableStateOf<List<CommentItem>>(emptyList()) }
    var offset by remember { mutableStateOf(0) }
    var endReached by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    
     
    var expandedId by remember { mutableStateOf<Long?>(null) }
    val repliesMap = remember { mutableStateMapOf<Long, List<CommentItem>>() }
    var replyLoading by remember { mutableStateOf(false) }
    

    val replyHasMore = remember { mutableStateMapOf<Long, Boolean>() }
    val replyCursor = remember { mutableStateMapOf<Long, Long>() }
    var replyMoreLoadingId by remember { mutableStateOf<Long?>(null) }
     
    val replyPageSize = 10

    
    

    val replyCounts = remember { mutableStateMapOf<Long, Int>() }
    LaunchedEffect(songId, hot.size, latest.size) {
        if (failed) return@LaunchedEffect
        val seen = HashSet<Long>()
        for (c in hot + latest) {
            if (c.id <= 0L || !seen.add(c.id)) continue
            if (replyCounts.containsKey(c.id)) continue
            val t = runCatching {
                MusicGateway.commentReplies(threadId, c.id, limit = 1).total
            }.getOrDefault(0)
            replyCounts[c.id] = t
            delay(45)
        }
    }

    LaunchedEffect(songId) {
        val r = MusicGateway.comments(songId, 0)
        if (r == null) failed = true
        else {
            hot = r.first
            latest = r.second
            offset = r.second.size
            if (r.second.size < 20) endReached = true
        }
        loading = false
    }

    // 滚到末尾自动翻页：footer（最后一项）可见即触发。
    // 加载在 rememberCoroutineScope 里跑（不受本 Effect 重启取消影响），
    // loadingMore 用 try/finally 保证必复位——否则滚动中 Effect 被取消会永远卡「加载中」。
    fun loadMore() {
        if (loadingMore || endReached || failed || loading) return
        loadingMore = true
        scope.launch {
            try {
                val r = MusicGateway.comments(songId, offset)
                if (r == null || r.second.isEmpty()) endReached = true
                else {
                    latest = latest + r.second
                    offset += r.second.size
                    if (r.second.size < 20) endReached = true
                }
            } finally {
                loadingMore = false
            }
        }
    }

     
    fun toggleLike(c: CommentItem, isHot: Boolean) {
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
            android.util.Log.i("LTDiag", "comment like id=${c.id} target=$target ok=$good")
            if (!good) apply(!target)
        }
    }

     
    fun toggleReplyLike(mainId: Long, r: CommentItem) {
        if (r.id <= 0L || threadId.isEmpty()) return
        val target = !r.mine
        fun apply(on: Boolean) {
            val cur = repliesMap[mainId] ?: return
            repliesMap[mainId] = cur.map {
                if (it.id == r.id) it.copy(
                    mine = on,
                    liked = (it.liked + if (on) 1 else -1).coerceAtLeast(0),
                ) else it
            }
        }
        apply(target)
        scope.launch {
            val good = runCatching { MusicGateway.likeComment(threadId, r.id, target) }.getOrDefault(false)
            if (!good) apply(!target)
        }
    }

     
    fun toggleReplies(c: CommentItem) {
        if (c.id <= 0L) return
        if (expandedId == c.id) {
            expandedId = null
            return
        }
        expandedId = c.id
        if (repliesMap.containsKey(c.id)) return
        replyLoading = true
        scope.launch {
            try {
                
                //   供下面「加载更多回复」继续翻页（旧实现只拉第一页、状态全丢，
                
                val r = runCatching {
                    MusicGateway.commentReplies(threadId, c.id, limit = replyPageSize)
                }.getOrNull()
                repliesMap[c.id] = r?.items ?: emptyList()
                replyHasMore[c.id] = r?.hasMore == true
                replyCursor[c.id] = r?.nextTime ?: 0L
                
                // 之后入口就显示准确条数而不是笼统的「回复」
                val total = r?.total ?: 0
                if (total > 0) {
                    replyCounts[c.id] = total   // 同时进缓存，主动补齐的循环就不会再问这条
                    if (total != c.replyCount) {
                        fun patch(list: List<CommentItem>) = list.map {
                            if (it.id == c.id) it.copy(replyCount = total) else it
                        }
                        hot = patch(hot)
                        latest = patch(latest)
                    }
                }
            } finally {
                replyLoading = false
            }
        }
    }

    

    fun loadMoreReplies(c: CommentItem) {
        if (c.id <= 0L) return
        if (replyMoreLoadingId != null) return          // 同一时刻只翻一个楼，连点会被忽略
        if (replyHasMore[c.id] != true) return
        val cursor = replyCursor[c.id] ?: 0L
        replyMoreLoadingId = c.id
        scope.launch {
            try {
                val r = runCatching {
                    MusicGateway.commentReplies(threadId, c.id, limit = replyPageSize, time = cursor)
                }.getOrNull()
                if (r != null) {
                    val merged = (repliesMap[c.id].orEmpty() + r.items).distinctBy { it.id }
                    repliesMap[c.id] = merged
                    replyHasMore[c.id] = r.hasMore
                    replyCursor[c.id] = r.nextTime
                    val total = r.total
                    if (total > 0) {
                        replyCounts[c.id] = total
                        fun patch(list: List<CommentItem>) = list.map {
                            if (it.id == c.id) it.copy(replyCount = total) else it
                        }
                        hot = patch(hot)
                        latest = patch(latest)
                    }
                }
            } finally {
                replyMoreLoadingId = null
            }
        }
    }

    val endVisible by remember {
        derivedStateOf {
            val info = com.netmusiclite.ui.m3e.listLayoutInfo(listState)
            info.totalItemsCount > 0 &&
                (info.visibleItemsInfo.lastOrNull()?.index ?: -1) >= info.totalItemsCount - 2
        }
    }
    LaunchedEffect(endVisible, latest.size) {
        if (endVisible && !loading && !loadingMore && !endReached && latest.isNotEmpty()) loadMore()
    }

    Box(
        Modifier
            .fillMaxSize()
            .rotaryList(listState),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            
            //   左右 16dp 侧距（m3e 由 NativeList 的对称安全内距固定为 16dp）、顶 20 / 底 10、行距 4dp
            //   （经典此前是 0 侧距 + 卡外再包 10dp、顶 28 / 底 36、行距 8dp）。
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 10.dp),
            mode = M3eListMode.COMMENTS,
            safeKeys = setOf("hot_label", "latest_label", "footer", null),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp),
        ) {
            if (loading) {
                item { WatchLoading(Modifier.fillMaxWidth().height(160.dp)) }
            } else if (failed) {
                item { CenterHint("评论获取失败\n请检查登录态与网络", Modifier.fillMaxWidth().height(160.dp)) }
            } else {
                if (hot.isNotEmpty()) {
                    item(key = "hot_label") { SectionLabel("热门评论") }
                    itemsIndexed(
                        hot,
                        key = { i, _ -> "hot_$i" },
                        contentType = { _, _ -> "hot" },
                    ) { _, c ->
                        CommentRow(
                            c = c, isHot = true,
                            expanded = expandedId == c.id,
                            replies = repliesMap[c.id].orEmpty(),
                            replyLoading = replyLoading && expandedId == c.id,
                            replyCount = maxOf(replyCounts[c.id] ?: 0, c.replyCount),
                            replyHasMore = replyHasMore[c.id] == true,
                            replyMoreLoading = replyMoreLoadingId == c.id,
                            onLoadMoreReplies = { loadMoreReplies(c) },
                            onLike = { toggleLike(c, true) },
                            onToggleReplies = { toggleReplies(c) },
                            onReplyLike = { r -> toggleReplyLike(c.id, r) },
                        )
                    }
                    item(key = "latest_label") { SectionLabel("最新评论 (${latest.size})") }
                }
                itemsIndexed(
                    latest,
                    key = { i, _ -> "latest_$i" },
                    contentType = { _, _ -> "latest" },
                ) { _, c ->
                    CommentRow(
                        c = c, isHot = false,
                        expanded = expandedId == c.id,
                        replies = repliesMap[c.id].orEmpty(),
                        replyLoading = replyLoading && expandedId == c.id,
                        replyCount = maxOf(replyCounts[c.id] ?: 0, c.replyCount),
                        replyHasMore = replyHasMore[c.id] == true,
                        replyMoreLoading = replyMoreLoadingId == c.id,
                        onLoadMoreReplies = { loadMoreReplies(c) },
                        onLike = { toggleLike(c, false) },
                        onToggleReplies = { toggleReplies(c) },
                        onReplyLike = { r -> toggleReplyLike(c.id, r) },
                    )
                }
                if (endReached && latest.isEmpty()) {
                    item { CenterHint("还没有评论", Modifier.fillMaxWidth().height(120.dp)) }
                }
                item(key = "footer") {
                    if (loadingMore) WatchLoading(size = 22.dp) else Text(
                        if (endReached) "到底啦" else "",
                        fontSize = 9.sp, color = TextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextSecondary,
        modifier = Modifier.padding(horizontal = 22.dp, vertical = 4.dp),
    )
}

@Composable
internal fun CommentRow(
    c: CommentItem,
    isHot: Boolean,
    expanded: Boolean,
    replies: List<CommentItem>,
    replyLoading: Boolean,
     
    replyCount: Int,
     
    replyHasMore: Boolean,
     
    replyMoreLoading: Boolean,
    onLoadMoreReplies: () -> Unit,
    onLike: () -> Unit,
    onToggleReplies: () -> Unit,
    onReplyLike: (CommentItem) -> Unit,
) {
    
    //   两套主题共用同一套行样式 —— 卡片 20dp 圆角、13×10 内距、正文 14sp/20sp、操作键无底
    //   （6×3 内距、图标 12dp）、整卡可点展开 / 收起回复；只有容器材质与色板随主题走：
    //    · m3e：Wear Card + homeCardSurface()（带列表形变 transformation）；
    //    · 经典：BgElevated 卡片（与 m3e 卡片观感对齐：深色 ≈ #16161A / 浅色白卡），
    //      文字 / 图标用经典主题的同一组语义色（TextPrimary / TextSecondary / Accent / Gold）。
    val primary = TextPrimary
    val secondary = TextSecondary
    val accent = Accent
    val gold = Gold
    val body: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().copyBodyOnHold(c.content)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoverImage(c.avatar, 30.dp, shape = CircleShape)
                Spacer(Modifier.width(6.dp))
                Column(Modifier.weight(1f)) {
                    Text(c.user, style = commentAuthorStyle(primary), fontSize = 14.sp, lineHeight = 17.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(c.time, style = messageBodyStyle, fontSize = 10.sp, lineHeight = 13.sp, color = secondary)
                }
                if (isHot) {
                    Text(
                        "热评", fontSize = 9.sp, color = gold, fontWeight = FontWeight.Normal,
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(gold.copy(alpha = 0.12f))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
            Spacer(Modifier.height(7.dp))
            Text(
                replyText(c.replyToUser, c.content, accent, commentAuthorStyle(accent)), style = messageBodyStyle,
                fontSize = 14.sp, color = primary, lineHeight = 20.sp,
            )

            // 操作行：赞（SVG 心形）+ 回复（SVG 气泡，点开二级）
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onLike,
                        )
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (c.mine) AppIcons.HeartFill else AppIcons.Heart,
                        contentDescription = if (c.mine) "取消赞" else "点赞",
                        tint = if (c.mine) accent else secondary,
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("${c.liked}", fontSize = 11.sp, color = if (c.mine) accent else secondary)
                }
                
                

                

                Spacer(Modifier.width(12.dp))
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onToggleReplies,
                        )
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        AppIcons.CommentIc,
                        contentDescription = "回复",
                        tint = if (expanded) accent else secondary,
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        when {
                            expanded -> "收起"
                            

                            replyCount > 0 -> "$replyCount 条回复"
                            else -> "回复"
                        },
                        fontSize = 9.sp, color = if (expanded) accent else secondary,
                    )
                }
            }

            // 二级回复列表（就地展开，缩进 + 浅底表示从属关系）
            if (expanded) {
                when {
                    replies.isEmpty() && replyLoading -> WatchLoading(size = 20.dp)
                    replies.isEmpty() -> Text(
                        "暂无回复", fontSize = 9.sp, color = secondary,
                        modifier = Modifier.padding(start = 26.dp, top = 4.dp),
                    )
                    else -> Column(Modifier.padding(start = 12.dp, top = 1.dp)) {
                        replies.forEach { r -> ReplyRow(r) { onReplyLike(r) } }
                        

                        if (replyHasMore) {
                            if (replyMoreLoading) WatchLoading(size = 20.dp) else Text(
                                "加载更多回复" +
                                    (replyCount - replies.size).takeIf { it > 0 }?.let { "（还有 $it 条）" }.orEmpty(),
                                fontSize = 9.sp, color = accent,
                                modifier = Modifier
                                    .padding(start = 14.dp, top = 5.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(accent.copy(alpha = 0.10f))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        enabled = !replyMoreLoading,
                                        onClick = onLoadMoreReplies,
                                    )
                                    .padding(horizontal = 9.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
        }
    }
    if (AppearancePrefs.isM3e) {
        androidx.wear.compose.material3.Card(
            onClick = onToggleReplies,
            colors = androidx.wear.compose.material3.CardDefaults.cardColors(containerColor = com.netmusiclite.ui.m3e.homeCardSurface()),
            modifier = Modifier.fillMaxWidth(),
            transformation = com.netmusiclite.ui.m3e.LocalItemTransformation.current,
            shape = RoundedCornerShape(20.dp),
            contentPadding = PaddingValues(horizontal = 13.dp, vertical = 10.dp),
        ) { body() }
    } else {
        Pressable(
            onClick = onToggleReplies,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(BgElevated),
        ) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp)) { body() }
        }
    }
}

 
@Composable
private fun ReplyRow(r: CommentItem, onLike: () -> Unit) {
    val primary = TextPrimary
    val secondary = TextSecondary
    val accent = Accent
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            // 回复行弱底：跟随主题（深色主题→白 5%，浅色主题→黑 5%）
            .background(primary.copy(alpha = 0.05f))
            .copyBodyOnHold(r.content)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.Top,
    ) {
        CoverImage(r.avatar, 28.dp, shape = CircleShape)
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(r.user, style = commentAuthorStyle(primary), fontSize = 13.sp, lineHeight = 16.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(r.time, style = messageBodyStyle, fontSize = 10.sp, lineHeight = 13.sp, color = secondary)
                }
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onLike,
                        )
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (r.mine) AppIcons.HeartFill else AppIcons.Heart,
                        contentDescription = if (r.mine) "取消赞" else "点赞",
                        tint = if (r.mine) accent else secondary,
                        modifier = Modifier.size(10.dp),
                    )
                    if (r.liked > 0) {
                        Spacer(Modifier.width(3.dp))
                        Text(
                            "${r.liked}", fontSize = 11.sp,
                            color = if (r.mine) accent else secondary,
                        )
                    }
                }
            }
            Text(
                replyText(r.replyToUser, r.content, accent, commentAuthorStyle(accent)), style = messageBodyStyle,
                fontSize = 13.sp, color = primary, lineHeight = 18.sp,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun Modifier.copyBodyOnHold(body: String): Modifier {
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    return pointerInput(body, clipboard) {
        detectTapGestures(onLongPress = { clipboard.setText(AnnotatedString(body)) })
    }
}
