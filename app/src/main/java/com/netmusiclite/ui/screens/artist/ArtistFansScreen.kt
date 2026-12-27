package com.netmusiclite.ui.screens.artist

import androidx.compose.foundation.layout.Box
import com.netmusiclite.ui.components.ClassicCommunityCard
import com.netmusiclite.ui.components.FanRoundActions
import com.netmusiclite.ui.components.WatchLoading

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import com.netmusiclite.ui.m3e.AdaptiveLazyColumn as LazyColumn
import com.netmusiclite.ui.m3e.M3eListMode
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.netmusiclite.data.ArtistPost
import com.netmusiclite.data.MusicGateway
import com.netmusiclite.ui.components.CenterHint
import com.netmusiclite.ui.components.CoverImage
import com.netmusiclite.ui.components.rotaryList
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.nav.NavMotionKind
import com.netmusiclite.ui.nav.NavMotionSpec
import com.netmusiclite.ui.nav.navigateWithMotion
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.TextSecondary
import com.netmusiclite.ui.theme.authorNameStyle
import com.netmusiclite.ui.theme.messageBodyStyle
import com.netmusiclite.ui.components.CommunityInk
import kotlinx.coroutines.launch

private const val PAGE = 30

 
private const val FIRST_TARGET = 18

 
private val FAN_HEADER_SHADOW = TextStyle(
    shadow = Shadow(
        color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f),
        offset = Offset(0f, 1f),
        blurRadius = 6f,
    )
)

