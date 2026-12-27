package com.netmusiclite.ui.components

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netmusiclite.CrashReportActivity
import com.netmusiclite.data.CrashLogger
import kotlinx.coroutines.delay

@Composable
fun CrashNoticeHost() {
    val ctx = LocalContext.current
    var reportName by remember { mutableStateOf(CrashLogger.pendingReport()?.name) }
    DisposableEffect(Unit) {
        val prefs = ctx.getSharedPreferences("ncm_crash", Context.MODE_PRIVATE)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "pending_report") reportName = CrashLogger.pendingReport()?.name
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val name = reportName
    // 6 秒后自动收起，避免长期压住播放页标题；未查看/未忽略的报告下次启动仍会出现
    var visible by remember(name) { mutableStateOf(true) }
    LaunchedEffect(name) {
        if (name != null) {
            delay(6_000)
            visible = false
        }
    }
    if (name == null || !visible) return
    Box(Modifier.fillMaxWidth().padding(top = 44.dp), contentAlignment = Alignment.TopCenter) {
        Row(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(Color(0xE6232329))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    runCatching { ctx.startActivity(Intent(ctx, CrashReportActivity::class.java)) }
                }
                .padding(start = 11.dp, end = 5.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AppIcons.Info, null, tint = Color(0xFFFFC46B), modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                "上次异常退出 · 点击查看",
                fontSize = 9.5.sp, color = Color.White, fontWeight = FontWeight.Normal,
                maxLines = 1,
            )
            Spacer(Modifier.width(4.dp))
            // 命中区 24dp（图标 10dp）：外层胶囊点击=打开报告，忽略键太小会串。
            Box(
                Modifier
                    .size(24.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { CrashLogger.markReportShown(name) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    AppIcons.Close, "忽略",
                    tint = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.size(10.dp),
                )
            }
        }
    }
}
