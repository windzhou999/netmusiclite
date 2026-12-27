package com.netmusiclite.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.TonalPalette
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp

data class AppPalette(
    val light: Boolean,
     
    val bg: Color,
     
    val bgElevated: Color,
     
    val glass: Color,
     
    val glassBorder: Color,
     
    val strong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val separator: Color,
)

// ---- 深色（原有观感，一个色值都没动）----

// 小字号在 2.0 密度屏抗锯齿后发灰发虚，抬高下限到 70% / 55%（层级关系保留）
private val DarkPalette = AppPalette(
    light = false,
    bg = Color(0xFF0A0A0C),
    bgElevated = Color(0xFF16161A),
    glass = Color(0x22FFFFFF),
    glassBorder = Color(0x30FFFFFF),
    strong = Color(0x24FFFFFF),
    textPrimary = Color(0xFFF5F5F7),
    textSecondary = Color(0xB3EBEBF5),
    textTertiary = Color(0x8CEBEBF5),
    separator = Color(0x1AFFFFFF),
)

// 玻璃材质 alpha 重标定：深色下「白 13% 填充」靠透出深底来成材；
// 浅色下底色本身很亮，同样的白 13% 会彻底消失，必须改为「白 72% 填充 + 黑 8% 描边」，
// 才有可辨的玻璃块边界（对应《M3 换肤版预览》里的玻璃 alpha 标定表）。
// ⚠ 底色刻意压到 0xFFEFEFF3 而不是更亮的 #F6F6F9：手表上没有阴影可用（项目用描边+材质
//   区分层级），底色若太接近纯白，「白卡叠白底」会糊成一片、所有卡片边界消失。
//   压到 239 这档后，白卡（≈254）与底色的差值约 15/255，肉眼可辨。
private val M3ePalette = DarkPalette.copy(bg = Color.Black, bgElevated = Color(0xFF1C1C1C), glass = Color(0xFF1C1C1C), strong = Color(0xFF292929))

private val LightPalette = AppPalette(
    light = true,
    bg = Color(0xFFEFEFF3),
    bgElevated = Color(0xFFFFFFFF),
    glass = Color(0xB8FFFFFF),        // 白 72%
    glassBorder = Color(0x14000000),  // 黑 8%
    strong = Color(0x0F000000),       // 黑 6%
    textPrimary = Color(0xFF17171A),
    textSecondary = Color(0xB31A1A1E), // 黑 70%
    textTertiary = Color(0x8C1A1A1E),  // 黑 55%
    separator = Color(0x1F000000),     // 黑 12%
)

val palette: AppPalette
    get() = if (com.netmusiclite.data.AppearancePrefs.isM3e) M3ePalette else if (com.netmusiclite.data.AppearancePrefs.isLight) LightPalette else DarkPalette

 
val isLightTheme: Boolean
    get() = !com.netmusiclite.data.AppearancePrefs.isM3e && com.netmusiclite.data.AppearancePrefs.isLight

// ════════════════════════════════════════════════════════════════════════════
//  强调色（M3 种子色）
// ════════════════════════════════════════════════════════════════════════════

private const val ACCENT_MIN_LUMINANCE_DARK = 0.12f

private const val ACCENT_MAX_LUMINANCE_LIGHT = 0.22f

private fun Color.boostForDark(): Color {
    if (luminance() >= ACCENT_MIN_LUMINANCE_DARK) return this
    var t = 0.05f
    while (t < 1f) {
        val c = lerp(this, Color.White, t)
        if (c.luminance() >= ACCENT_MIN_LUMINANCE_DARK) return c
        t += 0.05f
    }
    return Color.White
}

private fun Color.boostForLight(): Color {
    if (luminance() <= ACCENT_MAX_LUMINANCE_LIGHT) return this
    var t = 0.05f
    while (t < 1f) {
        val c = lerp(this, Color.Black, t)
        if (c.luminance() <= ACCENT_MAX_LUMINANCE_LIGHT) return c
        t += 0.05f
    }
    return Color.Black
}

