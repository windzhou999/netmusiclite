package com.netmusiclite.ui.screens.player

import com.netmusiclite.ui.components.holdSeek
import com.netmusiclite.ui.components.collapseSeekRing
import com.netmusiclite.ui.m3e.m3eSwipeLeft
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import com.netmusiclite.ui.components.fadingTitleMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.navigation.NavHostController
import com.netmusiclite.data.ArtistItem
import com.netmusiclite.data.MusicGateway
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.update.UpdateChecker
import com.netmusiclite.update.UpdateFlow
import com.netmusiclite.update.UpdatePrompt
import com.netmusiclite.ui.components.CircleIconButton
import com.netmusiclite.ui.components.EdgeProgressRing
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.components.Pressable
import com.netmusiclite.ui.components.RotatingCover
import com.netmusiclite.ui.components.SwipeBackBox
import com.netmusiclite.ui.components.SwipeBackFader
import com.netmusiclite.ui.components.UpdateAvailableDialog
import com.netmusiclite.ui.components.UpdateHintPill
import com.netmusiclite.ui.components.ambientSurfaceColor
import com.netmusiclite.ui.components.frostedGlass
import com.netmusiclite.ui.components.findActivity
import com.netmusiclite.ui.components.installedVersionNameOf
import com.netmusiclite.ui.components.isRoundScreen
import com.netmusiclite.ui.components.rememberStableVisibility
import com.netmusiclite.ui.components.rememberPlayerTextColor
import com.netmusiclite.ui.components.rotaryCustom
import com.netmusiclite.ui.components.screenHeightUiDp
import com.netmusiclite.ui.components.updatePillLabel
import com.netmusiclite.ui.nav.NavMotionKind
import com.netmusiclite.ui.nav.NavMotionSpec
import com.netmusiclite.ui.nav.OverlayBackHandler
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.nav.TransitionCoordinator
import com.netmusiclite.ui.nav.navigateWithMotion
import com.netmusiclite.ui.nav.popBackStackSafely
import com.netmusiclite.ui.theme.PlayAccent
import com.netmusiclite.ui.theme.PlaySongAccent
import com.netmusiclite.ui.theme.PlayTextPrimary
import com.netmusiclite.ui.theme.PlayTextSecondary
import com.netmusiclite.ui.theme.PlayToneScope
import com.netmusiclite.ui.theme.playLightTheme
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val PLAYER_LINE_STAGGER_MS = 60L

internal data class PlayerLineText(
    val id: Long,
    val title: String,
    val artist: String,
    val dir: Int = 1,
)

