package com.netmusiclite.ui.components

import android.os.SystemClock
import android.view.ViewConfiguration
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.wear.compose.foundation.requestFocusOnHierarchyActive
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import com.netmusiclite.ui.nav.LocalClassicIsPreviewLayer
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.rotary.onPreRotaryScrollEvent
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalContext
import com.netmusiclite.data.RotaryTuning
import com.netmusiclite.ui.m3e.adaptiveDispatchRawDelta
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sign

const val ROTARY_ENABLED = true
 
const val ROTARY_SENSITIVITY = 0.55f

const val HUAWEI_ROTARY_SENSITIVITY = 0.5f

 
fun effectiveRotarySensitivity(): Float =
    if (com.netmusiclite.data.DeviceCompat.isHuaweiWatch) HUAWEI_ROTARY_SENSITIVITY
    else ROTARY_SENSITIVITY
private const val SNAP_DELAY_MS = 140L

 
private const val RATE_TAU_MS = 120f

 
private const val RATE_NEW_GESTURE_MS = 250L

 
private const val RATE_NEW_GESTURE_DT_MS = 500L

 
private const val SERVO_TAU_MS = 120f

 
private const val SETTLE_TAU_MS = 120f

 
private const val VEL_TAU_MS = 60f

private const val SERVO_CAP_DETENTS_PER_SEC = 2.6f

 
private const val SERVO_CAP_MIN = 120f

 
private const val IDLE_AFTER_MS = 110L

private const val GLIDE_MIN_VELOCITY = 450f

 
private const val GLIDE_TAU_MS = 550f

 
private const val STOP_VELOCITY = 12f

 
private val ROTARY_SNAP_SPEC = tween<Float>(durationMillis = 160, easing = FastOutSlowInEasing)

fun Modifier.rotaryDisabled(): Modifier = this
    .onRotaryScrollEvent { true }
    .pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                if (e.type == PointerEventType.Scroll) e.changes.forEach { it.consume() }
            }
        }
    }

object RotaryFallback {
    // 同屏弹层关闭后，恢复下层仍在前台的处理器。
    private val handlers = linkedMapOf<Any, (Float) -> Boolean>()

    fun register(t: Any, h: (Float) -> Boolean) {
        handlers[t] = h
    }

    fun unregister(t: Any) {
        handlers.remove(t)
    }

    fun deliver(deltaPx: Float): Boolean = handlers.values.lastOrNull()?.invoke(deltaPx) ?: false
}

object RotaryScrollActivity {
    private val owner = mutableStateOf<RotaryPipeline?>(null)
    val active: Boolean get() = owner.value != null

    internal fun drives(state: ScrollableState): Boolean = owner.value?.state === state

