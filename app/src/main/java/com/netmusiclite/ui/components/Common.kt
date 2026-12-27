package com.netmusiclite.ui.components

import com.netmusiclite.ui.m3e.m3eSwipeLeft
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.BgElevated
import com.netmusiclite.ui.theme.LocalUiScale
import com.netmusiclite.ui.theme.SurfaceGlass
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.TextSecondary
import com.netmusiclite.ui.theme.playLightTheme
import com.netmusiclite.ui.theme.PlayBgElevated
import com.netmusiclite.ui.theme.PlaySurfaceGlass
import com.netmusiclite.ui.theme.PlaySurfaceGlassBorder
import com.netmusiclite.ui.theme.PlayTextPrimary
import com.netmusiclite.ui.nav.NavMotionKind
import com.netmusiclite.ui.nav.OverlayBackHandler
import com.netmusiclite.ui.nav.QzZoom
import com.netmusiclite.ui.nav.TransitionCoordinator
import com.netmusiclite.ui.theme.T
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

 
private val GLASS_HIGHLIGHT_BRUSH = Brush.verticalGradient(
    0f to Color.White.copy(alpha = 0.16f),
    0.35f to Color.Transparent,
)

@Composable
fun Modifier.glassEdgeHighlight(shape: Shape): Modifier =
    if (!com.netmusiclite.data.AppearancePrefs.isM3e && com.netmusiclite.data.BackgroundStore.cardGlass)
        this.border(BorderStroke(1.dp, PlaySurfaceGlassBorder.copy(alpha = if (playLightTheme) 0.14f else 0.24f)), shape)
    else this

private fun ambientBaseIsFlat(): Boolean {
    val c = SongAmbient.color
    return c.red + c.green + c.blue < 0.15f
}