@Composable
internal fun rememberPlayerLinePair(song: com.netmusiclite.data.Song?): Pair<PlayerLineText, PlayerLineText> {
    val lineDir = remember(song?.id) { PlayerEngine.skipDirection }
    val lineNow = PlayerLineText(
        id = song?.id ?: Long.MIN_VALUE,
        title = song?.title ?: "未在播放",
        artist = song?.artist ?: "点任意歌曲开始",
        dir = lineDir,
    )
    var lineArtist by remember { mutableStateOf(lineNow) }
    LaunchedEffect(lineNow.id, lineNow.artist) {
        if (lineArtist.id == lineNow.id) {
            lineArtist = lineNow
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(PLAYER_LINE_STAGGER_MS)
        lineArtist = lineNow
    }
    return lineNow to lineArtist
}

@Composable
internal fun AnimatedPlayerLine(
    state: PlayerLineText,
    staggered: Boolean,
    label: String,
    content: @Composable (PlayerLineText) -> Unit,
) {
    AnimatedContent(
        targetState = state,
        contentKey = { it.id },
        contentAlignment = Alignment.Center,
        transitionSpec = {
            val forward = targetState.dir >= 0
            val enterFrom = if (forward) 1f else -1f
            val exitTo = if (forward) -1f else 1f
            val damping = if (staggered) 0.75f else 0.72f
            val stiffness = if (staggered) 340f else 380f
            val fadeInMs = if (staggered) 100 else 90
            val exitMs = if (staggered) 220 else 200
            val fadeOutMs = if (staggered) 140 else 130
            (
                slideInHorizontally(
                    initialOffsetX = { full -> (full * 0.6f * enterFrom).toInt() },
                    animationSpec = spring(dampingRatio = damping, stiffness = stiffness),
                ) + fadeIn(tween(fadeInMs))
            ).togetherWith(
                slideOutHorizontally(
                    targetOffsetX = { full -> (full * exitTo).toInt() },
                    animationSpec = tween(exitMs, easing = FastOutLinearInEasing),
                ) + fadeOut(tween(fadeOutMs))
            )
        },
        label = label,
    ) { line -> content(line) }
}

@Composable
fun PlayerScreen(nav: NavHostController) {
    // 手势控制开启时播放页强制亮屏，两层：
    
    // 2) 窗口标题设成 TITLE_KEEP_SCREEN_ON：命中 OPPO system_server 垂腕息屏白名单
    //    （McuGestureController.isIngorePackageOrActivity 比对当前焦点窗口 tag）。
    // 离开本页 / 关闭手势时恢复原标题，只影响播放页。
    val gestureEnabled = com.netmusiclite.data.GesturePrefs.enabled
    com.netmusiclite.ui.components.KeepScreenOnEffect(
        token = "player_gesture",
        enabled = gestureEnabled,
        dropWristTag = true,
    )
    PlayToneScope { PlayerScreenContent(nav) }
}

@Composable
private fun PlayerScreenContent(nav: NavHostController) {
    
    //   新样式自包含在 ui/m3e/M3eHorologistPlayer.kt（三段式：文字信息 / 三键 + 进度环 / 操作行）。
    //   这里分支后直接 return —— 下面的原有布局**一个像素不动**：封面模糊背景、以及用户在
    //   「主题 → 播放器样式」里选「原有样式」时，照旧走原路径（唯一判定见 AppearancePrefs）。
    val horo = com.netmusiclite.ui.m3e.horologistPlayer
    if (horo != null && com.netmusiclite.data.AppearancePrefs.useHorologistPlayer) {
        if (com.netmusiclite.data.AppearancePrefs.isM3e) {
            horo(nav)
        } else {
            SwipeBackBox(
                onBack = {
                    if (nav.previousBackStackEntry != null) nav.popBackStackSafely()
                    else nav.navigateWithMotion(Routes.HOME, NavMotionSpec(NavMotionKind.Slide))
                },
                revealPreviousOnSwipe = true,
            ) {
                com.netmusiclite.ui.m3e.M3eTheme(com.netmusiclite.ui.theme.EffectiveSeed) {
                    horo(nav)
                }
            }
        }
        return
    }
    val m3e = com.netmusiclite.data.AppearancePrefs.isM3e
    val song = PlayerEngine.current
    val playing = PlayerEngine.isPlaying
    
    //   「三大按钮以及标题名称艺人名称下移，直到上一首/下一首按钮落在屏幕 x 轴（水平中线）上」。
    //   三键 Row 中心原 = 88dp + 68dp/2 = 122dp → 目标 = uiH/2（屏幕物理中线，UI 坐标系自洽）；
    //   标题区随移同一增量 Δ = uiH/2 − 122dp（22dp + Δ = uiH/2 − 100dp）。
    //   圆屏两个值不变，一个像素不动。
    val squareScreen = !isRoundScreen()
    val uiH = screenHeightUiDp()
    val uiW = com.netmusiclite.ui.components.screenWidthUiDp()
    
    //   必须落在同一条 x 轴上，并且整体放大 30%」：
    //   · 判据 = 方屏模式 + 长短边差 > 8dp。正方形屏差值为 0 ⇒ transportScale 恒 1，
    //     466×466 这类方表一个像素不变；只有非方（如 233×300dp）才触发。
    //   · 三键是同一个 Row（verticalAlignment = CenterVertically）⇒ 圆心天然同高；
    //     再把顶边按「中线 − 半高」算，放大后圆心仍严格压在 uiH/2 这条 x 轴上。
    val rectScreen = squareScreen && abs(uiH.value - uiW.value) > 8f
    // 只在经典主题放大：m3e 三键是固定尺寸的 Material 控件，不参与这条口径
    val transportScale = if (rectScreen && !m3e) 1.3f else 1f
    val titleTop = if (squareScreen) uiH / 2 - 100.dp else 22.dp
    val controlsTop = if (squareScreen) uiH / 2 - 34.dp * transportScale else 88.dp
    
    //   25 物理像素按 density 折算（本机 2.0 → 12.5dp）；放大 10% 只作用于歌名/艺人两行字号。
    //   更新胶囊在标题上方，不跟着下移 —— 位移加在标题之前的 Spacer 上，不动整个 Column。
    val m3eTitleDrop = if (m3e) {
        with(androidx.compose.ui.platform.LocalDensity.current) { 25f.toDp() }
    } else 0.dp
    val titleFontSize = if (m3e) 15.4.sp else 14.sp
    val artistFontSize = if (m3e) 9.9.sp else 9.sp
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    // 右滑返回淡出引擎（跟手右移+非线性淡出+速度加成，无震动）
    
    val swipePx = with(androidx.compose.ui.platform.LocalDensity.current) { 34.dp.toPx() }
    val backFader = remember(swipePx) { SwipeBackFader(swipePx, scope) }
    // 滑出目标 = 屏宽（松手速度接续滑出用）
    // ⚠ screenWidthUiDp = UI 坐标系屏宽；不能用 LocalConfiguration.screenWidthDp
    //   （密度被等比缩放后它不再等于屏宽，见 Common.kt 的注释）
    val screenPx = with(androidx.compose.ui.platform.LocalDensity.current) {
        com.netmusiclite.ui.components.screenWidthUiDp().toPx()
    }
    var swipeLifted by remember { mutableStateOf(false) } // 右滑期间置顶，返回时下层接场无空白帧
    
    //   同一机制（ThemeNavHost 的右下层预览）。此前播放页拖出去露的是全局壁纸，
    //   与其他页面 / m3e（原生 SwipeToDismissBox 下层 = 真实上一级）观感不一致，
    
    
    //   而本页在经典主题下不画自己的不透明底（靠全局背景层），主页会直接透过播放页显出来。
    val previewOnly = com.netmusiclite.ui.nav.LocalClassicIsPreviewLayer.current
    val swipeRevealActive by remember {
        androidx.compose.runtime.derivedStateOf { !m3e && !previewOnly && backFader.active && backFader.slidePx > 0f }
    }
    com.netmusiclite.ui.components.ClassicSwipeRevealEffect(
        revealing = swipeRevealActive,
        enabled = !m3e,
    )
    var showArtistPicker by remember { mutableStateOf(false) }
    var artistOptions by remember { mutableStateOf<List<ArtistItem>>(emptyList()) }

    
    
    val updateInfo by UpdateChecker.available.collectAsState()
    val updateFlowState by UpdateFlow.state.collectAsState()
    val installedVersionName = remember { installedVersionNameOf(ctx) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var pillClicked by remember { mutableStateOf(false) } // 本进程点过胶囊 → 立即隐藏
    val pillCode = updateInfo?.versionCode
    fun openUpdateDialog() {
        // 点胶囊 = 看过这次更新：该版本胶囊就此消失（本进程 + 下次启动）
        pillCode?.let {
            pillClicked = true
            UpdatePrompt.markClicked(ctx, it)
        }
        if (updateInfo != null) {
            showUpdateDialog = true
        } else {
            // 进程刚起、清单还没回来（胶囊由下载断点驱动）：补一次检查再开
            scope.launch {
                UpdateChecker.checkQuietly(ctx)
                if (UpdateChecker.available.value != null) {
                    showUpdateDialog = true
                } else {
                    android.widget.Toast.makeText(
                        ctx,
                        com.netmusiclite.data.ReasonCode.append(
                            "暂时获取不到更新信息，请稍后再试",
                            com.netmusiclite.data.ReasonCode.UPDATE_CHECK,
                        ),
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    
    // 刻度）才触发，单格蹭动/口袋误转不弹面板；触发后 1s 冷却防连发。面板弹出后继续转
    // 冠由系统音量面板接管调节
    var volAccum by remember { mutableStateOf(0f) }
    var volAccumAt by remember { mutableStateOf(0L) }
    var volFiredAt by remember { mutableStateOf(0L) }
    
    
    
    //   转冠改为**逐格直接调音量** + 应用内自绘音量条（InAppVolume）。一格一级、转完
    //   1.3s 自动隐去；自绘条轻，不需要误触宽量/冷却。每格像素取系统
    //   scaledVerticalScrollFactor（与刻度震动同口径，不猜厂商刻度）。
    //   ⚠ ColorOS 保持原路：转冠只唤出系统面板，后续由面板接管调节（分流见 DeviceCompat）。
    val hwDetentPx = remember(ctx) {
        com.netmusiclite.ui.components.wheelScalePx(ctx).coerceAtLeast(1f)
    }
    // 误触匡量累积（「非 ColorOS」转冠进入音量界面用）：静默超过 ENTER_IDLE_MS 就从零重攒
    var volEnterAccum by remember { mutableStateOf(0f) }
    var volEnterAt by remember { mutableStateOf(0L) }
    fun onCrownForVolume(delta: Float) {
        if (com.netmusiclite.ui.components.seekWithCrown(delta, hwDetentPx)) return
        
        //   关闭后表冠事件仍由此处消费（不冒泡），但不做任何音量动作 —— 播放页手势
        //   不会因此变成"翻页/切歌"（nativeVolume 的其它分支本来就是音量专用）。
        if (com.netmusiclite.data.CrownVolumePrefs.disabled) return
        
        //   上一版只在这条路径上取反，于是真机表现为「音量页方向正、主页列表方向反」——
        //   列表与音量共用同一个事件入口，补丁打在局部必然漏掉其它页面。
        //   现在源头统一出标准方向，这里直接消费，**不要再取反**（会双重取反又变反）。
        if (com.netmusiclite.data.DeviceCompat.useInAppVolume) {
            // 一格 = scaledVerticalScrollFactor 像素；整量程 = CROWN_DETENTS_FULL_RANGE 格。
            
            val pxFullRange = hwDetentPx *
                com.netmusiclite.ui.components.InAppVolume.CROWN_DETENTS_FULL_RANGE
            if (!com.netmusiclite.ui.components.InAppVolume.visible) {
                // 未进入界面：先攒误触匡量，够了才「进入」并播进入动画
                //（播放页转冠是高频动作，单格蹭动/口袋误转不应该把音量界面唤醒）
                val now = android.os.SystemClock.elapsedRealtime()
                if (now - volEnterAt >
                    com.netmusiclite.ui.components.InAppVolume.ENTER_IDLE_MS
                ) {
                    volEnterAccum = 0f
                }
                volEnterAt = now
                volEnterAccum += delta
                if (abs(volEnterAccum) <
                    hwDetentPx * com.netmusiclite.ui.components.InAppVolume.ENTER_DETENTS
                ) {
                    return
                }
                val carry = volEnterAccum
                volEnterAccum = 0f
                com.netmusiclite.ui.components.InAppVolume.enter(carry / pxFullRange)
            } else {
                com.netmusiclite.ui.components.InAppVolume.nudge(delta / pxFullRange)
            }
            return
        }
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - volAccumAt > 400L) volAccum = 0f // 停转超时重新累计
        volAccumAt = now
        if (now - volFiredAt < 1000L) return // 冷却期内吞掉
        volAccum += delta
        if (abs(volAccum) >= 96f) {
            volAccum = 0f
            volFiredAt = now
            val am = ctx.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
            am.adjustStreamVolume(
                android.media.AudioManager.STREAM_MUSIC,
                android.media.AudioManager.ADJUST_SAME,
                android.media.AudioManager.FLAG_SHOW_UI,
            )
        }
    }

    // 点艺人名：实时拉歌曲的 ar 数组 → 单艺人直达主页，多艺人弹胶囊选择列表
    fun openArtistPicker() {
        val s = song ?: return
        if (s.id <= 0) return  // 本地歌曲无艺人主页
        scope.launch {
            val list = runCatching { MusicGateway.songArtists(s.id) }.getOrNull().orEmpty()
                .ifEmpty { if (s.artistId > 0) listOf(ArtistItem(s.artistId, s.artist, null)) else emptyList() }
            when {
                list.isEmpty() -> Unit
                list.size == 1 -> nav.navigateWithMotion(
                    Routes.artistDetail(list[0].id), NavMotionSpec(NavMotionKind.Pill),
                )
                else -> {
                    artistOptions = list
                    showArtistPicker = true
                }
            }
        }
    }

    // 栈底右滑 = 前进导航到主页（装成返回）：手势路径与系统 back 路径共用同一条动作
    
    fun rootBackToHome() {
        if (m3e) {
            nav.navigateWithMotion(Routes.HOME, NavMotionSpec(NavMotionKind.Slide))
            return
        }
        
        //   但前进导航默认走 enter/exit 转场 —— 播放页会被 NavHost
        //   按「前进」方向往左滑出，而手指刚把它拖到右边，观感就是
        //   「往左飘」（只在冷启动后第一次发生，因为只有这时它在栈底）。
        //   现在武装手势旗标：NavHost 对它只做淡出、主页从左侧滑入，
        //   页面继续跟着 fader 向右滑出场 —— 和真正的手势返回一致。
        
        val ms = backFader.flingOutDuration(screenPx)
        val navigated = TransitionCoordinator.withGesturePop(ms) {
            nav.navigateWithMotion(Routes.HOME, NavMotionSpec(NavMotionKind.Slide))
        }
        if (navigated) {
            
            //    ROM 随后再派发的系统 back 不能再当成一次新返回。
            com.netmusiclite.ui.nav.SystemBackRouter.noteInternalPop()
            backFader.flingOut(screenPx, ms)
        } else backFader.onDragCancel()
    }
    
    // 栈底播放页的 back 注册到这里，走与内部右划完全相同的「回主页」动作（含收场动画）。
    val rootExit by androidx.compose.runtime.rememberUpdatedState { rootBackToHome() }
    androidx.compose.runtime.DisposableEffect(previewOnly) {
        if (!previewOnly) com.netmusiclite.ui.nav.SystemBackRouter.playerRootExit = { rootExit() }
        onDispose {
            if (!previewOnly) com.netmusiclite.ui.nav.SystemBackRouter.playerRootExit = null
        }
    }

    
    
    //   onRotaryScrollEvent + focusRequester + focusable 三件套）；页面根没有焦点时事件
    //   被系统直接丢弃 —— 真机表现就是「播放页转表冠完全没反应」（三星魔改 Wear /
    

    val volFocus = remember { FocusRequester() }
    LaunchedEffect(previewOnly) {
        if (!previewOnly) runCatching { volFocus.requestFocus() }
    }
    val exitShape = com.netmusiclite.ui.components.classicPageShape()

    Box(
        Modifier
            .fillMaxSize()
            .then(if (previewOnly) Modifier else Modifier.focusRequester(volFocus).focusable())
            .zIndex(if (swipeLifted || swipeRevealActive) 2f else 0f)
            
            .graphicsLayer {
                if (!m3e) {
                    alpha = backFader.alpha
                    translationX = backFader.slidePx
                    scaleX = backFader.scale
                    scaleY = backFader.scale
                    transformOrigin = backFader.origin
                    if (swipeRevealActive) {
                        shape = exitShape
                        clip = true
                    }
                }
            }
            .m3eSwipeLeft(if (m3e) ({ nav.navigateWithMotion(Routes.LYRICS, NavMotionSpec(NavMotionKind.Slide)) }) else null)
            .pointerInput(m3e) {
                if (m3e) return@pointerInput
                val px = 70.dp.toPx()
                var leftX = 0f
                var rightX = 0f
                detectHorizontalDragGestures(
                    onDragStart = {
                        leftX = 0f
                        rightX = 0f
                        backFader.onDragStart()
                        swipeLifted = true
                    },
                    onDragEnd = {
                        val back = backFader.passedThreshold
                        backFader.onDragEnd(back)
                        if (back) {
                            // 右划：入口播放页（栈底）→ 切卡片主页；非入口 → 返回上一页
                            if (nav.previousBackStackEntry == null) {
                                rootBackToHome()
                            } else {
                                // 松手速度接续：fader 线性滑出全屏，转场时长同步武装给 NavHost。
                                // 高频返回被 NavGuard 节流时立刻回弹，不留下缩到一半的页面。
                                val ms = backFader.flingOutDuration(screenPx)
                                val popped = TransitionCoordinator.withGesturePop(ms) {
                                    nav.popBackStackSafely()
                                }
                                if (popped) {
                                    
                                    com.netmusiclite.ui.nav.SystemBackRouter.noteInternalPop()
                                    backFader.flingOut(screenPx, ms)
                                } else {
                                    backFader.onDragCancel()
                                    swipeLifted = false
                                }
                            }
                        } else {
                            if (leftX > px) {
                                // 左划进歌词：滑动来源 → 保留滑动转场
                                nav.navigateWithMotion(Routes.LYRICS, NavMotionSpec(NavMotionKind.Slide))
                            }
                            swipeLifted = false
                        }
                    },
                    onDragCancel = {
                        backFader.onDragCancel()
                        swipeLifted = false
                    },
                ) { change, amount ->
                    change.consume()
                    backFader.onDrag(change, amount) // 左移增量引擎内部清零并淡回
                    rightX = (rightX + amount).coerceAtLeast(0f)
                    if (amount < 0) leftX += -amount else leftX = 0f
                }
            }
            .pointerInput(Unit) {
                var totalY = 0f
                // 下滑进评论页；右缘弧带内的纵向拖拽被弧 seek 消费，不会误触
                detectVerticalDragGestures(
                    onDragStart = { totalY = 0f },
                    onDragEnd = {
                        val cur = PlayerEngine.current
                        if (totalY > 70.dp.toPx() && cur != null) {
                            
                            // 评论页从上方往下滑入屏幕、播放页同向往下滑出；曲线/时长不变
                            nav.navigateWithMotion(
                                Routes.comments(cur.id), NavMotionSpec(NavMotionKind.SlideV),
                            )
                        }
                    },
                ) { change, amount ->
                    change.consume()
                    totalY += amount
                }
            }
            // 表冠：累计超过误触宽量唤出系统音量面板（含通用滚轮通道）
            
            
            .rotaryCustom(
                scope = com.netmusiclite.ui.components.RotaryScope.Volume,
                onDelta = { onCrownForVolume(it) },
            ),
    ) {
        val keepRevealBackdrop = swipeRevealActive || (!previewOnly && com.netmusiclite.ui.nav.LocalClassicPrevMounted.current)
        // 默认主题背景由 AppRoot 全局层负责；m3e（含 LEGACY 播放页样式）仍由页面自带。
        if (com.netmusiclite.data.AppearancePrefs.isM3e) {
            com.netmusiclite.ui.components.AppBackground(route = Routes.PLAYER, prepareResources = false)
        } else if (keepRevealBackdrop) {
            // 右滑露出下层或下层预览仍挂载期间，在本页内保留对应路由完整背景，防止回弹结束帧闪出下层页面。
            com.netmusiclite.ui.components.AppBackground(route = Routes.PLAYER, prepareResources = false)
        }
        val playBg = ambientSurfaceColor()
        if (playBg != Color.Transparent) {
            Box(Modifier.fillMaxSize().background(playBg))
        }
        // 右缘进度弧（绘制期读进度：500ms tick 只重绘弧线，本页不重组）
        EdgeProgressRing(
            progress = {
                val d = PlayerEngine.durationMs.coerceAtLeast(1L)
                (PlayerEngine.positionMs.toFloat() / d).coerceIn(0f, 1f)
            },
            onSeek = if (song == null) null else { p ->
                PlayerEngine.seekTo((p * PlayerEngine.durationMs).toLong())
            },
            modifier = Modifier.fillMaxSize().collapseSeekRing(edge = true),
            
            //   右缘进度弧改跟**专辑封面主题色**（SongAccent）；自定义风格（透壁纸）跟壁纸。
            
            accent = if (com.netmusiclite.data.AppearancePrefs.playShowsWallpaper) {
                PlayAccent
            } else {
                PlaySongAccent
            },
        )

        // 睡眠定时倒计时（右上角小字，定时关闭后自动消失）
        if (com.netmusiclite.data.SleepTimer.mode != com.netmusiclite.data.SleepMode.OFF) {
            com.netmusiclite.ui.screens.player.SleepCountdownLabel(
                fontSize = 9.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 14.dp, end = 16.dp),
            )
        }

        
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(top = titleTop),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            
            // 下载/授权/失败等过程态交给更新弹窗，不再占用胶囊。
            // lastPillLabel 兜住淡出期间的文案（状态清空时内容 lambda 会以 null 重组）
            val pillShown = pillCode != null && updateFlowState is UpdateFlow.State.Idle && !pillClicked
            LaunchedEffect(pillShown, pillCode) {
                
                //   pillCode != null，重复判空会被报 "Condition is always 'true'"。
                //   先取非空值、再判 pillShown —— 行为完全等价（原布局零改动）。
                val code = pillCode ?: return@LaunchedEffect
                if (pillShown) UpdatePrompt.markShown(ctx, code)
            }
            val pillLabel = if (pillShown && UpdatePrompt.visible(ctx, pillCode ?: 0)) {
                updatePillLabel(updateInfo?.versionName)
            } else null
            var lastPillLabel by remember { mutableStateOf("") }
            if (pillLabel != null && pillLabel != lastPillLabel) lastPillLabel = pillLabel
            
            //   避免 AnimatedVisibility 在页面转场窗口里频繁增删 LayoutNode。
            val pillVisible = rememberStableVisibility(pillLabel != null)
            AnimatedVisibility(
                visible = pillVisible,
                enter = if (m3e) fadeIn(tween(200)) else fadeIn(tween(200)) + scaleIn(initialScale = 0.7f, animationSpec = tween(220)),
                exit = if (m3e) fadeOut(tween(140)) else fadeOut(tween(140)) + scaleOut(targetScale = 0.8f, animationSpec = tween(140)),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    UpdateHintPill(lastPillLabel) { openUpdateDialog() }
                    Spacer(Modifier.height(6.dp))
                }
            }
            // material 主题：歌名/艺人与更新胶囊之间留出 25 物理像素（见 m3eTitleDrop）
            if (m3eTitleDrop > 0.dp) Spacer(Modifier.height(m3eTitleDrop))
            val (lineNow, lineArtist) = rememberPlayerLinePair(song)
            val textTop = titleTop + m3eTitleDrop
            val songTextColor = rememberPlayerTextColor(textTop + 9.dp, textTop + 27.dp)
            Box(Modifier.width(if (m3e) 112.dp else 100.dp), contentAlignment = Alignment.Center) {
                AnimatedPlayerLine(state = lineNow, staggered = false, label = "playerTitleSlide") { line ->
                    Text(
                        line.title,
                        fontSize = titleFontSize, fontWeight = FontWeight.Bold, color = songTextColor,
                        maxLines = 1,
                        modifier = Modifier
                            .fadingTitleMarquee()
                            .then(
                                if (line.id != Long.MIN_VALUE) Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    nav.navigateWithMotion(
                                        Routes.songBaikePage(line.id), NavMotionSpec(NavMotionKind.Pill),
                                    )
                                }
                                else Modifier
                            ),
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            // 艺人名可点：单艺人直达艺人主页，多艺人弹胶囊列表（见 ArtistPickerOverlay）；切歌晚 60ms 错层滑出
            AnimatedPlayerLine(state = lineArtist, staggered = true, label = "playerArtistSlide") { line ->
                Text(
                    line.artist,
                    textAlign = TextAlign.Center,
                    fontSize = artistFontSize, color = songTextColor, maxLines = 1,
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = 60.dp)
                        .then(
                            if (line.id != Long.MIN_VALUE) Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { openArtistPicker() }
                            else Modifier
                        ),
                )
            }
            val err = PlayerEngine.errorMsg
            if (err != null) {
                Spacer(Modifier.height(4.dp))
                Text(err, fontSize = 9.sp, color = PlayAccent, textAlign = TextAlign.Center)
            }
            
        }

        // 三键区（固定偏移，位于中上部，给弧形底栏让位）
        
        
        
        //   即「上一首/下一首按钮落在屏幕 x 轴上」；圆屏仍 88dp 不动。
        
        
        //   只放大左右两键（触摸区与图标同比），暂停键不动；m3e 走 M3ePlayerControlButton，不参与。
        val sideScale = if (m3e) 1f else 1.2f
        val transportPause = 68.dp * transportScale
        val transportTouch = 44.dp * transportScale * sideScale
        val transportIcon = 36.dp * transportScale * sideScale
        // UI 坐标系宽度恒为 233dp（见 screenUiScale）—— 长方形屏整组 ×1.3 且左右键再 ×1.2，
        // 三键 + 最小键距已接近满宽，所以按剩余空间反算键距并夹在 [2dp, 14dp×scale]：
        // 方屏 466×466 夹回 14dp，长方形屏自动收到 ~3.7dp，三键完整落在屏内、不被裁掉。
        val transportGap = ((uiW - transportPause - transportTouch * 2) / 2)
            .coerceIn(2.dp, 14.dp * transportScale)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = controlsTop),
        ) {
            if (m3e) {
                com.netmusiclite.ui.m3e.M3ePlayerControlButton(AppIcons.Prev, "上一首", { PlayerEngine.prev() })
            } else Pressable(onClick = { PlayerEngine.prev() }, modifier = Modifier.size(transportTouch)) {
                Icon(AppIcons.Next, contentDescription = "上一首", tint = PlayTextPrimary, modifier = Modifier.size(transportIcon).graphicsLayer { scaleX = -1f })
            }
            Spacer(Modifier.width(if (m3e) 15.5.dp else transportGap))
            PauseButton(playing = playing, song = song, scale = transportScale) { PlayerEngine.toggle() }
            Spacer(Modifier.width(if (m3e) 15.5.dp else transportGap))
            if (m3e) {
                com.netmusiclite.ui.m3e.M3ePlayerControlButton(AppIcons.Next, "下一首", { PlayerEngine.next() })
            } else Pressable(onClick = { PlayerEngine.next() }, modifier = Modifier.size(transportTouch)) {
                Icon(AppIcons.Next, contentDescription = "下一首", tint = PlayTextPrimary, modifier = Modifier.size(transportIcon))
            }
        }

        // 底部弧形三按钮
        ArcBottomBar(
            liked = song != null && PlayerEngine.isLiked(song.id),
            onLike = { song?.let { PlayerEngine.toggleLike(it) } },
            onVolume = {
                if (com.netmusiclite.data.DeviceCompat.useInAppVolume) {
                    // 非 ColorOS：自绘音量条（后续转冠 / 条上竖向拖动调节全走应用内，
                    // 见 onCrownForVolume 与 InAppVolume.VolumeBar）
                    com.netmusiclite.ui.components.InAppVolume.show()
                } else {

                    val am = ctx.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
                    am.adjustStreamVolume(
                        android.media.AudioManager.STREAM_MUSIC,
                        android.media.AudioManager.ADJUST_SAME,
                        android.media.AudioManager.FLAG_SHOW_UI,
                    )
                }
            },
            onMore = { nav.navigateWithMotion(Routes.MORE) },
        )

        // 多艺人选择浮层（压暗背景；右滑或点背景退回播放页）
        if (showArtistPicker) {
            ArtistPickerOverlay(
                artists = artistOptions,
                onPick = { id ->
                    showArtistPicker = false
                    nav.navigateWithMotion(
                        Routes.artistDetail(id), NavMotionSpec(NavMotionKind.Pill),
                    )
                },
                onDismiss = { showArtistPicker = false },
            )
        }

        // 旋转调节预览置于播放器最上层。
        com.netmusiclite.ui.components.PlayerSeekOverlayHost()

        // 更新弹窗（胶囊点开；下载/校验/安装全程共用 UpdateFlow 状态）
        val dialogInfo = updateInfo
        if (showUpdateDialog && dialogInfo != null) {
            UpdateAvailableDialog(
                info = dialogInfo,
                installedVersionName = installedVersionName,
                onStart = { UpdateFlow.start(ctx, dialogInfo) },
                onInstallNow = { UpdateFlow.installLocal(ctx) },
                onOpenPermission = { UpdateFlow.gotoInstallPermission(ctx) },
                onDismiss = { showUpdateDialog = false },
            )
        }
        if (!m3e && swipeRevealActive) {
            com.netmusiclite.ui.components.ClassicSwipeScrimOverlay(backFader)
        }
    }
}

@Composable
internal fun ArtistPickerOverlay(
    artists: List<ArtistItem>,
    onPick: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    
    OverlayBackHandler { onDismiss() }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(
                alpha = if (playLightTheme) 0.32f else 0.55f
            ))
            .pointerInput(Unit) {
                detectVerticalDragGestures { change, _ -> change.consume() }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onDismiss() },
        contentAlignment = Alignment.Center,
    ) {
        SwipeBackBox(onBack = { onDismiss(); true }) {
            
            //
            // 根因链（两套 SwipeBackBox 实现不同，见 Common.kt 的 isM3e 分支）：
            //  · 经典主题：SwipeBackBox = Box(fillMaxSize) → 内层 Box(graphicsLayer{…})，
            //    内层**没有尺寸修饰符**（wrap-content），在外层 Box 里按默认 TopStart 摆放；
            //  · m3e 主题：SwipeBackBox = Wear 的 SwipeToDismissBox（BasicSwipeToDismissBox；
            //    1.5.6 反汇编确认：根 Box 用 Alignment.TopStart，前景内容层是 fillMaxSize +
            //    graphicsLayer{scale/translationX} 的过渡层）。
            //  两套实现都不会把子内容垂直居中 ⇒ 本浮层的胶囊列一直从 **y=0** 起排（贴屏幕顶）。
            //  同样的贴顶在经典播放页落差不大（艺人名在 y≈44dp），但 m3e Horologist 播放页的
            //  艺人名在顶段**底对齐**（topH≈76.5dp，艺人名 y≈61~74dp），点击后菜单却出现在屏幕
            //  最上方 —— 用户看到的就是「二级菜单移位」。
            //
            // 修法：在 SwipeBackBox 的内容侧自带一层「全屏尺寸 + Center」的基准容器。
            //  位置只由屏幕尺寸决定，不依赖父容器的测量/对齐，也不依赖 m3e 转场缩放层的坐标
            //  ⇒ 经典主题 / m3e 主题 × 原有播放器 / Horologist 播放器 四个组合完全一致。
            //  该层不消费触摸（没有 pointerInput / clickable）：压暗层点击关闭与右滑关闭手势照旧，
            //  点胶囊进艺人主页也照旧。
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 40.dp),
                ) {
                    Text("查看艺人主页", fontSize = 9.sp, color = PlayTextSecondary)
                    artists.forEach { a ->
                        Text(
                            a.name,
                            fontSize = 12.sp,
                            color = PlayTextPrimary,
                            maxLines = 1,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(50))
                                // 跟随卡片材质（玻璃 / 黑色半透明）
                                .frostedGlass(RoundedCornerShape(50))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { onPick(a.id) }
                                .padding(horizontal = 18.dp, vertical = 12.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PauseButton(
    playing: Boolean,
    song: com.netmusiclite.data.Song?,
     
    scale: Float = 1f,
    onClick: () -> Unit,
) {
    if (com.netmusiclite.data.AppearancePrefs.isM3e) {
        com.netmusiclite.ui.m3e.M3ePlayerCoverButton(playing, song, onClick)
        return
    }
    var pressed by remember { mutableStateOf(false) }
    val s by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed) com.netmusiclite.ui.components.PressMotion.SCALE else 1f,
        animationSpec = com.netmusiclite.ui.components.PressMotion.spec(pressed),
        label = "pausePress",
    )
    Box(
        Modifier
            .graphicsLayer {
                scaleX = com.netmusiclite.ui.components.PressMotion.stretchX(s)
                scaleY = com.netmusiclite.ui.components.PressMotion.stretchY(s)
            }
            .pointerInput(onClick) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        try { tryAwaitRelease() } finally { pressed = false }
                    },
                    onTap = { onClick() },
                )
            }
            .holdSeek()
            .size(68.dp * scale)
            .clip(CircleShape)
            .border(3.dp * scale, Color.White.copy(alpha = 0.9f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        RotatingCover(song, 62.dp * scale, playing)
        // 暂停遮罩只在「真暂停」时出现：切歌加载间隙（loading=true）不闪暂停图标
        if (!playing && !PlayerEngine.loading) {
            // 对齐参考样式：暂停时封面暗化，白播放键浮于其上
            Box(
                Modifier.size(62.dp * scale).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.Play, contentDescription = "播放", tint = Color.White, modifier = Modifier.size(27.dp * scale))
            }
        }
    }
}

