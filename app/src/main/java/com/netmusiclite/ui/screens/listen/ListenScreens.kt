package com.netmusiclite.ui.screens.listen

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.wear.compose.material3.Text
import com.netmusiclite.ui.components.AppListPage
import com.netmusiclite.ui.components.StackedCard

@Composable
fun ListenTogetherScreen(nav: NavHostController) {
    AppListPage(title = "一起听", bottomPad = 40) {
        item(key = "notice") { ListenProtocolNoticeCard() }
    }
}

@Composable
fun ListenRoomScreen(nav: NavHostController) {
    AppListPage(title = "房间", bottomPad = 40) {
        item(key = "notice") { ListenProtocolNoticeCard() }
    }
}

@Composable
private fun ListenProtocolNoticeCard() {
    StackedCard(modifier = Modifier.fillMaxWidth(), height = 160.dp) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("一起听暂不可用", fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text("当前版本未开放此功能", fontSize = 10.sp, textAlign = TextAlign.Center)
        }
    }
}
