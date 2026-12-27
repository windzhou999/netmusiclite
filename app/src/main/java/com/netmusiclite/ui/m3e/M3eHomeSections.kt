package com.netmusiclite.ui.m3e

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import coil.compose.AsyncImage
import com.netmusiclite.data.HomePlaylistItem
import com.netmusiclite.data.HomeSection
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.Song
import com.netmusiclite.ui.components.pressStretch

private val HOME_SECTION_CARD_SIZE = 86.dp

@Composable
internal fun M3eHomeSectionRow(
    section: HomeSection,
    interactive: Boolean,
    transformation: SurfaceTransformation?,
    onHorizontalBoundsChanged: (key: String, bounds: Rect?) -> Unit,
    onPlaylistClick: (HomePlaylistItem) -> Unit,
    onSongClick: (songs: List<Song>, index: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val key = section.blockCode
    DisposableEffect(key) {
        onDispose { onHorizontalBoundsChanged(key, null) }
    }
    val currentSongId = PlayerEngine.current?.id

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                with(transformation ?: return@graphicsLayer) { applyContainerTransformation() }
            },
    ) {
        Text(
            text = section.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 5.dp),
        )
        val rowState = rememberLazyListState()
        LazyRow(
            state = rowState,
            modifier = Modifier
                .fillMaxWidth()
                .softScrollEdges(rowState)
                .onGloballyPositioned { coords ->
                    onHorizontalBoundsChanged(key, coords.boundsInRoot())
                },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(horizontal = 2.dp),
            userScrollEnabled = interactive,
        ) {
            if (section.playlists.isNotEmpty()) {
                itemsIndexed(
                    items = section.playlists,
                    key = { _, item -> "pl_${section.blockCode}_${item.id}" },
                ) { _, item ->
                    SquareSectionCard(
                        coverUrl = item.coverUrl,
                        title = item.title,
                        subtitle = null,
                        isCurrent = false,
                        enabled = interactive,
                        onClick = { onPlaylistClick(item) },
                    )
                }
            } else {
                itemsIndexed(
                    items = section.songs,
                    key = { _, song -> "sg_${section.blockCode}_${song.id}" },
                ) { index, song ->
                    SquareSectionCard(
                        coverUrl = song.coverUrl,
                        title = song.title,
                        subtitle = song.artist.takeIf { it.isNotBlank() },
                        isCurrent = currentSongId == song.id,
                        enabled = interactive,
                        onClick = { onSongClick(section.songs, index) },
                    )
                }
            }
        }
    }
}

@Composable
private fun Modifier.softScrollEdges(state: LazyListState): Modifier {
    val layer = if (Build.VERSION.SDK_INT >= 29) rememberGraphicsLayer() else null
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
        val edgeWidth = minOf(size.width / 3f, 18.dp.toPx())
        val rightStart = size.width - edgeWidth
        val radius = 1.5.dp.toPx()
        val paint = Paint()
        val left = Rect(0f, 0f, edgeWidth, size.height)
        val right = Rect(rightStart, 0f, size.width, size.height)
        val leftMask = Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), 0f, edgeWidth)
        val rightMask = Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), rightStart, size.width)
        val forwardOnRight = layoutDirection == LayoutDirection.Ltr
        onDrawWithContent {
            val fadeLeft = if (forwardOnRight) state.canScrollBackward else state.canScrollForward
            val fadeRight = if (forwardOnRight) state.canScrollForward else state.canScrollBackward
            if (!fadeLeft && !fadeRight) {
                drawContent()
                return@onDrawWithContent
            }
            layer?.record { this@onDrawWithContent.drawContent() }
            fun drawRow() {
                if (layer == null) drawContent() else drawLayer(layer)
            }
            drawRow()
            fun soften(bounds: Rect, mask: Brush) {
                clipRect(bounds.left, bounds.top, bounds.right, bounds.bottom) {
                    fun sample(offset: Float, weight: Float) {
                        paint.alpha = weight
                        drawContext.canvas.saveLayer(bounds, paint)
                        translate(left = offset) { drawRow() }
                        drawRect(mask, blendMode = BlendMode.DstOut)
                        drawContext.canvas.restore()
                    }
                    sample(-radius, .5f)
                    sample(radius, 1f / 3f)
                    drawRect(mask, blendMode = BlendMode.DstIn)
                }
            }
            if (fadeLeft) soften(left, leftMask)
            if (fadeRight) soften(right, rightMask)
        }
    }
}

@Composable
private fun SquareSectionCard(
    coverUrl: String?,
    title: String,
    subtitle: String?,
    isCurrent: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    val container = MaterialTheme.colorScheme.surfaceContainer.m3eSongSurface(.05f)
    Column(
        modifier = Modifier
            .width(HOME_SECTION_CARD_SIZE)
            .pressStretch(enabled = enabled)
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
                .background(container),
            contentAlignment = Alignment.Center,
        ) {
            if (coverUrl != null) {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = title,
                    modifier = Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = if (subtitle != null) 1 else 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                fontSize = 9.sp,
                lineHeight = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
