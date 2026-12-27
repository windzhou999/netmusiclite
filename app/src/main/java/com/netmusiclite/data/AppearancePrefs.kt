package com.netmusiclite.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

val PRESET_ACCENTS: List<Color> = listOf(
    Color(0xFFDA5353), 
    Color(0xFF3E93D6), // Blue（原 #2196F3 柔化）
    Color(0xFF4CAF50), // Green（S 低于上限，不变）
    Color(0xFF9C27B0), // Purple（S 低于上限，不变）
    Color(0xFFD28F2D), // Orange（原 #FF9800 柔化）
    Color(0xFFD4336A), // Pink（原 #E91E63 柔化）
    Color(0xFF1A7C73), // Teal（原 #009688 柔化）
    Color(0xFF3F51B5), // Indigo（S 低于上限，不变）
    Color(0xFFFFFFFF), // White（无饱和度，不变）
)

private val LEGACY_PRESET_MIGRATION: Map<Int, Int> = mapOf(
    0xFFEC4141.toInt() to 0xFFDA5353.toInt(),
    0xFF2196F3.toInt() to 0xFF3E93D6.toInt(),
    0xFFFF9800.toInt() to 0xFFD28F2D.toInt(),
    0xFFE91E63.toInt() to 0xFFD4336A.toInt(),
    0xFF009688.toInt() to 0xFF1A7C73.toInt(),
)

 
val PRESET_ACCENT_NAMES: List<String> = listOf(
    "经典红", "蓝", "绿", "紫", "橙", "粉", "青", "靛蓝", "白",
)

object ThemeMode {
     
    const val SYSTEM = 0
     
    const val DARK = 1
     
    const val LIGHT = 2
    

    const val COVER_BLUR = 3
}

object PlayPageStyle {
    const val AMBIENT = 0
    const val COVER_BLUR = 1
    const val CUSTOM = 2
}

 
object M3eBackgroundStyle {
    const val BLACK = 0
    const val AMBIENT = 1
    const val COVER_BLUR = 2
    const val COVER = 3
}

object M3ePlayerStyle {
    const val HOROLOGIST = 0
    const val LEGACY = 1
}

 
object AppearancePrefs {
    // 保留用户原先的偏好，兼容版只改变实际生效的样式。
    val horologistAvailable: Boolean get() = com.netmusiclite.ui.m3e.horologistPlayer != null

     
    private var _interfaceStyle by mutableStateOf("classic")
    val interfaceStyle: String get() = _interfaceStyle
    val isM3e: Boolean get() = _interfaceStyle == "m3e"
    fun setInterfaceStyle(value: String) {
        val safe = if (value == "m3e") "m3e" else "classic"
        // Only initialize once; later theme switches preserve the user's choices.
        if (safe == "m3e" && ::sp.isInitialized) applyM3eDefaultsIfNeeded()
        _interfaceStyle = safe
        if (::sp.isInitialized) sp.edit().putString("interface_style", safe).apply()
        CrashLogger.step("theme → interface=$safe")
    }

    

    private fun applyM3eDefaultsIfNeeded() {
        if (sp.getBoolean("m3e_defaults_v2_applied", false)) return
        val legacyDefaultsApplied = sp.getBoolean("m3e_player_defaults_applied", false)
        val untouchedLegacyDefaults = legacyDefaultsApplied &&
            _m3eBackgroundStyle == M3eBackgroundStyle.AMBIENT &&
            _m3eBackgroundPlayerOnly &&
            !_m3ePlayerStyleExplicit &&
            sp.getBoolean("cover_blur_flow", true)
        if (!legacyDefaultsApplied || untouchedLegacyDefaults) {
            setM3eBackgroundStyle(M3eBackgroundStyle.COVER_BLUR)
            setM3eBackgroundPlayerOnly(false)
            setCoverBlurFlow(true)
            // 回到「未显式选择」的默认播放器 = Horologist（谷歌播放器）
            _m3ePlayerStyle = M3ePlayerStyle.HOROLOGIST
            _m3ePlayerStyleExplicit = false
            sp.edit().remove("m3e_player_style").apply()
            setDynamicColor(true)
        }
        sp.edit()
            .putBoolean("m3e_player_defaults_applied", true)
            .putBoolean("m3e_defaults_v2_applied", true)
            .apply()
    }

