package com.netmusiclite.ui.screens.player

import com.netmusiclite.ui.components.sinkFromCenter
import com.netmusiclite.ui.m3e.m3eSinkFromCenter

import com.netmusiclite.ui.components.WatchLoading

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.netmusiclite.data.HistoryStore
import com.netmusiclite.data.CoverBackdrop
import com.netmusiclite.data.ImageBlur
import com.netmusiclite.data.MediaSaver
import com.netmusiclite.data.MusicGateway
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.SessionStore
import com.netmusiclite.data.Song
import com.netmusiclite.data.SongBaikeData
import com.netmusiclite.ui.components.CenterHint
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.components.AppListPage
import com.netmusiclite.ui.components.AppNoticeToast
import com.netmusiclite.ui.components.SongCover
import com.netmusiclite.ui.components.StackedSongCard
import com.netmusiclite.ui.components.SwipeBackFader
import com.netmusiclite.ui.components.formatDate
import com.netmusiclite.ui.components.pressStretch
import com.netmusiclite.ui.components.rememberAutoClearMessage
import com.netmusiclite.ui.components.rememberStableVisibility
import com.netmusiclite.ui.components.songCoverModel
import com.netmusiclite.ui.nav.Routes
import com.netmusiclite.ui.nav.NavMotionKind
import com.netmusiclite.ui.nav.NavMotionSpec
import com.netmusiclite.ui.nav.OverlayBackHandler
import com.netmusiclite.ui.nav.navigateWithMotion
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.OnAccent
import com.netmusiclite.ui.theme.Separator
import com.netmusiclite.ui.theme.SurfaceGlass
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SongBaikeScreen(nav: NavHostController, songId: Long) {
    var song by remember { mutableStateOf(Song(songId, "", "", 0, "", 0, 0, null)) }
    var baike by remember { mutableStateOf<SongBaikeData?>(null) }
    var loading by remember { mutableStateOf(true) }
    var showCover by remember { mutableStateOf(false) }
    
    //   复制歌名后复用页内现成的 AppNoticeToast + rememberAutoClearMessage（2.2s 自动消失，
    //   与封面浮层的「右滑退出」提示同一套），不另造弹窗组件。
    //   Context 在本层取一次即可（剪贴板是系统服务，不需要 Activity 级作用域）。
    val ctx = LocalContext.current
    val (copyToast, showCopyToast) = rememberAutoClearMessage()

    LaunchedEffect(songId) {
        val cur = PlayerEngine.current?.takeIf { it.id == songId }
        if (cur != null) {
            song = cur
        } else {
            song = runCatching { MusicGateway.songDetail(listOf(songId)) }.getOrDefault(emptyList())
                .firstOrNull() ?: song
        }
        baike = runCatching { MusicGateway.songBaike(song, SessionStore.uid) }.getOrNull()
        loading = false
    }

    Box(Modifier.fillMaxSize()) {
        
        // AppListPage 内部已按 StackedCardList 同口径横向收窄，长列表滚到圆屏弧区也不会被裁。
        
        //   m3e 下用 SINK —— 不调用 transformedHeight（不压缩条目占位），也不提供
        //   SurfaceTransformation（Material 卡片不做缩放形变），卡片按真实高度平铺滚动。
        AppListPage(horizontalInsetPx = 10, m3eMode = com.netmusiclite.ui.m3e.M3eListMode.SINK) {

            item(key = "songinfo") {
                SongInfoCard(
                    song = song,
                    loading = loading,
                    baike = baike,
                    onAlbum = {
                        nav.navigateWithMotion(
                            Routes.albumDetail(song.albumId),
                            NavMotionSpec(NavMotionKind.Pill),
                        )
                    },
                    onCover = {
                        showCover = true
                    },
                    
                    //   歌名还没加载出来（空串）时直接忽略：复制空串没有意义，而且此时按钮本身也不显示
                    //   （见 SongInfoCard 内的判据），这里再防一道。
                    onCopy = {
                        val title = song.title
                        if (title.isNotBlank()) {
                            runCatching {
                                (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                                    ?.setPrimaryClip(ClipData.newPlainText("歌曲名", title))
                            }
                            showCopyToast("歌曲名已复制")
                        }
                    },
                )
            }

            
            
            // 对应 creativeType = songTag / songBizTag / songAward。
            

            

            val tags = baike?.tags.orEmpty()
            if (tags.isNotEmpty()) item(key = "tags") { TagCard("曲风", tags) }
            val bizTags = baike?.bizTags.orEmpty()
            if (bizTags.isNotEmpty()) item(key = "bizTags") { TagCard("推荐标签", bizTags) }
            val awards = baike?.awards.orEmpty()
            if (awards.isNotEmpty()) item(key = "awards") { TagCard("获奖成就", awards, perRow = 1) }

            item(key = "similar_head") {
                Text(
                    "喜欢这首歌的人也爱听",
                    fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }
            val similar = baike?.similar.orEmpty()
            if (similar.isEmpty() && !loading) {
                item(key = "similar_empty") { CenterHint("暂无相似推荐", Modifier.fillMaxWidth().height(120.dp)) }
            }
            itemsIndexed(similar, key = { _, it -> it.id }, contentType = { _, _ -> "song" }) { i, sim ->
                StackedSongCard(song = sim, onClick = {
                    PlayerEngine.playQueue(similar, i)
                    nav.navigateWithMotion(Routes.PLAYER, NavMotionSpec(NavMotionKind.Pill))
                })
            }
        }

        // ② 封面查看浮层（点击卡内「专辑封面」/封面缩略图打开）
        // 快速连点封面/关闭按钮时合并显隐翻转，避免浮层 LayoutNode 在转场中反复增删
        val coverVisible = rememberStableVisibility(showCover)
        AnimatedVisibility(
            visible = coverVisible,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(160)),
        ) {
            CoverViewerOverlay(song = song, onDismiss = { showCover = false })
        }

        
        //   浮层打开时它会被浮层盖住 —— 复制按钮只在信息卡里，不会同时触发，互不干扰。
        AppNoticeToast(copyToast, Modifier.align(Alignment.BottomCenter).padding(bottom = 60.dp))
    }
}

@Composable
private fun SongInfoCard(
    song: Song,
    loading: Boolean,
    baike: SongBaikeData?,
    onAlbum: () -> Unit,
    onCover: () -> Unit,
     
    onCopy: () -> Unit,
) {
    val split = com.netmusiclite.data.AppearancePrefs.isM3e
    val header: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onCover,
                    ),
            ) {
                SongCover(song, 44.dp, shape = RoundedCornerShape(10.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                
                //   歌名用 weight(1f, fill = false)：按内容宽度排、最多占满剩余宽度，
                //   所以按钮**紧贴歌名末尾**而不是被推到卡片右边缘；歌名过长时仍然吃满整行
                //   并走原有的 maxLines=1 + Ellipsis（换行/省略行为与改动前一致）。
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (loading && song.title.isBlank()) WatchLoading(size = 20.dp) else Text(
                        song.title.ifEmpty { "未知歌曲" },
                        fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    // 歌名为空（还在加载）时不显示按钮：复制空串无意义
                    if (song.title.isNotBlank()) {
                        Spacer(Modifier.width(4.dp))
                        CopyTitleButton(onClick = onCopy)
                    }
                }
                Text(song.artist, fontSize = 9.sp, color = TextSecondary, maxLines = 1)
            }
        }
    }
    val details: @Composable () -> Unit = {
        
        //
        
        

        
        

        Text(baike?.memoryTitle ?: "听歌数据", fontSize = 9.sp, color = TextSecondary)
        Spacer(Modifier.height(5.dp))
        val officialCount = baike?.listenCount
        val rankCount = baike?.playCount
        val local = HistoryStore.playCountOf(song.id)
        val officialFirst = baike?.firstListenDate
        val officialWhen = baike?.firstListenWhen
        val rankFirst = baike?.firstPlayMs
        when {
            officialCount != null -> InfoRow("累计听过", if (officialCount > 999) "999+ 次" else "$officialCount 次")
            rankCount != null -> InfoRow("累计听过", "$rankCount 次")
            local > 0 -> InfoRow("本机播放", "$local 次")
            else -> Unit
        }
        val firstLine = officialFirst ?: officialWhen
        val localFirst = HistoryStore.firstTsOf(song.id)
        when {
            firstLine != null -> InfoRow("第一次听", firstLine)
            rankFirst != null -> InfoRow("第一次听", formatDate(rankFirst))
            
            localFirst != null -> InfoRow("本机首次", formatDate(localFirst))
            else -> Unit
        }
        
        if (officialFirst != null && officialWhen != null) InfoNote(officialWhen)
        if (officialCount != null) baike?.listenHint?.let { InfoNote(it) }
        if (officialCount == null && rankCount == null && local <= 0 && firstLine == null &&
            rankFirst == null && localFirst == null
        ) {
            InfoRow("暂无收听记录", "多听听就有了")
        }

        // ③ 所属专辑（可点进专辑详情）
        if (song.albumId > 0) {
            DividerLine()
            Column(
                Modifier
                    .fillMaxWidth()
                    
                    //   这里原本套了 clip(RoundedCornerShape(10.dp))，本意是收束点击水波纹；但下面的
                    //   clickable 已显式 indication = null（无可见反馈），该 clip 只剩副作用 —— 它按
                    //   10dp 圆角裁掉子内容的绘制区，而「所属专辑」9sp 标签从 (0, 0) 起绘，字形左上角
                    //   正好落在圆角弧外被切掉（m3e 玻璃卡片下最显眼）。布局高度与点击区域都由 Column
                    //   自身 bounds 决定，去掉 clip 不影响交互。
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onAlbum,
                    ),
            ) {
                Text("所属专辑", fontSize = 9.sp, color = TextSecondary)
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        song.album.ifEmpty { "-" },
                        fontSize = 11.sp, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(AppIcons.ChevronRight, null, tint = TextSecondary, modifier = Modifier.size(14.dp))
                }
                val pt = baike?.publishTime
                if (pt != null) InfoRow("发行时间", formatDate(pt))
            }
        }

        // ④ 专辑封面入口（打开封面查看浮层）
        DividerLine()
        Row(
            Modifier
                .fillMaxWidth()
                
                //   否则行首 14dp 图标的左上角会被 10dp 圆角切掉一块。
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onCover,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AppIcons.ImageIc, null, tint = TextSecondary, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(8.dp))
            Text("专辑封面", fontSize = 11.sp, color = TextPrimary, modifier = Modifier.weight(1f))
            Text("查看", fontSize = 10.sp, color = Accent)
            Icon(AppIcons.ChevronRight, null, tint = Accent, modifier = Modifier.size(14.dp))
        }
    }
    val chrome = Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(30.dp))
        .background(SurfaceGlass)
        .padding(horizontal = 16.dp, vertical = 12.dp)
    if (split) {
        Column(Modifier.fillMaxWidth().padding(top = 18.dp)) {
            Column(chrome) { header() }
            Spacer(Modifier.height(7.dp))
            Column(chrome) { details() }
        }
    } else {
        Column(chrome) {
            header()
            DividerLine()
            details()
        }
    }
}

