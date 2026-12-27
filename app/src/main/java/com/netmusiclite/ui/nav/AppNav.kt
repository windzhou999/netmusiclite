package com.netmusiclite.ui.nav

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.netmusiclite.R
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import kotlinx.coroutines.flow.first
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.SessionStore
import com.netmusiclite.ui.screens.detail.AlbumScreen
import com.netmusiclite.ui.screens.detail.PlaylistDetailScreen
import com.netmusiclite.ui.screens.friends.ChatScreen
import com.netmusiclite.ui.screens.friends.ArtistMessagesScreen
import com.netmusiclite.ui.screens.friends.MessagesScreen
import com.netmusiclite.ui.screens.friends.SharePickScreen
import com.netmusiclite.ui.screens.friends.UserProfileScreen
import com.netmusiclite.ui.screens.friends.UserRelationScreen
import com.netmusiclite.ui.screens.guide.GuideDonateScreen
import com.netmusiclite.ui.screens.guide.GuideScreen
import com.netmusiclite.ui.screens.guide.GuideShapeScreen
import com.netmusiclite.ui.screens.guide.GuideThemeScreen
import com.netmusiclite.ui.screens.guide.SurveyScreen
import com.netmusiclite.ui.screens.history.HistoryScreen
import com.netmusiclite.ui.screens.gallery.GalleryScreen
import com.netmusiclite.ui.screens.local.DownloadManagerScreen
import com.netmusiclite.ui.screens.local.ImportLocalScreen
import com.netmusiclite.ui.screens.player.SongBaikeScreen
import com.netmusiclite.ui.screens.friends.FriendsScreen
import com.netmusiclite.ui.screens.home.HomeScreen
import com.netmusiclite.ui.screens.ipod.IpodCoverFlowScreen
import com.netmusiclite.ui.screens.ipod.IpodExitHost
import com.netmusiclite.ui.screens.ipod.IpodRoutes
import com.netmusiclite.ui.screens.ipod.IpodSource
import com.netmusiclite.ui.screens.library.DailyRecommendScreen
import com.netmusiclite.ui.screens.library.CloudSongsScreen
import com.netmusiclite.ui.screens.library.LikedSongsScreen
import com.netmusiclite.ui.screens.library.MyPlaylistsScreen
import com.netmusiclite.ui.screens.listen.ListenRoomScreen
import com.netmusiclite.ui.screens.listen.ListenTogetherScreen
import com.netmusiclite.ui.screens.local.LocalMusicScreen
import com.netmusiclite.ui.screens.login.LoginQrScreen
import com.netmusiclite.ui.screens.login.PhoneLoginScreen
import com.netmusiclite.ui.screens.player.CollectScreen
import com.netmusiclite.ui.screens.player.LyricsScreen
import com.netmusiclite.ui.screens.player.MoreScreen
import com.netmusiclite.ui.screens.player.PlayerScreen
import com.netmusiclite.ui.screens.player.QueueScreen
import com.netmusiclite.ui.screens.recognize.MusicRecognizeScreen
import com.netmusiclite.ui.screens.search.ArtistScreen
import com.netmusiclite.ui.screens.search.SearchScreen
import com.netmusiclite.ui.screens.settings.AccountCenterScreen
import com.netmusiclite.ui.screens.settings.AccountSecurityScreen
import com.netmusiclite.ui.screens.settings.AddAccountQrScreen
import com.netmusiclite.ui.screens.settings.AboutScreen
import com.netmusiclite.ui.screens.settings.DisclaimerScreen
import com.netmusiclite.ui.screens.settings.GestureScreen
import com.netmusiclite.ui.screens.settings.QualityScreen
import com.netmusiclite.ui.screens.settings.SettingsScreen
import com.netmusiclite.ui.screens.settings.SwitchAccountScreen
import com.netmusiclite.ui.screens.settings.DonateScreen
import com.netmusiclite.ui.screens.settings.EqualizerScreen
import com.netmusiclite.ui.theme.screenBg
import com.netmusiclite.ui.components.SwipeBackBox
import com.netmusiclite.ui.components.isRoundScreen