@Composable
fun ArtistFansScreen(nav: NavHostController, artistId: Long) {
    var artist by remember { mutableStateOf<MusicGateway.ArtistPage?>(null) }
    var posts by remember { mutableStateOf<List<ArtistPost>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var endReached by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var reloadTick by remember { mutableStateOf(0) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(artistId) {
        artist = runCatching { MusicGateway.artistHot(artistId) }.getOrNull()
    }

    LaunchedEffect(artistId, reloadTick) {
        loading = true
        failed = false
        endReached = false
        posts = emptyList()
        val first = MusicGateway.artistDynamic(artistId, PAGE, restart = true)
        if (first == null) {
            failed = true
            loading = false
            return@LaunchedEffect
        }
        posts = first.posts
        endReached = !first.hasMore
        loading = false
        // 后台续拉：补到一屏够滚为止（每次 1 页），不阻塞首帧。
        // 与触底续拉共用 loadingMore 旗标串行化 —— 两条路都在推进同一个游标，
        // 并发跑会各拿一次同 lasttime，白拉一页（列表靠 id 去重，但体验上白等）。
        var guard = 0
        while (!endReached && posts.size < FIRST_TARGET && guard < 6) {
            if (loadingMore) {
                kotlinx.coroutines.delay(200)
                continue
            }
            loadingMore = true
            try {
                val r = MusicGateway.artistDynamic(artistId, PAGE) ?: break
                val fresh = r.posts.filter { p -> posts.none { it.id == p.id } }
                if (fresh.isNotEmpty()) posts = posts + fresh
                endReached = !r.hasMore
                if (fresh.isEmpty()) break
            } finally {
                loadingMore = false
            }
            guard++
        }
    }

     
    fun loadMore() {
        if (loadingMore || endReached || failed || loading) return
        loadingMore = true
        scope.launch {
            try {
                var guard = 0
                while (!endReached && guard < 2) {
                    guard++
                    val r = MusicGateway.artistDynamic(artistId, PAGE) ?: break
                    val fresh = r.posts.filter { p -> posts.none { it.id == p.id } }
                    if (fresh.isNotEmpty()) posts = posts + fresh
                    endReached = !r.hasMore
                    if (fresh.isEmpty()) break
                }
            } finally {
                loadingMore = false
            }
        }
    }

     
    fun toggleLike(p: ArtistPost) {
        if (p.threadId.isEmpty()) {
            android.util.Log.i(
                "LTDiag",
                "like tap ignored: threadId empty id=${p.id} rid=${p.resourceId}",
            )
            return
        }
        val target = !p.liked
        fun apply(on: Boolean) {
            posts = posts.map {
                if (it.id != p.id) it
                else it.copy(
                    liked = on,
                    likeCount = (it.likeCount + if (on) 1 else -1).coerceAtLeast(0L),
                )
            }
        }
        apply(target)
        scope.launch {
            val good = runCatching { MusicGateway.likeEvent(p.threadId, target) }.getOrDefault(false)
            android.util.Log.i("LTDiag", "like tap id=${p.id} target=$target ok=$good")
            if (!good) apply(!target)
        }
    }

    val endVisible by remember {
        derivedStateOf {
            val info = com.netmusiclite.ui.m3e.listLayoutInfo(listState)
            info.totalItemsCount > 0 &&
                (info.visibleItemsInfo.lastOrNull()?.index ?: -1) >= info.totalItemsCount - 2
        }
    }
    LaunchedEffect(endVisible, posts.size) {
        if (endVisible && !loading && !loadingMore && !endReached && posts.isNotEmpty()) loadMore()
    }

    Box(
        Modifier
            .fillMaxSize()
            .rotaryList(listState),
    ) {
        // 视口半高：卡片离中线越远越「立起来」，滚到中线时回正平铺
        
        val headerFadePx = with(LocalDensity.current) { 46.dp.toPx() }
        val headerFade by remember {
            derivedStateOf {
                val off = if (com.netmusiclite.ui.m3e.listFirstIndex(listState) == 0)
                    com.netmusiclite.ui.m3e.listFirstOffset(listState).toFloat() else headerFadePx
                (1f - off / headerFadePx).coerceIn(0f, 1f)
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(if (com.netmusiclite.data.AppearancePrefs.isM3e) 3.dp else 8.dp),
            contentPadding = if (com.netmusiclite.data.AppearancePrefs.isM3e) PaddingValues(bottom = 26.dp)
                else PaddingValues(start = 10.dp, end = 10.dp, top = 46.dp, bottom = 34.dp),
            
            //   走 SINK = 不压缩 item 占位高度（禁掉条目互相挤压/遮盖的「堆叠」），
            //   也不给 Material 组件形变；下沉由列表项层统一做（缩放 + 变暗，不改布局）。
            mode = M3eListMode.COMMENTS,
            safeKeys = setOf("fan_header", "empty", "failed", "loading", "footer"),
        ) {
            if (com.netmusiclite.data.AppearancePrefs.isM3e) item(key = "fan_header") {
                androidx.wear.compose.material3.ListHeader(modifier = Modifier.fillMaxWidth()) {
                    androidx.wear.compose.material3.Text(artist?.artist?.name?.let { "$it · 乐迷团" } ?: "乐迷团",
                        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            when {
                loading -> item(key = "loading") {
                    WatchLoading(Modifier.fillMaxWidth().height(140.dp))
                }
                failed -> item(key = "failed") {
                    CenterHint(
                        "乐迷团动态获取失败\n点此重试",
                        Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { reloadTick++ },
                    )
                }
                posts.isEmpty() -> item(key = "empty") {

                    val more = !endReached
                    CenterHint(
                        if (more) "这一批没有可显示的动态\n点此继续加载" else "这位艺人暂时还没有乐迷团动态",
                        Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { if (more) loadMore() },
                    )
                }
                else -> {
                    items(posts, key = { it.id }) { p ->
                        PostCard(
                            p,
                            onLike = { toggleLike(p) },
                            onOpen = {
                                FanPostBus.post = p
                                nav.navigateWithMotion(Routes.FAN_POST, NavMotionSpec(NavMotionKind.Pill))
                            },
                        )
                    }
                    item(key = "footer") {
                        if (loadingMore) WatchLoading(size = 22.dp) else Text(
                            if (endReached) "没有更多了" else "",
                            fontSize = 9.sp, color = TextSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        )
                    }
                }
            }
        }

        
        // 整体随列表滑动进度淡出（滚过顶部留白即消失），文字自带轻投影，落在任何内容上都清晰。
        if (!com.netmusiclite.data.AppearancePrefs.isM3e) Column(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .graphicsLayer { alpha = headerFade }
                .padding(top = 5.dp, bottom = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "乐迷团",
                fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary,
                textAlign = TextAlign.Center, style = FAN_HEADER_SHADOW,
            )
            Text(
                artist?.artist?.name ?: "艺人主页",
                fontSize = 9.sp, color = TextSecondary,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                style = FAN_HEADER_SHADOW,
                modifier = Modifier.padding(horizontal = 54.dp),
            )
        }
    }
}

@Composable
private fun PostCard(p: ArtistPost, onLike: () -> Unit, onOpen: () -> Unit) {
    if (com.netmusiclite.data.AppearancePrefs.isM3e) {
        com.netmusiclite.ui.m3e.FanPostCard(p, agoText(p.timeMs), false, onLike, onOpen)
        return
    }
    ClassicCommunityCard(onOpen = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CoverImage(p.avatarUrl, 30.dp, shape = CircleShape)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(p.author, style = authorNameStyle(CommunityInk.primary), fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(agoText(p.timeMs), fontSize = 10.sp, color = CommunityInk.secondary)
            }
        }
        if (p.text.isNotBlank()) {
            Text(p.text, style = messageBodyStyle, fontSize = 13.sp, lineHeight = 18.sp,
                color = CommunityInk.primary, maxLines = 5, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp))
        }
        if (p.images.isNotEmpty()) {
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                p.images.take(2).forEach { url ->
                    CoverImage(url, 84.dp, shape = RoundedCornerShape(12.dp), musicPlaceholder = false)
                }
            }
        }
        
        //   旧版是两颗各占半行的「图标 + 文字」胶囊（赞 / 评论 或计数），现在改为同侧并排的
        //   两个无文字圆形（点赞 / 评论），与 m3e 卡片共用 FanRoundActions。
        FanRoundActions(
            liked = p.liked,
            onLike = onLike,
            onComment = onOpen,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            commentDesc = "评论",
        )
    }
}

 
private fun agoText(raw: Long): String {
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