@Composable
private fun CopyTitleButton(onClick: () -> Unit) {
    Box(
        Modifier
            .size(24.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .pressStretch(),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            AppIcons.Copy,
            contentDescription = "复制歌曲名",
            tint = TextSecondary,
            modifier = Modifier.size(13.dp),
        )
    }
}

 
@Composable
private fun DividerLine() {
    Spacer(Modifier.height(11.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(Separator))
    Spacer(Modifier.height(11.dp))
}

@Composable
private fun CoverViewerOverlay(song: Song, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    
    val backThreshold = with(LocalDensity.current) { 40.dp.toPx() }
    val backFader = remember(backThreshold) { SwipeBackFader(backThreshold, scope) }
    val coverModel = songCoverModel(song)
    val uiHidden = CoverBackdrop.uiHidden
    var blurBmp by remember(coverModel, uiHidden) { mutableStateOf<ImageBitmap?>(null) }
    var glowColor by remember(coverModel, uiHidden) { mutableStateOf(Color.White) }
    var saving by remember { mutableStateOf(false) }
    val (toast, showToast) = rememberAutoClearMessage()

    
    OverlayBackHandler { onDismiss() }

    LaunchedEffect(coverModel, uiHidden) {
        if (uiHidden || coverModel == null) return@LaunchedEffect
        val (blur, glow) = withContext(Dispatchers.IO) {
            val req = coil.request.ImageRequest.Builder(ctx)
                .data(coverModel).size(220).allowHardware(false).build()
            val bmp = (coil.Coil.imageLoader(ctx).execute(req).drawable as? BitmapDrawable)?.bitmap
                ?: return@withContext null
            withContext(Dispatchers.Default) {
                val bl = runCatching { ImageBlur.blurScaled(bmp, side = 220, radius = 7, passes = 2) }.getOrNull()
                bl to runCatching { ImageBlur.dominantColor(bmp) }.getOrDefault(Color.White)
            }
        } ?: return@LaunchedEffect
        blurBmp = blur?.asImageBitmap()
        glowColor = glow
    }

    fun save() {
        if (saving) return
        val model = coverModel
        if (model == null) {
            showToast("暂无可保存的封面")
            return
        }
        scope.launch {
            saving = true
            val ok = try {
                withContext(Dispatchers.IO) {
                // The full-size bitmap lives only in this save operation, never in the UI cache.
                    val req = coil.request.ImageRequest.Builder(ctx)
                        .data(model).size(1080).allowHardware(false)
                        .memoryCachePolicy(coil.request.CachePolicy.DISABLED).build()
                    val bmp = (coil.Coil.imageLoader(ctx).execute(req).drawable as? BitmapDrawable)?.bitmap
                    bmp != null && MediaSaver.saveCover(ctx, bmp, song.title, song.artist)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            } finally {
                saving = false
            }
            showToast(if (ok) "已保存到「下载」文件夹" else "保存失败，请重试")
        }
    }

    
    //   旧版根背景是纯黑 Color.Black，而模糊底 blurBmp 是异步解码+盒式模糊（1080 解码在手表上
    //   要数百毫秒），这段时间整屏只有纯黑，模糊图到位后又硬切出来 —— 观感就是闪一下黑。
    //   现在：① 底色改用「歌曲环境色」（SongAmbient 由全局背景层按当前歌曲预先算好，
    //   进入本页时已就绪，立即可见且带该曲色调）② 模糊底图就绪后按 alpha 淡入，不再硬切。
    val blurBgAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (blurBmp != null) 1f else 0f,
        animationSpec = tween(260),
        label = "coverBgFade",
    )
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                
                alpha = backFader.alpha
                translationX = backFader.slidePx
                scaleX = backFader.scale
                scaleY = backFader.scale
            }
            .background(com.netmusiclite.ui.components.SongAmbient.color)
            .pointerInput(Unit) {

                detectHorizontalDragGestures(
                    onDragStart = { backFader.onDragStart() },
                    onDragEnd = {
                        val out = backFader.passedThreshold
                        backFader.onDragEnd(out)
                        if (out) onDismiss()
                    },
                    onDragCancel = { backFader.onDragCancel() },
                ) { change, amount ->
                    change.consume()
                    backFader.onDrag(change, amount)
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
    ) {
        // 边缘区：封面高斯模糊铺满 + 压暗（保证中部封面与按钮可读）
        // 模糊底按 blurBgAlpha 淡入（见上方说明），避免「纯黑 → 模糊」硬切
        blurBmp?.let { bmp ->
            Image(
                bitmap = bmp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = blurBgAlpha },
            )
        }
        
        //   本层底色已随主题翻转为浅色环境色，再叠黑 34% 会让 TextPrimary（浅色主题下是深字）
        //   压在暗底上不可读，改叠白让模糊封面向浅色主题淡化
        Box(
            Modifier.fillMaxSize().background(
                if (com.netmusiclite.ui.theme.isLightTheme) Color.White.copy(alpha = 0.62f)
                else Color.Black.copy(alpha = 0.34f)
            )
        )

        
        // ① 模糊封面以 Screen 混合叠在中心区 = 自然柔光晕 ② 封面主色径向光 ③ 贴封面白微光
        Canvas(Modifier.fillMaxSize()) {
            blurBmp?.let { bmp ->
                val d = 320.dp.toPx()
                drawImage(
                    image = bmp,
                    srcOffset = androidx.compose.ui.unit.IntOffset.Zero,
                    srcSize = androidx.compose.ui.unit.IntSize(bmp.width, bmp.height),
                    dstOffset = androidx.compose.ui.unit.IntOffset(
                        ((size.width - d) / 2f).toInt(),
                        ((size.height - d) / 2f).toInt() - 20.dp.toPx().toInt(), // 与封面 offset(-20dp) 对齐
                    ),
                    dstSize = androidx.compose.ui.unit.IntSize(d.toInt(), d.toInt()),
                    alpha = 0.58f,
                    blendMode = BlendMode.Screen,
                )
            }
            val outerR = size.minDimension * 0.62f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glowColor.copy(alpha = 0.42f), Color.Transparent),
                    center = center, radius = outerR,
                ),
                radius = outerR, center = center,
            )
            val innerR = size.minDimension * 0.30f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.16f), Color.Transparent),
                    center = center, radius = innerR,
                ),
                radius = innerR, center = center,
            )
        }

        // 中部：正方形清晰封面（其下垫一圈淡光提升「浮起」感）
        
        Box(
            Modifier.align(Alignment.Center).offset(y = (-20).dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(170.dp)) {
                val r = size.minDimension / 2f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.10f), Color.Transparent),
                        center = center, radius = r,
                    ),
                    radius = r, center = center,
                )
            }
            val shape = RoundedCornerShape(14.dp)
            Box(Modifier.border(BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)), shape)) {
                SongCover(song, 134.dp, shape = shape)
            }
        }

        // 保存到本地（底部主操作，SVG 下载图标 + 文案）
        
        // 与 134dp 封面之间留出 ≥20dp 空隙
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp)
                .clip(RoundedCornerShape(50))
                .background(Accent)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { save() },
                )
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AppIcons.Download, null, tint = OnAccent, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                if (saving) "保存中…" else "保存到本地",
                fontSize = 11.sp, fontWeight = FontWeight.Normal, color = OnAccent,
            )
        }

        // 右滑退出提示（首屏淡出，仅提示一次观感；无此提示用户不知道手势）
        AppNoticeToast(toast, Modifier.align(Alignment.BottomCenter).padding(bottom = 60.dp))
    }
}

 
@Composable
private fun InfoCard(
    title: String,
    clickable: Boolean = false,
    onClick: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Column(
        Modifier.sinkFromCenter().m3eSinkFromCenter()
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(SurfaceGlass)
            .clickable(
                enabled = clickable,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(title, fontSize = 9.sp, color = TextSecondary)
        Spacer(Modifier.height(6.dp))
        content()
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 11.sp, color = TextSecondary, modifier = Modifier.width(72.dp))
        Text(value, fontSize = 11.sp, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TagCard(title: String, tags: List<String>, perRow: Int = 3) {
    InfoCard(title = title) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            tags.chunked(perRow.coerceAtLeast(1)).forEach { rowTags ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowTags.forEach { tag ->
                        Text(
                            tag, fontSize = 10.sp, color = Accent, maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Accent.copy(alpha = 0.14f))
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }
    }
}

 
@Composable
private fun InfoNote(text: String) {
    Text(
        text,
        fontSize = 10.sp,
        color = TextSecondary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().padding(top = 3.dp),
    )
}
