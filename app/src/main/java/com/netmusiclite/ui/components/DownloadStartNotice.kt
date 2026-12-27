package com.netmusiclite.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

object DownloadStartNotice {
     
    var payload: Payload? by mutableStateOf(null)
        private set

    internal var tick by mutableIntStateOf(0)
        private set

    data class Payload(val count: Int, val name: String?)

    fun show(count: Int, name: String? = null) {
        if (count <= 0) return
        payload = Payload(count, name?.takeIf { it.isNotBlank() })
        tick++
    }

    internal fun clear(target: Payload) {
        if (payload == target) payload = null
    }
}

 
@Composable
fun DownloadStartNoticeHost() {
    val data = DownloadStartNotice.payload
    // 读一次 tick 建立订阅：同首数重复触发时也能重新计时
    val stamp = DownloadStartNotice.tick
    LaunchedEffect(data, stamp) {
        val target = data ?: return@LaunchedEffect
        delay(2200)
        DownloadStartNotice.clear(target)
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // AnimatedContent 会替退场中的旧内容保留自己的 payload —— 不用在组合期缓存「上一次的值」
        AnimatedContent(
            targetState = data,
            transitionSpec = {
                (fadeIn(tween(150)) + scaleIn(tween(180), initialScale = 0.86f))
                    .togetherWith(fadeOut(tween(160)) + scaleOut(tween(160), targetScale = 0.92f))
            },
            contentAlignment = Alignment.Center,
        ) { item ->
            if (item != null) {
                if (com.netmusiclite.data.AppearancePrefs.isM3e) M3eNoticeCard(item)
                else NoticeCard(item)
            } else {
                Box(Modifier.size(0.dp))
            }
        }
    }
}

@Composable
private fun M3eNoticeCard(data: DownloadStartNotice.Payload) {
    val cs = androidx.wear.compose.material3.MaterialTheme.colorScheme
    val shape = androidx.wear.compose.material3.MaterialTheme.shapes.extraLarge
    Column(
        modifier = Modifier
            .widthIn(min = 136.dp, max = 192.dp)
            .clip(shape)
            .background(cs.surfaceContainerHigh)
            .border(0.8.dp, cs.outlineVariant.copy(alpha = 0.6f), shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(
                Modifier.size(22.dp).clip(CircleShape)
                    .background(cs.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                androidx.wear.compose.material3.Icon(
                    AppIcons.Download, null,
                    tint = cs.onPrimaryContainer,
                    modifier = Modifier.size(13.dp),
                )
            }
            androidx.wear.compose.material3.Text(
                "已开始下载",
                style = androidx.wear.compose.material3.MaterialTheme.typography.bodyMedium,
                color = cs.onSurface,
            )
        }
        androidx.wear.compose.material3.Text(
            buildString {
                append("共 ${data.count} 首")
                if (data.name != null) append(" · ${data.name}")
            },
            style = androidx.wear.compose.material3.MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        androidx.wear.compose.material3.Text(
            "可在下载管理中查看进度",
            style = androidx.wear.compose.material3.MaterialTheme.typography.labelSmall,
            color = cs.outline,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun NoticeCard(data: DownloadStartNotice.Payload) {
    // 与全站胶囊浮层同一套标定：浅色白底深字 / 深色深底白字
    val light = com.netmusiclite.ui.theme.isLightTheme
    Column(
        modifier = Modifier
            .widthIn(min = 132.dp, max = 190.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(if (light) Color(0xF2FFFFFF) else Color(0xE62B2B33))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                Modifier.size(20.dp).clip(CircleShape)
                    .background(com.netmusiclite.ui.theme.Accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    AppIcons.Download, null,
                    tint = com.netmusiclite.ui.theme.Accent,
                    modifier = Modifier.size(12.dp),
                )
            }
            Text(
                "已开始下载",
                fontSize = 12.sp,
                fontWeight = FontWeight.Normal,
                color = if (light) Color(0xFF1A1A1E) else Color.White,
            )
        }
        Text(
            buildString {
                append("共 ${data.count} 首")
                if (data.name != null) append(" · ${data.name}")
            },
            fontSize = 9.sp,
            color = if (light) Color(0xFF6B6B73) else Color(0xFFC9C9D1),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            "可在下载管理中查看进度",
            fontSize = 8.sp,
            color = if (light) Color(0xFF8E8E96) else Color(0xFF9A9AA4),
            textAlign = TextAlign.Center,
        )
    }
}
