package com.netmusiclite.ui.m3e

import com.netmusiclite.ui.components.WatchLoading

import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.google.android.material.color.utilities.Hct
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.palette.graphics.Palette
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ButtonGroup
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.FilledIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButton
import androidx.wear.compose.material3.IconButtonDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.netmusiclite.data.PlayMode
import com.netmusiclite.data.PlayerEngine
import com.netmusiclite.data.Song
import com.netmusiclite.data.SongQuery
import com.netmusiclite.ui.components.ListFilterCard
import com.netmusiclite.ui.components.PressStretchGroup
import com.netmusiclite.ui.components.pressStretch
import com.netmusiclite.ui.components.AppIcons
import com.netmusiclite.ui.components.SongRow
import com.netmusiclite.ui.components.rememberAliasAwareSongs
import com.netmusiclite.ui.components.songCoverModel
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.isLightTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

 
@Composable
private fun rememberCollectionSeed(cover: Any?): Color? {
    val context = LocalContext.current
    var seed by remember(cover) { mutableStateOf<Color?>(null) }
    LaunchedEffect(cover) {
        if (cover == null) return@LaunchedEffect
        seed = withContext(Dispatchers.IO) {
            runCatching {
                val result = context.imageLoader.execute(
                    ImageRequest.Builder(context).data(cover).size(96).allowHardware(false).build(),
                )
                val bitmap = (result.drawable as? BitmapDrawable)?.bitmap ?: return@runCatching null
                Palette.from(bitmap).maximumColorCount(12).generate().dominantSwatch?.rgb?.let(::Color)
            }.getOrNull()
        }
    }
    return seed
}

@Composable
internal fun rememberPlaybackColors(cover: Any?): PlaybackColors {
    val automatic = com.netmusiclite.data.AppearancePrefs.dynamicColor
    val seed = if (automatic) rememberCollectionSeed(cover) ?: com.netmusiclite.ui.theme.EffectiveSeed
        else com.netmusiclite.data.AppearancePrefs.accent
    val light = isLightTheme
    return remember(seed, light) {
        val chroma = Hct.fromInt(seed.toArgb()).chroma
        val primary = monetColor(seed, if (light) 36 else 80, if (chroma < 6.0) chroma else chroma.coerceIn(24.0, 48.0))
        val secondary = monetColor(seed, if (light) 90 else 30, chroma.coerceAtMost(32.0))
        PlaybackColors(primary, secondary)
    }
}

internal data class PlaybackColors(val primary: Color, val secondary: Color) {
    val onPrimary = com.netmusiclite.ui.theme.onColorFor(primary)
    val onSecondary = com.netmusiclite.ui.theme.onColorFor(secondary)
}

