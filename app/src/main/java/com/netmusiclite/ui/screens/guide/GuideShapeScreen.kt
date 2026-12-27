package com.netmusiclite.ui.screens.guide

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netmusiclite.data.ScreenShapePrefs
import com.netmusiclite.ui.components.Pressable
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.OnAccent
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.TextSecondary
import com.netmusiclite.ui.theme.TextTertiary
import com.netmusiclite.ui.theme.screenBg

@Composable
fun GuideShapeScreen(
    onNext: () -> Unit,
     
    confirmText: String = "下一步",
    chooseLogin: Boolean = false,
) {
    val mode = ScreenShapePrefs.mode
    // 预选：已选过 → 回显用户的选择；没选过（首次启动）→ 预选系统判定结果。
    // 预选只是 UI 高亮，用户不点它就不落盘（点「下一步」时才落，见下方 onNext）。
    val sysRound = LocalConfiguration.current.isScreenRound
    var selectedRound by rememberSaveable(sysRound) {
        mutableStateOf(
            when (mode) {
                ScreenShapePrefs.MODE_ROUND -> true
                ScreenShapePrefs.MODE_SQUARE -> false
                else -> sysRound
            },
        )
    }

    val context = LocalContext.current
    fun chooseSource() {
        if (!ScreenShapePrefs.confirmInitialShape(selectedRound)) {
            android.widget.Toast.makeText(context, "保存失败，请重试", 0).show()
            return
        }
        onNext()
    }

    fun pick(round: Boolean) {
        selectedRound = round

        if (chooseLogin) return
        ScreenShapePrefs.setMode(
            if (round) ScreenShapePrefs.MODE_ROUND else ScreenShapePrefs.MODE_SQUARE,
        )
    }

    Box(
        Modifier.fillMaxSize().background(screenBg()),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                "选择表盘形状",
                fontSize = 12.sp, lineHeight = 15.sp,
                fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1,
            )
            if (!chooseLogin) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "影响界面边缘与圆角适配",
                    fontSize = 8.5.sp, lineHeight = 11.sp,
                    color = TextTertiary, maxLines = 1, textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(if (chooseLogin) 6.dp else 10.dp))
            
            Row(
                horizontalArrangement = Arrangement.spacedBy(15.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ShapeOption(compact = chooseLogin, round = false, label = "方表", selected = !selectedRound) { pick(false) }
                ShapeOption(compact = chooseLogin, round = true, label = "圆表", selected = selectedRound) { pick(true) }
            }
            Spacer(Modifier.height(if (chooseLogin) 8.dp else 12.dp))
            if (chooseLogin) {
                LoginCapsule("进入登录与本地模式", Accent) { chooseSource() }
            } else Pressable(onClick = {
                // 没点过选项就直接确认 → 把预选值落盘（否则 mode 仍是 AUTO = 未选择，
                // 下次启动会重复弹本页）。已点过时 setMode 幂等，无副作用。
                if (!ScreenShapePrefs.chosen) {
                    ScreenShapePrefs.setMode(
                        if (selectedRound) ScreenShapePrefs.MODE_ROUND
                        else ScreenShapePrefs.MODE_SQUARE,
                    )
                }
                onNext()
            }) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Accent)
                        .padding(horizontal = 32.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(confirmText, fontSize = 12.sp, fontWeight = FontWeight.Normal, color = OnAccent)
                }
            }
        }
    }
}

@Composable
private fun LoginCapsule(label: String, color: Color, onClick: () -> Unit) {
    Pressable(onClick = onClick) {
        Box(
            Modifier.size(width = 140.dp, height = 32.dp).background(color, RoundedCornerShape(50)),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, fontSize = 12.sp, maxLines = 1, color = Color.White)
        }
    }
}

 
@Composable
private fun ShapeOption(
    compact: Boolean,
    round: Boolean,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    // 卡片形状即表盘形状：方形卡用圆角矩形、圆形卡用正圆 —— 用户不必读文字就能对上号
    val shape = if (round) CircleShape else RoundedCornerShape(22.dp)
    
    //   初版未选中也填 SurfaceStrong（浅色主题黑 6%），与选中态的 Accent 14% 填充几乎同色，
    //   两个选项看起来「都选中了」。现在未选中**不填充** + 描边压淡到 45%，
    val borderW = if (selected) 2.dp else 1.dp
    val borderC = if (selected) Accent else TextTertiary.copy(alpha = 0.45f)
    val fill = if (selected) Accent.copy(alpha = 0.22f) else Color.Transparent
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Pressable(onClick = onClick) {
            Box(
                Modifier
                    .size(if (compact) 52.dp else 76.dp)
                    .clip(shape)
                    .background(fill)
                    .border(borderW, borderC, shape),
                contentAlignment = Alignment.Center,
            ) {
                // 矢量绘制（等价 SVG）：三条宽度递减的圆角横线，示意「一屏列表内容」。
                // 圆卡内横线按同一比例也会自然落在圆内（半径 42dp，最宽一条仅 45.8dp）。
                val bars = listOf(0.58f, 1f, 0.78f)
                val barColor = if (selected) Accent else TextTertiary
                if (com.netmusiclite.data.AppearancePrefs.isM3e) {
                    androidx.wear.compose.material3.Icon(
                        imageVector = Icons.Rounded.ViewAgenda,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                        tint = if (selected) androidx.wear.compose.material3.MaterialTheme.colorScheme.primary
                        else androidx.wear.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else Canvas(Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val barH = h * 0.062f
                    val gap = h * 0.115f
                    val maxW = w * 0.545f
                    bars.forEachIndexed { i, f ->
                        val bw = maxW * f
                        val cy = h / 2f + (i - 1) * gap
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset((w - bw) / 2f, cy - barH / 2f),
                            size = Size(bw, barH),
                            cornerRadius = CornerRadius(barH / 2f, barH / 2f),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            label,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Normal,
            color = if (selected) Accent else TextSecondary,
            maxLines = 1,
        )
    }
}