@Composable
fun AppRoot() {
    val appCtx = androidx.compose.ui.platform.LocalContext.current
    
    //   不授予时播放/保活照常，只是媒体通知不显示（免权限兜底）；下次启动首次播放会再问。
    val notifPermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted -> com.netmusiclite.data.CrashLogger.step("notif perm granted=$granted") }
    var notifPermAsked by remember { mutableStateOf(false) }
    LaunchedEffect(com.netmusiclite.data.PlayerEngine.playbackLive) {
        if (!com.netmusiclite.data.PlayerEngine.playbackLive || notifPermAsked) return@LaunchedEffect
        if (android.os.Build.VERSION.SDK_INT < 33) return@LaunchedEffect
        notifPermAsked = true
        if (appCtx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notifPermLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val dest = remember {

        val debugRoute = (appCtx as? android.app.Activity)?.intent?.getStringExtra("ncm_debug_route")
        val d = when {
            debugRoute == "lyrics" -> Routes.LYRICS
            

            !com.netmusiclite.data.ScreenShapePrefs.chosen -> Routes.GUIDE_SHAPE
            !com.netmusiclite.data.ConsentStore.agreed -> Routes.CONSENT
            

            
            SessionStore.loggedIn ->
                if (com.netmusiclite.data.SurveyStore.done) Routes.PLAYER else Routes.SURVEY
            

            SessionStore.guestMode -> Routes.HOME
            else -> Routes.LOGIN_QR
        }

        com.netmusiclite.ui.components.AmbientSurface.active = d in AMBIENT_SURFACE_ROUTES
        com.netmusiclite.ui.components.AmbientSurface.route = d
        d
    }
    
    //   重量级导航图在浮层遮挡下组合 + 首帧落屏后才淡出 —— 揭开即为满帧。
    var showSplash by remember { mutableStateOf(true) }
     
    var contentReady by remember { mutableStateOf(false) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    LaunchedEffect(Unit) {
        
        //   并且**在导航图组合之前**落地 —— 播放页一次成型（旧版先按空态组合、状态回来再整体重组，
        //   等于把最重的一页组合两遍）。同时修掉「封面预解码拿不到 current 一直空转」的老问题。
        com.netmusiclite.data.PlayerEngine.preloadState()
        // 最多等 400ms 让状态落地：这段时间屏幕上只有启动浮层，用户无感
        kotlinx.coroutines.withTimeoutOrNull(400L) {
            androidx.compose.runtime.snapshotFlow { com.netmusiclite.data.PlayerEngine.current }
                .first { it != null }
        }
        
        //   （lottie/M3Next.json）并缓存 62dp 扇贝键 + 80dp 波浪环几何，进播放页首帧零解析/零 pillStar。
        if (com.netmusiclite.data.AppearancePrefs.useHorologistPlayer) {
            com.netmusiclite.ui.m3e.prewarmHorologistPlayerAssets(appCtx, density)
        }
        // 封面/头像预解码：splash 窗口内把冷启动首屏要用的图片读进 Coil 内存缓存
        //（播放页封面 62dp 档 + 主页头像 58dp 档），揭开时直接命中，
        // 省掉首次磁盘/网络读+解码+GPU 上传的一次小顿
        val coverPx = with(density) { 62.dp.roundToPx() }
        val avatarPx = with(density) { 58.dp.roundToPx() }
        val loader = coil.Coil.imageLoader(appCtx)
        com.netmusiclite.data.PlayerEngine.current?.let { s ->
            com.netmusiclite.ui.components.songCoverModel(s)?.let { model ->
                loader.enqueue(
                    coil.request.ImageRequest.Builder(appCtx)
                        .data(model)
                        .size(coverPx)
                        .allowHardware(true)
                        .build(),
                )
            }
        }
        com.netmusiclite.data.SessionStore.avatarUrl.takeIf { it.isNotEmpty() }?.let { url ->
            loader.enqueue(
                coil.request.ImageRequest.Builder(appCtx)
                    .data(url)
                    .size(avatarPx)
                    .allowHardware(true)
                    .build(),
            )
        }
        

        if (com.netmusiclite.ui.components.coverBackdropNeeded()) {
            com.netmusiclite.data.PlayerEngine.current?.let { s ->
                com.netmusiclite.ui.components.songCoverModel(s)?.let { model ->
                    kotlinx.coroutines.withTimeoutOrNull(300L) {
                        com.netmusiclite.data.CoverBackdrop.pull(
                            appCtx, model, com.netmusiclite.ui.theme.isLightTheme,
                        )
                    }
                }
            }
        }
        // 第一帧只画浮层：组合量极小 → 冷启动首帧从 ~790ms 降到 ~250ms 级
        androidx.compose.runtime.withFrameNanos { }
        
        // 但整段都在浮层遮挡下完成，用户看不到任何掉帧
        contentReady = true
        // 等两帧：让导航图的组合/布局/首次绘制走完再揭开
        androidx.compose.runtime.withFrameNanos { }
        androidx.compose.runtime.withFrameNanos { }
        kotlinx.coroutines.delay(120)
        showSplash = false
        
        // 但在 W5 的 4 小核上与首帧渲染/首屏组合抢 CPU，正是「刚启动滑动掉帧」的帮凶。
        
        //   那一下正是「浮层撤掉 → 播放页首次真正绘制」的窗口，ExoPlayer 构建 + 解码器扫描 +
        //   MediaSession 注册 + 前台服务拉起全挤在里面抢 CPU。现把整段推迟到揭开之后，
        
        kotlinx.coroutines.delay(1000)
        PlayerEngine.warmUp()
    }
    LaunchedEffect(Unit) {
        // 冷启动错峰：网络自愈/房间恢复/缓存预热全部延后 1.5s —— 这些回包回主线程重组，
        // 若在首帧立即执行，正好撞上用户冷启动后的第一轮滑动（W5 + JIT 冷态下重组代价放大数倍）
        kotlinx.coroutines.delay(1500)
        

        if (SessionStore.loggedIn && SessionStore.uid == 0L) {
            runCatching { com.netmusiclite.data.MusicGateway.ensureUid() }
        }
        // 红心列表同步（原在 warmUp 预热期，错峰到此处）
        if (SessionStore.loggedIn) PlayerEngine.refreshLikes()
        
        //   轮询/心跳/房间聊天全部接上 —— 「退出软件重进实际仍在歌房」
        if (!false && SessionStore.loggedIn && !com.netmusiclite.data.GroupSession.active) {
            val restored = runCatching { com.netmusiclite.data.GroupSession.tryRestore() }.getOrDefault(false)
            if (restored) {
                android.widget.Toast.makeText(
                    appCtx, "一起听房间已恢复，可在「一起听」回到房间",
                    android.widget.Toast.LENGTH_LONG,
                ).show()
            }
        }
        // 预加载：我喜欢/歌单/每日推荐后台预热，进页面秒开
        com.netmusiclite.data.PageCache.prefetch()
    }
    
    //   静默拉 update.json（失败不打扰）；发现新版本 → UpdateChecker.available 非空 →
    //   播放页顶部胶囊弹出，点它走下载/授权/自动安装。
    LaunchedEffect(Unit) {
        // 与首帧错峰：等启动浮层揭开、冷启动抖动过去再跑（同下方权限跳转的编排）
        kotlinx.coroutines.delay(1800)
        com.netmusiclite.update.UpdateChecker.checkQuietly(appCtx)
    }
    

    
    //   是否申请过落盘在 ncm_update/install_perm_prompted，拒绝后不再每次启动弹系统页。
    //   用户同意后返回，MainActivity.onResume → UpdateFlow 自动续上停在权限这一步的更新。
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(2400)
        if (SessionStore.loggedIn) {
            com.netmusiclite.update.UpdateChecker.requestInstallPermissionOnce(appCtx)
        }
    }

    // 全局底层背景层：默认纯色，设置背景图后为高斯模糊图（玻璃材质的底）
    //
    
    //   圆形裁切只在**圆屏**上做。方屏（方形表 / 手机 / 模拟器）照旧裁圆的话，四角会被裁空，
    //   而 MainActivity 为了冷启动首帧优化把窗口背景设成了 null ⇒ 四角直接露黑，
    //   也就是用户看到的「空缺区域」。方屏改为不裁切：背景层与所有页面（含启动浮层）
    //   一起铺满整屏，四角由环境色/自定义背景图填满。
    //   判据见 components/Common.kt 的 isRoundScreen()（读系统 SCREENROUND 位）。
    Box(
        Modifier
            .fillMaxSize()
            .then(if (isRoundScreen()) Modifier.clip(CircleShape) else Modifier),
    ) {
        
        
        //   全部来自「播放页首轮组合」。现在先只组合浮层（极轻，首帧 200ms 级就到），
        //   再在浮层遮挡下组合重量级导航图 —— 用户看到的是「秒开启动页 → 平滑揭开」，
        //   不再有揭开瞬间的 1s 大帧。同时 restoreState 提前到组合之前落地，
        //   播放页一次成型（旧版先按空态组合、状态回来后再整体重组，等于组合两遍）。
        if (contentReady) {
        com.netmusiclite.ui.components.PrepareNcmBackground()
        val m3e = com.netmusiclite.data.AppearancePrefs.isM3e
        val nav = rememberThemeNavController(m3e)
        
        //   已在播放器组内就不动；否则优先 pop 回栈里的播放页（保持栈干净），没有才新推一页。
        val openPlayerReq = PlayerRouteRequest.state.value
        LaunchedEffect(openPlayerReq) {
            if (openPlayerReq <= 0L) return@LaunchedEffect

            if (!com.netmusiclite.data.SessionStore.loggedIn &&
                !com.netmusiclite.data.SessionStore.guestMode
            ) return@LaunchedEffect
            val cur = nav.currentDestination?.route
                ?: return@LaunchedEffect // 图还没就绪：冷启动本来就落在播放页，无需再导航
            val inPlayerArea = cur == Routes.PLAYER || cur == Routes.LYRICS || cur == Routes.MORE ||
                cur == Routes.QUEUE || cur == Routes.COLLECT || cur == Routes.SLEEP_TIMER ||
                cur?.startsWith("baike/") == true
            if (inPlayerArea) return@LaunchedEffect
            val popped = runCatching { nav.popBackStack(Routes.PLAYER, false) }.getOrDefault(false)
            if (!popped) nav.navigateWithMotion(Routes.PLAYER, NavMotionSpec(NavMotionKind.Pill))
        }
        

        

        val announceContext = androidx.compose.ui.platform.LocalContext.current
        val appVersionCode = remember(announceContext) {
            runCatching {
                announceContext.packageManager.getPackageInfo(announceContext.packageName, 0).versionCode
            }.getOrDefault(0)
        }
        fun announceReady(): Boolean {
            

            val route = nav.currentDestination?.route
            return com.netmusiclite.data.SessionStore.loggedIn ||
                com.netmusiclite.data.SessionStore.guestMode ||
                com.netmusiclite.data.GuideStore.done ||
                route == Routes.LOGIN_QR ||
                route == Routes.PHONE_LOGIN
        }
        var showVersionAnnounce by remember {
            mutableStateOf(
                com.netmusiclite.data.GuideStore.shouldShowAnnounce(appVersionCode) && announceReady(),
            )
        }

        val announceRoute = nav.currentDestination?.route
        LaunchedEffect(announceRoute) {
            if (showVersionAnnounce) return@LaunchedEffect
            if (com.netmusiclite.data.GuideStore.shouldShowAnnounce(appVersionCode) && announceReady()) {
                showVersionAnnounce = true
            }
        }
        LaunchedEffect(showVersionAnnounce) {
            if (showVersionAnnounce) {
                com.netmusiclite.data.CrashLogger.step("version announce shown v$appVersionCode")
            }
        }
        if (showVersionAnnounce) {
            androidx.compose.ui.window.Dialog(
                onDismissRequest = { },
                properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
            ) {
                com.netmusiclite.ui.screens.guide.M3eAnnounceDialog(
                    onGood = {
                        com.netmusiclite.data.GuideStore.markAnnounced(appVersionCode)
                        com.netmusiclite.data.CrashLogger.step("version announce dismissed:ok")
                        showVersionAnnounce = false
                    },
                    onLeave = {
                        com.netmusiclite.data.GuideStore.markAnnounced(appVersionCode)
                        com.netmusiclite.data.CrashLogger.step("version announce dismissed:later")
                        showVersionAnnounce = false
                    },
                )
            }
        }
        if (com.netmusiclite.ui.components.GestureDonationGate.visible) {
            com.netmusiclite.ui.components.GestureDonationDialog(
                onAcknowledge = { com.netmusiclite.ui.components.GestureDonationGate.acknowledge() },
            )
        }
        
        //   NavHost 外侧 —— 1.24-r2 的转场只缩放/淡入**页面内容**，背景（环境色 / 自定义壁纸 /
        //   模糊封面）静止不动；10-16/17 的 m3e 改造把背景改成 per-destination（跟着页面一起转场），
        //   默认主题也因此变成「背景跟着缩放」、退页淡出时露出黑边。
        //   这里只恢复默认主题；m3e 仍走 per-destination（见 ThemeNavHost/backable 的 isM3e 分支）。
        if (!m3e) com.netmusiclite.ui.components.AppBackground(prepareResources = false)
        

        
        //   是组合后执行、不订阅状态 —— 路由变化不会重组本层，active 会卡死在初值，
        
        val currentEntry by nav.currentBackStackEntryAsState()
        val currentRoute = currentEntry?.destination?.route
        var pendingColdPlayer by remember(dest) { mutableStateOf(dest == Routes.PLAYER) }
        if (currentRoute == Routes.PLAYER) pendingColdPlayer = false
        val ambientRoute = if (pendingColdPlayer && currentRoute == Routes.HOME) Routes.PLAYER else currentRoute
        androidx.compose.runtime.SideEffect {
            com.netmusiclite.ui.components.AmbientSurface.active = ambientRoute in AMBIENT_SURFACE_ROUTES
            
            com.netmusiclite.ui.components.AmbientSurface.route = ambientRoute
        }
        DisposableEffect(nav) {
            TransitionCoordinator.bind(nav)
            
            SystemBackRouter.navBack = { onSystemBack(nav) }
            onDispose {
                TransitionCoordinator.unbind(nav)
                SystemBackRouter.navBack = null
            }
        }
        ThemeNavHost(
        navController = nav,
        material = m3e,
        startDestination = dest!!,
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned(TransitionCoordinator::updateViewport)
            
            //   归一化后记进 TransitionCoordinator —— 点击导航时用作缩放转场的原点。
            //   requireUnconsumed=false 保证即使子控件（按钮/滑动返回）吃掉了事件也能读到；
            //   放在 NavHost 根上，一处覆盖全部点击入口（不用逐个调用点传位置）。
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (size.width > 0 && size.height > 0) {
                        TransitionCoordinator.noteTap(
                            down.position.x / size.width,
                            down.position.y / size.height,
                        )

                        if (waitForUpOrCancellation(PointerEventPass.Initial) != null) {
                            TransitionCoordinator.markTapFresh()
                        }
                    }
                }
            },
        
        //   ① 滑动来源（NavMotionKind.Slide）：标准传送带 —— 旧页整幅滑出、新页并排推入，
        //      两页硬拼接、全程零淡化。分界线把画面切成两半 ⇒ 全帧平均亮度就是归一化位移的
        //      直接读数（旧页《新建歌单6》195.90 / 新页《我的》238.10），据此反解出曲线，
        //      RMSE 0.0078，优于最好的内置缓动（FastOutSlowIn 0.0300）近 4 倍。
        //      用户明确要求「滑动切换不变」，这套一个字没动。
        //   ② 点击 / 自动来源（Pill / Circle / Directional）：统一缩放（用户要求「所有点击
        //      切换场景换成缩放动画」）。曲线与时长仍共用 ① 的 NavGlide / NAV_MS，
        //      只有位移换成了缩放 + 淡化，所以两套动效的「节奏」还是同一个。
        //   （旧守则「按目标页是否播放器组分支」已废弃：滑动对开时两页不重叠，
        //     入页本身不透明，既不会露自定义背景图，也不会有静止底衬的同屏感。）
        enterTransition = {
            if (TransitionCoordinator.isInstant(targetState)) {
                androidx.compose.animation.EnterTransition.None
            } else if (TransitionCoordinator.isGesturePop(initialState)) {
                
                //   真实组合在下面），松手后不需要任何入场动画 —— 之前的 fadeIn(0.85) 会让
                
                androidx.compose.animation.EnterTransition.None
            } else {
                val spec = TransitionCoordinator.read(targetState)
                if (spec.kind.isSwipe) {
                    // 滑动来源：传送带对开（退页左移滑出、入页同速从右滑入）—— 用户要求「滑动切换不变」；
                    
                    if (spec.kind.isVertical) slideInVertically(navSpec()) { -it }
                    else slideInHorizontally(navSpec()) { it }
                } else {
                    // 点击/自动来源：轻舟「缩放」转场规格（见文件末尾 QZ_* 常量）。
                    // 入页 50% → 100%，带回弹（峰值 1.038 @ 62% 进度）；内容在总时长 ~32%
                    
                    
                    //   点击位置而定」）—— spec 里的 origin 由 navigateWithMotion 用
                    //   NavHost 触点观察者捕获的手指触点覆写（异步跳转超窗则回退控件中心）。
                    
                    //   打开方向恢复 1.24-r2 的 350ms / 内容淡入 112ms
                    //   （撤销同日早先「打开速度改为原来 0.9」的 389/124）。
                    scaleIn(
                        animationSpec = tween(QZ_MS, easing = QzZoom),
                        initialScale = QZ_FROM,
                        transformOrigin = TransformOrigin(spec.originX, spec.originY),
                    ) + fadeIn(tween(QZ_FADE_IN_MS, easing = QzFadeIn))
                }
            }
        },
        exitTransition = {
            if (TransitionCoordinator.isInstant(targetState)) {
                androidx.compose.animation.ExitTransition.None
            } else if (TransitionCoordinator.isGesturePop(initialState)) {
                
                //   位移由 SwipeBackFader 的 graphicsLayer 完成，NavHost 不能再叠位移。
                //   与 popExit 手势分支同款：前 60% 保持不透明（实心滑出，m3e 就这形态），
                //   后 40% 才淡出 —— 页面此时已基本滑出屏幕，透明收尾只服务于移除时序。
                val ms = TransitionCoordinator.gesturePopExitMs(initialState)
                fadeOut(
                    tween(
                        durationMillis = (ms * 0.4f).toInt().coerceAtLeast(1),
                        delayMillis = (ms * 0.6f).toInt(),
                        easing = QzFadeOut,
                    ),
                )
            } else {
                val spec = TransitionCoordinator.read(targetState)
                if (spec.kind.isSwipe) {
                    // 竖向来源：旧页与入页同向 —— 往下滑出；横向滑动让入页整圆滑入覆盖，旧页轻量视差左移，避免圆盘相接留缝或出现直分界线
                    if (spec.kind.isVertical) slideOutVertically(navSpec()) { it }
                    else slideOutHorizontally(navSpec()) { -it / 4 }
                } else {
                    
                    
                    // 这条是与旧版最大的差别：旧版退页反向放大到 108%，轻舟没有这个「掠镜」效果。
                    
                    //   加速消隐（残留乘积峰值 0.49→0.28 的推导见 [QZ_FADE_OUT_MS] 注释）。
                    
                    //   背景层已回到 NavHost 外侧，退页淡出后露出的是静态背景，不再是黑边。
                    fadeOut(tween(QZ_FADE_OUT_MS, easing = QzFadeOut))
                }
            }
        },
        // 返回方向就是参考录屏里那条曲线本身：旧页整幅右移滑出、下层页从左侧并排滑入。
        // 两页不重叠，所以不再需要「下层页提前淡入盖住退页」的补丁（旧版 60-90ms 微淡入
        
        popEnterTransition = {
            
            //   返回方向被揭示的下层页恢复「后半程 130ms 淡入」（窗口 [220,350]），
            
            if (TransitionCoordinator.isGesturePop(initialState)) {
                
                androidx.compose.animation.EnterTransition.None
            } else {
                val spec = TransitionCoordinator.read(initialState)
                if (spec.kind.isSwipe) {
                    // 整幅不透明滑入，与 popExit 同速对开（返回传送带）；
                    
                    if (spec.kind.isVertical) slideInVertically(navSpec()) { it }
                    else slideInHorizontally(navSpec()) { -it }
                } else {
                    
                    //   区域要露出下一级界面」：
                    //   旧版给被揭示的下层页做 scaleIn(0.94) + 半程淡入（initialAlpha 0.75）——
                    //   退场页缩小后，周边看到的是「94% 尺寸且半透明的下层页」叠加全局背景，
                    //   观感就是一圈空白/底色。
                    //   现在下层页从 pop 第一帧起就按满幅、完全不透明绘制（无任何入场动画）：
                    //   退场页缩小露出的每一寸周边都是真实的下层界面内容。
                    
                    //   起与 m3e 同款，不再缩小/淡出），两者互不干扰；
                    //   手势返回分支在上面，由 SwipeBackFader 跟手位移，不走这里。
                    androidx.compose.animation.EnterTransition.None
                }
            }
        },
        popExitTransition = {
            if (TransitionCoordinator.isGesturePop(initialState)) {
                
                //   （跟手 1:1 右移，松手滑出整块屏宽），NavHost 这里不再叠 slideOut ——
                //   两层位移会叠加成"飞出去"。
                
                //   m3e 的滑出由原生 SwipeToDismissBox 驱动，没有任何淡出；这里把 alpha
                //   保持到后 40% 才收尾：页面在可见区域里一律不透明，滑出屏幕边缘之后才透明，
                //   观感与 m3e 对齐。窗口长度仍与 fader 的位移严格同长（delay + duration = ms），
                //   保证 popExit 演完之前退场页不会被 NavHost 提前移除。
                val ms = TransitionCoordinator.gesturePopExitMs(initialState)
                fadeOut(
                    tween(
                        durationMillis = (ms * 0.4f).toInt().coerceAtLeast(1),
                        delayMillis = (ms * 0.6f).toInt(),
                        easing = QzFadeOut,
                    ),
                )
            } else {
                val spec = TransitionCoordinator.read(initialState)
                if (spec.kind.isSwipe) {
                    // 竖向来源反向：评论页往上滑出（原路返回）
                    if (spec.kind.isVertical) slideOutVertically(navSpec()) { -it }
                    else slideOutHorizontally(navSpec()) { it }
                } else {
                    
                    //   旧版是「中心缩到 0.50 + 同长淡出」（完整 Wear OS 退出）。
                    //   m3e 的退场由 SwipeDismissableNavHost 承担，形态是**整窗右移滑出**：
                    //   不缩放、不淡出，位移走完即离场（库内收场 tween 400ms）。
                    //   这里换成同一形态：slideOut 一个屏宽 / [M3E_EXIT_MS] / [M3E_EXIT_EASING]。
                    //   被揭示的下层页仍由 popEnterTransition 的 EnterTransition.None 从第一帧
                    //   满幅呈现，与 m3e「真实下层 entry 当滑动背景」一致 —— 进入方向一字未动。
                    slideOutHorizontally(
                        animationSpec = tween(M3E_EXIT_MS, easing = M3E_EXIT_EASING),
                    ) { it }
                }
            }
        },
    ) {
        // 带滑动返回的页面
        fun backable(
            onSwipeLeft: (() -> Unit)? = null,
            content: @Composable (androidx.navigation.NavBackStackEntry) -> Unit,
        ): @Composable (androidx.navigation.NavBackStackEntry) -> Unit = { e ->
            SwipeBackBox(onBack = { nav.popBackStackSafely() }, onSwipeLeft = onSwipeLeft, nativeNavigation = m3e, revealPreviousOnSwipe = !m3e) {
                Box(Modifier.fillMaxSize()) {
                    // 默认主题：背景由 AppRoot 全局层承担（1.24-r2 架构）；m3e 仍由页面自带。
                    if (m3e) {
                        com.netmusiclite.ui.components.AppBackground(route = e.destination.route, prepareResources = false)
                    }
                    content(e)
                }
            }
        }

        
        themeComposable(m3e, Routes.GUIDE_SHAPE) {
            GuideShapeScreen(chooseLogin = !SessionStore.loggedIn && !com.netmusiclite.data.ConsentStore.agreed, onNext = {

                val target = when {
                    !com.netmusiclite.data.ConsentStore.agreed -> Routes.CONSENT
                    SessionStore.loggedIn ->
                        if (com.netmusiclite.data.GuideStore.done) Routes.PLAYER else Routes.GUIDE
                    else -> Routes.LOGIN_QR
                }
                nav.navigateWithMotion(target, NavMotionSpec(NavMotionKind.Directional)) {
                    popUpTo(Routes.GUIDE_SHAPE) { inclusive = true }
                }
            })
        }
        themeComposable(m3e, Routes.CONSENT) {
            com.netmusiclite.ui.screens.settings.ConsentScreen(
                onAgree = {
                    com.netmusiclite.data.ConsentStore.agree() 

                    val target = when {
                        !com.netmusiclite.data.ScreenShapePrefs.chosen -> Routes.GUIDE_SHAPE
                        SessionStore.loggedIn ->
                            if (com.netmusiclite.data.SurveyStore.done) Routes.PLAYER else Routes.SURVEY
                        else -> Routes.LOGIN_QR
                    }
                    nav.navigateWithMotion(target, NavMotionSpec(NavMotionKind.Directional)) {
                        popUpTo(Routes.CONSENT) { inclusive = true }
                    }
                },
                onDecline = {
                    (nav.context as? android.app.Activity)?.finishAffinity()
                },
            )
        }
        themeComposable(m3e, Routes.LOGIN_QR) {
            LoginQrScreen(
                onLoggedIn = {
                    
                    
                    
                    //   与弧边内缩，必须在使用界面前定下来。
                    val target = when {
                        !com.netmusiclite.data.ScreenShapePrefs.chosen -> Routes.GUIDE_SHAPE
                        
                        // 确认后进入对应主题的手势图册
                        !com.netmusiclite.data.GuideStore.done -> Routes.GUIDE_THEME
                        !com.netmusiclite.data.SurveyStore.done -> Routes.SURVEY
                        else -> Routes.PLAYER
                    }
                    nav.navigateWithMotion(target, NavMotionSpec(NavMotionKind.Directional)) {
                        popUpTo(Routes.LOGIN_QR) { inclusive = true }
                    }
                },
                

                onGuestEnter = {
                    com.netmusiclite.data.SessionStore.guestMode = true
                    nav.navigateWithMotion(Routes.HOME, NavMotionSpec(NavMotionKind.Directional)) {
                        popUpTo(Routes.LOGIN_QR) { inclusive = true }
                    }
                },
                onPhoneLogin = {
                    nav.navigateWithMotion(Routes.PHONE_LOGIN, NavMotionSpec(NavMotionKind.Directional))
                },
            )
        }

        themeComposable(m3e, Routes.PHONE_LOGIN, backgroundInContent = true, content = backable {
            PhoneLoginScreen(
                onLoggedIn = {
                    val target = when {
                        !com.netmusiclite.data.ScreenShapePrefs.chosen -> Routes.GUIDE_SHAPE
                        !com.netmusiclite.data.GuideStore.done -> Routes.GUIDE_THEME
                        !com.netmusiclite.data.SurveyStore.done -> Routes.SURVEY
                        else -> Routes.PLAYER
                    }
                    nav.navigateWithMotion(target, NavMotionSpec(NavMotionKind.Directional)) {
                        popUpTo(Routes.LOGIN_QR) { inclusive = true }
                    }
                },
                onBack = { nav.popBackStackSafely() },
            )
        })
        themeComposable(m3e, Routes.GUIDE_THEME) {
            GuideThemeScreen(onNext = {
                nav.navigateWithMotion(Routes.GUIDE, NavMotionSpec(NavMotionKind.Directional))
            })
        }
        themeComposable(m3e, Routes.GUIDE) {
            GuideScreen(onNext = {
                nav.navigateWithMotion(Routes.GUIDE_DONATE, NavMotionSpec(NavMotionKind.Directional))
            })
        }
        
        themeComposable(m3e, Routes.GUIDE_QUICK) {
            GuideScreen(onNext = {
                com.netmusiclite.data.GuideStore.markDone(com.netmusiclite.data.AppearancePrefs.interfaceStyle)
                nav.popBackStackSafely()
            })
        }

        themeComposable(m3e, Routes.GUIDE_DONATE) {
            GuideDonateScreen(onDone = {
                com.netmusiclite.data.GuideStore.markDone(com.netmusiclite.data.AppearancePrefs.interfaceStyle)
                
                
                //   清栈交给问卷确认后的那一步 —— 这里不 pop，返回键才能正常留在向导栈里。
                nav.navigateWithMotion(Routes.SURVEY, NavMotionSpec(NavMotionKind.Directional))
            })
        }
        
        themeComposable(m3e, Routes.SURVEY) {
            SurveyScreen(onConfirm = {
                com.netmusiclite.data.SurveyStore.markDone()
                // 确认完整体进应用：清空返回栈（向导各页已在进入时逐级移除）
                nav.navigateWithMotion(Routes.PLAYER, NavMotionSpec(NavMotionKind.Directional)) {
                    popUpTo(0) { inclusive = true }
                }
            })
        }
        themeComposable(m3e, Routes.HOME, backgroundInContent = true) {
            if (m3e) HomeScreen(nav) else androidx.compose.runtime.CompositionLocalProvider(
                com.netmusiclite.ui.components.LocalHomeGlass provides true
            ) { HomeScreen(nav) }
        }
        
        //   为了在「输入框有焦点」期间禁用左滑手势 —— 原因与实现见 SearchRoute 的 KDoc。
        themeComposable(m3e, Routes.SEARCH, backgroundInContent = true) { e ->
            SearchRoute(nav, e, initialQuery = null, m3e = m3e)
        }

        themeComposable(m3e,
            Routes.SEARCH_Q,
            arguments = listOf(navArgument("q") { type = NavType.StringType }),
            backgroundInContent = true,
        ) { e ->
            val q = e.arguments?.getString("q") ?: ""
            SearchRoute(nav, e, initialQuery = java.net.URLDecoder.decode(q, "UTF-8"), m3e = m3e)
        }
        themeComposable(m3e,
            Routes.DAILY_RECOMMEND,
            backgroundInContent = true, content = backable(onSwipeLeft = {
                nav.navigateWithMotion(Routes.PLAYER, NavMotionSpec(NavMotionKind.Slide))
            }) { DailyRecommendScreen(nav) },
        )
        
        themeComposable(m3e,
            Routes.LIKED_SONGS,
            backgroundInContent = true, content = backable(onSwipeLeft = {
                nav.navigateWithMotion(Routes.PLAYER, NavMotionSpec(NavMotionKind.Slide))
            }) { LikedSongsScreen(nav, it.savedStateHandle) },
        )
        
        themeComposable(m3e,
            Routes.CLOUD,
            backgroundInContent = true, content = backable(onSwipeLeft = {
                nav.navigateWithMotion(Routes.PLAYER, NavMotionSpec(NavMotionKind.Slide))
            }) { CloudSongsScreen(nav) },
        )
        themeComposable(m3e, Routes.MY_PLAYLISTS, backgroundInContent = true, content = backable { MyPlaylistsScreen(nav) })
        themeComposable(m3e, Routes.LOCAL_MUSIC, backgroundInContent = true, content = backable { LocalMusicScreen(nav) })
        
        themeComposable(m3e,
            Routes.LOCAL_GROUP,
            arguments = listOf(navArgument("groupKey") { type = NavType.StringType }),
            backgroundInContent = true,
            content = backable { e ->
                com.netmusiclite.ui.screens.local.LocalGroupScreen(nav, e.arguments?.getString("groupKey") ?: "")
            },
        )
        
        themeComposable(m3e, Routes.LOCAL_IMPORT, backgroundInContent = true, content = backable { ImportLocalScreen() })
        themeComposable(m3e, Routes.RECOGNIZE, backgroundInContent = true, content = backable { MusicRecognizeScreen(nav) })
        themeComposable(m3e, Routes.FRIENDS, backgroundInContent = true, content = backable { FriendsScreen(nav) })
        themeComposable(m3e, Routes.SETTINGS, backgroundInContent = true, content = backable { SettingsScreen(nav) })
        themeComposable(m3e, Routes.RECORD, backgroundInContent = true, content = backable {
            com.netmusiclite.ui.screens.record.RecordScreen(nav)
        })
        
        //   来源随路由参数传入，其余导航/返回语义（右滑返回、m3e WearOS 转场）与普通页面一致。
        //
        
        //   方向**的转场（新页 0.75→1 缩放 + 0.1→1 淡入），程序化 pop（本页上滑返回 / 系统返回键）
        //   是瞬间消失、没有任何动画。这里用 IpodExitHost 把含背景的**整页**包起来：退出时镜像
        //   前进方向播放「1→0.75 缩放 + 1→0.1 淡出」约 400ms，动画播完才真正 pop；
        //   右滑返回仍交给 Wear 原生 swipe-dismiss（跟手动画本来就是完整的，不在这里重复实现）。
        //   经典主题不包这一层 —— NavHost 自带 popExit 缩放转场，再叠页内动画会双重收场。
        themeComposable(m3e,
            IpodRoutes.PATTERN,
            arguments = listOf(navArgument(IpodRoutes.ARG) {
                type = NavType.StringType
                defaultValue = IpodSource.DAILY.name
            }),
            backgroundInContent = true,
        ) { e ->

            val ipodSource = IpodRoutes.parse(e.arguments?.getString(IpodRoutes.ARG))
            val ipodPage: @Composable (onExitRequest: (() -> Unit)?) -> Unit = { onExitRequest ->
                Box(Modifier.fillMaxSize()) {
                    // 默认主题背景由 AppRoot 全局层承担；m3e 需要背景与整页一起做退出动画。
                    if (m3e) {
                        com.netmusiclite.ui.components.AppBackground(
                            route = e.destination.route,
                            prepareResources = false,
                        )
                    }
                    IpodCoverFlowScreen(nav, ipodSource, onExitRequest = onExitRequest)
                }
            }
            if (m3e) {
                IpodExitHost(
                    // 收尾兜底：动画期间若 Wear 原生右滑已经先 pop 掉本页，当前栈顶就不是 e 了，
                    // 这里不再二次 pop（避免误 pop 掉下层页面）。
                    onExitFinished = {
                        // 退出动画已经完整播完（400ms），这里只做最后一次防重复检查；
                        // 不再受导航节流窗口影响，否则动画结束页会停在半透明状态。
                        if (nav.currentBackStackEntry?.id == e.id) {
                            NavGuard.acquire("ipod exit → pop", force = true)
                            runCatching { nav.popBackStack() }
                                .onFailure {
                                    com.netmusiclite.data.CrashLogger.step("ipod pop failed: ${it.message}")
                                }
                        }
                    },
                ) { onExitRequest -> ipodPage(onExitRequest) }
            } else {
                // 经典主题：保持原 backable 的右滑返回语义（跟手位移 + NavHost popExit 滑出收场）
                SwipeBackBox(onBack = { nav.popBackStackSafely() }, revealPreviousOnSwipe = true) { ipodPage(null) }
            }
        }
        themeComposable(m3e, Routes.SLEEP_TIMER, backgroundInContent = true, content = backable {
            com.netmusiclite.ui.screens.player.SleepTimerScreen(nav)
        })

        themeComposable(m3e, 
            Routes.ALBUM_DETAIL,
            arguments = listOf(navArgument("albumId") { type = NavType.LongType }),
            backgroundInContent = true, content = backable { e -> AlbumScreen(nav, e.arguments?.getLong("albumId") ?: 0L) },
        )

        themeComposable(m3e, 
            Routes.PLAYLIST_DETAIL,
            arguments = listOf(navArgument("playlistId") { type = NavType.LongType }),
            backgroundInContent = true, content = backable(onSwipeLeft = {
                nav.navigateWithMotion(Routes.PLAYER, NavMotionSpec(NavMotionKind.Slide))
            }) { e -> PlaylistDetailScreen(nav, e.arguments?.getLong("playlistId") ?: 0L) },
        )

        themeComposable(m3e, 
            Routes.ARTIST_DETAIL,
            arguments = listOf(navArgument("artistId") { type = NavType.LongType }),
            
            //   改回普通 backable，左划不再有动作（右划返回保留）。
            //   艺人页 Tab 切换同时去掉过渡动画，所以也不再需要向下透传手势状态。
            backgroundInContent = true, content = backable { e ->
                ArtistScreen(nav, e.arguments?.getLong("artistId") ?: 0L)
            },
        )

        themeComposable(m3e, 
            Routes.ARTIST_FANS,
            arguments = listOf(navArgument("artistId") { type = NavType.LongType }),
            backgroundInContent = true, content = backable { e ->
                com.netmusiclite.ui.screens.artist.ArtistFansScreen(
                    nav, e.arguments?.getLong("artistId") ?: 0L,
                )
            },
        )

        themeComposable(m3e, 
            Routes.FAN_POST,
            backgroundInContent = true, content = backable { _ ->
                com.netmusiclite.ui.screens.artist.PostDetailScreen(nav)
            },
        )

        themeComposable(m3e, 
            Routes.COMMENTS,
            arguments = listOf(navArgument("songId") { type = NavType.LongType }),
            backgroundInContent = true, content = backable { e ->
                com.netmusiclite.ui.screens.comments.CommentsScreen(
                    nav, e.arguments?.getLong("songId") ?: 0L,
                )
            },
        )

        themeComposable(m3e, Routes.PLAYER, backgroundInContent = true) { e ->
            
            //   手势旗标会一直挂着 —— 之后它自己被 pop 时会被误判成手势返回（页面原地淡出、
            //   不滑动）。所以每次重新入场要清一次。
            //   ⚠ 必须放 LaunchedEffect，不能写在组合期：组合期写导航状态会在**离场转场进行中**
            //   被反复执行（播放页每 500ms 因 positionMs 重组一次），正是「右滑退出后页面残留
            //   闪一下再消失」的一帧级怪象来源。离场转场期间旧内容的副作用不会重跑，旗标安全。
            androidx.compose.runtime.LaunchedEffect(e) { TransitionCoordinator.clearGesturePop(e) }
            PlayerScreen(nav)
        }
        themeComposable(m3e, Routes.LYRICS, backgroundInContent = true) { LyricsScreen(nav) }
        themeComposable(m3e, Routes.MORE, backgroundInContent = true, content = backable { MoreScreen(nav) })
        themeComposable(m3e, Routes.QUEUE, backgroundInContent = true, content = backable { QueueScreen(nav) })
        themeComposable(m3e, 
            Routes.SONG_BAIKE,
            arguments = listOf(navArgument("songId") { type = NavType.LongType }),
            backgroundInContent = true, content = backable { e -> SongBaikeScreen(nav, e.arguments?.getLong("songId") ?: 0L) },
        )
        themeComposable(m3e, Routes.PLAY_HISTORY, backgroundInContent = true, content = backable { HistoryScreen(nav) })
        themeComposable(m3e, Routes.DOWNLOAD_MGR, backgroundInContent = true, content = backable { DownloadManagerScreen(nav) })
        themeComposable(m3e, Routes.QUALITY, backgroundInContent = true, content = backable { QualityScreen(nav) })
        themeComposable(m3e, Routes.EQUALIZER, backgroundInContent = true, content = backable { EqualizerScreen() })
        themeComposable(m3e, Routes.GESTURE, backgroundInContent = true, content = backable { GestureScreen() })
        themeComposable(m3e, 
            Routes.USER_DETAIL,
            arguments = listOf(navArgument("userId") { type = NavType.LongType }),
            backgroundInContent = true, content = backable { e -> UserProfileScreen(nav, e.arguments?.getLong("userId") ?: 0L) },
        )
        
        themeComposable(m3e,
            Routes.USER_RELATION,
            arguments = listOf(
                navArgument("uid") { type = NavType.LongType },
                navArgument("fans") { type = NavType.IntType },
            ),
            backgroundInContent = true,
            content = backable { e ->
                UserRelationScreen(
                    nav,
                    e.arguments?.getLong("uid") ?: 0L,
                    (e.arguments?.getInt("fans") ?: 0) == 1,
                )
            },
        )
        themeComposable(m3e, Routes.COLLECT, backgroundInContent = true, content = backable { CollectScreen(nav) })

        themeComposable(m3e, Routes.LISTEN_TOGETHER, backgroundInContent = true, content = backable { ListenTogetherScreen(nav) })
        themeComposable(m3e, Routes.LISTEN_ROOM, backgroundInContent = true) { ListenRoomScreen(nav) }

        themeComposable(m3e, 
            Routes.FRIEND_CHAT,
            arguments = listOf(navArgument("friendId") { type = NavType.LongType }),
            backgroundInContent = true, content = backable { e -> ChatScreen(nav, e.arguments?.getLong("friendId") ?: 0L) },
        )
        themeComposable(m3e, Routes.MESSAGES, backgroundInContent = true, content = backable { MessagesScreen(nav) })
        
        themeComposable(m3e, Routes.ARTIST_MESSAGES, backgroundInContent = true, content = backable { ArtistMessagesScreen(nav) })
        themeComposable(m3e, Routes.SHARE_PICK, backgroundInContent = true, content = backable { SharePickScreen() })

        themeComposable(m3e, Routes.ACCOUNT, backgroundInContent = true, content = backable { AccountCenterScreen(nav) })
        themeComposable(m3e, Routes.SWITCH_ACCOUNT, backgroundInContent = true, content = backable { SwitchAccountScreen(nav) })
        themeComposable(m3e, Routes.ADD_ACCOUNT_QR, backgroundInContent = true, content = backable { AddAccountQrScreen(nav) })
        themeComposable(m3e, Routes.ACCOUNT_SECURITY, backgroundInContent = true, content = backable { AccountSecurityScreen(nav) })
        themeComposable(m3e, Routes.ADD_ACCOUNT_PHONE, backgroundInContent = true, content = backable {
            PhoneLoginScreen(
                onLoggedIn = { nav.popBackStackSafely() },
                onBack = { nav.popBackStackSafely() },
            )
        })

        themeComposable(m3e, Routes.THEME, backgroundInContent = true, content = backable {
            com.netmusiclite.ui.screens.settings.ThemeSettingsScreen(nav)
        })
        com.netmusiclite.ui.screens.settings.ThemeSection.entries.filter { it.route != Routes.LYRIC_SETTINGS }.forEach { section ->
            themeComposable(m3e, section.route, backgroundInContent = true, content = backable {
                com.netmusiclite.ui.screens.settings.ThemeSettingsScreen(nav, section)
            })
        }
        themeComposable(m3e, Routes.LYRIC_SETTINGS, backgroundInContent = true, content = backable {
            if (m3e) com.netmusiclite.ui.m3e.M3eLyricSettingsScreen(nav)
            else com.netmusiclite.ui.screens.settings.ClassicLyricSettingsScreen()
        })
        
        themeComposable(m3e, Routes.GALLERY, backgroundInContent = true, content = backable { GalleryScreen(nav) })
        
        themeComposable(m3e, Routes.SHAPE, backgroundInContent = true, content = backable {
            com.netmusiclite.ui.screens.guide.GuideShapeScreen(
                onNext = { nav.popBackStackSafely() },
                confirmText = "完成",
            )
        })
        
        //   音量页 / 列表页方向各自「正 / 反」，点选即落盘并立即生效（见 data/RotaryTuning）
        themeComposable(m3e, Routes.ROTARY, backgroundInContent = true, content = backable {
            com.netmusiclite.ui.screens.settings.RotaryTuningScreen()
        })
        themeComposable(m3e, Routes.DISCLAIMER, backgroundInContent = true, content = backable { DisclaimerScreen(nav) })

        themeComposable(m3e, Routes.CODE_REFERENCES, backgroundInContent = true, content = backable {
            com.netmusiclite.ui.screens.settings.CodeReferencesScreen()
        })
        themeComposable(m3e, Routes.ABOUT, backgroundInContent = true, content = backable { AboutScreen(nav) })

        themeComposable(m3e, Routes.DONATE, backgroundInContent = true, content = backable { DonateScreen(nav) })
        }

        } // end if (contentReady)：重量级导航图组合结束（这段耗时被启动浮层遮住）
        
        //   仅非 ColorOS 机型显示（触发点按 DeviceCompat.useInAppVolume 分流，见 InAppVolume 头注）。
        com.netmusiclite.ui.components.VolumeHost()
        // 启动加载浮层：盖在目标页上方，目标页首帧落屏后才淡出（见上面的启动编排）
        androidx.compose.animation.AnimatedVisibility(
            visible = showSplash,
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(220)),
            modifier = Modifier.fillMaxSize(),
        ) {
            
            //   外观模式 = 封面模糊时，底图落库会让全 App 明暗翻转（CoverBackdrop.autoLight）
            //   —— 预取命中时这正落在浮层还挂着的窗口里，浮层底色/文字会硬切一次。
            //   这两个动画把翻转溶解成 320ms 的颜色过渡（浮层内容极轻，逐帧重组无成本）。
            val splashBg by androidx.compose.animation.animateColorAsState(
                com.netmusiclite.ui.theme.Bg,
                androidx.compose.animation.core.tween(320), label = "splashBg",
            )
            val splashInk by androidx.compose.animation.animateColorAsState(
                com.netmusiclite.ui.theme.TextPrimary,
                androidx.compose.animation.core.tween(320), label = "splashInk",
            )
            androidx.compose.foundation.layout.Column(
                modifier = Modifier
                    .fillMaxSize()
                    
                    //   跳过浮层下方内容的绘制 —— 于是「揭开那一帧」才第一次真正画播放页
                    
                    //   留 0.5% 透光（肉眼与纯色底完全无异）强制下方内容在浮层期间就已绘制，
                    //   首绘成本落在被遮挡的窗口里，揭开变成纯 alpha 动画。
                    .background(splashBg.copy(alpha = 0.995f)),
                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            ) {
                
                //   启动浮层图标从 Play 符号换成与桌面启动器一致的自适应图标复刻
                //   （白底圆 + ic_launcher_foreground 前景矢量 —— mipmap 的
                //   AdaptiveIconDrawable 无法被 painterResource 加载，与关于页同一套拼法）。
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFFFFFF))
                        .border(1.dp, com.netmusiclite.ui.theme.TextTertiary.copy(alpha = 0.55f), CircleShape),
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) {
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(com.netmusiclite.R.drawable.ic_launcher_foreground),
                        contentDescription = "NetMusicLite",
                        modifier = Modifier.size(58.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                androidx.compose.material3.Text(
                    "NetMusicLite",
                    fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    color = splashInk,
                )
            }
        }
    }
}

