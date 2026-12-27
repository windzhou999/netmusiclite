package com.netmusiclite

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import com.netmusiclite.data.CrashLogger
import com.netmusiclite.data.DownloadStore
import com.netmusiclite.data.PlaybackService
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.SessionStore
import com.netmusiclite.ui.common.GuardedComposeHostView
import com.netmusiclite.ui.components.CopySheetHost
import com.netmusiclite.ui.components.AppToastHost
import com.netmusiclite.ui.components.CrashNoticeHost
import com.netmusiclite.ui.components.CoverFlowClock
import com.netmusiclite.ui.components.AppHaptics
import com.netmusiclite.ui.nav.AppRoot
import com.netmusiclite.ui.theme.AppTheme
import com.netmusiclite.update.UpdateFlow

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLogger.step("MainActivity.onCreate")
        
        //   prefs 监听三处无条件 startActivity(CrashReportActivity) + finish()，任何后台被杀/
        //   快照/看门狗报告都会让用户一进 App 就看到崩溃页；且崩溃页会话 onResume 缺位，
        //   会被判成「上次异常中断」再产报告 —— 死循环。现在改为首页顶部轻提示胶囊
        //   （[CrashNoticeHost]，点开才进崩溃页，返回即回原页）。
        // 流畅度 R2：Compose 首帧即满屏自绘，系统窗口背景层是多余的根层填充
        window.setBackgroundDrawable(null)
        
        
        //   setVolumeControlStream(AudioAttributes.getVolumeControlStream)）。
        //   本 App 只播媒体，取值与系统默认一致，属显式兜底、不改现有手感。
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        
        //   系统吃掉（应用内跟手动画收不到事件），松手直接给 Activity 派发 back、默认
        
        //   系统 back 接管成应用内语义（子页回退 / 播放页栈底回主页 / 主页退出动画），
        //   分发规则见 SystemBackRouter。注册在 setContent 之前：页面内 Compose BackHandler
        //   （弹窗等）后注册、优先级更高不受影响；无系统 back 派发的机型零影响。
        onBackPressedDispatcher.addCallback(
            this,
            object : androidx.activity.OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    com.netmusiclite.ui.nav.SystemBackRouter.dispatch()
                }
            },
        )
        
        
        //   不授予时服务照常保活，仅媒体通知不显示。
        

        consumeOpenPlayerRequest(intent)
        SessionStore.init(this)
        AppHaptics.init(this)
        // 冷启动优化：这里只做轻量登记（context/偏好读取），ExoPlayer/MediaSession 构建
        // 延迟到 Compose 首帧后由 AppRoot 调 PlayerEngine.warmUp()，落在启动浮层窗口内
        PlayerEngine.init(this)
        DownloadStore.init(this)
        com.netmusiclite.data.DailyCachePrefs.init(this)
        com.netmusiclite.data.BackgroundStore.init(this)
        com.netmusiclite.data.AppearancePrefs.init(this)
        
        //   避免用户卡在「打开 m3e → 闪退 → 重开还是 m3e」的死循环。
        com.netmusiclite.data.BootGuard.fallbackIfM3eCrashed(this)
        com.netmusiclite.data.QualityPrefs.init(this)
        com.netmusiclite.data.HistoryStore.init(this)
        com.netmusiclite.data.GroupSession.init(this)
        com.netmusiclite.data.MsgOrderStore.init(this)
        com.netmusiclite.data.OfflineCache.init(this)
        com.netmusiclite.data.ConsentStore.init(this)
        com.netmusiclite.data.GuideStore.init(this)
        
        //   （startDestination）要读 ScreenShapePrefs.chosen 决定是否先弹形状选择页。
        com.netmusiclite.data.ScreenShapePrefs.init(this)
        
        //   必须在 setContent 之前 init —— Rotary.kt 的 rotaryList/rotaryCustom 在组合期就会读它。
        com.netmusiclite.data.RotaryTuning.init(this)
        
        //   在组合期读它，同样要在 setContent 之前 init。
        com.netmusiclite.data.CrownVolumePrefs.init(this)
        
        com.netmusiclite.data.M3eGlowPrefs.init(this)
        
        //   要读 SurveyStore.done 决定老用户首次启动是否先弹问卷。
        com.netmusiclite.data.SurveyStore.init(this)
        
        com.netmusiclite.data.DailyCacheManager.start(this)
        CrashLogger.step("stores ready")
        com.netmusiclite.data.AppCache.install(this)
        
        //   不再把根内容直接交给 ComponentActivity.setContent，而是自己建 ComposeView
        //   套一层 GuardedComposeHostView。宿主在 detach 后拒绝布局，并在绘制/布局阶段
        //   拦住「LayoutNode should be attached to an owner」这类老 ROM display list
        //   重放异常（丢一帧 + 面包屑），避免转场瞬间直接崩进程。
        val composeView = ComposeView(this).apply {
            setContent {
                AppTheme {
                    // 长按复制的全局面板宿主（Copyable.kt）：叠在导航之上，
                    // 私信页 / 房间内聊天 / 两种主题共用一份，页面不必各自 hoist 复制状态。
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
                        CoverFlowClock {
                            AppRoot()
                        }
                        CopySheetHost()
                        // 上次异常退出提示胶囊（不阻塞进入应用；点开才看日志）
                        CrashNoticeHost()
                        // 全局轻提示（「已添加下一首」等动作回执）：所有页面共用
                        AppToastHost()
                        
                        // 挂在导航之上，歌单/专辑/日推/我喜欢/艺人页共用一份，位置恒在屏幕正中
                        com.netmusiclite.ui.components.DownloadStartNoticeHost()
                    }
                }
            }
        }
        setContentView(
            GuardedComposeHostView(this, refreshOnFocus = AppHaptics.isXiaomi).apply {
                addView(
                    composeView,
                    android.view.ViewGroup.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    ),
                )
            },
        )
        CrashLogger.step("setContent dispatched")
        
        window.decorView.post { ensureImmersiveFullscreen() }

        if (com.netmusiclite.data.MusicGateway.DIAG_ON) {
            Thread {
                runCatching {
                    Thread.sleep(3000)
                    kotlinx.coroutines.runBlocking { com.netmusiclite.data.MusicGateway.diagCommentLike(3355480212L) }
                }
            }.start()
        }
    }

    

    override fun onGenericMotionEvent(event: android.view.MotionEvent): Boolean {
        if (event.action == android.view.MotionEvent.ACTION_SCROLL) {
            val axis = when {
                android.os.Build.VERSION.SDK_INT >= 26 &&
                    event.isFromSource(android.view.InputDevice.SOURCE_ROTARY_ENCODER) ->
                    event.getAxisValue(android.view.MotionEvent.AXIS_SCROLL)
                // 旧表的滚轮固件可上报垂直滚轮轴。未匹配的输入留给系统。
                android.os.Build.VERSION.SDK_INT < 26 ->
                    event.getAxisValue(android.view.MotionEvent.AXIS_VSCROLL)
                else -> 0f
            }
            if (axis != 0f) {
                val sign = if (com.netmusiclite.data.DeviceCompat.isHuaweiWatch) -1f else 1f
                val px = axis * sign *
                    com.netmusiclite.ui.components.wheelScalePx(this)
                if (com.netmusiclite.ui.components.RotaryFallback.deliver(px)) return true
            }
        }
        return super.onGenericMotionEvent(event)
    }

    

    private fun ensureImmersiveFullscreen() {
        val decor = window.decorView
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            val insets = decor.rootWindowInsets ?: return
            if (!insets.isVisible(android.view.WindowInsets.Type.systemBars())) return
            window.insetsController?.let { c ->
                c.hide(android.view.WindowInsets.Type.systemBars())
                c.systemBarsBehavior =
                    android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            val vis = decor.systemUiVisibility
            @Suppress("DEPRECATION")
            val alreadyHidden =
                (vis and android.view.View.SYSTEM_UI_FLAG_FULLSCREEN) != 0 &&
                    (vis and android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION) != 0
            if (alreadyHidden) return
            @Suppress("DEPRECATION")
            decor.systemUiVisibility =
                android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                android.view.View.SYSTEM_UI_FLAG_FULLSCREEN or
                android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        }
    }

    

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) ensureImmersiveFullscreen()
    }

    

    override fun onResume() {
        super.onResume()
        CrashLogger.step("MainActivity.onResume")
        if (AppHaptics.isXiaomi) {
            AppHaptics.init(this)
            window.decorView.requestLayout()
            window.decorView.postInvalidateOnAnimation()
        }
        // 后台被 onTrimMemory 释放过的 466px 背景位图，在回到前台时从磁盘缓存补回。
        com.netmusiclite.data.BackgroundStore.reloadIfNeeded()
        UpdateFlow.onAppResume(this)
        // 华强北表：切后台回来时状态栏可能被系统恢复 → 再收一次（不可见时是 no-op）
        window.decorView.post { ensureImmersiveFullscreen() }
    }

    override fun onPause() {
        CrashLogger.step("MainActivity.onPause")
        super.onPause()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        // singleTask：点通知不再新建 Activity，必须显式接住这次 intent
        setIntent(intent)
        consumeOpenPlayerRequest(intent)
    }

     
    private fun consumeOpenPlayerRequest(intent: android.content.Intent?) {
        if (intent?.getBooleanExtra(PlaybackService.EXTRA_OPEN_PLAYER, false) != true) return
        intent.removeExtra(PlaybackService.EXTRA_OPEN_PLAYER)
        com.netmusiclite.ui.nav.PlayerRouteRequest.request()
    }
}
