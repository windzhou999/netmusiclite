package com.netmusiclite.ui.m3e

import com.netmusiclite.ui.components.WatchLoading

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import kotlinx.coroutines.launch
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.netmusiclite.data.AccountDevice
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.SessionStore
import com.netmusiclite.ui.components.CoverImage
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.components.formatCount
import com.netmusiclite.ui.components.formatDate
import com.netmusiclite.ui.components.pressStretch
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.nav.navigateWithMotion
import com.netmusiclite.ui.screens.settings.AccountCenterState
import com.netmusiclite.ui.screens.settings.AccountSecurityState
import com.netmusiclite.ui.screens.settings.normalizeMs
import com.netmusiclite.ui.screens.settings.rememberAccountCenterState
import com.netmusiclite.ui.screens.settings.rememberAccountSecurityState
import com.netmusiclite.ui.screens.settings.securityPhoneLine
import com.netmusiclite.ui.screens.settings.securityProtectionLine

@Composable
internal fun M3eAccountCenterScreen(nav: NavHostController) {
    val state = rememberAccountCenterState()
    val loggedIn = SessionStore.uid > 0L
    val accounts = SessionStore.accounts()

    M3eList(title = "账号中心") {
        item(key = "profile") {
            Card(
                onClick = {},
                modifier = Modifier.fillMaxWidth(),
                transformation = LocalItemTransformation.current,
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    CoverImage(
                        (state.detail?.avatarUrl ?: SessionStore.avatarUrl).takeIf { it.isNotEmpty() },
                        44.dp, shape = CircleShape,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            state.detail?.nickname?.ifEmpty { SessionStore.nickname }
                                ?: SessionStore.nickname.ifEmpty { if (loggedIn) "已登录" else "未登录" },
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (loggedIn) "UID ${SessionStore.uid}" else "扫码或手机号登录",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                        state.detail?.signature?.takeIf { it.isNotBlank() }?.let {
                            Text(
                                it, style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    state.detail?.level?.takeIf { it > 0 }?.let {
                        Text(
                            "LV $it", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        if (loggedIn) {
            item(key = "stats") {
                Card(
                    onClick = {},
                    modifier = Modifier.fillMaxWidth(),
                    transformation = LocalItemTransformation.current,
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        
                        M3eStat("关注", state.detail?.follows ?: -1, ({
                                nav.navigateWithMotion(Routes.userRelation(SessionStore.uid, false))
                            }))
                        M3eStat("粉丝", state.detail?.followeds ?: -1, ({
                                nav.navigateWithMotion(Routes.userRelation(SessionStore.uid, true))
                            }))
                        M3eStat("歌单", state.detail?.playlistCount ?: -1)
                        
                        M3eStat("听歌数", state.detail?.listenSongs ?: -1L)
                    }
                    Text(
                        state.durationLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    )
                }
            }
            item(key = "vip") { M3eVipCard(state) }
            item(key = "security") {
                M3eIconCard(
                    title = "账号安全",
                    icon = AppIcons.Settings,
                    subtitle = "登录设备 · 授权 · 绑定",
                    modifier = Modifier,
                ) { nav.navigateWithMotion(Routes.ACCOUNT_SECURITY) }
            }
        } else {
            item(key = "login_qr") {
                Button(
                    onClick = { nav.navigateWithMotion(Routes.LOGIN_QR) },
                    modifier = Modifier.fillMaxWidth().pressStretch(),
                    transformation = LocalItemTransformation.current,
                    icon = { Icon(AppIcons.Qr, null) },
                    label = { Text("扫码登录", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                )
            }
            item(key = "login_phone") {
                Button(
                    onClick = { nav.navigateWithMotion(Routes.ADD_ACCOUNT_PHONE) },
                    modifier = Modifier.fillMaxWidth().pressStretch(),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                    transformation = LocalItemTransformation.current,
                    icon = { Icon(AppIcons.Friends, null) },
                    label = { Text("手机号登录", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                )
            }
        }

        if (!false && (loggedIn || accounts.isNotEmpty())) {
            item(key = "switch") {
                M3eIconCard(
                    title = "切换账号",
                    icon = AppIcons.Friends,
                    subtitle = "已添加 ${accounts.size} 个账号",
                    modifier = Modifier,
                ) { nav.navigateWithMotion(Routes.SWITCH_ACCOUNT) }
            }
        }
        if (loggedIn) {
            item(key = "logout") {
                Button(
                    onClick = {
                        SessionStore.logoutCurrent()
                        PlayerEngine.clearLikes()
                        com.netmusiclite.data.PageCache.clearAccountScoped()
                        nav.navigateWithMotion(Routes.LOGIN_QR) {
                            popUpTo(Routes.HOME) { inclusive = true }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().pressStretch(),
                    colors = ButtonDefaults.filledTonalButtonColors(),
                    transformation = LocalItemTransformation.current,
                    icon = { Icon(AppIcons.Close, null) },
                    label = { Text("退出账号", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                )
            }
        }
    }
}

@Composable
private fun M3eVipCard(state: AccountCenterState) {
    val growth = state.growth
    val done = state.signedToday == true
    val claim = state.scoreInfo?.let { minOf(it.unGetAllScore, it.gap.coerceAtLeast(0L)) } ?: 0L
    val actionable = !state.signing && !state.claiming && (claim > 0L || !done)

    Card(
        onClick = {},
        modifier = Modifier.fillMaxWidth(),
        transformation = LocalItemTransformation.current,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Star, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("成长值", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    growth?.growthPoint?.toString() ?: if (state.loaded) "--" else "…",
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = MaterialTheme.typography.titleMedium.fontSize,
                )
                state.vipExpire?.let {
                    Text("VIP 到期 ${formatDate(it)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            Button(
                onClick = { if (claim > 0L) state.claimAll() else state.checkIn() },
                enabled = actionable,
                modifier = Modifier.pressStretch(enabled = actionable),
                colors = ButtonDefaults.filledTonalButtonColors(),
                label = {
                    Text(
                        when {
                            state.claiming -> "领取中"
                            state.signing -> "签到中"
                            claim > 0L -> "领取 +$claim"
                            done -> "已签到"
                            else -> "签到"
                        },
                        maxLines = 1,
                    )
                },
            )
        }
    }
}

@Composable
private fun M3eStat(label: String, value: Int, onClick: (() -> Unit)? = null) {
    M3eStat(label, value.toLong(), onClick)
}

@Composable
private fun M3eStat(label: String, value: Long, onClick: (() -> Unit)? = null) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = if (onClick != null) {
            Modifier.clip(MaterialTheme.shapes.small).clickable(onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 2.dp)
        } else Modifier,
    ) {
        Text(
            if (value < 0L) "—" else formatCount(value),
            style = MaterialTheme.typography.bodyMedium,
            fontSize = MaterialTheme.typography.titleSmall.fontSize,
        )
        Text(
            label, style = MaterialTheme.typography.labelSmall,
            color = if (onClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun M3eAccountSecurityScreen(nav: NavHostController) {
    val state = rememberAccountSecurityState()
    val summary = state.summary
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    
    var confirmKey by remember { mutableStateOf<String?>(null) }
    var kicking by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }

    M3eList(title = "账号安全") {
        if (state.loading && summary == null) {
            item(key = "loading") {
                Card(onClick = {}, modifier = Modifier.fillMaxWidth(), transformation = LocalItemTransformation.current) {
                    WatchLoading()
                }
            }
        }
        summary?.let { s ->
            item(key = "phone") { M3eSecurityRow("手机绑定", securityPhoneLine(s), AppIcons.Friends) }
            item(key = "protection") { M3eSecurityRow("登录保护", securityProtectionLine(s), AppIcons.Settings) }
            if (s.devices.isNotEmpty()) {
                item(key = "devices_title") { M3eSectionTitle("登录设备 (${s.devices.size})") }
                item(key = "devices_intro") {
                    Text(
                        "点按非当前设备可退出它的登录，不影响本机",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    )
                }
                s.devices.forEachIndexed { i, d ->
                    item(key = "device_$i") {
                        M3eDeviceCard(d) {
                            if (!d.current && !kicking) {
                                confirmKey = if (confirmKey == d.key) null else d.key
                                notice = null
                            }
                        }
                    }
                    if (!d.current && confirmKey == d.key) {
                        item(key = "device_act_$i") {
                            Card(onClick = {}, modifier = Modifier.fillMaxWidth(), transformation = LocalItemTransformation.current) {
                                Column {
                                    Text("退出「${d.name}」？", style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                    Text(
                                        "该设备需要重新登录，本机不受影响",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(
                                        Modifier.fillMaxWidth().padding(top = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    kicking = true
                                                    val ok = runCatching { com.netmusiclite.data.MusicGateway.kickDevice(d.key) }.getOrDefault(false)
                                                    kicking = false
                                                    confirmKey = null
                                                    notice = if (ok) {
                                                        state.reload()
                                                        "已退出该设备"
                                                    } else {
                                                        "当前版本不支持远程下线设备"
                                                    }
                                                }
                                            },
                                            enabled = !kicking,
                                            modifier = Modifier.weight(1f).pressStretch(enabled = !kicking),
                                        ) { Text(if (kicking) "处理中" else "退出", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }
                                        Button(
                                            onClick = { confirmKey = null },
                                            modifier = Modifier.weight(1f).pressStretch(),
                                            colors = ButtonDefaults.filledTonalButtonColors(),
                                        ) { Text("取消", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (notice != null) {
                item(key = "notice") {
                    Card(onClick = {}, modifier = Modifier.fillMaxWidth(), transformation = LocalItemTransformation.current) {
                        Text(
                            notice!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            if (s.authorizations.isNotEmpty() || s.bindings.isNotEmpty()) {
                
                item(key = "third_party_intro") {
                    Card(onClick = {}, modifier = Modifier.fillMaxWidth(), transformation = LocalItemTransformation.current) {
                        Column {
                            Text("第三方授权", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "你允许访问本账号的第三方应用。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "第三方绑定：微信 / QQ / 微博 / Apple ID 等账号与本账号的关联，用于快捷登录。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            if (s.authorizations.isNotEmpty()) {
                item(key = "auth_title") { M3eSectionTitle("第三方授权 (${s.authorizations.size})") }
                s.authorizations.forEachIndexed { i, a ->
                    item(key = "auth_$i") {
                        M3eSecurityRow(
                            a.name,
                            listOfNotNull(a.description, "已授权").joinToString(" · "),
                            AppIcons.Bookmark,
                        )
                    }
                }
            }
            if (s.bindings.isNotEmpty()) {
                item(key = "bind_title") { M3eSectionTitle("第三方绑定 (${s.bindings.size})") }
                s.bindings.forEachIndexed { i, b ->
                    item(key = "bind_$i") { M3eSecurityRow(b.displayName, "已绑定 · 可用于快捷登录", AppIcons.Friends) }
                }
            }
            if (s.errors.isNotEmpty()) {
                item(key = "errors") {
                    Card(onClick = {}, modifier = Modifier.fillMaxWidth(), transformation = LocalItemTransformation.current) {
                        Column {
                            Text("部分信息暂不可用", style = MaterialTheme.typography.bodySmall)
                            Text(
                                s.errors.joinToString(" / "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        if (!state.loading && state.error != null && summary == null) {
            item(key = "error") {
                Card(onClick = {}, modifier = Modifier.fillMaxWidth(), transformation = LocalItemTransformation.current) {
                    Column {
                        Text("账号安全信息读取失败", style = MaterialTheme.typography.bodySmall)
                        Text(
                            state.error.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                        )
                    }
                }
            }
        }
        item(key = "refresh") {
            Button(
                onClick = { if (!state.loading) state.reload() },
                modifier = Modifier.fillMaxWidth().pressStretch(),
                colors = ButtonDefaults.filledTonalButtonColors(),
                transformation = LocalItemTransformation.current,
                icon = { Icon(AppIcons.Refresh, null) },
                label = {
                    if (state.loading && summary != null) WatchLoading(size = 20.dp) else Text(
                        "刷新",
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                },
            )
        }
    }
}

@Composable
private fun M3eSecurityRow(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Card(onClick = {}, modifier = Modifier.fillMaxWidth(), transformation = LocalItemTransformation.current) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    subtitle, style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                )
            }
        }
    }
}

@Composable
private fun M3eDeviceCard(device: AccountDevice, onClick: (() -> Unit)? = null) {
    Card(onClick = onClick ?: {}, modifier = Modifier.fillMaxWidth(), transformation = LocalItemTransformation.current) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Watch, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        device.name, style = MaterialTheme.typography.titleSmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (device.current) {
                        Spacer(Modifier.width(6.dp))
                        Text("当前设备", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                val meta = listOfNotNull(
                    device.region,
                    device.os,
                    device.lastActiveTime.takeIf { it > 0L }?.let { formatDate(normalizeMs(it)) },
                ).filter { it.isNotBlank() }.joinToString(" · ")
                Text(
                    meta.ifEmpty { "最近活跃时间未知" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun M3eSectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
    )
}

