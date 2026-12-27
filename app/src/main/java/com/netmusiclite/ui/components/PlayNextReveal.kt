package com.netmusiclite.ui.components

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.netmusiclite.ui.theme.SongAccent
import com.netmusiclite.ui.theme.onColorFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

 
private val REVEAL_WIDTH = 60.dp

 
private val BUBBLE_SIZE = 36.dp

 
private val BUBBLE_MARGIN = 10.dp

private const val HOLD_ARM_MS = 90L

 
private const val FAST_LINK_VELOCITY = 900f

 
private const val CONFIRM_MS = 620L

 
private const val CLOSE_MS = 170L

 
private val OPEN_SETTLE = tween<Float>(190, easing = CubicBezierEasing(0.18f, 0.90f, 0.24f, 1f))

 
private val CLOSE_SETTLE = tween<Float>(150, easing = CubicBezierEasing(0.40f, 0f, 0.70f, 0.2f))

 
private val LITE_SETTLE = tween<Float>(120)

 
object PlayNextRevealState {
    var openKey: Any? by mutableStateOf(null)

    internal fun close(key: Any) {
        if (openKey == key) openKey = null
    }
}

object PlayNextRevealTuning {
    const val TIER_FULL = 0
    const val TIER_LITE = 1
    const val TIER_SNAP = 2

     
    var disabled: Boolean by mutableStateOf(false)

    private var cachedTier = -1

    fun tier(ctx: Context): Int {
        if (cachedTier >= 0) return cachedTier
        val t = runCatching {
            val scale = Settings.Global.getFloat(
                ctx.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
            when {
                scale == 0f -> TIER_SNAP
                Build.VERSION.SDK_INT < 28 -> TIER_LITE
                (ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)
                    ?.isLowRamDevice == true -> TIER_LITE
                else -> TIER_FULL
            }
        }.getOrDefault(TIER_FULL)
        cachedTier = t
        return t
    }
}

 
private class RevealSettle {
    private var job: Job? = null

    fun cancel() {
        job?.cancel()
        job = null
    }

