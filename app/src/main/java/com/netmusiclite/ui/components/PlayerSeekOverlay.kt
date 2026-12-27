package com.netmusiclite.ui.components

import androidx.compose.animation.core.*
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.zIndex
import androidx.wear.compose.material3.TimeText
import androidx.wear.compose.material3.timeTextCurvedText
import com.netmusiclite.ui.theme.PlaySongAccent
import com.netmusiclite.data.AppearancePrefs
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.*
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.ui.theme.PlayAccent
import kotlin.math.*

internal fun seekStep(ms: Double, duration: Long, turns: Double, round: Boolean): Double {
    val delta = when {
        turns > .5 -> turns - 1
        turns < -.5 -> turns + 1
        else -> turns
    }
    return (ms + delta * (if (round) duration.toDouble() else 30000.0))
        .coerceIn(0.0, duration.toDouble())
}

internal class SeekPreview(val duration: Long, start: Long) {
    var target by mutableDoubleStateOf(start.coerceIn(0, duration).toDouble())
    private var phase: Double? = null
    private val initial = target.roundToLong()
    val changed get() = target.roundToLong() != initial

    fun rotate(angle: Double?, round: Boolean) {
        val previous = phase
        phase = angle
        if (angle != null && previous != null) target = seekStep(target, duration, angle - previous, round)
    }

    fun crown(detents: Float) {
        phase = null
        target = (target + detents * 1000.0).coerceIn(0.0, duration.toDouble())
    }
}

private var preview by mutableStateOf<SeekPreview?>(null)
internal val seekPreviewVisible: Boolean get() = preview != null || LinearSeekOverlay.visible

internal fun seekWithCrown(delta: Float, detent: Float): Boolean {
    if (LinearSeekOverlay.visible) {
        if (detent > 0f && delta.isFinite()) {
            val target = PlayerEngine.positionMs + (delta / detent * 1000).roundToLong()
            PlayerEngine.seekTo(target.coerceIn(0L, PlayerEngine.durationMs.coerceAtLeast(0L)))
        }
        return true
    }
    val state = preview ?: return false
    if (detent > 0f && delta.isFinite()) state.crown(delta / detent)
    return true
}

internal fun Modifier.collapseSeekRing(edge: Boolean = false): Modifier = composed {
    val collapse = animateFloatAsState(if (preview != null) 1f else 0f,
        tween(360, easing = FastOutSlowInEasing), label = "seek inner ring")
    graphicsLayer {
        alpha = 1f - collapse.value
        if (!edge) {
            scaleX = 1f - .35f * collapse.value
            scaleY = scaleX
        }
    }
}

internal fun Modifier.holdSeek(): Modifier = composed {
    val round = isRoundScreen()
    val songId = PlayerEngine.current?.id
    val duration = PlayerEngine.durationMs
    val feedback = LocalHapticFeedback.current
    val button = remember { arrayOfNulls<LayoutCoordinates>(1) }
    if (songId == null || duration <= 0) return@composed this
    if (AppearancePrefs.linearSeek) {
        return@composed pointerInput(songId, duration) {
            detectDragGesturesAfterLongPress(onDragStart = {
                LinearSeekOverlay.show()
                feedback.performHapticFeedback(HapticFeedbackType.LongPress)
            }) { change, _ -> change.consume() }
        }
    }
    val zoom = animateFloatAsState(if (preview != null) 1.08f else 1f,
        tween(230, easing = FastOutSlowInEasing), label = "seek button")
    graphicsLayer { scaleX = zoom.value; scaleY = zoom.value }
        .onGloballyPositioned { button[0] = it }.pointerInput(songId, duration, round) {
        var active: SeekPreview? = null
        fun clear() {
            if (preview === active) preview = null
            active = null
        }
        try {
            detectDragGesturesAfterLongPress(
                onDragStart = {
                    active = SeekPreview(duration, PlayerEngine.positionMs)
                    preview = active
                    feedback.performHapticFeedback(HapticFeedbackType.LongPress)
                },
                onDragCancel = ::clear,
                onDragEnd = {
                    val state = active
                    if (state != null && state === preview && state.changed && PlayerEngine.current?.id == songId &&
                        PlayerEngine.durationMs == duration) PlayerEngine.seekTo(state.target.roundToLong())
                    clear()
                }
            ) { change, _ ->
                change.consume()
                val state = active ?: return@detectDragGesturesAfterLongPress
                val vector: Offset
                val deadZone: Float
                if (round) {
                    vector = change.position - Offset(size.width / 2f, size.height / 2f)
                    deadZone = min(size.width, size.height) * .28f
                } else {
                    val node = button[0]?.takeIf { it.isAttached } ?: return@detectDragGesturesAfterLongPress
                    val root = node.findRootCoordinates()
                    vector = root.localPositionOf(node, change.position) -
                        Offset(root.size.width / 2f, root.size.height / 2f)
                    deadZone = min(root.size.width, root.size.height) * .22f
                }
                state.rotate(if (vector.getDistance() <= deadZone) null else
                    atan2(vector.y.toDouble(), vector.x.toDouble()) / (2 * PI), round)
            }
        } finally { clear() }
    }
}

