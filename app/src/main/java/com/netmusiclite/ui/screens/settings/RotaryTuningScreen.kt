package com.netmusiclite.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netmusiclite.data.RotaryTuning
import com.netmusiclite.ui.components.Pressable
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.TextSecondary
import com.netmusiclite.ui.theme.TextTertiary
import com.netmusiclite.ui.theme.screenBg

@Composable
fun RotaryTuningScreen() {
    val volumeReversed = RotaryTuning.volumeReversed
    val listReversed = RotaryTuning.listReversed

    Box(
        Modifier.fillMaxSize().background(screenBg()),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 28.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                "表冠适配",
                fontSize = 12.sp, lineHeight = 15.sp,
                fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                "方向与灵敏度，点选立即生效",
                fontSize = 8.sp, lineHeight = 11.sp,
                color = TextTertiary, maxLines = 1, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))

            Text("列表灵敏度  ${RotaryTuning.sensitivityPercent}%", color = TextPrimary, fontSize = 11.sp)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                DirectionChip("−", false) { RotaryTuning.adjustSensitivity(-10) }
                DirectionChip("+", false) { RotaryTuning.adjustSensitivity(10) }
            }
            Spacer(Modifier.height(9.dp))
            DirectionGroup(
                title = "音量页",
                hint = "播放页转冠调音量",
                reversed = volumeReversed,
            ) { RotaryTuning.applyVolumeReversed(it) }

            Spacer(Modifier.height(9.dp))

            DirectionGroup(
                title = "列表页",
                hint = "除音量外所有界面",
                reversed = listReversed,
            ) { RotaryTuning.applyListReversed(it) }
        }
    }
}

 
@Composable
private fun DirectionGroup(
    title: String,
    hint: String,
    reversed: Boolean,
    onPick: (Boolean) -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary, maxLines = 1,
            )
            Spacer(Modifier.size(5.dp))
            Text(hint, fontSize = 7.5.sp, color = TextTertiary, maxLines = 1)
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            DirectionChip("正", selected = !reversed) { onPick(false) }
            DirectionChip("反", selected = reversed) { onPick(true) }
        }
    }
}

@Composable
private fun DirectionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(13.dp)
    val borderW = if (selected) 2.dp else 1.dp
    val borderC = if (selected) Accent else TextTertiary.copy(alpha = 0.45f)
    val fill = if (selected) Accent.copy(alpha = 0.22f) else Color.Transparent
    Pressable(onClick = onClick) {
        Box(
            Modifier
                .size(width = 60.dp, height = 38.dp)
                .clip(shape)
                .background(fill)
                .border(borderW, borderC, shape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Normal,
                color = if (selected) Accent else TextSecondary,
                maxLines = 1,
            )
        }
    }
}
