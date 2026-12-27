package com.netmusiclite.ui.screens.gallery

import com.netmusiclite.ui.components.WatchLoading

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import com.netmusiclite.ui.m3e.AdaptiveLazyColumn as LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.netmusiclite.data.BackgroundStore
import com.netmusiclite.ui.components.CenterHint
import com.netmusiclite.ui.components.CircularSideProgress
import com.netmusiclite.ui.components.MediaPermissions
import com.netmusiclite.ui.components.frostedGlass
import com.netmusiclite.ui.components.rotaryList
import com.netmusiclite.ui.nav.popBackStackSafely
import com.netmusiclite.ui.theme.Accent
import com.netmusiclite.ui.theme.OnAccent
import com.netmusiclite.ui.theme.TextPrimary
import com.netmusiclite.ui.theme.TextSecondary
import com.netmusiclite.ui.theme.screenBg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

 
private data class SystemImage(val uri: Uri, val dateMs: Long)

 
private val CUTOFF_2020_MS: Long = java.util.Calendar.getInstance().apply {
    clear()
    set(2020, java.util.Calendar.JANUARY, 1, 0, 0, 0)
}.timeInMillis

 
private const val ARC_MAX_DEG = 50f
private val ARC_MAX_RAD: Float = Math.toRadians(ARC_MAX_DEG.toDouble()).toFloat()
private val ARC_SIN_MAX: Float = sin(ARC_MAX_RAD)
private val ARC_90_RAD: Float = (Math.PI / 2.0).toFloat()

private val TILE_GAP = 7.dp
private val ROW_GAP = 7.dp
private val SIDE_PAD = 10.dp

