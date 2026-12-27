package com.netmusiclite.ui.m3e

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.nav.popBackStackSafely
import kotlin.math.abs

 
fun Modifier.m3eSwipeLeft(onSwipeLeft: (() -> Unit)?): Modifier = composed {
    val action = rememberUpdatedState(onSwipeLeft)
    if (onSwipeLeft == null) this else pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
            var dx = 0f
            var dy = 0f
            var claimed = false
            var cancelled = false
            while (true) {
                // Child sliders and overlays get first refusal; the outer Wear host runs after us.
                val event = awaitPointerEvent(PointerEventPass.Main)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) {
                    if (claimed && !cancelled && dx < -56.dp.toPx()) action.value?.invoke()
                    break
                }
                if (change.isConsumed) { cancelled = true; break }
                val delta = change.positionChange()
                dx += delta.x
                dy += delta.y
                if (!claimed && maxOf(abs(dx), abs(dy)) > viewConfiguration.touchSlop) {
                    if (dx < 0f && abs(dx) > abs(dy) * 1.5f) claimed = true
                    else if (dx > 0f || abs(dy) > abs(dx) * 1.5f) break
                }
                if (claimed) change.consume()
            }
        }
    }
}

fun Modifier.m3eSwipeBackFallback(
    nav: NavHostController,
    swipeState: androidx.wear.compose.foundation.SwipeToDismissBoxState? = null,
): Modifier = composed {
    
    //   Wear SysUI 不为本窗口起滑动关闭，平台预测返回在 API 36 收不到（见文件头）。
    // ColorOS/OPPO 原生可用，保持原路径；其余 Wear OS 才叠加兜底
    if (!com.netmusiclite.data.DeviceCompat.useInAppSwipeBack) return@composed this
    pointerInput(nav, swipeState) {
        awaitEachGesture {
            val downAt = android.os.SystemClock.elapsedRealtime()
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            // 浮层可见时由浮层自己的 OverlayBackHandler 处理，不穿透到导航层
            if (com.netmusiclite.ui.nav.SystemBackRouter.hasOverlay) return@awaitEachGesture
            
            if (down.position.x > size.width * EDGE_ZONE_FRACTION) return@awaitEachGesture
            val entry = nav.currentBackStackEntry

            if (entry == null || entry.destination.route == Routes.HOME) return@awaitEachGesture
            var dx = 0f
            var dy = 0f
            var horizontal = false
            
            var velocity = 0f
            var prevUp = down.uptimeMillis
            var prevX = down.position.x
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                val delta = change.positionChange()
                dx += delta.x
                dy += delta.y
                val dt = (change.uptimeMillis - prevUp).coerceAtLeast(1L)
                val inst = (change.position.x - prevX) * 1000f / dt
                velocity = if (velocity == 0f) inst else velocity * 0.6f + inst * 0.4f
                prevUp = change.uptimeMillis
                prevX = change.position.x
                if (!horizontal) {
                    if (dx > viewConfiguration.touchSlop && abs(dx) > abs(dy) * 1.5f) horizontal = true
                    else if (dx < 0f || abs(dy) > abs(dx) * 1.5f) break
                }
            }
            
            val passedDistance = dx >= size.width * DISMISS_FRACTION
            val fastSwipe = velocity > 900.dp.toPx() && dx > 0f
            if (!horizontal || (!passedDistance && !fastSwipe)) return@awaitEachGesture
            // 浮层可能在拖动途中才出现（例如长按唤出音量页）：决策前再让一次
            if (com.netmusiclite.ui.nav.SystemBackRouter.hasOverlay) return@awaitEachGesture
            // 原生 swipeable 已经把这一页拖走了 ⇒ 松手后它自己会 dismiss + pop，这里放手
            val offset = swipeState?.offset ?: Float.NaN
            val nativeTookOver = !offset.isNaN() && offset > 1f
            // 按下那一页已经被别处 pop 掉（系统返回/点按）时不再重复退
            val stillTop = nav.currentBackStackEntry?.id == entry.id
            val popped = !nativeTookOver && stillTop && nav.popBackStackSafely()
            // 记一笔：万一系统 back 紧接着也派发过来，SystemBackRouter 会把这次回声吞掉
            if (popped) com.netmusiclite.ui.nav.SystemBackRouter.noteInternalPop()
            android.util.Log.i(
                "SwipeDiag",
                "wear-fallback route=${entry.destination.route} dx=${dx.toInt()} " +
                    "pass=${passedDistance} fast=${fastSwipe} v=${velocity.toInt()} " +
                    "holdMs=${android.os.SystemClock.elapsedRealtime() - downAt} " +
                    "offset=$offset nativeTookOver=$nativeTookOver " +
                    "stillTop=$stillTop popped=$popped",
            )
        }
    }
}

 
private const val EDGE_ZONE_FRACTION = 0.2f

 
private const val DISMISS_FRACTION = 0.5f
