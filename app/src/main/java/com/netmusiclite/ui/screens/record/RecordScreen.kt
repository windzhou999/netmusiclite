package com.netmusiclite.ui.screens.record

import com.netmusiclite.ui.components.WatchLoading

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.netmusiclite.data.PageCache
import com.netmusiclite.ui.components.WatchRefreshBox
import com.netmusiclite.data.PlayRecord
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.SessionStore
import com.netmusiclite.ui.components.pressStretch
import com.netmusiclite.ui.components.CenterHint
import com.netmusiclite.ui.components.SongCover
import com.netmusiclite.ui.components.StackedCard
import com.netmusiclite.ui.components.StackedCardList
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.nav.NavMotionKind
import com.netmusiclite.ui.nav.navigateWithMotion
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.AccentSoft
import com.netmusiclite.ui.theme.OnAccent
import com.netmusiclite.ui.theme.SurfaceGlass
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.TextSecondary
import com.netmusiclite.ui.theme.isLightTheme

@Composable
fun RecordScreen(nav: NavHostController) {
    var type by remember { mutableStateOf(1) } // 1 本周 / 0 全部时间
    var records by remember { mutableStateOf<List<PlayRecord>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(type) {
        loading = true
        records = PageCache.userRecord(SessionStore.uid, type)
        loading = false
    }

    val switchTextStyle = androidx.compose.material3.LocalTextStyle.current.copy(
        fontSize = 11.sp, fontWeight = FontWeight.Normal,
    )
    val switchTextHeight = rememberTextMeasurer().measure("全部时间", style = switchTextStyle).size.height
    // Keep the original line height plus 4dp padding on each edge, then increase by 20%.
    val switchHeight = with(LocalDensity.current) { (switchTextHeight.toDp() + 8.dp) * 1.2f }
    WatchRefreshBox(enabled = !loading, onRefresh = {
        val period = type
        PageCache.invalidateRecord()
        val fresh = PageCache.userRecord(SessionStore.uid, period)
        if (period == type) records = fresh
    }) {
        StackedCardList(title = "听歌排行", progressTotal = records.size + 2, horizontalInsetPx = 10) {
            item(key = "switch") {
                if (com.netmusiclite.data.AppearancePrefs.isM3e) {
                    com.netmusiclite.ui.m3e.M3eRecordPeriodSwitch(type, height = switchHeight) { type = it }
                } else {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(1 to "本周", 0 to "全部时间").forEach { (t, label) ->
                        val selected = type == t
                        val light = isLightTheme
                        Box(
                            modifier = Modifier.weight(1f).height(switchHeight).pressStretch()
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (selected) {
                                        if (light) Accent else AccentSoft
                                    } else {
                                        if (light) Color.White else SurfaceGlass
                                    }
                                )
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { type = t },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label,
                                fontSize = 11.sp,
                                color = if (selected) {
                                    if (light) OnAccent else Accent
                                } else TextPrimary,
                                fontWeight = FontWeight.Normal,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                            )
                        }
                    }
                }
                }
            }
            if (loading) {
                item { WatchLoading(Modifier.fillMaxWidth().height(200.dp)) }
            } else if (records.isEmpty()) {
                item { CenterHint("暂无播放记录\n多听几首歌就会出现在这里", Modifier.fillMaxWidth().height(200.dp)) }
            } else {
                itemsIndexed(
                    records,
                    key = { i, r -> "${type}_${r.song.id}_$i" },
                    contentType = { _, _ -> "record" },
                ) { i, r ->
                    StackedCard(onClick = {
                        
                        val list = records.map { it.song }.filter { it.id != 0L }
                        val startAt = list.indexOfFirst { it.id == r.song.id }.coerceAtLeast(0)
                        PlayerEngine.playQueue(list, startAt)
                        nav.navigateWithMotion(Routes.PLAYER)
                    }, navMotionKind = NavMotionKind.Pill) {
                        Text(
                            "${i + 1}",
                            fontSize = if (i < 3) 16.sp else 12.sp,
                            fontWeight = FontWeight.Normal,
                            color = if (i < 3) Accent else TextSecondary,
                            modifier = Modifier.width(26.dp),
                        )
                        SongCover(r.song, 38.dp, shape = RoundedCornerShape(8.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                r.song.title, fontSize = 12.sp, color = TextPrimary,
                                fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    r.song.artist,
                                    fontSize = 9.sp, color = TextSecondary,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "播放 ${r.playCount} 次",
                                    fontSize = 9.sp, color = TextSecondary, maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
