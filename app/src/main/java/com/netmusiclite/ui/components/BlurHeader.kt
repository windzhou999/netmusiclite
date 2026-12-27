package com.netmusiclite.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.nav.NavMotionKind

 
@Composable
internal fun ArtistHeader(
    title: String,
    subtitle: String? = null,
    height: Dp = 150.dp,
    avatarUrl: String? = null,
    avatarSize: Dp = 56.dp,
    actions: (@Composable () -> Unit)? = null,
) {
    Box(Modifier.fillMaxWidth().height(height)) {
        Column(
            Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp).padding(bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val showAvatar = avatarUrl != null || !com.netmusiclite.data.AppearancePrefs.isM3e
                if (showAvatar) {
                    CoverImage(avatarUrl, avatarSize, Modifier, CircleShape)
                    Spacer(Modifier.width(10.dp))
                }
                Column(horizontalAlignment = if (showAvatar) Alignment.Start else Alignment.CenterHorizontally) {
                    Text(
                        title,
                        fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextPrimary,
                        textAlign = TextAlign.Center, maxLines = 1,
                        // 轻投影：任何底图上都不糊（1dp 偏移 + 6px 模糊，肉眼只感到字更实）
                        style = HEADER_TEXT_SHADOW,
                    )
                    if (subtitle != null) {
                        Text(
                            subtitle, fontSize = 10.sp,
                            // 副标题从 70% 白提到 92% 白 + 同款投影：小字号抗锯齿后不再发灰
                            color = TextPrimary.copy(alpha = 0.92f), maxLines = 1,
                            style = HEADER_TEXT_SHADOW,
                        )
                    }
                }
            }
            if (actions != null) {
                Spacer(Modifier.height(8.dp))
                actions()
            }
        }
    }
}

private val HEADER_TEXT_SHADOW = TextStyle(
    shadow = Shadow(
        color = Color.Black.copy(alpha = 0.55f),
        offset = Offset(0f, 1f),
        blurRadius = 6f,
    )
)

 
@Composable
fun CircleSvgButton(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 21.dp,
    container: Color = Color.White.copy(alpha = 0.14f),
    tint: Color = TextPrimary,
    contentDesc: String = "",
    navMotionKind: NavMotionKind? = null,
    onClick: () -> Unit,
) {
    Pressable(onClick = onClick, modifier = modifier, navMotionKind = navMotionKind) {
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(container),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = contentDesc, tint = tint, modifier = Modifier.size(iconSize))
        }
    }
}

 
@Composable
fun CircleSvgButtonFilled(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    tint: Color = com.netmusiclite.ui.theme.OnAccent,
    navMotionKind: NavMotionKind? = null,
    onClick: () -> Unit,
) = CircleSvgButton(icon = icon, modifier = modifier, size = size,
    container = Accent, tint = tint, navMotionKind = navMotionKind, onClick = onClick)
