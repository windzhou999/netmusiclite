package com.netmusiclite.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.request.ImageRequest
import com.netmusiclite.ui.m3e.listLayoutInfo

 
@Composable
internal fun FadingCover(cover: Any?, state: LazyListState) {
    val context = LocalContext.current
    val request = remember(context, cover) {
        ImageRequest.Builder(context).data(cover).size(480).crossfade(180).build()
    }
    val fade = remember {
        Brush.verticalGradient(0f to Color.Black, .56f to Color.Black, 1f to Color.Transparent)
    }
    Box(
        Modifier.fillMaxWidth().height(196.dp).graphicsLayer {
            val first = listLayoutInfo(state).visibleItemsInfo.firstOrNull()
            val scrolled = when {
                first == null -> 0f
                first.index > 0 -> 1f
                else -> (-first.offset.toFloat() / first.size.coerceAtLeast(1)).coerceIn(0f, 1f)
            }
            alpha = 1f - scrolled
            translationY = -scrolled * size.height * .25f
            compositingStrategy = CompositingStrategy.Offscreen
        }.drawWithContent {
            drawContent()
            drawRect(fade, blendMode = BlendMode.DstIn)
        }.background(Color(0xFF303644))
    ) {
        CoverArtwork(request, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
            listOf(Color(0x99000000), Color(0x17000000))
        )))
    }
}
