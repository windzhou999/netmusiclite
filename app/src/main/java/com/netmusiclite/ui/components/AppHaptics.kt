package com.netmusiclite.ui.components

import android.content.Context
import cc.star0.wear.lib.cnwearoverlay.runtime.CnWearOverlay
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlin.math.abs

object AppHaptics {

    // ------------------------------------------------------------------ 手感参数

     
    private const val CROWN_STRENGTH_SLOW = 2

     
    private const val CROWN_STRENGTH_FAST = 0

     
    private const val CROWN_FAST_MS = 90L

     
    private const val CROWN_FUSE_MS = 18L

     
    private const val CROWN_EFFECT_TYPE = 302

    

    private const val HW_CROWN_SLOW = "watchhaptic.crown.strength3"
    private const val HW_CROWN_FAST = "watchhaptic.crown.strength1"

    // ------------------------------------------------------------------ 常量与反射句柄

    private const val SERVICE_LINEARMOTOR = "linearmotor"
    private const val CLS_LINEARMOTOR = "android.os.linearmotorvibrator.LinearmotorVibrator"
    private const val CLS_WAVEFORM_EFFECT = "android.os.linearmotorvibrator.WaveformEffect"
    private const val CLS_WAVEFORM_BUILDER = "android.os.linearmotorvibrator.WaveformEffect\$Builder"
    private const val CLS_HW_VIBRATOR = "com.huawei.android.os.VibratorEx"

     
    private var vibrator: Vibrator? = null
    private var cachedTickEffect: VibrationEffect? = null

     
    private var lmService: Any? = null
    private var lmVibrate: java.lang.reflect.Method? = null
    private var ebCtor: java.lang.reflect.Constructor<*>? = null
    private var ebSetType: java.lang.reflect.Method? = null
    private var ebSetStrength: java.lang.reflect.Method? = null
    private var ebSetLoop: java.lang.reflect.Method? = null
    private var ebBuild: java.lang.reflect.Method? = null

     
    private var hwService: Any? = null
    private var hwSet: java.lang.reflect.Method? = null
    private val hwSupported = HashSet<String>()

     
    private var appCtx: Context? = null

     
    private var detentPx = 64f
    private var accum = 0f
    private var lastFireMs = 0L
    private var lastDetentMs = 0L

    private var inited = false

    // ------------------------------------------------------------------ 初始化

    val isXiaomi by lazy {
        runCatching { CnWearOverlay.isXiaomi() }.getOrDefault(false) ||
            Build.MANUFACTURER.equals("xiaomi", true) || Build.BRAND.equals("xiaomi", true)
    }
    private var crownView: java.lang.ref.WeakReference<android.view.View>? = null

