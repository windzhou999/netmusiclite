package com.netmusiclite.ui.screens.friends

import com.netmusiclite.ui.components.WatchLoading

import com.netmusiclite.ui.m3e.adaptiveAnimateScrollToItem
import com.netmusiclite.ui.m3e.adaptiveScrollToItem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.basicMarquee
import com.netmusiclite.ui.m3e.AdaptiveLazyColumn as LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.netmusiclite.data.ChatMessage
import com.netmusiclite.data.AppearancePrefs
import com.netmusiclite.data.ChatInvite
import com.netmusiclite.data.ChatSession
import com.netmusiclite.data.FriendInfo
import com.netmusiclite.data.GroupSession
import com.netmusiclite.data.MsgOrderStore
import com.netmusiclite.data.MusicGateway
import com.netmusiclite.data.PageCache
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.SessionStore
import com.netmusiclite.data.Song
import com.netmusiclite.ui.components.CircleIconButton
import com.netmusiclite.ui.components.CoverImage
import com.netmusiclite.ui.components.InviteCaption
import com.netmusiclite.ui.components.ListenInviteCard
import com.netmusiclite.ui.components.copyOnLongPress
import com.netmusiclite.ui.components.inviteCaption
import com.netmusiclite.ui.components.listenInviteOf
import com.netmusiclite.ui.components.songCoverModel
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.components.pressStretch
import com.netmusiclite.ui.components.StackedCard
import com.netmusiclite.ui.components.StackedCardList
import com.netmusiclite.ui.components.StackedIconCard
import com.netmusiclite.ui.components.rotaryList
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.nav.NavMotionKind
import com.netmusiclite.ui.nav.NavMotionSpec
import com.netmusiclite.ui.nav.navMotionSource
import com.netmusiclite.ui.nav.navigateWithMotion
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.screenBg
import com.netmusiclite.ui.theme.OnAccent
import com.netmusiclite.ui.theme.SurfaceGlass
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.TextSecondary
import com.netmusiclite.ui.theme.authorNameStyle
import com.netmusiclite.ui.theme.messageBodyStyle
import com.netmusiclite.ui.m3e.M3eContactRow
import com.netmusiclite.ui.m3e.M3eChatMessage
import com.netmusiclite.ui.m3e.M3eChatComposer
import androidx.compose.foundation.interaction.MutableInteractionSource
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun FriendsScreen(nav: NavHostController) {
    
    var friends by remember { mutableStateOf(PageCache.cachedFriends(SessionStore.uid).orEmpty()) }
    var sessions by remember { mutableStateOf(PageCache.cachedSessions().orEmpty()) }
    var loading by remember { mutableStateOf(PageCache.cachedFriends(SessionStore.uid) == null) }

    LaunchedEffect(Unit) {
        friends = PageCache.friends(SessionStore.uid)
        sessions = PageCache.msgSessions().orEmpty()
        loading = false
    }

    
    //   好友列表 / 好友聊天列表都过滤认证歌手·音乐人（判据见 MusicGateway.isArtistUser）。
    val visibleFriends = remember(friends) { friends.filterNot { it.isArtist } }
    val visibleSessions = remember(sessions) { sessions.filterNot { it.isArtist } }
    val unread = visibleSessions.sumOf { it.unread }

    StackedCardList(title = "我的好友", progressTotal = visibleFriends.size + 1, horizontalInsetPx = 10) {
        if (loading) {
            item(key = "loading") {
                WatchLoading(Modifier.fillMaxWidth().padding(vertical = 52.dp))
            }
        } else {
            item(key = "messages") {
                StackedIconCard(
                    title = "私信",
                    subtitle = when {
                        unread > 0 -> "$unread 条未读"
                        visibleSessions.isNotEmpty() -> "${visibleSessions.size} 个会话"
                        else -> "暂无会话"
                    },
                    icon = AppIcons.CommentIc,
                    navMotionKind = NavMotionKind.Pill,
                    onClick = { nav.navigateWithMotion(Routes.MESSAGES) },
                )
            }
            if (visibleFriends.isEmpty()) {
                item(key = "empty") {
                    Text("暂无好友", fontSize = 11.sp, color = TextSecondary,
                        modifier = Modifier.fillMaxWidth().padding(top = 60.dp), textAlign = TextAlign.Center)
                }
            } else {
                items(visibleFriends, key = { it.id }) { f ->
                    val s = visibleSessions.firstOrNull { it.userId == f.id }
                    if (AppearancePrefs.isM3e) {
                        M3eContactRow(f.name, f.avatarUrl, s?.lastText,
                            if (s != null && s.unread > 0) "${s.unread} 未读" else "聊天",
                            onClick = { nav.navigateWithMotion(Routes.friendChat(f.id)) },
                            onProfile = { nav.navigateWithMotion(Routes.userPage(f.id)) })
                        return@items
                    }
                    StackedCard(
                        onClick = { nav.navigateWithMotion(Routes.friendChat(f.id)) },
                        navMotionKind = NavMotionKind.Pill,
                    ) {
                        Box(Modifier.size(36.dp).navMotionSource(
                            NavMotionKind.Circle,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { nav.navigateWithMotion(Routes.userPage(f.id)) }) {
                            CoverImage(f.avatarUrl, 36.dp, shape = CircleShape)
                        }
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Text(f.name, fontSize = 12.sp, style = authorNameStyle(TextPrimary), maxLines = 1)
                            if (!s?.lastText.isNullOrEmpty()) {
                                Text(s.lastText, style = messageBodyStyle, fontSize = 9.sp, color = TextSecondary,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (s != null && s.unread > 0) {
                            
                            Text("${s.unread}", fontSize = 9.sp, color = OnAccent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Accent)
                                    .padding(horizontal = 6.dp, vertical = 2.dp))
                        } else {
                            Text("聊天", fontSize = 9.sp, color = TextSecondary)
                        }
                    }
                }
            }
        }
    }
}

 
@Composable
fun MessagesScreen(nav: NavHostController) {
    // 有缓存快照时直接显示（不再闪「加载中」），Raw 保留失败信号用于首次进页提示
    var sessions by remember { mutableStateOf<List<ChatSession>?>(PageCache.cachedSessions()) }
    var failed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val r = PageCache.msgSessionsRaw()
        failed = r == null && sessions == null
        if (r != null) sessions = r
    }

    
    
    
    val chatList = remember(sessions) {
        sessions?.filterNot { it.isArtist }?.sortedByDescending { it.timeMs }
    }

    StackedCardList(title = "私信", titleSubtitle = "好友聊天", progressTotal = (chatList?.size ?: -1) + 1) {
        // 最上方「艺人消息」胶囊：认证歌手 / 音乐人发来的私信（两套主题同一入口）
        item(key = "artist_entry") { ArtistMessagePill { nav.navigateWithMotion(Routes.ARTIST_MESSAGES) } }
        val list = chatList
        when {
            AppearancePrefs.isM3e && failed -> item(key = "m3e-fail") {
                androidx.wear.compose.material3.Text(
                    com.netmusiclite.data.ReasonCode.append("私信接口暂不可用", com.netmusiclite.data.ReasonCode.NOT_READY) +
                        "\n（功能暂不可用）",
                    style = androidx.wear.compose.material3.MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp))
            }
            list == null -> item(key = "loading") {
                WatchLoading(Modifier.fillMaxWidth().padding(vertical = 52.dp))
            }
            failed -> item(key = "fail") {
                Text(
                    com.netmusiclite.data.ReasonCode.append("私信接口暂不可用", com.netmusiclite.data.ReasonCode.NOT_READY) +
                        "\n（功能暂不可用）",
                    fontSize = 11.sp, color = TextSecondary,
                    modifier = Modifier.fillMaxWidth().padding(top = 120.dp), textAlign = TextAlign.Center)
            }
            list.isEmpty() -> item(key = "empty") {
                Text("暂无好友聊天\n艺人的私信请点上方「艺人消息」", fontSize = 11.sp, color = TextSecondary,
                    modifier = Modifier.fillMaxWidth().padding(top = 120.dp), textAlign = TextAlign.Center)
            }
            else -> items(list, key = { it.userId }) { s -> ChatSessionRow(nav, s) }
        }
    }
}

