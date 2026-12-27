package com.netmusiclite.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import com.netmusiclite.data.Song
import com.netmusiclite.data.AppearancePrefs
import com.netmusiclite.data.PlayerEngine

fun songCoverModel(song: Song?): Any? = com.netmusiclite.data.songCoverModel(song)

 
@Composable
fun CoverImage(
    url: Any?,
    size: Dp,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(10.dp),
    musicPlaceholder: Boolean = true,
) {
    val model = when (url) {
        is String -> if (url.isNotEmpty() && !url.startsWith("local://")) {
            ImageRequest.Builder(LocalContext.current).data(url).size(size.value.toInt() * 2).build()
        } else null
        is java.io.File, is android.net.Uri, is ByteArray -> url
        else -> null
    }
    val bounds = modifier.size(size).clip(shape)
    if (model == null && AppearancePrefs.isM3e) {
        Box(bounds.background(androidx.wear.compose.material3.MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            androidx.wear.compose.material3.Icon(AppIcons.Note, null, Modifier.size(size / 3), tint = androidx.wear.compose.material3.MaterialTheme.colorScheme.onPrimaryContainer)
        }
    } else if (!musicPlaceholder) {
        AsyncImage(model, null, bounds, contentScale = ContentScale.Crop)
    } else {
        CoverArtwork(model, bounds)
    }
}

@Composable
internal fun CoverArtwork(model: Any?, modifier: Modifier) {
    if (AppearancePrefs.isM3e) {
        AsyncImage(model, null, modifier, contentScale = ContentScale.Crop)
    } else if (model == null) {
        MusicPlaceholder(modifier)
    } else {
        SubcomposeAsyncImage(
            model = model,
            contentDescription = null,
            modifier = modifier,
            contentScale = ContentScale.Crop,
            loading = { MusicPlaceholder(Modifier.fillMaxSize()) },
            error = { MusicPlaceholder(Modifier.fillMaxSize()) },
        )
    }
}

@Composable
internal fun MusicPlaceholder(modifier: Modifier) {
    Box(modifier.background(Color.White), contentAlignment = Alignment.Center) {
        Icon(
            imageVector = AppIcons.Note,
            contentDescription = null,
            tint = Color.DarkGray,
            modifier = Modifier
                .sizeIn(maxWidth = 46.dp, maxHeight = 46.dp)
                .fillMaxHeight(0.62f)
                .aspectRatio(1f)
                .shadow(2.dp, CircleShape)
                .background(Color.White, CircleShape),
        )
    }
}

@Composable
fun SongCover(song: Song, size: Dp, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(10.dp)) {
    CoverImage(songCoverModel(song), size, modifier, shape)
}

 
private const val ROTATE_TICK_MS = 66L

internal object RotatingCoverAngle {
    var value: Float = 0f
}

@Composable
fun RotatingCover(song: Song?, size: Dp, playing: Boolean, modifier: Modifier = Modifier) {
    if (com.netmusiclite.data.AppearancePrefs.lowPerformanceMode) {
        Box(modifier.size(size), contentAlignment = Alignment.Center) {
            CoverImage(songCoverModel(song), size, Modifier, CircleShape)
        }
        return
    }
    var angle by remember { mutableFloatStateOf(RotatingCoverAngle.value) }
    
    //   旧实现是 `while(true){ withFrameNanos{}; if(frame%4==0) angle += 0.4f }`：
    //   视觉确实是 15fps，但帧回调是 60/90fps —— 播放期间应用每秒被唤醒 60~90 次去跑
    //   一个空 lambda，帧时钟永不空闲、CPU 进不了浅睡（页面看着静止，电流下不来）。
    //   改成 delay 后：唤醒 15 次/秒，且每次都是真要重绘的那一帧。
    //   角速度与旧版在 60Hz 屏上完全一致（60/4 = 15 次/秒 × 0.4° = 6°/s），观感零变化。
    val isWindowFocused = LocalWindowInfo.current.isWindowFocused
    androidx.compose.runtime.LaunchedEffect(song?.id, playing, isWindowFocused) {
        if (!playing || !isWindowFocused) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(ROTATE_TICK_MS)
            angle = (angle + 0.4f) % 360f
            RotatingCoverAngle.value = angle
        }
    }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        val coverModel = songCoverModel(song)
        AnimatedContent(
            targetState = coverModel,
            transitionSpec = {
                // 方向镜像：next（+1）新封面自右侧滑入、旧封面向左退出（原行为）；
                // prev（-1）整体取反 —— 与新封面「来自上一首的方向」一致。
                if (PlayerEngine.skipDirection >= 0) {
                    slideInHorizontally(tween(350)) { it } togetherWith
                        slideOutHorizontally(tween(350)) { -it }
                } else {
                    slideInHorizontally(tween(350)) { -it } togetherWith
                        slideOutHorizontally(tween(350)) { it }
                }
            },
            label = "coverSlide",
        ) { model ->
            // 旋转只作用于封面内容本身：滑动过渡不受旋转角影响，始终沿屏幕 X 轴左出右进
            Box(Modifier.size(size).graphicsLayer { rotationZ = angle }) {
                CoverImage(model, size, Modifier, CircleShape)
            }
        }
    }
}
