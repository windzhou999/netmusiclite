package com.netmusiclite.ui.screens.guide

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.netmusiclite.ui.m3e.AdaptiveLazyColumn as LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.netmusiclite.ui.components.CircularSideProgress
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.components.Pressable
import com.netmusiclite.ui.components.estimateProgress
import com.netmusiclite.ui.components.rememberStableVisibility
import com.netmusiclite.ui.components.rotaryCustom
import com.netmusiclite.ui.components.rotaryList
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.OnAccent
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.TextSecondary
import com.netmusiclite.ui.theme.TextTertiary
import com.netmusiclite.ui.theme.screenBg
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

 
private val GuideRed = Color(0xFFEC4141)

 
private const val ROTARY_PAGE_STEP = 100f

private enum class GuideGesture {
    None, Down, Left, Right, Tap, RotaryHint,

     
    M3eHomeRight, M3eHomeLeft, M3eHomeLongPress,
}

private class GuideCard(
    val title: String,
    val fromAsset: String?,
    val toAsset: String?,
    val gesture: GuideGesture,
    val tapY: Float = 0.5f,
)

private val guidePlayerCards = listOf(
    GuideCard("转动表冠调整音量", null, null, GuideGesture.None),
    
    //   紧跟表冠音量卡 —— 用户第一次转表冠若方向不对，下一张正好告诉他去哪调。
    GuideCard("表冠方向不对？", null, null, GuideGesture.RotaryHint),
    GuideCard("下滑进入评论区", "guide_player.jpg", "guide_comments.jpg", GuideGesture.Down),
    GuideCard("左划进入歌词页", "guide_player.jpg", "guide_lyrics.jpg", GuideGesture.Left),
    GuideCard("右滑退回主页", "guide_player.jpg", "guide_home.jpg", GuideGesture.Right),
    
    
    // to 图用用户实拍截图（演示卡与该截图是同一首歌，转场后无缝衔接）
    GuideCard("点歌名进入百科", "guide_player.jpg", "guide_songbaike.jpg", GuideGesture.Tap, tapY = 0.15f),
    GuideCard("点艺人进入主页", "guide_player.jpg", "guide_artist.jpg", GuideGesture.Tap, tapY = 0.26f),
)

 
private val guideClassicHomeCards = listOf(
    GuideCard("主页左划进播放页", "guide_home.jpg", "guide_player.jpg", GuideGesture.Left),
    GuideCard("列表左划进播放页", "guide_fav.jpg", "guide_player.jpg", GuideGesture.Left),
)

private val guideM3eHomeCards = listOf(
    
    // 素材全部为用户实拍截图（assets/guide_m3e_*.jpg），缺图时卡内显示「截图待补充」。
    GuideCard("主页右滑进播放页", "guide_m3e_home.jpg", "guide_m3e_player.jpg", GuideGesture.M3eHomeRight),
    GuideCard("主页左滑开侧栏", "guide_m3e_home.jpg", "guide_m3e_sidebar.jpg", GuideGesture.M3eHomeLeft),
    GuideCard("长按我喜欢抽歌", "guide_m3e_liked.jpg", "guide_m3e_pick.jpg", GuideGesture.M3eHomeLongPress),
)

private val guideM3ePlayerCards = listOf(
    GuideCard("转动表冠调整音量", null, null, GuideGesture.None),
    GuideCard("表冠方向不对？", null, null, GuideGesture.RotaryHint),
    GuideCard("下滑进入评论区", "guide_m3e_player.jpg", "guide_comments.jpg", GuideGesture.Down),
    GuideCard("左划进入歌词页", "guide_m3e_player.jpg", "guide_lyrics.jpg", GuideGesture.Left),
    GuideCard("右滑退回主页", "guide_m3e_player.jpg", "guide_m3e_home.jpg", GuideGesture.Right),
    GuideCard("点歌名进入百科", "guide_m3e_player.jpg", "guide_songbaike.jpg", GuideGesture.Tap, tapY = 0.18f),
    GuideCard("点艺人进入主页", "guide_m3e_player.jpg", "guide_artist.jpg", GuideGesture.Tap, tapY = 0.28f),
)

