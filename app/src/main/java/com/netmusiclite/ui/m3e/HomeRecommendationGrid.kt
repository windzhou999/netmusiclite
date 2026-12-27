package com.netmusiclite.ui.m3e

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.wear.compose.foundation.ScrollInfoProvider
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnItemScrollProgress
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.lazy.ResponsiveTransformationSpec
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.TransformationVariableSpec
import androidx.wear.compose.material3.lazy.TransformedContainerPainterScope
import androidx.wear.compose.material3.lazy.rememberTransformationSpec

 
@Composable
internal fun rememberHomeCapsuleSpec(): TransformationSpec {
    val content = TransformationVariableSpec(1f)
    val background = TransformationVariableSpec(0.78f)
    // 胶囊的下沉幅度在原来的 14% 基础上增加 10%。
    val scale = TransformationVariableSpec(1f - 0.14f * 1.10f)
    // Wear 按卡片远端边缘算进度，过渡区上限为 (视口高度 + 卡片高度) / 2。
    return rememberTransformationSpec(
        ResponsiveTransformationSpec.smallScreen(
            minTransitionAreaHeightFraction = 0.65f,
            maxTransitionAreaHeightFraction = 0.8f,
            scale = scale,
            contentAlpha = content, containerAlpha = background,
        ),
        ResponsiveTransformationSpec.largeScreen(
            minTransitionAreaHeightFraction = 0.65f,
            maxTransitionAreaHeightFraction = 0.8f,
            scale = scale,
            contentAlpha = content, containerAlpha = background,
        ),
    )
}

 
@Composable
internal fun rememberHomeGridTransformation(
    state: LazyStaggeredGridState,
    key: Any,
    spec: TransformationSpec,
): SurfaceTransformation? = if (com.netmusiclite.data.AppearancePrefs.lowPerformanceMode) null else remember(state, key, spec) {
    object : SurfaceTransformation, TransformedContainerPainterScope {
        fun progress(): TransformingLazyColumnItemScrollProgress {
            val layout = state.layoutInfo
            val item = layout.visibleItemsInfo.firstOrNull { it.key == key }
                ?: return TransformingLazyColumnItemScrollProgress.Unspecified
            val height = layout.viewportSize.height.toFloat()
            if (height <= 0f) return TransformingLazyColumnItemScrollProgress.Unspecified
            val top = item.offset.y - layout.viewportStartOffset
            return TransformingLazyColumnItemScrollProgress(top / height, (top + item.size.height) / height)
        }

        override val DrawScope.scrollProgress: TransformingLazyColumnItemScrollProgress
            get() = progress()
        override val DrawScope.itemHeight: Float
            get() = size.height

        override fun createContainerPainter(painter: Painter, shape: Shape, border: BorderStroke?): Painter =
            with(spec) { createTransformedContainerPainter(painter, shape, border) }

        override fun GraphicsLayerScope.applyContainerTransformation() {
            with(spec) { applyContainerTransformation(progress()) }
            
            //   Wear 默认变换把缩小的卡片上移 (1-scale)×高/2，卡片离开过渡带时会在下一张卡上方
            //   留下 (1-scale)×高 的空隙（8dp 间距之外多出来的最大约 40dp）。这里把上移量收回一半，
            //   缝隙同步减半，缩放/透明度/内容变换仍完全走库的默认 spec。
            
            //   再收回剩余缝隙的一半 —— 上移补回 0.375（净上移 0.125×高），缝隙 = 原默认的 25%。
            val s = scaleY
            if (s < 1f) translationY += (1f - s) * size.height * .375f
        }

        override fun GraphicsLayerScope.applyContentTransformation() {
            with(spec) { applyContentTransformation(progress()) }
        }
    }
}

 
@Composable
internal fun rememberHomeGridScrollInfo(state: LazyStaggeredGridState): ScrollInfoProvider = remember(state) {
    object : ScrollInfoProvider {
        override val isScrollAwayValid: Boolean get() = true
        override val isScrollable: Boolean get() = state.canScrollForward || state.canScrollBackward
        
        //   自定义表冠管道是逐帧 dispatchRawDelta，不经过 scroll 会话 ⇒
        //   state.isScrollInProgress 恒 false，ScreenScaffold 会误判 Idle 而隐藏进度条。
        //   RotaryScrollActivity 在「有输入 → 停稳收尾」期间为真，这里并进显示口径；
        //   滚动本身仍由真实 gridState 提供（Material 弧形进度条读的就是真实进度）。
        override val isScrollInProgress: Boolean
            get() = state.isScrollInProgress || com.netmusiclite.ui.components.RotaryScrollActivity.active
        override val anchorItemOffset: Float
            get() = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "search_play" }
                ?.let { (-it.offset.y).coerceAtLeast(0).toFloat() } ?: Float.NaN
        override val lastItemOffset: Float
            get() {
                val layout = state.layoutInfo
                val last = layout.visibleItemsInfo.firstOrNull { it.index == layout.totalItemsCount - 1 }
                    ?: return 0f
                return (layout.viewportEndOffset - last.offset.y - last.size.height).coerceAtLeast(0).toFloat()
            }
    }
}