internal fun seekClock(ms: Long): String {
    val seconds = ms / 1000
    fun two(n: Long) = n.toString().padStart(2, '0')
    val hours = if (seconds >= 3600) "${seconds / 3600}:" else ""
    return hours + two(seconds / 60 % 60) + ":" + two(seconds % 60)
}

@Composable
fun PlayerSeekOverlayHost() {
    if (AppearancePrefs.linearSeek) {
        LinearSeekOverlayHost()
        return
    }
    val active = preview
    // Keep the last target through release, even if playback ticks before the seek completes.
    val last = remember(PlayerEngine.current?.id) { mutableStateOf<SeekPreview?>(null) }
    SideEffect { if (active != null) last.value = active }
    val reveal = animateFloatAsState(
        if (active == null) 0f else 1f,
        if (active == null) tween(240, easing = FastOutSlowInEasing)
        else tween(250, delayMillis = 160, easing = FastOutSlowInEasing),
        label = "seek perimeter",
    )
    val visible by remember { derivedStateOf { reveal.value > 0f } }
    if (!visible) return
    val state = active ?: last.value ?: return
    val round = isRoundScreen()
    val tint = if (AppearancePrefs.playShowsWallpaper) PlayAccent else PlaySongAccent
    val clock by remember(state) { derivedStateOf { seekClock(state.target.toLong()) + "/" + seekClock(state.duration) } }
    Box(Modifier.fillMaxSize().zIndex(10f), contentAlignment = Alignment.TopCenter) {
        Spacer(Modifier.fillMaxSize().graphicsLayer {
            val progress = reveal.value
            alpha = progress
            val travel = if (round) 56.dp.toPx() / size.minDimension.coerceAtLeast(1f) else .08f
            scaleX = 1f + (1f - progress) * travel
            scaleY = scaleX
        }.padding(8.5.dp).drawWithCache {
            val track = Path()
            val played = Path()
            val measure = PathMeasure()
            if (!round) {
                val radius = min(24.dp.toPx(), size.minDimension / 2)
                val w = size.width
                val h = size.height
                track.moveTo(w/2, 0f)
                track.lineTo(w-radius,0f)
                track.arcTo(Rect(w-2*radius,0f,w,2*radius),-90f,90f,false)
                track.arcTo(Rect(w-2*radius,h-2*radius,w,h),0f,90f,false)
                track.arcTo(Rect(0f,h-2*radius,2*radius,h),90f,90f,false)
                track.arcTo(Rect(0f,0f,2*radius,2*radius),180f,90f,false)
                track.close()
                measure.setPath(track, true)
            }
            val rail = Color.White.copy(alpha = .28f)
            onDrawBehind {
                val fraction = (state.target / state.duration).toFloat()
                val stroke = Stroke((3f + 8f * reveal.value).dp.toPx(), cap = StrokeCap.Round)
                if (round) {
                    val r = size.minDimension / 2
                    drawCircle(rail, r, style = stroke)
                    if (fraction > 0f) drawArc(tint, -90f, 360f * fraction, false,
                        center - Offset(r,r), Size(2*r,2*r), style = stroke)
                } else {
                    drawPath(track, rail, style = stroke)
                    played.reset()
                    if (measure.getSegment(0f, fraction * measure.length, played, true))
                        drawPath(played, tint, style = stroke)
                }
            }
        })
        val readout = Modifier.graphicsLayer {
            translationY = -64.dp.toPx() * (1f - reveal.value)
            alpha = reveal.value
        }
        if (round) {
            TimeText(modifier = readout.fillMaxSize(), contentPadding = PaddingValues(top = 18.dp)) {
                timeTextCurvedText(clock)
            }
        } else {
            Text(clock, readout.padding(top = 17.dp), color = Color.White, fontSize = 14.sp,
                style = androidx.compose.ui.text.TextStyle(shadow = Shadow(Color.Black, blurRadius = 5f)))
        }
    }
}