private fun onSystemBack(nav: NavHostController): Boolean {
    val route = nav.currentBackStackEntry?.destination?.route ?: return true
    if (route == Routes.HOME) return false
    // 返回同样过节流：某些 ROM 会把一次右滑派发成两次系统 back，第二次必须吞掉，
    // 否则会在转场中途连退两层（正是 LayoutNode Owner 被提前清空的高危时机）。
    if (nav.popBackStackSafely()) return true
    if (route == Routes.PLAYER) {
        val rootExit = SystemBackRouter.playerRootExit
        if (rootExit != null) {
            rootExit()
        } else {
            TransitionCoordinator.withGesturePop(220) {
                nav.navigateWithMotion(Routes.HOME, NavMotionSpec(NavMotionKind.Slide))
            }
        }
        return true
    }
    return true
}

 
fun NavHostController.backToHome() {
    navigateWithMotion(Routes.HOME, NavMotionSpec(NavMotionKind.Directional)) {
        popUpTo(0) { inclusive = true }
    }
}

private val AMBIENT_SURFACE_ROUTES = setOf(Routes.PLAYER, Routes.LYRICS, Routes.MORE)

internal const val NAV_MS = 380
internal val NavGlide = CubicBezierEasing(0.22f, 0.12f, 0.18f, 1f)