@Composable
internal fun ChatSessionRow(nav: NavHostController, s: ChatSession) {
    if (AppearancePrefs.isM3e) {
        
        M3eContactRow(s.name, s.avatarUrl, s.lastText.ifEmpty { "—" },
            if (s.unread > 0) "${s.unread} 未读" else shortTime(s.timeMs),
            onClick = { nav.navigateWithMotion(Routes.friendChat(s.userId)) },
            onProfile = { nav.navigateWithMotion(Routes.userPage(s.userId)) })
        return
    }
    StackedCard(
        onClick = { nav.navigateWithMotion(Routes.friendChat(s.userId)) },
        navMotionKind = NavMotionKind.Pill,
    ) {
        CoverImage(s.avatarUrl, 36.dp, shape = CircleShape)
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.name, fontSize = 12.sp, style = authorNameStyle(TextPrimary), maxLines = 1)
                if (s.isArtist) {
                    Spacer(Modifier.width(5.dp))
                    Text("艺人", fontSize = 7.sp, color = Accent, maxLines = 1)
                }
            }
            Text(s.lastText.ifEmpty { "—" }, style = messageBodyStyle, fontSize = 9.sp, color = TextSecondary,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (s.unread > 0) {
            
            Text("${s.unread}", fontSize = 9.sp, color = OnAccent,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Accent)
                    .padding(horizontal = 6.dp, vertical = 2.dp))
        } else {
            Text(shortTime(s.timeMs), fontSize = 9.sp, color = TextSecondary)
        }
    }
}

