package com.netmusiclite.ui.screens.settings

import com.netmusiclite.ui.components.WatchLoading

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.netmusiclite.data.AccountSecuritySummary
import com.netmusiclite.data.AppearancePrefs
import com.netmusiclite.data.MusicGateway
import com.netmusiclite.data.ReasonCode
import com.netmusiclite.data.AccountRepository
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.SessionStore
import com.netmusiclite.data.UserDetail
import com.netmusiclite.ui.components.CoverImage
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.components.StackedCard
import com.netmusiclite.ui.components.StackedCardList
import com.netmusiclite.ui.components.StackedIconCard
import com.netmusiclite.ui.components.formatCount
import com.netmusiclite.ui.components.formatDate
import com.netmusiclite.ui.nav.NavMotionKind
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.nav.navigateWithMotion
import com.netmusiclite.ui.nav.popBackStackSafely
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.Gold
import com.netmusiclite.ui.theme.OnAccent
import com.netmusiclite.ui.theme.SurfaceStrong
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.TextSecondary
import com.netmusiclite.ui.theme.TextTertiary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
fun AccountCenterScreen(nav: NavHostController) {
    if (AppearancePrefs.isM3e) {
        com.netmusiclite.ui.m3e.M3eAccountCenterScreen(nav)
    } else {
        ClassicAccountCenterScreen(nav)
    }
}

@Composable
fun AccountSecurityScreen(nav: NavHostController) {
    if (AppearancePrefs.isM3e) {
        com.netmusiclite.ui.m3e.M3eAccountSecurityScreen(nav)
    } else {
        ClassicAccountSecurityScreen(nav)
    }
}

// ---------- 数据层（两套主题共用） ----------

internal class AccountCenterState(
    private val scope: CoroutineScope,
    private val context: Context,
) {
    var detail by mutableStateOf<UserDetail?>(null)
    var vipExpire by mutableStateOf<Long?>(null)
    var growth by mutableStateOf<MusicGateway.VipGrowth?>(null)
    var signedToday by mutableStateOf<Boolean?>(null)
    var scoreInfo by mutableStateOf<MusicGateway.VipMaxScore?>(null)
    var loaded by mutableStateOf(false)
    var signing by mutableStateOf(false)
    var claiming by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)

    var cloudSeconds by mutableStateOf<Long?>(null)
    var deviceSeconds by mutableStateOf(0L)

    val durationLabel: String get() {
        val seconds = cloudSeconds ?: deviceSeconds
        val time = if (seconds < 60) "${seconds}秒" else "${seconds / 3600}小时${seconds / 60 % 60}分"
        return (if (cloudSeconds == null) "本机累计听歌 " else "账号累计听歌 ") + time
    }

    
    fun reload() {
        val uid = SessionStore.uid
        if (uid <= 0L) {
            detail = null; vipExpire = null; growth = null; signedToday = null; scoreInfo = null
            loaded = true; error = null
            return
        }
        scope.launch {
            loaded = false; error = null
            try {
                    val snapshot = AccountRepository.snapshot(uid)
                    detail = snapshot.detail ?: UserDetail(
                        nickname = SessionStore.nickname.ifEmpty { "用户 $uid" },
                        avatarUrl = SessionStore.avatarUrl.takeIf { it.isNotEmpty() },
                        listenSongs = 0L,
                        level = 0,
                    )
                    vipExpire = snapshot.vipExpireAt?.takeIf { it > System.currentTimeMillis() }
                    growth = snapshot.growth
                    signedToday = snapshot.signedToday
                    scoreInfo = snapshot.maxScore
            } catch (e: Exception) {
                error = e.message
            }
            loaded = true
        }
    }

    fun checkIn() {
        if (signing || signedToday == true || SessionStore.uid <= 0L) return
        signing = true
        scope.launch {
            val before = growth?.growthPoint
            val r = runCatching { AccountRepository.checkIn() }.getOrNull()
            if (r?.ok == true) {
                val now = runCatching { MusicGateway.vipGrowth() }.getOrNull()
                growth = now
                scoreInfo = runCatching { MusicGateway.vipMaxScore() }.getOrNull()
                signedToday = runCatching { MusicGateway.vipCheckInState() }.getOrNull()?.signedToday ?: true
                val delta = if (before != null && now != null) now.growthPoint - before else 0L
                toast(if (delta > 0) "签到成功，成长值 +$delta" else "签到成功")
            } else {
                toast(
                    ReasonCode.append(
                        r?.message?.ifEmpty { "签到失败，请稍后重试" } ?: "签到失败，请稍后重试",
                        ReasonCode.VIP_TASK,
                    )
                )
            }
            signing = false
        }
    }

    fun claimAll() {
        if (claiming || signing || SessionStore.uid <= 0L) return
        claiming = true
        scope.launch {
            val before = growth?.growthPoint
            val r = runCatching { AccountRepository.claimAll() }.getOrNull()
            val now = runCatching { MusicGateway.vipGrowth() }.getOrNull()
            if (now != null) growth = now
            val delta = if (before != null && now != null) now.growthPoint - before else 0L
            if (r?.ok == true || delta > 0L) {
                scoreInfo = runCatching { MusicGateway.vipMaxScore() }.getOrNull()
                signedToday = runCatching { MusicGateway.vipCheckInState() }.getOrNull()?.signedToday
            } else {
                toast(
                    ReasonCode.append(
                        r?.message?.ifEmpty { "领取失败，请稍后重试" } ?: "领取失败，请稍后重试",
                        ReasonCode.VIP_TASK,
                    )
                )
            }
            claiming = false
        }
    }

    private fun toast(text: String) {
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }
}

