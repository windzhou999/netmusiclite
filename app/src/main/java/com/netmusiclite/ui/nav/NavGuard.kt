package com.netmusiclite.ui.nav

import android.os.Build
import android.os.SystemClock
import androidx.navigation.NavHostController
import com.netmusiclite.data.CrashLogger

enum class NavActionSource {
    NONE,
    IN_APP_SWIPE,
    NATIVE_SWIPE,
    SYSTEM_BACK,
    PROGRAMMATIC,
}

object NavDispatcher {
    private const val INTERNAL_POP_ECHO_MS = 800L

    @Volatile
    var activeOwner: NavActionSource = NavActionSource.NONE
        private set

    private var lastActionAt = 0L
    private var lastActionLabel = ""
    private var lastDropLogAt = 0L

    @Volatile
    private var lastInternalPopAt = 0L

    private fun cooldownMs(): Long =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) 480L else 360L

    fun beginGesture(source: NavActionSource) {
        if (activeOwner == NavActionSource.NONE) {
            activeOwner = source
        }
    }

    fun endGesture(source: NavActionSource) {
        if (activeOwner == source) {
            activeOwner = NavActionSource.NONE
        }
    }

    fun noteInternalPop() {
        lastInternalPopAt = SystemClock.elapsedRealtime()
    }

    fun shouldIgnoreSystemBack(): Boolean {
        if (activeOwner == NavActionSource.IN_APP_SWIPE || activeOwner == NavActionSource.NATIVE_SWIPE) {
            return true
        }
        val at = lastInternalPopAt
        return at != 0L && SystemClock.elapsedRealtime() - at <= INTERNAL_POP_ECHO_MS
    }

    fun isRecent(): Boolean {
        val at = lastActionAt
        return at != 0L && SystemClock.uptimeMillis() - at < cooldownMs()
    }

    @Synchronized
    fun acquire(
        label: String,
        source: NavActionSource = NavActionSource.PROGRAMMATIC,
        force: Boolean = false,
    ): Boolean {
        val now = SystemClock.uptimeMillis()
        val previous = lastActionAt
        if (!force && previous != 0L && now - previous < cooldownMs()) {
            if (now - lastDropLogAt > 1_000L) {
                lastDropLogAt = now
                CrashLogger.step("nav throttled ${now - previous}ms → $label (last=$lastActionLabel, owner=$activeOwner)")
            }
            return false
        }
        lastActionAt = now
        lastActionLabel = label
        if (source != NavActionSource.NONE) activeOwner = source
        return true
    }

    @Synchronized
    fun release() {
        lastActionAt = 0L
        lastActionLabel = ""
        activeOwner = NavActionSource.NONE
    }
}

object NavGuard {
    fun isRecent(): Boolean = NavDispatcher.isRecent()

    fun acquire(label: String, force: Boolean = false): Boolean =
        NavDispatcher.acquire(label, NavActionSource.PROGRAMMATIC, force)

    fun release() = NavDispatcher.release()
}

fun NavHostController.popBackStackSafely(): Boolean =
    popSafely("pop ${currentBackStackEntry?.destination?.route}") { popBackStack() }

 
fun NavHostController.popBackStackSafely(route: String, inclusive: Boolean = false): Boolean =
    popSafely("pop → $route") { popBackStack(route, inclusive) }

private inline fun NavHostController.popSafely(label: String, action: () -> Boolean): Boolean {
    if (currentBackStackEntry == null) return false
    if (!NavGuard.acquire(label)) return false
    return runCatching { action() }
        .onFailure {
            NavGuard.release()
            CrashLogger.step("pop failed $label: ${it.javaClass.simpleName}: ${it.message}")
        }
        .getOrDefault(false)
        .also { popped ->
            // 目标不在栈里（例如首页直接进播放列表）时释放窗口，让调用方的兜底导航能走
            if (!popped) NavGuard.release()
        }
}