@Composable
private fun ArtistMessagePill(onClick: () -> Unit) {
    if (AppearancePrefs.isM3e) {
        androidx.wear.compose.material3.Button(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth().pressStretch(),
            transformation = com.netmusiclite.ui.m3e.LocalItemTransformation.current,
            icon = { Icon(AppIcons.Star, null) },
            label = { Text("艺人消息", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            secondaryLabel = {
                Text("认证歌手 / 音乐人发来的私信", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            },
        )
        return
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(50))
            .background(SurfaceGlass)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.Star, null, tint = Accent, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(7.dp))
        Column(Modifier.weight(1f)) {
            Text("艺人消息", fontSize = 11.sp, color = TextPrimary, maxLines = 1)
            Text("认证歌手 / 音乐人发来的私信", fontSize = 8.sp, color = TextSecondary, maxLines = 1)
        }
        Icon(AppIcons.ChevronRight, null, tint = TextSecondary, modifier = Modifier.size(13.dp))
    }
}

@Composable
fun ArtistMessagesScreen(nav: NavHostController) {
    var sessions by remember { mutableStateOf<List<ChatSession>?>(null) }
    var failed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val r = runCatching { MusicGateway.artistMsgSessions() }.getOrNull()
        failed = r == null
        sessions = r ?: emptyList()
    }

    val list = sessions
    StackedCardList(
        title = "艺人消息",
        titleSubtitle = "认证歌手 / 音乐人",
        progressTotal = list?.size ?: -1,
    ) {
        when {
            list == null -> item(key = "loading") {
                WatchLoading(Modifier.fillMaxWidth().padding(vertical = 52.dp))
            }
            failed -> item(key = "fail") {
                Text("艺人消息读取失败\n请检查登录状态后重进", fontSize = 11.sp, color = TextSecondary,
                    modifier = Modifier.fillMaxWidth().padding(top = 120.dp), textAlign = TextAlign.Center)
            }
            list.isEmpty() -> item(key = "empty") {
                Text(
                    "暂无艺人消息\n歌手 / 音乐人给你发私信后会出现在这里",
                    fontSize = 11.sp, color = TextSecondary,
                    modifier = Modifier.fillMaxWidth().padding(top = 110.dp), textAlign = TextAlign.Center,
                )
            }
            else -> items(list, key = { it.userId }) { s -> ChatSessionRow(nav, s) }
        }
    }
}

