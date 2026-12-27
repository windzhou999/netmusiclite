package com.netmusiclite.ui.m3e

import com.netmusiclite.ui.components.WatchLoading

import com.netmusiclite.ui.components.holdSeek
import com.netmusiclite.ui.components.collapseSeekRing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButtonDefaults
import androidx.wear.compose.material3.MaterialTheme
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.Song
import com.netmusiclite.ui.components.pressStretch
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.components.PressMotion
import com.netmusiclite.ui.components.RotatingCover
import com.netmusiclite.ui.components.frostedGlass

 
@Composable
fun M3ePlayerControlButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    size: Dp = 44.dp,
    highlighted: Boolean = false,
) {
    if (com.netmusiclite.ui.components.playerCoverGlassMatchesBackground()) {
        // The outer spring supplies press feedback. A Material ripple/state-layer would add
        // a second bright overlay and invalidate the material's luminance bound while held.
        Box(
            Modifier.size(size).pressStretch()
                .frostedGlass(CircleShape, forceGlass = true)
                .border(0.6.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = .16f), CircleShape)
                .clickable(interactionSource = remember { MutableInteractionSource() },
                    indication = null, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, description, Modifier.size(if (size < 40.dp) 20.dp else 26.dp),
                tint = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
        }
        return
    }
    FilledTonalIconButton(
        onClick = onClick,
        modifier = Modifier.size(size).pressStretch()
            .frostedGlass(CircleShape, forceGlass = true)
            .border(0.6.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = .16f), CircleShape),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = Color.Transparent,
            contentColor = if (highlighted) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Icon(icon, description, Modifier.size(if (size < 40.dp) 20.dp else 26.dp))
    }
}

@Composable
fun M3ePlayerCoverButton(playing: Boolean, song: Song?, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var pressed by remember { mutableStateOf(false) }
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) PressMotion.SCALE else 1f,
        animationSpec = PressMotion.spec(pressed),
        label = "m3eCoverPress",
    )
    Box(
        Modifier
            .size(68.dp)
            .graphicsLayer {
                scaleX = com.netmusiclite.ui.components.PressMotion.stretchX(pressScale)
                scaleY = com.netmusiclite.ui.components.PressMotion.stretchY(pressScale)
            }
            .pointerInput(onClick) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        try { tryAwaitRelease() } finally { pressed = false }
                    },
                    onTap = { onClick() },
                )
            }
            .holdSeek(),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(64.dp).clip(CircleShape), contentAlignment = Alignment.Center) {
            RotatingCover(song, 64.dp, playing)
            if (!playing && !PlayerEngine.loading) {
                Box(
                    Modifier.size(64.dp).background(scheme.background.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.Play, "播放", Modifier.size(27.dp), tint = scheme.onSurface)
                }
            }
            if (PlayerEngine.loading) WatchLoading(Modifier.size(28.dp))
        }
        Canvas(Modifier.matchParentSize().collapseSeekRing()) {
            val stroke = 3.dp.toPx()
            drawCircle(
                color = scheme.primary,
                radius = size.minDimension / 2f - stroke / 2f,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
    }
}