val EffectiveSeed: Color
    get() {
        val accent = com.netmusiclite.data.AppearancePrefs.accent
        if (!com.netmusiclite.data.AppearancePrefs.dynamicColor) return accent
        
        //   卡片和取色仍然跟随自定义图片」：壁纸主色只在壁纸**真的在画**时才作为色源 ——
        //   封面模糊顶掉壁纸（全背景封面模糊）时，底是封面模糊底，强调色必须跟封面走
        //   （下两级的 SongAmbient.rawColor 就是它），否则就是「底随歌、色随一张没露面的图」。
        val wallSeed = if (com.netmusiclite.ui.components.wallpaperShown())
            com.netmusiclite.data.BackgroundStore.seedColor else null
        return wallSeed
            ?: com.netmusiclite.ui.components.SongAmbient.rawColor
            ?: accent
    }

// ---- 全局强调色（动态）：种子来自 EffectiveSeed（预设色或动态取色），读的是 Compose 状态，
// 所有组合中读取 Accent 的地方都会在换色 / 换明暗 / 换背景图时自动重组 ----

fun ensureContrast(foreground: Color, background: Color, minContrast: Float = 3.5f): Color {
    val opaqueBg = if (background.alpha < 0.99f) Color(background.red, background.green, background.blue, 1f) else background
    val opaqueFg = if (foreground.alpha < 0.99f) Color(foreground.red, foreground.green, foreground.blue, 1f) else foreground
    if (contrastRatio(opaqueFg, opaqueBg) >= minContrast) return foreground
    val hct = Hct.fromInt(opaqueFg.toArgb())
    val palette = TonalPalette.fromHueAndChroma(hct.hue, hct.chroma)
    val lighten = opaqueBg.luminance() <= 0.18f
    var tone = hct.tone.toInt().coerceIn(0, 100)
    val step = if (lighten) 4 else -4
    for (i in 0 until 26) {
        tone = (tone + step).coerceIn(0, 100)
        val candidate = Color(palette.tone(tone)).copy(alpha = foreground.alpha)
        if (contrastRatio(candidate.copy(alpha = 1f), opaqueBg) >= minContrast) return candidate
        if (tone == 0 || tone == 100) break
    }
    val fallback = if (lighten) Color.White else Color(0xFF111111)
    return fallback.copy(alpha = foreground.alpha)
}

private fun resolveAccent(light: Boolean): Color {
    val seed = EffectiveSeed
    val hct = Hct.fromInt(seed.toArgb())
    val chroma = if (hct.chroma < 6.0) hct.chroma else hct.chroma.coerceIn(22.0, 48.0)
    val monet = Color(TonalPalette.fromHueAndChroma(hct.hue, chroma).tone(if (light) 40 else 78))
    val targetBg = if (light) LightPalette.bg else DarkPalette.bg
    return ensureContrast(monet, targetBg, minContrast = 3.5f)
}

val Accent: Color
    get() = resolveAccent(isLightTheme)

 
private fun resolveSongAccent(light: Boolean): Color {
    val song = com.netmusiclite.ui.components.SongAmbient.rawColor
    val seed = if (com.netmusiclite.data.AppearancePrefs.dynamicColor && song != null) {
        song
    } else {
        EffectiveSeed
    }
    val hct = Hct.fromInt(seed.toArgb())
    val chroma = if (hct.chroma < 6.0) hct.chroma else hct.chroma.coerceIn(22.0, 48.0)
    val monet = Color(TonalPalette.fromHueAndChroma(hct.hue, chroma).tone(if (light) 40 else 78))
    val ambientBg = com.netmusiclite.ui.components.SongAmbient.colorFor(light)
    return ensureContrast(monet, ambientBg, minContrast = 3.5f)
}

val SongAccent: Color
    get() = resolveSongAccent(isLightTheme)

val AccentSoft: Color
    get() = when {
        isLightTheme -> Accent.copy(alpha = 0.14f)
        Accent.luminance() > 0.7f -> Color(0xFF111111).copy(alpha = 0.28f)
        else -> Accent.copy(alpha = 0.2f)
    }

 