    internal fun begin(token: RotaryPipeline) { owner.value = token }
    internal fun end(token: RotaryPipeline) {
        if (owner.value === token) owner.value = null
    }
}
internal class RotaryPipeline(
    val state: ScrollableState,
    private val scope: CoroutineScope,
    

    private val dispatch: (Float) -> Float,
    private val onSettled: (suspend () -> Unit)?,
) {
    private enum class Phase { ACTIVE, GLIDE, SETTLE }

    private var target = 0f    
    private var applied = 0f   // 已应用位移 px（虚拟坐标；ACTIVE/SETTLE 收敛到 target）
    private var vApp = 0f      // 当前应用速度 px/s —— 跨阶段共享的连续状态（交接无突跳的根基）
    private var vRate = 0f     // 冠速估计 px/s（事件速率 EMA）
    private var eventMag = 55f // 每格像素当量（EMA，伺服限幅用）
    private var lastEmitMs = 0L
    private var phase = Phase.ACTIVE
    private var job: Job? = null
    private var snapJob: Job? = null

    fun stop() {
        job?.cancel()
        job = null
        snapJob?.cancel()
        snapJob = null
        target = 0f
        applied = 0f
        vApp = 0f
        vRate = 0f
        eventMag = 55f
        lastEmitMs = 0L
        RotaryScrollActivity.end(this)
    }

    fun emit(deltaPx: Float) {
        if (!deltaPx.isFinite() || deltaPx == 0f) return
        RotaryScrollActivity.begin(this)
        val now = SystemClock.uptimeMillis()
        synchronized(this) {
            val dtE = if (lastEmitMs == 0L) Long.MAX_VALUE else now - lastEmitMs
            target += deltaPx
            vRate = if (dtE > RATE_NEW_GESTURE_MS) {
                // 久停后重新起手（含本管道首个事件）：直接取本次速率；dt 封顶避免初速趋 0
                deltaPx / (minOf(dtE, RATE_NEW_GESTURE_DT_MS).toFloat() / 1000f)
            } else {
                val dtc = dtE.coerceAtLeast(1L).toFloat()
                val inst = deltaPx / dtc * 1000f
                vRate + (inst - vRate) * (1f - exp(-dtc / RATE_TAU_MS))
            }
            eventMag += (abs(deltaPx) - eventMag) * 0.3f
            lastEmitMs = now
            phase = Phase.ACTIVE  // 滑行/收尾中接到新事件：立即切回转动（vApp 连续，无跳变）
        }
        snapJob?.cancel()
        snapJob = null
        if (job?.isActive != true) {
            job = scope.launch { runLoop() }
        }
    }

    private suspend fun runLoop() {
        var lastFrameMs = 0L
        while (true) {
            withFrameNanos { }  
            val nowMs = SystemClock.uptimeMillis()
            val dtMs = if (lastFrameMs == 0L) 16f else (nowMs - lastFrameMs).coerceIn(1L, 120L).toFloat()
            lastFrameMs = nowMs

            var step = 0f
            var finished = false
            synchronized(this@RotaryPipeline) {
                if (phase == Phase.ACTIVE && nowMs - lastEmitMs >= IDLE_AFTER_MS) {
                    phase = if (abs(vRate) >= GLIDE_MIN_VELOCITY) Phase.GLIDE else Phase.SETTLE
                }
                when (phase) {
                    Phase.ACTIVE -> {
                        // 冠速前馈 + 位置伺服（差值只负责 1:1，不制造速度台阶）；瞬时项限幅
                        val diff = target - applied
                        val vDes = vRate + diff / (SERVO_TAU_MS / 1000f)
                        val cap = maxOf(eventMag * SERVO_CAP_DETENTS_PER_SEC, SERVO_CAP_MIN)
                        val vLim = if (abs(vDes) > abs(vRate) + cap) {
                            sign(vDes) * (abs(vRate) + cap)
                        } else {
                            vDes
                        }
                        vApp += (vLim - vApp) * (1f - exp(-dtMs / VEL_TAU_MS))
                        step = vApp * dtMs / 1000f
                        applied += step
                    }
                    Phase.SETTLE -> {
                        // 慢转/单格停手：纯伺服把剩余差值走完再停（不滑行）
                        val vDes = (target - applied) / (SETTLE_TAU_MS / 1000f)
                        vApp += (vDes - vApp) * (1f - exp(-dtMs / VEL_TAU_MS))
                        step = vApp * dtMs / 1000f
                        applied += step
                        if (abs(target - applied) < 0.6f && abs(vApp) < STOP_VELOCITY) {
                            applied = target
                            vApp = 0f
                            finished = true
                        }
                    }
                    Phase.GLIDE -> {
                        // 惯性：从当前实际速度指数衰减（起点与停手瞬间连续）
                        vApp *= exp(-dtMs / GLIDE_TAU_MS)
                        step = vApp * dtMs / 1000f
                        applied += step
                        target = applied  
                        if (abs(vApp) < STOP_VELOCITY) {
                            vApp = 0f
                            finished = true
                        }
                    }
                }
            }
            if (abs(step) > 0.01f) {
                val consumed = dispatch(step)
                if (abs(step) > 1f && consumed == 0f) {
                    // 到边：丢弃未兑现位移并封印速度，避免反方向死区与滑行空转
                    synchronized(this@RotaryPipeline) {
                        applied = target
                        vApp = 0f
                        if (phase != Phase.ACTIVE) finished = true
                    }
                }
            }
            if (finished) {
                // 收尾瞬间若恰有新事件进来（emit 见 job 仍活、未重启），续跑一轮消化它
                val pending = synchronized(this@RotaryPipeline) { phase == Phase.ACTIVE }
                if (!pending) break
                finished = false
            }
        }
        snapJob = scope.launch {
            delay(SNAP_DELAY_MS)
            RotaryScrollActivity.end(this@RotaryPipeline)
            onSettled?.invoke()
        }
    }
}

 
private suspend fun snapToNearestCenter(state: LazyListState) {
    val info = com.netmusiclite.ui.m3e.listLayoutInfo(state)
    val mid = (info.viewportStartOffset + info.viewportEndOffset) / 2f
    val target = info.visibleItemsInfo.minByOrNull {
        abs(it.offset + it.size / 2f - mid)
    } ?: return
    val delta = target.offset + target.size / 2f - mid
    if (abs(delta) > 1f) state.animateScrollBy(delta, ROTARY_SNAP_SPEC)
}

 
internal fun wheelScalePx(context: android.content.Context): Float =
    androidx.core.view.ViewConfigurationCompat.getScaledVerticalScrollFactor(
        ViewConfiguration.get(context), context,
    ).takeIf { it.isFinite() && it > 0f } ?: (48f * context.resources.displayMetrics.density)

 