@Composable
fun Modifier.frostedGlass(
    shape: Shape,
    fill: Color = PlaySurfaceGlass,
    forceGlass: Boolean = false,
    

    blackVeil: Boolean = false,
): Modifier {
    if (forceGlass && playerCoverGlassMatchesBackground()) {
        if (blackVeil) {
            // 固定黑纱：素材仍是身后那张模糊封面（磨砂感来自底图），只把薄纱换成黑。
            // 15% 与 PlayerCoverGlass 的 CONTRAST_ALPHA 同值（那边是 private，这里写字面量）。
            return this.clip(shape).drawBehind {
                drawRect(Color.Black.copy(alpha = 0.15f))
            }
        }
        
        //   直接透出页面正在画的模糊封面，只叠一层按**控件所在位置局部背景亮度**反算的 shade
        //   （亮底叠黑 15% / 暗底叠白解 1.15 倍）。第一版用整图平均亮度，渐变封面上局部只差
        //   2~6%，达不到 15%；这里用 onGloballyPositioned 拿到控件中心在窗口里的坐标再取样。
        val windowSize = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
        var centerPx by remember { mutableStateOf(Offset.Zero) }
        return this
            .onGloballyPositioned { coords ->
                val p = coords.positionInWindow()
                centerPx = Offset(p.x + coords.size.width / 2f, p.y + coords.size.height / 2f)
            }
            .clip(shape)
            .drawBehind {
                val local = playerBackdropSrgbLuminanceAt(
                    centerPx.x,
                    centerPx.y,
                    windowSize.width.toFloat(),
                    windowSize.height.toFloat(),
                )
                drawRect(contrastShadeFor(local).fill)
            }
    }
    if (com.netmusiclite.data.AppearancePrefs.isM3e && !forceGlass) return this.clip(shape).background(androidx.wear.compose.material3.MaterialTheme.colorScheme.surfaceContainer)
    
    //   「没有背景图 **或** 用户主动选了黑色卡片」—— 设置页「卡片样式」开关切到黑色时，
    //   全站玻璃件（含播放器/歌词/歌房里的）立刻统一变成纯黑 45%，不取样、不做糊。
    
    //   无背景图可取样时，浅色主题走「透底轻玻璃」—— LightPalette 标定的白 72% 填充
    //   （SurfaceGlass）透出页面底色形成层次，模糊强度 < 50% 时加边缘高光；
    //   深色主题无图依旧走下方黑色半透明兜底（深色观感本就成立），开关在设置页隐藏。
    //   注意条件里的 !live：壁纸真的在画时必须走下面的取样分支，不能被这里截走。
    

    
    //   [PlaySurfaceGlass]（播放器组作用域内翻到另一套板；作用域外与全局值恒等，零差异）。
    val light = if (forceGlass) false else playLightTheme
    val glassFill = if (forceGlass) Color(0x22FFFFFF) else PlaySurfaceGlass
    val actualFill = if (forceGlass && fill == PlaySurfaceGlass) glassFill else fill
    
    //   跟明暗作用域走（对调时取另一套板），与 BgElevated 同族。
    val elevFill = if (forceGlass) Color(0xFF16161A) else PlayBgElevated
    // 主页预览期间全局路由仍是播放器，取样保持主页口径。
    val active = !LocalHomeGlass.current && AmbientSurface.active
    val live = wallpaperShown(active)
    if (!live &&
        light &&
        com.netmusiclite.data.BackgroundStore.cardGlass
    ) {
        return this
            .clip(shape)
            .drawBehind {
                // 显式传入填充的玻璃件（强调色圆钮等）维持原填充，不吃轻玻璃。
                
                drawRect(
                    if (actualFill == glassFill)
                        glassFill.copy(alpha = (1f - com.netmusiclite.data.BackgroundStore.cardTransparency).coerceIn(0.15f, 1f))
                    else actualFill
                )
                if (com.netmusiclite.data.BackgroundStore.cardBlur < 0.5f) {
                    drawRect(GLASS_HIGHLIGHT_BRUSH)
                }
            }
    }
    
    //   深色 + 玻璃开 + 没有壁纸可取样，改走下面的「石墨素底 + 顶部高光」新材质。
    return if (!forceGlass && !com.netmusiclite.data.BackgroundStore.cardGlass) {
        this.drawBehind {
            // 默认玻璃底换 45% 半透明黑；显式传入的填充（强调色圆钮等）保留。
            
            //   必须换成高不透明度白（92%）—— 叠在 #EFEFF3 底上约等于纯白，
            //   与底色拉开约 15/255 的差值，卡片边界才立得住（手表上没有阴影可用）。
            //   （drawBehind 里读组合状态：主题切换只触发重绘，不触发重组，零额外开销）
            val fallback = if (light)
                Color.White.copy(alpha = 0.92f) else Color.Black.copy(alpha = 0.45f)
            drawRect(if (actualFill == glassFill) fallback else actualFill)
        }
    } else {
        
        //   走到这里 = 玻璃开 且 有可取样底，取样图、压暗量与身后的底天然一致；
        //   壁纸没露面的场合不会糊上一层「没在用的壁纸」。
        

        var pos by remember { mutableStateOf(IntOffset.Zero) }
        

        val rootW = with(androidx.compose.ui.platform.LocalDensity.current) { screenWidthUiDp().toPx() }
        val rootH = with(androidx.compose.ui.platform.LocalDensity.current) { screenHeightUiDp().toPx() }
        this
            .clip(shape)
            .onGloballyPositioned { ic ->
                // 2px 量化：底图本身是重模糊图，2px 取样偏移不可见；
                // 滚动吸附尾巴等小位移不再触发玻璃层重绘（滚动掉帧的主要来源）
                val p = ic.positionInRoot()
                val q = IntOffset(p.x.roundToInt() / 2 * 2, p.y.roundToInt() / 2 * 2)
                if (q != pos) pos = q
            }
            .drawBehind {
                
                //   ② 深色 + 壁纸没在画 → 封面模糊底（播放器组封面模糊风格 / 全背景封面模糊 /
                //      **深色主题无壁纸**——页面底就是封面取色，封面即那台「默认壁纸」，见 darkCardCoverBlur）。
                //   两张底都已是重糊图，取满强度。
                val bmp = when {
                    live -> com.netmusiclite.data.BackgroundStore.blurredImage
                    !light -> coverBlurSampleImage(active)
                    else -> null
                }
                if (bmp != null) {
                    val kx = if (rootW > 0f) bmp.width / rootW else 1f
                    val ky = if (rootH > 0f) bmp.height / rootH else 1f
                    val x = (pos.x * kx).toInt().coerceIn(0, (bmp.width - 1).coerceAtLeast(0))
                    val y = (pos.y * ky).toInt().coerceIn(0, (bmp.height - 1).coerceAtLeast(0))
                    val w = (size.width * kx).toInt().coerceIn(1, (bmp.width - x).coerceAtLeast(1))
                    val h = (size.height * ky).toInt().coerceIn(1, (bmp.height - y).coerceAtLeast(1))
                    drawImage(
                        image = bmp,
                        srcOffset = IntOffset(x, y),
                        srcSize = IntSize(w, h),
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                        alpha = if (live) com.netmusiclite.data.BackgroundStore.cardBlur else 1f,
                    )
                    // 亮度随背景压暗同步变暗，减少卡片与背景的突兀感
                    
                    val shade = if (light)
                        Color.White.copy(alpha = com.netmusiclite.data.BackgroundStore.dim * 0.7f)
                    else
                        Color.Black.copy(alpha = com.netmusiclite.data.BackgroundStore.dim * 0.6f)
                    drawRect(shade)
                    drawRect(actualFill)
                } else if (actualFill == glassFill) {
                    
                    //   旧版这里画纯黑 45% —— 与底色 #0A0A0C 的差仅 ~4.5/255（浅色卡是 ~15/255），
                    //   且无高光无描边，卡片像贴在底上的一层黑纸。
                    //   改画「石墨抬升底」：与 BgElevated 同族的抬升亮度、与底色差 ~12/255，
                    //   顶部高光由本 drawBehind 末尾叠加、描边由 glassEdgeHighlight 同步给出。
                    
                    //   底色是彩色取色底时不能压 94% 不透明的抬升底，否则取色底被盖死，
                    
                    
                    
                    //   壁纸在画但取样暂缺（live && bmp == null）仍走半透明（底是图片，透底永远对）。
                    if (!live && ambientBaseIsFlat()) {
                        
                        //   94% 的抬升把卡片压成一整块石墨（与底色只差 ~12/255），用户读成"黑色卡片"。
                        //   降到 84% 仍保留「卡片比底色亮一档」的层次，但不再是死黑块；
                        //   边界由 glassEdgeHighlight 的描边 + 顶部高光负责，不靠这层不透明度撑。
                        drawRect(elevFill.copy(alpha = 0.84f))
                    } else if (!live) {
                        

                        
                        //     深色取色底（本身已被压暗 75%）再乘 0.38 ⇒ 观感就是一块黑灰卡片
                        
                        //     卡片与页面底同源、能看出「玻璃透出取色」。
                        drawRect(SongAmbient.color)
                        drawRect(elevFill.copy(alpha = 0.42f))
                    } else {
                        // 壁纸在画但取样底图还没生成好：底是图片，透底永远对，维持原半透明黑
                        drawRect(
                            if (light) Color.White.copy(alpha = 0.92f)
                            else Color.Black.copy(alpha = 0.45f)
                        )
                    }
                } else {
                    drawRect(actualFill)
                }
                
                //   默认滑杆 = 1（最大）时深色玻璃/素底永远无光，也是劣质感来源之一；
                //   浅色维持原口径（轻模糊才加，重模糊干净玻璃）。
                if (!light || com.netmusiclite.data.BackgroundStore.cardBlur < 0.5f) {
                    drawRect(GLASS_HIGHLIGHT_BRUSH)
                }
            }
    }
}