fun onColorFor(c: Color): Color {
    val opaque = if (c.alpha < 0.99f) Color(c.red, c.green, c.blue, 1f) else c
    val darkInk = Color(0xFF111111)
    return if (contrastRatio(Color.White, opaque) >= contrastRatio(darkInk, opaque)) Color.White else darkInk
}

 
val OnAccent: Color
    get() = onColorFor(Accent)

// ════════════════════════════════════════════════════════════════════════════

// ════════════════════════════════════════════════════════════════════════════

private const val LYRIC_MIN_CONTRAST = 4.5f

private const val LYRIC_MIN_CONTRAST_DYNAMIC_LIGHT = 3.2f

private const val LYRIC_MIN_CONTRAST_COVER_BLUR = 3.5f

 
private fun contrastRatio(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
}

fun lyricInk(
    backdrop: Color,
    seed: Color = Accent,
    light: Boolean = isLightTheme,
     
    coverBlur: Boolean = false,
): Color {
    // 对比度下限按场景取：
    //  · 封面模糊       —— 3.5:1（见 LYRIC_MIN_CONTRAST_COVER_BLUR：既保可读、又让白扫光看得出来）；
    //  · 浅色 + 自动取色 —— 3.2:1（提亮墨色，见 LYRIC_MIN_CONTRAST_DYNAMIC_LIGHT 的推导）；
    //  · 其余           —— 4.5:1。
    val floor = when {
        coverBlur -> LYRIC_MIN_CONTRAST_COVER_BLUR
        light && com.netmusiclite.data.AppearancePrefs.dynamicColor -> LYRIC_MIN_CONTRAST_DYNAMIC_LIGHT
        else -> LYRIC_MIN_CONTRAST
    }
    if (contrastRatio(seed, backdrop) >= floor) return seed
    
    //   方向的对比度分水岭其实在亮度 ≈0.179（(L+0.05)² = 1.05×0.05 ⇒ L ≈ 0.179，
    //   比它亮 → 朝黑压更容易达标；比它暗 → 朝白提）。
    //   封面模糊底的标定灰 0xFFBABABA 亮度恰为 0.49 —— 旧阈值下被判为「暗底」朝白提，
    //   而白比 0.49 的底还亮，对比度永远够不到下限，循环空跑 20 步后直接返回纯白：
    
    //   换成 0.18 后：0.49 的底朝黑压（正常路径），深色主题的 0x696969（亮度 0.14）
    //   仍然朝白提，其余路径（环境色底很亮/很暗）方向不变。
    val toward = if (backdrop.luminance() > 0.18f) Color.Black else Color.White
    
    //   「朝白插值」把三个通道**分别**往 255 推 ⇒ 通道差被压平 = 去饱和，颜色越插越白 ——
    //   深色封面的 seed 本来偏暗，要提到达标的亮度就几乎全白，光调下限治不好。
    //   封面模糊主题改用**等比缩放**：色相保留、通道差被拉开（饱和度不降反升），
    //   墨色是「有颜色的亮色」，既够可读、又不再是死白，白色扫光扫过也有对比。
    if (coverBlur) {
        scaleInk(seed, backdrop, floor, up = toward == Color.White)?.let { return it }
    }
    var t = 0.05f
    while (t < 1f) {
        val c = lerp(seed, toward, t)
        if (contrastRatio(c, backdrop) >= floor) return c
        t += 0.05f
    }
    return toward
}

private fun scaleInk(seed: Color, backdrop: Color, floor: Float, up: Boolean): Color? {
    var k = 1f
    var guard = 0
    while (guard++ < 200) {
        k += if (up) 0.08f else -0.06f
        if (k <= 0.02f || k >= 14f) return null
        val c = Color(
            (seed.red * k).coerceIn(0f, 1f),
            (seed.green * k).coerceIn(0f, 1f),
            (seed.blue * k).coerceIn(0f, 1f),
        )
        if (contrastRatio(c, backdrop) >= floor) return c
    }
    return null
}

// ---- 语义色（随明暗换深浅，保证在各自底色上都可读）----
val Gold: Color get() = if (isLightTheme) Color(0xFF8A6000) else Color(0xFFFFD60A)
val Green: Color get() = if (isLightTheme) Color(0xFF11702C) else Color(0xFF30D158)
val Blue: Color get() = if (isLightTheme) Color(0xFF0A5CBB) else Color(0xFF0A84FF)

