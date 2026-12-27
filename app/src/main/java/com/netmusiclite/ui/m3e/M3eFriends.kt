package com.netmusiclite.ui.m3e

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.netmusiclite.ui.theme.authorNameStyle
import com.netmusiclite.data.ChatMessage
import com.netmusiclite.data.Song
import com.netmusiclite.ui.components.CoverImage
import com.netmusiclite.ui.components.InviteCaption
import com.netmusiclite.ui.components.ListenInviteCard
import com.netmusiclite.ui.components.copyOnLongPress
import com.netmusiclite.ui.components.inviteCaption
import com.netmusiclite.ui.components.pressStretch
import com.netmusiclite.ui.components.PressStretchGroup
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.components.songCoverModel

@Composable
fun M3eContactRow(name: String, avatar: String?, subtitle: String?, trailing: String?, onClick: () -> Unit, onProfile: (() -> Unit)? = null) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().pressStretch(),
        colors = ButtonDefaults.filledTonalButtonColors(),
        transformation = LocalItemTransformation.current,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)) {
        if (onProfile != null) IconButton(onProfile, Modifier.size(36.dp).pressStretch()) {
            CoverImage(avatar, 36.dp, shape = CircleShape)
        } else CoverImage(avatar, 36.dp, shape = CircleShape)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(name, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleSmall.merge(authorNameStyle(MaterialTheme.colorScheme.onSurface)),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) Text(subtitle, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!trailing.isNullOrBlank()) Text(trailing, style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary, maxLines = 1)
    }
}

@Composable
fun M3eChatMessage(
    message: ChatMessage,
    avatar: String?,
    linkId: Long,
    onOpenSong: (Song) -> Unit,
    showAvatar: Boolean = true,
    

    onProfile: (() -> Unit)? = null,
    

    invite: com.netmusiclite.data.ChatInvite? = null,
    joinBusy: Boolean = false,
    onJoin: (() -> Unit)? = null,
     
    inviteSubtitle: String = "",
) {
    val song = message.song
    val colors = MaterialTheme.colorScheme
    val sending = message.id == 0L && message.fromMe
    val actionable = song != null || linkId > 0
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp)
            .m3eSinkFromCenter(),
        verticalAlignment = if (showAvatar) Alignment.Top else Alignment.CenterVertically,
        
        //   根因是气泡用了 weight(1f) —— 每条消息都撑满整行，自己发的也不例外，
        //   文字缩在左侧、右侧是一大片卡片底。现在气泡按内容收缩（wrapContentWidth），
        //   自己发的靠右、对方靠左（微信式），空白不再是「卡片本身」。
        horizontalArrangement = if (message.fromMe) Arrangement.End else Arrangement.Start,
    ) {
        if (!message.fromMe) {
            if (showAvatar) {
                val avatarModifier = if (onProfile != null) {
                    Modifier
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onProfile() }
                        .pressStretch()
                } else Modifier
                CoverImage(avatar, 30.dp, avatarModifier, shape = CircleShape)
                Spacer(Modifier.width(5.dp))
            } else {
                Spacer(Modifier.width(35.dp)) // 30dp 头像 + 5dp 间距：组内气泡左边界不变
            }
        } else Spacer(Modifier.width(16.dp))
        val bubbleColor = if (message.fromMe) colors.primaryContainer else colors.surfaceContainer
        val bubbleContent = if (message.fromMe) colors.onPrimaryContainer else colors.onSurface
        val inviteCard = invite?.takeIf { song == null }
        if (inviteCard != null) {
            
            //   改画一张可点邀请卡 + 一行截断短链。点卡片=进房，长按=复制整条原文。
            Column(horizontalAlignment = if (message.fromMe) Alignment.End else Alignment.Start) {
                ListenInviteCard(
                    subtitle = inviteSubtitle,
                    busy = joinBusy,
                    onJoin = { onJoin?.invoke() },
                    onCopyText = message.text,
                )
                InviteCaption(inviteCaption(inviteCard.code), message.text)
            }
        } else if (song == null) {
            
            
            //   （AdaptiveLazyColumn → NativeList），不是普通 LazyColumn —— 所以形变压缩才会
            
            //   transformation 恒为 null，下沉由整行挂 [m3eSinkFromCenter] 做。
            Box(
                Modifier
                    .widthIn(max = 178.dp)
                    .clip(MaterialTheme.shapes.large)
                    .background(bubbleColor)
                    
                    // 合并成同一个 combinedClickable：另起一层 pointerInput 会让长按松手
                    // 时把 onClick 也触发（长按复制却把歌播了）。
                    .copyOnLongPress(message.text) {
                        if (linkId > 0) onOpenSong(Song(linkId, "", "", 0L, "", 0L, 0, null))
                    }
                    .graphicsLayer { alpha = if (sending) 0.6f else 1f }
                    .pressStretch(enabled = linkId > 0)
                    .padding(horizontal = 9.dp, vertical = 5.dp),
            ) {
                Text(
                    message.text.ifEmpty { "[消息]" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = bubbleContent,
                    // 气泡按内容收缩，单行时宽度=文字宽 + 对称内边距 ⇒ 视觉上同样居中
                    textAlign = TextAlign.Center,
                )
            }
        } else Card(onClick = { onOpenSong(song) }, modifier = Modifier
            
            //   气泡宽度跟随内容收缩（wrapContentWidth），不再撑满整行；
            //   保留 178dp 上限 = 屏宽 233dp − 头像 35dp − 右侧留白，长文本仍在框内换行。
            .widthIn(max = 178.dp)
            .graphicsLayer { alpha = if (sending) 0.6f else 1f }
            .pressStretch(enabled = actionable),
            colors = CardDefaults.cardColors(
                containerColor = if (message.fromMe) colors.primaryContainer else colors.surfaceContainer,
                contentColor = if (message.fromMe) colors.onPrimaryContainer else colors.onSurface,
                titleColor = if (message.fromMe) colors.onPrimaryContainer else colors.onSurface),
            contentPadding = PaddingValues(9.dp), transformation = LocalItemTransformation.current) {
            // 本分支只剩歌曲卡（文本消息已走上面的自绘气泡）
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoverImage(songCoverModel(song), 32.dp, shape = MaterialTheme.shapes.medium)
                Spacer(Modifier.width(7.dp))
                Column(Modifier.weight(1f).copyOnLongPress(
                    message.text.ifEmpty { "${song.title} - ${song.artist}" },
                ) { onOpenSong(song) }) {
                    Text(song.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist.ifEmpty { "单曲" }, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(AppIcons.Play, "播放", Modifier.size(16.dp))
            }
        }
        if (message.fromMe) Spacer(Modifier.width(5.dp))
    }
}

