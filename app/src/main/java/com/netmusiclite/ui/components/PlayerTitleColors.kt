package com.netmusiclite.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import android.graphics.Bitmap
import androidx.compose.foundation.basicMarquee
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.netmusiclite.data.AppearancePrefs
import com.netmusiclite.data.BackgroundStore
import com.netmusiclite.data.CoverBackdrop
import com.netmusiclite.data.M3eBackgroundStyle
import com.netmusiclite.ui.theme.Bg
import com.netmusiclite.data.PlayerEngine
import java.lang.ref.WeakReference
import com.netmusiclite.ui.theme.playLightTheme


internal object PlayerCoverSample {
    private var current by mutableStateOf<Pair<Any, WeakReference<Bitmap>>?>(null)

    fun publish(model: Any, bitmap: Bitmap) {
        current = model to WeakReference(bitmap)
    }

    fun image(model: Any?): Bitmap? = current?.takeIf { it.first == model }?.second?.get()
}

private fun Bitmap.titleBand(centerY: Float, aspect: Float, clearCover: Boolean): Color {
    val crop = maxOf(aspect / width, 1f / height)
    var red = 0f
    var green = 0f
    var blue = 0f
    for (row in -1..1) {
        val sampleY = (height / 2f + (centerY - .5f + row * .016f) / crop).toInt().coerceIn(0, height - 1)
        for (column in -2..2) {
            val sampleX = (width / 2f + column * .1f * aspect / crop).toInt().coerceIn(0, width - 1)
            val raw = Color(getPixel(sampleX, sampleY))
            val pixel = if (clearCover) {

                val radius = kotlin.math.hypot(column * .1f * aspect, centerY - .5f + row * .016f) * 2f / minOf(aspect, 1f)
                val dim = playerCoverCenterDim()
                val alpha = dim + (.86f - dim) * ((radius - .48f) / .52f).coerceIn(0f, 1f)
                Color.Black.copy(alpha = alpha).compositeOver(raw)
            } else raw
            red += pixel.red
            green += pixel.green
            blue += pixel.blue
        }
    }
    return Color(red / 15f, green / 15f, blue / 15f)
}

internal fun playerCoverCenterDim(): Float = if (AppearancePrefs.isM3e) .56f else 0f

internal fun playerTextColor(background: Color, brightness: Float): Color {
    val displayed = when {
        brightness < 1f -> Color.Black.copy(alpha = 1f - brightness).compositeOver(background)
        brightness > 1f -> Color.White.copy(alpha = brightness - 1f).compositeOver(background)
        else -> background
    }
    // 黑、白两种字色的对比度交点，对任意纯色背景选择对比度较高的一种。
    return if (displayed.luminance() > .17913f) Color.Black else Color.White
}

@Composable
internal fun rememberPlayerTextColor(titleY: Dp, artistY: Dp): Color {
    // 两行共用字色。只有两处背景都足够亮时才用黑字。
    val title = rememberLineTextColor(titleY)
    val artist = rememberLineTextColor(artistY)
    return if (title == artist) title else Color.White
}

@Composable
private fun rememberLineTextColor(centerY: Dp): Color {
    val height = screenHeightUiDp().coerceAtLeast(1.dp)
    val aspect = screenWidthUiDp() / height
    val model = songCoverModel(PlayerEngine.current)
    val showCover = model != null && (AppearancePrefs.coverBackground || AppearancePrefs.playerCover)
    val wallpaper = !showCover && wallpaperShown(active = true)
    val material = AppearancePrefs.isM3e
    val cover = CoverBackdrop.current?.takeIf {
        AppearancePrefs.coverBlurStyle && model != null && !(material && it.light)
    }
    val image = when {
        showCover -> PlayerCoverSample.image(model)
        cover != null -> cover.image.asAndroidBitmap()
        wallpaper -> (BackgroundStore.blurredBgImage?.takeIf { BackgroundStore.bgBlur > .01f }
            ?: BackgroundStore.blurredImage)?.asAndroidBitmap()
        else -> null
    }
    val sample = remember(image, centerY, height, aspect, showCover, material) {
        image?.takeUnless { it.isRecycled }?.titleBand(centerY / height, aspect, showCover)
    }
    val background = when {
        showCover && sample != null -> sample
        !showCover && cover != null && sample != null -> backdropScrim(cover.luminance, cover.light).compositeOver(sample)
        wallpaper -> Bg.copy(alpha = BackgroundStore.dim).compositeOver(sample ?: BackgroundStore.seedColor ?: Bg)
        material && AppearancePrefs.m3eBackgroundStyle == M3eBackgroundStyle.BLACK -> Color.Black
        else -> SongAmbient.colorFor(!material && playLightTheme)
    }
    return playerTextColor(background, AppearancePrefs.backgroundBrightness)
}

 
@Composable
internal fun Modifier.fadingTitleMarquee(): Modifier {
    var textWidth by remember { mutableIntStateOf(0) }
    var viewport by remember { mutableIntStateOf(0) }
    return onSizeChanged { viewport = it.width }
        .graphicsLayer {
            compositingStrategy = if (textWidth > viewport) CompositingStrategy.Offscreen else CompositingStrategy.Auto
        }
        .drawWithCache {
            val edge = (10.dp.toPx() / size.width.coerceAtLeast(1f)).coerceAtMost(.3f)
            val mask = Brush.horizontalGradient(
                0f to Color.Transparent, edge to Color.White,
                1f - edge to Color.White, 1f to Color.Transparent,
            )
            onDrawWithContent {
                drawContent()
                if (textWidth > viewport) drawRect(mask, blendMode = BlendMode.DstIn)
            }
        }
        .basicMarquee()
        .onSizeChanged { textWidth = it.width }
}
