package com.netmusiclite.ui.nav
import com.netmusiclite.data.CrashLogger
import com.netmusiclite.ui.components.pressStretch

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder

 
enum class NavMotionKind {
    Pill,
    Circle,
    Directional,

    

    Slide,

    

    SlideV,
    ;

     
    val isSwipe: Boolean get() = this == Slide || this == SlideV

     
    val isVertical: Boolean get() = this == SlideV
}

 
data class NavMotionSpec(
    val kind: NavMotionKind,
    val originX: Float = 0.5f,
    val originY: Float = 0.5f,
) {
    fun normalized(): NavMotionSpec = copy(
        originX = originX.normalizedFraction(),
        originY = originY.normalizedFraction(),
    )
}

object TransitionCoordinator {
    private data class EntryMotionState(
        var spec: NavMotionSpec = NavMotionSpec(NavMotionKind.Directional),
        var gesturePop: Boolean = false,
        var gestureExitMs: Int = 220,
        var instant: Boolean = false,
    )

    private const val MAX_TRACKED_ENTRIES = 64

    

    private val entryStates = object : LinkedHashMap<String, EntryMotionState>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, EntryMotionState>?): Boolean =
            size > MAX_TRACKED_ENTRIES
    }

    private fun stateFor(entry: NavBackStackEntry): EntryMotionState =
        synchronized(entryStates) {
            entryStates.getOrPut(entry.id) { EntryMotionState() }
        }

    

    private const val TAP_FRESH_MS = 1000L
    private var tapX = 0.5f
    private var tapY = 0.5f
    private var tapAtMs = 0L

    private var hostCoordinates: LayoutCoordinates? = null
    private var armedSpec: NavMotionSpec? = null
    private var navController: NavHostController? = null

     
    fun noteTap(x: Float, y: Float) {
        tapX = x.normalizedFraction()
        tapY = y.normalizedFraction()
        tapAtMs = android.os.SystemClock.uptimeMillis()
    }

    

    fun markTapFresh() {
        if (tapAtMs != 0L) tapAtMs = android.os.SystemClock.uptimeMillis()
    }

     
    fun freshTapOrigin(): Pair<Float, Float>? {
        if (tapAtMs == 0L) return null
        if (android.os.SystemClock.uptimeMillis() - tapAtMs > TAP_FRESH_MS) return null
        return tapX to tapY
    }

    fun updateViewport(coordinates: LayoutCoordinates) {
        hostCoordinates = coordinates.takeIf { it.isAttached }
    }

    fun bind(controller: NavHostController) {
        navController = controller
    }

    fun unbind(controller: NavHostController) {
        if (navController === controller) {
            navController = null
            hostCoordinates = null
            armedSpec = null
        }
    }

     
    fun specFromSource(kind: NavMotionKind, source: LayoutCoordinates?): NavMotionSpec {
        if (kind == NavMotionKind.Directional) return NavMotionSpec(NavMotionKind.Directional)
        val host = hostCoordinates
        if (source == null || !source.isAttached || host == null || !host.isAttached ||
            source.size.width <= 0 || source.size.height <= 0 ||
            host.size.width <= 0 || host.size.height <= 0
        ) {
            return NavMotionSpec(NavMotionKind.Directional)
        }

        return runCatching {
            val sourceCenter = source.localToRoot(
                androidx.compose.ui.geometry.Offset(source.size.width / 2f, source.size.height / 2f),
            )
            val hostOrigin = host.localToRoot(androidx.compose.ui.geometry.Offset.Zero)
            NavMotionSpec(
                kind = kind,
                originX = (sourceCenter.x - hostOrigin.x) / host.size.width,
                originY = (sourceCenter.y - hostOrigin.y) / host.size.height,
            ).normalized()
        }.getOrElse { NavMotionSpec(NavMotionKind.Directional) }
    }

     
    fun <T> withSource(kind: NavMotionKind, source: LayoutCoordinates?, action: () -> T): T {
        val previous = armedSpec
        armedSpec = specFromSource(kind, source)
        return try {
            action()
        } finally {
            // Restore an enclosing source scope after this click callback has completed.
            armedSpec = previous
        }
    }

    fun consumeArmedOrDirectional(): NavMotionSpec {
        val spec = armedSpec ?: return NavMotionSpec(NavMotionKind.Directional)
        armedSpec = null
        return spec.normalized()
    }

    fun write(entry: NavBackStackEntry, spec: NavMotionSpec, instant: Boolean = false) {
        val stable = spec.normalized()
        synchronized(entryStates) {
            val s = entryStates.getOrPut(entry.id) { EntryMotionState() }
            s.spec = stable
            s.gesturePop = false
            s.instant = instant
        }
    }

    

    fun currentSpec(): NavMotionSpec? =
        navController?.currentBackStackEntry?.let { read(it) }

    fun read(entry: NavBackStackEntry): NavMotionSpec =
        synchronized(entryStates) {
            entryStates[entry.id]?.spec ?: NavMotionSpec(NavMotionKind.Directional)
        }.normalized()

    fun isGesturePop(entry: NavBackStackEntry): Boolean =
        synchronized(entryStates) { entryStates[entry.id]?.gesturePop == true }

    fun isInstant(entry: NavBackStackEntry): Boolean =
        synchronized(entryStates) { entryStates[entry.id]?.instant == true }

    fun clearGesturePop(entry: NavBackStackEntry) {
        synchronized(entryStates) {
            entryStates[entry.id]?.let {
                it.gesturePop = false
                it.gestureExitMs = 220
            }
        }
    }

     
    fun gesturePopExitMs(entry: NavBackStackEntry): Int =
        synchronized(entryStates) { entryStates[entry.id]?.gestureExitMs ?: 220 }

    fun <T> withGesturePop(exitDurationMs: Int, action: () -> T): T {
        CrashLogger.step("gesture pop ${exitDurationMs}ms")
        val controller = navController
        val outgoing = controller?.currentBackStackEntry
        if (outgoing != null) {
            synchronized(entryStates) {
                val s = entryStates.getOrPut(outgoing.id) { EntryMotionState() }
                s.gesturePop = true
                s.gestureExitMs = exitDurationMs
            }
        }
        return try {
            action()
        } finally {
            if (outgoing != null && controller?.currentBackStackEntry === outgoing) {
                synchronized(entryStates) {
                    entryStates[outgoing.id]?.gesturePop = false
                }
            }
        }
    }
}