private fun guideCardsFor(isM3e: Boolean): List<GuideCard> =
    (if (isM3e) guideM3ePlayerCards else guidePlayerCards) +
        (if (isM3e) guideM3eHomeCards else guideClassicHomeCards)

@Composable
fun GuideThemeScreen(onNext: () -> Unit) {
    var selectedM3e by remember { mutableStateOf(com.netmusiclite.data.AppearancePrefs.isM3e) }

    fun applyAndGo() {
        com.netmusiclite.data.AppearancePrefs.setInterfaceStyle(if (selectedM3e) "m3e" else "classic")
        onNext()
    }

    Box(Modifier.fillMaxSize().background(screenBg())) {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(3.2f))
            Text("选择主题", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(Modifier.height(10.dp))
            ThemeOptionCard("默认主题", "经典界面与材质", !selectedM3e) { selectedM3e = false }
            Spacer(Modifier.height(8.dp))
            ThemeOptionCard("Material 主题", "Material 3 Expressive", selectedM3e) { selectedM3e = true }
            Spacer(Modifier.height(14.dp))
            Pressable(onClick = { applyAndGo() }) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Accent)
                        .padding(horizontal = 34.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("确认", fontSize = 12.sp, fontWeight = FontWeight.Normal, color = OnAccent)
                }
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

 
@Composable
private fun ThemeOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Pressable(onClick = onClick) {
        Box(
            Modifier
                .width(196.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(if (selected) Accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
                .then(
                    if (selected) Modifier.border(1.5.dp, Accent, RoundedCornerShape(18.dp))
                    else Modifier,
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    Spacer(Modifier.height(2.dp))
                    Text(subtitle, fontSize = 9.sp, color = TextSecondary)
                }
                if (selected) {
                    Icon(
                        AppIcons.Check,
                        contentDescription = null,
                        tint = Accent,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun M3eAnnounceDialog(onGood: () -> Unit, onLeave: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .width(200.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF2A2A32))
                .padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("更新说明", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(Modifier.height(7.dp))
            Text(
                "感谢使用，更多功能持续完善中。",
                fontSize = 10.sp, lineHeight = 14.sp, color = Color(0xFFD8D8DE), textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(13.dp))
            Pressable(onClick = onGood, modifier = Modifier.fillMaxWidth()) {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Accent)
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("知道了", fontSize = 11.sp, fontWeight = FontWeight.Normal, color = OnAccent)
                }
            }
            Spacer(Modifier.height(7.dp))
            Pressable(onClick = onLeave, modifier = Modifier.fillMaxWidth()) {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.14f))
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("稍后", fontSize = 11.sp, color = Color(0xFFD8D8DE))
                }
            }
        }
    }
}

