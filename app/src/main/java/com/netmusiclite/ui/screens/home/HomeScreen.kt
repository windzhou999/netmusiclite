package com.netmusiclite.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.netmusiclite.data.AccountRepository
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.SessionStore
import com.netmusiclite.ui.components.CoverImage
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.components.StackedCardList
import com.netmusiclite.ui.components.StackedIconCard
import com.netmusiclite.ui.components.SwipeBackBox
import com.netmusiclite.ui.components.WatchRefreshBox
import com.netmusiclite.ui.components.sinkFromCenter
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.nav.NavMotionKind
import com.netmusiclite.ui.nav.NavMotionSpec
import com.netmusiclite.ui.nav.navigateWithMotion
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.TextPrimary

 
private data class HomeItem(val title: String, val icon: ImageVector, val route: String)

private val homeItems = listOf(
    HomeItem("搜索", AppIcons.Search, Routes.SEARCH),
    HomeItem("正在播放", AppIcons.NowPlaying, Routes.PLAYER),
    HomeItem("每日推荐", AppIcons.DailyRec, Routes.DAILY_RECOMMEND),
    HomeItem("我喜欢", AppIcons.Heart, Routes.LIKED_SONGS),
    HomeItem("听歌排行", AppIcons.Chart, Routes.RECORD),
    HomeItem("最近播放", AppIcons.History, Routes.PLAY_HISTORY),
    HomeItem("我创建的歌单", AppIcons.Playlist, Routes.MY_PLAYLISTS),
    
    HomeItem("播放列表", AppIcons.QueueList, Routes.QUEUE),
    HomeItem("本地音乐", AppIcons.LocalMusic, Routes.LOCAL_MUSIC),
    HomeItem("私人漫游", AppIcons.Roam, Routes.PRIVATE_ROAM),
    
    // 导致入口页实际不可达。此处补主页入口。
    HomeItem("一起听", AppIcons.Together, Routes.LISTEN_TOGETHER),
    HomeItem("我的好友", AppIcons.Friends, Routes.FRIENDS),
    HomeItem("设置", AppIcons.Settings, Routes.SETTINGS),
)

private val guestHomeItems = listOf(
    HomeItem("听本地音乐", AppIcons.LocalMusic, Routes.LOCAL_MUSIC),
    HomeItem("听歌排行", AppIcons.Chart, Routes.RECORD),
    HomeItem("最近播放", AppIcons.History, Routes.PLAY_HISTORY),
    HomeItem("设置", AppIcons.Settings, Routes.SETTINGS),
)

@Composable
fun HomeScreen(navController: NavHostController) {
    if (com.netmusiclite.data.AppearancePrefs.isM3e) {
        com.netmusiclite.ui.m3e.M3eHome(navController)
        return
    }
    // 流畅度 R4：播放状态改在「正在播放」卡片内部读取（见 nowPlayingSubtitle），
    // 切歌/暂停只重组那一张卡，不再整页 10 卡重组
    // 左划进播放页：统一走 SwipeBackBox 的 onSwipeLeft（子级挂横滑检测会饿死右滑返回）
    val context = androidx.compose.ui.platform.LocalContext.current
    
    //   设置内添加账号成功 → epoch 自增 → 本页自动从精简四卡切回正常列表（含头像徽章）。
    //   只读 SessionStore.loggedIn 的话（普通 SharedPreferences getter）不会订阅，切不回去。
    val epoch = SessionStore.epoch
    val loggedIn = epoch >= 0 && SessionStore.loggedIn
    val openEntry = rememberHomeAction(navController, loggedIn)
    val items = if (!loggedIn) guestHomeItems else homeItems
    SwipeBackBox(
        
        //   再次打开直接回到主页原样；音乐由前台服务继续）。收小+淡出的收场与「回到前台
        //   自动复位」由 SwipeBackBox(exitAppOnBack) 负责，这里只执行动作。
        onBack = { (context as? android.app.Activity)?.moveTaskToBack(true) == true },
        exitAppOnBack = true,
        onSwipeLeft = {
            // 滑动来源：保留传送带滑动转场（NavMotionKind.Slide）；点击入口一律走缩放
            
            navController.navigateWithMotion(Routes.PLAYER, NavMotionSpec(NavMotionKind.Slide))
        },
    ) {
        

        val uid = SessionStore.uid
        var nickname by remember(uid, epoch) { mutableStateOf(SessionStore.nickname) }
        var avatarUrl by remember(uid, epoch) { mutableStateOf(SessionStore.avatarUrl) }
        WatchRefreshBox(
            enabled = loggedIn,
            onRefresh = {
                val detail = checkNotNull(AccountRepository.userDetail(uid))
                if (SessionStore.epoch == epoch && SessionStore.uid == uid) {
                    nickname = detail.nickname.ifBlank { nickname }
                    avatarUrl = detail.avatarUrl.orEmpty().ifBlank { avatarUrl }
                    SessionStore.nickname = nickname
                    SessionStore.avatarUrl = avatarUrl
                }
            },
        ) {
            StackedCardList(progressTotal = items.size + if (loggedIn) 1 else 1, horizontalInsetPx = 10) {
                // 头像+昵称 = 列表首项：进度最顶（吸附居中=页面正中），随列表滚动，非悬浮层；
                
                if (loggedIn) {
                    item(key = "profile", contentType = { "home_profile" }) {
                        HomeProfileBadge(nickname, avatarUrl, onAccount = {
                            navController.navigateWithMotion(Routes.ACCOUNT, NavMotionSpec(NavMotionKind.Pill))
                        })
                    }
                }
                items(
                    items,
                    key = { it.route },
                    contentType = { "home" }, // 流畅度 R5：同构卡片标注类型，提高 Lazy 布局复用
                ) { item ->
                    StackedIconCard(
                        title = item.title,
                        icon = item.icon,
                        subtitle = if (loggedIn && item.route == Routes.PLAYER) nowPlayingSubtitle() else null,
                        iconTint = if (item.route == Routes.LIKED_SONGS) Accent else TextPrimary,
                        navMotionKind = NavMotionKind.Pill,
                        onClick = {
                            openEntry(item.route)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeProfileBadge(nickname: String, avatarUrl: String, onAccount: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .height(94.dp)
            .sinkFromCenter()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onAccount,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(58.dp)
                .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape),
        ) {
            CoverImage(avatarUrl.ifEmpty { null }, 58.dp, shape = CircleShape)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            nickname.ifEmpty { "未登录" },
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
            maxLines = 1,
            modifier = Modifier
                .background(Color.Black.copy(alpha = 0.34f), RoundedCornerShape(50))
                .padding(horizontal = 9.dp, vertical = 2.dp),
        )
    }
}

 
@Composable
private fun nowPlayingSubtitle(): String {
    val song = PlayerEngine.current
    val playing = PlayerEngine.isPlaying
    return if (song != null) "${if (playing) "正在播放" else "已暂停"} · ${song.title}" else "未在播放"
}
