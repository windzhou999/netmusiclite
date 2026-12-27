package com.netmusiclite.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.mutableStateMapOf
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

// 不是顶层扩展 —— 写 `import kotlinx.coroutines.limitedParallelism` 会直接 Unresolved reference。

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
object LocalCoverStore {

    private const val TAG = "LocalCover"

    @Volatile private var appCtx: Context? = null

    

    private val scope =
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO.limitedParallelism(1))
    private val inflight = HashSet<Long>()

     
    val states = mutableStateMapOf<Long, Int>()

     
    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
    }

    private fun dir(ctx: Context): File = File(ctx.filesDir, "covers_local")

    fun coverFile(ctx: Context, songId: Long): File = File(dir(ctx), "$songId.jpg")

     
    fun coverFileIfReady(songId: Long): File? {
        val ctx = appCtx ?: return null
        if (states[songId] != 2) return null
        val f = coverFile(ctx, songId)
        return f.takeIf { it.exists() && it.length() > 0 }
    }

    

    fun ensure(songId: Long, audioUri: Uri) {
        val ctx = appCtx ?: return
        if (states[songId] != null) return // 2/1/-1 均视为已处理；未处理（null）才入队
        synchronized(inflight) {
            if (!inflight.add(songId)) return
        }
        scope.launch {
            states[songId] = 1
            val state = runCatching { extract(ctx, songId, audioUri) }
                .onFailure { Log.w(TAG, "extract fail id=$songId: $it") }
                .getOrDefault(-1)
            states[songId] = state
            synchronized(inflight) { inflight.remove(songId) }
        }
    }

    private fun extract(ctx: Context, songId: Long, audioUri: Uri): Int {
        val mmr = MediaMetadataRetriever()
        val bytes = runCatching {
            mmr.setDataSource(ctx, audioUri)
            mmr.embeddedPicture
        }.getOrNull()
        runCatching { mmr.release() }
        if (bytes == null || bytes.isEmpty()) return -1
        return runCatching {
            val f = coverFile(ctx, songId)
            f.parentFile?.mkdirs()
            val tmp = File(f.parentFile, "${f.name}.tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(f)) {
                tmp.delete()
                f.writeBytes(bytes)
            }
            2
        }.getOrDefault(-1)
    }
}