internal class AccountSecurityState(private val scope: CoroutineScope) {
    var summary by mutableStateOf<AccountSecuritySummary?>(null)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)

    fun reload() {
        val uid = SessionStore.uid
        if (uid <= 0L) {
            summary = AccountSecuritySummary(errors = listOf("未登录"))
            loading = false; error = null
            return
        }
        scope.launch {
            loading = true; error = null
            summary = runCatching { MusicGateway.accountSecuritySummary() }.getOrElse {
                error = it.message
                null
            }
            loading = false
        }
    }
}

@Composable
internal fun rememberAccountCenterState(): AccountCenterState {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val state = remember(SessionStore.uid, SessionStore.epoch, false) { AccountCenterState(scope, context) }
    val uid = SessionStore.uid
    LaunchedEffect(state) {
        state.reload()
        while (uid > 0L) {
            state.deviceSeconds = com.netmusiclite.data.ListeningTotal.seconds(context)
            kotlinx.coroutines.delay(if (state.deviceSeconds < 60L) 1000L else 10_000L)
        }
    }
    return state
}

@Composable
internal fun rememberAccountSecurityState(): AccountSecurityState {
    val scope = rememberCoroutineScope()
    val state = remember { AccountSecurityState(scope) }
    val uid = SessionStore.uid
    val epoch = SessionStore.epoch
    LaunchedEffect(uid, epoch) { state.reload() }
    return state
}

// ---------- 原生主题 ----------