// Lyrics use a plain LazyColumn even on native Wear. It has no Wear scaffold rotary handler.
internal fun Modifier.lyricRotary(state: LazyListState, onInput: () -> Unit): Modifier =
    rotaryPipeline(state, 0.4f, onInput, onSettled = { snapToNearestCenter(state) })

internal fun shouldUseNativeWearRotary(sdkInt: Int, isXiaomi: Boolean): Boolean =
    sdkInt >= 26 && !isXiaomi

internal fun Modifier.observeRotaryInput(onInput: () -> Unit): Modifier = composed {
    val callback = rememberUpdatedState(onInput)
    Modifier
        .onPreRotaryScrollEvent { event ->
            if (event.verticalScrollPixels != 0f) callback.value()
            false
        }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    if (event.type != PointerEventType.Scroll) continue
                    val dy = event.changes.fold(0f) { sum, change -> sum + change.scrollDelta.y }
                    if (dy != 0f) callback.value()
                }
            }
        }
}

internal fun Modifier.nativeWearRotaryScrollable(
    state: ScrollableState,
    hapticFeedback: Boolean = true,
): Modifier = composed {
    if (!ROTARY_ENABLED) return@composed rotaryDisabled()
    val focusRequester = remember { FocusRequester() }
    val behavior = RotaryScrollableDefaults.behavior(
        scrollableState = state,
        hapticFeedbackEnabled = hapticFeedback,
    )
    key(RotaryTuning.listReversed) {
        this
            .requestFocusOnHierarchyActive()
            .rotaryScrollable(
                behavior = behavior,
                focusRequester = focusRequester,
                reverseDirection = RotaryTuning.listReversed,
            )
    }
}

fun Modifier.rotaryList(
    state: LazyListState,
    sensitivity: Float = effectiveRotarySensitivity(),
    snap: Boolean = false,
    onUserInput: (() -> Unit)? = null,
): Modifier {
    // 小米 / API < 26：与改动前完全一致的原自研平滑管道（不挂原生 rotary）。
    if (!com.netmusiclite.data.DeviceCompat.useNativeWearRotary) {
        return rotaryPipeline(
            state = state,
            sensitivity = sensitivity,
            onUserInput = onUserInput,
            onSettled = if (snap) {
                { snapToNearestCenter(state) }
            } else null,
            haptic = true,
        )
    }
    // 非小米 M3E：经典 LazyListState 是空挂，真实列表由 NativeList 内部的原生节点驱动，
    // 外层不能再挂外层原生 rotary（否则 pre 消费会截杀内层事件并驱动空挂 state）。
    if (com.netmusiclite.data.AppearancePrefs.isM3e) return this
    // 非小米经典主题：原生驱动真实 LazyListState，未消费输入由自研管道兜底。
    return this
        .nativeWearRotaryScrollable(state)
        .rotaryActivityFallback(
            state = state,
            sensitivity = sensitivity,
            onUserInput = onUserInput,
            haptic = true,
        )
}

fun Modifier.rotaryScrollableState(
    state: ScrollableState,
    sensitivity: Float = effectiveRotarySensitivity(),
    onUserInput: (() -> Unit)? = null,
    haptic: Boolean = true,
): Modifier {
    if (!com.netmusiclite.data.DeviceCompat.useNativeWearRotary) {
        return rotaryPipeline(
            state = state,
            sensitivity = sensitivity,
            onUserInput = onUserInput,
            onSettled = null,
            haptic = haptic,
        )
    }
    return this
        .nativeWearRotaryScrollable(state)
        .rotaryActivityFallback(state, sensitivity, onUserInput, haptic)
}

fun Modifier.rotaryActivityFallback(
    state: ScrollableState,
    sensitivity: Float = effectiveRotarySensitivity(),
    onUserInput: (() -> Unit)? = null,
    haptic: Boolean = true,
): Modifier = composed {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val wheelPx = remember(context) { wheelScalePx(context) }
    if (LocalClassicIsPreviewLayer.current) return@composed this
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val inputCallback = rememberUpdatedState(onUserInput)
    val pipeline = remember(state, sensitivity) {
        RotaryPipeline(
            state = state,
            scope = scope,
            dispatch = { delta ->
                if (state is LazyListState) {
                    state.adaptiveDispatchRawDelta(delta)
                } else {
                    state.dispatchRawDelta(delta)
                }
            },
            onSettled = null,
        )
    }
    val handle: (Float) -> Boolean = remember(pipeline, lifecycle, haptic) {
        fun(raw: Float): Boolean {
            if (!raw.isFinite() || raw == 0f || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return false
            inputCallback.value?.invoke()
            if (haptic) AppHaptics.crownDetent(raw)
            pipeline.emit(raw * sensitivity * RotaryTuning.scrollFactor)
            return true
        }
    }
    LifecycleResumeEffect(pipeline, handle) {
        RotaryFallback.register(pipeline, handle)
        onPauseOrDispose {
            RotaryFallback.unregister(pipeline)
            pipeline.stop()
        }
    }
    this.pointerInput(pipeline, handle, wheelPx) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Final)
                if (event.type == PointerEventType.Press) pipeline.stop()
                if (event.type != PointerEventType.Scroll || event.changes.any { it.isConsumed }) continue
                val dy = event.changes.fold(0f) { sum, change -> sum + change.scrollDelta.y }
                if (handle(dy * wheelPx)) event.changes.forEach { it.consume() }
            }
        }
    }
}