fun Modifier.navMotionSource(
    kind: NavMotionKind,
    interactionSource: MutableInteractionSource? = null,
    indication: Indication? = null,
    onNavigate: () -> Unit,
): Modifier = composed {
    val coordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val source = interactionSource ?: remember { MutableInteractionSource() }
    this
        .onGloballyPositioned { coordinates.value = it }
        .pressStretch(interactionSource = source)
        .clickable(interactionSource = source, indication = indication) {
            TransitionCoordinator.withSource(kind, coordinates.value, onNavigate)
        }
}

fun NavHostController.navigateWithMotion(
    route: String,
    spec: NavMotionSpec? = null,
    force: Boolean = false,
    instant: Boolean = false,
    builder: NavOptionsBuilder.() -> Unit = {},
): Boolean {
    if (!NavGuard.acquire("nav → $route", force)) return false
    val requested = (spec ?: TransitionCoordinator.consumeArmedOrDirectional()).normalized()
    val slide = route.startsWith("baike/") || route == Routes.ABOUT ||
        (!com.netmusiclite.data.AppearancePrefs.isM3e && route.startsWith("artist/"))
    val base = if (slide) NavMotionSpec(NavMotionKind.Slide) else requested
    
    //   和控件中心采集；滑动来源不缩放（传送带），无需原点。超窗旧触点已在
    //   freshTapOrigin 内回退 null → 保留 base 自带原点（控件中心 / 屏幕正中）。
    val tap = if (base.kind.isSwipe) null else TransitionCoordinator.freshTapOrigin()
    val stableSpec = if (tap != null) base.copy(originX = tap.first, originY = tap.second) else base
    val navigated = runCatching { navigate(route, builder) }
        .onFailure {
            NavGuard.release()
            CrashLogger.step("nav failed → $route: ${it.javaClass.simpleName}: ${it.message}")
        }
        .isSuccess
    if (!navigated) return false
    currentBackStackEntry?.let { TransitionCoordinator.write(it, stableSpec, instant = instant) }
    CrashLogger.step("nav → $route (${stableSpec.kind.name})")
    return true
}

private fun Float.normalizedFraction(): Float =
    if (isFinite()) coerceIn(0f, 1f) else 0.5f