// ════════════════════════════════════════════════════════════════════════════
//  基础色（原顶层常量 → 改为读当前色板的 getter，调用点零改动）
// ════════════════════════════════════════════════════════════════════════════

val Bg: Color get() = palette.bg
val BgElevated: Color get() = palette.bgElevated
val SurfaceGlass: Color get() = palette.glass           // 胶囊半透明材质（高斯玻璃：透出模糊背景）
val SurfaceGlassBorder: Color get() = palette.glassBorder
val SurfaceStrong: Color get() = palette.strong
val TextPrimary: Color get() = palette.textPrimary
val TextSecondary: Color get() = palette.textSecondary
val TextTertiary: Color get() = palette.textTertiary
val Separator: Color get() = palette.separator

// ════════════════════════════════════════════════════════════════════════════

// ════════════════════════════════════════════════════════════════════════════
//

//   浅色外观 + 封面模糊 → 开关『使用深色封面模糊』」——开 = 播放器组三页
//   （播放页 / 歌词页 / 更多页）整体走另一种明暗（底图打光 + 墨色 + 卡片）。
//
// 为什么用 CompositionLocal 做**页面作用域**而不是一个全局开关：
//   全局开关在路由边界会露出破绽 —— 进播放页时身后的主页当场换色、
//   离开播放页时正在滑出的页面中途翻色。作用域挂在三个页面根上，
//   页面外的一切（主页、设置、列表…）永远读全局主题，零闪烁。
//
// 页面内的取色走下面的 Play* 变体（与全局同名色一一对应），
// 不在 [PlayToneScope] 里时 `LocalPlayLight.current == null` ⇒ 恒等于全局值，
// 所以所有 Play* 变体在作用域外零行为差异。

 
private val LocalPlayLight = compositionLocalOf<Boolean?> { null }

val playLightTheme: Boolean
    @Composable get() = LocalPlayLight.current ?: isLightTheme

@Composable
fun PlayToneScope(content: @Composable () -> Unit) {
    if (com.netmusiclite.data.AppearancePrefs.isM3e || !com.netmusiclite.data.AppearancePrefs.coverBlurToneFlip) {
        content()
        return
    }
    CompositionLocalProvider(LocalPlayLight provides !isLightTheme, content = content)
}

 
@Composable
private fun playPalette(): AppPalette = if (playLightTheme) LightPalette else DarkPalette

val PlayBg: Color
    @Composable get() = playPalette().bg

 
val PlayBgElevated: Color
    @Composable get() = playPalette().bgElevated

val PlaySurfaceGlass: Color
    @Composable get() = playPalette().glass
val PlaySurfaceGlassBorder: Color
    @Composable get() = playPalette().glassBorder
val PlayTextPrimary: Color
    @Composable get() = playPalette().textPrimary
val PlayTextSecondary: Color
    @Composable get() = playPalette().textSecondary
val PlayTextTertiary: Color
    @Composable get() = playPalette().textTertiary
val PlayAccent: Color
    @Composable get() = resolveAccent(playLightTheme)
val PlaySongAccent: Color
    @Composable get() = resolveSongAccent(playLightTheme)

@Composable
fun screenBg(): Color = Color.Transparent

 
@Composable
fun headerFade(): Color =
    if (com.netmusiclite.data.BackgroundStore.ready) Color.Transparent else Bg

object T {
    // 字号体系（圆屏 233dp，全部偏小）
    val title: TextStyle
        get() = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp, color = TextPrimary)
    val body: TextStyle
        get() = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal, color = TextPrimary)
    val secondary: TextStyle
        get() = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Normal, color = TextSecondary)
    val caption: TextStyle
        get() = TextStyle(fontSize = 9.sp, fontWeight = FontWeight.Normal, color = TextTertiary)
    val button: TextStyle
        get() = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = TextPrimary)
}

private val classicTypography = with(Typography()) {
    copy(
        labelLarge = labelLarge.copy(fontWeight = FontWeight.Normal),
        labelMedium = labelMedium.copy(fontWeight = FontWeight.Normal),
        labelSmall = labelSmall.copy(fontWeight = FontWeight.Normal),
    )
}