    fun init(ctx: Context) {
        if (ctx is android.app.Activity) {
            crownView = java.lang.ref.WeakReference(ctx.window.decorView)
        }
        if (inited) return
        inited = true
        appCtx = ctx.applicationContext

        vibrator = if (Build.VERSION.SDK_INT >= 31) {
            (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

        runCatching { wheelScalePx(ctx) }
            .getOrDefault(0f)
            .let { if (it > 1f) detentPx = it }

        initLinearMotor(ctx)
        initHuaweiVibrator()
    }

    

    private fun initLinearMotor(ctx: Context) {
        runCatching {
            val svc = ctx.getSystemService(SERVICE_LINEARMOTOR) ?: return@runCatching

            // 服务实例的真实类（优先按 ROM 声明名取，取不到就用运行时类）
            val cls = runCatching { Class.forName(CLS_LINEARMOTOR) }.getOrNull()
                ?.takeIf { it.isInstance(svc) } ?: svc.javaClass

            // 有马达才继续；方法缺失时按「有」处理
            val has = runCatching {
                cls.getMethod("hasLinearMotorVibrator").invoke(svc) as? Boolean
            }.getOrNull()
            if (has == false) return@runCatching

            val effectCls = Class.forName(CLS_WAVEFORM_EFFECT)
            val builderCls = Class.forName(CLS_WAVEFORM_BUILDER)

            val vib = cls.getMethod("vibrate", effectCls)
            val ctor = builderCls.getConstructor()
            val setType = builderCls.getMethod("setEffectType", Integer.TYPE)
            val build = builderCls.getMethod("build")

            ebSetStrength = runCatching {
                builderCls.getMethod("setEffectStrength", Integer.TYPE)
            }.getOrNull()
            ebSetLoop = runCatching {
                builderCls.getMethod("setEffectLoop", java.lang.Boolean.TYPE)
            }.getOrNull()

            lmService = svc
            lmVibrate = vib
            ebCtor = ctor
            ebSetType = setType
            ebBuild = build
        }
    }

    

    private fun initHuaweiVibrator() {
        runCatching {
            val cls = Class.forName(CLS_HW_VIBRATOR)
            val svc = cls.newInstance()
            val isSupport = cls.getMethod("isSupportHwVibrator", String::class.java)
            val set = cls.getMethod("setHwVibrator", String::class.java)
            for (name in listOf(HW_CROWN_SLOW, HW_CROWN_FAST)) {
                val ok = runCatching { isSupport.invoke(svc, name) as? Boolean }.getOrNull()
                if (ok == true) hwSupported += name
            }
            if (hwSupported.isEmpty()) return@runCatching
            hwService = svc
            hwSet = set
        }
    }

    // ------------------------------------------------------------------ 表冠刻度

    

    fun crownDetent(deltaPx: Float) {
        if (deltaPx == 0f || !deltaPx.isFinite()) return

        accum += deltaPx
        val steps = (accum / detentPx).toInt()   // 截断，未满一格不震
        if (steps == 0) return

        val now = android.os.SystemClock.uptimeMillis()
        
        //   反编译 com.huawei.music.wear 取证 ——
        //   · HwVibrateUtil 常量：HWVIBRATE_CROWN_STRENGTH1=10 / 2=11 / 3=12，
        //     对应 "watchhaptic.crown.strength1/2/3"；
        //   · HwRecyclerView.a(Z) → HwVibrateUtil.vibratorEx(this, z ? 12 : 10, 0)
        //     = 正常滚动用 **strength3（强）**、到列表尽头才用 strength1（轻）；
        //   · HwGenericEventDetector.<init>：stepValue 默认 0，SDK≥26 回退用
        //     ViewConfiguration.getScaledVerticalScrollFactor()（= 本文件 detentPx 同一当量）；
        //     sensitivityMode 默认 1 → sensitivity 1.0。
        
        //   本项目的「快转降 LIGHT + 18ms 保险丝」是 OPPO 手感调出来的，照搬到非 OPPO 上
        
        //   不用保险丝、不用快转降级，逐格一记 strength3。
        //   ⚠ OPPO 线性马达那条（isColorOsWatch=true）一个字不动。
        val alignHwMusic = !isXiaomi && !com.netmusiclite.data.DeviceCompat.isColorOsWatch
        // 限频期间的整格也已消费，不能积到下一次轻拨时补震。
        accum -= steps * detentPx
        if (!alignHwMusic && now - lastFireMs < CROWN_FUSE_MS) return
        if (abs(accum) > detentPx * 4f) accum = 0f   // 异常抖动兜底

        val fast = !alignHwMusic && now - lastDetentMs < CROWN_FAST_MS
        lastFireMs = now
        lastDetentMs = now
        fire(if (fast) CROWN_STRENGTH_FAST else CROWN_STRENGTH_SLOW)
    }

    // ------------------------------------------------------------------ 触发

    

    fun cardReveal() {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastFireMs < CROWN_FUSE_MS) return
        lastFireMs = now
        lastDetentMs = now
        fire(CROWN_STRENGTH_SLOW)
    }

    private fun fire(strength: Int) {
        if (isXiaomi) {
            if (!hwHapticFeedbackEnabled()) return
            val view = crownView?.get()
            val handled = view != null && view.isAttachedToWindow && runCatching {
                val effect = if (strength == CROWN_STRENGTH_FAST) CnWearOverlay.getScrollTick()
                    else CnWearOverlay.getScrollItemFocus()
                CnWearOverlay.performRotaryHapticFeedback(view, effect)
            }.getOrDefault(false)
            if (!handled) fireSystem()
            return
        }
        if (fireOverlay(strength)) return
        if (fireLinearMotor(strength)) return
        if (fireHuawei(strength)) return
        fireSystem()
    }

     
    private fun fireOverlay(strength: Int): Boolean {
        if (!hwHapticFeedbackEnabled()) return false
        val view = crownView?.get() ?: return false
        if (!view.isAttachedToWindow) return false
        return runCatching {
            val effect = if (strength == CROWN_STRENGTH_FAST) CnWearOverlay.getScrollTick()
                else CnWearOverlay.getScrollItemFocus()
            CnWearOverlay.performRotaryHapticFeedback(view, effect)
        }.getOrDefault(false)
    }

    

    private fun fireHuawei(strength: Int): Boolean {
        val svc = hwService ?: return false
        val set = hwSet ?: return false
        val name = if (strength == CROWN_STRENGTH_FAST) HW_CROWN_FAST else HW_CROWN_SLOW
        if (name !in hwSupported) return false
        if (!hwHapticFeedbackEnabled()) return true
        return runCatching { set.invoke(svc, name); true }.getOrDefault(false)
    }

     
    private fun hwHapticFeedbackEnabled(): Boolean {
        val c = appCtx ?: return true
        return runCatching {
            android.provider.Settings.System.getInt(
                c.contentResolver,
                android.provider.Settings.System.HAPTIC_FEEDBACK_ENABLED, 1,
            ) != 0
        }.getOrDefault(true)
    }

     
    private fun fireLinearMotor(strength: Int): Boolean {
        val svc = lmService ?: return false
        val ctor = ebCtor ?: return false
        val setType = ebSetType ?: return false
        val build = ebBuild ?: return false
        val vib = lmVibrate ?: return false
        return runCatching {
            var b: Any = ctor.newInstance()
            b = setType.invoke(b, CROWN_EFFECT_TYPE) ?: b
            ebSetStrength?.invoke(b, strength)
            ebSetLoop?.invoke(b, java.lang.Boolean.FALSE)
            val effect = build.invoke(b) ?: return@runCatching false
            vib.invoke(svc, effect)
            true
        }.getOrDefault(false)
    }

     
    private fun fireSystem() {
        val v = vibrator ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) {
                val effect = cachedTickEffect
                    ?: VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                        .also { cachedTickEffect = it }
                v.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(12L)
            }
        }
    }
}
