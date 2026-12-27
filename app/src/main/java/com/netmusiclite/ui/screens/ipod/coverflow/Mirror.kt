package com.netmusiclite.ui.screens.ipod.coverflow

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

private const val MIRROR_LENGTH_RATIO = 0.55f
private const val MIRROR_MAX_ALPHA = 0.374f
private const val MIRROR_RESOLUTION = 0.125f

@Composable
internal fun Modifier.reflectedCover(enabled: Boolean): Modifier {
    if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return this

    val cover = rememberGraphicsLayer()
    val reflection = rememberGraphicsLayer()
    return drawWithCache {
        val width = size.width
        val height = size.height
        val mirrorHeight = height * MIRROR_LENGTH_RATIO
        val texture = IntSize(
            (width * MIRROR_RESOLUTION).roundToInt().coerceAtLeast(1),
            (mirrorHeight * MIRROR_RESOLUTION).roundToInt().coerceAtLeast(1),
        )
        val fade = ShaderBrush(
            LinearGradientShader(
                from = Offset.Zero,
                to = Offset(0f, texture.height.toFloat()),
                colors = listOf(Color.Black.copy(alpha = MIRROR_MAX_ALPHA), Color.Transparent),
            ),
        )
        reflection.compositingStrategy = CompositingStrategy.Offscreen
        reflection.clip = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            reflection.renderEffect = BlurEffect(1.2f, 1.2f, TileMode.Clamp)
        }
        onDrawWithContent {
            if (width <= 0f || height <= 0f) return@onDrawWithContent
            cover.record { this@onDrawWithContent.drawContent() }
            drawLayer(cover)
            reflection.record(size = texture) {
                withTransform({
                    scale(texture.width / width, -texture.height / mirrorHeight, pivot = Offset.Zero)
                    translate(top = -height)
                }) {
                    drawLayer(cover)
                }
                drawRect(brush = fade, blendMode = BlendMode.DstIn)
            }
            withTransform({
                translate(top = height)
                scale(width / texture.width, mirrorHeight / texture.height, pivot = Offset.Zero)
            }) {
                drawLayer(reflection)
            }
        }
    }
}
