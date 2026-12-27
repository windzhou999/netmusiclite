package com.netmusiclite.ui.components

import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.OnAccent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal val LocalRefreshVisible = staticCompositionLocalOf<MutableState<Boolean>?> { null }

private val refreshPolygon = GenericShape { size, _ ->
    val radius = size.minDimension / 2f
    addPath(RoundedPolygon.star(
        numVerticesPerRadius = 7,
        radius = radius,
        innerRadius = radius * .66f,
        rounding = CornerRounding(radius * .16f),
        centerX = radius,
        centerY = radius,
    ).toPath().asComposePath())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WatchRefreshBox(
    onRefresh: suspend () -> Unit,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val state = rememberPullToRefreshState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var refreshing by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().pullToRefresh(
        isRefreshing = refreshing,
        state = state,
        enabled = enabled,
        threshold = 38.dp,
        onRefresh = {
            if (enabled && !refreshing) {
                refreshing = true
                scope.launch {
                    try {
                        onRefresh()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        Toast.makeText(context, "刷新失败，请稍后重试", Toast.LENGTH_SHORT).show()
                    } finally {
                        refreshing = false
                    }
                }
            }
        },
    )) {
        content()
        if (refreshing || state.distanceFraction > 0f) {
            val visible = LocalRefreshVisible.current
            DisposableEffect(visible) {
                visible?.value = true
                onDispose { visible?.value = false }
            }
            val spin = if (refreshing) {
                rememberInfiniteTransition(label = "刷新").animateFloat(
                    initialValue = 0f, targetValue = 360f,
                    animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing)),
                    label = "多边形旋转",
                )
            } else null
            Box(Modifier.align(Alignment.TopCenter).graphicsLayer {
                val pull = if (refreshing) 1f else state.distanceFraction.coerceIn(0f, 1.2f)
                translationY = 42.dp.toPx() * pull - size.height
                alpha = pull.coerceAtMost(1f)
                rotationZ = pull * 150f + (spin?.value ?: 0f)
            }.semantics { contentDescription = if (refreshing) "正在刷新" else "下拉刷新" }
                .background(Accent, CircleShape).padding(4.dp).size(22.dp)
                .background(OnAccent, refreshPolygon))
        }
    }
}
