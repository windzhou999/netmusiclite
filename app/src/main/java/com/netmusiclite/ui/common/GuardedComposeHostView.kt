package com.netmusiclite.ui.common

import android.content.Context
import android.graphics.Canvas
import android.os.Build
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewRootForTest
import com.netmusiclite.data.CrashLogger

class GuardedComposeHostView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    private val refreshOnFocus: Boolean = false,
) : FrameLayout(context, attrs) {

    private var lastGuardLogAt = 0L

    // 小米系统从最近任务恢复时，onResume 可能早于窗口恢复焦点。
    // 仅刷新 DecorView 会复用子层旧的显示列表，等焦点恢复后让 Compose 绘制层重新录制。
    @Suppress("VisibleForTests")
    private val refreshContent = Runnable {
        if (!isAttachedToWindow || !hasWindowFocus() || !isShown) return@Runnable
        val content = getChildAt(0) as? ComposeView ?: return@Runnable
        // Compose 1.8.2 的普通 View.invalidate() 不会让缓存的 graphicsLayer 重新录制。
        // 用 AndroidComposeView 自身的逐层失效入口，仅在窗口重新获得焦点时执行一次。
        (content.getChildAt(0) as? ViewRootForTest)?.invalidateDescendants()
        content.invalidate()
        invalidate()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!refreshOnFocus) return
        removeCallbacks(refreshContent)
        if (hasWindowFocus) postOnAnimation(refreshContent)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(refreshContent)
        super.onDetachedFromWindow()
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        
        if (!isAttachedToWindow || parent == null) return
        try {
            super.onLayout(changed, l, t, r, b)
        } catch (e: IllegalStateException) {
            if (!isLayoutNodeOwnerCrash(e)) throw e
            logGuard("layout", e)
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (!isAttachedToWindow) return
        try {
            super.dispatchDraw(canvas)
        } catch (e: IllegalStateException) {
            if (!isLayoutNodeOwnerCrash(e)) throw e
            logGuard("draw", e)
            recoverAfterGuard()
        } catch (e: NullPointerException) {
            
            //   Compose 1.8.2 在 API 28 把 graphicsLayer 落成真实 ViewLayer 子 View；
            //   HWUI 重建 AndroidComposeView 的 display list 时，ViewLayer 增删会让
            //   ViewGroup.dispatchGetDisplayList 的局部快照里出现 null 子项，读
            //   child.mViewFlags 直接 NPE。只吞这一条框架特征栈，丢一帧后补一次失效重画。
            if (!isDisplayListNullChildCrash(e)) throw e
            logGuard("draw-nullchild", e)
            recoverAfterGuard()
        }
    }

    

    private fun recoverAfterGuard() {
        postInvalidateOnAnimation()
        getChildAt(0)?.invalidate()
    }

     
    private fun isDisplayListNullChildCrash(e: NullPointerException): Boolean {
        val msg = e.message ?: return false
        if (!msg.contains("mViewFlags")) return false
        return e.stackTrace.any {
            it.className == "android.view.ViewGroup" && it.methodName == "dispatchGetDisplayList"
        }
    }

    

    override fun onDescendantInvalidated(child: View, target: View) {
        super.onDescendantInvalidated(child, target)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) invalidate()
    }

    private fun isLayoutNodeOwnerCrash(e: IllegalStateException): Boolean =
        e.message?.contains("LayoutNode should be attached to an owner") == true

    private fun logGuard(phase: String, e: Throwable) {
        val now = SystemClock.uptimeMillis()
        if (now - lastGuardLogAt < 1_000L) return
        lastGuardLogAt = now
        CrashLogger.step("guarded $phase skipped: ${e.message}")
    }
}