/* ==========================================================================================
 * 轻舟「缩放」转场规格（2026-10-01 真机录屏逐帧反解，非调参）
 * ------------------------------------------------------------------------------------------
 * 取证方式：手表 OWW261（466×466 圆屏 / API 30）录「更多 → 设置」与「设置 → 更多」两组
 * 入退栈转场。screenrecord 是**变帧率**容器，抽帧必须 `-fps_mode passthrough` 保真实时间轴，
 * 时间基准一律取 ffprobe 的 pts_time；缩放用「末帧为模板 + AFFINE 缩放 + 归一化互相关取峰」
 * 反解，并用「行块左右边缘跨度」几何量测交叉校验（两法同结论）。
 *
 * 轻舟 UI 里可直接读到的值：过渡动画 =「缩放」，动画时长 = 350ms（可调，拉到最大实测 494ms）。
 * 两次录制（T=350ms / T=494ms）归一化后曲线重合，证明曲线形状与时长无关。
 *
 * 实测结论：
 *   ① 缩放原点 = 屏幕正中。几何量测每一帧的放大中心恒为 (0.496, 0.496)，无一帧漂移。
 *      （2026-10-02 用户要求「所有缩放动画打开中心由使用场景点击位置而定」→ 本实现
 *        有意不照搬这一条：原点改为**手指触点**（见 TransitionCoordinator.noteTap /
 *        navigateWithMotion），无法取到新鲜触点时才回退这里的屏幕正中。曲线/时长/淡入
 *        仍全部按下方实测值。）
 *   ② 入页缩放 0.50 → 1.00，**带回弹**：峰值 1.038 @ 进度 62%，随后单调落回 1.00。
 *      （「Flutter 官方缩放是 0.85→1.00 单调不过冲」在这里对不上：官方
 *        ZoomPageTransitionsBuilder 的 _scaleCurveSequence 峰值恰为 1.000，不产生过冲；
 *        实测 1.038 且模板匹配 / 几何量测两法交叉确认，所以那套参数不能用。）
 *      拟合（T=350ms，20 点，RMS 0.0013）：begin 0.4994，Cubic(0.170, 1.012, 0.369, 1.215)
 *      拟合（T=494ms，26 点，RMS 0.0036）：begin 0.5193，Cubic(0.097, 0.966, 0.306, 1.232)
 *      取两组均值 → [QZ_FROM] / [QzZoom]。
 *   ③ 入页内容淡入：α 0.30(t=43ms) → 0.63 → 0.80 → 0.97 → 1.00，约在总时长 32% 处到位。
 *      （线性回归 frame ≈ α·模板 + β 给出 **β≈0**，说明新页是叠在**纯黑**上淡入，
 *        不是与旧页交叉溶合。）→ [QZ_FADE_IN_MS]
 *   ④ 退页**完全不缩放**：旧页模板在环形区域拟合恒为 1.000（NCC 0.996~0.999，四帧无漂移），
 *      只是变暗：亮度因子 0.951 → 0.777 → 0.718 → 0.643 → 0.562，外推总时长 ~46% 处归零。
 *      → 退页只 fadeOut，不加 scale。（淡出的时长/缓动 2026-10-02 因透底残留 bug 有微调，
 *        见 [QZ_FADE_OUT_MS] —— 轻舟这里能线性收尾是因为新页不透明能盖住旧页，本实现不能。）
 *   ⑤ 返回 = 入场曲线的**时间反演**：退栈 494ms 里前 38% 仍是 1.000→1.038→1.000 的回弹，
 *      之后才收向 0.50；被揭示的下层页同样不缩放，只在后半程淡入。
 *      （2026-10-02：实现不照搬时间反演 —— 那前 38% 的反向放大读起来就是「犹豫」。
 *        改用同形镜像 [QzZoom]：1.000 → 0.462@62% → 0.500，快起步 + 收尾回弹。）
 *
 * 与 NetMusicLite 上一版「点击缩放」的差异（有意为之，为对齐轻舟）：
 *   - 起点 0.84 → 0.50，曲线由零过冲的 NavGlide 换成带回弹的 QzZoom；
 *   - 缩放原点：轻舟录屏虽是固定正中，但 2026-10-02 起**改用手指触点**（用户要求
 *     「打开中心由使用场景点击位置而定」）；旧版取的是被点控件中心，粒度不够细；
 *   - 退页由「反向放大到 108% + 延迟淡出」改成**只淡出、不缩放**（返回缩放只加在
 *     popExit 的缩向触点分支上）。
 *   - 退页消隐曲线：轻舟的退页「只能」线性收尾，因为新页有不透明体垫纯黑（③ 的 β≈0）；
 *     本 App 播放器组页面透底（壁纸在全局层），线性淡出会让两页内容同屏混合成大块残留
 *     （2026-10-02 用户 bug：点击更多时播放页画面残留）—— 改为 [QzFadeOut] 二次加速消隐
 *     + 130ms，混合峰值 0.49→0.28，且返回方向 popEnter/popExit 两窗口对齐 [220,350]。
 * ========================================================================================== */

