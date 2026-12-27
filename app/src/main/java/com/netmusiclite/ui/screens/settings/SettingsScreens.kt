package com.netmusiclite.ui.screens.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.fillMaxSize
import com.netmusiclite.ui.theme.Bg
import com.netmusiclite.ui.m3e.AdaptiveLazyColumn as LazyColumn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.lazy.rememberLazyListState
import com.netmusiclite.ui.components.rotaryList
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import com.netmusiclite.ui.components.pressStretch
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import com.netmusiclite.ui.components.WatchLoading
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.SessionStore
import com.netmusiclite.data.LoudnessPrefs
import com.netmusiclite.data.EqualizerPrefs
import com.netmusiclite.ui.components.CoverImage
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.components.AppListPage
import com.netmusiclite.ui.components.StackedCard
import com.netmusiclite.ui.components.StackedCardList
import com.netmusiclite.ui.components.StackedIconCard
import com.netmusiclite.ui.components.formatDate
import com.netmusiclite.ui.components.wallpaperShown
import com.netmusiclite.ui.nav.NavMotionKind
import com.netmusiclite.ui.nav.NavMotionSpec
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.nav.navigateWithMotion
import com.netmusiclite.ui.nav.popBackStackSafely
import com.netmusiclite.data.AppearancePrefs
import com.netmusiclite.data.BackgroundStore
import com.netmusiclite.data.CrashLogger
import com.netmusiclite.data.MusicGateway
import com.netmusiclite.data.PRESET_ACCENTS
import com.netmusiclite.data.PlayPageStyle
import com.netmusiclite.data.QualityPrefs
import com.netmusiclite.R
import com.netmusiclite.data.ThemeMode
import com.netmusiclite.ui.screens.login.LoginQrScreen
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.FONT_WEIGHT_LABELS
import com.netmusiclite.ui.screens.player.LyricSettingsPreview
import com.netmusiclite.ui.theme.SurfaceStrong
import com.netmusiclite.ui.theme.AccentSoft
import com.netmusiclite.ui.theme.Gold
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.TextSecondary
import com.netmusiclite.ui.theme.TextTertiary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import com.netmusiclite.update.UpdateChecker
import com.netmusiclite.update.UpdateFlow
import com.netmusiclite.update.UpdateInfo
import com.netmusiclite.ui.components.UpdateAvailableDialog
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(nav: NavHostController) {
    if (AppearancePrefs.isM3e) {
        com.netmusiclite.ui.m3e.M3eMainSettingsScreen(nav)
        return
    }
    val loudnessEnabled = LoudnessPrefs.enabled
    StackedCardList(title = "设置", progressTotal = 16, horizontalInsetPx = 10) {
        item(key = "account") {
            StackedIconCard(
                title = "账号中心",
                subtitle = if (SessionStore.uid > 0L) {
                    "${SessionStore.nickname.ifEmpty { "已登录" }} · 资料 · VIP · 账号安全"
                } else {
                    "未登录 · 扫码或手机号登录"
                },
                icon = AppIcons.Note,
                navMotionKind = NavMotionKind.Pill,
            ) { nav.navigateWithMotion(Routes.ACCOUNT) }
        }
        
        // 理由：玻璃材质的观感直接受主题明暗与种子色影响（浅色主题下玻璃 alpha 是重新标定的一套），
        // 拆成两个入口只会让人不知道该去哪调。合并后一个入口统管全部观感设置，且无重复项。
        item(key = "theme") {
            StackedIconCard(
                title = "主题",
                subtitle = themeSummary(),
                icon = AppIcons.Theme,
                navMotionKind = NavMotionKind.Pill,
            ) { nav.navigateWithMotion(Routes.THEME) }
        }

        
        //   向导里选过一次，这里给一个随时可改的出口 —— 形状决定全局圆形裁切与弧边内缩，
        //   选错会让整个界面长期变形，必须能改回来。复用向导第一页的选择界面（见 AppNav 的 Routes.SHAPE）。
        item(key = "shape") {
            StackedIconCard(
                title = "表盘形状",
                subtitle = "当前：${com.netmusiclite.data.ScreenShapePrefs.label()} · 边缘裁切适配",
                icon = AppIcons.Watch,
                navMotionKind = NavMotionKind.Pill,
            ) { nav.navigateWithMotion(Routes.SHAPE) }
        }
        
        //   各厂商 ROM 上报的通道与符号都不同（华为原始符号与标准相反、OPPO 表冠声明成 SOURCE_MOUSE），
        //   归一化无法穷举厂商 —— 给用户两个「正 / 反」开关，点选立即生效（见 data/RotaryTuning）。
        item(key = "rotary") {
            StackedIconCard(
                title = "表冠适配",
                subtitle = com.netmusiclite.data.RotaryTuning.label(),
                icon = AppIcons.Refresh,
                navMotionKind = NavMotionKind.Pill,
            ) { nav.navigateWithMotion(Routes.ROTARY) }
        }
        item(key = "quality") {
            StackedIconCard(
                title = "音质",
                subtitle = "当前：${QualityPrefs.label()}（播放与下载生效）",
                icon = AppIcons.Note,
                navMotionKind = NavMotionKind.Pill,
            ) { nav.navigateWithMotion(Routes.QUALITY) }
        }
        
        //   次日自动删除；当日按过下载按钮的日推歌曲除外；提供开关默认关闭」。
        //   与「歌曲响度均衡」同款卡片形态（左图标 + 标题副标题 + 右侧状态点），保持列表观感一致。
        item(key = "daily_cache") {
            val on = com.netmusiclite.data.DailyCachePrefs.enabled
            StackedCard(onClick = {
                com.netmusiclite.data.DailyCachePrefs.enabled = !on

                if (!on) com.netmusiclite.data.DailyCacheManager.requestCacheNow()
            }) {
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (on) Accent else SurfaceStrong),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        AppIcons.Download, contentDescription = null,
                        tint = if (on) com.netmusiclite.ui.theme.OnAccent else TextPrimary,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text("WiFi 日推自动缓存", fontSize = 14.sp, fontWeight = FontWeight.Normal, color = TextPrimary)
                    Text(
                        if (on) "已开启 · 进入软件时按当前音质缓存今日日推" else "已关闭",
                        fontSize = 8.sp, color = TextSecondary, maxLines = 1,
                    )
                    Text("次日自动删除；当天手动下载过的日推歌曲永久保留", fontSize = 8.sp, color = TextTertiary, maxLines = 1)
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .then(if (on) Modifier.background(Accent) else Modifier.border(1.dp, TextTertiary, CircleShape)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (on) {
                        Icon(AppIcons.Check, contentDescription = "已开启", tint = com.netmusiclite.ui.theme.OnAccent, modifier = Modifier.size(11.dp))
                    }
                }
            }
        }
        item(key = "loudness") {
            StackedCard(onClick = {
                val enabled = !LoudnessPrefs.enabled
                LoudnessPrefs.enabled = enabled
                PlayerEngine.setLoudnessEnabled(enabled)
            }) {
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (loudnessEnabled) Accent else SurfaceStrong),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        AppIcons.Volume, contentDescription = null,
                        tint = if (loudnessEnabled) com.netmusiclite.ui.theme.OnAccent else TextPrimary,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text("歌曲响度均衡", fontSize = 14.sp, fontWeight = FontWeight.Normal, color = TextPrimary)
                    Text(
                        if (loudnessEnabled) "已开启 · 每首歌统一到同一响度" else "已关闭",
                        fontSize = 8.sp, color = TextSecondary, maxLines = 1,
                    )
                    Text("只对齐曲目间音量，保留每首歌自身动态", fontSize = 8.sp, color = TextTertiary, maxLines = 1)
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .then(if (loudnessEnabled) Modifier.background(Accent) else Modifier.border(1.dp, TextTertiary, CircleShape)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (loudnessEnabled) {
                        Icon(AppIcons.Check, contentDescription = "已开启", tint = com.netmusiclite.ui.theme.OnAccent, modifier = Modifier.size(11.dp))
                    }
                }
            }
        }
        
        item(key = "equalizer") {
            StackedIconCard(
                title = "均衡器",
                subtitle = EqualizerPrefs.summary(),
                icon = AppIcons.NowPlaying,
                navMotionKind = NavMotionKind.Pill,
            ) { nav.navigateWithMotion(Routes.EQUALIZER) }
        }
        
        //   语义是「关闭」—— 默认关着（表冠照旧调音量），打开后播放页转表冠不再动音量。
        //   与上面响度项同款卡片形态（左图标 + 标题副标题 + 右侧状态点），保持列表观感一致。
        item(key = "crown_volume") {
            val crownOff = com.netmusiclite.data.CrownVolumePrefs.disabled
            StackedCard(onClick = {
                com.netmusiclite.data.CrownVolumePrefs.disabled = !crownOff
            }) {
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (crownOff) Accent else SurfaceStrong),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        AppIcons.Watch, contentDescription = null,
                        tint = if (crownOff) com.netmusiclite.ui.theme.OnAccent else TextPrimary,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text("关闭表冠调音量", fontSize = 14.sp, fontWeight = FontWeight.Normal, color = TextPrimary)
                    Text(
                        if (crownOff) "已关闭 · 播放页转表冠不调节音量"
                        else "已开启 · 播放页转表冠调节音量",
                        fontSize = 8.sp, color = TextSecondary, maxLines = 1,
                    )
                    Text("仅影响播放页，音量键与音量按钮不受影响", fontSize = 8.sp, color = TextTertiary, maxLines = 1)
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .then(if (crownOff) Modifier.background(Accent) else Modifier.border(1.dp, TextTertiary, CircleShape)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (crownOff) {
                        Icon(AppIcons.Check, contentDescription = "已关闭", tint = com.netmusiclite.ui.theme.OnAccent, modifier = Modifier.size(11.dp))
                    }
                }
            }
        }
        
        //   与「关闭表冠调音量」同款卡片形态；开关本身由 GestureControl 同步传感器生命周期。
        item(key = "gesture") {
            val gestureOn = com.netmusiclite.data.GesturePrefs.enabled
            val ctx = androidx.compose.ui.platform.LocalContext.current
            StackedCard(onClick = {
                if (gestureOn) {
                    com.netmusiclite.data.GestureControl.setEnabled(ctx, false)
                } else {
                    com.netmusiclite.ui.components.GestureDonationGate.requestEnable {
                        com.netmusiclite.data.GestureControl.setEnabled(ctx, true)
                    }
                }
            }) {
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (gestureOn) Accent else SurfaceStrong),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        AppIcons.Watch, contentDescription = null,
                        tint = if (gestureOn) com.netmusiclite.ui.theme.OnAccent else TextPrimary,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text("手势操控（实验性）", fontSize = 14.sp, fontWeight = FontWeight.Normal, color = TextPrimary)
                    Text(
                        if (gestureOn) "已开启 · 仅本应用前台时识别"
                        else "已关闭 · 实验性功能，默认关闭",
                        fontSize = 8.sp, color = TextSecondary, maxLines = 1,
                    )
                    Text("双指捏一捏 · 手心朝上/下切歌 · 竖腕暂停", fontSize = 8.sp, color = TextTertiary, maxLines = 1)
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .then(if (gestureOn) Modifier.background(Accent) else Modifier.border(1.dp, TextTertiary, CircleShape)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (gestureOn) {
                        Icon(AppIcons.Check, contentDescription = "已开启", tint = com.netmusiclite.ui.theme.OnAccent, modifier = Modifier.size(11.dp))
                    }
                }
            }
        }
        item(key = "gesture_help") {
            StackedIconCard(
                title = "手势说明与灵敏度",
                subtitle = "双指捏一捏 · 上/下一首 · 暂停/继续",
                icon = AppIcons.Info,
                navMotionKind = NavMotionKind.Pill,
            ) { nav.navigateWithMotion(Routes.GESTURE) }
        }

        
        
        //   名单顺序每次进入随机，页签入口固定在这里、与免责声明相邻。

        item(key = "disclaimer") {
            StackedIconCard(
                title = "使用说明",
                subtitle = "使用说明与版权说明",
                icon = AppIcons.Bookmark,
                navMotionKind = NavMotionKind.Pill,
            ) { nav.navigateWithMotion(Routes.DISCLAIMER) }
        }
        
        item(key = "about") {
            StackedIconCard(
                title = "关于应用",
                subtitle = "版本 · 作者 · 项目地址",
                icon = AppIcons.Info,
                navMotionKind = NavMotionKind.Pill,
            ) { nav.navigateWithMotion(Routes.ABOUT) }
        }
        
        
        

        item(key = "donate") {
            StackedIconCard(
                title = "捐赠作者",
                subtitle = "微信 / 支付宝扫码支持作者",
                icon = AppIcons.Heart,
                iconTint = Accent,
                navMotionKind = NavMotionKind.Pill,
            ) { nav.navigateWithMotion(Routes.DONATE) }
        }
        item(key = "code_references") {
            StackedIconCard(title = "代码引用", subtitle = "开源项目与许可", icon = AppIcons.Info, navMotionKind = NavMotionKind.Pill) {
                nav.navigateWithMotion(Routes.CODE_REFERENCES)
            }
        }
        item(key = "credit") {
            Text(
                "作者：昼小风\n未经授权请勿转载",
                fontSize = 9.sp, color = TextTertiary, lineHeight = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
            )
        }
    }
}

 
private fun themeSummary(): String {
    val color = if (AppearancePrefs.dynamicColor) "自动取色" else AppearancePrefs.accentLabel()
    
    //   自定义壁纸全程不露面（外围页由模糊封面顶替），还报「自定义背景」就是骗人。
    val bg = when {
        AppearancePrefs.coverBackground -> "封面背景"
        AppearancePrefs.coverBlurOuter -> "封面模糊背景"
        BackgroundStore.ready -> "自定义背景"
        else -> "默认背景"
    }
    return "${AppearancePrefs.modeLabel()} · $color · $bg"
}

 
@Composable
fun SwitchAccountScreen(nav: NavHostController) {
    val accounts = SessionStore.accounts()

    StackedCardList(
        title = "切换账号",
        titleSubtitle = "当前账号排在最前",
        progressTotal = accounts.size + 1,
    ) {
        accounts.forEachIndexed { i, acc ->
            item(key = "acc_${acc.uid}_$i") {
                StackedCard(
                    onClick = {
                        SessionStore.applyAccount(acc)
                        
                        PlayerEngine.clearLikes()
                        com.netmusiclite.data.PageCache.clearAccountScoped()
                        PlayerEngine.refreshLikes()
                        nav.popBackStackSafely()
                    },
                ) {
                    CoverImage(acc.avatarUrl?.ifEmpty { null }, 36.dp, shape = CircleShape)
                    Spacer(Modifier.width(11.dp))
                    Column {
                        Text(acc.nickname.ifEmpty { "账号 ${acc.uid}" }, fontSize = 12.sp, color = TextPrimary, maxLines = 1)
                        if (i == 0) Text("当前使用", fontSize = 9.sp, color = Accent)
                    }
                }
            }
        }
        item(key = "add") {
            StackedIconCard(
                title = "添加账号",
                subtitle = "扫码或手机号登录新账号",
                icon = AppIcons.Plus,
                iconTint = Accent,
                navMotionKind = NavMotionKind.Pill,
            ) { nav.navigateWithMotion(Routes.ADD_ACCOUNT_QR) }
        }
    }
}

 
@Composable
fun AddAccountQrScreen(nav: NavHostController) {
    LoginQrScreen(
        heading = "添加账号\n扫码登录",
        onLoggedIn = { nav.popBackStackSafely() },
        onPhoneLogin = { nav.navigateWithMotion(Routes.ADD_ACCOUNT_PHONE, NavMotionSpec(NavMotionKind.Pill)) },
    )
}