@Composable
private fun ArcBottomBar(
    liked: Boolean,
    onLike: () -> Unit,
    onVolume: () -> Unit,
    onMore: () -> Unit,
) {
    val m3e = com.netmusiclite.data.AppearancePrefs.isM3e
    val matchedCoverGlass = com.netmusiclite.ui.components.playerCoverGlassMatchesBackground()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cx = maxWidth / 2
        val cyc = maxHeight / 2
        
        //   弧带半径不再写死 88dp，而是**跟着屏幕弧度算**：外沿 = 屏半径 − 7dp，
        //   描边粗 40dp ⇒ 中心线半径 = 外沿 − 20dp。233dp 基准屏上 = 89.5dp（原来是 88），
        //   换到 198dp / 240dp 的表时同样贴着各自的表盘边走，不会浮在中间。
        val rBand = (minOf(maxWidth, maxHeight) / 2 - 7.dp - 20.dp).coerceAtLeast(60.dp)

        
        //   玻璃 = 白 10%（原来固定的那档，透出模糊底的观感）；
        //   黑色半透明 = 黑 45%（与 frostedGlass() 黑分支取同一档，全站观感一致）。
        
        //   —— 壁纸没在画（本页是取色/封面模糊底）时 frostedGlass 走「无图」分支，
        //   弧带也必须跟着走黑，不能还按「有壁纸」透白。
        

        val darkCoverGlass = !playLightTheme &&
            com.netmusiclite.ui.components.coverBlurSampleImage() != null
        val glassCard = m3e || (com.netmusiclite.data.BackgroundStore.cardGlass &&
            (com.netmusiclite.ui.components.wallpaperShown() || darkCoverGlass))
        
        val light = playLightTheme
        val arcBandColor: Color = when {
            
            //   m3e 走同一套弧形/直条胶囊与裸图标按钮（下方分支已合并），只是底材取 m3e 的
            //   glass 色（#1C1C1C）—— 默认主题那档「黑 45%」压在 m3e 的纯黑播放页上等于看不见胶囊。
            m3e -> Color.White.copy(alpha = 0.16f)
            
            //   取白 55% 与 frostedGlass() 的浅色分支同一档
            light -> Color.White.copy(alpha = 0.55f)
            glassCard -> Color.White.copy(alpha = 0.10f)
            else -> Color.Black.copy(alpha = 0.45f)
        }

        
        //  ① 圆屏：三键图标 26 → 19.5dp（缩小 25%），**触控盒仍留 44dp** 保证可点；
        //     图标圆心落在弧带中心线上，带高 40dp ⇒ 图标上下到胶囊边缘各留 10.25dp，
        //     两侧间距自动相等（不再是 44dp 盒压出胶囊外 2dp 的那版）。
        //  ② 方屏：在 +30% 基础上**再缩 15%**（净系数 1.105）——胶囊 140×53.04、触控盒 48.62dp、
        //     图标 21.55dp；三键横向步长同比，端头留白比例与放大前一致。
        //  ③ M3E 分支不动（34/20dp + 40×128dp），底边距屏底仍是 20 物理 px。
        val square = !isRoundScreen()
        val lift = with(LocalDensity.current) { 20f.toDp() }
        
        //   基准仍是圆屏值 48/70/44/19.5dp；方屏系数 = 原 1.3 × 0.85 = 1.105。
        //   胶囊、触控盒、图标、横向步长共用同一个系数，端头留白比例保持不变。
        val squareClassicScale = 1.105f
        val capH = when {
            m3e -> 40.dp
            square -> 48.dp * squareClassicScale
            else -> 48.dp
        }
        val capHalfLen = when {
            m3e -> 64.dp
            square -> 70.dp * squareClassicScale
            else -> 70.dp
        }
        val actionButtonSize = when {
            m3e -> 34.dp
            square -> 44.dp * squareClassicScale
            else -> 44.dp
        }
        val actionIconSize = when {
            m3e -> 20.dp
            square -> 19.5.dp * squareClassicScale
            else -> 19.5.dp
        }
        // 方屏三键横向散开比例：跟胶囊同一个系数
        val actionSpread = if (square && !m3e) squareClassicScale else 1f
        val squareBandCy = maxHeight - lift - capH / 2

        // 弧带局部 Canvas：宽 200dp 高 112dp，Canvas 顶 = 圆心（局部圆心 (100dp, 0)）。
        // 弧段 60°~120° 全在圆心下方：端帽顶圆心下 24dp、底点 108dp（+cap/余量 110dp），
        // 实际绘制像素 x ∈ [4, 196]、y ∈ [24, 110] 全在界内 —— Canvas 外的圆部分不产生任何像素。
        // （旧版 fillMaxSize 的全屏 RenderNode 即使只画一条弧，合成/重录也按整屏算）
        val bandW = 200.dp
        val bandH = 112.dp
        val bandCx = 100.dp
        val bandCy = 0.dp
        if (square) {
            // 方屏：水平 stadium 直胶囊（圆头粗线 = 两端半圆帽），底边距屏幕底边 lift
            Canvas(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = lift)
                    .width(capHalfLen * 2)
                    .height(capH),
            ) {
                val cy2 = size.height / 2f
                val glassPath = androidx.compose.ui.graphics.Path().apply {
                    addRoundRect(androidx.compose.ui.geometry.RoundRect(
                        androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height),
                        androidx.compose.ui.geometry.CornerRadius(size.height / 2f)))
                }
                val sampled = m3e && drawPlayerGaussianGlass(
                    Offset((maxWidth.toPx() - size.width) / 2f, maxHeight.toPx() - lift.toPx() - size.height),
                    Size(maxWidth.toPx(), maxHeight.toPx()), glassPath,
                    listOf(Offset(maxWidth.toPx() / 2f, maxHeight.toPx() - lift.toPx() - capH.toPx() / 2f)))
                if (!sampled) drawLine(
                    arcBandColor,
                    Offset(size.height / 2f, cy2), Offset(size.width - size.height / 2f, cy2),
                    size.height, StrokeCap.Round,
                )
                
                //   方屏直胶囊同样描边，颜色按胶囊所在位置的局部背景亮度反算（亮底深描边 / 暗底浅描边）。
                if (matchedCoverGlass) {
                    val capsuleShade = com.netmusiclite.ui.components.contrastShadeFor(
                        com.netmusiclite.ui.components.playerBackdropSrgbLuminanceAt(
                            maxWidth.toPx() / 2f,
                            maxHeight.toPx() - lift.toPx() - capH.toPx() / 2f,
                            maxWidth.toPx(), maxHeight.toPx(),
                        ),
                    )
                    drawPath(glassPath, capsuleShade.stroke, style = Stroke(1.5f))
                }
                // 上缘高光：对应弧版 taperedArc 的内缘高光（平头 + 两端渐隐），仅玻璃模式
                if (glassCard && !matchedCoverGlass) {
                    val hlLen = 71.dp.toPx()
                    val fade = 12.dp.toPx()
                    val x0 = (size.width - hlLen) / 2f
                    drawLine(
                        Brush.horizontalGradient(
                            0f to Color.Transparent,
                            fade / hlLen to Color.White.copy(alpha = 0.10f),
                            1f - fade / hlLen to Color.White.copy(alpha = 0.10f),
                            1f to Color.Transparent,
                            startX = x0, endX = x0 + hlLen,
                        ),
                        Offset(x0, 0.75.dp.toPx()), Offset(x0 + hlLen, 0.75.dp.toPx()),
                        1.5.dp.toPx(), StrokeCap.Butt,
                    )
                }
            }
        } else {
            Canvas(
                Modifier
                    .offset {
                        // Canvas 左上 = (圆心x − bandW/2, 圆心y + bandCy)：圆心 = 屏幕中心（与旧全屏版完全同位）
                        IntOffset(
                            ((maxWidth / 2) - bandW / 2).roundToPx(),
                            ((maxHeight / 2) + bandCy).roundToPx(),
                        )
                    }
                    .width(bandW)
                    .height(bandH),
            ) {
                val stroke = 40.dp.toPx()
                val r = rBand.toPx()
                val cX = bandCx.toPx()
                val cY = bandCy.toPx()
                val tl = Offset(cX - r, cY - r)
                fun taperedArc(radiusPx: Float, widthPx: Float, startDeg: Float, sweepDeg: Float, fadeDeg: Float, color: Color) {
                    val arcTopLeft = Offset(cX - radiusPx, cY - radiusPx)
                    val center = Offset(cX, cY)
                    val tip0 = startDeg / 360f
                    val full0 = (startDeg + fadeDeg) / 360f
                    val full1 = (startDeg + sweepDeg - fadeDeg) / 360f
                    val tip1 = (startDeg + sweepDeg) / 360f
                    val brush = Brush.sweepGradient(
                        0f to Color.Transparent,
                        tip0 to Color.Transparent,
                        full0 to color,
                        full1 to color,
                        tip1 to Color.Transparent,
                        1f to Color.Transparent,
                        center = center,
                    )
                    drawArc(
                        brush = brush, startAngle = startDeg, sweepAngle = sweepDeg, useCenter = false,
                        topLeft = arcTopLeft, size = Size(radiusPx * 2, radiusPx * 2),
                        style = Stroke(widthPx, cap = StrokeCap.Butt),
                    )
                }
                // 主体弧带：圆头胶囊（90°±30°）—— 颜色跟随卡片材质（见上方 arcBandColor）
                val androidArc = android.graphics.Path().apply {
                    addArc(android.graphics.RectF(tl.x, tl.y, tl.x + r * 2f, tl.y + r * 2f), 60f, 60f)
                }
                val filledArc = android.graphics.Path()
                android.graphics.Paint().apply {
                    style = android.graphics.Paint.Style.STROKE
                    strokeWidth = stroke
                    strokeCap = android.graphics.Paint.Cap.ROUND
                }.getFillPath(androidArc, filledArc)
                val sampled = m3e && drawPlayerGaussianGlass(
                    Offset((maxWidth.toPx() - bandW.toPx()) / 2f, maxHeight.toPx() / 2f + bandCy.toPx()),
                    Size(maxWidth.toPx(), maxHeight.toPx()), filledArc.asComposePath(),
                    // 弧带很宽（圆屏 60°~120°）：沿弧取 3 点平均，避免用单点亮度代表整条胶囊
                    listOf(70f, 90f, 110f).map { deg ->
                        val rad = Math.toRadians(deg.toDouble())
                        Offset(
                            maxWidth.toPx() / 2f + (r * cos(rad)).toFloat(),
                            maxHeight.toPx() / 2f + (r * sin(rad)).toFloat(),
                        )
                    })
                if (!sampled) drawArc(
                    color = arcBandColor,
                    startAngle = 60f, sweepAngle = 60f, useCenter = false,
                    topLeft = tl, size = Size(r * 2, r * 2),
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
                
                //   描边沿胶囊的实际轮廓（getFillPath 的外沿）画 1.5px；颜色按弧带位置的局部背景算。
                if (matchedCoverGlass) {
                    val capsuleShade = com.netmusiclite.ui.components.contrastShadeFor(
                        listOf(70f, 90f, 110f).map { deg ->
                            val rad = Math.toRadians(deg.toDouble())
                            com.netmusiclite.ui.components.playerBackdropSrgbLuminanceAt(
                                maxWidth.toPx() / 2f + (r * cos(rad)).toFloat(),
                                maxHeight.toPx() / 2f + (r * sin(rad)).toFloat(),
                                maxWidth.toPx(), maxHeight.toPx(),
                            )
                        }.average().toFloat(),
                    )
                    drawPath(filledArc.asComposePath(), capsuleShade.stroke, style = Stroke(1.5f))
                }
                // 胶囊上缘（内缘）高光：平头+两端渐隐，端头不再出现小台阶。
                // 只在玻璃模式下画 —— 黑色卡片上再压一道白色高光会立刻露馅。
                if (glassCard && !matchedCoverGlass) {
                    val rInner = r - stroke / 2 - 0.75.dp.toPx()
                    taperedArc(rInner, 1.5.dp.toPx(), 58f, 64f, 10f, Color.White.copy(alpha = 0.10f))
                }
            }
        }

        
        //   原横向步长（相邻圆心 x 差）= rBand·sin31°（方屏再 ×1.3），图标改小后留白太散；
        //   现在把「图标外沿之间的空隙」折半：步长 = 图标宽 + 原空隙/2。
        //   圆屏的 y 由弧带半径反解（x 收窄 ⇒ 沿弧自然下沉），仍严格贴在胶囊中线；
        //   方屏 y 恒为胶囊中线，只有 x 变。
        val classicStep = if (m3e) 0.dp else {
            val baseStep = rBand * sin(Math.toRadians(31.0)).toFloat() * actionSpread
            val gap = (baseStep - actionIconSize).coerceAtLeast(0.dp)
            actionIconSize + gap * 0.5f
        }
        val icons = listOf(
            if (liked) AppIcons.HeartFill else AppIcons.Heart,
            AppIcons.Volume,
            AppIcons.MoreDots,
        )
        val actions = listOf(onLike, onVolume, onMore)
        for (i in 0..2) {
            val x: androidx.compose.ui.unit.Dp
            val y: androidx.compose.ui.unit.Dp
            if (m3e) {
                val rad = Math.toRadians(listOf(-23f, 0f, 23f)[i].toDouble())
                x = cx + rBand * sin(rad).toFloat()
                y = if (square) squareBandCy else cyc + rBand * cos(rad).toFloat()
            } else {
                val dx = classicStep * (i - 1)
                x = cx + dx
                y = if (square) squareBandCy else {
                    // 弧带中心线：y = 圆心 + √(r² − dx²)
                    val r = rBand.value
                    val d = dx.value
                    cyc + kotlin.math.sqrt((r * r - d * d).coerceAtLeast(0f)).dp
                }
            }
            
            
            //   （方屏 25.35dp），触控盒保持 44dp（方屏 57.2dp）—— 点图标本体不会误触邻键。
            CircleIconButton(
                icons[i], "操作", actions[i],
                modifier = Modifier.offset {
                    IntOffset(
                        (x - actionButtonSize / 2).roundToPx(),
                        (y - actionButtonSize / 2).roundToPx(),
                    )
                },
                size = actionButtonSize, iconSize = actionIconSize,
                container = Color.Transparent,
                
                //   （SongAccent）—— 这两种风格页面底跟着歌走，心却跟壁纸 = 换歌时底变了、心没变。
                //   自定义风格（页面透壁纸）仍然跟壁纸（Accent），与页面底一致 ——
                //   与右缘进度弧 / 歌词墨色 / 长按进度条同一条规则。
                tint = if (icons[i] == AppIcons.HeartFill) {
                    if (com.netmusiclite.data.AppearancePrefs.playShowsWallpaper) PlayAccent
                    else PlaySongAccent
                } else PlayTextPrimary,
                navMotionKind = if (i == 2) NavMotionKind.Circle else null,
            )
        }
    }
}

 
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPlayerGaussianGlass(
    rootOffset: Offset,
    viewport: Size,
    mask: androidx.compose.ui.graphics.Path,
     
    samplePoints: List<Offset> = emptyList(),
): Boolean {
    if (com.netmusiclite.ui.components.playerCoverGlassMatchesBackground()) {
        
        //   按样本点的**局部**背景亮度反算 shade（渐变色封面上整图平均值会让局部只剩 2~6%）。
        val local = if (samplePoints.isEmpty()) {
            com.netmusiclite.ui.components.playerBackdropSrgbLuminance()
        } else {
            samplePoints.map {
                com.netmusiclite.ui.components.playerBackdropSrgbLuminanceAt(
                    it.x, it.y, viewport.width, viewport.height,
                )
            }.average().toFloat()
        }
        clipPath(mask) {
            drawRect(com.netmusiclite.ui.components.contrastShadeFor(local).fill)
        }
        return true
    }
    val image = com.netmusiclite.ui.components.coverBlurSampleImage() ?: return false
    if (viewport.width <= 0f || viewport.height <= 0f) return false
    val sx = image.width / viewport.width
    val sy = image.height / viewport.height
    val left = (rootOffset.x * sx).toInt().coerceIn(0, image.width - 1)
    val top = (rootOffset.y * sy).toInt().coerceIn(0, image.height - 1)
    val width = (size.width * sx).toInt().coerceIn(1, image.width - left)
    val height = (size.height * sy).toInt().coerceIn(1, image.height - top)
    clipPath(mask) {
        drawImage(image,
            srcOffset = IntOffset(left, top),
            srcSize = androidx.compose.ui.unit.IntSize(width, height),
            dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()))
        drawRect(Color.Black.copy(alpha = 0.2f))
        drawRect(Color.White.copy(alpha = 0.13f))
    }
    return true
}