@Composable
fun GuideScreen(onNext: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    
    val m3e = com.netmusiclite.data.AppearancePrefs.isM3e
    val cards = remember(m3e) { guideCardsFor(m3e) }
    val uiHidden = com.netmusiclite.data.CoverBackdrop.uiHidden
    val pagerState = rememberPagerState(initialPage = 0) { cards.size }
    val scope = rememberCoroutineScope()
    var rotaryAcc by remember { mutableStateOf(0f) }
    Box(
        Modifier
            .fillMaxSize()
            .background(screenBg())
            // 表冠翻卡：累计一格翻一格（animateScrollToPage 内部 MutatorMutex 自带打断旧动画）
            // scope 保持默认 List —— 向导不是音量场景，方向跟随「列表页」开关
            .rotaryCustom { delta ->
                rotaryAcc += delta
                if (abs(rotaryAcc) >= ROTARY_PAGE_STEP) {
                    val step = if (rotaryAcc > 0f) 1 else -1
                    rotaryAcc = 0f
                    val target = (pagerState.currentPage + step).coerceIn(0, cards.lastIndex)
                    if (target != pagerState.currentPage) scope.launch { pagerState.animateScrollToPage(target) }
                }
            },
    ) {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
            val card = cards[page]
            val names = remember(card) { listOfNotNull(card.fromAsset, card.toAsset).distinct() }
            var images by remember(names, uiHidden) {
                mutableStateOf<Map<String, android.graphics.Bitmap?>>(emptyMap())
            }
            LaunchedEffect(names, uiHidden) {
                if (!uiHidden && names.isNotEmpty()) {
                    images = withContext(Dispatchers.IO) {
                        names.associateWith { loadAssetBitmap(ctx, it, 640) }
                    }
                }
            }
            GuideCardPage(
                card = card,
                images = images,
                isCurrent = pagerState.currentPage == page,
                isLast = page == cards.lastIndex,
                onNext = onNext,
            )
        }
        CircularSideProgress(
            progress = {
                (pagerState.currentPage + pagerState.currentPageOffsetFraction) / (cards.size - 1).toFloat()
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun GuideCardPage(
    card: GuideCard,
    images: Map<String, android.graphics.Bitmap?>,
    isCurrent: Boolean,
    isLast: Boolean,
    onNext: () -> Unit,
) {
    
    // （末卡为「下一步」按钮）；原「等演示动画跑一轮再浮现」的 1.5s/3s 延迟整体取消。
    
    //   用最短驻留把翻转合并，避免提示区 AnimatedVisibility 反复增删 LayoutNode。
    val hintVisible = rememberStableVisibility(isCurrent, minOnMs = 180L, minOffMs = 240L)
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        
        // 上方标题区 19dp、下方提示区 38dp 不对称，按此配比后 140dp 演示区恰好落在屏幕几何中心。
        Spacer(Modifier.weight(3.24f))
        // 标题 ≤8 字（96dp）：下移后位于 y≈28dp，圆屏弧宽约 150dp，短标题一律无裁切风险
        Text(
            card.title,
            fontSize = 12.sp, lineHeight = 15.sp,
            fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1,
        )
        Spacer(Modifier.height(4.dp))
        when (card.gesture) {
            GuideGesture.RotaryHint -> GuideRotaryHintCard()
            GuideGesture.None -> GuideVolumeCard()
            GuideGesture.Tap -> GuideTapDemo(card, images)
            
            GuideGesture.M3eHomeRight,
            GuideGesture.M3eHomeLeft,
            GuideGesture.M3eHomeLongPress -> GuideM3eHomeDemo(card, images)
            else -> GuideGestureDemo(card, images)
        }
        Spacer(Modifier.height(4.dp))
        // 34dp 固定提示区：AnimatedVisibility 直接挂在 Column 下（嵌套 Box 会触发
        // Compose 布局作用域标记冲突，编译不过）；未显示时高度照占，保住整卡布局
        AnimatedVisibility(
            visible = hintVisible,
            modifier = Modifier.fillMaxWidth().height(34.dp),
            enter = fadeIn(tween(240)) + scaleIn(initialScale = 0.85f, animationSpec = tween(240)),
            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.85f, animationSpec = tween(140)),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (isLast) {
                    Pressable(onClick = onNext) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Accent)
                                .padding(horizontal = 38.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("下一步", fontSize = 12.sp, fontWeight = FontWeight.Normal, color = OnAccent)
                        }
                    }
                } else {
                    SwipeNextHint()
                }
            }
        }
        Spacer(Modifier.weight(1f))
    }
}

 

