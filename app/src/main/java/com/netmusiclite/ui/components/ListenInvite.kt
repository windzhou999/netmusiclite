package com.netmusiclite.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netmusiclite.data.AppearancePrefs
import com.netmusiclite.data.ChatInvite
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.OnAccent
import com.netmusiclite.ui.theme.SurfaceGlass
import com.netmusiclite.ui.theme.TextSecondary

private val roomParamRx = Regex("""roomId=([0-9A-Za-z_\-]{6,})""", RegexOption.IGNORE_CASE)
private val inviterRx = Regex("""inviter(?:Id|Uid)=(\d+)""", RegexOption.IGNORE_CASE)
private val urlRx = Regex("""https?://\S+""")

private val bareRoomRx = Regex(
    """(?:fla?|fl)_[0-9A-Za-z]+_[0-9A-Za-z]+_\d+|[0-9a-fA-F]{16,}_\d{6,}""",
)

fun listenInviteOf(text: String): ChatInvite? {
    if (text.isBlank()) return null
    val s = text.replace("&amp;", "&")
    roomParamRx.find(s)?.let { m ->
        val code = urlRx.find(s)?.value ?: m.value
        return ChatInvite(
            code = code,
            roomId = m.groupValues[1],
            inviterId = inviterRx.find(s)?.groupValues?.get(1)?.toLongOrNull() ?: 0L,
        )
    }
    if (s.contains("一起听") || s.contains("listen", ignoreCase = true)) {
        bareRoomRx.find(s)?.let { m ->
            return ChatInvite(code = m.value, roomId = m.value, inviterId = 0L)
        }
    }
    return null
}

 
fun inviteCaption(code: String): String =
    code.removePrefix("https://").removePrefix("http://")
        .let { if (it.length > 34) it.take(33) + "…" else it }

@Composable
fun ListenInviteCard(
    subtitle: String,
    busy: Boolean,
    onJoin: () -> Unit,
    onCopyText: String,
    modifier: Modifier = Modifier,
) {
    val action = if (busy) "进房中…" else "点我进房"
    val m3e = AppearancePrefs.isM3e
    val bg = if (m3e) {
        val c = androidx.wear.compose.material3.MaterialTheme.colorScheme
        if (busy) c.primaryContainer.copy(alpha = 0.5f) else c.primaryContainer
    } else if (busy) Accent.copy(alpha = 0.45f) else Accent.copy(alpha = 0.85f)
    val fg = if (m3e) {
        androidx.wear.compose.material3.MaterialTheme.colorScheme.onPrimaryContainer
    } else OnAccent
    Row(
        modifier.widthIn(max = 178.dp).clip(RoundedCornerShape(if (m3e) 18.dp else 12.dp))
            .background(bg)
            .copyOnLongPress(onCopyText, onClick = { if (!busy) onJoin() })
            .padding(horizontal = 9.dp, vertical = if (m3e) 7.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.Together, "一起听", Modifier.size(17.dp), tint = fg)
        Spacer(Modifier.width(7.dp))
        Column(Modifier.width(108.dp)) {
            Text(
                "一起听邀请", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = fg,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle, fontSize = 9.sp, color = fg,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            action, fontSize = 9.sp, color = fg, textAlign = TextAlign.End,
            modifier = Modifier.width(34.dp),
        )
    }
}

 
@Composable
fun InviteCaption(caption: String, onCopyText: String, modifier: Modifier = Modifier) {
    Text(
        caption,
        fontSize = 8.sp,
        color = TextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(SurfaceGlass.copy(alpha = 0.35f))
            .combinedClickable(onClick = {}, onLongClick = { CopySheet.show(onCopyText) })
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