@Composable
fun CircleIconButton(
    icon: ImageVector,
    contentDesc: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 46.dp,
    iconSize: androidx.compose.ui.unit.Dp = 20.dp,
    
    container: Color = PlaySurfaceGlass,
    tint: Color = PlayTextPrimary,
    dim: Boolean = false,
    navMotionKind: NavMotionKind? = null,
) {
    if (com.netmusiclite.data.AppearancePrefs.isM3e) {
        
        //   m3e 分支以前**无视 container 参数**一律画 FilledIconButton（实心 primary 圆），
        //   于是弧形底栏里的三个按钮各带一颗橙色大圆底，看上去是"三个圆"而不是"一条胶囊"。
        //   container = Transparent 的调用点（弧形底栏）现在画裸图标，胶囊由底栏自己一条画出来。
        if (container == Color.Transparent) {
            // ⚠ modifier 必须挂到 Pressable 上：弧形底栏/一起听底栏是通过
            //   Modifier.offset{...} 摆位的，上一版漏了这个 modifier ⇒ 三个图标全叠在 (0,0)
            //   堆到屏幕左上角外，观感就是"胶囊还在、按钮没了"。
            Pressable(onClick = onClick, modifier = modifier) {
                Box(Modifier.size(size), contentAlignment = Alignment.Center) {
                    Icon(
                        icon, contentDescription = contentDesc,
                        tint = tint.copy(alpha = if (dim) 0.38f else 1f),
                        modifier = Modifier.size(iconSize),
                    )
                }
            }
        } else {
            androidx.wear.compose.material3.FilledIconButton(onClick, modifier = modifier.pressStretch(enabled = !dim).size(size), enabled = !dim) {
                androidx.wear.compose.material3.Icon(icon, contentDesc, Modifier.size(iconSize))
            }
        }
        return
    }

    val effectiveSize = effectiveClassicControlSizeDp(size.value).dp
    val effectiveIconSize = effectiveClassicIconSizeDp(size.value, iconSize.value).dp
    val coordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }
    Pressable(
        onClick = {
            if (navMotionKind == null) onClick()
            else TransitionCoordinator.withSource(navMotionKind, coordinates.value, onClick)
        },
        modifier = modifier.onGloballyPositioned { coordinates.value = it },
    ) {
        // 透明容器 = 纯图标悬浮（不画玻璃底），供弧形底栏等已有整体背景的场景使用
        Box(
            if (container == Color.Transparent) Modifier.size(effectiveSize)
            else Modifier.size(effectiveSize).clip(CircleShape).frostedGlass(CircleShape, fill = container),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = contentDesc,
                tint = tint.copy(alpha = if (dim) 0.38f else 1f), modifier = Modifier.size(effectiveIconSize))
        }
    }
}

 
@Composable
fun TextInputDialog(
    title: String,
    placeholder: String = "",
    confirmText: String = "确定",
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    if (com.netmusiclite.data.AppearancePrefs.isM3e) {
        com.netmusiclite.ui.m3e.M3eTextInputDialog(title, placeholder, confirmText, onConfirm, onDismiss)
        return
    }

    // TextFieldValue 状态重载：保留光标/选区，避免按删除键时光标跳到上一个字
    var text by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    DialogScrim(onDismiss = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(BgElevated)
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(Modifier.height(12.dp))
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                textStyle = TextStyle(fontSize = 14.sp, color = TextPrimary, textAlign = TextAlign.Center),
                cursorBrush = SolidColor(Accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SurfaceGlass)
                    .padding(vertical = 10.dp, horizontal = 12.dp),
                

                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { inner() }
                },
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircleIconButton(AppIcons.Close, "取消", onDismiss, size = 40.dp, iconSize = 17.dp)
                CircleIconButton(
                    AppIcons.Check, confirmText,
                    { if (text.text.isNotBlank()) onConfirm(text.text.trim()) }, size = 40.dp, iconSize = 17.dp,
                    container = Accent,
                )
            }
        }
    }
}

