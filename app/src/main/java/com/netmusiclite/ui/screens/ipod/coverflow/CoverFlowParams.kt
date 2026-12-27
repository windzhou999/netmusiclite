package com.netmusiclite.ui.screens.ipod.coverflow

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.min

@Immutable
data class CoverFlowParams(
    val size: Float = .5f,
    val offset: Float = .4f,
    val distanceFactor: DistanceFactor = OffsetLinearDistanceFactor(),
    val angle: Float = 55f,
    val shift: Float = .4f,
    val zoom: Float = .8f,
    val mirror: Boolean = true,
)

@Immutable
@Stable
internal class Geometry(
    internal val params: CoverFlowParams = CoverFlowParams(),
    private val size: IntSize = IntSize.Zero,
) {
    @Stable
    private val shortEdge
        get() = min(
            size.width,
            size.height,
        )

    @Stable
    private val containerCenter
        get() = size.width / 2

    @Stable
    private val zoomDelta
        get() = 1 - params.zoom

    @Stable
    internal val coverSize
        get() = shortEdge * params.size

    @Stable
    internal val coverOffset
        get() = (coverSize * params.offset).toInt()

    @Stable
    internal val spacerWidth
        get() = containerCenter - coverOffset / 2

    @Stable
    internal fun isSelected(horizontalPosition: Float): Boolean {
        return distanceToCenter(horizontalPosition).toInt() == 0
    }

    @Stable
    internal fun distanceToCenter(horizontalPosition: Float): Float {
        return horizontalPosition + coverOffset * .5f - containerCenter
    }

    @Stable
    internal fun effectFactor(distanceToCenter: Float): Float {
        return params.distanceFactor.factor(
            distanceToCenter / coverSize,
        )
    }

    @Stable
    internal fun rotation(distanceToCenter: Float): Float {
        return -params.angle * effectFactor(distanceToCenter)
    }

    @Stable
    internal fun scale(distanceToCenter: Float): Float {
        return 1 - zoomDelta * abs(effectFactor(distanceToCenter))
    }

    @Stable
    internal fun translationX(distanceToCenter: Float): Float {
        return coverOffset * params.shift * effectFactor(distanceToCenter)
    }
}

interface DistanceFactor {
    

    fun factor(
        relativeDistance: Float,
    ): Float
}

class OffsetLinearDistanceFactor(
    private val start: Float = 0f,
    private val end: Float = .5f,
) : DistanceFactor {

    init {
        if (start > end) {
            throw IllegalArgumentException("start ($start) must be smaller than end ($end)")
        }
    }

    

    override fun factor(
        relativeDistance: Float,
    ): Float {
        // it's easier to only work with positive values (aka distances that are right of the center).
        val absolute = abs(relativeDistance)
        var factor = if (absolute <= start) {
            0f
        } else if (absolute >= end) {
            1f
        } else { // division by 0 not possible, since we don't enter if start == end
            val intervalStep = absolute - start
            val delta = end - start
            intervalStep / delta
        }

        if (relativeDistance < 0) {
            factor = -factor
        }

        return factor
    }
}

class StaticDistanceFactor(private val factor: Float = 0f) : DistanceFactor {
    

    override fun factor(
        relativeDistance: Float,
    ): Float {
        return if (relativeDistance < 0) {
            -factor
        } else if (relativeDistance > 0) {
            factor
        } else {
            0f
        }
    }
}