@Composable
private fun CollectionArt(cover: Any?, fallback: ImageVector, modifier: Modifier) {
    val shape = MaterialTheme.shapes.large
    Box(modifier.clip(shape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
        // A rounded library icon also remains visible if an unavailable cover fails to load.
        Icon(fallback, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        if (cover != null) AsyncImage(cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

 
@Composable
fun M3eCollectionSongs(
    title: String,
    cover: Any?,
    songs: List<Song>,
    fallback: ImageVector = AppIcons.Playlist,
    state: LazyListState = rememberLazyListState(),
    loading: Boolean = false,
    emptyMessage: String = "暂无歌曲",
    status: String? = null,
    subscribed: Boolean? = null,
    onSubscribe: (() -> Unit)? = null,
    selected: Set<Long> = emptySet(),
    onToggleSelection: (Song) -> Unit,
    onClearSelection: () -> Unit,
    onDownload: () -> Unit,
    onSelectAll: (() -> Unit)? = null,
    onAddNext: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
    

    onDownloadAll: (() -> Unit)? = null,
     
    onCloud: (() -> Unit)? = null,
    sortReversed: Boolean = false,
    onToggleSort: (() -> Unit)? = null,
    header: (@Composable () -> Unit)? = null,
    showFilter: Boolean = true,
    onPlay: (List<Song>, Int) -> Unit,
) {
    if (loading && state.firstVisibleItemIndex > 0) {
        // Preserve the saved viewport until real items are available, just as the classic page does.
        WatchLoading(Modifier.fillMaxSize())
        return
    }
    var filter by remember { mutableStateOf("") }
    val visible = if (showFilter) rememberAliasAwareSongs(songs, filter) else songs
    val tones = rememberPlaybackColors(cover ?: songCoverModel(songs.firstOrNull()))
    val tint = tones.secondary
    val onTint = tones.onSecondary
    Box(Modifier.fillMaxSize()) {
    M3eList(
        title = title.takeIf { header == null }, state = state,
        safeKeys = if (header == null) emptySet() else setOf("custom_header"),
        rememberViewport = header == null,
    ) {
        if (header != null) item(key = "custom_header") { header() }
        item(key = "collection_head") {
            // Match the lazy item's compressed height by transforming the entire art/playback group.
            // Keeping nested surfaces untransformed makes the cover and both buttons move together.
            M3eTransformingItem(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (header == null) CollectionArt(cover, fallback, Modifier.size(114.dp))
                    if (header == null) Text(
                        "${songs.size} 首歌曲",
                        modifier = Modifier.fillMaxWidth().padding(top = 5.dp),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (header == null) Spacer(Modifier.height(7.dp))
                    val playSource = remember { MutableInteractionSource() }
                    val modeSource = remember { MutableInteractionSource() }
                    val cloudSource = remember { MutableInteractionSource() }
                    val downloadAllSource = remember { MutableInteractionSource() }
                    val groupH = if (onToggleSort != null) 32.dp else 38.25.dp
                    val groupW = 116.5.dp +
                        (if (onToggleSort != null) 33.5.dp else 0.dp) +
                        (if (onDownloadAll != null) 33.5.dp else 0.dp) +
                        (if (onCloud != null) 33.5.dp else 0.dp)
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        PressStretchGroup {
                        ButtonGroup(
                            modifier = Modifier.width(groupW).height(groupH),
                            contentPadding = PaddingValues(0.dp), spacing = if (onToggleSort != null) 2.dp else 4.dp, expansionWidth = 0.dp,
                        ) {
                            Button(
                                onClick = { if (visible.isNotEmpty()) onPlay(visible, 0) }, enabled = visible.isNotEmpty(),
                                modifier = Modifier.weight(2f).minWidth(1.dp).pressStretch(interactionSource = playSource).height(groupH),
                                interactionSource = playSource, contentPadding = PaddingValues(horizontal = 5.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = tones.primary, contentColor = tones.onPrimary),
                            ) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                    Icon(AppIcons.Play, null, Modifier.size(13.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("播放", style = MaterialTheme.typography.labelSmall, maxLines = 1, textAlign = TextAlign.Center)
                                }
                            }
                            FilledIconButton(
                                onClick = {
                                    PlayerEngine.setMode(when (PlayerEngine.playMode) {
                                        PlayMode.LOOP, PlayMode.SINGLE -> PlayMode.SHUFFLE
                                        PlayMode.SHUFFLE -> PlayMode.HEART
                                        PlayMode.HEART -> PlayMode.LOOP
                                    })
                                },
                                modifier = Modifier.weight(1f).minWidth(1.dp).pressStretch(interactionSource = modeSource).height(groupH),
                                interactionSource = modeSource,
                                colors = IconButtonDefaults.filledIconButtonColors(containerColor = tint, contentColor = onTint),
                            ) {
                                Icon(when (PlayerEngine.playMode) {
                                    PlayMode.SHUFFLE -> AppIcons.Shuffle
                                    PlayMode.HEART -> AppIcons.HeartMode
                                    PlayMode.SINGLE -> AppIcons.SingleLoop
                                    else -> AppIcons.Repeat
                                }, PlayerEngine.playMode.label, Modifier.size(17.dp))
                            }
                            if (onToggleSort != null) {
                                val sortSource = remember { MutableInteractionSource() }
                                FilledIconButton(
                                    onClick = onToggleSort,
                                    modifier = Modifier.weight(1f).minWidth(1.dp)
                                        .pressStretch(interactionSource = sortSource).height(groupH),
                                    interactionSource = sortSource,
                                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = tint, contentColor = onTint),
                                ) {
                                    Icon(AppIcons.Sort, if (sortReversed) "倒序，切换正序" else "正序，切换倒序",
                                        Modifier.size(17.dp).graphicsLayer { scaleY = if (sortReversed) 1f else -1f })
                                }
                            }
                            if (onDownloadAll != null) {
                                // 一键下载全部：纯图标圆形按钮（无文字），与播放/模式同一 Material3 圆形件
                                FilledIconButton(
                                    onClick = onDownloadAll,
                                    enabled = visible.isNotEmpty(),
                                    modifier = Modifier.weight(1f).minWidth(1.dp)
                                        .pressStretch(enabled = visible.isNotEmpty(), interactionSource = downloadAllSource)
                                        .height(groupH),
                                    interactionSource = downloadAllSource,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = tint,
                                        contentColor = onTint,
                                    ),
                                ) {
                                    Icon(AppIcons.Download, "下载全部", Modifier.size(17.dp))
                                }
                            }
                            if (onCloud != null) {
                                FilledIconButton(
                                    onClick = onCloud,
                                    modifier = Modifier.weight(1f).minWidth(1.dp).pressStretch(interactionSource = cloudSource).height(groupH),
                                    interactionSource = cloudSource,
                                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = tint, contentColor = onTint),
                                ) {
                                    Icon(AppIcons.Cloud, "云盘", Modifier.size(17.dp))
                                }
                            }
                        }
                        }
                    }
                }
            }
        }
        if (subscribed != null && onSubscribe != null) item(key = "collection_subscribe") {
            Button(onClick = onSubscribe, modifier = Modifier.fillMaxWidth().pressStretch(), transformation = LocalItemTransformation.current,
                colors = ButtonDefaults.buttonColors(containerColor = tint, contentColor = onTint)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (subscribed) AppIcons.HeartFill else AppIcons.Heart, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (subscribed) "已收藏" else "收藏", style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                }
            }
        }
        if (status != null) item(key = "collection_status") {
            Card(
                onClick = {},
                enabled = false,
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                transformation = LocalItemTransformation.current,
            ) {
                Text(status, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            }
        }
        if (showFilter) item(key = "filter") { ListFilterCard(query = filter, onQuery = { filter = it }) }
        if (loading || songs.isEmpty()) item(key = "collection_empty") {
            M3eTransformingItem(Modifier.fillMaxWidth()) {
                if (loading) WatchLoading(Modifier.fillMaxWidth().padding(14.dp)) else Text(
                    com.netmusiclite.data.ReasonCode.decorate(emptyMessage) ?: emptyMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(14.dp))
            }
        }
        itemsIndexed(visible, key = { _, song -> song.id }, contentType = { _, _ -> "song" }) { index, song ->
            SongRow(
                song = song, isCurrent = PlayerEngine.current?.id == song.id,
                selected = song.id in selected, selectMode = selected.isNotEmpty(),
                aliasHint = SongQuery.matchedAlias(song, filter),
                onClick = { if (selected.isNotEmpty()) onToggleSelection(song) else onPlay(visible, index) },
                onLongClick = { onToggleSelection(song) },
            )
        }
    }
    if (selected.isNotEmpty()) {
        M3eSelectionActions(
            count = selected.size,
            actions = buildList {
                if (onSelectAll != null) add(M3eSelectionAction(AppIcons.CheckAll, "全选", onSelectAll))
                add(M3eSelectionAction(AppIcons.Close, "取消选择", onClearSelection))
                if (onAddNext != null) add(M3eSelectionAction(AppIcons.Next, "添加到下一首播放", onAddNext))
                if (onRemove != null) add(M3eSelectionAction(AppIcons.Trash, "移出歌单", onRemove))
                add(M3eSelectionAction(AppIcons.Download, "下载所选", onDownload, primary = true))
            },
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
    }
}

 
@Composable
fun M3eCollectionCard(title: String, subtitle: String, cover: Any?, onClick: () -> Unit) {
    M3eCollectionCard(title, subtitle, cover, compact = false, onClick = onClick)
}

 
@Composable
fun M3eCollectionCard(title: String, subtitle: String, cover: Any?, compact: Boolean, onClick: () -> Unit) {
    val tint = rememberCollectionSeed(cover)?.let { monetColor(it, 25, 28.0).m3eSurface() }
        ?: MaterialTheme.colorScheme.surfaceContainer
    val cardHeight = if (compact) 75.65.dp else 89.dp
    M3ePressSurface(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Card(
                onClick = onClick,
                modifier = Modifier.fillMaxWidth(if (compact) .95f else 1f).height(cardHeight),
                colors = CardDefaults.cardColors(containerColor = tint), contentPadding = PaddingValues(10.dp),
                transformation = LocalItemTransformation.current,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CollectionArt(cover, AppIcons.Playlist, Modifier.size(if (compact) 55.65.dp else 68.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
                        if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
