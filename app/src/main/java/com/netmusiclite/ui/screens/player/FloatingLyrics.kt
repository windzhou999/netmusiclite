package com.netmusiclite.ui.screens.player

import android.app.Service
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.*
import androidx.savedstate.*
import com.netmusiclite.WmusicApp
import com.netmusiclite.data.*
import com.netmusiclite.ui.components.SongAmbient
import kotlinx.coroutines.delay
import kotlin.math.*

internal object FloatingLyrics {
    var enabled by mutableStateOf(false)
    private var window: LyricWindow? = null
    var service: Service? = null
        set(value) {
            hide()
            field = value
            if (value != null) showIfNeeded()
        }

    fun showIfNeeded() {
        val context = service ?: return
        if (!enabled || WmusicApp.isForeground || window != null) return
        if (!Settings.canDrawOverlays(context)) {
            enabled = false
            return
        }
        val overlay = LyricWindow(context)
        window = overlay
        try {
            overlay.attach()
        } catch (error: RuntimeException) {
            android.util.Log.w("FloatingLyrics", "无法显示悬浮歌词", error)
            enabled = false
            hide()
        }
    }

    fun hide() {
        window?.dispose()
        window = null
    }
}

private class LyricWindow(context: Service) : SavedStateRegistryOwner {
    override val lifecycle = LifecycleRegistry(this)
    private val controller = SavedStateRegistryController.create(this)
    override val savedStateRegistry get() = controller.savedStateRegistry
    private val manager = context.getSystemService(WindowManager::class.java)
    private val view = ComposeView(context)
    private val metrics = context.resources.displayMetrics
    private val round = context.resources.configuration.isScreenRound
    private val diameter = min(metrics.widthPixels, metrics.heightPixels)
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var editing by mutableStateOf(false)
    private var downX = 0f
    private var downY = 0f
    private var originX = 0
    private var originY = 0
    private var moved = false
    private var lastTap = 0L
    private val lock = Runnable { editing = false }

    @Suppress("DEPRECATION")
    private val params = LayoutParams(
        (diameter * 0.72f).toInt(), (diameter * 0.17f).toInt(),
        if (Build.VERSION.SDK_INT >= 26) LayoutParams.TYPE_APPLICATION_OVERLAY else LayoutParams.TYPE_PHONE,
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.CENTER
        y = (diameter * 0.2f).toInt()
    }

    fun attach() {
        controller.performRestore(null)
        view.setViewTreeLifecycleOwner(this)
        view.setViewTreeSavedStateRegistryOwner(this)
        lifecycle.currentState = Lifecycle.State.RESUMED
        view.setContent { LyricStrip(editing, ::resizeForTranslation) }
        view.setOnTouchListener { _, event -> handleTouch(event) }
        manager.addView(view, params)
    }

    private fun resizeForTranslation(bilingual: Boolean) {
        val height = (diameter * if (bilingual) 0.25f else 0.17f).toInt()
        if (params.height == height || !view.isAttachedToWindow) return
        params.height = height
        move(params.x, params.y)
    }

    fun dispose() {
        view.removeCallbacks(lock)
        lifecycle.currentState = Lifecycle.State.DESTROYED
        view.disposeComposition()
        if (view.parent != null) manager.removeViewImmediate(view)
    }

    private fun handleTouch(event: MotionEvent): Boolean {
        val dx = event.rawX - downX
        val dy = event.rawY - downY
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                view.removeCallbacks(lock)
                downX = event.rawX
                downY = event.rawY
                originX = params.x
                originY = params.y
                moved = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (hypot(dx, dy) > slop) moved = true
                if (editing && moved) move(originX + dx.toInt(), originY + dy.toInt())
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (moved || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                    lastTap = 0L
                } else if (editing && lastTap > 0 && event.eventTime - lastTap <= ViewConfiguration.getDoubleTapTimeout()) {
                    FloatingLyrics.enabled = false
                    view.post { FloatingLyrics.hide() }
                    return true
                } else {
                    lastTap = if (editing) event.eventTime else 0L
                    editing = true
                }
                if (editing) view.postDelayed(lock, 5000)
            }
        }
        return true
    }

    // Clamp the outermost corner to the circular display, including during diagonal drags.
    private fun move(x: Int, y: Int) {
        val radius = diameter * 0.49
        fun chord(offset: Int) = sqrt(max(0.0, radius * radius - offset.toDouble() * offset)).toInt()
        val maxY = (if (round) chord(params.width / 2) else metrics.heightPixels / 2) - params.height / 2
        params.y = y.coerceIn(-maxY, maxY)
        val edge = abs(params.y) + params.height / 2
        val maxX = (if (round) chord(edge) else metrics.widthPixels / 2) - params.width / 2
        params.x = x.coerceIn(-maxX, maxX)
        manager.updateViewLayout(view, params)
    }
}

// Draw outside the karaoke layer so the progress mask never fades the outline.
private fun Modifier.lyricOutline(color: Color, layout: () -> TextLayoutResult?) = drawWithCache {
    val result = layout()
    val width = result?.layoutInput?.style?.fontSize?.toPx() ?: 0f
    val stroke = Stroke(width = (width * 0.13f).coerceAtLeast(2f), join = StrokeJoin.Round)
    onDrawBehind {
        if (result != null) drawText(result, color = color, drawStyle = stroke)
    }
}