private fun Modifier.rotaryPipeline(
    state: ScrollableState,
    sensitivity: Float,
    onUserInput: (() -> Unit)?,
    onSettled: (suspend () -> Unit)?,
     
    haptic: Boolean = true,
): Modifier {
    if (!ROTARY_ENABLED) return rotaryDisabled()
    return composed {
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        val wheelPx = remember(context) { wheelScalePx(context) }
        if (LocalClassicIsPreviewLayer.current) return@composed this
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        val inputCallback = rememberUpdatedState(onUserInput)
        val settledCallback = rememberUpdatedState(onSettled)
        val pipeline = remember(state, sensitivity) {
            RotaryPipeline(
                state = state,
                scope = scope,
                dispatch = { delta ->
                    if (state is LazyListState) {
                        state.adaptiveDispatchRawDelta(delta)
                    } else {
                        state.dispatchRawDelta(delta)
                    }
                },
                onSettled = { settledCallback.value?.invoke() },
            )
        }
        val handle: (Float) -> Boolean = remember(pipeline, lifecycle, haptic) {
            fun(raw: Float): Boolean {
                if (!raw.isFinite() || raw == 0f || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return false
                inputCallback.value?.invoke()
                if (haptic) AppHaptics.crownDetent(raw)
                pipeline.emit(raw * sensitivity * RotaryTuning.scrollFactor)
                return true
            }
        }
        LifecycleResumeEffect(pipeline, handle) {
            RotaryFallback.register(pipeline, handle)
            onPauseOrDispose {
                RotaryFallback.unregister(pipeline)
                pipeline.stop()
            }
        }
        this
            .onRotaryScrollEvent { event ->
                // AndroidComposeView 取了 -AXIS_SCROLL。小米列表以搜索页的 Activity 原始轴为准。
                val px = event.verticalScrollPixels
                handle(if (AppHaptics.isXiaomi) -px else px)
            }
            .pointerInput(handle, wheelPx) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Press) pipeline.stop()
                        if (event.type != PointerEventType.Scroll || event.changes.any { it.isConsumed }) continue
                        val dy = event.changes.fold(0f) { sum, change -> sum + change.scrollDelta.y }
                        if (handle(dy * wheelPx)) event.changes.forEach { it.consume() }
                    }
                }
            }
    }
}

enum class RotaryScope { List, Volume }

fun Modifier.rotaryCustom(
    scope: RotaryScope = RotaryScope.List,
    onDelta: (Float) -> Unit,
): Modifier {
    if (!ROTARY_ENABLED) return rotaryDisabled()
    return composed {
        val context = LocalContext.current
        val wheelPx = remember(context) { wheelScalePx(context) }
        if (LocalClassicIsPreviewLayer.current) return@composed this
        val deltaState = rememberUpdatedState(onDelta)
        val signNow = {
            if (scope == RotaryScope.Volume) RotaryTuning.volumeSign else RotaryTuning.scrollFactor
        }
        // 兜底：同 rotaryList —— 焦点链拿不到表冠时由 Activity 转发（不参与 pointerInput key）
        val fbToken = remember { Any() }
        LifecycleResumeEffect(fbToken, scope) {
            RotaryFallback.register(fbToken) { raw ->
                if (raw == 0f) {
                    false
                } else {
                    AppHaptics.crownDetent(raw)
                    
                    deltaState.value(raw * signNow())
                    true
                }
            }
            onPauseOrDispose { RotaryFallback.unregister(fbToken) }
        }
        this
            .onRotaryScrollEvent { e ->
                if (e.verticalScrollPixels != 0f) AppHaptics.crownDetent(e.verticalScrollPixels)
                onDelta(e.verticalScrollPixels * signNow())
                true
            }
            .pointerInput(onDelta) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        if (e.type == PointerEventType.Scroll) {
                            val dy = e.changes.fold(0f) { a, c -> a + c.scrollDelta.y }
                            if (dy != 0f) {
                                e.changes.forEach { it.consume() }
                                val raw = dy * wheelPx
                                AppHaptics.crownDetent(raw)
                                onDelta(raw * signNow())
                            }
                        }
                    }
                }
            }
    }
}
