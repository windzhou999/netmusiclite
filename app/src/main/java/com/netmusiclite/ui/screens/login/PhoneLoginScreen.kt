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
fun PhoneLoginScreen(onLoggedIn: () -> Unit, onBack: () -> Unit) {
    AppListPage(title = "手机号登录", onBack = onBack, bottomPad = 40) {
        item(key = "notice") {
            StackedCard(modifier = Modifier.fillMaxWidth(), height = 160.dp) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("手机号登录暂不可用", fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text("当前版本未开放此功能", fontSize = 10.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = onBack) { Text("返回") }
                }
            }
        }
    }
}
