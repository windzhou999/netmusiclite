package com.netmusiclite.ui.screens.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.ui.graphics.vector.ImageVector
import com.netmusiclite.data.AppearancePrefs
import com.netmusiclite.data.BackgroundStore
import com.netmusiclite.data.M3eBackgroundStyle
import com.netmusiclite.data.PlayPageStyle
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.theme.FONT_WEIGHT_LABELS
import kotlin.math.roundToInt

internal enum class ThemeSection(val title: String, val route: String, val icon: ImageVector) {
    Colors("颜色调整", "${Routes.THEME}/colors", AppIcons.Theme),
    Background("背景与材质", "${Routes.THEME}/background", AppIcons.ImageIc),
    Player("播放器", "${Routes.THEME}/player", AppIcons.Play),
    Font("字体", "${Routes.THEME}/font", Icons.Rounded.TextFields),
    Lyrics("歌词", Routes.LYRIC_SETTINGS, AppIcons.NowPlaying);

    fun summary(): String = with(AppearancePrefs) {
        when (this@ThemeSection) {
            Colors -> {
                val color = if (dynamicColor) "自动取色" else accentLabel()
                if (isM3e) color else "${modeLabel()} · $color"
            }
            Background -> if (isM3e) {
                when (m3eBackgroundStyle) {
                    M3eBackgroundStyle.BLACK -> if (com.netmusiclite.data.M3eGlowPrefs.enabled) "纯黑 · 中心柔光" else "纯黑"
                    M3eBackgroundStyle.COVER -> "封面背景"
                    M3eBackgroundStyle.AMBIENT -> "封面取色"
                    else -> blurLabel()
                }
            } else {
                val surface = when {
                    coverBackground -> "封面背景"
                    coverBlurOuter -> blurLabel()
                    BackgroundStore.ready -> "自定义背景"
                    else -> "默认背景"
                }
                if (BackgroundStore.cardGlass) "$surface · 玻璃" else surface
            }
            Player -> {
                val style = if (useHorologistPlayer) "谷歌原生" else "经典"
                if (coverBackground || playerCover) "$style · 封面" else if (isM3e) style else when (playStyle) {
                    PlayPageStyle.COVER_BLUR -> "$style · 封面模糊"
                    PlayPageStyle.CUSTOM -> "$style · 自定义"
                    else -> "$style · 取色"
                }
            }
            Font -> "${(fontScale * 100).roundToInt()}% · ${FONT_WEIGHT_LABELS.getOrElse(fontWeightLevel) { "标准" }}"
            Lyrics -> "$lyricPercent% · 字重 $lyricWeight"
        }
    }

    private fun blurLabel() = if (AppearancePrefs.coverBlurFlow) "流动封面" else
        "封面模糊 ${(AppearancePrefs.coverBlurStrength * 100).roundToInt()}%"
}
