package com.netmusiclite.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netmusiclite.data.AppearancePrefs
import com.netmusiclite.data.DailyDate

@Composable
internal fun DailyCalendar(date: DailyDate, today: DailyDate, enabled: Boolean, onHistory: () -> Unit) {
    val m3e = AppearancePrefs.isM3e
    val month = if (date.year == today.year) "${date.month}月" else "${date.year}年${date.month}月"
    Box(Modifier.fillMaxWidth().height(if (m3e) 116.dp else 144.dp)
        .padding(start = if (m3e) 23.dp else 32.dp, end = if (m3e) 7.dp else 15.dp, bottom = 9.dp)) {
        Column(Modifier.align(Alignment.BottomStart)) {
            Text(month, color = Color.White, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
            Text(date.iso.takeLast(2), color = Color.White, fontSize = 46.sp, lineHeight = 48.sp,
                fontWeight = FontWeight.Bold, letterSpacing = (-1.5).sp)
        }
        Box(Modifier.align(Alignment.BottomEnd).size(44.dp).clip(CircleShape)
            .background(Color(0x80000000)).clickable(enabled = enabled, role = Role.Button, onClick = onHistory),
            contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Replay, "历史日推", Modifier.size(27.dp), tint = Color.White)
        }
    }
}
