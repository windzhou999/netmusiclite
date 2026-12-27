@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.netmusiclite.ui.m3e

import com.netmusiclite.ui.components.holdSeek
import com.netmusiclite.ui.components.collapseSeekRing
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import com.netmusiclite.ui.screens.player.AnimatedPlayerLine
import com.netmusiclite.ui.screens.player.rememberPlayerLinePair
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import com.netmusiclite.ui.components.fadingTitleMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.pillStar
import androidx.graphics.shapes.toPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.netmusiclite.ui.components.WatchLoading
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.google.android.horologist.media.ui.material3.components.ButtonGroupLayout
import com.google.android.horologist.media.ui.material3.components.ButtonGroupLayoutDefaults
import com.google.android.horologist.media.ui.material3.components.animated.AnimatedSeekToNextButton
import com.google.android.horologist.media.ui.material3.components.animated.AnimatedSeekToPreviousButton
import com.netmusiclite.data.AppearancePrefs
import com.netmusiclite.data.ArtistItem
import com.netmusiclite.data.CrashLogger
import com.netmusiclite.data.DeviceCompat
import com.netmusiclite.data.MusicGateway
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.SleepMode
import com.netmusiclite.data.SleepTimer
import com.netmusiclite.ui.components.InAppVolume
import com.netmusiclite.ui.components.AppBackground
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.components.PlayerSeekOverlayHost
import com.netmusiclite.ui.components.RotaryScope
import com.netmusiclite.ui.components.UpdateAvailableDialog
import com.netmusiclite.ui.components.UpdateHintPill
import com.netmusiclite.ui.components.frostedGlass
import com.netmusiclite.ui.components.installedVersionNameOf
import com.netmusiclite.ui.components.isRoundScreen
import com.netmusiclite.ui.components.playerCoverGlassMatchesBackground
import com.netmusiclite.ui.components.pressStretch
import com.netmusiclite.ui.components.rememberStableVisibility
import com.netmusiclite.ui.components.rememberPlayerTextColor
import com.netmusiclite.ui.components.rotaryCustom
import com.netmusiclite.ui.components.screenHeightUiDp
import com.netmusiclite.ui.theme.DESIGN_SCREEN_DP
import com.netmusiclite.ui.components.updatePillLabel
import com.netmusiclite.ui.nav.NavMotionKind
import com.netmusiclite.ui.nav.NavMotionSpec
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.nav.SystemBackRouter
import com.netmusiclite.ui.nav.navigateWithMotion
import com.netmusiclite.ui.screens.player.ArtistPickerOverlay
import com.netmusiclite.ui.screens.player.SleepCountdownLabel
import com.netmusiclite.update.UpdateChecker
import com.netmusiclite.update.UpdateFlow
import com.netmusiclite.update.UpdatePrompt
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// 切歌标题/歌手动画快照与 AnimatedPlayerLine 已抽至 PlayerScreen.kt 共用，双主题同源。

private const val PLAYER_PRESS_SCALE = 0.86f

// Horologist 按整屏高度算四边留白。手机的上下留白之和可能超过 80dp 的按钮行。
@Composable
private fun skipButtonPadding(isLeftButton: Boolean): PaddingValues {
    val padding = ButtonGroupLayoutDefaults.getSideButtonsPadding(isLeftButton)
    val height = LocalConfiguration.current.screenHeightDp
    if (height <= DESIGN_SCREEN_DP) return padding
    val ratio = DESIGN_SCREEN_DP / height
    val direction = LocalLayoutDirection.current
    return PaddingValues.Absolute(
        left = padding.calculateLeftPadding(direction) * ratio,
        right = padding.calculateRightPadding(direction) * ratio,
        top = padding.calculateTopPadding() * ratio,
        bottom = padding.calculateBottomPadding() * ratio,
    )
}