@Composable
fun GalleryScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = rememberLazyListState()
    val imagePerm = remember { MediaPermissions.images() }
    var granted by remember { mutableStateOf(MediaPermissions.granted(ctx, imagePerm)) }
    var images by remember { mutableStateOf<List<SystemImage>?>(null) } // null = 尚未扫描完
    var scanning by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<String?>(null) }


    suspend fun apply(img: SystemImage) {
        val ok = withContext(Dispatchers.IO) { BackgroundStore.setFrom(img.uri, ctx.contentResolver) }
        if (ok) nav.popBackStackSafely() else toast = "这张图片读取失败，换一张试试"
    }

    suspend fun doScan() {
        scanning = true
        images = scanSystemImages(ctx)
        scanning = false
    }

    // 免权限兜底（沿旧通路）：系统相册单选，选完直接设为背景
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { apply(SystemImage(uri, 0L)) }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { ok ->
        granted = ok
        if (ok) scope.launch { doScan() }
    }

    // 进入即自动扫描：未授权先弹系统权限对话框（「使用该功能时才申请」的时机就在这里）
    LaunchedEffect(Unit) {
        if (granted) doScan() else permLauncher.launch(imagePerm)
    }
    LaunchedEffect(toast) { if (toast != null) { delay(2600); toast = null } }

    // ⚠ screenWidthUiDp = UI 坐标系屏宽：密度被等比缩放后 LocalConfiguration.screenWidthDp
    //   不再等于屏宽，用它算瓦片尺寸会让列宽在非 233dp 屏上偏小/偏大（见 Common.kt 注释）
    val screenW = com.netmusiclite.ui.components.screenWidthUiDp()
    val tileSize = (screenW - SIDE_PAD * 2 - TILE_GAP) / 2
    val pitchPx = with(LocalDensity.current) { (tileSize + ROW_GAP).toPx() }
    val rows = remember(images) { images.orEmpty().chunked(2) }
    // 与全站堆叠列表同口径：行索引 + 行内滚动比例（/行距），滚动中进度连续推进
    val progress by remember(state, rows.size, pitchPx) {
        derivedStateOf {
            if (rows.size <= 1) 0.15f
            else {
                val first = com.netmusiclite.ui.m3e.listFirstIndex(state)
                val part = com.netmusiclite.ui.m3e.listFirstOffset(state) / pitchPx.coerceAtLeast(1f)
                ((first + part) / (rows.size - 1f)).coerceIn(0.15f, 1f)
            }
        }
    }

    Box(Modifier.fillMaxSize().background(screenBg())) {
        when {
            !granted && images == null -> PermissionPanel(
                onRequest = { permLauncher.launch(imagePerm) },
                onSystemPicker = {
                    pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            )

            scanning && images == null -> WatchLoading(Modifier.fillMaxSize())

            images != null && images!!.isEmpty() -> EmptyPanel(
                onSystemPicker = {
                    pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            )

            else -> {
                val list = images ?: emptyList()
                Box(Modifier.fillMaxSize().rotaryList(state)) {
                    LazyColumn(
                        state = state,
                        modifier = Modifier.fillMaxSize(),
                        // 上下各留 (视口-行高)/2：首/末行也能滚到正中（与全站堆叠列表一致）
                        // 视口高取 screenHeightUiDp（UI 坐标系），非正方形屏也正确
                        contentPadding = PaddingValues(
                            horizontal = SIDE_PAD,
                            vertical = (com.netmusiclite.ui.components.screenHeightUiDp() - tileSize) / 2,
                        ),
                        verticalArrangement = Arrangement.spacedBy(ROW_GAP),
                    ) {
                        itemsIndexed(rows, key = { _, r -> r.first().uri.toString() }) { rowIndex, row ->
                            Row(
                                Modifier.fillMaxWidth().arcRow(state, rowIndex),
                                horizontalArrangement = Arrangement.spacedBy(TILE_GAP),
                            ) {
                                row.forEach { img ->
                                    GalleryTile(img, Modifier.weight(1f)) { scope.launch { apply(img) } }
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
                if (list.size > 1) {
                    CircularSideProgress(progress = { progress }, modifier = Modifier.fillMaxSize())
                }
            }
        }

        
        //   图片列表本身就是界面主体，顶部不再挂胶囊。toast 保留（设为背景失败时才出现）。

        if (toast != null) {
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 46.dp)) {
                Text(
                    
                    com.netmusiclite.data.ReasonCode.decorate(toast) ?: toast!!,
                    fontSize = 11.sp, color = Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xCC2B2B33))
                        .padding(horizontal = 16.dp, vertical = 7.dp),
                )
            }
        }
    }
}

private fun Modifier.arcRow(state: LazyListState, rowIndex: Int): Modifier = if (com.netmusiclite.data.AppearancePrefs.isM3e) this else graphicsLayer {
    val info = com.netmusiclite.ui.m3e.listLayoutInfo(state)
    val item = info.visibleItemsInfo.firstOrNull { it.index == rowIndex } ?: return@graphicsLayer
    val vpMid = (info.viewportStartOffset + info.viewportEndOffset) / 2f
    val halfVp = (info.viewportEndOffset - info.viewportStartOffset) / 2f
    if (halfVp <= 0f) return@graphicsLayer
    val d = item.offset + item.size / 2f - vpMid
    val u = d / halfVp
    val angle = (abs(u) * ARC_MAX_RAD).coerceAtMost(ARC_90_RAD)
    val y = halfVp * (sin(angle) / ARC_SIN_MAX)
    translationY = (if (u < 0f) -y else y) - d
    val sc = cos(angle)
    scaleX = sc
    scaleY = sc
    val t = abs(u).coerceAtMost(1f)
    alpha = 1f - 0.28f * (t * t * (3f - 2f * t))
}

 
@Composable
private fun GalleryTile(img: SystemImage, modifier: Modifier, onClick: () -> Unit) {
    val ctx = LocalContext.current
    Box(
        modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onClick() },
    ) {
        AsyncImage(
            model = ImageRequest.Builder(ctx)
                .data(img.uri)
                .size(320)
                .crossfade(false)
                .build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

 
@Composable
private fun PermissionPanel(onRequest: () -> Unit, onSystemPicker: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 40.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "需要读取相册权限\n才能扫描系统图片",
            fontSize = 12.sp, color = TextSecondary, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        CapsuleAction("申请权限", primary = true, onClick = onRequest)
        Spacer(Modifier.height(9.dp))
        CapsuleAction("从系统相册选择", primary = false, onClick = onSystemPicker)
    }
}

 
@Composable
private fun EmptyPanel(onSystemPicker: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 40.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "没有找到 2020 年后的图片",
            fontSize = 12.sp, color = TextSecondary, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        CapsuleAction("从系统相册选择", primary = false, onClick = onSystemPicker)
    }
}

 
@Composable
private fun CapsuleAction(text: String, primary: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .clip(shape)
            .then(if (primary) Modifier.background(Accent) else Modifier.frostedGlass(shape))
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, fontSize = 12.sp, fontWeight = FontWeight.Normal,
            color = if (primary) OnAccent else TextPrimary,
        )
    }
}

 
private suspend fun scanSystemImages(ctx: Context): List<SystemImage> = withContext(Dispatchers.IO) {
    val collection: Uri = if (Build.VERSION.SDK_INT >= 29)
        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
    else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val cutoffSec = CUTOFF_2020_MS / 1000
    val sel = "(${MediaStore.Images.Media.DATE_TAKEN} >= $CUTOFF_2020_MS)" +
        " OR ((${MediaStore.Images.Media.DATE_TAKEN} IS NULL OR ${MediaStore.Images.Media.DATE_TAKEN} = 0)" +
        " AND ${MediaStore.Images.Media.DATE_ADDED} >= $cutoffSec)"
    val out = mutableListOf<SystemImage>()
    runCatching {
        val proj = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
        )
        ctx.contentResolver.query(collection, proj, sel, null, null)?.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val iTaken = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
            val iAdded = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            while (c.moveToNext()) {
                val taken = c.getLong(iTaken)
                val dateMs = if (taken > 0) taken else c.getLong(iAdded) * 1000L
                // 二次校验：个别 provider 对 selection 支持不完整，这里兜一层
                if (dateMs < CUTOFF_2020_MS) continue
                out += SystemImage(ContentUris.withAppendedId(collection, c.getLong(iId)), dateMs)
            }
        }
    }
    out.sortedByDescending { it.dateMs }
}
