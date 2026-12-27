package com.netmusiclite.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import com.netmusiclite.ui.m3e.AdaptiveLazyColumn as LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netmusiclite.ui.theme.Bg
import com.netmusiclite.ui.theme.screenBg
import com.netmusiclite.ui.theme.SurfaceGlass
import com.netmusiclite.ui.theme.TextPrimary

@Composable
fun AppListPage(
    

    title: String? = null,
    onBack: (() -> Unit)? = null,
    progressTotal: Int = -1,
    bottomPad: Int = 86,
     
    horizontalInsetPx: Int = 0,
     
    m3eMode: com.netmusiclite.ui.m3e.M3eListMode = com.netmusiclite.ui.m3e.M3eListMode.WEAR,
    content: LazyListScope.() -> Unit,
) {
    if (com.netmusiclite.data.AppearancePrefs.isM3e) {
        com.netmusiclite.ui.m3e.M3eList(title = title, mode = m3eMode, content = content)
        return
    }
    
    //   （见 rememberRememberedLazyListState 的说明）。
    val listState = rememberRememberedLazyListState()
    val insetDp = with(LocalDensity.current) { horizontalInsetPx.toFloat().toDp() }
    

    val screenWidthDp = screenWidthUiDp().value
    val widthShrink = (screenWidthDp * 0.023f).dp

    val progress by remember(listState, progressTotal) {
        derivedStateOf {

            val total = if (progressTotal > 1) progressTotal else com.netmusiclite.ui.m3e.listLayoutInfo(listState).totalItemsCount
            if (total <= 1) 0.15f
            else {
                val info = com.netmusiclite.ui.m3e.listLayoutInfo(listState)
                val visible = info.visibleItemsInfo
                if (visible.isEmpty()) 0.15f
                else {
                    val center = (info.viewportStartOffset + info.viewportEndOffset) / 2f
                    val idx = visible.firstOrNull { it.offset <= center && it.offset + it.size >= center }?.index
                        ?: visible.first().index
                    val r = idx.toFloat() / (total - 1).coerceAtLeast(1)
                    r.coerceIn(0f, 1f)
                }
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(screenBg())
            .rotaryList(listState),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = insetDp + widthShrink),
        ) {
            item(key = "spacer") { Box(Modifier.fillMaxWidth().height(50.dp)) }
            if (title != null && title.isNotEmpty()) {
                item(key = "heading") {
                    Text(
                        title,
                        fontSize = 18.sp,
                        color = TextPrimary,
                        textAlign = TextAlign.Center,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                    )
                }
            }
            content()
            item(key = "bottom") { Spacer(Modifier.height(bottomPad.dp)) }
        }

        // 返回改为全局左缘滑动（SwipeBackBox），不再渲染左上角按钮

        CircularSideProgress(progress = { progress }, modifier = Modifier.fillMaxSize())
    }
}

 
fun estimateProgress(state: LazyListState, total: Int): Float {
    if (total <= 1) return 0.15f
    val info = com.netmusiclite.ui.m3e.listLayoutInfo(state)
    val visible = info.visibleItemsInfo
    if (visible.isEmpty()) return 0.15f
    val center = (info.viewportStartOffset + info.viewportEndOffset) / 2f
    val idx = visible.firstOrNull { it.offset <= center && it.offset + it.size >= center }?.index
        ?: visible.first().index
    return (idx.toFloat() / (total - 1)).coerceIn(0f, 1f)
}