// ════════════════════════════════════════════════════════════════════════════
//  种子色 → M3 角色梯度派生
// ════════════════════════════════════════════════════════════════════════════
//
// ⚠ 这里为什么不用 `ColorScheme.fromSeed`：
//   本项目 compose-bom = 2024.10.00 ⇒ material3 **1.3.0**，而 `ColorScheme.fromSeed`
//   是 material3 **1.4.0** 才加入的 API（已用 javap 核实 1.3.0 的 aar 里连
//   `ColorScheme$Companion` 都不存在，只有 `dynamicLight/DarkColorScheme`）。
//   所以改为「M3 baseline 全套角色打底 + 自己按 HSL 近似派生种子相关角色」，
//   效果等价于 fromSeed，且不引入依赖升级风险。
//   另注：1.3.0 的 ColorScheme 恰好是 **36 个角色**（无 `*Fixed` 系列，那也是 1.4.0 的），
//   所以下面 copy() 覆盖 32 个 + error 四色沿用 baseline = 36，不多不少。

 
private data class Hsl(val h: Float, val s: Float, val l: Float)

private fun Color.toHsl(): Hsl {
    val r = red
    val g = green
    val b = blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val l = (max + min) / 2f
    if (max == min) return Hsl(0f, 0f, l)
    val d = max - min
    val s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
    val h = if (max == r) {
        ((g - b) / d + if (g < b) 6f else 0f) / 6f
    } else if (max == g) {
        ((b - r) / d + 2f) / 6f
    } else {
        ((r - g) / d + 4f) / 6f
    }
    return Hsl(h, s, l)
}

private fun hsl(h: Float, s: Float, l: Float): Color {
    val ss = s.coerceIn(0f, 1f)
    val ll = l.coerceIn(0f, 1f)
    if (ss <= 0f) return Color(ll, ll, ll)
    val q = if (ll < 0.5f) ll * (1f + ss) else ll + ss - ll * ss
    val p = 2f * ll - q
    fun ch(t0: Float): Float {
        var t = t0
        if (t < 0f) t += 1f
        if (t > 1f) t -= 1f
        return when {
            t < 1f / 6f -> p + (q - p) * 6f * t
            t < 1f / 2f -> q
            t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
            else -> p
        }
    }
    return Color(ch(h + 1f / 3f), ch(h), ch(h - 1f / 3f))
}

 
private data class AccentRamp(
    val primary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val onSecondary: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val tertiary: Color,
    val onTertiary: Color,
    val tertiaryContainer: Color,
    val onTertiaryContainer: Color,
)

private fun accentRamp(seed: Color, dark: Boolean): AccentRamp {
    val hct = Hct.fromInt(seed.toArgb())
    val pChroma = if (hct.chroma < 6.0) hct.chroma else hct.chroma.coerceIn(24.0, 48.0)
    val sChroma = if (hct.chroma < 6.0) hct.chroma else 16.0
    val tChroma = if (hct.chroma < 6.0) hct.chroma else 24.0
    val pPal = TonalPalette.fromHueAndChroma(hct.hue, pChroma)
    val sPal = TonalPalette.fromHueAndChroma(hct.hue, sChroma)
    val tPal = TonalPalette.fromHueAndChroma((hct.hue + 60.0) % 360.0, tChroma)
    return if (!dark) AccentRamp(
        primary = Color(pPal.tone(40)),
        primaryContainer = Color(pPal.tone(90)),
        onPrimaryContainer = Color(pPal.tone(10)),
        secondary = Color(sPal.tone(40)),
        onSecondary = Color.White,
        secondaryContainer = Color(sPal.tone(90)),
        onSecondaryContainer = Color(sPal.tone(10)),
        tertiary = Color(tPal.tone(40)),
        onTertiary = Color.White,
        tertiaryContainer = Color(tPal.tone(90)),
        onTertiaryContainer = Color(tPal.tone(10)),
    ) else AccentRamp(
        primary = Color(pPal.tone(80)),
        primaryContainer = Color(pPal.tone(30)),
        onPrimaryContainer = Color(pPal.tone(90)),
        secondary = Color(sPal.tone(80)),
        onSecondary = Color(sPal.tone(20)),
        secondaryContainer = Color(sPal.tone(30)),
        onSecondaryContainer = Color(sPal.tone(90)),
        tertiary = Color(tPal.tone(80)),
        onTertiary = Color(tPal.tone(20)),
        tertiaryContainer = Color(tPal.tone(30)),
        onTertiaryContainer = Color(tPal.tone(90)),
    )
}