@Composable
fun DialogScrim(onDismiss: () -> Unit, m3eShowClose: Boolean = true, content: @Composable () -> Unit) {
    if (com.netmusiclite.data.AppearancePrefs.isM3e) {
        com.netmusiclite.ui.m3e.M3eDialog(onDismiss, showClose = m3eShowClose, content = content)
        return
    }
    
    OverlayBackHandler { onDismiss() }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(
                alpha = if (com.netmusiclite.ui.theme.isLightTheme) 0.32f else 0.6f
            ))
            .clickable(onClick = onDismiss)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        
        // 旧版这里是 `Box { content() }`，内容高度上限 = 屏高 − 24dp×2（本机 185dp）。
        // Column 在高度不够时会**逐个把剩余高度分给孩子**：前面的兄弟吃满后，
        // 最后一个按钮拿到 0dp —— 于是「长按歌曲」那个面板底部按钮的文字整段消失
        // （用户反馈「看不到按钮上的字，被挡住了」）。
        //
        // 加 verticalScroll 后，内容以**无界高度**测量：不再被压扁，超长就纵向滚动，
        // 保证每一条都真实存在、都能滚到。高度上限仍由外层 padding 控制（不额外收紧，
        // 否则原本刚好放得下的弹窗反而要滚动）。
        Box(
            Modifier
                .clickable(enabled = false) {}
                .verticalScroll(rememberScrollState()),
        ) {
            content()
        }
    }
}

@Composable
fun isRoundScreen(): Boolean {
    com.netmusiclite.data.ScreenShapePrefs.forcedRound?.let { return it }
    return androidx.compose.ui.platform.LocalConfiguration.current.isScreenRound
}

@Composable
fun screenWidthUiDp(): Dp {
    val cfg = androidx.compose.ui.platform.LocalConfiguration.current
    return (cfg.screenWidthDp / LocalUiScale.current).dp
}

 
@Composable
fun screenHeightUiDp(): Dp {
    val cfg = androidx.compose.ui.platform.LocalConfiguration.current
    return (cfg.screenHeightDp / LocalUiScale.current).dp
}

@Composable
fun circleSafeInsetPx(centerYFromTopPx: Float, marginPx: Float = 6f): Float {
    
    //   否则通宽控件（房间号输入框等）会无谓地缩窄，白白浪费本来就有限的宽度。
    if (!isRoundScreen()) return 0f
    val screenWpx = with(androidx.compose.ui.platform.LocalDensity.current) {
        screenWidthUiDp().toPx()
    }
    val r = screenWpx / 2f
    if (r <= 0f) return 0f
    val dy = kotlin.math.abs(centerYFromTopPx - r).coerceAtMost(r)
    val half = kotlin.math.sqrt((r * r - dy * dy).coerceAtLeast(0f))
    return (r - half) + marginPx
}

/* ==========================================================================================
 * 右滑退出：跟手位移（2026-12-06 起与 m3e 同款）
 * ------------------------------------------------------------------------------------------
 * m3e 的右滑退出完全由原生 SwipeToDismissBox 驱动：整个 destination 跟着手指 1:1 右移，
 * 不缩放，只在前景叠一层 scrim 压暗；松手后库内 tween(400) 把剩余行程走完。
 * 经典主题原先走「缩放主导」（1.00 → 0.78 → 0.65 跟手，松手收到 0.50），与 m3e 是两种
 * 完全不同的动作 —— 用户 2026-12-06 要求把退出同步成 m3e 同款。这里换成同一套模型：
 *   · 位移 1:1 跟手，松手后滑出整块屏宽；
 *   · scale 恒 1（属性保留给调用点，不再驱动退出视觉）；
 *   · alpha 恒 1，压暗单独用一层 scrim。
 * 阈值仍是 37dp：m3e 的「50% 屏宽」是它系统兜底的判定口径，不移植 —— 手表上太长。
 * ========================================================================================== */

 
private const val EXIT_SLIDE_MS = 400

 
private val ExitSlideEasing = androidx.compose.animation.core.CubicBezierEasing(0.16f, 0.62f, 0.28f, 1f)

private const val EXIT_SCRIM_MAX = 0.35f