@Composable
private fun GuideRotaryHintCard() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(150.dp),
    ) {
        Text(
            "设置 → 表冠适配",
            fontSize = 11.sp, lineHeight = 14.sp,
            fontWeight = FontWeight.Normal, color = Accent, maxLines = 1,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "音量页 / 列表页\n各可调「正 / 反」",
            fontSize = 9.sp, lineHeight = 13.sp,
            color = TextSecondary, textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun GuideVolumeCard() {
    Column(
        modifier = Modifier.height(140.dp).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.size(84.dp).clip(CircleShape).background(Accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(AppIcons.Volume, contentDescription = null, tint = Accent, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(7.dp))
        Text("转动手表右侧的表冠", fontSize = 10.sp, lineHeight = 14.sp, color = TextSecondary)
        Spacer(Modifier.height(4.dp))
        Text(
            "自定义主题更好看",
            fontSize = 10.sp, lineHeight = 14.sp,
            fontWeight = FontWeight.Normal, color = GuideRed,
        )
    }
}

@Composable
private fun GuideGestureDemo(card: GuideCard, images: Map<String, android.graphics.Bitmap?>) {
    val demo = 140.dp
    val transition = rememberInfiniteTransition(label = "guideDemo")
    val tS = transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2800, easing = LinearEasing)),
        label = "cycle",
    )
    val from = card.fromAsset?.let { images[it] }
    val to = card.toAsset?.let { images[it] }
    val dirX = when (card.gesture) { GuideGesture.Left -> -1f; GuideGesture.Right -> 1f; else -> 0f }
    val dirY = if (card.gesture == GuideGesture.Down) 1f else 0f
    Box(
        Modifier
            .size(demo)
            .graphicsLayer { alpha = blinkAt(tS.value) }
            .clip(CircleShape)
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        // to 图在下层（从反方向滑入），from 图在上层（沿手势方向滑出）
        if (to != null) {
            Image(
                to.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    val e = easeAt(tS.value)
                    translationX = -dirX * demo.toPx() * (1f - e)
                    translationY = -dirY * demo.toPx() * (1f - e)
                },
            )
        }
        if (from != null) {
            Image(
                from.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    val e = easeAt(tS.value)
                    translationX = dirX * demo.toPx() * e
                    translationY = dirY * demo.toPx() * e
                },
            )
        }
        if (from == null || to == null) {
            Text("截图待补充", fontSize = 9.sp, color = TextTertiary)
        }
        // 手指：沿方向从 -20dp 划到 +20dp
        GuideFinger(
            modifier = Modifier.graphicsLayer {
                val e = easeAt(tS.value)
                val reach = e * 40f - 20f
                translationX = dirX * reach.dp.toPx()
                translationY = dirY * reach.dp.toPx()
                alpha = fingerAlphaAt(tS.value)
            },
        )
    }
}

@Composable
private fun GuideTapDemo(card: GuideCard, images: Map<String, android.graphics.Bitmap?>) {
    val demo = 140.dp
    val transition = rememberInfiniteTransition(label = "guideTap")
    val tS = transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing)),
        label = "cycle",
    )
    val from = card.fromAsset?.let { images[it] }
    val to = card.toAsset?.let { images[it] }
    Box(
        Modifier
            .size(demo)
            .graphicsLayer { alpha = blinkAt(tS.value) }
            .clip(CircleShape)
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        // to 图在下层：按压后交叉溶解浮现
        if (to != null) {
            Image(
                to.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = tapFadeAt(tS.value) },
            )
        }
        if (from != null) {
            Image(
                from.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 1f - tapFadeAt(tS.value) },
            )
        }
        if (from == null || to == null) {
            Text("截图待补充", fontSize = 9.sp, color = TextTertiary)
        }
        // 热点涟漪：随手指出现，按压瞬间扩散淡出（圆心 = 热点坐标）
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .graphicsLayer {
                    val e = pressRippleAt(tS.value)
                    translationY = demo.toPx() * card.tapY - size.height / 2f
                    val s = 0.72f + e * 1.1f
                    scaleX = s
                    scaleY = s
                    alpha = tapFingerAlphaAt(tS.value) * (1f - e) * 0.55f
                }
                .size(26.dp)
                .clip(CircleShape)
                .background(Color.White),
        )
        // 手指：从热点下方 26dp 滑到热点 → 下压回弹 → 淡出
        GuideFinger(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .graphicsLayer {
                    val arrive = fingerArriveAt(tS.value)
                    translationY = demo.toPx() * card.tapY - size.height / 2f +
                        (1f - arrive) * 26.dp.toPx() + pressDipDp(tS.value).dp.toPx()
                    alpha = tapFingerAlphaAt(tS.value)
                },
        )
    }
}

