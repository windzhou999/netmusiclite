package com.netmusiclite.ui.screens.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.netmusiclite.ui.components.AppListPage
import com.netmusiclite.ui.components.StackedCard
import com.netmusiclite.ui.screens.guide.loadAssetBitmap
import com.netmusiclite.ui.theme.SurfaceStrong
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.TextSecondary
import com.netmusiclite.ui.theme.TextTertiary

 
@Composable
fun DonateScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val wechat = remember { loadAssetBitmap(ctx, "donate_wechat.png", 640) }
    val alipay = remember { loadAssetBitmap(ctx, "donate_alipay.jpg", 640) }
    AppListPage(title = "捐赠作者") {
        item(key = "wechat") { DonateCode(wechat, "微信收款码待补充") }
        item(key = "alipay") { DonateCode(alipay, "支付宝收款码待补充") }
        item(key = "thanks") {
            Text(
                "感谢你的支持，这是我更新的最大动力",
                fontSize = 9.sp, color = TextTertiary, lineHeight = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            )
        }
    }
}

 
@Composable
private fun DonateCode(bmp: android.graphics.Bitmap?, fallback: String) {
    Box(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (bmp != null) {
            Image(
                bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .width(158.dp)
                    .aspectRatio(bmp.width.toFloat() / bmp.height.toFloat())
                    .clip(RoundedCornerShape(16.dp)),
            )
        } else {
            Box(
                Modifier
                    .size(158.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White),
                contentAlignment = Alignment.Center,
            ) {
                Text(fallback, fontSize = 10.sp, color = Color(0xFF8A8A8E), textAlign = TextAlign.Center)
            }
        }
    }
} 