class SwipeBackFader(
    private val thresholdPx: Float,
    private val scope: kotlinx.coroutines.CoroutineScope,
    

    private val scaleMode: Boolean = true,
) {
    

    var active by androidx.compose.runtime.mutableStateOf(false)
        private set
    private val fadeState = androidx.compose.runtime.mutableFloatStateOf(1f) // 1=不透明
    private val slideState = androidx.compose.runtime.mutableFloatStateOf(0f) // 跟手位移 px（退出主视觉）
    private val scaleState = androidx.compose.runtime.mutableFloatStateOf(1f) // 恒 1（退出已改位移）
     
    private val scrimState = androidx.compose.runtime.mutableFloatStateOf(0f)
    

    private val originState = androidx.compose.runtime.mutableStateOf(
        androidx.compose.ui.graphics.TransformOrigin.Center,
    )
     
    val origin: androidx.compose.ui.graphics.TransformOrigin get() = originState.value
    private val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
    private var settleJob: kotlinx.coroutines.Job? = null
    private var dragX = 0f

     
    val alpha: Float get() = fadeState.floatValue

     
    val slidePx: Float get() = slideState.floatValue

     
    val scrim: Float get() = scrimState.floatValue

    

    val scale: Float get() = if (com.netmusiclite.data.AppearancePrefs.isM3e) 1f else scaleState.floatValue

     
    val passedThreshold: Boolean get() = dragX >= thresholdPx

    fun onDragStart() {
        active = true
        settleJob?.cancel(); settleJob = null
        tracker.resetTracking()
        
        // 未达阈值的两次小右滑会累加 —— 主页「右滑退出应用」会被两次短滑误触发。
        dragX = 0f
        scrimState.floatValue = 0f
        // 缩放原点只在 scaleMode=false 的位移模式下有意义（scaleMode 恒 1 时无作用）
        originState.value = androidx.compose.ui.graphics.TransformOrigin.Center
    }

     
    fun onDrag(change: androidx.compose.ui.input.pointer.PointerInputChange, delta: Float) {
        settleJob?.cancel()
        tracker.addPosition(change.uptimeMillis, change.position)
        dragX = (dragX + delta).coerceAtLeast(0f)
        val units = dragX / thresholdPx // 以阈值为单位的行程（>1 表示已过阈值）
        val p = units.coerceIn(0f, 1f) // 压暗进度（0..1，过阈值后封顶）
        if (scaleMode) {
            
            //   m3e 那边是原生 SwipeToDismissBox：offset 跟随手指，前景叠 scrim 压暗；
            //   这里照同一模型（scale 恒 1、alpha 恒 1、压暗单独走 scrimState）。
            //   旧版是「缩放 1.0→0.78→0.65 + 25% 右移」的缩放主导，已作废。
            scaleState.floatValue = 1f
            slideState.floatValue = dragX
            fadeState.floatValue = 1f
            scrimState.floatValue = p * EXIT_SCRIM_MAX
        } else {
            val v = runCatching { tracker.calculateVelocity().x }.getOrDefault(0f)
            val t = (p * 0.72f + (v / 2400f).coerceIn(0f, 1f) * 0.28f).coerceIn(0f, 1f)
            fadeState.floatValue = (1f - t * t * (3f - 2f * t)).coerceAtLeast(0.45f)
            scaleState.floatValue = 1f
            slideState.floatValue = dragX * 0.35f
        }
    }

     
    fun onDragEnd(triggered: Boolean) {
        if (!triggered) {
            if (slideState.floatValue <= 0.5f && scrimState.floatValue <= 0.001f && scaleState.floatValue == 1f) {
                snapNormal()
            } else {
                settleBack(150)
            }
        }
    }

    fun onDragCancel() {
        if (slideState.floatValue <= 0.5f && scrimState.floatValue <= 0.001f && scaleState.floatValue == 1f) {
            snapNormal()
        } else {
            settleBack(150)
        }
    }

    

    fun flingOutDuration(screenPx: Float): Int =
        if (scaleMode) EXIT_SLIDE_MS
        else {
            // 位移模式仍按剩余距离折算（平均速率 ~2200px/s，夹取 140–220ms）
            val dist = (screenPx - slideState.floatValue).coerceAtLeast(0f)
            (dist / 2200f * 1000f).toInt().coerceIn(140, 220)
        }

    

    fun flingOut(screenPx: Float, durationMs: Int, fadeToZero: Boolean = false) {
        settleJob?.cancel()
        settleJob = scope.launch {
            if (fadeToZero) {
                launch {
                    androidx.compose.animation.core.animate(
                        initialValue = fadeState.floatValue, targetValue = 0f,
                        animationSpec = tween(durationMs),
                    ) { v, _ -> fadeState.floatValue = v }
                }
            }
            if (scaleMode) {
                // m3e 同款收场：只把位移推到屏幕外（手指跟手已走完一部分，这里补完剩余行程）。
                androidx.compose.animation.core.animate(
                    initialValue = slideState.floatValue, targetValue = screenPx,
                    animationSpec = tween(durationMs, easing = ExitSlideEasing),
                ) { v, _ -> slideState.floatValue = v }
            } else {
                // 位移模式：单条 Hermite（k=1.8）单调减速滑到 screenPx ——
                // f'(0)=1.8×（先快）、f'(1)=0（后慢）、f''≤0 全程严格单调减速，中段无速度波动。
                val ease = androidx.compose.animation.core.Easing { x ->
                    val k = 1.8f
                    (k - 2f) * x * x * x + (3f - 2f * k) * x * x + k * x
                }
                androidx.compose.animation.core.animate(
                    initialValue = slideState.floatValue, targetValue = screenPx,
                    animationSpec = tween(durationMs, easing = ease),
                ) { v, _ -> slideState.floatValue = v }
            }
        }
    }

    

    fun snapNormal() {
        settleJob?.cancel(); settleJob = null
        fadeState.floatValue = 1f
        slideState.floatValue = 0f
        scaleState.floatValue = 1f
        scrimState.floatValue = 0f
        dragX = 0f
        active = false
    }

    private fun settleBack(ms: Int) {
        settleJob = scope.launch {
            launch {
                androidx.compose.animation.core.animate(
                    initialValue = fadeState.floatValue, targetValue = 1f,
                    animationSpec = tween(ms),
                ) { v, _ -> fadeState.floatValue = v }
            }
            launch {
                androidx.compose.animation.core.animate(
                    initialValue = slideState.floatValue, targetValue = 0f,
                    animationSpec = tween(ms),
                ) { v, _ -> slideState.floatValue = v }
            }
            launch {
                androidx.compose.animation.core.animate(
                    initialValue = scrimState.floatValue, targetValue = 0f,
                    animationSpec = tween(ms),
                ) { v, _ -> scrimState.floatValue = v }
            }
            androidx.compose.animation.core.animate(
                initialValue = scaleState.floatValue, targetValue = 1f,
                animationSpec = tween(ms),
            ) { v, _ -> scaleState.floatValue = v }
            // 回弹结束、画面回到原位后才撤掉图层（提前撤会在一帧内闪成原尺寸/无压暗）
            active = false
        }
    }
}

 
val LocalClassicSwipeReveal = androidx.compose.runtime.compositionLocalOf<((Boolean) -> Unit)?> { null }

 
@Composable
fun classicPageShape(): androidx.compose.ui.graphics.Shape =
    if (isRoundScreen()) CircleShape else RoundedCornerShape(24.dp)