@Composable
fun M3eChatComposer(input: TextFieldValue, onInput: (TextFieldValue) -> Unit, menuOpen: Boolean, onMenu: () -> Unit, onSend: () -> Unit, modifier: Modifier = Modifier) {
    
    //   m3e 下按发送时发送键扩大、更多键被挤压形变（经典主题仍是下沉，见 PressStretch）。
    PressStretchGroup {
    Row(modifier.width(176.dp).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHigh)
        .padding(horizontal = 3.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onMenu, Modifier.size(32.dp).pressStretch()) { Icon(if (menuOpen) AppIcons.Close else AppIcons.Plus, "更多", Modifier.size(17.dp)) }
        // NO-NATIVE: Wear Material3 1.5.6 has no text field; Foundation is required for Android IME editing.
        BasicTextField(input, onInput, singleLine = true,
            textStyle = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.weight(1f).padding(horizontal = 4.dp, vertical = 7.dp),
            
            //   删掉框内「说点什么…」，只保留 inner()；同排 IconButton 32dp 撑高 + 纵向 7dp
            //   内边距，删掉占位后高度不变、不会塌陷。
            decorationBox = { inner -> Box { inner() } })
        FilledTonalIconButton(onSend, Modifier.size(32.dp).pressStretch(enabled = input.text.isNotBlank()), enabled = input.text.isNotBlank()) { Icon(AppIcons.Send, "发送", Modifier.size(17.dp)) }
    }
    }
}

@Composable
fun M3eChatComposerArc(
    input: TextFieldValue,
    onInput: (TextFieldValue) -> Unit,
    menuOpen: Boolean,
    onMenu: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    
    PressStretchGroup {
    BoxWithConstraints(modifier) {
        val cx = maxWidth / 2
        val cyc = maxHeight / 2
        val rB = 96.dp
        val stroke = 34.dp
        // 弧带底 + 一圈描边（M3E 卡片风格：容器色 + outline）
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val r = rB.toPx()
            val topLeft = androidx.compose.ui.geometry.Offset(
                (size.width - r * 2f) / 2f, (size.height - r * 2f) / 2f,
            )
            val arcSize = androidx.compose.ui.geometry.Size(r * 2f, r * 2f)
            drawArc(
                color = colors.surfaceContainerHigh,
                startAngle = 64f, sweepAngle = 52f, useCenter = false,
                topLeft = topLeft, size = arcSize,
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    stroke.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round),
            )
            drawArc(
                color = colors.outlineVariant,
                startAngle = 64f, sweepAngle = 52f, useCenter = false,
                topLeft = topLeft, size = arcSize,
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    stroke.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round),
            )
        }
        // 左端：更多 / 关闭
        val radL = Math.toRadians(-52.0)
        IconButton(
            onMenu,
            Modifier.offset {
                androidx.compose.ui.unit.IntOffset(
                    (cx + rB * kotlin.math.sin(radL).toFloat() - 16.dp).roundToPx(),
                    (cyc + rB * kotlin.math.cos(radL).toFloat() - 16.dp).roundToPx(),
                )
            }.size(32.dp).pressStretch(),
        ) { Icon(if (menuOpen) AppIcons.Close else AppIcons.Plus, "更多", Modifier.size(17.dp)) }
        // 右端：发送
        val radR = Math.toRadians(52.0)
        FilledTonalIconButton(
            onSend,
            Modifier.offset {
                androidx.compose.ui.unit.IntOffset(
                    (cx + rB * kotlin.math.sin(radR).toFloat() - 16.dp).roundToPx(),
                    (cyc + rB * kotlin.math.cos(radR).toFloat() - 16.dp).roundToPx(),
                )
            }.size(32.dp).pressStretch(enabled = input.text.isNotBlank()),
            enabled = input.text.isNotBlank(),
        ) { Icon(AppIcons.Send, "发送", Modifier.size(17.dp)) }
        // 中段：输入框（贴底部居中，落在弧带内 —— 与经典主题同一位置）
        BasicTextField(input, onInput, singleLine = true,
            textStyle = MaterialTheme.typography.bodySmall.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 7.dp)
                .width(112.dp)
                .padding(horizontal = 4.dp, vertical = 7.dp),
            
            //   该输入框用 bottom padding + width(112dp) 定位，高度由一行行高撑住，不会塌陷。
            decorationBox = { inner -> Box { inner() } })
    }
    }
}
