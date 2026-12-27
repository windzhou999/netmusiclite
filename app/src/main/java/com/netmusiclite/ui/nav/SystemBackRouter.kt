package com.netmusiclite.ui.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState

object SystemBackRouter {
     
    var navBack: (() -> Boolean)? = null

     
    var playerRootExit: (() -> Unit)? = null

     
    var homeExit: (() -> Unit)? = null

    

    private val overlays = mutableListOf<() -> Boolean>()

    

     
    fun noteInternalPop() {
        NavDispatcher.noteInternalPop()
    }

     
    fun registerOverlayBack(handler: () -> Boolean): () -> Unit {
        overlays.add(handler)
        return { overlays.remove(handler) }
    }

     
    val hasOverlay: Boolean get() = overlays.isNotEmpty()

    fun dispatch() {
        // 应用内手势正在接管或刚退过一层：忽略同一次右滑的后到系统 back 回声
        if (NavDispatcher.shouldIgnoreSystemBack()) {
            android.util.Log.i("SwipeDiag", "system back = internal-pop echo, ignored")
            return
        }
        com.netmusiclite.data.CrashLogger.step("system back")
        // 副本遍历：处理器关浮层时若注销了登记，不会动到正在遍历的列表
        overlays.toList().asReversed().forEach { if (it()) return }
        if (navBack?.invoke() == true) return
        homeExit?.invoke()
    }
}

@Composable
fun OverlayBackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    val current = rememberUpdatedState(onBack)
    // Wear's nav host also registers with the dispatcher; a visible overlay must win there too.
    androidx.activity.compose.BackHandler(enabled = enabled) { current.value() }
    DisposableEffect(enabled) {
        val unregister = if (enabled) SystemBackRouter.registerOverlayBack { current.value(); true } else null
        onDispose { unregister?.invoke() }
    }
}