    private var _m3eBackgroundStyle by mutableStateOf(M3eBackgroundStyle.BLACK)
    val m3eBackgroundStyle: Int get() = _m3eBackgroundStyle
    fun setM3eBackgroundStyle(value: Int) {
        val safe = value.coerceIn(M3eBackgroundStyle.BLACK, M3eBackgroundStyle.COVER)
        _m3eBackgroundStyle = safe
        if (::sp.isInitialized) sp.edit().putInt("m3e_background_style", safe).apply()
        CrashLogger.step("theme → m3e background=$safe")
    }

    private var _m3eBackgroundPlayerOnly by mutableStateOf(false)
    val m3eBackgroundPlayerOnly: Boolean get() = _m3eBackgroundPlayerOnly
    fun setM3eBackgroundPlayerOnly(value: Boolean) {
        _m3eBackgroundPlayerOnly = value
        if (::sp.isInitialized) sp.edit().putBoolean("m3e_background_player_only", value).apply()
    }

    

    

    private var _m3ePlayerStyle by mutableStateOf(M3ePlayerStyle.HOROLOGIST)
    val m3ePlayerStyle: Int get() = _m3ePlayerStyle

    

    private var _m3ePlayerStyleExplicit by mutableStateOf(false)
    val m3ePlayerStyleExplicit: Boolean get() = _m3ePlayerStyleExplicit

    fun setM3ePlayerStyle(value: Int) {
        val safe = value.coerceIn(M3ePlayerStyle.HOROLOGIST, M3ePlayerStyle.LEGACY)
        _m3ePlayerStyle = safe
        _m3ePlayerStyleExplicit = true
        if (::sp.isInitialized) sp.edit().putInt("m3e_player_style", safe).apply()
        CrashLogger.step("theme → m3e player=$safe")
    }

    

    val m3ePlayerStyleEffective: Int
        get() = when {
            !horologistAvailable -> M3ePlayerStyle.LEGACY
            _m3eBackgroundStyle != M3eBackgroundStyle.COVER_BLUR -> M3ePlayerStyle.HOROLOGIST
            else -> _m3ePlayerStyle
        }

    var linearSeek by mutableStateOf(false)
        private set

    fun selectLinearSeek(enabled: Boolean) {
        linearSeek = enabled
        if (::sp.isInitialized) sp.edit().putBoolean("linear_seek", enabled).apply()
    }

    var classicGooglePlayer by mutableStateOf(false)
        private set

    var backgroundBrightness by mutableStateOf(1f)
        private set

    fun updateBackgroundBrightness(value: Float) {
        backgroundBrightness = value.coerceIn(0f, 1.5f)
        if (::sp.isInitialized) sp.edit().putFloat("background_brightness", backgroundBrightness).apply()
    }

    private var classicCoverBackground by mutableStateOf(false)
    val coverBackground: Boolean
        get() = if (isM3e) m3eBackgroundStyle == M3eBackgroundStyle.COVER else classicCoverBackground

    fun setClassicCoverBackgroundEnabled(enabled: Boolean) {
        classicCoverBackground = enabled
        if (::sp.isInitialized) sp.edit().putBoolean("classic_cover_background", enabled).apply()
    }

    private var classicCover by mutableStateOf(false)
    private var materialCover by mutableStateOf(false)
    val playerCover: Boolean get() = if (isM3e) materialCover else classicCover

    fun selectPlayerCover(enabled: Boolean) {
        if (isM3e) materialCover = enabled else classicCover = enabled
        if (::sp.isInitialized) sp.edit().putBoolean(if (isM3e) "m3e_player_cover" else "classic_player_cover", enabled).apply()
    }

    fun selectClassicGooglePlayer(enabled: Boolean) {
        classicGooglePlayer = enabled
        if (::sp.isInitialized) sp.edit().putBoolean("classic_google_player", enabled).apply()
    }

    val useHorologistPlayer: Boolean
        get() = horologistAvailable && (if (isM3e) m3eHorologistPlayer else classicGooglePlayer)

    val m3eHorologistPlayer: Boolean
        get() = isM3e && m3ePlayerStyleEffective == M3ePlayerStyle.HOROLOGIST

