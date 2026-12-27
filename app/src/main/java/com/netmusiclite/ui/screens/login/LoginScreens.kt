package com.netmusiclite.ui.screens.login

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.Text
import com.netmusiclite.ui.components.AppListPage
import com.netmusiclite.ui.components.StackedCard

@Composable
fun LoginQrScreen(
    onLoggedIn: () -> Unit,
    heading: String = "扫码登录",
    onGuestEnter: (() -> Unit)? = null,
    onPhoneLogin: (() -> Unit)? = null,
) {
    AppListPage(title = heading.replace("\n", " "), bottomPad = 40) {
        item(key = "notice") {
            StackedCard(modifier = Modifier.fillMaxWidth(), height = 170.dp) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("暂不支持在线登录", fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "可使用访客模式体验本地播放与设置功能",
                        fontSize = 10.sp, textAlign = TextAlign.Center,
                    )
                    if (onGuestEnter != null) {
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = onGuestEnter) { Text("访客模式进入") }
                    }
                }
            }
        }
    }
}
