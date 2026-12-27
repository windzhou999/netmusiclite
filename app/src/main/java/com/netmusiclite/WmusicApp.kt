package com.netmusiclite

import com.netmusiclite.ui.screens.player.FloatingLyrics
import android.app.Activity
import android.app.Application
import android.content.ComponentCallbacks2
import androidx.profileinstaller.ProfileInstaller
import com.netmusiclite.data.CoverBackdrop
import com.netmusiclite.data.LocalLyricStore
import com.netmusiclite.data.PageCache
import java.util.concurrent.Executors

class WmusicApp : Application() {

    override fun onCreate() {
        super.onCreate()
        
        //   必须是 onCreate 的第一件事 —— 越早装 handler，越能兜住启动期（provision/取色/
        //   profile 安装）阶段的崩溃；记录本身只写文件 + 走 MediaStore，不阻塞 UI。
        com.netmusiclite.data.CrashLogger.init(this)
        
        
        
        //   用）。只数 Activity started/stopped，不碰传感器、不涉权限。
        registerActivityLifecycleCallbacks(ForegroundTracker)
        
        //   这里只登记偏好和 Activity 生命周期，不注册传感器；
        //   必须在 setContent 之前完成，设置页的开关状态才和实际运行状态一致。
        com.netmusiclite.data.GesturePrefs.init(this)
        com.netmusiclite.data.GestureControl.init(this)
        // 本地歌曲内嵌封面提取（MediaMetadataRetriever → filesDir/covers_local 缓存）。
        com.netmusiclite.data.LocalCoverStore.init(this)

        runCatching {
            ProfileInstaller.writeProfile(
                this,
                Executors.newSingleThreadExecutor(),
                object : ProfileInstaller.DiagnosticsCallback {
                    override fun onDiagnosticReceived(code: Int, data: Any?) = Unit
                    override fun onResultReceived(code: Int, data: Any?) = Unit
                },
            )
        }
        com.netmusiclite.data.CrashLogger.step("app.ready")
    }

    

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level < ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) return
        runCatching { coil.Coil.imageLoader(this).memoryCache?.clear() }
        val severe = level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE
        PageCache.trimMemory(aggressive = severe)
        LocalLyricStore.trimMemory()
        
        //   PlayerCoverGlass 的封面取样缓存也放掉。它们占的是 native 像素内存，
        //   Coil 的 memoryCache.clear() 管不到；回前台由 MainActivity.onResume 重新解码。
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN && !isForeground) {
            CoverBackdrop.trimMemory()
            runCatching { com.netmusiclite.data.BackgroundStore.trimMemory() }
            runCatching { com.netmusiclite.ui.components.clearPlayerCoverSample() }
        }
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastTrimLogRt > 60_000L) {
            lastTrimLogRt = now
            com.netmusiclite.data.CrashLogger.step("mem.trim level=$level")
        }
    }

    @Volatile
    private var lastTrimLogRt = 0L

    companion object {
         
        @Volatile
        private var startedActivities = 0

        val isForeground: Boolean
            get() = startedActivities > 0

        private object ForegroundTracker : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                startedActivities++
                if (startedActivities == 1) {
                    FloatingLyrics.hide()
                    CoverBackdrop.onUiVisible()
                }
            }

            override fun onActivityStopped(activity: Activity) {
                startedActivities = (startedActivities - 1).coerceAtLeast(0)
                if (startedActivities == 0) {
                    if (!activity.isChangingConfigurations) FloatingLyrics.showIfNeeded()
                    com.netmusiclite.data.AppCache.requestCheck()
                    CoverBackdrop.trimMemory()
                    com.netmusiclite.ui.components.clearPlayerCoverSample()
                }
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: android.os.Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: android.os.Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        }
    }
}