@Composable
fun ChatScreen(nav: NavHostController, friendId: Long) {
    var friend by remember { mutableStateOf<FriendInfo?>(null) }
    var msgs by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var noMore by remember { mutableStateOf(false) }
    // 已上报过已读的最后一条消息 key（null = 本次进入还没报过）。失败不写入 → 下轮重试
    var lastReadKey by remember(friendId) { mutableStateOf<String?>(null) }

    val pending = remember(friendId) { mutableStateListOf<ChatMessage>() }
    var input by remember { mutableStateOf(TextFieldValue("")) }
    var menuOpen by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    suspend fun refresh(limit: Int = 40) {
        val h = MusicGateway.msgHistory(friendId, limit = limit) ?: run { failed = true; return }
        failed = false
        if (h != msgs) msgs = h // 内容没变不替换，轮询时不做无谓重组

        val now = System.currentTimeMillis()
        val serverTexts = h.filter { it.timeMs in (now - 10 * 60_000L)..(now + 60_000L) }
            .map { it.text.trim() }
        pending.removeAll { it.text.trim() in serverTexts }

        h.lastOrNull()?.let { MsgOrderStore.record(friendId, it.id, it.timeMs) }
        

        val readKey = h.lastOrNull()?.let { "${it.id}_${it.timeMs}" }.orEmpty()
        if (lastReadKey != readKey && MusicGateway.msgMarkRead(friendId)) {
            lastReadKey = readKey
            PageCache.markSessionRead(friendId)
        }
    }

    LaunchedEffect(friendId) {
        var f = PageCache.friends(SessionStore.uid).firstOrNull { it.id == friendId }
        if (f == null) {
            MusicGateway.msgSessions()?.firstOrNull { it.userId == friendId }
                ?.let { f = FriendInfo(it.userId, it.name, it.avatarUrl) }
        }
        friend = f
        refresh()
        loading = false
        // 轻量轮询：私信没有推送，对方回复 10s 内自动出现（离开页面协程自动取消）
        while (isActive) {
            kotlinx.coroutines.delay(10_000)
            refresh()
        }
    }
    LaunchedEffect(toast) { if (toast != null) { kotlinx.coroutines.delay(1600); toast = null } }

    val display = (msgs + pending).sortedBy { it.timeMs }
    

    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    // 按最后一条消息的身份决定是否跟随滚底：新消息（自己发/对方来）滚底，
    // 加载更早（头部插入，末条不变）不触发 —— 旧版按 size 触发，翻历史会被拉回底部
    val lastMsgKey = display.lastOrNull()?.let { "${it.id}_${it.timeMs}" }
    LaunchedEffect(lastMsgKey) {
        if (display.isNotEmpty()) listState.adaptiveAnimateScrollToItem(display.size) // 末尾有 pad 项
    }

    // 滚到顶部 → 加载更早（首项为状态占位，消息从索引 1 开始）
    LaunchedEffect(listState, friendId) {
        snapshotFlow { com.netmusiclite.ui.m3e.listFirstIndex(listState) }
            .collect { idx ->
                if (idx <= 1 && !loadingMore && !noMore && !loading && msgs.isNotEmpty()) {
                    loadingMore = true
                    val page = MusicGateway.msgHistory(friendId, before = msgs.first().timeMs)
                    if (page.isNullOrEmpty()) noMore = true
                    else msgs = (page + msgs).distinctBy { it.id }.sortedBy { it.timeMs }
                    loadingMore = false
                }
            }
    }

    fun sendMessage() {
        val text = input.text.trim()
        if (text.isNotEmpty()) {
            input = TextFieldValue("")
            scope.launch {
                val r = MusicGateway.msgSendDetailed(friendId, text)
                if (r.ok) {
                    PageCache.invalidateMsgSessions()
                    pending.add(ChatMessage(0L, text, System.currentTimeMillis(), true))
                } else {

                    toast = "发送失败：${r.reason?.take(18) ?: "未知原因"}"
                    input = TextFieldValue(text) // 回填，别让用户白打一遍
                }
            }
        }
    }

    

    var joiningMsgId by remember { mutableStateOf(-1L) }
    fun joinRoom(inv: ChatInvite, msg: ChatMessage) {
        if (joiningMsgId >= 0L) return
        if (GroupSession.active) {
            toast = "已经在一个一起听房间里了，先退出再进这个"
            return
        }
        scope.launch {
            joiningMsgId = msg.id
            val ok = runCatching { GroupSession.join(inv.code) }.getOrDefault(false)
            joiningMsgId = -1L
            if (ok) nav.navigateWithMotion(Routes.LISTEN_ROOM, NavMotionSpec(NavMotionKind.Pill))
            else toast = if (GroupSession.statusText.isBlank()) "进房失败" else GroupSession.statusText
        }
    }

    Box(Modifier.fillMaxSize().background(screenBg()).rotaryList(listState)) {
        // 中间输入框的弧形胶囊底（仅中段：90°±26°）；两端按钮各自独立圆形
        
        //   改由下方直胶囊 Row 自带胶囊底（见 classic 方表分支）。
        if (!AppearancePrefs.isM3e && com.netmusiclite.ui.components.isRoundScreen()) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val r = 96.dp.toPx()
            drawArc(
                color = Color.White.copy(alpha = 0.10f),
                startAngle = 64f, sweepAngle = 52f, useCenter = false,
                topLeft = androidx.compose.ui.geometry.Offset((size.width - r * 2) / 2f, (size.height - r * 2) / 2f),
                size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    34.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round),
            )
        }
        }

        Column(Modifier.fillMaxSize()) {
            // 对方名字改为悬浮字（不占列表空间）：在根 Box 顶层渲染，列表直接从顶部起
            
            //   默认 WEAR 会用 transformedHeight **压缩每条的占位高度**，气泡实际内容比槽位高
            
            //   （见 CommentsScreen 的 mode = M3eListMode.SINK）。SINK = 占真实高度 +
            //   下沉由气泡整行挂 m3eSinkFromCenter()。经典主题忽略此参数。
            LazyColumn(
                Modifier.weight(1f),
                state = listState,
                horizontalAlignment = Alignment.CenterHorizontally,
                mode = com.netmusiclite.ui.m3e.M3eListMode.SINK,
            ) {
                item(key = "head") {
                    
                    Column(Modifier.fillMaxWidth()) {
                        if (AppearancePrefs.isM3e) {
                            androidx.wear.compose.material3.ListHeader(Modifier.fillMaxWidth(),
                                transformation = com.netmusiclite.ui.m3e.LocalItemTransformation.current) {
                                androidx.wear.compose.material3.Text(
                                    friend?.name ?: "私信",
                                    style = androidx.wear.compose.material3.LocalTextStyle.current.merge(authorNameStyle(TextPrimary)),
                                )
                            }
                        }
                        if (loading || loadingMore) WatchLoading(size = 22.dp) else Text(
                            when {
                                failed -> "私信接口暂不可用"
                                noMore && display.isNotEmpty() -> "没有更早的消息了"
                                display.isEmpty() -> "还没有消息，说点什么"
                                else -> ""
                            },
                            fontSize = 9.sp, color = TextSecondary,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                itemsIndexedMessages(
                    display, friend?.avatarUrl,
                    
                    //   与好友列表 M3eContactRow 的 onProfile 走同一条路由（Routes.userPage）。
                    
                    onProfile = { nav.navigateWithMotion(Routes.userPage(friendId)) },
                    
                    peerName = friend?.name ?: "对方",
                    joiningId = joiningMsgId,
                    onJoin = { inv, m -> joinRoom(inv, m) },
                ) { s ->
                    if (s.title.isNotEmpty()) {
                        PlayerEngine.playOne(s)
                        nav.navigateWithMotion(Routes.PLAYER, NavMotionSpec(NavMotionKind.Pill))
                    } else {
                        // 兜底的链接消息只带歌曲 id，先补全歌曲信息再播
                        scope.launch {
                            val d = runCatching { MusicGateway.songDetail(listOf(s.id)) }
                                .getOrDefault(emptyList()).firstOrNull()
                            if (d != null) {
                                PlayerEngine.playOne(d)
                                nav.navigateWithMotion(Routes.PLAYER, NavMotionSpec(NavMotionKind.Pill))
                            } else {
                                toast = "打不开这首歌"
                            }
                        }
                    }
                }
                item(key = "pad") { Spacer(Modifier.height(76.dp)) }
            }
        }

        // 对方名字：悬浮字（叠加在消息列表上方，不占布局空间），较原位置上移 30px（=15dp@2.0）
        if (!AppearancePrefs.isM3e) Text(
            friend?.name ?: "私信",
            fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 15.dp)
                .basicMarquee(),
        )

        // 二级菜单（发起一起听 / 分享当前歌），悬在输入胶囊上方
        if (menuOpen) {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 66.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleIconButton(AppIcons.Together, "发起一起听", {
                    menuOpen = false
                    scope.launch {
                        if (GroupSession.create()) {
                            
                            
                            

                            val link = GroupSession.shareLink()
                            if (link == null) {
                                toast = "房间信息未就绪，请稍后重试"
                            } else {
                                clipboard.setText(AnnotatedString(link))
                                val r = MusicGateway.msgSendDetailed(
                                    friendId,
                                    "我在 NetMusicLite 开了个一起听，点链接一起听：$link",
                                )
                                if (r.ok) {
                                    PageCache.invalidateMsgSessions()
                                    toast = "邀请已发送（链接已复制）"
                                } else {
                                    toast = "邀请未送达：${r.reason?.take(16) ?: "未知原因"}\n链接已复制"
                                }
                            }
                        } else toast = GroupSession.statusText
                    }
                }, size = 40.dp, iconSize = 18.dp, container = Accent)
                Spacer(Modifier.width(12.dp))
                Text("一起听", fontSize = 9.sp, color = TextSecondary)
                Spacer(Modifier.width(12.dp))
                CircleIconButton(AppIcons.Send, "分享当前歌", {
                    menuOpen = false
                    val s = PlayerEngine.current
                    if (s == null) {
                        toast = "当前没有正在播放的歌"
                    } else {
                        scope.launch {
                            
                            val r = MusicGateway.shareSongToDetailed(friendId, s)
                            if (r.ok) {
                                PageCache.invalidateMsgSessions()
                                toast = "已分享《${s.title}》"
                                refresh()
                            } else {
                                toast = "分享失败：${r.reason?.take(18) ?: "未知原因"}"
                            }
                        }
                    }
                }, size = 40.dp, iconSize = 18.dp)
                Spacer(Modifier.width(12.dp))
                Text("分享歌", fontSize = 9.sp, color = TextSecondary)
            }
        }

        // 弧形胶囊上的三个元素：+(最左) / 输入框(中) / 发送(右)
        if (AppearancePrefs.isM3e) {
            
            //   圆表走 M3eChatComposerArc（贴着表盘弧线的一整条），方表仍用直胶囊。
            if (com.netmusiclite.ui.components.isRoundScreen()) {
                com.netmusiclite.ui.m3e.M3eChatComposerArc(
                    input, { input = it }, menuOpen, { menuOpen = !menuOpen }, { sendMessage() },
                    Modifier.fillMaxSize(),
                )
            } else {
                com.netmusiclite.ui.m3e.M3eChatComposer(
                    input, { input = it }, menuOpen, { menuOpen = !menuOpen }, { sendMessage() },
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp),
                )
            }
        } else if (!com.netmusiclite.ui.components.isRoundScreen()) {
            
            //   而不是直的」：方表没有圆弧边缘可贴，弧形布局在这里只会显得歪 ——
            //   改成一条水平直胶囊（+ / 输入框 / 发送 三等分），底边距屏底 8dp。
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
                    .width(186.dp)
                    .height(48.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.10f))
                    .padding(horizontal = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleIconButton(
                    if (menuOpen) AppIcons.Close else AppIcons.Plus, "更多",
                    { menuOpen = !menuOpen },
                    size = 32.dp, iconSize = 14.dp,
                )
                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 11.sp, color = TextPrimary),
                    cursorBrush = SolidColor(Accent),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp, vertical = 7.dp),
                    
                    //   删掉框内「说点什么…」占位，只保留 inner()。空文本仍按 textStyle 占一行行高，
                    //   外层胶囊 Row 有 height(48.dp) 兜底 ⇒ 不会塌陷。
                    decorationBox = { inner -> Box(Modifier.fillMaxWidth()) { inner() } },
                )
                CircleIconButton(
                    AppIcons.Send, "发送",
                    { sendMessage() },
                    size = 32.dp, iconSize = 14.dp,
                    tint = Accent,
                )
            }
        } else
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val cx = maxWidth / 2
            val cyc = maxHeight / 2
            val rB = 96.dp
            val radL = Math.toRadians((-52).toDouble())
            val lx = cx + rB * kotlin.math.sin(radL).toFloat()
            val ly = cyc + rB * kotlin.math.cos(radL).toFloat()
            CircleIconButton(
                if (menuOpen) AppIcons.Close else AppIcons.Plus, "更多",
                { menuOpen = !menuOpen },
                modifier = Modifier.offset {
                    androidx.compose.ui.unit.IntOffset(
                        (lx - 22.dp).roundToPx(), (ly - 22.dp).roundToPx())
                },
                size = 32.dp, iconSize = 14.dp,
            )
            val radR = Math.toRadians(52.0)
            val rx = cx + rB * kotlin.math.sin(radR).toFloat()
            val ry = cyc + rB * kotlin.math.cos(radR).toFloat()
            CircleIconButton(
                AppIcons.Send, "发送",
                { sendMessage() },
                modifier = Modifier.offset {
                    androidx.compose.ui.unit.IntOffset(
                        (rx - 22.dp).roundToPx(), (ry - 22.dp).roundToPx())
                },
                size = 32.dp, iconSize = 14.dp,
                tint = Accent,
            )
            BasicTextField(
                value = input,
                onValueChange = { input = it },
                singleLine = true,
                textStyle = TextStyle(fontSize = 11.sp, color = TextPrimary),
                cursorBrush = SolidColor(Accent),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 7.dp)
                    .width(112.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(enabled = false) {}
                    .padding(horizontal = 4.dp, vertical = 7.dp),
                
                //   圆表这条输入框靠 bottom padding + 弧带定位，高度由一行行高撑住，不会塌陷。
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { inner() }
                },
            )
        }

        toast?.let {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                
                val shown = com.netmusiclite.data.ReasonCode.decorate(it) ?: it
                Text(shown, fontSize = 11.sp, color = Color.White,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xCC2B2B33))
                        .padding(horizontal = 16.dp, vertical = 7.dp))
            }
        }
    }
}

 
private fun songIdFromText(t: String): Long =
    Regex("song\\?id=(\\d+)").find(t)?.groupValues?.get(1)?.toLongOrNull() ?: 0L

