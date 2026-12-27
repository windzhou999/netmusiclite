package com.netmusiclite.ui.m3e

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import com.netmusiclite.ui.components.LocalRefreshVisible
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.wear.compose.material3.TimeText
import com.netmusiclite.ui.theme.LocalClockFontScale
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Shapes
import androidx.wear.compose.material3.Typography
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.TonalPalette

// Apply the requested 20% reduction to the preceding +7% color adjustment.
private const val CHROMA_GAIN = 1.07 * 0.80
private const val SURFACE_OPACITY = 0.93f

 
@Composable
internal fun homeCardSurface(): Color {
    val surface = MaterialTheme.colorScheme.surfaceContainer
    return surface.copy(alpha = (surface.alpha - .12f).coerceAtLeast(0f)).m3eSongSurface(.05f)
}

fun Color.m3eSurface(): Color = copy(alpha = alpha * SURFACE_OPACITY)

 
internal fun Color.m3eSongSurface(additionalTransparency: Float = .20f): Color {
    val coverBlur = com.netmusiclite.data.AppearancePrefs.m3eBackgroundStyle ==
        com.netmusiclite.data.M3eBackgroundStyle.COVER_BLUR
    val applies = !com.netmusiclite.data.AppearancePrefs.m3eBackgroundPlayerOnly ||
        com.netmusiclite.ui.components.AmbientSurface.active
    return if (coverBlur && applies) copy(alpha = (alpha - additionalTransparency).coerceIn(0f, 1f)) else this
}

 
fun monetColor(seed: Color, tone: Int, chroma: Double? = null): Color {
    val hct = Hct.fromInt(seed.toArgb())
    return Color(TonalPalette.fromHueAndChroma(hct.hue, (chroma ?: hct.chroma) * CHROMA_GAIN).tone(tone))
}

private fun TextStyle.regular() = copy(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal)

private val watchTypography = with(Typography()) {
    copy(
        arcLarge = arcLarge.copy(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal),
        arcMedium = arcMedium.copy(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal),
        arcSmall = arcSmall.copy(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal),
        labelLarge = labelLarge.regular(),
        labelMedium = labelMedium.regular(),
        labelSmall = labelSmall.regular(),
        bodyLarge = bodyLarge.regular(),
        bodyMedium = bodyMedium.regular(),
        bodySmall = bodySmall.regular(),
        bodyExtraSmall = bodyExtraSmall.regular(),
        numeralExtraLarge = numeralExtraLarge.regular(),
        numeralLarge = numeralLarge.regular(),
        numeralMedium = numeralMedium.regular(),
        numeralSmall = numeralSmall.regular(),
        numeralExtraSmall = numeralExtraSmall.regular(),
    )
}

@Composable
fun M3eTheme(seed: Color, content: @Composable () -> Unit) {
    val colors = remember(seed) {
        val hct = Hct.fromInt(seed.toArgb())
        val primaryChroma = if (hct.chroma < 6.0) hct.chroma else hct.chroma.coerceIn(24.0, 48.0)
        fun primary(tone: Int) = monetColor(seed, tone, primaryChroma)
        fun secondary(tone: Int) = monetColor(seed, tone, 16.0)
        fun tertiary(tone: Int) = Color(TonalPalette.fromHueAndChroma((hct.hue + 60.0) % 360.0, 24.0 * CHROMA_GAIN).tone(tone))
        val bg = Color.Black
        val scLow = Color(0xFF141414).m3eSurface()
        val sc = Color(0xFF1C1C1C).m3eSurface()
        val scHigh = Color(0xFF292929).m3eSurface()
        val p80 = com.netmusiclite.ui.theme.ensureContrast(primary(80), scHigh, minContrast = 4.5f).m3eSurface()
        val p70 = com.netmusiclite.ui.theme.ensureContrast(primary(70), scHigh, minContrast = 3.5f).m3eSurface()
        val p30 = primary(30).m3eSurface()
        val s80 = com.netmusiclite.ui.theme.ensureContrast(secondary(80), scHigh, minContrast = 4.0f).m3eSurface()
        val s70 = com.netmusiclite.ui.theme.ensureContrast(secondary(70), scHigh, minContrast = 3.2f).m3eSurface()
        val t80 = com.netmusiclite.ui.theme.ensureContrast(tertiary(80), scHigh, minContrast = 4.0f).m3eSurface()
        val t70 = com.netmusiclite.ui.theme.ensureContrast(tertiary(70), scHigh, minContrast = 3.2f).m3eSurface()
        ColorScheme(
            primary = p80, primaryDim = p70, primaryContainer = p30,
            onPrimary = com.netmusiclite.ui.theme.onColorFor(p80),
            onPrimaryContainer = com.netmusiclite.ui.theme.ensureContrast(primary(90), p30, minContrast = 4.5f),
            secondary = s80, secondaryDim = s70, secondaryContainer = secondary(30).m3eSurface(),
            onSecondary = com.netmusiclite.ui.theme.onColorFor(s80),
            onSecondaryContainer = com.netmusiclite.ui.theme.ensureContrast(secondary(90), secondary(30), minContrast = 4.5f),
            tertiary = t80, tertiaryDim = t70, tertiaryContainer = tertiary(30).m3eSurface(),
            onTertiary = com.netmusiclite.ui.theme.onColorFor(t80),
            onTertiaryContainer = com.netmusiclite.ui.theme.ensureContrast(tertiary(90), tertiary(30), minContrast = 4.5f),
            background = bg, onBackground = Color(0xFFF5F5F5),
            surfaceContainerLow = scLow, surfaceContainer = sc,
            surfaceContainerHigh = scHigh, onSurface = Color(0xFFF5F5F5),
            onSurfaceVariant = Color(0xFFCAC4D0), outline = Color(0xFF938F99), outlineVariant = Color(0xFF49454F),
        )
    }
    MaterialTheme(colorScheme = colors, typography = watchTypography, shapes = Shapes(small = RoundedCornerShape(9.dp))) {
        val refreshing = remember { mutableStateOf(false) }
        AppScaffold(timeText = { OriginalSizeClock {
            androidx.compose.animation.AnimatedVisibility(
                visible = !refreshing.value && !com.netmusiclite.ui.components.seekPreviewVisible,
                enter = androidx.compose.animation.slideInVertically { -it } + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.slideOutVertically { -it } + androidx.compose.animation.fadeOut(),
            ) { TimeText() }
        } }) {
            CompositionLocalProvider(LocalRefreshVisible provides refreshing, content = content)
        }
    }
}

@Composable
internal fun OriginalSizeClock(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val fontScale = LocalClockFontScale.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale), content = content)
}
