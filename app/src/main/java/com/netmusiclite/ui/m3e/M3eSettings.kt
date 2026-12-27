package com.netmusiclite.ui.m3e

import androidx.compose.foundation.lazy.LazyListScope
import com.netmusiclite.ui.screens.settings.ThemeSection
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.netmusiclite.ui.components.AppHaptics
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.RadioButton
import androidx.wear.compose.material3.Slider
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import com.netmusiclite.data.AppearancePrefs
import com.netmusiclite.data.M3eBackgroundStyle
import com.netmusiclite.data.M3ePlayerStyle
import com.netmusiclite.data.PRESET_ACCENTS
import com.netmusiclite.data.PRESET_ACCENT_NAMES
import com.netmusiclite.ui.components.pressStretch
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.nav.navigateWithMotion
import com.netmusiclite.ui.nav.popBackStackSafely
import com.netmusiclite.ui.theme.FONT_WEIGHT_LABELS
import kotlin.math.roundToInt
import com.netmusiclite.ui.screens.player.LyricSettingsPreview


private val silentSliderFeedback = object : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}

@Composable
private fun SettingsSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    steps: Int,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier,
) {
    val feedback = if (AppHaptics.isXiaomi) silentSliderFeedback else LocalHapticFeedback.current
    CompositionLocalProvider(LocalHapticFeedback provides feedback) {
        Slider(value = value, onValueChange = onValueChange, steps = steps,
            valueRange = valueRange, modifier = modifier)
    }
}

 
@Composable
internal fun M3eThemeSettingsScreen(nav: NavHostController, section: ThemeSection? = null) {
    M3eList(title = section?.title ?: "主题", safeKeys = setOf("background_title")) {
        when (section) {
            null -> {
                themeMenu(nav)
                item(key = "low_performance_mode") {
                    SwitchButton(
                        checked = AppearancePrefs.lowPerformanceMode,
                        onCheckedChange = AppearancePrefs::updateLowPerformanceMode,
                        modifier = Modifier.pressStretch().fillMaxWidth(),
                        transformation = LocalItemTransformation.current,
                        label = { Text("低性能模式") },
                        secondaryLabel = { Text("减少列表、播放和歌词动效") },
                    )
                }
            }
            ThemeSection.Colors -> themeColors()
            ThemeSection.Background -> themeBackground()
            ThemeSection.Player -> themePlayer(nav)
            ThemeSection.Font -> themeFont()
            ThemeSection.Lyrics -> Unit
        }
        item(key = "back") {
            Button(
                onClick = { nav.popBackStackSafely() },
                modifier = Modifier.pressStretch().fillMaxWidth(),
                transformation = LocalItemTransformation.current,
            ) {
                Text(if (section == null) "返回设置" else "返回主题", Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            }
        }
    }
}

private fun LazyListScope.themeMenu(nav: NavHostController) {
    item(key = "interface_classic") {
        RadioButton(
            selected = AppearancePrefs.interfaceStyle == "classic",
            
            onSelect = {
                AppearancePrefs.setInterfaceStyle("classic")
                if (!com.netmusiclite.data.GuideStore.seen("classic")) {
                    nav.navigateWithMotion(
                        com.netmusiclite.ui.nav.Routes.GUIDE_QUICK,
                        com.netmusiclite.ui.nav.NavMotionSpec(com.netmusiclite.ui.nav.NavMotionKind.Directional),
                    )
                }
            },
            modifier = Modifier.pressStretch().fillMaxWidth(),
            transformation = LocalItemTransformation.current,
            icon = { Icon(AppIcons.Theme, null, Modifier.size(24.dp)) },
            secondaryLabel = { Text("原有界面与材质", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            label = { Text("经典", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
        )
    }
    item(key = "interface_m3e") {
        RadioButton(
            selected = AppearancePrefs.isM3e,
            onSelect = { AppearancePrefs.setInterfaceStyle("m3e") },
            modifier = Modifier.pressStretch().fillMaxWidth(),
            transformation = LocalItemTransformation.current,
            icon = { Icon(AppIcons.Theme, null, Modifier.size(24.dp)) },
            secondaryLabel = { Text("Material 3 Expressive", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            label = { Text("M3E", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
        )
    }
    item(key = "brightness") {
        Card(
            onClick = { AppearancePrefs.updateBackgroundBrightness(1f) },
            modifier = Modifier.pressStretch().fillMaxWidth(),
            transformation = LocalItemTransformation.current,
        ) {
            Text("背景明暗  "+(AppearancePrefs.backgroundBrightness * 100).roundToInt()+"%",
                Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall)
            SettingsSlider(
                value = AppearancePrefs.backgroundBrightness,
                onValueChange = AppearancePrefs::updateBackgroundBrightness,
                steps = 29, valueRange = 0f..1.5f, modifier = Modifier.fillMaxWidth(),
            )
            Text("点按卡片恢复 100%", Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall)
        }
    }
    ThemeSection.entries.forEach { section ->
        item(key = section.route) {
            SettingsDestination(nav, section.title, section.summary(), section.icon, section.route)
        }
    }
    item(key = "guide_replay") {
        RadioButton(
            selected = false,
            onSelect = {
                nav.navigateWithMotion(
                    com.netmusiclite.ui.nav.Routes.GUIDE_QUICK,
                    com.netmusiclite.ui.nav.NavMotionSpec(com.netmusiclite.ui.nav.NavMotionKind.Directional),
                )
            },
            modifier = Modifier.pressStretch().fillMaxWidth(),
            transformation = LocalItemTransformation.current,
            icon = { Icon(AppIcons.NowPlaying, null, Modifier.size(24.dp)) },
            secondaryLabel = { Text("查看当前主题的手势演示", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            label = { Text("使用向导", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
        )
    }
}

private fun LazyListScope.themeBackground() {
    item(key = "background_title") {
        Text(
            "背景样式",
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleSmall,
        )
    }
    listOf(
        M3eBackgroundStyle.BLACK to "纯黑",
        M3eBackgroundStyle.AMBIENT to "取色",
        M3eBackgroundStyle.COVER_BLUR to "封面模糊",
        M3eBackgroundStyle.COVER to "封面背景",
    ).forEach { (mode, title) ->
        item(key = "m3e_background_$mode") {
            RadioButton(
                selected = AppearancePrefs.m3eBackgroundStyle == mode,
                onSelect = { AppearancePrefs.setM3eBackgroundStyle(mode) },
                modifier = Modifier.pressStretch().fillMaxWidth(),
                transformation = LocalItemTransformation.current,
                icon = { Icon(AppIcons.ImageIc, null, Modifier.size(24.dp)) },
                label = { Text(title, Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            )
        }
    }
    
    //   出现条件 =「本页底色会是纯黑」的两种情形：
    //     · 背景样式 = 纯黑（全 App 黑底）；
    //     · 背景样式 = 取色 / 封面模糊，但开了「仅在播放器生效」—— 外围页（主页等）
    //       底色就是黑，所以那里也需要这抹柔光（同日补充口径）。
    if (AppearancePrefs.m3eBackgroundStyle == M3eBackgroundStyle.BLACK ||
        AppearancePrefs.m3eBackgroundPlayerOnly
    ) {
        item(key = "m3e_black_glow") {
            SwitchButton(
                checked = com.netmusiclite.data.M3eGlowPrefs.enabled,
                onCheckedChange = { com.netmusiclite.data.M3eGlowPrefs.enabled = it },
                modifier = Modifier.pressStretch().fillMaxWidth(),
                transformation = LocalItemTransformation.current,
                icon = { Icon(AppIcons.Play, null, Modifier.size(24.dp)) },
                secondaryLabel = { Text("屏幕中心一抹主题色柔光，关掉即纯黑", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                label = { Text("中心柔光", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            )
        }
    }
    if (AppearancePrefs.m3eBackgroundStyle != M3eBackgroundStyle.BLACK) {
        item(key = "m3e_background_player_only") {
            SwitchButton(
                checked = AppearancePrefs.m3eBackgroundPlayerOnly,
                onCheckedChange = { AppearancePrefs.setM3eBackgroundPlayerOnly(it) },
                modifier = Modifier.pressStretch().fillMaxWidth(),
                transformation = LocalItemTransformation.current,
                icon = { Icon(AppIcons.NowPlaying, null, Modifier.size(24.dp)) },
                secondaryLabel = { Text("包含歌词与播放更多页面", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                label = { Text("仅在播放器生效", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            )
        }
    }
    if (AppearancePrefs.m3eBackgroundStyle == M3eBackgroundStyle.COVER_BLUR) {
        item(key = "m3e_cover_blur_flow") {
            SwitchButton(
                checked = AppearancePrefs.coverBlurFlow,
                onCheckedChange = { AppearancePrefs.setCoverBlurFlow(it) },
                modifier = Modifier.pressStretch().fillMaxWidth(),
                transformation = LocalItemTransformation.current,
                icon = { Icon(AppIcons.ImageIc, null, Modifier.size(24.dp)) },
                secondaryLabel = {
                    Text(
                        if (AppearancePrefs.coverBlurFlow) "模糊背景缓慢呼吸游动" else "保持静态模糊背景",
                        Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                },
                label = { Text("封面模糊流动", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            )
        }
        if (!AppearancePrefs.coverBlurFlow) {
            item(key = "m3e_cover_blur_strength") {
                Card(
                    onClick = { AppearancePrefs.setCoverBlurStrength(AppearancePrefs.DEFAULT_COVER_BLUR_STRENGTH) },
                    modifier = Modifier.pressStretch().fillMaxWidth(),
                    transformation = LocalItemTransformation.current,
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "封面模糊强度",
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            "${(AppearancePrefs.coverBlurStrength * 100).roundToInt()}%",
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    SettingsSlider(
                        value = AppearancePrefs.coverBlurStrength,
                        // 5% 一档：拖动时最多 16 次重建（每档一次 σ 重算），
                        // 比连续 60fps 每帧重启一次解码/高斯省得多，观感无差。
                        onValueChange = {
                            AppearancePrefs.setCoverBlurStrength((it * 20f).roundToInt() / 20f)
                        },
                        steps = 15,
                        valueRange = AppearancePrefs.MIN_COVER_BLUR_STRENGTH..1f,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "点按卡片恢复 ${(AppearancePrefs.DEFAULT_COVER_BLUR_STRENGTH * 100).roundToInt()}%",
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun LazyListScope.themePlayer(nav: NavHostController) {
    item(key = "seek_title") {
        Text("进度调整器", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall)
    }
    listOf(false to "圆环", true to "进度条").forEach { (linear, title) ->
        item(key = "seek_$linear") {
            RadioButton(
                selected = AppearancePrefs.linearSeek == linear,
                onSelect = { AppearancePrefs.selectLinearSeek(linear) },
                modifier = Modifier.pressStretch().fillMaxWidth(),
                transformation = LocalItemTransformation.current,
                label = { Text(title, Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            )
        }
    }
    if (!AppearancePrefs.coverBackground) item(key = "player_cover") {
        SwitchButton(
            checked = AppearancePrefs.playerCover,
            onCheckedChange = AppearancePrefs::selectPlayerCover,
            modifier = Modifier.pressStretch().fillMaxWidth(),
            transformation = LocalItemTransformation.current,
            icon = { Icon(AppIcons.ImageIc, null, Modifier.size(24.dp)) },
            label = { Text("封面", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            secondaryLabel = { Text("播放页使用原图，仅压暗", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
        )
    }
    if (AppearancePrefs.m3eBackgroundStyle == M3eBackgroundStyle.COVER_BLUR && AppearancePrefs.horologistAvailable) {
        item(key = "player_style_title") {
            Text(
                "播放器样式",
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleSmall,
            )
        }
        item(key = "player_style_description") {
            Text(
                if (AppearancePrefs.m3ePlayerStyleExplicit) {
                    "播放页的布局样式，不影响歌词页与更多页"
                } else {
                    "默认使用谷歌播放器 Horologist"
                },
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        listOf(
            Triple(M3ePlayerStyle.HOROLOGIST, "Horologist", "谷歌官方风格 · 文字信息 / 三键 / 操作行"),
            Triple(M3ePlayerStyle.LEGACY, "原有样式", "封面大按钮 · 右缘进度弧 · 底部胶囊"),
        ).forEach { (style, title, subtitle) ->
            item(key = "m3e_player_style_$style") {
                RadioButton(
                    selected = AppearancePrefs.m3ePlayerStyleEffective == style,
                    onSelect = { AppearancePrefs.setM3ePlayerStyle(style) },
                    modifier = Modifier.pressStretch().fillMaxWidth(),
                    transformation = LocalItemTransformation.current,
                    icon = { Icon(AppIcons.NowPlaying, null, Modifier.size(24.dp)) },
                    secondaryLabel = { Text(subtitle, Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                    label = { Text(title, Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                )
            }
        }
    } else {
        item(key = "current_player") {
            Text(ThemeSection.Player.summary(), Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        }
        if (AppearancePrefs.horologistAvailable) {
            item(key = "player_background") {
                SettingsDestination(nav, "背景与材质", "选用封面模糊后可切换播放器样式", AppIcons.ImageIc, ThemeSection.Background.route)
            }
        }
    }
    if (AppearancePrefs.horologistAvailable) {
        item(key = "pause_button_morph") {
            SwitchButton(
                checked = AppearancePrefs.pauseButtonMorph,
                onCheckedChange = { AppearancePrefs.setPauseButtonMorph(it) },
                modifier = Modifier.pressStretch().fillMaxWidth(),
                transformation = LocalItemTransformation.current,
                icon = { Icon(AppIcons.Play, null, Modifier.size(24.dp)) },
                secondaryLabel = {
                    Text(
                        "暂停时收成圆形，播放时过渡为波浪；关闭则固定波浪形",
                        Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                    )
                },
                label = { Text("暂停键形变", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            )
        }
    }
}

private fun LazyListScope.themeColors() {
    item(key = "accent_title") {
        Text("主题色", Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleSmall)
    }
    item(key = "dynamic_color") {
        SwitchButton(
            checked = AppearancePrefs.dynamicColor,
            onCheckedChange = { AppearancePrefs.setDynamicColor(it) },
            modifier = Modifier.pressStretch().fillMaxWidth(),
            transformation = LocalItemTransformation.current,
            icon = { Icon(AppIcons.ImageIc, null, Modifier.size(24.dp)) },
            secondaryLabel = {
                Text(if (AppearancePrefs.dynamicColor) "图标与控件跟随封面配色" else "使用下方选择的主题色", Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            },
            label = { Text("主题色自动取色", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
        )
    }
    PRESET_ACCENTS.forEachIndexed { index, accent ->
        item(key = "accent_$index") {
            RadioButton(
                selected = !AppearancePrefs.dynamicColor && AppearancePrefs.accent == accent,
                onSelect = {
                    AppearancePrefs.setDynamicColor(false)
                    AppearancePrefs.setAccent(accent)
                },
                modifier = Modifier.pressStretch().fillMaxWidth(),
                transformation = LocalItemTransformation.current,
                icon = { Icon(AppIcons.Theme, null, Modifier.size(24.dp), tint = accent) },
                label = { Text(PRESET_ACCENT_NAMES[index], Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            )
        }
    }
}

private fun LazyListScope.themeFont() {
    item(key = "font_size") {
        // Slider has no transformation parameter in Wear 1.5.6; the native
        // Card carries the list transformation for the whole control group.
        Card(
            onClick = { AppearancePrefs.setFontScale(1f) },
            modifier = Modifier.pressStretch().fillMaxWidth(),
            transformation = LocalItemTransformation.current,
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("界面字号", Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall)
                Text(
                    "${(AppearancePrefs.fontScale * 100).roundToInt()}%",
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            SettingsSlider(
                value = AppearancePrefs.fontScale,
                onValueChange = { AppearancePrefs.setFontScale(it) },
                valueRange = 0.8f..1.3f,
                steps = 4,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "点按卡片恢复 100%",
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    item(key = "font_weight") {
        Card(
            onClick = { AppearancePrefs.setFontWeightLevel(1) },
            modifier = Modifier.pressStretch().fillMaxWidth(),
            transformation = LocalItemTransformation.current,
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("界面字重", Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall)
                Text(
                    FONT_WEIGHT_LABELS.getOrElse(AppearancePrefs.fontWeightLevel) { "标准" },
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            SettingsSlider(
                value = AppearancePrefs.fontWeightLevel.toFloat(),
                onValueChange = { AppearancePrefs.setFontWeightLevel(it.roundToInt()) },
                valueRange = 0f..3f,
                steps = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "点按卡片恢复标准",
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun M3eLyricSettingsScreen(nav: NavHostController) {
    M3eList(title = "歌词") {
        item(key = "lyrics_preview") {
            LyricSettingsPreview(MaterialTheme.colorScheme.onSurface)
        }
        item(key = "lyric_percent") {
            Card(onClick = { AppearancePrefs.setLyricPercent(100) }, modifier = Modifier.pressStretch().fillMaxWidth(),
                transformation = LocalItemTransformation.current) {
                Text("字体大小  ${AppearancePrefs.lyricPercent}%", Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                SettingsSlider(
                    value = AppearancePrefs.lyricPercent.toFloat(),
                    onValueChange = { AppearancePrefs.setLyricPercent((it / 10f).roundToInt() * 10) },
                    valueRange = 80f..140f, steps = 5,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("点按卡片恢复默认", Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item(key = "lyric_weight") {
            Card(onClick = { AppearancePrefs.setLyricWeight(AppearancePrefs.DEFAULT_LYRIC_WEIGHT) }, modifier = Modifier.pressStretch().fillMaxWidth(),
                transformation = LocalItemTransformation.current) {
                Text("字体粗细  ${AppearancePrefs.lyricWeight}", Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                SettingsSlider(
                    value = AppearancePrefs.lyricWeight.toFloat(),
                    onValueChange = { AppearancePrefs.setLyricWeight((it / 100f).roundToInt() * 100) },
                    valueRange = 300f..900f, steps = 5,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("点按卡片恢复默认", Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item(key = "lyric_translation") {
            SwitchButton(
                checked = AppearancePrefs.lyricTranslation,
                onCheckedChange = AppearancePrefs::setLyricTranslation,
                modifier = Modifier.pressStretch().fillMaxWidth(),
                transformation = LocalItemTransformation.current,
                label = { Text("显示翻译", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                secondaryLabel = { Text("歌词页和悬浮窗", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            )
        }
        item(key = "lyric_keep_on") {
            SwitchButton(
                checked = AppearancePrefs.lyricKeepScreenOn,
                onCheckedChange = { AppearancePrefs.setLyricKeepScreenOn(it) },
                modifier = Modifier.pressStretch().fillMaxWidth(),
                transformation = LocalItemTransformation.current,
                icon = { Icon(AppIcons.Moon, null, Modifier.size(24.dp)) },
                secondaryLabel = { Text("仅停留在歌词页时保持屏幕常亮", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                label = { Text("歌词页屏幕常亮", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            )
        }
        item(key = "lyric_blur") {
            SwitchButton(
                checked = AppearancePrefs.lyricBlur,
                onCheckedChange = { AppearancePrefs.setLyricBlur(it) },
                modifier = Modifier.pressStretch().fillMaxWidth(),
                transformation = LocalItemTransformation.current,
                icon = { Icon(AppIcons.ImageIc, null, Modifier.size(24.dp)) },
                secondaryLabel = {
                    Text(
                        "仅当前句清晰，其余歌词高斯模糊；滑动时恢复清晰",
                        Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                    )
                },
                label = { Text("模糊", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            )
        }
        if (!AppearancePrefs.lowPerformanceLyrics) {
            item(key = "lyric_sweep") {
                SwitchButton(
                    checked = AppearancePrefs.lyricSweep,
                    onCheckedChange = { AppearancePrefs.setLyricSweep(it) },
                    modifier = Modifier.pressStretch().fillMaxWidth(),
                    transformation = LocalItemTransformation.current,
                    icon = { Icon(AppIcons.NowPlaying, null, Modifier.size(24.dp)) },
                    secondaryLabel = {
                        Text(
                            "逐字点亮，白色光线随当前句扫过",
                            Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                        )
                    },
                    label = { Text("逐字", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                )
            }
        }
        item(key = "low_performance_lyrics") {
            SwitchButton(
                checked = AppearancePrefs.lowPerformanceLyrics,
                onCheckedChange = { AppearancePrefs.setLowPerformanceLyrics(it) },
                modifier = Modifier.pressStretch().fillMaxWidth(),
                transformation = LocalItemTransformation.current,
                icon = { Icon(AppIcons.Theme, null, Modifier.size(24.dp)) },
                secondaryLabel = {
                    Text(
                        "保持字形稳定，暂停模糊与扫光",
                        Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                    )
                },
                label = { Text("低性能歌词", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            )
        }
        item(key = "back") {
            Button(
                onClick = { nav.popBackStackSafely() },
                modifier = Modifier.pressStretch().fillMaxWidth(),
                transformation = LocalItemTransformation.current,
            ) {
                Text("返回主题", Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            }
        }
    }
}
