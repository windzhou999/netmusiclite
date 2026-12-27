package com.netmusiclite.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.netmusiclite.data.AppearancePrefs

 
private val FAN_ROUND_BUTTON = 36.dp
private val FAN_ROUND_ICON = 17.dp

@Composable
fun FanRoundActions(
    liked: Boolean,
    onLike: () -> Unit,
    onComment: (() -> Unit)?,
    modifier: Modifier = Modifier,
    commentDesc: String = "评论",
) {
    if (AppearancePrefs.isM3e) {
        Row(
            modifier,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.wear.compose.material3.FilledTonalIconButton(
                onClick = onLike,
                modifier = Modifier.size(FAN_ROUND_BUTTON).pressStretch(),
            ) {
                androidx.wear.compose.material3.Icon(
                    if (liked) AppIcons.HeartFill else AppIcons.Heart,
                    contentDescription = if (liked) "取消赞" else "点赞",
                    modifier = Modifier.size(FAN_ROUND_ICON),
                    tint = if (liked) androidx.wear.compose.material3.MaterialTheme.colorScheme.primary
                    else androidx.wear.compose.material3.LocalContentColor.current,
                )
            }
            val m3eCommentTint = androidx.wear.compose.material3.MaterialTheme.colorScheme.onSecondaryContainer
            val m3eCommentFace: @Composable () -> Unit = {
                androidx.wear.compose.material3.Icon(
                    AppIcons.CommentIc,
                    contentDescription = commentDesc,
                    modifier = Modifier.size(FAN_ROUND_ICON),
                    tint = m3eCommentTint,
                )
            }
            if (onComment != null) {
                androidx.wear.compose.material3.FilledTonalIconButton(
                    onClick = onComment,
                    modifier = Modifier.size(FAN_ROUND_BUTTON).pressStretch(),
                ) { m3eCommentFace() }
            } else {
                Box(
                    modifier = Modifier
                        .size(FAN_ROUND_BUTTON)
                        .clip(CircleShape)
                        .background(androidx.wear.compose.material3.MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) { m3eCommentFace() }
            }
        }
        return
    }

    val likeInk = if (liked) CommunityInk.accent else CommunityInk.secondary
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Pressable(
            onClick = onLike,
            modifier = Modifier
                .size(FAN_ROUND_BUTTON)
                .clip(CircleShape)
                .background(likeInk.copy(alpha = .10f)),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    if (liked) AppIcons.HeartFill else AppIcons.Heart,
                    contentDescription = if (liked) "取消赞" else "点赞",
                    tint = likeInk,
                    modifier = Modifier.size(FAN_ROUND_ICON),
                )
            }
        }
        val commentFace: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    AppIcons.CommentIc,
                    contentDescription = commentDesc,
                    tint = CommunityInk.secondary,
                    modifier = Modifier.size(FAN_ROUND_ICON),
                )
            }
        }
        if (onComment != null) {
            Pressable(
                onClick = onComment,
                modifier = Modifier
                    .size(FAN_ROUND_BUTTON)
                    .clip(CircleShape)
                    .background(CommunityInk.secondary.copy(alpha = .10f)),
            ) { commentFace() }
        } else {
            Box(
                Modifier
                    .size(FAN_ROUND_BUTTON)
                    .clip(CircleShape)
                    .background(CommunityInk.secondary.copy(alpha = .10f)),
            ) { commentFace() }
        }
    }
}