    private lateinit var sp: SharedPreferences
     
    private const val DEF_ACCENT = 0xFFDA5353L
    

    private const val DEF_MODE = ThemeMode.COVER_BLUR

    // ---- 明暗模式 ----

    private var _mode by mutableStateOf(DEF_MODE)

     
    val mode: Int
        get() = _mode

    

    var systemDark by mutableStateOf(true)

    

    val isLight: Boolean
        get() = when (_mode) {
            ThemeMode.LIGHT -> true
            ThemeMode.DARK -> false
            ThemeMode.COVER_BLUR -> CoverBackdrop.autoLight
            else -> !systemDark
        }

    // ---- 动态取色（Material You，Android 12+）----

    

    private const val DEF_DYNAMIC = true

    private var _dynamic by mutableStateOf(DEF_DYNAMIC)

     
    val dynamicColor: Boolean
        get() = _dynamic

    

    val dynamicSupported: Boolean
        get() = true

    // ---- 歌词扫光 ----

    

    private const val DEF_LYRIC_SWEEP = true

    private var _lyricPercent by mutableStateOf(100)
    const val DEFAULT_LYRIC_WEIGHT = 400
    private var _lyricWeight by mutableStateOf(DEFAULT_LYRIC_WEIGHT)
    val lyricPercent get() = _lyricPercent
    val lyricWeight get() = _lyricWeight

    fun setLyricPercent(value: Int) {
        _lyricPercent = value.coerceIn(80, 140)
        if (::sp.isInitialized) sp.edit().putInt("lyric_percent", lyricPercent).apply()
    }

    fun setLyricWeight(value: Int) {
        _lyricWeight = value.coerceIn(300, 900)
        if (::sp.isInitialized) sp.edit().putInt("lyric_weight", lyricWeight).apply()
    }

    private var _lyricTranslation by mutableStateOf(true)
    val lyricTranslation get() = _lyricTranslation

    fun setLyricTranslation(enabled: Boolean) {
        _lyricTranslation = enabled
        if (::sp.isInitialized) sp.edit().putBoolean("lyric_translation", enabled).apply()
    }

    private var _lyricSweep by mutableStateOf(DEF_LYRIC_SWEEP)

     
    val lyricSweep: Boolean
        get() = _lyricSweep

    fun setLyricSweep(v: Boolean) {
        _lyricSweep = v
        if (::sp.isInitialized) sp.edit().putBoolean("lyric_sweep", v).apply()
    }

    // ---- 非聚焦歌词模糊 ----

    

    private const val DEF_LYRIC_BLUR = true
    private var _lyricBlur by mutableStateOf(DEF_LYRIC_BLUR)

    val lyricBlur: Boolean
        get() = _lyricBlur

    fun setLyricBlur(v: Boolean) {
        _lyricBlur = v
        if (::sp.isInitialized) sp.edit().putBoolean("lyric_blur", v).apply()
    }

    

    

    private const val DEF_PAUSE_BUTTON_MORPH = true
    private var _pauseButtonMorph by mutableStateOf(DEF_PAUSE_BUTTON_MORPH)

    val pauseButtonMorph: Boolean
        get() = _pauseButtonMorph

    fun setPauseButtonMorph(v: Boolean) {
        _pauseButtonMorph = v
        if (::sp.isInitialized) sp.edit().putBoolean("m3e_pause_button_morph", v).apply()
    }

    // 两个主题共用，关闭时恢复各项独立偏好。
    var lowPerformanceMode by mutableStateOf(false)
        private set

    fun updateLowPerformanceMode(enabled: Boolean) {
        lowPerformanceMode = enabled
        if (::sp.isInitialized) sp.edit().putBoolean("low_performance_mode", enabled).apply()
    }

    private const val DEF_LOW_PERFORMANCE_LYRICS = false
    private var _lowPerformanceLyrics by mutableStateOf(DEF_LOW_PERFORMANCE_LYRICS)

    val lowPerformanceLyrics: Boolean
        get() = _lowPerformanceLyrics

    fun setLowPerformanceLyrics(v: Boolean) {
        _lowPerformanceLyrics = v
        if (::sp.isInitialized) sp.edit().putBoolean("low_performance_lyrics", v).apply()
    }

