package com.netmusiclite.data

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.util.Log
import androidx.compose.runtime.mutableStateOf

object GestureControl {
    private const val TAG = "GestureControl"

    private var appContext: Context? = null
    private var detector: PinchGestureDetector? = null
    private var resumedActivities = 0

    private val runningState = mutableStateOf(false)
    private val lastGestureState = mutableStateOf("尚未识别到双指捏一捏")

     
    val isRunning: Boolean get() = runningState.value

     
    val lastGesture: String get() = lastGestureState.value

    fun init(context: Context) {
        if (appContext != null) return
        val app = context.applicationContext
        appContext = app
        if (app is Application) app.registerActivityLifecycleCallbacks(lifecycle)
        Log.i(
            TAG,
            "init, enabled=${GesturePrefs.enabled} sensitivity=${GesturePrefs.sensitivity}",
        )
    }

     
    fun setEnabled(context: Context, enabled: Boolean): Boolean {
        if (enabled && !PinchGestureDetector.hasSensors(context)) {
            Log.w(TAG, "accelerometer/gyroscope missing; keep disabled")
            GesturePrefs.setEnabled(false)
            sync()
            return false
        }
        GesturePrefs.setEnabled(enabled)
        sync()
        Log.i(TAG, "enabled=$enabled running=${detector != null}")
        return enabled
    }

     
    fun setSensitivity(level: Int) {
        GesturePrefs.setSensitivity(level)
        if (detector != null) {
            detector?.stop()
            detector = null
            runningState.value = false
            if (GesturePrefs.enabled && resumedActivities > 0) startDetector()
        }
        Log.i(TAG, "sensitivity=${GesturePrefs.sensitivity}")
    }

    private val lifecycle = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityResumed(activity: Activity) {
            resumedActivities++
            sync()
        }

        override fun onActivityPaused(activity: Activity) {
            resumedActivities = (resumedActivities - 1).coerceAtLeast(0)
            if (resumedActivities == 0) sync()
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    private fun sync() {
        val shouldRun = GesturePrefs.enabled && resumedActivities > 0
        if (shouldRun) {
            if (detector == null) startDetector()
        } else {
            detector?.stop()
            detector = null
            runningState.value = false
        }
    }

    private fun startDetector() {
        val ctx = appContext ?: return
        val d = PinchGestureDetector(ctx, GesturePrefs.sensitivity) { onDoublePinch(it) }
        if (d.start()) {
            detector = d
            runningState.value = true
            Log.i(TAG, "detector running (foreground)")
        } else {
            runningState.value = false
            Log.w(TAG, "detector start failed; switch off")
            GesturePrefs.setEnabled(false)
        }
    }

    private fun onDoublePinch(direction: PinchGestureDetector.Direction) {
        val label = when (direction) {
            PinchGestureDetector.Direction.PREVIOUS -> "上一首 · 手心朝上"
            PinchGestureDetector.Direction.NEXT -> "下一首 · 手心朝下"
            PinchGestureDetector.Direction.PAUSE -> "暂停/继续 · 手腕竖起"
        }
        val hasCurrent = PlayerEngine.current != null
        val hasQueue = PlayerEngine.queue.isNotEmpty()
        val hasPlayable = hasCurrent || hasQueue
        lastGestureState.value = if (hasPlayable) label else "$label · 当前无歌曲"
        Log.i(TAG, "gesture=$direction hasCurrent=$hasCurrent hasQueue=$hasQueue")

        if (!hasPlayable) return
        when (direction) {
            PinchGestureDetector.Direction.PREVIOUS -> {
                if (!hasQueue) return
                PlayerEngine.prev()
                Log.i(TAG, "previous")
            }
            PinchGestureDetector.Direction.NEXT -> {
                if (!hasQueue) return
                PlayerEngine.next()
                Log.i(TAG, "next")
            }
            PinchGestureDetector.Direction.PAUSE -> {
                if (!hasCurrent) return
                val wasPlaying = PlayerEngine.isPlaying
                if (wasPlaying) {
                    PlayerEngine.pauseAction(PlaybackCommandSource.GESTURE)
                } else {
                    PlayerEngine.playAction(PlaybackCommandSource.GESTURE)
                }
                Log.i(TAG, if (wasPlaying) "paused" else "playing")
            }
        }
    }
}
