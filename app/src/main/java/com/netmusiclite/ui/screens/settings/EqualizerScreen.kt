package com.netmusiclite.ui.screens.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netmusiclite.data.AppearancePrefs
import com.netmusiclite.data.EqualizerPrefs
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.components.isRoundScreen
import com.netmusiclite.ui.components.pressStretch
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.AccentSoft
import com.netmusiclite.ui.theme.SurfaceStrong
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.TextSecondary
import com.netmusiclite.ui.theme.TextTertiary
import com.netmusiclite.ui.theme.screenBg
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun EqualizerScreen() {
    val round = isRoundScreen()
    val m3e = AppearancePrefs.isM3e
    val colors = equalizerColors(m3e)
    val gains = EqualizerPrefs.gains

    BoxWithConstraints(Modifier.fillMaxSize().background(screenBg())) {
        val bandFont = if (round && maxWidth < 200.dp) 7.sp else 7.5.sp
        val side = if (round) maxWidth * 0.12f else 8.dp
        val top = if (round) maxHeight * 0.16f else maxHeight * 0.045f
        val bottom = if (round) maxHeight * 0.16f else maxHeight * 0.055f

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = side)
                .padding(top = top, bottom = bottom)
                .background(colors.panel, RoundedCornerShape(22.dp))
                .padding(horizontal = 6.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "均衡器",
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.text,
                        maxLines = 1,
                    )
                    Text(
                        "上下拖动调节",
                        fontSize = 7.5.sp,
                        lineHeight = 10.sp,
                        color = colors.secondary,
                        maxLines = 1,
                    )
                }
                ResetPill(
                    enabled = !EqualizerPrefs.isFlat,
                    colors = colors,
                    onClick = {
                        EqualizerPrefs.reset()
                        PlayerEngine.setEqualizerGains(EqualizerPrefs.gains)
                    },
                )
            }

            Spacer(Modifier.height(5.dp))

            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EqualizerPrefs.BAND_LABELS.forEachIndexed { index, label ->
                    BandSlider(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        label = label,
                        db = gains[index],
                        colors = colors,
                        fontSize = bandFont,
                        onValueChange = { value ->
                            EqualizerPrefs.setBand(index, value)
                            PlayerEngine.setEqualizerGains(EqualizerPrefs.gains)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ResetPill(enabled: Boolean, colors: EqualizerColors, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.42f)
            .clip(shape)
            .background(if (enabled) colors.accentSoft else colors.panel.copy(alpha = 0.5f))
            .border(1.dp, if (enabled) colors.accent.copy(alpha = 0.35f) else colors.border, shape)
            .pressStretch(enabled = enabled, interactionSource = interaction)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            AppIcons.Refresh,
            contentDescription = null,
            tint = if (enabled) colors.accent else colors.secondary,
            modifier = Modifier.size(11.dp),
        )
        Spacer(Modifier.size(3.dp))
        Text(
            "重置",
            fontSize = 8.sp,
            lineHeight = 10.sp,
            fontWeight = FontWeight.Normal,
            color = if (enabled) colors.accent else colors.secondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun BandSlider(
    modifier: Modifier,
    label: String,
    db: Int,
    colors: EqualizerColors,
    fontSize: androidx.compose.ui.unit.TextUnit,
    onValueChange: (Int) -> Unit,
) {
    var dragging by remember { mutableStateOf(false) }
    val latestCallback = rememberUpdatedState(onValueChange)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            label,
            fontSize = fontSize,
            lineHeight = fontSize * 1.25f,
            fontWeight = FontWeight.Normal,
            color = if (db != 0) colors.accent else colors.secondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val start = down.position
                        var latestY = down.position.y
                        var isDragging = false
                        var cancelled = false

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (!cancelled) {
                                    latestCallback.value(yToDb(latestY, size.height))
                                    change.consume()
                                }
                                break
                            }
                            latestY = change.position.y
                            if (!isDragging) {
                                val dx = abs(change.position.x - start.x)
                                val dy = abs(change.position.y - start.y)
                                if (dx > touchSlop && dx > dy) {
                                    cancelled = true
                                    break
                                }
                                if (dy > touchSlop) {
                                    isDragging = true
                                    dragging = true
                                }
                            }
                            if (isDragging) {
                                change.consume()
                                latestCallback.value(yToDb(change.position.y, size.height))
                            }
                        }
                        dragging = false
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            val trackColor = colors.track
            val zeroColor = colors.zero
            val accent = colors.accent
            val glow = colors.accentSoft
            Canvas(Modifier.fillMaxSize()) {
                val centerX = size.width / 2f
                val zeroY = size.height / 2f
                val thumbY = ((EqualizerPrefs.MAX_DB - db).toFloat() /
                    (EqualizerPrefs.MAX_DB - EqualizerPrefs.MIN_DB)) * size.height

                drawLine(
                    color = trackColor,
                    start = Offset(centerX, 0f),
                    end = Offset(centerX, size.height),
                    strokeWidth = 2.4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = zeroColor,
                    start = Offset(0f, zeroY),
                    end = Offset(size.width, zeroY),
                    strokeWidth = 0.8.dp.toPx(),
                )
                if (db != 0) {
                    drawLine(
                        color = accent,
                        start = Offset(centerX, zeroY),
                        end = Offset(centerX, thumbY),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                drawCircle(
                    color = glow,
                    radius = if (dragging) 7.dp.toPx() else 6.dp.toPx(),
                    center = Offset(centerX, thumbY),
                )
                drawCircle(
                    color = accent,
                    radius = 5.dp.toPx(),
                    center = Offset(centerX, thumbY),
                )
                drawCircle(
                    color = accent.copy(alpha = 0.35f),
                    radius = 2.dp.toPx(),
                    center = Offset(centerX, thumbY),
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            EqualizerPrefs.dbText(db),
            fontSize = fontSize,
            lineHeight = fontSize * 1.25f,
            fontWeight = FontWeight.Normal,
            color = if (db != 0) colors.accent else colors.tertiary,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

private fun yToDb(y: Float, height: Int): Int {
    if (height <= 0) return 0
    val ratio = (y / height).coerceIn(0f, 1f)
    val db = EqualizerPrefs.MAX_DB -
        ratio * (EqualizerPrefs.MAX_DB - EqualizerPrefs.MIN_DB)
    return db.roundToInt().coerceIn(EqualizerPrefs.MIN_DB, EqualizerPrefs.MAX_DB)
}

private data class EqualizerColors(
    val accent: Color,
    val accentSoft: Color,
    val text: Color,
    val secondary: Color,
    val tertiary: Color,
    val panel: Color,
    val border: Color,
    val track: Color,
    val zero: Color,
)

@Composable
private fun equalizerColors(m3e: Boolean): EqualizerColors {
    if (m3e) {
        val scheme = MaterialTheme.colorScheme
        return EqualizerColors(
            accent = scheme.primary,
            accentSoft = scheme.primary.copy(alpha = 0.16f),
            text = scheme.onSurface,
            secondary = scheme.onSurfaceVariant,
            tertiary = scheme.outline,
            panel = scheme.surfaceContainerHigh,
            border = scheme.outlineVariant,
            track = scheme.onSurfaceVariant.copy(alpha = 0.28f),
            zero = scheme.outline.copy(alpha = 0.65f),
        )
    }
    return EqualizerColors(
        accent = Accent,
        accentSoft = AccentSoft,
        text = TextPrimary,
        secondary = TextSecondary,
        tertiary = TextTertiary,
        panel = SurfaceStrong,
        border = TextTertiary.copy(alpha = 0.35f),
        track = TextTertiary.copy(alpha = 0.30f),
        zero = TextTertiary.copy(alpha = 0.55f),
    )
}