    // ---- 歌词页屏幕常亮 ----

    

    private const val DEF_LYRIC_KEEP_SCREEN_ON = false

    private var _lyricKeepScreenOn by mutableStateOf(DEF_LYRIC_KEEP_SCREEN_ON)

     
    val lyricKeepScreenOn: Boolean
        get() = _lyricKeepScreenOn

    fun setLyricKeepScreenOn(v: Boolean) {
        _lyricKeepScreenOn = v
        if (::sp.isInitialized) sp.edit().putBoolean("lyric_keep_screen_on", v).apply()
    }

    // ---- 字体大小 / 字体粗细 ----

    

    private const val DEF_FONT_SCALE = 1f

    private var _fontScale by mutableStateOf(DEF_FONT_SCALE)

     
    val fontScale: Float
        get() = _fontScale

    private const val DEF_FONT_WEIGHT_LEVEL = 1

    private var _fontWeightLevel by mutableStateOf(DEF_FONT_WEIGHT_LEVEL)

     
    val fontWeightLevel: Int
        get() = _fontWeightLevel

    fun setFontScale(v: Float) {
        val c = v.coerceIn(0.8f, 1.3f)
        _fontScale = c
        if (::sp.isInitialized) sp.edit().putFloat("font_scale", c).apply()
    }

    fun setFontWeightLevel(v: Int) {
        val c = v.coerceIn(0, 3)
        _fontWeightLevel = c
        if (::sp.isInitialized) sp.edit().putInt("font_weight_level", c).apply()
    }

    // ---- 播放页面风格 ----

    

    private const val DEF_PLAY_STYLE = PlayPageStyle.AMBIENT

    private var _playStyle by mutableStateOf(DEF_PLAY_STYLE)

    

    val playStyle: Int
        get() = if (_playStyle == PlayPageStyle.CUSTOM && !BackgroundStore.ready) {
            PlayPageStyle.AMBIENT
        } else {
            _playStyle
        }

     
    val playShowsWallpaper: Boolean
        get() = !isM3e && !coverBackground && playStyle == PlayPageStyle.CUSTOM

     
    val coverBlurStyle: Boolean
        get() = if (isM3e) _m3eBackgroundStyle == M3eBackgroundStyle.COVER_BLUR
        else !coverBackground && playStyle == PlayPageStyle.COVER_BLUR

     
    val playStyleCustomVisible: Boolean
        get() = BackgroundStore.ready

    fun setPlayStyle(v: Int) {
        // 没有壁纸时不落盘「自定义」：避免存下一个当场不生效、装上壁纸后又突然变化的悬空值
        val c = if (v == PlayPageStyle.CUSTOM && !BackgroundStore.ready) {
            PlayPageStyle.AMBIENT
        } else {
            v.coerceIn(PlayPageStyle.AMBIENT, PlayPageStyle.CUSTOM)
        }
        _playStyle = c
        if (::sp.isInitialized) sp.edit().putInt("play_style", c).apply()
    }

     
    fun playStyleLabel(): String = when (_playStyle) {
        PlayPageStyle.COVER_BLUR -> "封面模糊"
        PlayPageStyle.CUSTOM -> "自定义"
        else -> "取色"
    }

    

    

    private var _coverBlurInvert by mutableStateOf(false)

     
    val coverBlurInvert: Boolean
        get() = _coverBlurInvert

    fun setCoverBlurInvert(v: Boolean) {
        _coverBlurInvert = v
        if (::sp.isInitialized) sp.edit().putBoolean("cover_blur_invert", v).apply()
    }

    

    val coverBlurToneFlip: Boolean
        get() = !isM3e && _coverBlurInvert && playStyle == PlayPageStyle.COVER_BLUR &&
            (_mode == ThemeMode.DARK || _mode == ThemeMode.LIGHT)

    

    

    private var _coverKeepTint by mutableStateOf(false)

     
    val coverKeepTint: Boolean
        get() = _coverKeepTint

    fun setCoverKeepTint(v: Boolean) {
        _coverKeepTint = v
        if (::sp.isInitialized) sp.edit().putBoolean("cover_keep_tint", v).apply()
    }

