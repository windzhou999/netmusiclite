package com.netmusiclite.ui.components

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netmusiclite.ui.theme.SurfaceGlass
import com.netmusiclite.ui.theme.SurfaceStrong
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.TextSecondary
import com.netmusiclite.ui.theme.T
import com.netmusiclite.ui.nav.NavMotionKind
import com.netmusiclite.ui.nav.TransitionCoordinator

@Composable
fun Modifier.pressScale(scaleTo: Float = PressMotion.SCALE): Modifier {
    return pressStretch(scaleTo = scaleTo)
}

 
@Composable
fun Pressable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    scaleTo: Float = PressMotion.SCALE,
    navMotionKind: NavMotionKind? = null,
    content: @Composable () -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val coordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }
    Box(
        modifier = modifier
            .onGloballyPositioned { coordinates.value = it }
            .pressStretch(interactionSource = src, scaleTo = scaleTo)
            .clickable(interactionSource = src, indication = null) {
                if (navMotionKind == null) onClick()
                else TransitionCoordinator.withSource(navMotionKind, coordinates.value, onClick)
            },
    ) { content() }
}

@Composable
fun CapsuleCard(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    iconTint: Color = TextPrimary,
    iconBg: Color = SurfaceStrong,
    navMotionKind: NavMotionKind? = null,
    onClick: () -> Unit = {},
) {
    if (com.netmusiclite.data.AppearancePrefs.isM3e) {
        com.netmusiclite.ui.m3e.M3eIconCard(title, icon, subtitle, modifier, onClick = onClick)
        return
    }

    val shape = RoundedCornerShape(50)
    val src = remember { MutableInteractionSource() }
    val coordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }
    Row(
        modifier = modifier
            .onGloballyPositioned { coordinates.value = it }
            .fillMaxWidth()
            
            .heightIn(min = 66.dp)
            .pressStretch(interactionSource = src)
            .clip(shape)
            .background(SurfaceGlass)
            .glassEdgeHighlight(shape)
            .clickable(interactionSource = src, indication = null) {
                if (navMotionKind == null) onClick()
                else TransitionCoordinator.withSource(navMotionKind, coordinates.value, onClick)
            }
            .padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(iconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = title, tint = iconTint, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(11.dp))
        Column {
            Text(title, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(subtitle, fontSize = 10.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
