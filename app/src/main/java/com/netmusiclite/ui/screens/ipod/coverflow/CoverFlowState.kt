package com.netmusiclite.ui.screens.ipod.coverflow

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun rememberCoverFlowState(
    onSelectHandler: (Int) -> Unit = {},
    onItemClick: (Int) -> Unit = {},
    initialIndex: Int = 0,
): CoverFlowState {
    val lazyListState: LazyListState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialIndex.coerceAtLeast(0),
    )
    val coroutineScope: CoroutineScope = rememberCoroutineScope()
    return remember {
        CoverFlowState(
            lazyListState,
            coroutineScope,
            onSelectHandler,
            onItemClick,
        )
    }
}

class CoverFlowState internal constructor(
    internal val lazyListState: LazyListState,
    private val coroutineScope: CoroutineScope,
    private val onSelectHandler: (Int) -> Unit = {},
    internal val onItemClick: (Int) -> Unit = {},
) {
    internal var geometry: Geometry? = null

    

    private val bounceSpec: AnimationSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )

    

    private val fallbackSpec: AnimationSpec<Float> = tween(durationMillis = 260)

    

    var selectedIndex: Int = 0
        internal set(it) {
            field = it
            onSelectHandler(it)
        }

    

    fun scrollDeltaToCenter(listItemIndex: Int): Float {
        val g = geometry ?: return 0f
        val layout = lazyListState.layoutInfo
        val itemCount = layout.totalItemsCount
        if (itemCount <= 2) return 0f
        val coverOffset = g.coverOffset
        val spacerWidth = g.spacerWidth
        val center = layout.viewportSize.width / 2f
        val sumW: (Int) -> Int = { k -> if (k <= 0) 0 else spacerWidth + coverOffset * (k - 1) }
        val first = lazyListState.firstVisibleItemIndex
        val currentScroll = sumW(first) + lazyListState.firstVisibleItemScrollOffset
        val w = if (listItemIndex == 0 || listItemIndex == itemCount - 1) spacerWidth else coverOffset
        return (sumW(listItemIndex) + w / 2f - center) - currentScroll
    }

    

    private var snapJob: Job? = null

    internal fun cancelSnap() {
        snapJob?.cancel()
        snapJob = null
    }

    // 首尾是占位项。表冠按像素滚动时可能没有任何卡片恰好落在中心线上。
    internal fun nearestCoverIndex(): Int? {
        val layout = lazyListState.layoutInfo
        val center = layout.viewportSize.width / 2f
        val cover = layout.visibleItemsInfo.asSequence()
            .filter { it.index in 1 until layout.totalItemsCount - 1 }
            .minByOrNull { abs(it.offset + it.size / 2f - center) }
        return cover?.index?.minus(1)
    }

    fun flingSnap(deltaPx: Float) {
        if (geometry == null || deltaPx == 0f) return
        snapJob?.cancel()
        snapJob = coroutineScope.launch {
            // 若上一次动画在跑，无缝切换为 tween，避免两次弹簧叠加产生的"卡顿"
            if (lazyListState.isScrollInProgress) {
                lazyListState.animateScrollBy(deltaPx, fallbackSpec)
            } else {
                lazyListState.animateScrollBy(deltaPx, bounceSpec)
            }
        }
    }

    

    fun scrollToItem(
        index: Int,
    ) {
        flingSnap(scrollDeltaToCenter(index + 1))
    }

    

    suspend fun jumpToItem(index: Int) {
        // 取消正在跑的吸附动画，避免它把瞬时定位又拉走
        cancelSnap()
        val g = geometry ?: return
        val itemCount = lazyListState.layoutInfo.totalItemsCount
        if (itemCount <= 2) return
        val coverOffset = g.coverOffset
        val spacerWidth = g.spacerWidth
        if (coverOffset <= 0 || spacerWidth <= 0) return

        val target = coverOffset.toLong() * index.coerceAtLeast(0)
        if (target < spacerWidth) {
            // 目标落在首个 spacer 内：直接滚 spacer，让第 0 张（或前几张）居中
            lazyListState.scrollToItem(0, target.toInt())
            return
        }
        val rel = (target - spacerWidth).toInt()
        var listIndex = rel / coverOffset + 1
        val offset = rel - (listIndex - 1) * coverOffset
        // 末尾是 spacer（itemCount - 1），可定位的正常项最多到 itemCount - 2
        listIndex = listIndex.coerceIn(1, itemCount - 2)
        lazyListState.scrollToItem(listIndex, offset.coerceIn(0, coverOffset - 1))
    }
}