    // ---- 封面模糊缓慢流动 ----
    private var _coverBlurFlow by mutableStateOf(true)

     
    val coverBlurFlow: Boolean
        get() = _coverBlurFlow

    fun setCoverBlurFlow(v: Boolean) {
        _coverBlurFlow = v
        if (::sp.isInitialized) sp.edit().putBoolean("cover_blur_flow", v).apply()
    }

    
    

    const val DEFAULT_COVER_BLUR_STRENGTH = 0.25f
    private var _coverBlurStrength by mutableStateOf(DEFAULT_COVER_BLUR_STRENGTH)

     
    val coverBlurStrength: Float
        get() = _coverBlurStrength

    fun setCoverBlurStrength(v: Float) {
        val c = v.coerceIn(MIN_COVER_BLUR_STRENGTH, 1f)
        // 同值短路：Slider 回调频率高，重复写盘 + 重复推状态会白白重启底图重算
        if (c == _coverBlurStrength) return
        _coverBlurStrength = c
        if (::sp.isInitialized) sp.edit().putFloat("cover_blur_strength", c).apply()
    }

     
    const val MIN_COVER_BLUR_STRENGTH = 0.2f

    

    val coverBlurOuter: Boolean
        get() = if (isM3e) _m3eBackgroundStyle == M3eBackgroundStyle.COVER_BLUR && !_m3eBackgroundPlayerOnly
        else !coverBackground && _mode == ThemeMode.COVER_BLUR && !_coverKeepTint

    // ---- 种子色 ----

    // 私有后备状态：ui.theme.Accent 是它的公开读取口，换色即全局重组
    private var _accent by mutableStateOf(Color(DEF_ACCENT.toInt()))

     
    val accent: Color
        get() = _accent

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("appearance", Context.MODE_PRIVATE)
        _interfaceStyle = if (sp.getString("interface_style", "classic") == "m3e") "m3e" else "classic"
        _m3eBackgroundStyle = sp.getInt("m3e_background_style", M3eBackgroundStyle.BLACK)
            .coerceIn(M3eBackgroundStyle.BLACK, M3eBackgroundStyle.COVER)
        _m3eBackgroundPlayerOnly = sp.getBoolean("m3e_background_player_only", false)
        linearSeek = sp.getBoolean("linear_seek", false)
        classicGooglePlayer = sp.getBoolean("classic_google_player", false)
        backgroundBrightness = sp.getFloat("background_brightness", 1f).coerceIn(0f, 1.5f)
        classicCoverBackground = sp.getBoolean("classic_cover_background", false)
        classicCover = sp.getBoolean("classic_player_cover", false)
        materialCover = sp.getBoolean("m3e_player_cover", false)
        _m3ePlayerStyleExplicit = sp.contains("m3e_player_style")
        _m3ePlayerStyle = sp.getInt("m3e_player_style", M3ePlayerStyle.HOROLOGIST)
            .coerceIn(M3ePlayerStyle.HOROLOGIST, M3ePlayerStyle.LEGACY)
        // 存量迁移：旧高饱和预设值 → 新柔化值（见 LEGACY_PRESET_MIGRATION，其余原样保留）
        val storedAccent = sp.getLong("accent", DEF_ACCENT).toInt()
        _accent = Color(LEGACY_PRESET_MIGRATION[storedAccent] ?: storedAccent)
        _mode = sp.getInt("theme_mode", DEF_MODE).let {
            // 存量迁移：「跟随系统」(0) 已从设置页移除 → 转成恒深色。
            // 手表系统本就恒深色，迁移前后观感完全一致，用户无感。
            if (it == ThemeMode.SYSTEM) ThemeMode.DARK else it
        }
        _dynamic = sp.getBoolean("dynamic_color", DEF_DYNAMIC)
        _lyricPercent = sp.getInt("lyric_percent", 100).coerceIn(80, 140)
        _lyricWeight = sp.getInt("lyric_weight", DEFAULT_LYRIC_WEIGHT).coerceIn(300, 900)
        _lyricTranslation = sp.getBoolean("lyric_translation", true)
        _lyricSweep = sp.getBoolean("lyric_sweep", DEF_LYRIC_SWEEP)
        _lyricBlur = sp.getBoolean("lyric_blur", DEF_LYRIC_BLUR)
        lowPerformanceMode = sp.getBoolean("low_performance_mode", false)
        _lowPerformanceLyrics = sp.getBoolean("low_performance_lyrics", DEF_LOW_PERFORMANCE_LYRICS)
        