@Composable
fun ClassicSwipeRevealEffect(revealing: Boolean, enabled: Boolean) {
    val previewOnly = com.netmusiclite.ui.nav.LocalClassicIsPreviewLayer.current
    val currentReveal by androidx.compose.runtime.rememberUpdatedState(LocalClassicSwipeReveal.current)
    val active = enabled && !previewOnly && revealing
    val sentTo = remember { arrayOfNulls<((Boolean) -> Unit)>(1) }
    LaunchedEffect(active) {
        if (active) {
            val cb = currentReveal
            sentTo[0] = cb
            cb?.invoke(true)
        } else {
            sentTo[0]?.let { cb ->
                sentTo[0] = null
                cb.invoke(false)
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            sentTo[0]?.let { cb ->
                sentTo[0] = null
                cb.invoke(false)
            }
        }
    }
}

 
@Composable
fun ClassicSwipeScrimOverlay(fader: SwipeBackFader) {
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = fader.scrim }
            .background(Color.Black),
    )
}

@Composable
fun SwipeBackBox(
    onBack: (() -> Boolean)? = null,
    onSwipeLeft: (() -> Unit)? = null,
    

    exitAppOnBack: Boolean = false,
    nativeNavigation: Boolean = false,
    revealPreviousOnSwipe: Boolean = false,
    content: @Composable () -> Unit,
) {
    if (com.netmusiclite.data.AppearancePrefs.isM3e) {

        if (nativeNavigation) {
            Box(Modifier.fillMaxSize().m3eSwipeLeft(onSwipeLeft)) { content() }
        } else {
            androidx.wear.compose.material3.SwipeToDismissBox(onDismissed = { onBack?.invoke() }) { background ->
                if (!background) Box(Modifier.fillMaxSize().m3eSwipeLeft(onSwipeLeft)) { content() }
            }
        }
        return
    }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    
    val popPx = with(androidx.compose.ui.platform.LocalDensity.current) { 37.dp.toPx() }
    val fader = remember(popPx) { SwipeBackFader(popPx, scope) }
    // 滑出目标 = 屏宽（flingOut 清屏用）
    // ⚠ 用 screenWidthUiDp（UI 坐标系屏宽），不能用 LocalConfiguration.screenWidthDp
    //   —— 后者在密度被等比缩放后不再等于屏宽，滑出距离会算错（见 screenWidthUiDp 注释）。
    val screenPx = with(androidx.compose.ui.platform.LocalDensity.current) {
        screenWidthUiDp().toPx()
    }
    // 回调经 rememberUpdatedState 读取：pointerInput(Unit) 不随 lambda 变化重启，拖动中重组不打断手势
    val currentBack by androidx.compose.runtime.rememberUpdatedState(onBack)
    val currentSwipeLeft by androidx.compose.runtime.rememberUpdatedState(onSwipeLeft)
    val currentExitApp by androidx.compose.runtime.rememberUpdatedState(exitAppOnBack)
    // 右滑期间把本页抬到转场最上层：松手返回时退场页盖在入场页上方继续滑出（下层接场无空白帧）
    var lifted by remember { mutableStateOf(false) }
    val layerActive = fader.active
    
    //   左滑时 slidePx 恒为 0，绝不触发下层页面组合，防止左滑松手闪现上一页。
    val revealActive by remember(fader) {
        androidx.compose.runtime.derivedStateOf { fader.active && fader.slidePx > 0f }
    }
    ClassicSwipeRevealEffect(
        revealing = revealActive,
        enabled = revealPreviousOnSwipe && !currentExitApp,
    )
    // 退到后台再回来时复位：退出动画把页面收成了 0.5/透明，不复位主页就一直"不见了"
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, fader) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_START) fader.snapNormal()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    
    // 吃掉（本组件收不到跟手事件），松手直接给 Activity 派发 back、默认 finish 应用。
    // 这里把「退出应用」整段动作抽成 exitAppNow 并注册给 SystemBackRouter：系统 back
    // 落到主页时播与手势退出完全相同的收小+淡出，播完 moveTaskToBack。
    // exiting 去重：退出动画/兜底窗口内再来 back 不叠发（连续右滑不双杀）。
    val exiting = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    val exitAppNow: () -> Unit = {
        if (currentExitApp && currentBack != null && exiting.compareAndSet(false, true)) {
            // 与手势松手退出共用同一收场：fadeToZero —— 无下层页接场，淡出自己收到底
            val ms = fader.flingOutDuration(screenPx)
            fader.flingOut(screenPx, ms, fadeToZero = true)
            // 退出无下层页接场，不必再抬在转场最上层
            // ⚠ 普通返回**不能**在这里复位 —— lifted 要一直保持到收场结束，
            //   否则退场页会被后入场的页面盖住（原实现刻意不复位）。
            lifted = false
            scope.launch {
                delay(ms.toLong())
                currentBack?.invoke()
                // 兜底：动作没生效（窗口仍在前台时）页面会停在透明态，
                // 等半秒确认还可见就复位，避免用户面对一张"空屏"。
                delay(500)
                if (lifecycleOwner.lifecycle.currentState
                        .isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
                ) {
                    fader.snapNormal()
                }
                exiting.set(false)
            }
        }
    }
    if (exitAppOnBack) {
        val currentExit by androidx.compose.runtime.rememberUpdatedState(exitAppNow)
        
        //   不注册系统返回 —— 这份组合会晚于真主页销毁（pop 提交后 ~120ms），onDispose 会把
        //   真主页刚注册的 homeExit 清成 null，导致主页系统右滑退到后台失效。
        val previewOnly = com.netmusiclite.ui.nav.LocalClassicIsPreviewLayer.current
        DisposableEffect(Unit) {
            if (!previewOnly) com.netmusiclite.ui.nav.SystemBackRouter.homeExit = { currentExit() }
            onDispose {
                if (!previewOnly) com.netmusiclite.ui.nav.SystemBackRouter.homeExit = null
            }
        }
    }

    Box(
        Modifier
            .zIndex(if (lifted) 2f else 0f)
            .fillMaxSize()
            .pointerInput(Unit) {
                var dragL = 0f
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragL = 0f
                        fader.onDragStart()
                        lifted = currentBack != null
                        if (lifted) com.netmusiclite.ui.nav.NavDispatcher.beginGesture(com.netmusiclite.ui.nav.NavActionSource.IN_APP_SWIPE)
                    },
                    onDragEnd = {
                        val back = currentBack != null && fader.passedThreshold
                        val left = !back && currentSwipeLeft != null && dragL >= popPx
                        fader.onDragEnd(back)
                        com.netmusiclite.ui.nav.NavDispatcher.endGesture(com.netmusiclite.ui.nav.NavActionSource.IN_APP_SWIPE)
                        if (back) {
                            if (currentExitApp) {
                                // 退出应用（退到后台）：与系统 back 触发的退出统一走 exitAppNow
                                //（收小+淡到底、播完 moveTaskToBack、失败兜底复位全在其中）
                                exitAppNow()
                            } else {
                                // 松手速度接续：fader 从当前位移线性滑出全屏（时长按拖拽末速度折算），
                                // NavHost 转场只做淡出+下层入场，不再叠加位移（消除两段动画接缝）。
                                
                                //   不能继续 flingOut —— 否则页面缩到 0.5 半透明后停在原地。
                                val ms = fader.flingOutDuration(screenPx)
                                val handled = TransitionCoordinator.withGesturePop(ms) {
                                    currentBack?.invoke() == true
                                }
                                if (handled) {
                                    
                                    //   （三星 / 鸿蒙）同一次右滑松手后还会再派发一次系统 back；
                                    //   经典主题此前没记这笔，第二次 back 落到主页就会把应用
                                    
                                    com.netmusiclite.ui.nav.SystemBackRouter.noteInternalPop()
                                    fader.flingOut(screenPx, ms)
                                } else fader.onDragCancel()
                            }
                        }
                        else {
                            if (left) currentSwipeLeft?.invoke()
                            lifted = false
                        }
                    },
                    onDragCancel = {
                        fader.onDragCancel()
                        com.netmusiclite.ui.nav.NavDispatcher.endGesture(com.netmusiclite.ui.nav.NavActionSource.IN_APP_SWIPE)
                        lifted = false
                    },
                ) { change, amt ->
                    change.consume()
                    if (amt < 0) dragL += -amt else dragL = 0f

                    if (currentBack != null) fader.onDrag(change, amt)
                }
            },
    ) {
        
        // 圆形/方形自适应：圆屏裁切为 CircleShape，方屏裁切为 RoundedCornerShape(24.dp) 圆弧倒角
        val exitShape = classicPageShape()
        val previewOnly = com.netmusiclite.ui.nav.LocalClassicIsPreviewLayer.current
        val keepRevealBackdrop = (revealActive || (!previewOnly && com.netmusiclite.ui.nav.LocalClassicPrevMounted.current)) &&
            revealPreviousOnSwipe && !currentExitApp
        val layer = if (layerActive && (revealActive || currentExitApp)) {
            Modifier.graphicsLayer {
                alpha = fader.alpha
                translationX = fader.slidePx
                scaleX = fader.scale
                scaleY = fader.scale
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                shape = exitShape
                clip = true
            }
        } else Modifier
        Box(layer) {
            if (keepRevealBackdrop) {
                AppBackground(prepareResources = false)
            }
            content()
            
            //   只改这一层 graphicsLayer 的 alpha（不读状态、不逐帧重组），压暗幅度在
            //   SwipeBackFader.onDrag 里按跟手进度算。静止时不组合，不产生额外图层。
            if (layerActive && (revealActive || currentExitApp)) {
                ClassicSwipeScrimOverlay(fader)
            }
        }
    }
}

 
@Composable
fun CenterHint(text: String, modifier: Modifier = Modifier) {
    
    val shown = com.netmusiclite.data.ReasonCode.decorate(text) ?: text
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(shown, fontSize = 12.sp, color = TextSecondary, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 48.dp))
    }
}