// ════════════════════════════════════════════════════════════════════════════
//  Material 3 ColorScheme（36 角色全覆盖）
// ════════════════════════════════════════════════════════════════════════════

@Composable
private fun buildColorScheme(pal: AppPalette, accent: Color): ColorScheme {
    val base: ColorScheme = if (pal.light) lightColorScheme() else darkColorScheme()
    val r = accentRamp(accent, dark = !pal.light)
    // 中性 surface 容器阶梯：避免 Switch / Slider 落在 baseline 的紫调灰上
    val scLowest = if (pal.light) Color(0xFFFFFFFF) else Color(0xFF0E0E11)
    val scLow = if (pal.light) Color(0xFFF3F3F6) else Color(0xFF141418)
    val scMid = if (pal.light) Color(0xFFEDEDF1) else Color(0xFF1B1B1F)
    val scHigh = if (pal.light) Color(0xFFE7E7EC) else Color(0xFF232328)
    val scHighest = if (pal.light) Color(0xFFE0E0E6) else Color(0xFF2C2C32)
    return base.copy(
        primary = accent,
        onPrimary = OnAccent,
        primaryContainer = r.primaryContainer,
        onPrimaryContainer = r.onPrimaryContainer,
        inversePrimary = r.primary,
        secondary = r.secondary,
        onSecondary = r.onSecondary,
        secondaryContainer = r.secondaryContainer,
        onSecondaryContainer = r.onSecondaryContainer,
        tertiary = r.tertiary,
        onTertiary = r.onTertiary,
        tertiaryContainer = r.tertiaryContainer,
        onTertiaryContainer = r.onTertiaryContainer,
        background = pal.bg,
        onBackground = pal.textPrimary,
        surface = pal.bgElevated,
        onSurface = pal.textPrimary,
        surfaceVariant = pal.strong,
        onSurfaceVariant = pal.textSecondary,
        surfaceTint = accent,
        inverseSurface = if (pal.light) Color(0xFF2F2F33) else Color(0xFFF0F0F3),
        inverseOnSurface = if (pal.light) Color(0xFFF5F5F7) else Color(0xFF17171A),
        outline = pal.glassBorder,
        outlineVariant = pal.separator,
        scrim = Color.Black.copy(alpha = 0.6f),
        surfaceBright = if (pal.light) Color(0xFFFBFBFD) else Color(0xFF26262B),
        surfaceDim = if (pal.light) Color(0xFFE2E2E7) else Color(0xFF0C0C0F),
        surfaceContainerLowest = scLowest,
        surfaceContainerLow = scLow,
        surfaceContainer = scMid,
        surfaceContainerHigh = scHigh,
        surfaceContainerHighest = scHighest,
    )
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    // Preserve the navigation/saveable subtree when switching between the two independent themes.
    val latestContent = androidx.compose.runtime.rememberUpdatedState(content)
    val preservedContent = remember { androidx.compose.runtime.movableContentOf { latestContent.value() } }

    // 把系统深浅同步到偏好（「跟随系统」模式已从设置页移除，这里保留同步做防御）。
    // 用 SideEffect 而不是组合期直接赋值 —— 组合期写状态是反模式（可能触发重组环）。
    // 首次启动的初值由 AppearancePrefs.init() 从 Configuration 读出，所以不会有一帧错色。
    val sysDark = isSystemInDarkTheme()
    SideEffect { com.netmusiclite.data.AppearancePrefs.systemDark = sysDark }

    val pal = palette        // 读组合状态 → 换主题整树重组
    
    //   DynamicSeed.systemColor）已随「删掉系统壁纸效果」整体移除。

    val accent = Accent

    
    //   大小 → 覆写 LocalDensity.fontScale：所有文本都按 sp 定义，一处覆写全局生效；
    

    val baseDensity = LocalDensity.current
    val baseResolver = LocalFontFamilyResolver.current
    val appContext = LocalContext.current.applicationContext
    val scale = com.netmusiclite.data.AppearancePrefs.fontScale
    val weightLevel = com.netmusiclite.data.AppearancePrefs.fontWeightLevel
    
    //   整套 UI 的 dp 值是按 466×466 / density 2.0 = **233dp** 的设计基准写死的。换到别的
    //   dp 尺寸（三星 40mm 198dp、Ticwatch 227dp、Galaxy Watch 6 44mm 240dp…）后，同样
    //   的固定 dp 在屏上占比不同，居中/贴边/留白全部错位 —— 就是用户看到的「组件位移」。
    //   修法是**整体等比缩放**：把 LocalDensity.density 乘上「屏宽 / 设计基准」，
    //   让 233dp 的设计在任何屏上都恰好铺满短边，所有 dp 与 sp 一起等比 ——
    //   零散落改动（不必去逐个文件改 dp），触摸/命中测试也跟着缩放，不会错位。
    //   基准屏（本机 466×466）uiScale = 1.0 ⇒ density 与旧版**完全一致**，一个像素不变。
    //   ⚠ 代价：LocalConfiguration.screenWidthDp 是「系统 dp」，缩放后不再等于屏宽 ——
    //     凡是要「屏幕尺寸」的地方必须改走 screenWidthUiDp()/screenHeightUiDp()（见 Common.kt）。
    val uiScale = screenUiScale()
    val density = remember(baseDensity, scale, uiScale) {
        val d = baseDensity.density * uiScale
        val f = baseDensity.fontScale * DEFAULT_TEXT_SCALE * scale
        if (d == baseDensity.density && f == baseDensity.fontScale) baseDensity
        else Density(d, f)
    }
    val resolver = remember(baseResolver, weightLevel) {
        val shift = FONT_WEIGHT_SHIFTS.getOrElse(weightLevel) { 0 }
        if (shift == 0) baseResolver else shiftedFontFamilyResolver(appContext, shift)
    }
    CompositionLocalProvider(
        LocalDensity provides density,
        LocalClockFontScale provides baseDensity.fontScale,
        LocalLyricResolver provides baseResolver,
        // 缩放系数供「屏幕尺寸换算」使用（screenWidthUiDp 等），值极少变 → static 更省开销
        LocalUiScale provides uiScale,
        LocalFontFamilyResolver provides resolver,
    ) {
        if (com.netmusiclite.data.AppearancePrefs.isM3e) {
            com.netmusiclite.ui.m3e.M3eTheme(EffectiveSeed, preservedContent)
        } else {
            MaterialTheme(colorScheme = buildColorScheme(pal, accent), typography = classicTypography, content = preservedContent)
        }
    }
}

