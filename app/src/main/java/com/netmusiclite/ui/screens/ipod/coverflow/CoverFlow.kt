package com.netmusiclite.ui.screens.ipod.coverflow

import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlin.math.abs
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize

@Composable
fun CoverFlow(
     
    modifier: Modifier = Modifier,
     
    state: CoverFlowState = rememberCoverFlowState(),
     
    params: CoverFlowParams = CoverFlowParams(),
    

    initialSize: IntSize = IntSize.Zero,
     
    content: CoverFlowScope.() -> Unit,
) {
    var size by remember { mutableStateOf(initialSize) }

    LazyRow(
        modifier = modifier
            .fillMaxSize()
            
            // 导致外层 Box 的 onRotaryScrollEvent 收不到表冠事件（即表冠翻不动）。
            // 设为不可聚焦后，表冠焦点稳定落在外层 Box，表冠翻动恢复。
            // 触摸滑动走指针事件、与焦点无关，不受此影响。
            .focusable(false)
            .onGloballyPositioned { coordinates ->
                size = coordinates.size
            },
        verticalAlignment = Alignment.CenterVertically,
        state = state.lazyListState,
        flingBehavior = remember(state) { bouncySnapFlingBehavior(state) },
    ) {
        if (size != IntSize.Zero) {
            val geometry = Geometry(
                params,
                size,
            )

            state.geometry = geometry

            val coverFlowScope = CoverFlowScopeImpl(
                geometry = geometry,
                lazyListScope = this,
                coverFlowState = state,
            )

            item {
                Spacer(modifier = Modifier.width(with(LocalDensity.current) { Dp(geometry.spacerWidth / LocalDensity.current.density) }))
            }

            coverFlowScope.apply(content)

            item {
                Spacer(modifier = Modifier.width(with(LocalDensity.current) { Dp(geometry.spacerWidth / LocalDensity.current.density) }))
            }
        }
    }
}

private fun bouncySnapFlingBehavior(state: CoverFlowState): FlingBehavior {
    return object : FlingBehavior {
        override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
            val g = state.geometry ?: return initialVelocity
            val layout = state.lazyListState.layoutInfo
            val itemCount = layout.totalItemsCount
            if (itemCount <= 2) return initialVelocity

            val coverOffset = g.coverOffset
            val spacerWidth = g.spacerWidth
            val center = layout.viewportSize.width / 2f
            val sumW: (Int) -> Int = { k -> if (k <= 0) 0 else spacerWidth + coverOffset * (k - 1) }

            // 当前已滚动的总像素（item0 左缘在 -currentScroll 处）
            val first = state.lazyListState.firstVisibleItemIndex
            val currentScroll = sumW(first) + state.lazyListState.firstVisibleItemScrollOffset

            // 找最靠近视口正中的项
            var nearest = 1
            var best = Float.POSITIVE_INFINITY
            for (i in 1 until itemCount - 1) {
                val w = if (i == 0 || i == itemCount - 1) spacerWidth else coverOffset
                val c = sumW(i) + w / 2f - currentScroll
                val d = abs(c - center)
                if (d < best) {
                    best = d
                    nearest = i
                }
            }

            // 丝滑版：阈值更宽、跨越张数用 sqrt 软化,
            // 弱甩慢回，强甩多页但增速递减,不会突然刷一大串
            val absV = abs(initialVelocity)
            val steps = when {
                absV < 250f -> 0
                else -> {
                    // sqrt 软化,1500 px/s 时约 1 张,3000 -> 2,6000 -> 3 ...
                    val raw = (Math.sqrt(absV / 1500.0)).toInt()
                    raw.coerceIn(0, 6).let { step ->
                        if (step == 0) (if (initialVelocity >= 0f) 1 else -1)
                        else if (initialVelocity < 0f) -step else step
                    }
                }
            }
            val target = (nearest + steps).coerceIn(1, itemCount - 2)

            state.flingSnap(state.scrollDeltaToCenter(target))
            return 0f
        }
    }
}