private fun androidx.compose.foundation.lazy.LazyListScope.itemsIndexedMessages(
    display: List<ChatMessage>,
    friendAvatar: String?,
    

    onProfile: (() -> Unit)? = null,
     
    peerName: String = "对方",
     
    joiningId: Long = -1L,
    onJoin: (ChatInvite, ChatMessage) -> Unit = { _, _ -> },
    onOpenSong: (Song) -> Unit,
) {
    items(display.size, key = { i -> "${display[i].id}_$i" }) { i ->
        val msg = display[i]
        val prev = display.getOrNull(i - 1)
        val sending = msg.id == 0L && msg.fromMe
        val alpha = if (sending) 0.6f else 1f
        val align = if (msg.fromMe) Alignment.CenterEnd else Alignment.CenterStart
        val bubble = if (msg.fromMe) Accent.copy(alpha = 0.8f) else SurfaceGlass
        
        //   己方气泡底色是主题色实底 —— 主题色选白色/浅色时必须把前景切成深色，
        //   否则「白字 + 白气泡」整体糊掉。OnAccent 已按 Accent 亮度自适应（亮→深字）。
        val onBubble = if (msg.fromMe) OnAccent else TextPrimary
        val onBubbleSub = if (msg.fromMe) OnAccent.copy(alpha = 0.72f) else TextSecondary
        val song = msg.song
        
        //   组首 = 上一条不存在 / 换了发言人 / 间隔超过 5 分钟（与上面的 10 分钟时间行分开）。
        //   头像只画在组首那条上，30dp、与气泡顶部对齐（口径见 M3eChatMessage 的 KDoc）。
        
        //   合并只体现在「共用头像」这一点上。
        val groupHead = prev == null || prev.fromMe != msg.fromMe ||
            msg.timeMs - prev.timeMs > 5 * 60_000L
        // 歌曲卡片优先：同一条消息里既有歌又有链接时，卡片本来就是可点的，不再叠邀请卡。
        
        val invite = msg.invite ?: if (song == null) listenInviteOf(msg.text) else null
        val inviteSub = if (msg.fromMe) "我发起的一起听 · 点卡片进房"
            else "$peerName 邀请你 · 点卡片进房"
        
        //   同一 item 并列多个根组件会叠在同一原点 —— 时间行会压到气泡上。统一收进 Column。
        Column(Modifier.fillMaxWidth()) {
            if (prev == null || msg.timeMs - prev.timeMs > 10 * 60_000L) {
                Text(
                    shortTime(msg.timeMs), fontSize = 9.sp, color = TextSecondary,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
                    textAlign = TextAlign.Center,
                )
            }
            if (AppearancePrefs.isM3e) {
                M3eChatMessage(
                    msg, friendAvatar, songIdFromText(msg.text), onOpenSong, groupHead, onProfile,
                    invite, joiningId == msg.id, { invite?.let { onJoin(it, msg) } }, inviteSub,
                )
            } else {
                // 头像只挂在对方一侧；自己侧留等宽空白，两侧气泡不对齐到屏幕边缘
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp, horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!msg.fromMe) {
                        CoverImage(friendAvatar, 20.dp, shape = CircleShape)
                        Spacer(Modifier.width(6.dp))
                    }
                    Box(Modifier.weight(1f).graphicsLayer { this.alpha = alpha }, contentAlignment = align) {
                        if (invite != null) {
                            
                            Column(horizontalAlignment = if (msg.fromMe) Alignment.End else Alignment.Start) {
                                ListenInviteCard(
                                    subtitle = inviteSub,
                                    busy = joiningId == msg.id,
                                    onJoin = { onJoin(invite, msg) },
                                    onCopyText = msg.text,
                                )
                                InviteCaption(inviteCaption(invite.code), msg.text)
                            }
                        } else if (song != null) {
                            
                            Row(
                                Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(bubble)
                                    .copyOnLongPress(
                                        msg.text.ifEmpty { "${song.title} - ${song.artist}" },
                                    ) { onOpenSong(song) }
                                    .padding(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CoverImage(songCoverModel(song), 30.dp, shape = RoundedCornerShape(6.dp))
                                Spacer(Modifier.width(7.dp))
                                Column(Modifier.width(112.dp)) {
                                    Text(song.title, fontSize = 10.sp, color = onBubble,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(song.artist.ifEmpty { "单曲" }, fontSize = 9.sp,
                                        color = onBubbleSub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Icon(AppIcons.Play, contentDescription = "播放",
                                    tint = onBubble, modifier = Modifier.size(13.dp))
                            }
                        } else {
                            val linkId = songIdFromText(msg.text)
                            Text(
                                msg.text.ifEmpty { "[消息]" },
                                fontSize = 10.sp,
                                color = onBubble,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(bubble)
                                    
                                    // 合成同一个 combinedClickable，不另起 pointerInput 层。
                                    .copyOnLongPress(msg.text) {
                                        if (linkId > 0L) onOpenSong(Song(linkId, "", "", 0L, "", 0L, 0, null))
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                    if (msg.fromMe) Spacer(Modifier.width(26.dp)) // 与对方头像列等宽，保持视觉对称
                }
            }
        }
    }
}

 
private fun shortTime(ms: Long): String {
    if (ms <= 0L) return ""
    val c = java.util.Calendar.getInstance().apply { timeInMillis = ms }
    if (sameDay(c, java.util.Calendar.getInstance())) {
        return String.format("%02d:%02d", c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE))
    }
    val yesterday = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_YEAR, -1) }
    if (sameDay(c, yesterday)) return "昨天"
    return String.format("%02d-%02d",
        c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.DAY_OF_MONTH))
}

private fun sameDay(a: java.util.Calendar, b: java.util.Calendar): Boolean =
    a.get(java.util.Calendar.YEAR) == b.get(java.util.Calendar.YEAR) &&
        a.get(java.util.Calendar.DAY_OF_YEAR) == b.get(java.util.Calendar.DAY_OF_YEAR)

