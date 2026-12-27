package com.netmusiclite.ui.m3e

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import androidx.compose.ui.platform.LocalContext
import com.netmusiclite.data.AppearancePrefs
import com.netmusiclite.data.EqualizerPrefs
import com.netmusiclite.data.GestureControl
import com.netmusiclite.data.GesturePrefs
import com.netmusiclite.data.LoudnessPrefs
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.QualityPrefs
import com.netmusiclite.data.RotaryTuning
import com.netmusiclite.data.ScreenShapePrefs
import com.netmusiclite.data.SessionStore
import com.netmusiclite.ui.components.pressStretch
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.nav.navigateWithMotion

 
@Composable
fun M3eMainSettingsScreen(nav: NavHostController) {
    val context = LocalContext.current
    M3eList(title = "设置") {
        item(key = "account") {
            SettingsDestination(
                nav, "账号中心",
                if (SessionStore.uid > 0L) "${SessionStore.nickname.ifEmpty { "已登录" }} · 账号与安全"
                else "未登录 · 扫码或手机号登录",
                AppIcons.Note, Routes.ACCOUNT,
            )
        }
        item(key = "theme") {
            SettingsDestination(
                nav, "主题",
                "M3E · ${if (AppearancePrefs.dynamicColor) "自动配色" else AppearancePrefs.accentLabel()}",
                AppIcons.Theme, Routes.THEME,
            )
        }

        item(key = "shape") {
            SettingsDestination(nav, "表盘形状", "当前：${ScreenShapePrefs.label()}", AppIcons.Watch, Routes.SHAPE)
        }
        item(key = "rotary") {
            SettingsDestination(nav, "表冠适配", RotaryTuning.label(), AppIcons.Refresh, Routes.ROTARY)
        }
        item(key = "quality") {
            SettingsDestination(nav, "音质", "${QualityPrefs.label()} · 播放与下载生效", AppIcons.Note, Routes.QUALITY)
        }
        item(key = "daily_cache") {
            
            val on = com.netmusiclite.data.DailyCachePrefs.enabled
            SwitchButton(
                checked = on,
                onCheckedChange = { next ->
                    com.netmusiclite.data.DailyCachePrefs.enabled = next
                    if (next) com.netmusiclite.data.DailyCacheManager.requestCacheNow()
                },
                modifier = Modifier.fillMaxWidth().pressStretch(),
                transformation = LocalItemTransformation.current,
                icon = { Icon(AppIcons.Download, null, Modifier.size(24.dp)) },
                secondaryLabel = {
                    Text(
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        text = "进入软件时按当前音质缓存今日日推\n次日自动删除，手动下载的永久保留",
                    )
                },
                label = { Text(modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, text = "WiFi 日推自动缓存") },
            )
        }
        item(key = "loudness") {
            SwitchButton(
                checked = LoudnessPrefs.enabled,
                onCheckedChange = { enabled ->
                    LoudnessPrefs.enabled = enabled
                    PlayerEngine.setLoudnessEnabled(enabled)
                },
                modifier = Modifier.fillMaxWidth().pressStretch(),
                transformation = LocalItemTransformation.current,
                icon = { Icon(AppIcons.Volume, null, Modifier.size(24.dp)) },
                secondaryLabel = { Text(modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, text = "对齐歌曲间响度，保留每首歌自身动态") },
                label = { Text(modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, text = "歌曲响度均衡") },
            )
        }
        item(key = "equalizer") {
            
            SettingsDestination(
                nav, "均衡器", EqualizerPrefs.summary(),
                AppIcons.NowPlaying, Routes.EQUALIZER,
            )
        }
        item(key = "crown_volume") {
            
            SwitchButton(
                checked = com.netmusiclite.data.CrownVolumePrefs.disabled,
                onCheckedChange = { com.netmusiclite.data.CrownVolumePrefs.disabled = it },
                modifier = Modifier.fillMaxWidth().pressStretch(),
                transformation = LocalItemTransformation.current,
                icon = { Icon(AppIcons.Watch, null, Modifier.size(24.dp)) },
                secondaryLabel = { Text(modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, text = "关掉后播放页转表冠不再调节音量") },
                label = { Text(modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, text = "关闭表冠调音量") },
            )
        }
        item(key = "gesture") {
            

            SwitchButton(
                checked = GesturePrefs.enabled,
                onCheckedChange = { on ->
                    if (on) {
                        com.netmusiclite.ui.components.GestureDonationGate.requestEnable {
                            GestureControl.setEnabled(context, true)
                        }
                    } else {
                        GestureControl.setEnabled(context, false)
                    }
                },
                modifier = Modifier.fillMaxWidth().pressStretch(),
                transformation = LocalItemTransformation.current,
                icon = { Icon(AppIcons.Watch, null, Modifier.size(24.dp)) },
                secondaryLabel = {
                    Text(
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        text = "实验性 · 双指捏一捏\n手心朝上/下切歌 · 竖腕暂停",
                    )
                },
                label = {
                    Text(
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        text = "手势操控（实验性）",
                    )
                },
            )
        }
        item(key = "gesture_help") {
            SettingsDestination(
                nav, "手势说明与灵敏度",
                "双指捏一捏 · 上/下一首 · 暂停/继续",
                AppIcons.Info, Routes.GESTURE,
            )
        }
        item(key = "disclaimer") {
            SettingsDestination(nav, "使用说明", "使用说明与版权说明", AppIcons.Bookmark, Routes.DISCLAIMER)
        }
        item(key = "about") {
            SettingsDestination(nav, "关于应用", "版本 · 更新 · 作者 · 项目地址", AppIcons.Info, Routes.ABOUT)
        }
        item(key = "donate") {
            SettingsDestination(nav, "捐赠作者", "微信 / 支付宝扫码支持作者", AppIcons.Heart, Routes.DONATE)
        }
        item(key = "code_references") {
            SettingsDestination(nav, "代码引用", "开源项目与许可", AppIcons.Info, Routes.CODE_REFERENCES)
        }
        item(key = "credit") {
            Text(
                "作者：昼小风\n未经授权请勿转载",
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun SettingsDestination(
    nav: NavHostController,
    title: String,
    subtitle: String,
    icon: ImageVector,
    route: String,
) {
    Button(
        onClick = { nav.navigateWithMotion(route) },
        modifier = Modifier.fillMaxWidth().pressStretch(),
        colors = ButtonDefaults.filledTonalButtonColors(),
        transformation = LocalItemTransformation.current,
        icon = { Icon(icon, null, Modifier.size(24.dp)) },
        secondaryLabel = { Text(modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, text = subtitle) },
        label = { Text(modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, text = title) },
    )
}