// 主设置页不再保留独立入口，Routes.BG_SETTING 也已移除 —— 同一个功能不允许存在两套 UI。

 
@Composable
fun DisclaimerScreen(nav: NavHostController) {
    val paragraphs = remember { DISCLAIMER_TEXT.trim().split("\n\n") }
    com.netmusiclite.ui.components.AppListPage(title = "使用说明") {
        itemsIndexed(paragraphs, key = { i, _ -> i }) { _, para ->
            Text(
                para,
                fontSize = 9.sp,
                color = TextPrimary.copy(alpha = 0.9f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
    }
}

private val DISCLAIMER_TEXT = """NetMusicLite 使用说明

本工程为个人学习与技术研究而编写的 Wear OS 客户端实现。

一、非官方说明
本工程与任何音乐平台或硬件厂商均无隶属、合作或授权关系，相关名称与商标权利归其各自权利人所有。

二、使用限制
请勿将本工程用于任何侵犯著作权或商业用途的二次分发。

三、知识产权
界面代码与本地逻辑按仓库许可证提供，第三方开源库的权利归其各自作者所有。"""

 
@Composable
fun ConsentScreen(onAgree: () -> Unit, onDecline: () -> Unit) {
    val paragraphs = remember { DISCLAIMER_TEXT.trim().split("\n\n") }
    val listState = rememberLazyListState()
    Box(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .rotaryList(listState)
    ) {
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.height(30.dp))
            Text(
                "欢迎使用 NetMusicLite",
                fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            )
            Text(
                "第三方客户端 · 使用前请阅读并同意以下协议",
                fontSize = 9.sp, color = TextSecondary,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
            ) {
                itemsIndexed(paragraphs, key = { i, _ -> i }) { _, para ->
                    Text(
                        para,
                        fontSize = 9.sp, color = TextPrimary.copy(alpha = 0.9f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 5.dp),
                    )
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "不同意并退出", fontSize = 10.sp, color = TextSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(SurfaceStrong)
                        .pressStretch().clickable { onDecline() }
                        .padding(horizontal = 13.dp, vertical = 8.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "同意并继续", fontSize = 10.sp, fontWeight = FontWeight.Normal,
                    color = com.netmusiclite.ui.theme.OnAccent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Accent)
                        .pressStretch().clickable { onAgree() }
                        .padding(horizontal = 15.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
internal fun ThemeSettingsScreen(nav: NavHostController, section: ThemeSection? = null) {
    if (AppearancePrefs.isM3e) {
        com.netmusiclite.ui.m3e.M3eThemeSettingsScreen(nav, section)
        return
    }
    if (section != null) {
        StackedCardList(title = section.title) {
            when (section) {
                ThemeSection.Colors -> classicColors()
                ThemeSection.Background -> classicBackground(nav)
                ThemeSection.Player -> classicPlayer()
                ThemeSection.Font -> classicFont()
                ThemeSection.Lyrics -> Unit
            }
        }
        return
    }
    fun applyThemeStyle(style: String) {
        AppearancePrefs.setInterfaceStyle(style)
        // 第一次使用该主题 → 强制观看对应手势指南（看完自动返回本页）
        if (!com.netmusiclite.data.GuideStore.seen(style)) {
            nav.navigateWithMotion(
                Routes.GUIDE_QUICK,
                com.netmusiclite.ui.nav.NavMotionSpec(NavMotionKind.Directional),
            )
        }
    }

    StackedCardList(title = "主题") {
        item(key = "interface_classic") {
            StackedIconCard(
                title = "经典",
                subtitle = "已选中",
                icon = AppIcons.Check,
            ) { applyThemeStyle("classic") }
        }
        item(key = "interface_m3e") {
            StackedIconCard(
                title = "M3E",
                subtitle = "Material 3 Expressive",
                icon = AppIcons.Theme,
            ) { applyThemeStyle("m3e") }
        }
        item(key = "brightness") {
            StackedCard(height = 90.dp, onClick = { AppearancePrefs.updateBackgroundBrightness(1f) }) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("背景明暗  "+(AppearancePrefs.backgroundBrightness * 100).roundToInt()+"%", fontSize = 12.sp, color = TextPrimary)
                    androidx.compose.material3.Slider(
                        value = AppearancePrefs.backgroundBrightness,
                        onValueChange = AppearancePrefs::updateBackgroundBrightness,
                        steps = 29, valueRange = 0f..1.5f,
                    )
                    Text("点按卡片恢复 100%", fontSize = 9.sp, color = TextSecondary)
                }
            }
        }
        ThemeSection.entries.forEach { section ->
            item(key = section.route) {
                StackedIconCard(
                    title = section.title,
                    subtitle = section.summary(),
                    icon = section.icon,
                    navMotionKind = NavMotionKind.Pill,
                ) { nav.navigateWithMotion(section.route) }
            }
        }
        item(key = "low_performance_mode") {
            val checked = AppearancePrefs.lowPerformanceMode
            StackedCard(onClick = { AppearancePrefs.updateLowPerformanceMode(!checked) }) {
                Text("低性能模式", Modifier.weight(1f), fontSize = 12.sp, color = TextPrimary)
                androidx.compose.material3.Switch(checked, AppearancePrefs::updateLowPerformanceMode)
            }
        }
    }
}

private fun LazyListScope.classicColors() {
    val mode = AppearancePrefs.mode
    val dynamicOn = AppearancePrefs.dynamicColor
    val bgLive = wallpaperShown()
    item(key = "mode") {
        StackedCard(height = 92.dp) {
            Column(Modifier.weight(1f)) {
                Text("外观模式", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Normal)
                Spacer(Modifier.height(3.dp))
                Text(
                    when (mode) {
                        
                        //   副标题报出**当前实际解析结果**（跟随封面现在是浅还是深），
                        //   否则选完之后没有地方能看到它此刻按封面判成了什么。
                        ThemeMode.COVER_BLUR ->
                            "跟随封面自动明暗 · 当前${if (AppearancePrefs.isLight) "浅色" else "深色"}"
                        ThemeMode.LIGHT -> "全站浅色"
                        else -> "全站深色"
                    },
                    fontSize = 9.sp, color = TextSecondary, maxLines = 1,
                )
                Spacer(Modifier.height(7.dp))
                Row(Modifier.fillMaxWidth()) {
                    // ⚠ 只保留三个选项：原「跟随系统」已移除 —— 手表系统深浅恒定，
                    //   它与「深色」效果完全相同，是个点下去看不出区别的冗余项。
                    ModeChip("深色", mode == ThemeMode.DARK) {
                        AppearancePrefs.setMode(ThemeMode.DARK)
                    }
                    ModeChip("浅色", mode == ThemeMode.LIGHT) {
                        AppearancePrefs.setMode(ThemeMode.LIGHT)
                    }
                    
                    // 之上不冲突 —— 那个管播放器组底图，这个管全 App 明暗。
                    ModeChip("封面模糊", mode == ThemeMode.COVER_BLUR) {
                        AppearancePrefs.setMode(ThemeMode.COVER_BLUR)
                    }
                }
            }
        }
    }
    
    //   打开 = 外围页（主页等非播放器组页面）保留原有取色/壁纸机制，模糊只在播放页
    //   及其附属页生效；关闭（默认）= 外围页背景也用模糊封面（与播放页同一张底）。
    //   播放器组三页不受本开关影响，仍听「播放页面风格」。
    if (mode == ThemeMode.COVER_BLUR) {
        item(key = "cover_keep_tint") {
            StackedCard(height = 68.dp) {
                Column(Modifier.weight(1f)) {
                    Text("保留取色", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Normal)
                    Text(
                        if (AppearancePrefs.coverKeepTint) {
                            "外围页继续用取色/壁纸，模糊只在播放页生效"
                        } else {
                            "主页等外围页的背景也用模糊封面"
                        },
                        fontSize = 9.sp, color = TextSecondary, maxLines = 2,
                    )
                }
                androidx.compose.material3.Switch(
                    checked = AppearancePrefs.coverKeepTint,
                    onCheckedChange = { AppearancePrefs.setCoverKeepTint(it) },
                )
            }
        }
    }
    item(key = "dynamic") {
        StackedCard(height = 68.dp) {
            Column(Modifier.weight(1f)) {
                Text("跟随壁纸取色", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Normal)
                Text(
                    AppearancePrefs.dynamicSourceLabel(bgLive),
                    fontSize = 9.sp, color = TextSecondary, maxLines = 2,
                )
            }
            androidx.compose.material3.Switch(
                checked = dynamicOn,
                onCheckedChange = { AppearancePrefs.setDynamicColor(it) },
            )
        }
    }
    item(key = "seed") {
        StackedCard(height = 142.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text("种子色", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Normal)
                Text(
                    if (dynamicOn) "已由上方自动取色接管，关闭后生效" else "Material 3 由种子色派生整套配色",
                    fontSize = 8.sp, color = TextTertiary, maxLines = 1,
                )
                Spacer(Modifier.height(6.dp))
                // 自动取色开启时整块变淡且不可点 —— 消除「点了没反应」的重复感
                Column(Modifier.alpha(if (dynamicOn) 0.35f else 1f)) {
                    PRESET_ACCENTS.chunked(4).forEach { rowColors ->
                        Row {
                            rowColors.forEach { c -> AccentSwatch(c, enabled = !dynamicOn) }
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.classicBackground(nav: NavHostController) {
    val mode = AppearancePrefs.mode
    val playStyle = AppearancePrefs.playStyle
    val bgReady = BackgroundStore.ready
    val bgLive = wallpaperShown()
    item(key = "classic_cover_background") {
        StackedCard(onClick = { AppearancePrefs.setClassicCoverBackgroundEnabled(!AppearancePrefs.coverBackground) }) {
            Column(Modifier.weight(1f)) {
                Text("封面背景", fontSize = 12.sp, color = TextPrimary)
                Text("全局显示当前歌曲封面原图", fontSize = 9.sp, color = TextSecondary)
            }
            androidx.compose.material3.Switch(
                checked = AppearancePrefs.coverBackground,
                onCheckedChange = AppearancePrefs::setClassicCoverBackgroundEnabled,
            )
        }
    }
    if (!AppearancePrefs.coverBackground && (mode == ThemeMode.COVER_BLUR || playStyle == PlayPageStyle.COVER_BLUR)) {
        item(key = "cover_blur_flow") {
            StackedCard(height = 68.dp) {
                Column(Modifier.weight(1f)) {
                    Text("封面模糊流动", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Normal)
                    Text(
                        if (AppearancePrefs.coverBlurFlow) {
                            "模糊背景缓慢呼吸游动"
                        } else {
                            "保持静态模糊背景（更省电）"
                        },
                        fontSize = 9.sp, color = TextSecondary, maxLines = 2,
                    )
                }
                androidx.compose.material3.Switch(
                    checked = AppearancePrefs.coverBlurFlow,
                    onCheckedChange = { AppearancePrefs.setCoverBlurFlow(it) },
                )
            }
        }
        if (!AppearancePrefs.coverBlurFlow) {
            item(key = "cover_blur_strength") {
                StackedCard(height = 88.dp) {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("封面模糊强度", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Normal)
                            Spacer(Modifier.weight(1f))
                            Text(
                                "${(AppearancePrefs.coverBlurStrength * 100).roundToInt()}%",
                                fontSize = 10.sp, color = Accent, fontWeight = FontWeight.Normal,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        androidx.compose.material3.Slider(
                            value = AppearancePrefs.coverBlurStrength,
                            // 5% 一档：拖动时不至于每一帧都触发底图重算（σ 变了要重糊整张）
                            onValueChange = {
                                AppearancePrefs.setCoverBlurStrength((it * 20f).roundToInt() / 20f)
                            },
                            valueRange = AppearancePrefs.MIN_COVER_BLUR_STRENGTH..1f,
                            steps = 15,
                        )
                    }
                }
            }
        }
    }
    if (!AppearancePrefs.coverBackground) {
        item(key = "pick") {
            StackedIconCard(
                title = if (bgReady) "更换背景图" else "选择背景图",
                subtitle = if (bgReady) "背景已启用，选择即覆盖" else "内置相册，扫描系统图片任选一张",
                icon = AppIcons.ImageIc,
                navMotionKind = NavMotionKind.Pill,
                onClick = { nav.navigateWithMotion(Routes.GALLERY) },
            )
        }
        item(key = "dim") {
            StackedCard(height = 88.dp) {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text("背景压暗", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Normal)
                    Spacer(Modifier.height(8.dp))
                    // 系统默认 Slider 样式（M3 默认配色/高度/手势）
                    androidx.compose.material3.Slider(
                        value = BackgroundStore.dim,
                        onValueChange = { BackgroundStore.updateDim(it) },
                        valueRange = 0.2f..0.8f,
                    )
                }
            }
        }
        item(key = "bg_blur") {
            StackedCard(height = 88.dp) {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text("背景模糊强度", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Normal)
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.material3.Slider(
                        value = BackgroundStore.bgBlur,
                        onValueChange = { BackgroundStore.updateBgBlur(it) },
                        valueRange = 0f..1f,
                    )
                }
            }
        }
    }
    
    //   开关出现条件从「已选背景图」放宽为「背景图真的在画 **或** 浅色主题」——
    //   浅色无图（或图被封面模糊顶掉）时 frostedGlass 走「透底轻玻璃」分支
    //   （白 72% + 高光描边），开关不再空转。
    //   （历史上这里还留着「深色无图固定黑色半透明兜底、开关继续隐藏」一条 ——
    
    
    //   封面模糊主题下壁纸虽在库里却全程不露面，开关/滑杆要按真实分支显示。
    
    //   专辑封面底色模糊」：深色 + 无壁纸时**不再固定纯色兜底** —— 取样底改用当前歌曲
    //   封面模糊成的底图（页面底本就是封面取色，封面即那台「默认壁纸」）。
    //   于是这个开关在这两种场合都有可见区别（开 = 封面模糊玻璃卡 / 关 = 纯色卡片），
    //   条件从「壁纸在画 或 浅色主题」放宽为**恒显示**，不再有「切了没区别所以藏起来」的场合。
    item(key = "card_style") {
        StackedCard(height = 66.dp) {
            Column(Modifier.weight(1f)) {
                Text("玻璃卡片", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Normal)
                Text(
                    when {
                        !BackgroundStore.cardGlass -> if (bgLive) "纯黑半透明，更沉稳省电" else "纯色卡片，更沉稳省电"
                        bgLive -> "毛玻璃取样，透出背景"
                        AppearancePrefs.isLight -> "轻玻璃透出页面底色（浅色主题）"
                        else -> "毛玻璃取样，透出封面模糊"
                    },
                    fontSize = 9.sp, color = TextSecondary,
                )
            }
            androidx.compose.material3.Switch(
                checked = BackgroundStore.cardGlass,
                onCheckedChange = { BackgroundStore.updateCardGlass(it) },
            )
        }
    }
    
    //   滑杆只属于「浅色 + 壁纸没露面」的轻玻璃形态 —— 壁纸在画时的玻璃形态
    //   控制是「卡片模糊强度」。值越大越透（卡片越「轻」），往左拖 = 更实、文字对比更强。
    if (!bgLive && AppearancePrefs.isLight && BackgroundStore.cardGlass) {
        item(key = "card_transparency") {
            StackedCard(height = 88.dp) {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text("玻璃透明度", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Normal)
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.material3.Slider(
                        value = BackgroundStore.cardTransparency,
                        onValueChange = { BackgroundStore.updateCardTransparency(it) },
                        valueRange = 0.05f..0.7f,
                    )
                }
            }
        }
    }
    // 卡片模糊滑杆只在「玻璃卡片 **且** 壁纸真的在画」时出现 ——
    // 条件与 frostedGlass() 的取样分支一致，没可调对象时不显示。
    if (bgLive && BackgroundStore.cardGlass) {
        item(key = "card_blur") {
            StackedCard(height = 88.dp) {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text("卡片模糊强度", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Normal)
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.material3.Slider(
                        value = BackgroundStore.cardBlur,
                        onValueChange = { BackgroundStore.updateCardBlur(it) },
                        valueRange = 0f..1f,
                    )
                }
            }
        }
    }
    if (bgReady) {
        // 原「播放页/歌词页保留取色」开关已被上方「播放页面风格」三选一取代：
        // 取色 = 开关打开（默认）；自定义 = 关掉开关、播放器组透出背景图。
        item(key = "reset") {
            StackedIconCard(
                title = "恢复默认背景",
                subtitle = "移除自定义背景图",
                icon = AppIcons.Refresh,
                iconTint = Accent,
            ) {
                BackgroundStore.clear()
                // 壁纸没了「自定义」就无底可透：一并回落到取色，避免下次设了新壁纸时
                // 播放页风格被静默改回自定义（用户会当成 bug）
                if (AppearancePrefs.playStyle == PlayPageStyle.CUSTOM) {
                    AppearancePrefs.setPlayStyle(PlayPageStyle.AMBIENT)
                }
            }
        }
    }
}

private fun LazyListScope.classicPlayer() {
    item(key = "seek_style") {
        StackedCard(height = 76.dp) {
            Column(Modifier.weight(1f)) {
                Text("进度调整器", fontSize = 12.sp, color = TextPrimary)
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth()) {
                    ModeChip("圆环", !AppearancePrefs.linearSeek) { AppearancePrefs.selectLinearSeek(false) }
                    ModeChip("进度条", AppearancePrefs.linearSeek) { AppearancePrefs.selectLinearSeek(true) }
                }
            }
        }
    }
    val mode = AppearancePrefs.mode
    val playStyle = AppearancePrefs.playStyle
    val customVisible = AppearancePrefs.playStyleCustomVisible
    if (AppearancePrefs.horologistAvailable) {
        item(key = "classic_player_layout") {
            val google = AppearancePrefs.classicGooglePlayer
            StackedCard(height = 76.dp) {
                Column(Modifier.weight(1f)) {
                    Text("播放器风格", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Normal)
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth()) {
                        ModeChip("经典", !google) { AppearancePrefs.selectClassicGooglePlayer(false) }
                        ModeChip("谷歌原生", google) { AppearancePrefs.selectClassicGooglePlayer(true) }
                    }
                }
            }
        }
    }
    if (AppearancePrefs.coverBackground) return
    item(key = "player_cover") {
        StackedCard(onClick = { AppearancePrefs.selectPlayerCover(!AppearancePrefs.playerCover) }) {
            Column(Modifier.weight(1f)) {
                Text("封面", fontSize = 12.sp, color = TextPrimary)
                Text("播放页直接显示封面原图", fontSize = 9.sp, color = TextSecondary)
            }
            androidx.compose.material3.Switch(AppearancePrefs.playerCover, AppearancePrefs::selectPlayerCover)
        }
    }
    item(key = "play_style") {
        StackedCard(height = 92.dp) {
            Column(Modifier.weight(1f)) {
                Text(if (AppearancePrefs.playerCover) "歌词与更多页背景" else "播放页面背景", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Normal)
                Spacer(Modifier.height(3.dp))
                Text(
                    when (playStyle) {
                        PlayPageStyle.COVER_BLUR -> "封面放大重模糊打底，歌词逐字点亮"
                        PlayPageStyle.CUSTOM -> "播放页透出自定义壁纸"
                        else -> "歌曲封面主色作底，与全站氛围一致"
                    },
                    fontSize = 9.sp, color = TextSecondary, maxLines = 1,
                )
                Spacer(Modifier.height(7.dp))
                Row(Modifier.fillMaxWidth()) {
                    ModeChip("取色", playStyle == PlayPageStyle.AMBIENT) {
                        AppearancePrefs.setPlayStyle(PlayPageStyle.AMBIENT)
                    }
                    ModeChip("封面模糊", playStyle == PlayPageStyle.COVER_BLUR) {
                        AppearancePrefs.setPlayStyle(PlayPageStyle.COVER_BLUR)
                    }
                    // 没有壁纸就没有可透出的东西，这个选项不显示（存量选择也会回落取色）
                    if (customVisible) {
                        ModeChip("自定义", playStyle == PlayPageStyle.CUSTOM) {
                            AppearancePrefs.setPlayStyle(PlayPageStyle.CUSTOM)
                        }
                    }
                }
            }
        }
    }
    
    //   浅色外观 + 封面模糊时，出现『使用深色封面模糊』开关」：
    //   开 = 播放器组三页整体（底图明暗 + 卡片/文字/强调色）对调到另一种明暗；
    //   关（默认）= 跟随外观模式，升级后观感不变。
    //   外观模式选「封面模糊」时没有可对调的方向（本来就逐封面自动明暗），不显示本开关。
    if (playStyle == PlayPageStyle.COVER_BLUR &&
        (mode == ThemeMode.DARK || mode == ThemeMode.LIGHT)
    ) {
        val toLight = mode == ThemeMode.DARK
        item(key = "cover_blur_invert") {
            StackedCard(height = 68.dp) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (toLight) "使用浅色封面模糊" else "使用深色封面模糊",
                        fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Normal,
                    )
                    Text(
                        if (toLight) "播放页/歌词页改用浅色观感"
                        else "播放页/歌词页改用深色观感",
                        fontSize = 9.sp, color = TextSecondary, maxLines = 2,
                    )
                }
                androidx.compose.material3.Switch(
                    checked = AppearancePrefs.coverBlurInvert,
                    onCheckedChange = { AppearancePrefs.setCoverBlurInvert(it) },
                )
            }
        }
    }
}

private fun LazyListScope.classicFont() {
    item(key = "font_size") {
        StackedCard(height = 88.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("界面字号", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Normal)
                    Spacer(Modifier.weight(1f))
                    Text(
                        "${(AppearancePrefs.fontScale * 100).roundToInt()}%",
                        fontSize = 10.sp, color = Accent, fontWeight = FontWeight.Normal,
                    )
                }
                Spacer(Modifier.height(4.dp))
                androidx.compose.material3.Slider(
                    value = AppearancePrefs.fontScale,
                    onValueChange = { AppearancePrefs.setFontScale(it) },
                    valueRange = 0.8f..1.3f, // 6 档：80% / 90% / 100% / 110% / 120% / 130%
                    steps = 4,
                )
            }
        }
    }
    item(key = "font_weight") {
        StackedCard(height = 88.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("界面字重", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Normal)
                    Spacer(Modifier.weight(1f))
                    Text(
                        FONT_WEIGHT_LABELS.getOrElse(AppearancePrefs.fontWeightLevel) { "标准" },
                        fontSize = 10.sp, color = Accent, fontWeight = FontWeight.Normal,
                    )
                }
                Spacer(Modifier.height(4.dp))
                androidx.compose.material3.Slider(
                    value = AppearancePrefs.fontWeightLevel.toFloat(),
                    onValueChange = { AppearancePrefs.setFontWeightLevel(it.roundToInt()) },
                    valueRange = 0f..3f, // 4 档：细 / 标准 / 加粗 / 特粗
                    steps = 2,
                )
            }
        }
    }
}