@Composable
fun M3eHorologistPlayer(nav: NavHostController) {
    remember { CrashLogger.step("m3e horologist player compose") }
    val song = PlayerEngine.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    
    //   两行错开一点」）：两行各自一个 AnimatedContent —— 旧行向左滑出、新行从右弹入，
    //   弹入用低阻尼 spring（会过冲再回弹）。艺人行的目标状态晚 [PLAYER_LINE_STAGGER_MS]
    //   更新，形成标题先走、艺人错层跟上的节奏。
    
    //   方向在**歌曲 id 变化的那一刻**从 PlayerEngine.skipDirection 取快照（与封面滑动同一
    //   来源），存进 targetState 随 AnimatedContent 一起走。不能等到 transitionSpec 执行时
    //   再读 skipDirection —— 连续快按时下一次按键会先改掉它，正在排队的艺人行（晚 60ms）
    //   会拿到错的方向。
    val (lineNow, lineArtist) = rememberPlayerLinePair(song)

    // ---- 多艺人选择浮层（与 PlayerScreenContent.openArtistPicker 同源逻辑）----
    var showArtistPicker by remember { mutableStateOf(false) }
    var artistOptions by remember { mutableStateOf<List<ArtistItem>>(emptyList()) }

    fun openArtistPicker() {
        val s = song ?: return
        if (s.id <= 0) return // 本地歌曲无艺人主页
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

    // ---- 更新胶囊（同一版本只弹一次、点一次即消失；逻辑与 PlayerScreenContent 同源）----
    val updateInfo by UpdateChecker.available.collectAsState()
    val updateFlowState by UpdateFlow.state.collectAsState()
    var showUpdateDialog by remember { mutableStateOf(false) }
    var pillClicked by remember { mutableStateOf(false) }
    val pillCode = updateInfo?.versionCode
    fun openUpdateDialog() {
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

    // ---- 表冠音量（与 PlayerScreenContent.onCrownForVolume 同源逻辑，勿单独改方向）----
    // 误触宽量：400ms 窗口内累计增量 ≥96px 才唤出系统音量面板；非 ColorOS 走应用内音量条。
    var volAccum by remember { mutableStateOf(0f) }
    var volAccumAt by remember { mutableStateOf(0L) }
    var volFiredAt by remember { mutableStateOf(0L) }
    val hwDetentPx = remember(ctx) {
        com.netmusiclite.ui.components.wheelScalePx(ctx).coerceAtLeast(1f)
    }
    var volEnterAccum by remember { mutableStateOf(0f) }
    var volEnterAt by remember { mutableStateOf(0L) }
    fun onCrownForVolume(delta: Float) {
        if (com.netmusiclite.ui.components.seekWithCrown(delta, hwDetentPx)) return
        
        //   关掉后播放页转表冠不再调音量，事件在此消费掉、不冒泡。
        if (com.netmusiclite.data.CrownVolumePrefs.disabled) return
        // 方向已在 MainActivity.onGenericMotionEvent 统一归一化，这里直接消费、**不要取反**
        if (DeviceCompat.useInAppVolume) {
            val pxFullRange = hwDetentPx * InAppVolume.CROWN_DETENTS_FULL_RANGE
            if (!InAppVolume.visible) {
                val now = android.os.SystemClock.elapsedRealtime()
                if (now - volEnterAt > InAppVolume.ENTER_IDLE_MS) volEnterAccum = 0f
                volEnterAt = now
                volEnterAccum += delta
                if (abs(volEnterAccum) < hwDetentPx * InAppVolume.ENTER_DETENTS) return
                val carry = volEnterAccum
                volEnterAccum = 0f
                InAppVolume.enter(carry / pxFullRange)
            } else {
                InAppVolume.nudge(delta / pxFullRange)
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

    // ---- 表冠焦点（Wear OS 规范：页面根持焦点，rotaryCustom 才拿得到表冠增量）----
    val volFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { volFocus.requestFocus() } }

    // ---- 栈底播放页的系统返回（与原有播放页同语义：前进导航到主页，装成返回）----
    // m3e 的 SwipeDismissableNavHost 在 PLAYER 上面恒垫着 HOME，正常路径走 popBackStack；
    // 这里注册兜底，保证「系统 back 落到栈底播放页」时与原有播放页行为一致。
    val rootExit by rememberUpdatedState {
        nav.navigateWithMotion(Routes.HOME, NavMotionSpec(NavMotionKind.Slide))
    }
    DisposableEffect(Unit) {
        SystemBackRouter.playerRootExit = { rootExit() }
        onDispose { SystemBackRouter.playerRootExit = null }
    }

    // ---- 底部三操作的音量入口（与 PlayerScreenContent.ArcBottomBar 的 onVolume 同源）----
    fun openVolumePanel() {
        if (DeviceCompat.useInAppVolume) {
            InAppVolume.show()
        } else {
            val am = ctx.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
            am.adjustStreamVolume(
                android.media.AudioManager.STREAM_MUSIC,
                android.media.AudioManager.ADJUST_SAME,
                android.media.AudioManager.FLAG_SHOW_UI,
            )
        }
    }

    
    //  · 中段高 80dp —— 恰好容纳「扇贝键 62dp + 外圈进度弧」的 80dp 控制盒；中段中心 = 屏高中线；
    //  · 顶段高 = max(68dp, (屏高 − 中段)/2)；顶段内容底对齐（下留 2dp）；
    //  · 底段 = 剩余空间（weight 1）。
    
    //  底段中心 194.75dp —— 233dp 圆屏在该处的**包围盒**可用宽只有 ~174dp，但胶囊两端是半圆、
    //  角落为空，按真实轮廓校验后整行只需上移 10dp（落在 y≈184.75dp，见底段调用点注释的
    //  胶囊端圆心算法）。所有 dp 常量都是「UI 坐标系」值（AppTheme 已按屏宽等比缩放 density，
    //  UI 坐标恒为 233dp）。
    val uiH = screenHeightUiDp()
    val middleH = 80.dp
    val topH = maxOf(68.dp, (uiH - middleH) / 2f)
    // 方屏没有圆弧裁切：底段胶囊行保持居中，不做上移。
    val squareScreen = !isRoundScreen()

    Box(
        Modifier
            .fillMaxSize()
            // 表冠焦点：页面根持有焦点，rotaryCustom 才拿得到事件（同原有播放页）
            .focusRequester(volFocus)
            .focusable()
            // 左划进歌词：只声明左划，右滑返回仍归 SwipeDismissableNavHost（本页不吞右滑）
            .m3eSwipeLeft { nav.navigateWithMotion(Routes.LYRICS, NavMotionSpec(NavMotionKind.Slide)) }
            .pointerInputComments(nav)
            // 表冠：累计超过误触宽量唤出音量面板 / 非 ColorOS 直接调音量（Volume 通道方向）
            .rotaryCustom(
                scope = RotaryScope.Volume,
                onDelta = { onCrownForVolume(it) },
            ),
    ) {
        // 背景层：纯黑背景 = 纯黑；取色背景 = 歌曲环境色。与原有 m3e 播放页同一底色实现。
        AppBackground(route = Routes.PLAYER, prepareResources = false)

        // 睡眠定时倒计时（独立子组合，倒计时跳动不触发整页重组）
        HorologistSleepOverlay(Modifier.align(Alignment.TopEnd))

        // ================= 三段式主体 =================
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {

            // ---------- ① 顶段：media info（文字，不显示封面），内容底对齐 ----------
            Box(
                Modifier
                    .fillMaxWidth()
                    .requiredHeight(topH)
                    .padding(bottom = 2.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // 更新胶囊：与原播放页一样放在标题上方；仅「发现新版本」时出现
                    val pillShown = pillCode != null && updateFlowState is UpdateFlow.State.Idle && !pillClicked
                    LaunchedEffect(pillShown, pillCode) {
                        
                        //   pillCode != null，再写 `pillShown && pillCode != null` 会被报
                        //   "Condition is always 'true'"。先取非空值、再判 pillShown —— 行为完全等价。
                        val code = pillCode ?: return@LaunchedEffect
                        if (pillShown) UpdatePrompt.markShown(ctx, code)
                    }
                    val pillLabel = if (pillShown && UpdatePrompt.visible(ctx, pillCode ?: 0)) {
                        updatePillLabel(updateInfo?.versionName)
                    } else null
                    var lastPillLabel by remember { mutableStateOf("") }
                    if (pillLabel != null && pillLabel != lastPillLabel) lastPillLabel = pillLabel
                    
                    val pillVisible = rememberStableVisibility(pillLabel != null)
                    AnimatedVisibility(
                        visible = pillVisible,
                        enter = fadeIn(tween(200)),
                        exit = fadeOut(tween(140)),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            UpdateHintPill(lastPillLabel) { openUpdateDialog() }
                            Spacer(Modifier.height(4.dp))
                        }
                    }
                    
                    
                    //   上一首左右镜像（方向随歌曲快照，见 lineDir）。
                    
                    //   弹入阻尼 0.45→0.72（过冲从 ~20% 行程收到 ~5%），行程 1→0.6 屏宽；
                    //   既保留一下回弹，又不会把 150dp 行框里的字甩出去被裁。
                    val songTextColor = rememberPlayerTextColor(topH - 29.dp, topH - 11.dp)
                    Box(Modifier.width(150.dp), contentAlignment = Alignment.Center) {
                        AnimatedPlayerLine(state = lineNow, staggered = false, label = "playerTitleSlide") { line ->
                            Text(
                                line.title,
                                fontSize = 15.4.sp,
                                fontWeight = FontWeight.Bold,
                                color = songTextColor,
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
                                        } else Modifier
                                    ),
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    
                    
                    //   弹入同样收敛为阻尼 0.75 / 行程 0.6 屏宽（见标题行的说明）
                    AnimatedPlayerLine(state = lineArtist, staggered = true, label = "playerArtistSlide") { line ->
                        Text(
                            line.artist,
                            textAlign = TextAlign.Center,
                            fontSize = 9.9.sp,
                            color = songTextColor,
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth()
                                .padding(horizontal = 50.dp)
                                .then(
                                    if (line.id != Long.MIN_VALUE) Modifier.clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) { openArtistPicker() }
                                    else Modifier
                                ),
                        )
                    }
                    // 播放错误提示（原播放页同款位置：艺人下方）
                    val err = PlayerEngine.errorMsg
                    if (err != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            err,
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            // ---------- ② 中段：三控制键（Horologist 原生动效上一首 / 扇贝播放键 + 外圈短弧进度 / 原生动效下一首）----------
            Box(
                Modifier
                    .fillMaxWidth()
                    .requiredHeight(middleH),
                contentAlignment = Alignment.Center,
            ) {
                val leftButtonPadding = skipButtonPadding(isLeftButton = true)
                val rightButtonPadding = skipButtonPadding(isLeftButton = false)
                ButtonGroupLayout(
                    modifier = Modifier.fillMaxWidth(),
                    leftButton = {
                        AnimatedSeekToPreviousButton(
                            modifier = Modifier.weight(1f).animateWidth(it).fillMaxSize(),
                            onClick = { PlayerEngine.prev() },
                            interactionSource = it,
                            buttonPadding = leftButtonPadding,
                        )
                    },
                    middleButton = {
                        Box(
                            Modifier
                                .weight(0.5f)
                                .minWidth(80.dp)
                                .animateWidth(it)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.Center,
                        ) {
                            HorologistPlayPauseButton(
                                interactionSource = it,
                                onToggle = { PlayerEngine.toggle() },
                            )
                        }
                    },
                    rightButton = {
                        AnimatedSeekToNextButton(
                            modifier = Modifier.weight(1f).animateWidth(it).fillMaxSize(),
                            onClick = { PlayerEngine.next() },
                            interactionSource = it,
                            buttonPadding = rightButtonPadding,
                        )
                    },
                )
            }

            // ---------- ③ 底段：次级操作行（喜欢 / 音量 / 更多），胶囊按钮 ----------
            Box(
                Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                HorologistBottomRow(
                    song = song,
                    squareScreen = squareScreen,
                    onOpenVolume = { openVolumePanel() },
                    onOpenMore = { nav.navigateWithMotion(Routes.MORE) },
                )
            }
        }

        // 多艺人选择浮层（复用原有播放页组件：压暗背景 + 玻璃胶囊 + 右滑/点背景关闭）
        
        //   由 ArtistPickerOverlay 自己的「全屏 + Center」层保证（根因见该函数内注释）。
        //   ⚠ 本调用点必须保持现在的"直接挂在播放页根 Box 下"—— 不要再给它套
        //   padding / offset / graphicsLayer / Column 之类的父级布局或变换，
        
        if (showArtistPicker) {
            ArtistPickerOverlay(
                artists = artistOptions,
                onPick = { id ->
                    showArtistPicker = false
                    nav.navigateWithMotion(Routes.artistDetail(id), NavMotionSpec(NavMotionKind.Pill))
                },
                onDismiss = { showArtistPicker = false },
            )
        }

        // 长按播放/暂停键唤出的旋转进度预览：必须挂在播放页根 Box 内（本页最后一个普通层）
        PlayerSeekOverlayHost()

        // 更新弹窗（胶囊点开；下载/校验/安装全程共用 UpdateFlow 状态）
        val dialogInfo = updateInfo
        if (showUpdateDialog && dialogInfo != null) {
            val installedVersionName = remember(ctx) { installedVersionNameOf(ctx) }
            UpdateAvailableDialog(
                info = dialogInfo,
                installedVersionName = installedVersionName,
                onStart = { UpdateFlow.start(ctx, dialogInfo) },
                onInstallNow = { UpdateFlow.installLocal(ctx) },
                onOpenPermission = { UpdateFlow.gotoInstallPermission(ctx) },
                onDismiss = { showUpdateDialog = false },
            )
        }
    }
}

private fun Modifier.pointerInputComments(nav: NavHostController): Modifier =
    this.then(
        Modifier.pointerInput(Unit) {
            var totalY = 0f
            detectVerticalDragGestures(
                onDragStart = { totalY = 0f },
                onDragEnd = {
                    val cur = PlayerEngine.current
                    if (totalY > 70.dp.toPx() && cur != null) {
                        // 下滑进评论：竖向滑动来源（与原有播放页相同的 SlideV 转场）
                        nav.navigateWithMotion(
                            Routes.comments(cur.id), NavMotionSpec(NavMotionKind.SlideV),
                        )
                    }
                },
            ) { change, amount ->
                change.consume()
                totalY += amount
            }
        },
    )

@Composable
private fun HorologistPillButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    
    val iconTint by animateColorAsState(tint, tween(320), label = "pillBtnInk")
    val shape = RoundedCornerShape(50)
    val scheme = MaterialTheme.colorScheme
    
    val frosted = playerCoverGlassMatchesBackground()
    val pill = Modifier
        .size(width = 52.dp, height = 40.dp)
        .pressStretch(scaleTo = PLAYER_PRESS_SCALE)
        .clip(shape)
    val surface = if (frosted) {

        pill.frostedGlass(shape, forceGlass = true, blackVeil = true)
            .background(PILL_FROST_BLACK)
            .border(PILL_EDGE_DP.dp, scheme.onSurface.copy(alpha = 0.16f), shape)
    } else {
        // 谷歌原生灰色 tonal 钮：实底容器 + 无描边（与 Wear M3 FilledTonalIconButton 同材质）
        pill.background(scheme.surfaceContainerHigh)
    }
    Box(
        modifier = surface.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            role = Role.Button,
            onClick = onClick,
        ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, Modifier.size(22.dp), tint = iconTint)
    }
}

private val PILL_FROST_BLACK = Color(0x52000000)

 
private const val PILL_EDGE_DP = 0.78f

private fun scallopRingPath(
    outerRadius: Float,
    corner: Float,
    center: Offset,
    innerRatio: Float = 0.8f,
): android.graphics.Path {
    val path = android.graphics.Path()
    if (innerRatio >= 0.999f) {
        // 形变的「圆」端：正圆（与 ScallopShape 同一口径，理由见 HorologistScallop.kt）
        path.addCircle(center.x, center.y, outerRadius, android.graphics.Path.Direction.CW)
        return path
    }
    val polygon = RoundedPolygon.pillStar(
        width = outerRadius,
        height = outerRadius,
        numVerticesPerRadius = 10,
        innerRadiusRatio = innerRatio,
        rounding = CornerRounding(corner),
        centerX = 0f,
        centerY = 0f,
    )
    val polygonPath = polygon.toPath()
    android.graphics.Matrix().apply {
        setTranslate(center.x, center.y)
        polygonPath.transform(this)
    }
    return polygonPath
}

private fun topLengthOn(
    measure: android.graphics.PathMeasure,
    total: Float,
    centerX: Float,
): Float {
    if (total <= 0f) return 0f
    val pos = FloatArray(2)
    fun signedX(d: Float): Float {
        measure.getPosTan(d.coerceIn(0f, total), pos, null)
        return pos[0] - centerX
    }
    fun yAt(d: Float): Float {
        measure.getPosTan(d.coerceIn(0f, total), pos, null)
        return pos[1]
    }
    var best = 0f
    var bestY = Float.MAX_VALUE
    var prevD = 0f
    var prevS = signedX(0f)
    var d = 0f
    // 10 瓣星形每瓣弧长约 45px，粗扫 12f 即可稳捕竖直中轴交点，JNI 调用量降为原来的 1/6，
    // 再经 14 次二分收敛到亚像素（与 step=2f 精度完全一致）。
    val step = 12f
    while (true) {
        d += step
        val at = if (d > total) total else d
        val s = signedX(at)
        if (prevS == 0f || (prevS < 0f) != (s < 0f)) {
            // 二分细化：x 在中轴交点附近是单调穿过的，14 次足够到亚像素
            var lo = prevD
            var hi = at
            var loS = prevS
            repeat(14) {
                val mid = (lo + hi) * 0.5f
                val ms = signedX(mid)
                if ((loS < 0f) == (ms < 0f)) {
                    lo = mid
                    loS = ms
                } else {
                    hi = mid
                }
            }
            val cross = (lo + hi) * 0.5f
            val y = yAt(cross)
            if (y < bestY) {
                bestY = y
                best = cross
            }
        }
        if (at >= total) break
        prevD = at
        prevS = s
    }
    return if (bestY == Float.MAX_VALUE) 0f else best % total
}

private class CachedRingGeometry(
    val ringCompose: androidx.compose.ui.graphics.Path,
    val measure: android.graphics.PathMeasure,
    val total: Float,
    val startLen: Float,
)

private data class RingCacheKey(
    val outerBits: Int,
    val cornerBits: Int,
    val centerXBits: Int,
    val centerYBits: Int,
    val isCircle: Boolean,
)

private val ringGeometryCache = java.util.concurrent.ConcurrentHashMap<RingCacheKey, CachedRingGeometry>()

private fun obtainRingGeometry(
    outerRadius: Float,
    corner: Float,
    center: Offset,
    innerRatio: Float,
): CachedRingGeometry {
    val isCircle = innerRatio >= 0.999f
    val cacheable = isCircle || abs(innerRatio - 0.8f) < 0.001f
    if (cacheable) {
        val key = RingCacheKey(
            outerBits = outerRadius.toBits(),
            cornerBits = corner.toBits(),
            centerXBits = center.x.toBits(),
            centerYBits = center.y.toBits(),
            isCircle = isCircle,
        )
        ringGeometryCache[key]?.let { return it }
        val built = buildRingGeometry(outerRadius, corner, center, innerRatio)
        if (ringGeometryCache.size < 8) {
            ringGeometryCache[key] = built
        }
        return built
    }
    return buildRingGeometry(outerRadius, corner, center, innerRatio)
}

private fun buildRingGeometry(
    outerRadius: Float,
    corner: Float,
    center: Offset,
    innerRatio: Float,
): CachedRingGeometry {
    val ring = scallopRingPath(outerRadius, corner, center, innerRatio)
    val measure = android.graphics.PathMeasure(ring, false)
    val total = measure.length
    val startLen = topLengthOn(measure, total, center.x)
    return CachedRingGeometry(
        ringCompose = ring.asComposePath(),
        measure = measure,
        total = total,
        startLen = startLen,
    )
}

internal fun prewarmHorologistPlayerAssets(
    context: android.content.Context,
    density: androidx.compose.ui.unit.Density,
) {
    if (android.os.Build.VERSION.SDK_INT < 26 || AppearancePrefs.lowPerformanceMode) return
    val appCtx = context.applicationContext
    // LottieCompositionFactory.fromAsset 内部自动在后台线程池解码并写入 LottieCompositionCache
    runCatching {
        com.airbnb.lottie.LottieCompositionFactory.fromAsset(appCtx, "lottie/M3Next.json")
    }
    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
        runCatching {
            ScallopShape.prewarmDefault(density)
            val boxPx = with(density) { 80.dp.toPx() }
            val ringOuter = with(density) { 34.5.dp.toPx() } * 1.05f + 4f
            val buttonOuter = with(density) { 31.dp.toPx() }
            val corner = with(density) { 12.dp.toPx() } * (ringOuter / buttonOuter)
            obtainRingGeometry(
                outerRadius = ringOuter,
                corner = corner,
                center = Offset(boxPx / 2f, boxPx / 2f),
                innerRatio = 0.8f,
            )
        }
    }
}

private fun fillProgressSegment(
    measure: android.graphics.PathMeasure,
    start: Float,
    total: Float,
    progress: Float,
    out: android.graphics.Path,
    tail: android.graphics.Path,
): Boolean {
    out.rewind()
    val len = total * progress
    if (len <= 0f || total <= 0f) return false
    val end = start + len
    if (end <= total) {
        measure.getSegment(start, end, out, true)
    } else {
        measure.getSegment(start, total, out, true)
        tail.rewind()
        measure.getSegment(0f, end - total, tail, true)
        out.addPath(tail)
    }
    return !out.isEmpty
}

@Composable
private fun HorologistSleepOverlay(modifier: Modifier) {
    if (SleepTimer.mode != SleepMode.OFF) {
        SleepCountdownLabel(
            fontSize = 9.sp,
            modifier = modifier.padding(top = 14.dp, end = 16.dp),
        )
    }
}

@Composable
private fun HorologistBottomRow(
    song: com.netmusiclite.data.Song?,
    squareScreen: Boolean,
    onOpenVolume: () -> Unit,
    onOpenMore: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val liked = song != null && PlayerEngine.isLiked(song.id)
    Row(
        modifier = if (squareScreen) Modifier else Modifier.offset(y = (-10).dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HorologistPillButton(
            icon = if (liked) AppIcons.HeartFill else AppIcons.Heart,
            description = "喜欢",
            tint = if (liked) scheme.primary else scheme.onSurface,
            onClick = { song?.let { PlayerEngine.toggleLike(it) } },
        )
        HorologistPillButton(
            icon = AppIcons.Volume,
            description = "音量",
            onClick = onOpenVolume,
        )
        HorologistPillButton(
            icon = AppIcons.MoreDots,
            description = "更多",
            onClick = onOpenMore,
        )
    }
}

@Composable
private fun HorologistPlayPauseButton(
    interactionSource: MutableInteractionSource,
    onToggle: () -> Unit,
) {
    val playing = PlayerEngine.isPlaying
    val scheme = MaterialTheme.colorScheme
    
    //   形态用 pillStar 的 innerRadiusRatio 表示 —— 1.0 = 正圆、0.8 = 10 瓣扇贝，
    //   在两者之间做 380ms 的数值过渡，形状本身就是参数的连续函数，所以过渡天然无跳变。
    //   · 开关（设置 → 低性能设置）：关闭时恒为扇贝，即 1.6.7 及之前的观感；
    //   · loading 也按「波浪」处理 —— 切歌/缓冲时 PlayerEngine 会把 isPlaying 短暂压成
    //     false（见下方 ringRotation 注释的 ①），若跟着收圆，切歌会出现「圆→波浪→圆」抽动。
    val morphEnabled = !AppearancePrefs.lowPerformanceMode && AppearancePrefs.pauseButtonMorph
    val wavyTarget = if (!morphEnabled || playing || PlayerEngine.loading) 1f else 0f
    val wavy by animateFloatAsState(
        targetValue = wavyTarget,
        animationSpec = tween(380, easing = FastOutSlowInEasing),
        label = "pauseBtnMorph",
    )
    val innerRatio = 1f - 0.2f * wavy
    val scallopShape = remember(innerRatio) { ScallopShape(innerRadiusRatio = innerRatio) }
    
    //   花瓣实底 / 图标 / 外圈轨道与进度都随动态取色 320ms 淡入新色。
    
    //   避免 320ms 颜色渐变期间逐帧触发 drawWithCache 重建波浪环几何与整块按钮重组。
    val playBgState = animateColorAsState(scheme.primary, tween(320), label = "playBtnBg")
    val playInk by animateColorAsState(scheme.onPrimary, tween(320), label = "playBtnInk")
    val ringTrackColorState = animateColorAsState(
        scheme.onSurface.copy(alpha = 0.12f), tween(320), label = "ringTrack",
    )
    val ringProgressColorState = animateColorAsState(scheme.onSecondaryContainer, tween(320), label = "ringProgress")
    
    //   暂停时冻结在当前相位（库同款表现）；每圈 6s 匀速。
    //
    
    //   【旧实现】
    //     val ringRotation = remember { Animatable(0f) }
    //     LaunchedEffect(playing) {
    //         if (!playing) return@LaunchedEffect
    //         while (true) {
    //             ringRotation.animateTo(1f, tween(6000, easing = LinearEasing))
    //             ringRotation.snapTo(0f)
    //         }
    //     }
    //   【根因】
    //     ① `tween(6000)` 的语义是「从**当前值**走到 1 一共用 6000ms」，不是「一圈 6000ms」。
    //        而切歌时 PlayerEngine 会先把播放态按下去：PlayerEngine.kt:189-190
    //        `loading = true; isPlaying = false`（缓冲/加载完成才回到 true）。本页的 playing
    //        直接取 PlayerEngine.isPlaying（见本文件 M3eHorologistPlayer 顶部），于是
    //        LaunchedEffect(playing) 在切歌瞬间被取消、加载完成后以 playing=true 重启。
    //        重启后 animateTo 从当前相位 X 出发，却仍被分配整整 6000ms ——
    //        角速度变成原来的 (1−X) 倍（相位越靠后越慢，接近完整一圈时几乎停住），
    //        要等这一轮走完 snapTo(0) 才恢复正常。缓冲期 onIsPlayingChanged 的抖动每抖一次再掉一档
    //        —— 这就是用户看到的「点下一首后转速掉下来、越用越慢」。
    //     ② 暂停分支直接 return 会让协程停住、相位冻结；恢复时又从头重启一次，
    //        还有一次角速度突变（观感「卡一下再慢转」）。
    //   【新驱动：累计播放时长定相位】
    //     相位 = (累计「该转」的墙钟纳秒 mod 6000ms) / 6000ms，每帧写一次 state。
    //     · 转速恒为 1 圈 / 6s，与协程重启、组合重建、切歌、缓冲抖动**完全无关**；
    //     · 相位是时间基的，不存在「用剩余路程补满 6 秒」的归一化，切歌不跳相位；
    //     · 「该转」= playing || PlayerEngine.loading：切歌/缓冲期间 isPlaying 短暂为 false
    
    //     · 暂停时降到 100ms 轮询（不逐帧空转，与 RotatingCover 的省电口径一致）；
    //       播放中本来就必须逐帧重绘这一圈（旧 animateTo 同样逐帧），开销不变。
    //     单帧增量钳到 100ms：掉帧 / 从后台回来时不会一次跳过大半圈。
    val playingNow = rememberUpdatedState(playing)
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var isStarted by remember(lifecycleOwner) {
        mutableStateOf(
            lifecycleOwner.lifecycle.currentState.isAtLeast(
                androidx.lifecycle.Lifecycle.State.STARTED,
            ),
        )
    }
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_START -> isStarted = true
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> isStarted = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val isWindowFocused = LocalWindowInfo.current.isWindowFocused
    val activeNow = rememberUpdatedState(isStarted && isWindowFocused)
    val ringRotation = remember { mutableFloatStateOf(0f) }
    val lowPerformance = AppearancePrefs.lowPerformanceMode
    LaunchedEffect(lowPerformance) {
        if (lowPerformance) {
            ringRotation.floatValue = 0f
            return@LaunchedEffect
        }
        val periodNanos = 6_000_000_000L // 一圈 6s（维持 60fps 逐帧驱动）
        var accumulatedNanos = 0L
        var lastFrameNanos = withFrameNanos { it }
        while (true) {
            if (!activeNow.value || (!playingNow.value && !PlayerEngine.loading)) {
                // 暂停、退后台或窗口失焦：冻结相位，低频等待恢复
                delay(100)
                lastFrameNanos = withFrameNanos { it }
                continue
            }
            withFrameNanos { now ->
                val delta = (now - lastFrameNanos).coerceIn(0L, 100_000_000L)
                lastFrameNanos = now
                accumulatedNanos = (accumulatedNanos + delta) % periodNanos
                ringRotation.floatValue = accumulatedNanos.toFloat() / periodNanos
            }
        }
    }
    Box(Modifier.size(80.dp), contentAlignment = Alignment.Center) {
        
        //   旧实现是**正圆**环（半径 34.5dp）—— 按钮是 10 瓣扇贝（外接 31dp、瓣谷 24.8dp），
        //   正圆只在瓣尖处贴（3.5dp），瓣谷处空出 9.7dp，看上去就是「一圈圆的套在花瓣上、不贴」。
        //   现在轨道与进度都用**同一颗 pillStar**（同 10 瓣 / 同 innerRadiusRatio / 同比例圆角）
        //   按环半径放大后的轮廓：波纹相位、瓣深与按钮天然一致，任何角度上都是等距贴合。
        //   ⚠ 相位对齐的前提是**不旋转路径** —— 10 瓣每瓣 36°，转 90° 会错开 2.5 个瓣
        //     （瓣尖对瓣谷）；"从 12 点开始"改用截取起点实现，见 topLengthOn / progressSegment。
        
        Box(
            Modifier.matchParentSize().collapseSeekRing().drawWithCache {
                val stroke = 3.dp.toPx()
                // 环中心线的"外接半径"：旧圆环 34.5dp × 1.05（留间隙）+ 4 物理像素
                
                //
                
                //   若环仍保持波浪轮廓，圆键外面会套一圈 10 瓣波纹，既违背「波浪贴合内圈按钮」
                //   的既有口径，也会让 40dp 的瓣尖半径在圆键外空出 9dp 的缝。
                //   所以半径与内外比都随同一个 wavy 插值：圆形态 = 原正圆环，波浪形态 = 原波浪环。
                val ringOuter = 34.5.dp.toPx() * (1f + 0.05f * wavy) + 4f * wavy
                // 圆角按按钮的比例放大（按钮 31dp 半径配 12dp 圆角 ⇒ 环也按同比例），
                // 保证花瓣的圆润度不会因为半径变大而显得更"尖"
                val buttonOuter = 31.dp.toPx()
                val corner = 12.dp.toPx() * (ringOuter / buttonOuter)
                val center = Offset(size.width / 2f, size.height / 2f)
                val geom = obtainRingGeometry(ringOuter, corner, center, innerRatio)
                val ringCompose = geom.ringCompose
                val measure = geom.measure
                val total = geom.total
                val startLen = geom.startLen
                // 60fps 旋转绘制期复用 Path 与 Stroke，零对象分配
                val trackStroke = Stroke(width = stroke)
                val progressStroke = Stroke(width = stroke, cap = StrokeCap.Round)
                val segmentPath = android.graphics.Path()
                val tailPath = android.graphics.Path()
                val segmentCompose = segmentPath.asComposePath()
                
                //   库里旋转相位由 infiniteTransition 驱动（faster 曲线）；这里改为
                
                //   暂停时冻结在当前相位、恢复后从原相位继续匀速转。
                //   进度段的起点要跟着相位平移（startLen + total·rot，回绕取模），
                //   否则转的是环、进度线却钉死在 12 点。
                val rotation = ringRotation
                onDrawBehind {
                    val duration = PlayerEngine.durationMs
                    val progress = if (duration <= 0L) 0f
                    else (PlayerEngine.positionMs.toFloat() / duration).coerceIn(0f, 1f)
                    val rot = rotation.floatValue
                    val trackColor = ringTrackColorState.value
                    val progressColor = ringProgressColorState.value
                    rotate(degrees = 360f * rot) {
                        // 轨道：同一条波浪轮廓，弱色整圈（先整圈、再叠进度，与库同序）
                        drawPath(ringCompose, trackColor, style = trackStroke)
                        if (progress > 0f) {
                            val start = (startLen + total * rot) % total
                            if (fillProgressSegment(measure, start, total, progress, segmentPath, tailPath)) {
                                drawPath(
                                    segmentCompose,
                                    progressColor,
                                    style = progressStroke,
                                )
                            }
                        }
                    }
                }
            }
        )
        // 扇贝键本体：图形裁剪出花瓣 + 自绘按压缩放（不依赖 Material 容器，长按/短按语义自持）
        //
        
        //   外圈波浪环播放时整圈旋转（上面的 ringRotation），而按钮本体原先完全静止 ⇒ 两者的
        //   10 瓣相位每帧都在错开，读起来就是「环在转、按钮不跟、花瓣对不齐（差位）」。
        //   现在**花瓣实底与外圈共用同一个动画值、同相位旋转**（360° × rot）：
        //   相对相位恒定 ⇒ 波浪永远贴着按钮轮廓（上一轮「波浪贴合内圈按钮」的前提得以保持）。
        //   用户选定口径 B：**图标始终正立** —— 所以旋转只挂在「底色花瓣」那一层的
        //   graphicsLayer 上，图标是它上面的独立一层，不参与旋转。
        Box(
            Modifier
                .size(62.dp)
                .pressStretch(scaleTo = PLAYER_PRESS_SCALE)
                .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onToggle)
                .holdSeek(),
            contentAlignment = Alignment.Center,
        ) {
            // 旋转层：只画花瓣实底。rotationZ 在**绘制期**读 ringRotation 的 state，不触发重组；
            // 与外圈 Canvas 里的 rotate(360° × rot) 严格同相位（同一个动画值、同一时间点读取）。
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer { rotationZ = 360f * ringRotation.floatValue }
                    .clip(scallopShape)
                    .drawBehind { drawRect(playBgState.value) },
            )
            // 图标层：不旋转，播放/暂停图标始终正立
            if (PlayerEngine.loading) {
                WatchLoading(
                    modifier = Modifier.size(22.dp),
                    size = 22.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                // 不加 lottie：播放/暂停图标用 160ms Crossfade 切换（用户已确认可接受）
                Crossfade(
                    targetState = playing,
                    animationSpec = tween(160),
                    label = "playPauseIcon",
                ) { isPlaying ->
                    Icon(
                        imageVector = if (isPlaying) AppIcons.Pause else AppIcons.Play,
                        contentDescription = if (isPlaying) "暂停" else "播放",
                        modifier = Modifier.size(30.dp),
                        tint = playInk,
                    )
                }
            }
        }
    }
}