@Composable
private fun ClassicAccountCenterScreen(nav: NavHostController) {
    val state = rememberAccountCenterState()
    val loggedIn = SessionStore.uid > 0L
    val accounts = SessionStore.accounts()
    val detail = state.detail

    StackedCardList(title = "账号中心", progressTotal = if (loggedIn) (7) else 4) {
        item(key = "profile") {
            StackedCard(height = 76.dp) {
                CoverImage(
                    (detail?.avatarUrl ?: SessionStore.avatarUrl).takeIf { it.isNotEmpty() },
                    44.dp, shape = CircleShape,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        detail?.nickname?.ifEmpty { SessionStore.nickname }
                            ?: SessionStore.nickname.ifEmpty { if (loggedIn) "已登录" else "未登录" },
                        fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (loggedIn) "UID ${SessionStore.uid}" else "扫码或手机号登录后同步账号数据",
                        fontSize = 9.sp, color = TextSecondary, maxLines = 1,
                    )
                    detail?.signature?.takeIf { it.isNotBlank() }?.let {
                        Text(it, fontSize = 8.sp, color = TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                detail?.level?.takeIf { it > 0 }?.let {
                    Text("LV $it", fontSize = 9.sp, fontWeight = FontWeight.Normal, color = Gold)
                }
            }
        }

        if (loggedIn) {
            item(key = "stats") {
                StackedCard(height = 74.dp) {
                    Column(Modifier.weight(1f)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            
                            StatCell("关注", state.detail?.follows ?: -1, ({
                                nav.navigateWithMotion(Routes.userRelation(SessionStore.uid, false))
                            }))
                            StatCell("粉丝", state.detail?.followeds ?: -1, ({
                                nav.navigateWithMotion(Routes.userRelation(SessionStore.uid, true))
                            }))
                            StatCell("歌单", detail?.playlistCount ?: -1)
                            
                            
                            StatCell("听歌数", detail?.listenSongs ?: -1L)
                        }
                        Text(
                            state.durationLabel,
                            fontSize = 7.sp, color = TextTertiary, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        )
                    }
                }
            }
            item(key = "vip") { ClassicVipCard(state) }
            item(key = "security") {
                StackedIconCard(
                    title = "账号安全",
                    subtitle = "登录设备 · 授权管理 · 第三方绑定",
                    icon = AppIcons.Settings,
                    navMotionKind = NavMotionKind.Pill,
                ) { nav.navigateWithMotion(Routes.ACCOUNT_SECURITY) }
            }
        } else {
            item(key = "login_qr") {
                StackedIconCard(
                    title = "扫码登录",
                    subtitle = "扫码登录",
                    icon = AppIcons.Qr,
                    iconTint = Accent,
                    navMotionKind = NavMotionKind.Pill,
                ) { nav.navigateWithMotion(Routes.LOGIN_QR) }
            }
            item(key = "login_phone") {
                StackedIconCard(
                    title = "手机号登录",
                    subtitle = "短信验证码或密码登录",
                    icon = AppIcons.Friends,
                    navMotionKind = NavMotionKind.Pill,
                ) { nav.navigateWithMotion(Routes.ADD_ACCOUNT_PHONE) }
            }
        }

        if (!false && (loggedIn || accounts.isNotEmpty())) {
            item(key = "switch") {
                StackedIconCard(
                    title = "切换账号",
                    subtitle = "已添加 ${accounts.size} 个账号",
                    icon = AppIcons.Friends,
                    navMotionKind = NavMotionKind.Pill,
                ) { nav.navigateWithMotion(Routes.SWITCH_ACCOUNT) }
            }
        }
        if (loggedIn) {
            item(key = "logout") {
                StackedIconCard(
                    title = "退出账号",
                    subtitle = "退出后需重新登录",
                    icon = AppIcons.Close,
                    iconTint = Accent,
                    navMotionKind = NavMotionKind.Pill,
                ) {
                    SessionStore.logoutCurrent()
                    PlayerEngine.clearLikes()
                    com.netmusiclite.data.PageCache.clearAccountScoped()
                    nav.navigateWithMotion(Routes.LOGIN_QR) {
                        popUpTo(Routes.HOME) { inclusive = true }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClassicVipCard(state: AccountCenterState) {
    val growth = state.growth
    val done = state.signedToday == true
    val claim = state.scoreInfo?.let { minOf(it.unGetAllScore, it.gap.coerceAtLeast(0L)) } ?: 0L
    val actionable = !state.signing && !state.claiming && (claim > 0L || !done)

    StackedCard(height = 62.dp) {
        Box(
            Modifier.size(34.dp).background(SurfaceStrong, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(AppIcons.Star, contentDescription = null, tint = Gold, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text("成长值", fontSize = 9.sp, color = TextSecondary)
            Text(
                growth?.growthPoint?.toString() ?: if (state.loaded) "--" else "…",
                fontSize = 17.sp, fontWeight = FontWeight.Normal, color = Gold, maxLines = 1,
            )
            state.vipExpire?.let {
                Text("VIP 到期 ${formatDate(it)}", fontSize = 8.sp, color = Gold, maxLines = 1)
            }
        }
        Box(
            Modifier
                .background(if (actionable) Accent else SurfaceStrong, RoundedCornerShape(50))
                .clickable(enabled = actionable) { if (claim > 0L) state.claimAll() else state.checkIn() }
                .padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            Text(
                when {
                    state.claiming -> "领取中"
                    state.signing -> "签到中"
                    claim > 0L -> "一键领取 +$claim"
                    done -> "已签到"
                    else -> "签到"
                },
                fontSize = 10.sp, fontWeight = FontWeight.Normal,
                color = if (actionable) OnAccent else TextSecondary, maxLines = 1,
            )
        }
    }
}

@Composable
private fun StatCell(label: String, value: Int, onClick: (() -> Unit)? = null) {
    StatCell(label, value.toLong(), onClick)
}

@Composable
private fun StatCell(label: String, value: Long, onClick: (() -> Unit)? = null) {
    val base = if (onClick != null) {
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp, vertical = 2.dp)
    } else Modifier
    Column(modifier = base, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (value < 0L) "—" else formatCount(value), fontSize = 15.sp, fontWeight = FontWeight.Normal, color = TextPrimary, maxLines = 1)
        Text(
            label, fontSize = 8.sp,
            color = if (onClick != null) Accent else TextSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun ClassicAccountSecurityScreen(nav: NavHostController) {
    val state = rememberAccountSecurityState()
    val s = state.summary
    val scope = rememberCoroutineScope()
    
    var confirmKey by remember { mutableStateOf<String?>(null) }
    var kicking by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    val progress = 3 + (s?.devices?.size ?: 0) + (s?.authorizations?.size ?: 0) + (s?.bindings?.size ?: 0) + 1

    StackedCardList(title = "账号安全", progressTotal = progress) {
        if (state.loading && s == null) {
            item(key = "loading") {
                StackedCard {
                    WatchLoading()
                }
            }
        }
        s?.let { summary ->
            item(key = "phone") {
                StackedIconCard(
                    title = "手机绑定",
                    subtitle = when {
                        summary.phoneBound && summary.phone != null -> "已绑定 ${summary.phone}"
                        summary.phoneBound -> "已绑定"
                        else -> "未绑定"
                    },
                    icon = AppIcons.Friends,
                ) {}
            }
            item(key = "protection") {
                StackedIconCard(
                    title = "登录保护",
                    subtitle = when (summary.protectionEnabled) {
                        true -> "已开启"
                        false -> "未开启"
                        null -> "暂不可用"
                    },
                    icon = AppIcons.Settings,
                ) {}
            }
            if (summary.devices.isNotEmpty()) {
                item(key = "devices_title") { SecuritySection("登录设备 (${summary.devices.size})") }
                item(key = "devices_intro") {
                    StackedCard(height = 44.dp) {
                        Text(
                            "点按非当前设备可退出它的登录；退出不影响本机",
                            fontSize = 8.sp, color = TextSecondary, maxLines = 2,
                        )
                    }
                }
                summary.devices.forEachIndexed { i, d ->
                    item(key = "device_$i") {
                        ClassicDeviceCard(d) {
                            if (!d.current && !kicking) {
                                confirmKey = if (confirmKey == d.key) null else d.key
                                notice = null
                            }
                        }
                    }
                    if (!d.current && confirmKey == d.key) {
                        item(key = "device_act_$i") {
                            StackedCard(height = 54.dp) {
                                Column(Modifier.weight(1f)) {
                                    Text("退出「${d.name}」？", fontSize = 10.sp, color = TextPrimary, maxLines = 1)
                                    Text("该设备需重新登录，本机不受影响", fontSize = 8.sp, color = TextSecondary, maxLines = 1)
                                }
                                Box(
                                    Modifier
                                        .background(if (kicking) SurfaceStrong else Accent, RoundedCornerShape(50))
                                        .clickable(enabled = !kicking) {
                                            scope.launch {
                                                kicking = true
                                                val ok = runCatching { MusicGateway.kickDevice(d.key) }.getOrDefault(false)
                                                kicking = false
                                                confirmKey = null
                                                notice = if (ok) {
                                                    state.reload()
                                                    "已退出该设备"
                                                } else {
                                                    "当前版本不支持远程下线设备"
                                                }
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        if (kicking) "处理中" else "退出",
                                        fontSize = 9.sp, color = if (kicking) TextSecondary else OnAccent,
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Box(
                                    Modifier
                                        .background(SurfaceStrong, RoundedCornerShape(50))
                                        .clickable { confirmKey = null }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                ) { Text("取消", fontSize = 9.sp, color = TextSecondary) }
                            }
                        }
                    }
                }
            }
            if (notice != null) {
                item(key = "notice") {
                    StackedCard(height = 40.dp) {
                        Text(notice!!, fontSize = 8.sp, color = Accent, maxLines = 2)
                    }
                }
            }
            if (summary.authorizations.isNotEmpty() || summary.bindings.isNotEmpty()) {
                
                item(key = "third_party_intro") {
                    StackedCard(height = 62.dp) {
                        Text(
                            "第三方授权 = 你允许访问本账号的第三方应用。\n" +
                                "第三方绑定 = 微信 / QQ / 微博 / Apple ID 等账号与本账号的关联，用于快捷登录。",
                            fontSize = 8.sp, color = TextSecondary, maxLines = 3,
                        )
                    }
                }
            }
            if (summary.authorizations.isNotEmpty()) {
                item(key = "auth_title") { SecuritySection("第三方授权 (${summary.authorizations.size})") }
                summary.authorizations.forEachIndexed { i, a ->
                    item(key = "auth_$i") {
                        StackedCard(height = 60.dp) {
                            Box(
                                Modifier.size(32.dp).background(SurfaceStrong, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { Icon(AppIcons.Bookmark, null, tint = TextSecondary, modifier = Modifier.size(16.dp)) }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(a.name, fontSize = 12.sp, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                a.description?.let {
                                    Text(it, fontSize = 8.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
            if (summary.bindings.isNotEmpty()) {
                item(key = "bind_title") { SecuritySection("第三方绑定 (${summary.bindings.size})") }
                summary.bindings.forEachIndexed { i, b ->
                    item(key = "bind_$i") {
                        StackedCard(height = 58.dp) {
                            Box(
                                Modifier.size(32.dp).background(SurfaceStrong, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { Icon(AppIcons.Friends, null, tint = TextSecondary, modifier = Modifier.size(16.dp)) }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(b.displayName, fontSize = 12.sp, color = TextPrimary, maxLines = 1)
                                Text("已绑定 · 可用于快捷登录", fontSize = 8.sp, color = TextSecondary)
                            }
                        }
                    }
                }
            }
            if (summary.errors.isNotEmpty()) {
                item(key = "errors") {
                    StackedCard(height = 58.dp) {
                        Column(Modifier.weight(1f)) {
                            Text("部分信息暂不可用", fontSize = 11.sp, color = TextSecondary)
                            Text(summary.errors.joinToString(" / "), fontSize = 8.sp, color = TextTertiary, maxLines = 2)
                        }
                    }
                }
            }
        }
        if (!state.loading && state.error != null && s == null) {
            item(key = "error") {
                StackedCard(height = 62.dp) {
                    Column(Modifier.weight(1f)) {
                        Text("账号安全信息读取失败", fontSize = 12.sp, color = TextPrimary)
                        Text(state.error.orEmpty(), fontSize = 8.sp, color = TextTertiary, maxLines = 2)
                    }
                }
            }
        }
        item(key = "refresh") {
            if (state.loading && s != null) WatchLoading() else StackedIconCard(
                title = "刷新",
                subtitle = "重新读取账号安全信息",
                icon = AppIcons.Refresh,
                navMotionKind = NavMotionKind.Pill,
            ) { if (!state.loading) state.reload() }
        }
    }
}

@Composable
private fun SecuritySection(title: String) {
    Text(
        title,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        color = TextSecondary,
        modifier = Modifier.fillMaxWidth().padding(start = 18.dp, top = 6.dp, bottom = 2.dp),
    )
}

@Composable
private fun ClassicDeviceCard(device: com.netmusiclite.data.AccountDevice, onClick: (() -> Unit)? = null) {
    StackedCard(height = 64.dp, onClick = onClick) {
        Box(
            Modifier.size(32.dp).background(SurfaceStrong, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(AppIcons.Watch, null, tint = TextSecondary, modifier = Modifier.size(17.dp)) }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    device.name, fontSize = 12.sp, color = TextPrimary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                if (device.current) {
                    Spacer(Modifier.width(6.dp))
                    Text("当前设备", fontSize = 8.sp, color = Accent)
                }
            }
            val meta = listOfNotNull(
                device.region,
                device.os,
                device.lastActiveTime.takeIf { it > 0L }?.let { formatDate(normalizeMs(it)) },
            ).filter { it.isNotBlank() }.joinToString(" · ")
            Text(meta.ifEmpty { "最近活跃时间未知" }, fontSize = 8.sp, color = TextSecondary, maxLines = 1)
        }
    }
}

internal fun normalizeMs(value: Long): Long = if (value in 1..9_999_999_999L) value * 1000 else value

internal fun securityPhoneLine(summary: AccountSecuritySummary): String = when {
    summary.phoneBound && summary.phone != null -> "已绑定 ${summary.phone}"
    summary.phoneBound -> "已绑定"
    else -> "未绑定"
}

internal fun securityProtectionLine(summary: AccountSecuritySummary): String = when (summary.protectionEnabled) {
    true -> "登录保护已开启"
    false -> "登录保护未开启"
    null -> "登录保护未知"
}