@Composable
fun ClassicLyricSettingsScreen() {
    StackedCardList(title = "歌词") {
        item(key = "lyrics_preview") {
            LyricSettingsPreview(TextPrimary)
        }
        item(key = "lyric_percent") {
            StackedCard(height = 100.dp, onClick = { AppearancePrefs.setLyricPercent(100) }) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("字体大小  ${AppearancePrefs.lyricPercent}%", fontSize = 12.sp, color = TextPrimary)
                    androidx.compose.material3.Slider(
                        value = AppearancePrefs.lyricPercent.toFloat(),
                        onValueChange = { AppearancePrefs.setLyricPercent((it / 10f).roundToInt() * 10) },
                        valueRange = 80f..140f, steps = 5,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("点按卡片恢复默认", fontSize = 9.sp, color = TextSecondary)
                }
            }
        }
        item(key = "lyric_weight") {
            StackedCard(height = 100.dp, onClick = { AppearancePrefs.setLyricWeight(AppearancePrefs.DEFAULT_LYRIC_WEIGHT) }) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("字体粗细  ${AppearancePrefs.lyricWeight}", fontSize = 12.sp, color = TextPrimary)
                    androidx.compose.material3.Slider(
                        value = AppearancePrefs.lyricWeight.toFloat(),
                        onValueChange = { AppearancePrefs.setLyricWeight((it / 100f).roundToInt() * 100) },
                        valueRange = 300f..900f, steps = 5,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("点按卡片恢复默认", fontSize = 9.sp, color = TextSecondary)
                }
            }
        }
        item(key = "lyricTranslation") {
            val checked = AppearancePrefs.lyricTranslation
            StackedCard(onClick = { AppearancePrefs.setLyricTranslation(!checked) }) {
                Text("显示翻译", Modifier.weight(1f), fontSize = 12.sp, color = TextPrimary)
                androidx.compose.material3.Switch(checked, AppearancePrefs::setLyricTranslation)
            }
        }
        item(key = "lyricKeepScreenOn") {
            val checked = AppearancePrefs.lyricKeepScreenOn
            StackedCard(onClick = { AppearancePrefs.setLyricKeepScreenOn(!checked) }) {
                Text("歌词页屏幕常亮", Modifier.weight(1f), fontSize = 12.sp, color = TextPrimary)
                androidx.compose.material3.Switch(checked, AppearancePrefs::setLyricKeepScreenOn)
            }
        }
        item(key = "lyricBlur") {
            val checked = AppearancePrefs.lyricBlur
            StackedCard(onClick = { AppearancePrefs.setLyricBlur(!checked) }) {
                Text("非当前行模糊", Modifier.weight(1f), fontSize = 12.sp, color = TextPrimary)
                androidx.compose.material3.Switch(checked, AppearancePrefs::setLyricBlur)
            }
        }
        item(key = "lyricSweep") {
            val checked = AppearancePrefs.lyricSweep
            StackedCard(onClick = { AppearancePrefs.setLyricSweep(!checked) }) {
                Text("逐字扫光", Modifier.weight(1f), fontSize = 12.sp, color = TextPrimary)
                androidx.compose.material3.Switch(checked, AppearancePrefs::setLyricSweep)
            }
        }
        item(key = "lowPerformanceLyrics") {
            val checked = AppearancePrefs.lowPerformanceLyrics
            StackedCard(onClick = { AppearancePrefs.setLowPerformanceLyrics(!checked) }) {
                Text("低性能歌词", Modifier.weight(1f), fontSize = 12.sp, color = TextPrimary)
                androidx.compose.material3.Switch(checked, AppearancePrefs::setLowPerformanceLyrics)
            }
        }
        item(key = "lyric_hint") {
            Text("低性能模式暂停模糊与扫光，保留原有偏好。", color = TextSecondary,
                fontSize = 10.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}

 
@Composable
private fun androidx.compose.foundation.layout.RowScope.ModeChip(
    label: String, selected: Boolean, onClick: () -> Unit,
) {
    Box(
        Modifier
            .weight(1f)
            .padding(end = 6.dp)
            .clip(RoundedCornerShape(50))
            .background(if (selected) Accent else SurfaceStrong)
            .pressStretch().clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onClick() }
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, fontSize = 10.sp, maxLines = 1,
            color = if (selected) com.netmusiclite.ui.theme.OnAccent else TextPrimary,
            fontWeight = FontWeight.Normal,
        )
    }
}

