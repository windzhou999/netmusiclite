package com.netmusiclite.ui.components

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring

internal object PressMotion {

     
    const val SCALE = 0.916f

    

    val DOWN: FiniteAnimationSpec<Float> =
        spring(dampingRatio = 0.72f, stiffness = 420f)

    

    val UP: FiniteAnimationSpec<Float> =
        spring(dampingRatio = 0.32f, stiffness = 560f)

     
    fun spec(pressed: Boolean): FiniteAnimationSpec<Float> = if (pressed) DOWN else UP

     
    fun stretchX(scale: Float): Float = 1f + (1f - scale) * (4f / 7f)
    fun stretchY(scale: Float): Float = 1f - (1f - scale) * (4f / 7f)

     
    fun targetScale(pressed: Boolean): Float = if (pressed) SCALE else 1f
}