/*
 * ★ 2026-10-16 说明：本组常量曾短暂改成「系统打开应用」的规格（入页 0.20→1.00 / 180ms /
 *   单调无过冲 / 退页缩到 0.85），**已按用户要求回退** —— 用户口径「回弹效果要保留原来的，
 *   我要你改的是他（参照）的连贯的过渡动画」，即曲线/时长/回弹全部保持轻舟那套实测值不动。
 *   回退时的参照录屏分析结论（含 30fps 精度边界）已移入项目记忆，不再留在代码里误导。
 */

private const val M3E_EXIT_MS = 400
private val M3E_EXIT_EASING = NavGlide

 
internal const val QZ_MS = 350

 
private const val QZ_FROM = 0.50f

 
internal val QzZoom = CubicBezierEasing(0.20f, 0.76f, 0.26f, 1.10f)

/*
 * 入页缩放用 [QzZoom]（带回弹）。退场自 2026-12-06 起**不再走缩放** —— 改成与 m3e 同款的
 * 整窗右移滑出（见 [M3E_EXIT_MS]），所以这里不再有「退场缩放缓动」这一项。
 * 历史方案（QzZoomBack 时间反演 / QzExitMono 单调）随缩放退出一起作废。
 */

 
private const val QZ_FADE_IN_MS = 112