@Composable
fun AppNoticeToast(message: String?, modifier: Modifier = Modifier) {
    
    val shown = com.netmusiclite.data.ReasonCode.decorate(message)
    if (shown != null) {
        if (com.netmusiclite.data.AppearancePrefs.isM3e) {
            val cs = androidx.wear.compose.material3.MaterialTheme.colorScheme
            Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                androidx.wear.compose.material3.Text(
                    shown,
                    style = androidx.wear.compose.material3.MaterialTheme.typography.labelSmall,
                    color = cs.onSurface,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(cs.surfaceContainerHigh)
                        .border(0.8.dp, cs.outlineVariant.copy(alpha = 0.6f), CircleShape)
                        .padding(horizontal = 16.dp, vertical = 7.dp),
                    textAlign = TextAlign.Center,
                )
            }
            return
        }
        val light = playLightTheme
        Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                shown,
                fontSize = 11.sp, color = if (light) Color(0xFF1A1A1E) else Color.White,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (light) Color(0xF2FFFFFF) else Color(0xCC2B2B33))
                    .padding(horizontal = 16.dp, vertical = 7.dp),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun rememberAutoClearMessage(): Pair<String?, (String) -> Unit> {
    var msg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(msg) {
        if (msg != null) { delay(2200); msg = null }
    }
    return msg to { msg = it }
}

