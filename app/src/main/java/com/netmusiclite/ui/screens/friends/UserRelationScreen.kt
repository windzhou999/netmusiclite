package com.netmusiclite.ui.screens.friends

import com.netmusiclite.ui.components.WatchLoading

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.netmusiclite.data.FriendInfo
import com.netmusiclite.data.MusicGateway
import com.netmusiclite.ui.components.CenterHint
import com.netmusiclite.ui.components.CoverImage
import com.netmusiclite.ui.components.StackedCard
import com.netmusiclite.ui.components.StackedCardList
import com.netmusiclite.ui.nav.NavMotionKind
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.nav.navigateWithMotion
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.TextSecondary
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun UserRelationScreen(nav: NavHostController, uid: Long, fans: Boolean) {
    var users by remember(uid, fans) { mutableStateOf<List<FriendInfo>>(emptyList()) }
    var loading by remember(uid, fans) { mutableStateOf(false) }
    var more by remember(uid, fans) { mutableStateOf(true) }
    var failed by remember(uid, fans) { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val title = if (fans) "粉丝" else "关注"

    suspend fun load(reset: Boolean) {
        if (loading) return
        if (!reset && !more) return
        loading = true
        val page = MusicGateway.userRelation(uid, fans, if (reset) 0 else users.size)
        if (page == null) {
            if (reset) failed = true
            loading = false
            return
        }
        failed = false
        users = if (reset) page.users else (users + page.users).distinctBy { it.id }
        more = page.more && page.users.isNotEmpty()
        loading = false
    }

    LaunchedEffect(uid, fans) { load(true) }

    // 触底加载：倒数第 3 条进入视口就预取下一页（不打断当前滚动，加载中由 load 自己防重入）
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.layoutInfo.totalItemsCount }
            .distinctUntilChanged()
            .collect { (first, total) ->
                if (total > 0 && first >= total - 3 && more && !loading) load(false)
            }
    }

    StackedCardList(title = title, progressTotal = users.size + 1) {
        when {
            loading && users.isEmpty() -> item(key = "loading") {
                WatchLoading(Modifier.fillMaxWidth().height(220.dp))
            }
            failed && users.isEmpty() -> item(key = "fail") {
                CenterHint(
                    "$title 列表加载失败\n请检查登录状态后返回重试",
                    Modifier.fillMaxWidth().height(220.dp),
                )
            }
            users.isEmpty() -> item(key = "empty") {
                CenterHint(
                    if (fans) "还没有粉丝" else "还没有关注任何人",
                    Modifier.fillMaxWidth().height(220.dp),
                )
            }
            else -> {
                items(users, key = { it.id }) { u ->
                    StackedCard(
                        height = 56.dp,
                        navMotionKind = NavMotionKind.Pill,
                        onClick = { nav.navigateWithMotion(Routes.userPage(u.id)) },
                    ) {
                        CoverImage(u.avatarUrl, 36.dp, shape = CircleShape)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                u.name, fontSize = 12.sp, color = TextPrimary,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Text("点按查看主页", fontSize = 9.sp, color = TextSecondary, maxLines = 1)
                        }
                    }
                }
                if (more) {
                    item(key = "more") {
                        if (loading) WatchLoading(size = 20.dp) else Text(
                            "继续下滑加载更多",
                            fontSize = 9.sp, color = TextSecondary,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        )
                    }
                }
            }
        }
    }
}
