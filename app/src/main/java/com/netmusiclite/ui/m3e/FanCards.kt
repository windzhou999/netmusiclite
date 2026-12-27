package com.netmusiclite.ui.m3e

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.*
import coil.compose.AsyncImage
import com.netmusiclite.data.AppearancePrefs
import com.netmusiclite.data.ArtistPost
import com.netmusiclite.data.CommentItem
import com.netmusiclite.ui.components.CoverImage
import com.netmusiclite.ui.components.FanRoundActions
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.components.Pressable
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.BgElevated
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.TextSecondary
import com.netmusiclite.ui.theme.commentAuthorStyle
import com.netmusiclite.ui.theme.messageBodyStyle
import com.netmusiclite.ui.theme.replyText

@Composable
internal fun FanPostCard(post: ArtistPost, time: String, detail: Boolean, onLike: () -> Unit, onComment: () -> Unit) {
    Card(
        onClick = onComment,
        modifier = Modifier.fillMaxWidth(),
        transformation = LocalItemTransformation.current,
        colors = CardDefaults.cardColors(containerColor = homeCardSurface()),
        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 11.dp),
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            FanAuthor(post.avatarUrl, post.author, time)
            if (post.text.isNotBlank()) {
                Text(post.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (detail) Int.MAX_VALUE else 5, overflow = TextOverflow.Ellipsis)
            }
            val images = if (detail) post.images else post.images.take(2)
            images.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    pair.forEach { url ->
                        AsyncImage(url, "帖子配图", Modifier.weight(1f).aspectRatio(if (pair.size == 1) 1.65f else 1f)
                            .clip(MaterialTheme.shapes.medium), contentScale = ContentScale.Crop)
                    }
                }
            }
            
            //   旧版是两颗占满整行的「图标 + 文字」胶囊（赞 / 评论·写评论），文字与计数一并去掉，
            //   改成同侧并排的两个 36dp 圆形（点赞 / 评论），详见 FanRoundActions。
            FanRoundActions(
                liked = post.liked,
                onLike = onLike,
                onComment = onComment,
                modifier = Modifier.fillMaxWidth(),
                commentDesc = if (detail) "写评论" else "评论",
            )
        }
    }
}

private fun countLabel(count: Long) = if (count >= 10000) "${count / 10000}万+" else count.toString()

@Composable
private fun FanLike(liked: Boolean, count: Long, onLike: () -> Unit, modifier: Modifier) {
    Button(onClick = onLike, colors = ButtonDefaults.filledTonalButtonColors(), modifier = modifier.height(36.dp), contentPadding = PaddingValues(horizontal = 4.dp)) {
        Icon(if (liked) AppIcons.HeartFill else AppIcons.Heart, if (liked) "取消赞" else "点赞",
            Modifier.size(15.dp), tint = if (liked) MaterialTheme.colorScheme.primary else LocalContentColor.current)
        Spacer(Modifier.width(4.dp))
        Text(if (count > 0) countLabel(count) else "赞", style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
private fun FanAuthor(avatar: String?, name: String, time: String, hot: Boolean = false) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        CoverImage(avatar, 26.dp, shape = CircleShape)
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(time, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (hot) Text("热评", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
internal fun FanCommentCard(comment: CommentItem, hot: Boolean, onLike: () -> Unit) {
    
    //   经典主题不再走另一套样式，直接用与 m3e 同布局同尺寸的经典色板版本（见 ClassicFanCommentCard）。
    if (!AppearancePrefs.isM3e) {
        ClassicFanCommentCard(comment, hot, onLike)
        return
    }
    var expanded by rememberSaveable(comment.id) { mutableStateOf(false) }
    Card(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth(), transformation = LocalItemTransformation.current,
        colors = CardDefaults.cardColors(containerColor = homeCardSurface()),
        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 10.dp)) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FanAuthor(comment.avatar, comment.user, comment.time, hot)
            val accent = MaterialTheme.colorScheme.primary
            Text(replyText(comment.replyToUser, comment.content, accent, commentAuthorStyle(accent)),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface,
                maxLines = if (expanded) Int.MAX_VALUE else 6, overflow = TextOverflow.Ellipsis)
            FanLike(comment.mine, comment.liked.toLong(), onLike, Modifier.width(72.dp))
        }
    }
}

// ════════════════════════════════════════════════════════════════════════════

//

//  titleSmall 14/16、bodySmall 12/14、bodyMedium 14/16、labelSmall 13/16，字距 0.4sp）：
//   · 卡片 26dp 圆角（Wear M3 shapes.large）、13×10 内距，点卡片展开 / 收起长评论；
//   · 作者行：26dp 头像 + 昵称/时间双行 + 右侧「热评」；
//   · 正文：回复前缀（强调色）+ 正文，最多 6 行；
//   · 点赞键：72dp 宽 × 36dp 高的胶囊实心色调按钮（Icon 15dp + 4dp + 计数 / 赞）。
//  只把颜色换成经典主题的语义色：卡片底 = BgElevated（深色 #16161A ≈ m3e 卡片 #1C1C1C，
//  浅色白卡），正文 = TextPrimary / TextSecondary，强调 = Accent，色调按钮底 =
//  MaterialTheme.colorScheme.secondaryContainer（经典 M3 色板由种子色派生，等价 m3e 的 tonal）。
// ════════════════════════════════════════════════════════════════════════════

@Composable
private fun ClassicFanCommentCard(comment: CommentItem, hot: Boolean, onLike: () -> Unit) {
    var expanded by rememberSaveable(comment.id) { mutableStateOf(false) }
    val accent = Accent
    Pressable(
        onClick = { expanded = !expanded },
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(BgElevated),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ClassicFanAuthor(comment.avatar, comment.user, comment.time, hot)
            androidx.compose.material3.Text(
                replyText(comment.replyToUser, comment.content, accent, commentAuthorStyle(accent)),
                fontSize = 14.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp,
                color = TextPrimary,
                maxLines = if (expanded) Int.MAX_VALUE else 6, overflow = TextOverflow.Ellipsis,
            )
            ClassicFanLike(comment.mine, comment.liked.toLong(), onLike, Modifier.width(72.dp))
        }
    }
}

@Composable
private fun ClassicFanAuthor(avatar: String?, name: String, time: String, hot: Boolean = false) {
    val accent = Accent
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        CoverImage(avatar, 26.dp, shape = CircleShape)
        Column(Modifier.weight(1f)) {
            androidx.compose.material3.Text(
                name, fontSize = 14.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp,
                fontWeight = FontWeight.Medium, color = TextPrimary,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            androidx.compose.material3.Text(
                time, fontSize = 12.sp, lineHeight = 14.sp, letterSpacing = 0.4.sp,
                color = TextSecondary,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (hot) androidx.compose.material3.Text(
            "热评", color = accent, fontSize = 13.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp,
        )
    }
}

@Composable
private fun ClassicFanLike(liked: Boolean, count: Long, onLike: () -> Unit, modifier: Modifier) {
    val tones = androidx.compose.material3.MaterialTheme.colorScheme
    Pressable(
        onClick = onLike,
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(50))
            .background(tones.secondaryContainer),
    ) {
        Row(
            Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.material3.Icon(
                if (liked) AppIcons.HeartFill else AppIcons.Heart,
                contentDescription = if (liked) "取消赞" else "点赞",
                tint = if (liked) tones.primary else tones.onSecondaryContainer,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(4.dp))
            androidx.compose.material3.Text(
                if (count > 0) countLabel(count) else "赞",
                fontSize = 13.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp,
                color = tones.onSecondaryContainer, maxLines = 1,
            )
        }
    }
}
