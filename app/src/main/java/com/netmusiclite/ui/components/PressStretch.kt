package com.netmusiclite.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

class PressStretchGroupState internal constructor() {
    internal var pressed by mutableStateOf<Any?>(null)
}

private val LocalPressStretchGroup = staticCompositionLocalOf<PressStretchGroupState?> { null }

 
private const val SIBLING_GIVE = 0.30f

private const val M3E_BULGE = 1.10f
private const val M3E_SQUEEZE_X = 0.94f
private const val M3E_SQUEEZE_Y = 1.035f

 
@Composable
fun PressStretchGroup(content: @Composable () -> Unit) {
    val state = remember { PressStretchGroupState() }
    CompositionLocalProvider(LocalPressStretchGroup provides state) { content() }
}

@Composable
fun Modifier.pressStretch(
    enabled: Boolean = true,
    interactionSource: InteractionSource? = null,
    scaleTo: Float = PressMotion.SCALE,
): Modifier {
    if (!enabled || com.netmusiclite.data.AppearancePrefs.lowPerformanceMode) return this
    var observedPress by remember { mutableStateOf(false) }
    val pressed = if (interactionSource != null) {
        val sourcePressed by interactionSource.collectIsPressedAsState()
        sourcePressed
    } else observedPress
    val group = LocalPressStretchGroup.current
    val identity = remember(interactionSource) { interactionSource ?: Any() }
    LaunchedEffect(group, pressed) {
        if (group == null) return@LaunchedEffect
        if (pressed) {
            group.pressed = identity
        } else if (group.pressed === identity) {
            group.pressed = null
        }
    }
    // 同组别的键被按住时，自己也轻微内收（是按下量的 30%），整排一起动
    val siblingPressed = group?.pressed?.let { it !== identity } == true
    val m3e = com.netmusiclite.data.AppearancePrefs.isM3e
    val target = when {
        // m3e：按下者放大（面积扩张），经典：按下者下沉
        pressed -> if (m3e) M3E_BULGE else scaleTo
        siblingPressed -> if (m3e) M3E_SQUEEZE_X else 1f - (1f - scaleTo) * SIBLING_GIVE
        else -> 1f
    }
    val scale by animateFloatAsState(
        targetValue = target,
        animationSpec = if (m3e) {
            androidx.compose.animation.core.spring(
                dampingRatio = if (pressed) 0.55f else 0.46f,
                stiffness = if (pressed) 620f else 520f,
            )
        } else PressMotion.spec(pressed),
        label = "pressStretch",
    )
    val observer = if (interactionSource != null) Modifier else Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            observedPress = true
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                    val touch = event.changes.firstOrNull { it.id == down.id } ?: break
                    val moved = touch.position != touch.previousPosition
                    val outside = touch.position.x < 0f || touch.position.x > size.width ||
                        touch.position.y < 0f || touch.position.y > size.height
                    if (!touch.pressed || outside ||
                        (touch.position - down.position).getDistance() > viewConfiguration.touchSlop ||
                        (moved && touch.isConsumed)) break
                }
            } finally {
                observedPress = false
            }
        }
    }
    return this.then(observer).graphicsLayer {
        if (m3e) {
            // 按下：等比扩张；邻键：横向被挤窄 + 纵向随进度轻微鼓出（形变而非单纯缩小）
            scaleX = scale
            val squeezed = ((1f - scale) / (1f - M3E_SQUEEZE_X)).coerceIn(0f, 1f)
            scaleY = if (scale > 1f) scale else 1f + (M3E_SQUEEZE_Y - 1f) * squeezed
        } else {
            scaleX = PressMotion.stretchX(scale)
            scaleY = PressMotion.stretchY(scale)
        }
    }
}