    fun run(
        scope: CoroutineScope,
        from: Float,
        to: Float,
        spec: AnimationSpec<Float>?,
        write: (Float) -> Unit,
    ) {
        cancel()
        if (from == to) return
        if (spec == null) {
            write(to)
            return
        }
        job = scope.launch {
            animate(initialValue = from, targetValue = to, animationSpec = spec) { v, _ -> write(v) }
        }
    }
}

@Composable
fun SongPlayNextReveal(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    plusSize: Dp = BUBBLE_SIZE,
    onAddNext: () -> Unit,
    content: @Composable (Modifier) -> Unit,
) {
    if (!enabled || PlayNextRevealTuning.disabled) {
        content(Modifier)
        return
    }

    // 行身份用**本实例的一次性令牌**，不用 Song.id：同一首歌可能在列表里出现两次
    // （队列页用「下标+id」复合键就是为此），共用 id 会让两行同时处于「展开」语义。
    val rowKey = remember { Any() }
    val context = LocalContext.current
    val tier = remember { PlayNextRevealTuning.tier(context) }
    val density = LocalDensity.current
    val revealPx = with(density) { REVEAL_WIDTH.toPx() }
    val flickPx = with(density) { FAST_LINK_VELOCITY.dp.toPx() }
     
    val offset = remember { mutableFloatStateOf(0f) }
    val settle = remember { RevealSettle() }
    val scope = rememberCoroutineScope()
    val open = PlayNextRevealState.openKey == rowKey
    var confirmed by remember { mutableStateOf(false) }
    // 应用内部取色：封面主色（SongAmbient）+ 明暗对比度提升后的「歌曲主题色」
    val accent = SongAccent
    val onAccent = onColorFor(accent)

    // 别行展开（或自己收起）→ 本行同步收场。
    LaunchedEffect(open) {
        if (open) return@LaunchedEffect
        val from = offset.floatValue
        if (from != 0f) {
            settle.run(scope, from, 0f, settleSpec(tier, closing = true)) { offset.floatValue = it }
            delay(CLOSE_MS)
        }
        confirmed = false
    }
    DisposableEffect(rowKey) {
        onDispose { PlayNextRevealState.close(rowKey) }
    }

     
    val commit: () -> Unit = {
        if (!confirmed) {
            confirmed = true
            onAddNext()
            AppToast.show("已添加下一首")
            scope.launch {
                delay(CONFIRM_MS)
                PlayNextRevealState.openKey = null
            }
        }
    }

    val gesture = Modifier.pointerInput(rowKey, enabled, tier) {
        val slop = viewConfiguration.touchSlop
        try {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                // 按在卡片让出的右侧空档里（含 ＋ 气泡）：不归本手势管
                if (PlayNextRevealState.openKey == rowKey &&
                    down.position.x > size.width + offset.floatValue
                ) {
                    return@awaitEachGesture
                }
                // 按在别的行上 → 先把它收起来（单开）
                if (PlayNextRevealState.openKey != null && PlayNextRevealState.openKey != rowKey) {
                    PlayNextRevealState.openKey = null
                }
                // 新按下立刻接管位移，取消仍在跑的收场动画
                settle.cancel()
                val startOpen = -offset.floatValue // 0 = 收起；>0 = 已让出的宽度
                val openAtDown = PlayNextRevealState.openKey == rowKey
                var dx = 0f
                var dy = 0f
                var drag = 0f
                var claimed = false
                var tapped = false
                // 下沉动画（按压缩放）刚起手就允许接管左拖；展开态不需要再等
                var armed = openAtDown
                var lastX = down.position.x
                var lastT = down.uptimeMillis
                var vx = 0f

                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        // 展开态下的轻点 = 收起；consume 掉 up 让 clickable 不再点歌
                        if (!claimed && openAtDown && abs(dx) < slop && abs(dy) < slop) {
                            change.consume()
                            tapped = true
                        }
                        break
                    }
                    if (change.isConsumed) break
                    val d = change.positionChange()
                    dx += d.x
                    dy += d.y
                    val dt = (change.uptimeMillis - lastT).coerceAtLeast(1L)
                    val inst = (change.position.x - lastX) * 1000f / dt
                    vx = if (vx == 0f) inst else vx * 0.6f + inst * 0.4f
                    lastX = change.position.x
                    lastT = change.uptimeMillis

                    if (!claimed) {
                        
                        if (!armed && change.uptimeMillis - down.uptimeMillis >= HOLD_ARM_MS) {
                            armed = true
                        }
                        // 竖向：让列表滚，顺手收起展开行
                        if (abs(dy) > slop && abs(dy) > abs(dx)) {
                            if (openAtDown) PlayNextRevealState.openKey = null
                            break
                        }
                        // 向右：返回手势，原样放行
                        if (dx > slop) {
                            if (openAtDown) PlayNextRevealState.openKey = null
                            break
                        }
                        // 向左越阈：没等到下沉（按住不足 HOLD_ARM_MS）→ 放行，歌单左划进播放页；
                        // 已下沉 → 接管成「加下一首」拖动
                        if (dx < -slop) {
                            if (!armed) break
                            claimed = true
                        }
                    }
                    if (claimed) {
                        change.consume()
                        drag += -d.x
                        val raw = (startOpen + drag).coerceAtLeast(0f)
                        offset.floatValue = -rubber(raw, revealPx)
                    }
                }

                if (tapped) {
                    PlayNextRevealState.openKey = null
                }
                if (!claimed) return@awaitEachGesture

                val raw = (startOpen + drag).coerceAtLeast(0f)
                val shouldAdd = if (openAtDown) {
                    raw > revealPx * 0.30f
                } else {
                    raw > revealPx * 0.55f ||
                        (vx < -flickPx * 0.35f && raw > revealPx * 0.22f)
                }
                if (shouldAdd) {
                    // 先落位再添加：气泡停在对勾状态，620ms 后自动收回
                    PlayNextRevealState.openKey = rowKey
                    settle.run(scope, offset.floatValue, -revealPx, settleSpec(tier, closing = false)) {
                        offset.floatValue = it
                    }
                    commit()
                } else if (PlayNextRevealState.openKey == rowKey) {
                    PlayNextRevealState.openKey = null // LaunchedEffect(open) 收场
                } else {
                    settle.run(scope, offset.floatValue, 0f, settleSpec(tier, closing = true)) {
                        offset.floatValue = it
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            PlayNextRevealTuning.disabled = true
            Log.w("PlayNextReveal", "reveal gesture failed; disabled for this process", t)
        }
    }

    Box(modifier.fillMaxWidth().then(gesture), contentAlignment = Alignment.CenterStart) {
        content(Modifier.graphicsLayer { translationX = offset.floatValue })

        // ＋ 气泡：贴着右缘、按 offset 裁剪 —— 只露出卡片让出的那一块。
        // 放卡片后面会被半透明玻璃透出来（深色主题玻璃只有白 13%），所以必须在前景 + 裁剪。
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(REVEAL_WIDTH)
                .drawWithContent {
                    clipRect(left = size.width + offset.floatValue) {
                        this@drawWithContent.drawContent()
                    }
                },
            contentAlignment = Alignment.CenterEnd,
        ) {
            Box(
                modifier = Modifier
                    .padding(end = BUBBLE_MARGIN)
                    .size(plusSize)
                    .graphicsLayer {
                        val p = (-offset.floatValue / revealPx).coerceIn(0f, 1f)
                        alpha = p
                        if (tier != PlayNextRevealTuning.TIER_SNAP) {
                            val s = 0.62f + 0.38f * p
                            scaleX = s
                            scaleY = s
                        }
                    }
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (confirmed) AppIcons.Check else AppIcons.Plus,
                    contentDescription = "下一首播放",
                    tint = onAccent,
                    modifier = Modifier.size(plusSize * 0.46f),
                )
            }
        }
    }
}

private fun settleSpec(tier: Int, closing: Boolean): AnimationSpec<Float>? = when (tier) {
    PlayNextRevealTuning.TIER_SNAP -> null
    PlayNextRevealTuning.TIER_LITE -> LITE_SETTLE
    else -> if (closing) CLOSE_SETTLE else OPEN_SETTLE
}

 
private fun rubber(raw: Float, max: Float): Float =
    if (raw <= max) raw else (max + (raw - max) * 0.18f).coerceAtMost(max * 1.12f)