        _pauseButtonMorph = sp.getBoolean("m3e_pause_button_morph", DEF_PAUSE_BUTTON_MORPH)
        
        _lyricKeepScreenOn = sp.getBoolean("lyric_keep_screen_on", DEF_LYRIC_KEEP_SCREEN_ON)
        _fontScale = sp.getFloat("font_scale", DEF_FONT_SCALE)
        _fontWeightLevel = sp.getInt("font_weight_level", DEF_FONT_WEIGHT_LEVEL)
        // 「保留取色」（仅封面模糊外观下生效）：无存量值 = 关（全背景模糊，用户确认的默认）
        _coverKeepTint = sp.getBoolean("cover_keep_tint", false)
        _coverBlurFlow = sp.getBoolean("cover_blur_flow", true)
        _coverBlurStrength = sp.getFloat("cover_blur_strength", DEFAULT_COVER_BLUR_STRENGTH)
            .coerceIn(MIN_COVER_BLUR_STRENGTH, 1f)
        // 封面模糊明暗对调：无存量值 = 关（跟随外观模式，升级后观感不变）
        _coverBlurInvert = sp.getBoolean("cover_blur_invert", false)
        

        val legacyStyle = when {
            
            _mode == ThemeMode.COVER_BLUR -> PlayPageStyle.COVER_BLUR
            BackgroundStore.ready && !BackgroundStore.keepAmbient -> PlayPageStyle.CUSTOM
            else -> PlayPageStyle.AMBIENT
        }
        _playStyle = sp.getInt("play_style", legacyStyle)
            .coerceIn(PlayPageStyle.AMBIENT, PlayPageStyle.CUSTOM)
        // 首帧正确性：跟随系统模式必须在第一次组合前就知道系统深浅，
        // 否则 AppTheme 的 SideEffect 晚一步，会先闪一帧深色。
        systemDark = (ctx.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        CrashLogger.step(
            "appearance ready: interface=$_interfaceStyle mode=$_mode " +
                "m3eBg=$_m3eBackgroundStyle m3ePlayer=$m3ePlayerStyleEffective " +
                "explicit=$_m3ePlayerStyleExplicit"
        )
    }

    fun setAccent(c: Color) {
        _accent = c
        if (::sp.isInitialized) {
            sp.edit().putLong("accent", c.toArgb().toLong() and 0xFFFFFFFFL).apply()
        }
    }

    fun setMode(m: Int) {
        _mode = m
        if (::sp.isInitialized) sp.edit().putInt("theme_mode", m).apply()
        CrashLogger.step("theme → mode=$m")
        
        //   切到封面模糊外观时，播放页面风格一并落到封面模糊。
        //   只在**选中该外观的那一刻**联动 —— 之后用户仍可单独把播放页风格改回取色/自定义。
        if (m == ThemeMode.COVER_BLUR) setPlayStyle(PlayPageStyle.COVER_BLUR)
    }

    fun setDynamicColor(v: Boolean) {
        // 不支持动态取色的机型上不落盘，避免换机后出现「开了但没生效」的悬空状态
        if (v && !dynamicSupported) return
        _dynamic = v
        if (::sp.isInitialized) sp.edit().putBoolean("dynamic_color", v).apply()
    }

    

    fun dynamicSourceLabel(wallpaperLive: Boolean): String = when {
        !_dynamic -> "关闭时使用下方预设种子色"
        wallpaperLive -> "已开启 · 配色取自定义背景图"
        else -> "已开启 · 配色跟随歌曲封面主色"
    }

     
    fun modeLabel(): String = when (_mode) {
        ThemeMode.LIGHT -> "浅色"
        ThemeMode.DARK -> "深色"
        ThemeMode.COVER_BLUR -> "封面模糊"
        else -> "跟随系统"
    }

     
    fun accentLabel(): String {
        val i = PRESET_ACCENTS.indexOfFirst { it == _accent }
        return if (i >= 0) PRESET_ACCENT_NAMES[i] else "自定义"
    }
}