@Composable
private fun GuideM3eHomeDemo(card: GuideCard, images: Map<String, android.graphics.Bitmap?>) {
    val demo = 140.dp
    val transition = rememberInfiniteTransition(label = "guideM3eHome")
    val tS = transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2800, easing = LinearEasing)),
        label = "cycle",
    )
    val from = card.fromAsset?.let { images[it] }
    val to = card.toAsset?.let { images[it] }
    Box(
        Modifier
            .size(demo)
            .graphicsLayer { alpha = blinkAt(tS.value) }
            .clip(CircleShape)
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        // 主页实拍垫底（用户提供的 M3E 主页截图）
        if (from != null) {
            Image(
                from.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        when (card.gesture) {
            GuideGesture.M3eHomeRight -> {
                // 播放页实拍从右侧滑入（与真实右滑手势同向）
                val e = easeAt(tS.value)
                if (to != null) {
                    Image(
                        to.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            translationX = demo.toPx() * (1f - e)
                            alpha = e
                        },
                    )
                }
                GuideFinger(
                    modifier = Modifier.graphicsLayer {
                        translationX = (easeAt(tS.value) * 42f - 21f).dp.toPx()
                        alpha = fingerAlphaAt(tS.value)
                    },
                )
            }

            GuideGesture.M3eHomeLeft -> {
                // 侧栏展开态实拍从右侧滑入（真实实现：侧栏自右向左移入，主页内容缩小左移）
                val e = easeAt(tS.value)
                if (to != null) {
                    Image(
                        to.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            translationX = demo.toPx() * 0.30f * (1f - e)
                            alpha = e
                        },
                    )
                }
                GuideFinger(
                    modifier = Modifier.graphicsLayer {
                        translationX = -(easeAt(tS.value) * 42f - 21f).dp.toPx()
                        alpha = fingerAlphaAt(tS.value)
                    },
                )
            }

            else -> {
                // 长按：按压脉冲 + 溶解到抽歌页实拍（0.8s 长按成立 → 进入抽歌页）
                val ripple = pressRippleAt(tS.value)
                if (to != null) {
                    Image(
                        to.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().graphicsLayer { alpha = tapFadeAt(tS.value) },
                    )
                }
                Box(
                    Modifier.align(Alignment.Center).offset(y = 16.dp)
                        .size(56.dp)
                        .graphicsLayer {
                            val s = 0.9f + ripple * 1.4f
                            scaleX = s
                            scaleY = s
                            alpha = (1f - ripple) * 0.5f
                        }
                        .clip(CircleShape)
                        .background(Color.White),
                )
                GuideFinger(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset(y = 16.dp)
                        .graphicsLayer { translationY = (1f - fingerArriveAt(tS.value)) * 26.dp.toPx() }
                        .graphicsLayer { alpha = tapFingerAlphaAt(tS.value) },
                )
            }
        }
    }
}

 
@Composable
private fun GuideFinger(modifier: Modifier = Modifier, height: Dp = 28.dp) {
    if (com.netmusiclite.data.AppearancePrefs.isM3e) {
        androidx.wear.compose.material3.Icon(
            imageVector = Icons.Rounded.TouchApp,
            contentDescription = null,
            modifier = modifier.size(width = height * 0.74f, height = height),
            tint = androidx.wear.compose.material3.MaterialTheme.colorScheme.onSurface,
        )
        return
    }
    Canvas(modifier.size(width = height * 0.74f, height = height)) {
        val cx = size.width / 2f
        val r = size.height * 0.30f
        val path = Path().apply {
            addOval(Rect(cx - r, 0f, cx + r, r * 2f))
            addRoundRect(
                RoundRect(
                    left = cx - r * 1.05f, top = r * 1.45f,
                    right = cx + r * 1.05f, bottom = size.height,
                    radiusX = r * 0.85f, radiusY = r * 0.85f,
                ),
            )
        }
        translate(1.2f, 2.4f) { drawPath(path, Color.Black.copy(alpha = 0.25f)) }
        drawPath(path, Color.White)
        drawPath(path, Color(0xFF9A9AA0), style = Stroke(1.1f))
    }
}

 
@Composable
private fun SwipeNextHint() {
    val transition = rememberInfiniteTransition(label = "swipeHint")
    val dxS = transition.animateFloat(
        initialValue = 7f, targetValue = -7f,
        animationSpec = infiniteRepeatable(tween(760, easing = LinearEasing), RepeatMode.Reverse),
        label = "dx",
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("滑动看下一张", fontSize = 9.sp, color = TextSecondary)
        Spacer(Modifier.width(7.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.graphicsLayer { translationX = dxS.value.dp.toPx() },
        ) {
            Icon(AppIcons.ChevronLeft, contentDescription = null, tint = Accent, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(2.dp))
            GuideFinger(height = 14.dp)
        }
    }
}

 
private fun smoothStep(x: Float): Float = x * x * (3f - 2f * x)

 
private fun easeAt(t: Float): Float = smoothStep(((t - 0.15f) / 0.45f).coerceIn(0f, 1f))

 
private fun blinkAt(t: Float): Float =
    (t / 0.035f).coerceAtMost(1f) * ((1f - t) / 0.035f).coerceAtMost(1f)

 
private fun fingerAlphaAt(t: Float): Float = when {
    t < 0.10f -> 0f
    t < 0.16f -> (t - 0.10f) / 0.06f
    t < 0.54f -> 1f
    else -> ((0.62f - t) / 0.08f).coerceAtLeast(0f)
}

 
private fun fingerArriveAt(t: Float): Float = smoothStep(((t - 0.12f) / 0.26f).coerceIn(0f, 1f))

 
private fun pressRippleAt(t: Float): Float = smoothStep(((t - 0.38f) / 0.22f).coerceIn(0f, 1f))

 
private fun pressDipDp(t: Float): Float = when {
    t < 0.38f -> 0f
    t < 0.48f -> (t - 0.38f) / 0.10f * 2.5f
    t < 0.58f -> (1f - (t - 0.48f) / 0.10f) * 2.5f
    else -> 0f
}

 
private fun tapFadeAt(t: Float): Float = smoothStep(((t - 0.46f) / 0.18f).coerceIn(0f, 1f))

 
private fun tapFingerAlphaAt(t: Float): Float = when {
    t < 0.10f -> 0f
    t < 0.16f -> (t - 0.10f) / 0.06f
    t < 0.68f -> 1f
    else -> ((0.78f - t) / 0.10f).coerceAtLeast(0f)
}

@Composable
fun GuideDonateScreen(onDone: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val wechat = remember { loadAssetBitmap(ctx, "donate_wechat.png", 640) }
    val alipay = remember { loadAssetBitmap(ctx, "donate_alipay.jpg", 640) }
    val listState = rememberLazyListState()
    val progress by remember(listState) {
        derivedStateOf { estimateProgress(listState, com.netmusiclite.ui.m3e.listLayoutInfo(listState).totalItemsCount) }
    }
    Box(
        Modifier.fillMaxSize().background(screenBg()).rotaryList(listState),
    ) {
        LazyColumn(
            state = listState,
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 70.dp),
        ) {
            item(key = "top") { Spacer(Modifier.height(30.dp)) }
            item(key = "title") {
                Text("捐赠作者", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            }
            item(key = "wechat") { GuideDonateCode(wechat, "微信收款码待补充") }
            item(key = "alipay") { GuideDonateCode(alipay, "支付宝收款码待补充") }
            item(key = "thanks") {
                Text(
                    "感谢你的支持，这是我更新的最大动力",
                    fontSize = 9.sp, color = TextTertiary, lineHeight = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                )
            }
        }
        Pressable(
            onClick = onDone,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp),
        ) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Accent)
                    .padding(horizontal = 32.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("开始使用", fontSize = 12.sp, fontWeight = FontWeight.Normal, color = OnAccent)
            }
        }
        CircularSideProgress(progress = { progress }, modifier = Modifier.fillMaxSize())
    }
}

 
@Composable
private fun GuideDonateCode(bmp: android.graphics.Bitmap?, fallback: String) {
    Box(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (bmp != null) {
            Image(
                bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .width(158.dp)
                    .aspectRatio(bmp.width.toFloat() / bmp.height.toFloat())
                    .clip(RoundedCornerShape(16.dp)),
            )
        } else {
            Box(
                Modifier
                    .size(158.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White),
                contentAlignment = Alignment.Center,
            ) {
                Text(fallback, fontSize = 10.sp, color = Color(0xFF8A8A8E), textAlign = TextAlign.Center)
            }
        }
    }
}

internal fun loadAssetBitmap(
    ctx: android.content.Context,
    name: String,
    maxDim: Int,
): android.graphics.Bitmap? = runCatching {
    val bytes = ctx.assets.open(name).use { it.readBytes() }
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= maxDim || bounds.outHeight / (sample * 2) >= maxDim) {
        sample *= 2
    }
    val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
}.getOrNull()
