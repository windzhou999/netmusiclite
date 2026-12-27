package com.netmusiclite.ui.components

import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import java.util.WeakHashMap

internal object WindowKeepScreenCoordinator {
    const val DROP_WRIST_KEEP_SCREEN_TAG = "TITLE_KEEP_SCREEN_ON"

    private class WindowHoldState(
        val keepScreenTokens: MutableSet<String> = LinkedHashSet(),
        val dropWristTokens: MutableSet<String> = LinkedHashSet(),
        var originalTitle: CharSequence? = null,
        var titleOverridden: Boolean = false,
    )

    private val states = WeakHashMap<Window, WindowHoldState>()

    fun acquire(window: Window, token: String, dropWristTag: Boolean = false) {
        val state = states.getOrPut(window) { WindowHoldState() }
        val wasKeep = state.keepScreenTokens.isNotEmpty()
        state.keepScreenTokens.add(token)
        if (!wasKeep) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        if (dropWristTag) {
            val wasTagged = state.dropWristTokens.isNotEmpty()
            state.dropWristTokens.add(token)
            if (!wasTagged && !state.titleOverridden) {
                state.originalTitle = window.attributes?.title
                applyWindowTitle(window, DROP_WRIST_KEEP_SCREEN_TAG)
                state.titleOverridden = true
            }
        }
    }

    fun release(window: Window, token: String) {
        val state = states[window] ?: return
        state.keepScreenTokens.remove(token)
        if (state.keepScreenTokens.isEmpty()) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        if (state.dropWristTokens.remove(token) && state.dropWristTokens.isEmpty() && state.titleOverridden) {
            applyWindowTitle(window, state.originalTitle)
            state.originalTitle = null
            state.titleOverridden = false
        }
        if (state.keepScreenTokens.isEmpty() && state.dropWristTokens.isEmpty()) {
            states.remove(window)
        }
    }

    private fun applyWindowTitle(window: Window, title: CharSequence?) {
        val attrs = WindowManager.LayoutParams()
        attrs.copyFrom(window.attributes)
        attrs.title = title
        window.attributes = attrs
    }
}

@Composable
internal fun KeepScreenOnEffect(
    token: String,
    enabled: Boolean,
    dropWristTag: Boolean = false,
) {
    val previewOnly = com.netmusiclite.ui.nav.LocalClassicIsPreviewLayer.current
    val ctx = LocalContext.current
    DisposableEffect(token, enabled, dropWristTag, previewOnly) {
        if (previewOnly || !enabled) return@DisposableEffect onDispose { }
        val win = ctx.findActivity()?.window ?: return@DisposableEffect onDispose { }
        WindowKeepScreenCoordinator.acquire(win, token, dropWristTag = dropWristTag)
        onDispose {
            WindowKeepScreenCoordinator.release(win, token)
        }
    }
}