@Composable
private fun LyricStrip(editing: Boolean, resize: (Boolean) -> Unit) {
    val song = PlayerEngine.current ?: return
    val context = LocalContext.current
    val cover = songCoverModel(song)
    LaunchedEffect(song.id, cover) { SongAmbient.pull(cover) }
    var lyrics by remember(song.id) { mutableStateOf<LoadedLyrics?>(null) }
    LaunchedEffect(song.id) {
        lyrics = runCatching { loadLyrics(context, song, includePronunciation = false) }.getOrNull()
    }
    val lines = lyrics?.lines.orEmpty()
    val translations = if (AppearancePrefs.lyricTranslation) lyrics?.translations.orEmpty() else emptyMap()
    // Reserve space for the whole song so untranslated lines never shift the drag target.
    LaunchedEffect(translations.isNotEmpty()) { resize(translations.isNotEmpty()) }
    val position = remember(song.id) { mutableLongStateOf(PlayerEngine.positionMs) }
    val playing = PlayerEngine.isPlaying
    val power = remember(context) { context.getSystemService(android.os.PowerManager::class.java) }
    LaunchedEffect(song.id, playing) {
        if (playing) while (true) {
            if (power.isInteractive) {
                position.longValue = PlayerEngine.lyricPositionMs()
                delay(50)
            } else delay(1000)
        } else snapshotFlow { PlayerEngine.positionMs }.collect { position.longValue = it }
    }
    val index by remember(lines, position) { derivedStateOf { LyricPlayback.active(lines, position.longValue) } }
    val line = lines.getOrNull(index)
    val translation = remember(translations, line) { line?.let { translations.translationFor(it) } }
    val words = remember(lines, index) {
        if (line == null) emptyList() else line.words?.takeIf { it.isNotEmpty() }
            ?: fakeCharWords(line.text, line.timeMs, singWindowMs(line, lines.getOrNull(index + 1)?.timeMs))
    }
    val ink = currentLyricInk().copy(alpha = 1f)
    val tint = if (ink.luminance() > 0.18f) Color.Black else Color.White
    val surface = if (editing) {
        val shape = RoundedCornerShape(28)
        Modifier.clip(shape)
            .background(tint.copy(alpha = 0.10f))
            .drawWithCache {
                // Cache a subtle grain so the frost stays still during karaoke updates.
                val random = kotlin.random.Random(42)
                val grain = List((size.width * size.height / 6).toInt()) {
                    Offset(random.nextFloat() * size.width, random.nextFloat() * size.height)
                }
                onDrawBehind {
                    drawPoints(grain, PointMode.Points, tint.copy(alpha = 0.06f), strokeWidth = 1f)
                }
            }
            .border(1.dp, ink.copy(alpha = 0.65f), shape)
    } else Modifier
    BoxWithConstraints(
        Modifier.fillMaxSize().then(surface),
        contentAlignment = Alignment.Center,
    ) {
        val bilingual = translation != null
        val mainHeight = if (bilingual) maxHeight * 0.54f else maxHeight
        val size = with(LocalDensity.current) {
            minOf(maxWidth * 0.08f, mainHeight * 0.39f).toSp()
        }
        val text = line?.text ?: song.title
        var layout by remember(text, size) { mutableStateOf<TextLayoutResult?>(null) }
        Column(Modifier.fillMaxWidth(0.94f), horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText(
                text = text,
                style = TextStyle(color = ink, fontSize = size, lineHeight = size * 1.2f,
                    fontWeight = FontWeight(350), textAlign = TextAlign.Center),
                modifier = Modifier.fillMaxWidth().heightIn(max = mainHeight).clipToBounds()
                    .wrapContentHeight(Alignment.Top, unbounded = true)
                    .offset {
                        val result = layout
                        if (result == null || result.lineCount <= 2) return@offset IntOffset.Zero
                        // Keep the two rows containing the current word visible on small watches.
                        var offset = 0
                        for (word in words) {
                            val fraction = LyricsDisplayMetrics.wordProgress(
                                word.startMs, word.durationMs, position.longValue.toFloat(),
                            )
                            offset += (fraction * word.text.length).toInt()
                            if (fraction < 1f) break
                        }
                        val row = result.getLineForOffset(offset.coerceAtMost(text.lastIndex.coerceAtLeast(0)))
                        val top = minOf(row / 2 * 2, result.lineCount - 2)
                        IntOffset(0, -result.getLineTop(top).roundToInt())
                    }
                    .lyricOutline(tint) { layout }
                    .drawWithContent {
                        val result = layout
                        if (words.isEmpty() || result == null) drawContent()
                        else drawKaraokeDim({ drawContent() }, words, position.longValue.toFloat(), result,
                            0f, 0f, dim = 0.85f)
                    },
                onTextLayout = { layout = it },
            )
            if (translation != null) {
                val subSize = size * (LyricsDisplayMetrics.TRANSLATION_SP / LyricsDisplayMetrics.MAIN_SP)
                var translationLayout by remember(translation, subSize) { mutableStateOf<TextLayoutResult?>(null) }
                BasicText(
                    text = translation,
                    modifier = Modifier.lyricOutline(tint) { translationLayout },
                    onTextLayout = { translationLayout = it },
                    style = TextStyle(
                        color = ink, fontSize = subSize, lineHeight = subSize * 1.2f,
                        fontWeight = FontWeight(350), textAlign = TextAlign.Center,
                    ),
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        }
    }
}