@Composable
private fun AccentSwatch(color: Color, enabled: Boolean = true) {
    val selected = enabled && AppearancePrefs.accent == color
    val isLight = color.luminance() > 0.8f
    Box(
        Modifier
            .padding(end = 10.dp, bottom = 4.dp)
            .size(26.dp)
            .clip(CircleShape)
            .background(color)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = when {
                    selected && isLight -> Color.Black
                    selected -> TextPrimary
                    // 浅色块（白/亮色）在深浅两种底上本身就有对比，不需要描边；
                    // 深色块用跟随主题的弱描边（深色主题白 16% / 浅色主题黑 16%）
                    isLight -> Color.Transparent
                    else -> TextPrimary.copy(alpha = 0.16f)
                },
                shape = CircleShape,
            )
            .pressStretch().clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
            ) {
                AppearancePrefs.setAccent(color)
            },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                AppIcons.Check, null,
                tint = if (isLight) Color.Black else Color.White,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

 
@Composable
fun QualityScreen(nav: NavHostController) {
    var current by remember { mutableStateOf(QualityPrefs.level) }
    var vipValid by remember { mutableStateOf<Boolean?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        vipValid = runCatching { MusicGateway.vipExpire(SessionStore.uid) }.getOrNull()
            ?.takeIf { it > System.currentTimeMillis() } != null
    }
    LaunchedEffect(toast) { if (toast != null) { delay(2000); toast = null } }

    data class Opt(val id: String, val label: String, val desc: String)
    val opts = listOf(
        Opt("standard", "标准", "普通音质，最省流量"),
        Opt("exhigh", "较高", "320kbps，音质更好"),
        
        //   用户下载后拿到的就是 .flac 文件（不再是有损 aac 冒充 mp3）。
        Opt("lossless", "无损", "FLAC 无损压缩，需 VIP"),
    )

    Box(Modifier.fillMaxSize()) {
        StackedCardList(title = "音质", progressTotal = opts.size) {
            opts.forEach { o ->
                item(key = o.id) {
                    val locked = o.id == "lossless" && vipValid == false
                    val selected = current == o.id
                    StackedCard(onClick = {
                        when {
                            locked -> { toast = "无损音质需要开通 VIP" }
                            current == o.id -> Unit
                            else -> { QualityPrefs.level = o.id; current = o.id }
                        }
                    }) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                o.label, fontSize = 12.sp, fontWeight = FontWeight.Normal,
                                color = if (selected) Accent else TextPrimary,
                            )
                            Text(
                                if (locked) "需开通 VIP（当前账号无有效会员）" else o.desc,
                                fontSize = 9.sp, color = TextSecondary,
                            )
                        }
                        if (selected) {
                            Icon(AppIcons.Check, null, tint = Accent, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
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

@Composable
fun AboutScreen(nav: NavHostController) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val versionName = remember {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "未知"
    }
    val githubUrl = "https://github.com/windzhou999/netmusiclite"
    // 自定义图文行按实际高度排版，避免滚到边缘时相互覆盖。
    AppListPage(title = "关于应用", m3eMode = com.netmusiclite.ui.m3e.M3eListMode.SINK) {
        item(key = "header") {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp, bottom = 4.dp),
            ) {
                Box(
                    Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFFFFFF))
                        .border(1.dp, TextTertiary.copy(alpha = 0.55f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_launcher_foreground),
                        contentDescription = "应用图标",
                        modifier = Modifier.size(58.dp),
                    )
                }
                Spacer(Modifier.height(7.dp))
                Text("NetMusicLite", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            }
        }
        item(key = "version") {
            Text(
                "版本 $versionName",
                fontSize = 10.sp, color = TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
            )
        }
        item(key = "author") {
            Text(
                "作者 昼小风",
                fontSize = 10.sp, color = TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
            )
        }
        item(key = "github") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(SurfaceStrong)
                    .pressStretch().clickable {
                        
                        //   不再尝试拉起浏览器 —— 手表上既打不开网页、粘贴场景也在手机端，
                        //   复制是最稳的一步动线。Android 10+ 后台读剪贴板受限，但这里写剪贴板
                        //   是前台交互动作，不受影响。
                        val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                            as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("NetMusicLite", githubUrl))
                        android.widget.Toast.makeText(ctx, "已复制项目地址", android.widget.Toast.LENGTH_SHORT).show()
                    }
                    .padding(horizontal = 13.dp, vertical = 8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("GitHub 项目地址", fontSize = 11.sp, fontWeight = FontWeight.Normal, color = TextPrimary)
                    Text(githubUrl, fontSize = 8.sp, color = TextSecondary, maxLines = 1)
                }
                Icon(AppIcons.ChevronRight, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(14.dp))
            }
        }
        item(key = "update") {
            CheckUpdateItem()
        }
        item(key = "export_crash") {
            ExportCrashItem()
        }
        item(key = "note") {
            Text(
                "本应用为非官方第三方客户端\n仅供学习交流 · GPL-3.0 开源",
                fontSize = 8.sp, color = TextTertiary, lineHeight = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun ExportCrashItem() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var exporting by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(50))
            .background(SurfaceStrong)
            .pressStretch().clickable {
                if (exporting) return@clickable
                exporting = true
                scope.launch {
                    val n = withContext(Dispatchers.IO) { CrashLogger.exportAll(ctx) }
                    exporting = false
                    android.widget.Toast.makeText(
                        ctx,
                        if (n > 0) "已导出 $n 份日志" else "没有可导出的日志",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            }
            .padding(horizontal = 13.dp, vertical = 8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("导出崩溃日志", fontSize = 11.sp, fontWeight = FontWeight.Normal, color = TextPrimary)
            if (exporting) WatchLoading(size = 16.dp) else Text(
                "全部报告写入 Download",
                fontSize = 8.sp, color = TextSecondary, maxLines = 1,
            )
        }
        Icon(AppIcons.ChevronRight, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun CheckUpdateItem() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    var checking by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<UpdateInfo?>(null) }
    val flowState by UpdateFlow.state.collectAsState()
    val installedVersionName = remember {
        runCatching {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
        }.getOrNull() ?: "未知"
    }

    fun toast(msg: String) =
        android.widget.Toast.makeText(
            ctx,
            com.netmusiclite.data.ReasonCode.decorate(msg) ?: msg,
            android.widget.Toast.LENGTH_SHORT,
        ).show()

    if (found != null) {
        val info = found ?: return
        UpdateAvailableDialog(
            info = info,
            installedVersionName = installedVersionName,
            onStart = { UpdateFlow.start(ctx, info) },
            onInstallNow = { UpdateFlow.installLocal(ctx) },
            onOpenPermission = { UpdateFlow.gotoInstallPermission(ctx) },
            onDismiss = { found = null },
        )
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(50))
            .background(SurfaceStrong)
            .pressStretch().clickable {
                if (checking) return@clickable
                // 已发现新版本（含下载中/待授权）：直接开弹窗，不重复检查
                val known = UpdateChecker.available.value
                if (known != null) {
                    found = known
                    return@clickable
                }
                checking = true
                scope.launch {
                    when (val r = UpdateChecker.checkPublish(ctx)) {
                        is UpdateChecker.Outcome.Available -> found = r.info
                        UpdateChecker.Outcome.UpToDate -> toast("已是最新版本 v$installedVersionName")
                        is UpdateChecker.Outcome.Error -> toast("检查失败：${r.message}")
                    }
                    checking = false
                }
            }
            .padding(horizontal = 13.dp, vertical = 8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("检查更新", fontSize = 11.sp, fontWeight = FontWeight.Normal, color = TextPrimary)
            if (checking && flowState == UpdateFlow.State.Idle) WatchLoading(size = 16.dp) else Text(
                when (val st = flowState) {
                    is UpdateFlow.State.Downloading -> "下载中 ${st.percent}%（失败自动换源）"
                    is UpdateFlow.State.Installing -> "正在安装 v${st.versionName}"
                    is UpdateFlow.State.NeedPermission -> "待授权 · 点此继续"
                    is UpdateFlow.State.Failed -> "更新失败 · 点此重试"
                    UpdateFlow.State.Idle -> "通过 GitHub 获取新版本"
                },
                fontSize = 8.sp, color = TextSecondary, maxLines = 1,
            )
        }
        Icon(AppIcons.ChevronRight, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(14.dp))
    }
}

private data class CodeReference(val name: String, val usage: String, val repository: String, val license: String)

@Composable
fun CodeReferencesScreen() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val references = remember {
        listOf(
            CodeReference("Laera", "进度调整、歌词指示器", "cmc2012/Laera", ""),
            CodeReference("CNWearOverlay", "小米/OPPO/华为表冠反馈", "Star-ZER0/cnwearoverlay", "Apache-2.0"),
            CodeReference("Wear Compose", "手表界面与滚动", "androidx/androidx", "Apache-2.0"),
            CodeReference("Media3", "音频播放", "androidx/media", "Apache-2.0"),
            CodeReference("Horologist", "播放器控件", "google/horologist", "Apache-2.0"),
            CodeReference("Coil", "封面加载与缓存", "coil-kt/coil", "Apache-2.0"),
            CodeReference("OkHttp", "网络请求", "square/okhttp", "Apache-2.0"),
            CodeReference("ZXing", "登录二维码", "zxing/zxing", "Apache-2.0"),
            CodeReference("Lottie", "动画渲染", "airbnb/lottie-android", "Apache-2.0"),
            CodeReference("Blurry", "图片模糊", "wasabeef/Blurry", "Apache-2.0"),
        )
    }
    AppListPage(title = "代码引用", m3eMode = com.netmusiclite.ui.m3e.M3eListMode.SINK) {
        item { Text("点按卡片复制源码地址", color = TextSecondary, fontSize = 10.sp,
            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }
        references.forEach { ref ->
            item(key = ref.repository) {
                StackedCard(height = 76.dp, onClick = {
                    val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText(ref.name, "https://github.com/" + ref.repository))
                    android.widget.Toast.makeText(context, "已复制源码地址", android.widget.Toast.LENGTH_SHORT).show()
                }) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(ref.name, color = TextPrimary, fontSize = 12.sp)
                        Text(listOf(ref.usage, ref.license).filter { it.isNotBlank() }.joinToString(" · "), color = TextSecondary, fontSize = 9.sp)
                        Text(ref.repository, color = TextSecondary, fontSize = 8.sp)
                    }
                }
            }
        }
    }
}