private const val QZ_FADE_OUT_MS = 130

/*
 * ★ 2026-12-06：QZ_POP_DELAY_MS / QZ_POP_FADE_MS / QZ_POP_SCALE 三个常量已删除。
 *   它们是 2026-11-21（衔接流畅度）与 11-22（退出卡顿）两轮「缩放式退场」的调参遗留，
 *   在 12 月改成整窗滑出后已无人引用；继续留着只会让下一个人误以为退场还在缩放。
 */

 
private val QzFadeIn = CubicBezierEasing(0.25f, 0.46f, 0.45f, 0.94f)

private val QzFadeOut = CubicBezierEasing(0.25f, 0.46f, 0.45f, 0.94f)

private fun <T> navSpec(ms: Int = NAV_MS) = tween<T>(ms, easing = NavGlide)

@Composable
private fun SearchRoute(
    nav: NavHostController,
    entry: androidx.navigation.NavBackStackEntry,
    initialQuery: String?,
    m3e: Boolean,
) {
    var inputFocused by remember { mutableStateOf(false) }
    SwipeBackBox(
        onBack = { nav.popBackStackSafely() },
        onSwipeLeft = {
            if (!inputFocused) {
                nav.navigateWithMotion(Routes.PLAYER, NavMotionSpec(NavMotionKind.Slide))
            }
        },
        nativeNavigation = m3e,
        revealPreviousOnSwipe = !m3e,
    ) {
        Box(Modifier.fillMaxSize()) {
            if (m3e) {
                com.netmusiclite.ui.components.AppBackground(
                    route = entry.destination.route, prepareResources = false,
                )
            }
            SearchScreen(
                nav,
                initialQuery = initialQuery,
                onInputFocusChange = { inputFocused = it },
            )
        }
    }
}