const val DESIGN_SCREEN_DP = 233f

 
private const val DEFAULT_TEXT_SCALE = 1.06f

private val LocalLyricResolver = staticCompositionLocalOf<androidx.compose.ui.text.font.FontFamily.Resolver?> { null }

@Composable
internal fun LyricTypography(content: @Composable () -> Unit) {
    val outerDensity = LocalDensity.current
    val neutralFontScale = LocalClockFontScale.current * DEFAULT_TEXT_SCALE
    val density = remember(outerDensity.density, neutralFontScale) {
        Density(outerDensity.density, neutralFontScale)
    }
    CompositionLocalProvider(
        LocalDensity provides density,
        LocalFontFamilyResolver provides (LocalLyricResolver.current ?: LocalFontFamilyResolver.current),
        content = content,
    )
}

@Composable
fun screenUiScale(): Float {
    val cfg = LocalConfiguration.current
    val shortDp = minOf(cfg.screenWidthDp, cfg.screenHeightDp).toFloat()
    if (shortDp <= 0f) return 1f
    return (shortDp / DESIGN_SCREEN_DP).coerceIn(0.60f, 1.50f)
}

val LocalUiScale = staticCompositionLocalOf { 1f }

 
val LocalClockFontScale = staticCompositionLocalOf { 1f }

