package com.netmusiclite.ui.m3e

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.pillStar
import androidx.graphics.shapes.toPath

internal data class ScallopShape(
    private val verticesPerRadius: Int = 10,
    private val innerRadiusRatio: Float = 0.8f,
    private val cornerRadius: Dp = 12.dp,
) : Shape {

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        // 尺寸防御：Compose 在首次测量/被折叠到 0 时可能给 0 尺寸，避免生成非法多边形
        val width = size.width.coerceAtLeast(1f)
        val height = size.height.coerceAtLeast(1f)
        val cornerPx = with(density) { cornerRadius.toPx() }
        // 稳态两端（播放 0.8 / 暂停 1.0）走进程级缓存，每次进入播放页零多边形求值
        val cacheable = innerRadiusRatio >= CIRCLE_RATIO || kotlin.math.abs(innerRadiusRatio - 0.8f) < 0.001f
        if (cacheable) {
            val key = ScallopCacheKey(
                widthBits = width.toBits(),
                heightBits = height.toBits(),
                vertices = verticesPerRadius,
                isCircle = innerRadiusRatio >= CIRCLE_RATIO,
                cornerBits = cornerPx.toBits(),
            )
            outlineCache[key]?.let { return it }
            val built = buildOutline(width, height, cornerPx)
            if (outlineCache.size < MAX_CACHE_ENTRIES) {
                outlineCache[key] = built
            }
            return built
        }
        return buildOutline(width, height, cornerPx)
    }

    private fun buildOutline(width: Float, height: Float, cornerPx: Float): Outline {
        // 比例贴到 1.0（形变的「圆」端）：直接给正圆，避免 pillStar 在共圆顶点上的退化求值
        if (innerRadiusRatio >= CIRCLE_RATIO) {
            val circle = android.graphics.Path().apply {
                addOval(
                    0f, 0f, width, height,
                    android.graphics.Path.Direction.CW,
                )
            }
            return Outline.Generic(circle.asComposePath())
        }
        val polygon = RoundedPolygon.pillStar(
            // pillStar 的 width/height 是「半宽/半高」语义：传 size/2 时多边形正好铺满 size
            width = width / 2f,
            height = height / 2f,
            numVerticesPerRadius = verticesPerRadius,
            innerRadiusRatio = innerRadiusRatio,
            rounding = CornerRounding(cornerPx),
            centerX = width / 2f,
            centerY = height / 2f,
        )
        return Outline.Generic(polygon.toPath().asComposePath())
    }

    private data class ScallopCacheKey(
        val widthBits: Int,
        val heightBits: Int,
        val vertices: Int,
        val isCircle: Boolean,
        val cornerBits: Int,
    )

    internal companion object {
         
        const val CIRCLE_RATIO = 0.999f
        private const val MAX_CACHE_ENTRIES = 8
        private val outlineCache = java.util.concurrent.ConcurrentHashMap<ScallopCacheKey, Outline>()

         
        fun prewarmDefault(density: Density) {
            val sizePx = with(density) { 62.dp.toPx() }.coerceAtLeast(1f)
            ScallopShape(innerRadiusRatio = 0.8f).createOutline(
                size = Size(sizePx, sizePx),
                layoutDirection = LayoutDirection.Ltr,
                density = density,
            )
        }
    }
}
