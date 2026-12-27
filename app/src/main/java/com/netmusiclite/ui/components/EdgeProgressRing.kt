package com.netmusiclite.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.PlayTextPrimary
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

 
private const val ARC_HALF_SPAN_DEG = 26.5f

 
private const val ARC_DRAG_ZONE_DEG = 48f

 
private const val ARC_RADIUS_FACTOR = 0.914f

 
private const val ARC_BAND_INNER = 0.83f

 
private const val LINE_ZONE_INSET = 0.17f

 
private const val LINE_ZONE_HALF_Y = 0.817f

@Composable
fun EdgeProgressRing(
    progress: () -> Float,
    onSeek: ((Float) -> Unit)?,
    modifier: Modifier = Modifier,
    accent: Color = Accent,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableStateOf(0f) }

    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val screenW = with(density) { maxWidth.toPx() }
        val screenH = with(density) { maxHeight.toPx() }
        val r = minOf(screenW, screenH) / 2f * ARC_RADIUS_FACTOR
        val stroke = with(density) { 6.dp.toPx() }
        val square = !isRoundScreen()
        // 弧段（-26.5°..+26.5°）包围盒：宽 = r(1-cos26.5°)+2·stroke，高 = 2·r·sin26.5°+2·stroke
        val halfSweep = Math.toRadians(ARC_HALF_SPAN_DEG.toDouble())
        // 方屏直条：中线距右缘 (1−0.914)R；长度 = 弦长 2·0.914R·sin26.5°（两端与弧端点 y 对齐）
        val lineMargin = (1f - ARC_RADIUS_FACTOR) * r
        val lineSpan = 2f * r * sin(halfSweep).toFloat()
        val bandWpx = if (square) lineMargin + stroke else r * (1f - cos(halfSweep).toFloat()) + stroke * 2f
        val bandHpx = if (square) lineSpan + stroke else 2f * r * sin(halfSweep).toFloat() + stroke * 2f
        // 轨道色在组合期读取（draw 作用域内不能读 @Composable getter）：作用域外 = 原 TextPrimary
        val trackColor = PlayTextPrimary.copy(alpha = 0.17f)

        // 弧带 Canvas：右缘条带，圆心 = 屏幕中心（圆心在条带左侧外部，drawArc 只画出弧段）
        Canvas(
            Modifier
                .align(Alignment.CenterEnd)
                .width(with(density) { bandWpx.toDp() })
                .height(with(density) { bandHpx.toDp() }),
        ) {
            val p = (if (dragging) dragProgress else progress()).coerceIn(0f, 1f)
            if (square) {
                // 方屏直条：竖直线（圆头），进度锚下端向上生长
                val x = bandWpx - lineMargin
                val top = stroke / 2f
                val bottom = top + lineSpan
                drawLine(trackColor, Offset(x, top), Offset(x, bottom), stroke, StrokeCap.Round)
                if (p > 0f) {
                    drawLine(accent, Offset(x, bottom - lineSpan * p), Offset(x, bottom), stroke, StrokeCap.Round)
                }
            } else {
                // 条带内圆心：条带右缘贴屏右缘、垂直居中
                val cX = bandWpx - screenW / 2f
                val cY = bandHpx / 2f
                val tl = Offset(cX - r, cY - r)
                // 轨道：−26.5°..+26.5° 全弧灰
                drawArc(
                    // 轨道：跟随主题的弱色（深色主题→白 17%，浅色主题→黑 17%）
                    trackColor,
                    startAngle = -ARC_HALF_SPAN_DEG, sweepAngle = ARC_HALF_SPAN_DEG * 2f, useCenter = false,
                    topLeft = tl, size = Size(r * 2, r * 2),
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
                // 已播：锚在下端(+26.5°)向上生长；start = 26.5° − 53°·p
                drawArc(
                    accent,
                    startAngle = ARC_HALF_SPAN_DEG - ARC_HALF_SPAN_DEG * 2f * p,
                    sweepAngle = ARC_HALF_SPAN_DEG * 2f * p, useCenter = false,
                    topLeft = tl, size = Size(r * 2, r * 2),
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }

        // seek 手势层：全屏（判定区 ±48° 超出弧带宽度），坐标以全屏为基准（与旧全屏 Canvas 一致）
        Box(
            Modifier
                .matchParentSize()
                .pointerInput(onSeek, square) {
                    if (onSeek == null) {
                        return@pointerInput
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val downPos = down.position
                        var engaged = false
                        var decided = false
                        // 方屏：y 线性映射；圆屏：弧上角度映射
                        fun progAt(pos: Offset): Float =
                            if (square) progressAtStraight(pos, size) else progressAt(pos, size)
                        var dragProgressLocal = progAt(downPos)
                        val slop = viewConfiguration.touchSlop.toFloat()
                        val band = minOf(size.width, size.height) / 2f
                        val inBand = if (square) {
                            // 直条判定：右缘竖条带（内缘 0.17R、纵向 ±0.817R，直线化自弧带 0.83R~1.10R、±48°）
                            downPos.x >= size.width - band * LINE_ZONE_INSET &&
                                abs(downPos.y - size.height / 2f) <= band * LINE_ZONE_HALF_Y
                        } else {
                            dist(downPos, size) >= band * ARC_BAND_INNER &&
                                dist(downPos, size) <= band * 1.10f &&
                                abs(angleDeg(downPos, size)) <= ARC_DRAG_ZONE_DEG
                        }
                        var lastSeekMs = 0L
                        var lastSeekP = -1f
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null) {
                                if (engaged) onSeek(dragProgressLocal)
                                dragging = false
                                break
                            }
                            if (engaged) {
                                val isUp = change.changedToUp()
                                if (isUp) {
                                    onSeek(dragProgressLocal)
                                    dragging = false
                                    break
                                }
                                change.consume()
                                val p = progAt(change.position)
                                val now = System.currentTimeMillis()
                                if (abs(p - dragProgressLocal) > 0.006f) {
                                    dragProgressLocal = p
                                    dragProgress = p
                                }
                                // 拖动中实时 seek（节流 150ms/2%）：即使 UP 事件异常丢失，进度也已跟着手走
                                if (abs(p - lastSeekP) > 0.02f && now - lastSeekMs > 150) {
                                    lastSeekP = p
                                    lastSeekMs = now
                                    onSeek(p)
                                }
                            } else {
                                if (change.isConsumed) {
                                    dragging = false
                                    break
                                }
                                val dx = change.position.x - downPos.x
                                val dy = change.position.y - downPos.y
                                if (!decided && inBand) {
                                    // 纵向趋势的位移在 Initial 通道先消费掉，抢在页面级手势之前；
                                    // 横向趋势不消费——左滑歌词/右滑返回不受影响
                                    if (abs(dy) >= abs(dx)) change.consume()
                                    if (dx * dx + dy * dy >= slop * slop) {
                                        if (abs(dy) >= abs(dx)) {
                                            decided = true
                                            engaged = true
                                            dragging = true
                                            dragProgressLocal = progAt(change.position)
                                            dragProgress = dragProgressLocal
                                        } else {
                                            decided = true
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
        )
    }
}

private fun dist(p: Offset, s: androidx.compose.ui.unit.IntSize): Float {
    val dx = p.x - s.width / 2f
    val dy = p.y - s.height / 2f
    return sqrt(dx * dx + dy * dy)
}

 
private fun angleDeg(p: Offset, s: androidx.compose.ui.unit.IntSize): Float =
    Math.toDegrees(atan2(p.y - s.height / 2f, p.x - s.width / 2f).toDouble()).toFloat()

 
private fun progressAt(p: Offset, s: androidx.compose.ui.unit.IntSize): Float =
    ((ARC_HALF_SPAN_DEG - angleDeg(p, s)) / (ARC_HALF_SPAN_DEG * 2f)).coerceIn(0f, 1f)

 
private fun progressAtStraight(p: Offset, s: androidx.compose.ui.unit.IntSize): Float {
    val r = minOf(s.width, s.height) / 2f * ARC_RADIUS_FACTOR
    val span = 2f * r * sin(Math.toRadians(ARC_HALF_SPAN_DEG.toDouble())).toFloat()
    val bottom = s.height / 2f + span / 2f
    return ((bottom - p.y) / span).coerceIn(0f, 1f)
}