// ---------- 时间/数字格式 ----------
fun formatMs(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

fun formatDate(ts: Long): String {
    if (ts <= 0) return ""
    val cal = java.util.Calendar.getInstance().apply { timeInMillis = ts }
    return "%d-%02d-%02d".format(cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH) + 1, cal.get(java.util.Calendar.DAY_OF_MONTH))
}

fun formatCount(n: Long): String = when {
    n >= 100_000_000 -> "%.1f亿".format(n / 100_000_000f)
    n >= 10_000 -> "%.1f万".format(n / 10_000f)
    else -> n.toString()
}

@Composable
fun ListViewportRestorer(state: LazyListState) {
    val savedIndex = rememberSaveable { mutableIntStateOf(0) }
    val savedOffset = rememberSaveable { mutableIntStateOf(0) }
    var userScrolled by remember { mutableStateOf(false) }

    // ① 记忆：滚动停止后记一次（滚动中每帧写会引发不必要的状态抖动）；
    //    离开组合时再补记最后一次 —— 覆盖「刚滚动就点歌离开」这种停止事件还没被处理完的时序窗口。
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }.collect { scrolling ->
            if (scrolling) {
                userScrolled = true
            } else if (userScrolled) {
                val index = state.firstVisibleItemIndex
                // 数据充足才记：数据未到位时的「0」是 clamp 出来的假位置，不能覆盖记忆
                if (state.layoutInfo.totalItemsCount > index) {
                    savedIndex.intValue = index
                    savedOffset.intValue = state.firstVisibleItemScrollOffset
                }
            }
        }
    }
    DisposableEffect(state) {
        onDispose {
            val index = state.firstVisibleItemIndex
            if (state.layoutInfo.totalItemsCount > index) {
                savedIndex.intValue = index
                savedOffset.intValue = state.firstVisibleItemScrollOffset
            }
        }
    }

    // ② 恢复：只尝试一次
    LaunchedEffect(state) {
        val target = savedIndex.intValue
        val targetOffset = savedOffset.intValue
        if (target <= 0 && targetOffset <= 0) return@LaunchedEffect
        // 同一次组合里已经正确恢复（数据同步可用时常见）→ 无需再滚
        if (state.firstVisibleItemIndex == target && state.firstVisibleItemScrollOffset == targetOffset) {
            return@LaunchedEffect
        }
        val restored = withTimeoutOrNull(2000L) {
            // 等「数据够长」或「用户已接管」；后者出现就放弃恢复
            snapshotFlow { state.layoutInfo.totalItemsCount to state.isScrollInProgress }
                .first { (total, scrolling) -> scrolling || total > target }
            !state.isScrollInProgress
        } ?: false
        if (restored) state.scrollToItem(target, targetOffset)
    }
}

internal object ListViewportMemory {
    private val map = object : java.util.LinkedHashMap<String, Pair<Int, Int>>(16, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, Pair<Int, Int>>?,
        ): Boolean = size > 64
    }

    fun get(entryId: String): Pair<Int, Int>? = map[entryId]

    fun put(entryId: String, state: LazyListState) {
        // 数据未到位时 index 可能是布局 clamp 出来的假值，不覆盖记忆（同 ListViewportRestorer）
        if (state.layoutInfo.totalItemsCount > state.firstVisibleItemIndex) {
            map[entryId] = state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset
        }
    }
}

@Composable
fun rememberRememberedLazyListState(): LazyListState {
    val entryId = (androidx.lifecycle.compose.LocalLifecycleOwner.current
        as? androidx.navigation.NavBackStackEntry)?.id
    val seed = remember(entryId) { entryId?.let { ListViewportMemory.get(it) } }
    val state = androidx.compose.foundation.lazy.rememberLazyListState(
        initialFirstVisibleItemIndex = seed?.first ?: 0,
        initialFirstVisibleItemScrollOffset = seed?.second ?: 0,
    )
    if (entryId != null) {
        LaunchedEffect(state, entryId) {
            snapshotFlow { state.isScrollInProgress }.collect { scrolling ->
                if (!scrolling) ListViewportMemory.put(entryId, state)
            }
        }
        DisposableEffect(state, entryId) {
            onDispose { ListViewportMemory.put(entryId, state) }
        }
    }
    return state
}

