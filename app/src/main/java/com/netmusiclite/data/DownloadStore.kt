package com.netmusiclite.data

import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File

object DownloadStore {
    private lateinit var ctx: Context
    
    private val http = OkHttpClient.Builder()
        .protocols(listOf(okhttp3.Protocol.HTTP_1_1))
        .build()
    private val dlScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
    val states = mutableStateMapOf<Long, Int>()
    // 下载管理页观测态：排队中（enqueue 后未开始的歌）/ 失败（含原因），均为可组合观察态
    val pendingQueue = mutableStateListOf<Song>()
    val failed = mutableStateMapOf<Long, FailedDownload>()
    var currentDownload by mutableStateOf<Song?>(null)
        private set
    // ⚠ 主线程（删除/UI 读）与 IO 线程（下载/落盘）并发访问，必须 ConcurrentHashMap，
    
    private val index = java.util.concurrent.ConcurrentHashMap<Long, Song>()
     
    private val downloadedAt = java.util.concurrent.ConcurrentHashMap<Long, Long>()
    

    private val sourceOf = java.util.concurrent.ConcurrentHashMap<Long, DownloadSource>()
     
    var sourceVersion by mutableStateOf(0)
        private set
    private val indexReady = CompletableDeferred<Unit>()
    private val persistLock = Any()
    
    // 同时批量下载）时，若同一首歌重复进入 pendingQueue，下载管理页 LazyColumn 会出现
    // 重复 key "pd_x" → IllegalArgumentException 直接崩溃
    private val queueLock = Any()
    // UI 观测版本号：pendingQueue/failed 每次结构性变更 +1，下载管理页读版本触发重组。
    // 300 首并发批量下载时 IO 线程高频增删 + 主线程组合遍历，直接迭代 SnapshotStateList
    
    // 锁内快照拷贝，绝不与 IO 并发迭代
    var pendingVersion by mutableStateOf(0)
        private set
    var failedVersion by mutableStateOf(0)
        private set

    
    // 复制循环按 64KB 块高频自增，若走 Snapshot 态会按块触发全页重组。UI 侧自行 500ms 采样差值。
    @Volatile var bytesReadTotal = 0L      // 进程内累计下载字节（UI 采样差值算瞬时速度）
        private set
    @Volatile var currentBytes = 0L        // 当前歌曲已接收字节
        private set
    @Volatile var currentTotal = 0L        // 当前歌曲总字节（Content-Length，未知为 0）
        private set

    // 协作取消集合：长按删除下载中的歌时标记，复制循环逐块检查后中止并清理半截文件
    private val cancelRequests = java.util.concurrent.ConcurrentHashMap.newKeySet<Long>()

     
    fun pendingCopy(): List<Song> = synchronized(queueLock) { pendingQueue.toList() }

     
    fun failedCopy(): List<FailedDownload> = synchronized(queueLock) { failed.values.toList() }

    
    // 恢复时把队列剩余整批重新走标准 enqueue 链路
    var paused by mutableStateOf(false)
        private set

     
    fun pauseAll() {
        if (!paused) {
            paused = true
            pendingVersion++ // 队列观测态变化即时刷 UI
        }
    }

     
    fun resumeAll() {
        if (!paused) return
        paused = false
        val leftovers = synchronized(queueLock) {
            val l = pendingQueue.toList()
            if (l.isNotEmpty()) {
                pendingQueue.clear()
                pendingVersion++
            }
            l
        }
        if (leftovers.isNotEmpty()) enqueue(leftovers)
    }

    

    fun removeTasks(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        synchronized(queueLock) {
            if (pendingQueue.removeAll { it.id in ids }) pendingVersion++
            if (failed.keys.removeAll { it in ids }) failedVersion++
        }
        if (currentDownload?.id in ids) cancelRequests.add(currentDownload!!.id)
    }

    fun init(context: Context) {
        ctx = context.applicationContext
        // 索引文件解析移后台，不阻塞启动；完成后把已下载标记补进状态表
        dlScope.launch {
            try {
                loadIndex()
                index.keys.forEach { states[it] = 2 }
            } finally {
                indexReady.complete(Unit)
            }
            backfillCovers()
        }
    }

    

    private suspend fun backfillCovers() {
        delay(20_000) // 避开启动热身与 1.5s 错峰任务窗口
        for (s in index.values) {
            if (coverFile(s.id) != null || embeddedFile(s.id) != null) continue
            val cv = s.coverUrl?.takeIf { it.isNotBlank() && !it.startsWith("local://") } ?: continue
            if (!fetchCover(s.id, cv)) return
        }
    }

     
    private const val PUBLIC_DOWNLOAD_SUBDIR = "WMusic"
    private val PUBLIC_DOWNLOAD_REL_PATH = "${Environment.DIRECTORY_DOWNLOADS}/$PUBLIC_DOWNLOAD_SUBDIR/"

    

    @Volatile private var dirCache: File? = null
    @Volatile private var readDirsCache: List<File>? = null

    fun dir(): File {
        dirCache?.let { return it }
        synchronized(this) {
            dirCache?.let { return it }
            val d = ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: File(ctx.filesDir, "download")
            runCatching { d.mkdirs() }
            dirCache = d
            return d
        }
    }

     
    @Suppress("DEPRECATION")
    private fun publicDownloadDir(): File =
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), PUBLIC_DOWNLOAD_SUBDIR)

    

    private fun assetDir() = File(ctx.filesDir, "download_assets")

    private fun readDirs(): List<File> {
        readDirsCache?.let { return it }
        synchronized(this) {
            readDirsCache?.let { return it }
            val dirs = LinkedHashMap<String, File>()
            fun add(f: File?) {
                if (f != null) dirs.putIfAbsent(f.absolutePath, f)
            }
            add(assetDir())
            add(runCatching { publicDownloadDir() }.getOrNull())
            add(dir())
            add(ctx.getExternalFilesDir(Environment.DIRECTORY_MUSIC))
            add(File(ctx.filesDir, "music"))
            val result = dirs.values.toList()
            readDirsCache = result
            return result
        }
    }

     
    private fun findExistingFile(fileName: String): File? {
        for (d in readDirs()) {
            val f = File(d, fileName)
            if (f.exists() && f.length() > 0L) return f
        }
        return null
    }

     
    internal fun mimeTypeFor(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase()) {
        "flac" -> "audio/flac"
        "m4a" -> "audio/mp4"
        "mp3" -> "audio/mpeg"
        "aac" -> "audio/aac"
        "ogg" -> "audio/ogg"
        "jpg", "jpeg" -> "image/jpeg"
        else -> "application/octet-stream"
    }

    

    private fun commitToDownloadDir(tmpFile: File, fileName: String): File? {
        if (!tmpFile.exists() || tmpFile.length() <= 0L) return null
        require(fileName.substringAfterLast('.') in AUDIO_EXTS)
        val publicFile = runCatching { writeToPublicDownload(tmpFile, fileName) }.getOrNull()
        if (publicFile != null && publicFile.exists() && publicFile.length() > 0L && publicFile.canRead()) {
            tmpFile.delete()
            return publicFile
        }
        val dst = File(dir(), fileName)
        if (dst.exists()) dst.delete()
        if (!tmpFile.renameTo(dst)) {
            runCatching {
                tmpFile.inputStream().use { input ->
                    dst.outputStream().use { output -> input.copyTo(output) }
                }
                tmpFile.delete()
            }
        }
        return if (dst.exists() && dst.length() > 0L) dst else null
    }

    // 同目录临时文件原子替换，失败时保留原文件。封面、歌词、注音不进入 MediaStore。
    private fun writePrivateAsset(fileName: String, write: (File) -> Unit): Boolean {
        val folder = assetDir()
        folder.mkdirs()
        val tmp = File.createTempFile("asset_", ".tmp", folder)
        return try {
            write(tmp)
            tmp.length() > 0L && tmp.renameTo(File(folder, fileName))
        } finally {
            tmp.delete()
        }
    }

    private fun writePrivateText(fileName: String, text: String) {
        runCatching { writePrivateAsset(fileName) { it.writeText(text) } }
    }

    private fun writeToPublicDownload(srcFile: File, fileName: String): File? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = ctx.contentResolver
            val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            // 尽力清理同名旧记录；部分 ROM 未授存储权限时可能拒绝 delete，忽略即可
            runCatching {
                resolver.delete(
                    collection,
                    "${MediaStore.Downloads.DISPLAY_NAME}=? AND ${MediaStore.Downloads.RELATIVE_PATH}=?",
                    arrayOf(fileName, PUBLIC_DOWNLOAD_REL_PATH),
                )
            }
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeTypeFor(fileName))
                put(MediaStore.Downloads.RELATIVE_PATH, PUBLIC_DOWNLOAD_REL_PATH)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values) ?: return null
            val copied = runCatching {
                resolver.openOutputStream(uri)?.use { out ->
                    srcFile.inputStream().use { input -> input.copyTo(out) }
                } != null
            }.getOrDefault(false)
            if (!copied) {
                runCatching { resolver.delete(uri, null, null) }
                return null
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            val finalized = runCatching { resolver.update(uri, values, null, null) > 0 }.getOrDefault(false)
            if (!finalized) {
                runCatching { resolver.delete(uri, null, null) }
                return null
            }
            val candidate = File(publicDownloadDir(), fileName)
            if (candidate.exists() && candidate.length() > 0L && candidate.canRead()) {
                return candidate
            }
            // 若系统改名或本 App 无法直读该路径，撤回条目并回落应用专属 Download 目录
            runCatching { resolver.delete(uri, null, null) }
            return null
        }

        val granted = ctx.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return null
        val pubDir = publicDownloadDir()
        if (!pubDir.exists() && !pubDir.mkdirs()) return null
        val dst = File(pubDir, fileName)
        if (dst.exists()) dst.delete()
        srcFile.inputStream().use { input ->
            dst.outputStream().use { output -> input.copyTo(output) }
        }
        return if (dst.exists() && dst.length() > 0L) dst else null
    }

     
    private fun deleteEverywhere(fileName: String) {
        readDirs().forEach { d -> runCatching { File(d, fileName).delete() } }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                ctx.contentResolver.delete(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    "${MediaStore.Downloads.DISPLAY_NAME}=? AND ${MediaStore.Downloads.RELATIVE_PATH}=?",
                    arrayOf(fileName, PUBLIC_DOWNLOAD_REL_PATH),
                )
            }
        }
    }

     
    private fun deleteAllAssets(id: Long) {
        AUDIO_EXTS.forEach { ext -> deleteEverywhere("ncm_${id}.$ext") }
        deleteEverywhere("ncm_${id}.lrc")
        deleteEverywhere("ncm_${id}.roma")
        deleteEverywhere("ncm_${id}.jpg")
    }

    private fun indexFile() = File(ctx.filesDir, "songs.json")

     
    suspend fun awaitReady() { indexReady.await() }

    

    private val mtimeCache = java.util.concurrent.ConcurrentHashMap<Long, Long>()

    fun downloadedAt(id: Long): Long {
        downloadedAt[id]?.let { return it }
        mtimeCache[id]?.let { return it }
        if (!index.containsKey(id)) return 0L
        val ts = audioFileFor(id)?.lastModified()?.takeIf { it > 0L } ?: 0L
        mtimeCache[id] = ts
        return ts
    }

     
    fun sourceOf(id: Long): DownloadSource? = sourceOf[id]

    private fun loadIndex() {
        runCatching {
            val j = JSONObject(indexFile().readText())
            val arr = j.optJSONArray("songs") ?: return
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                runCatching {
                    val s = Song(o.optLong("id"), o.optString("t"), o.optString("ar"), o.optLong("arid"),
                        o.optString("al"), o.optLong("alid"), o.optInt("dt"), o.optString("cv").ifEmpty { null })
                    index[s.id] = s
                    val ts = o.optLong("ts", 0L)
                    if (ts > 0L) downloadedAt[s.id] = ts
                    
                    val plName = o.optString("pln")
                    if (plName.isNotBlank()) sourceOf[s.id] = DownloadSource(o.optLong("plid", 0L), plName)
                }
            }
        }
        if (sourceOf.isNotEmpty()) sourceVersion++
    }

    private fun persist() {
        val snapshot = synchronized(persistLock) { index.values.toList() }
        val j = JSONObject()
        val arr = org.json.JSONArray()
        snapshot.forEach { s ->
            arr.put(JSONObject().put("id", s.id).put("t", s.title).put("ar", s.artist).put("arid", s.artistId)
                .put("al", s.album).put("alid", s.albumId).put("dt", s.durationMs).put("cv", s.coverUrl ?: "")
                .put("ts", downloadedAt[s.id] ?: 0L)
                // 来源歌单：非空才写，老版本读到多余字段也无影响
                .put("plid", sourceOf[s.id]?.id ?: 0L)
                .put("pln", sourceOf[s.id]?.name ?: ""))
        }
        j.put("songs", arr)
        synchronized(persistLock) {
            runCatching { indexFile().writeText(j.toString()) }
        }
    }

     
    private val AUDIO_EXTS = listOf("flac", "m4a", "mp3", "aac", "ogg")

     
    internal fun downloadIdForPath(path: String?): Long? {
        if (path == null) return null
        val file = File(path)
        val name = file.nameWithoutExtension
        if (!name.startsWith("ncm_") || file.extension !in AUDIO_EXTS) return null
        val id = name.removePrefix("ncm_").toLongOrNull() ?: return null
        return id.takeIf { file.parentFile in readDirs() }
    }

    

    fun audioFileFor(id: Long): File? {
        for (ext in AUDIO_EXTS) {
            findExistingFile("ncm_${id}.$ext")?.let { return it }
        }
        return null
    }

     
    private fun audioExtOf(url: String): String {
        val name = url.substringBefore('?').substringAfterLast('/').lowercase()
        val ext = name.substringAfterLast('.', "")
        return if (ext in AUDIO_EXTS) ext else "mp3"
    }

    fun fileFor(id: Long): File? {
        if (!index.containsKey(id)) return null
        return audioFileFor(id)
    }

    fun localFile(context: Context, id: Long): File? = fileFor(id)

     
    fun coverFile(id: Long): File? = findExistingFile("ncm_${id}.jpg")

    

    private fun fetchCover(id: Long, coverUrl: String): Boolean = runCatching {
        val url = if (coverUrl.contains('?')) coverUrl else "$coverUrl?param=500y500"
        http.newCall(Request.Builder().url(url).build()).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching false
            val input = resp.body?.byteStream() ?: return@runCatching false
            writePrivateAsset("ncm_${id}.jpg") { tmp ->
                tmp.outputStream().use { output -> input.copyTo(output) }
            }
        }
    }.getOrDefault(false)

    fun songOf(id: Long): Song? = index[id]

    

    private fun fracMs(s: String): Long = when {
        s.isEmpty() -> 0L
        s.length == 1 -> s.toLong() * 100
        s.length == 2 -> s.toLong() * 10
        else -> s.take(3).toLong()
    }

    

    private fun embeddedFile(id: Long) = audioFileFor(id)?.takeIf { it.extension in setOf("flac", "mp3") }

    fun localLyric(id: Long): Pair<List<LyricLine>, Map<Long, String>>? = runCatching {
        val tags = embeddedFile(id)?.let(LocalLyricStore::textTags).orEmpty()
        val raw = tags["LYRICS"]
            ?: findExistingFile("ncm_${id}.lrc")?.let { LocalLyricStore.decodeBytes(it.readBytes()) }.orEmpty()
        val (lines, trans) = LocalLyricStore.parse(raw, songOf(id)?.durationMs ?: 0)
        val timed = tags["YRC"]
        val result = if (timed == null) lines else mergeWords(lines, parseYrc(timed))
        if (result.isEmpty()) null else result to trans
    }.getOrNull()

    fun allDownloaded(): List<Song> = index.values.sortedByDescending { it.id }

     
    fun localRomaText(id: Long): String? {
        embeddedFile(id)?.let { AudioTags.read(it, "ROMANIZATION") }?.let { return it }
        val f = findExistingFile("ncm_${id}.roma") ?: return null
        return runCatching { f.readText() }.getOrNull()?.takeIf { it.isNotBlank() }
    }

     
    fun saveRoma(id: Long, text: String) {
        if (embeddedFile(id) != null) return
        writePrivateText("ncm_${id}.roma", text)
    }

     
    fun delete(id: Long) {
        if (index.remove(id) == null) return
        states.remove(id)
        downloadedAt.remove(id)
        mtimeCache.remove(id) // 文件已删，mtime 兜底缓存必须失效，否则重下后仍按旧值排序
        if (sourceOf.remove(id) != null) sourceVersion++
        DailyCachePrefs.removeAuto(id)
        dlScope.launch(Dispatchers.IO) {
            runCatching { deleteAllAssets(id) }
            persist()
        }
    }

     
    private fun mergeLrc(orig: String?, trans: String?): String? {
        if (orig.isNullOrBlank()) return null
        if (trans.isNullOrBlank()) return orig
        val tag = Regex("""\[(\d{1,2}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
        fun keyOf(line: String): Long? {
            val m = tag.find(line) ?: return null
            return m.groupValues[1].toLong() * 60000 + m.groupValues[2].toLong() * 1000 +
                fracMs(m.groupValues[3])
        }
        fun textOf(line: String) = tag.replace(line, "").trim()
        val tmap = HashMap<Long, String>()
        trans.lines().forEach { l ->
            val k = keyOf(l) ?: return@forEach
            val t = textOf(l)
            if (t.isNotEmpty()) tmap[k] = t
        }
        if (tmap.isEmpty()) return orig
        return buildString {
            orig.lines().forEach { l ->
                append(l).append('\n')
                val k = keyOf(l) ?: return@forEach
                tmap[k]?.let { append(tag.find(l)?.value.orEmpty()).append(it).append('\n') }
            }
        }
    }

    // ═══════════════════════════════════════════════════════════════════════════
    
    

    
    //
    // 现在的策略：
    //  1) 单曲：网络类失败自动重试 2 次（1.2s / 3s 退避，可被暂停打断）；
    
    //  2) 批量：每首之间留最小间隔；连续失败就翻倍放慢；连续 3 首失败直接熔断冷却 8s
    //     （队列原地保留、不判失败），冷却后回原速继续。
    //  3) 整批跑完若还剩一批网络类失败，自动补跑一轮（只一轮），不把烂摊子甩给用户。
    // ═══════════════════════════════════════════════════════════════════════════

     
    private const val RETRY_MAX = 3

     
    private const val BATCH_GAP_MS = 400L

     
    private const val BREAKER_TRIP = 3

     
    private const val BREAKER_COOLDOWN_MS = 8_000L

     
    var retryNotice by mutableStateOf<String?>(null)
        private set

     
    var cooldownNotice by mutableStateOf<String?>(null)
        private set

    

    private val PERMANENT_FAIL_MARKERS = listOf("VIP", "版权", "额度", "不支持下载", "登录态失效", "正在下载中", "空间不足")

    private fun isRetryableFailure(reason: String?): Boolean {
        if (reason == null) return false
        return PERMANENT_FAIL_MARKERS.none { reason.contains(it) }
    }

     
    private suspend fun sleepInterruptible(ms: Long): Boolean {
        var left = ms
        while (left > 0) {
            if (paused) return false
            val step = minOf(left, 250L)
            delay(step)
            left -= step
        }
        return !paused
    }

    

    private val dlMutex = kotlinx.coroutines.sync.Mutex()

     
    private class AttemptResult(val ok: Boolean, val reason: String?, val cancelled: Boolean = false)

    

    suspend fun download(
        song: Song,
        onDone: (Boolean) -> Unit = {},
        autoDate: String? = null,
         
        source: DownloadSource? = null,
    ): Pair<Boolean, String?> {
        if (states[song.id] == 2) { onDone(true); return true to null }
        if (states[song.id] == 1) { onDone(false); return false to "正在下载中" }
        states[song.id] = 1
        currentDownload = song
        synchronized(queueLock) {
            if (pendingQueue.removeAll { it.id == song.id }) pendingVersion++
            if (failed.remove(song.id) != null) failedVersion++
        }
        cancelRequests.remove(song.id) // 清过期标记：取消后重下不被上一轮误伤

        var lastReason: String? = null
        var cancelled = false
        var pausedOut = false
        var attempt = 0
        while (true) {
            attempt++
            currentBytes = 0L
            currentTotal = 0L
            if (attempt > 1) retryNotice = "重试 ${attempt - 1}/${RETRY_MAX - 1} · ${song.title}"
            val r = downloadOnce(song)
            if (r.ok) {
                retryNotice = null
                currentDownload = null
                index[song.id] = song
                downloadedAt[song.id] = System.currentTimeMillis()
                if (source != null) {
                    sourceOf[song.id] = source
                    sourceVersion++
                }
                if (autoDate != null) DailyCachePrefs.markAuto(song.id, autoDate)
                persist()
                states[song.id] = 2
                synchronized(queueLock) { if (failed.remove(song.id) != null) failedVersion++ }
                onDone(true)
                return true to null
            }
            if (r.cancelled) { cancelled = true; break }
            
            lastReason = r.reason?.let { ReasonCode.download(it) }
            if (attempt >= RETRY_MAX || !isRetryableFailure(r.reason)) break
            if (cancelRequests.contains(song.id)) { cancelled = true; break }
            // 退避 1.2s → 3s；暂停/取消都会打断等待
            if (!sleepInterruptible(if (attempt == 1) 1_200L else 3_000L)) {
                if (cancelRequests.contains(song.id)) cancelled = true else pausedOut = true
                break
            }
        }
        retryNotice = null
        currentDownload = null
        currentBytes = 0L
        currentTotal = 0L

        // 重试退避期间被暂停：这**不是**失败 —— 歌退回队列头部，resumeAll 时重新调度。
        // （旧实现会把暂停当成失败丢进「失败」列表，批量暂停一次就多出一堆假失败）
        if (pausedOut && !cancelled) {
            states[song.id] = 0
            synchronized(queueLock) {
                if (pendingQueue.none { it.id == song.id }) {
                    pendingQueue.add(0, song)
                    pendingVersion++
                }
            }
            onDone(false)
            return false to null
        }

        // 取消（下载管理页长按删除）：清掉可能已落盘的音频+附属文件，状态回 0。
        // 原因返回 null 与真实失败区分——enqueue 循环据此不把它计成失败。
        if (cancelled || cancelRequests.remove(song.id)) {
            states[song.id] = 0
            runCatching { deleteAllAssets(song.id) }
            onDone(false)
            return false to null
        }
        states[song.id] = 0
        val failureText = lastReason ?: ReasonCode.append("未知错误", ReasonCode.UNKNOWN)
        synchronized(queueLock) {
            failed[song.id] = FailedDownload(song, failureText)
            failedVersion++
        }
        onDone(false)
        return false to failureText
    }

    

    private suspend fun downloadOnce(song: Song): AttemptResult = withContext(Dispatchers.IO) {
        var aborted = false
        try {
            val r = MusicGateway.downloadUrl(song.id, QualityPrefs.level)
            val rawUrl = r.url
            if (rawUrl == null) {
                AttemptResult(false, r.reason ?: "取直链失败")
            } else if (!rawUrl.startsWith("http://") && !rawUrl.startsWith("https://")) {

                AttemptResult(false, "直链格式异常")
            } else {
                
                
                
                val url = playbackUrl(rawUrl, false)
                val req = Request.Builder().url(url).build()
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        AttemptResult(false, "下载源 HTTP ${resp.code}")
                    } else {
                        val body = resp.body
                        if (body == null) {
                            AttemptResult(false, "空响应")
                        } else {
                            val tmp = File(dir(), "ncm_${song.id}.tmp")
                            currentTotal = body.contentLength().coerceAtLeast(0L)
                            // 64KB 块计数循环（替代 copyTo）：逐块累计速度字节 + 检查取消标记
                            val buf = ByteArray(64 * 1024)
                            body.byteStream().use { input ->
                                tmp.outputStream().use { output ->
                                    while (true) {
                                        if (song.id in cancelRequests) { aborted = true; break }
                                        val n = input.read(buf)
                                        if (n < 0) break
                                        output.write(buf, 0, n)
                                        currentBytes += n
                                        bytesReadTotal += n
                                    }
                                }
                            }
                            if (aborted) {
                                tmp.delete() // 半截文件不落盘
                                AttemptResult(false, null, cancelled = true)
                            } else {
                                

                                val magic = ByteArray(4)
                                tmp.inputStream().use { it.read(magic) }
                                val ext = when {
                                    magic.decodeToString() == "fLaC" -> "flac"
                                    magic.decodeToString().startsWith("ID3") -> "mp3"
                                    else -> audioExtOf(url)
                                }
                                val bundle = runCatching { MusicGateway.lyricV1(song) }.getOrNull()
                                val lyrics = mergeLrc(timedLrc(bundle?.yrc) ?: bundle?.lrc, bundle?.trans)
                                val coverUrl = song.coverUrl?.takeIf { it.isNotBlank() && !it.startsWith("local://") }
                                val embed = ext == "flac" || ext == "mp3"
                                var savedCover = false
                                if (embed) {
                                    val cover = coverUrl?.let { link ->
                                        runCatching {
                                            val src = if ('?' in link) link else "$link?param=500y500"
                                            http.newCall(Request.Builder().url(src).build()).execute().use { response ->
                                                val image = response.body ?: return@use null
                                                if (!response.isSuccessful || image.contentLength() > 4194304) return@use null
                                                val source = image.source()
                                                if (source.request(4194305)) return@use null
                                                source.readByteArray().takeIf { it.size > 12 }
                                            }
                                        }.getOrNull()
                                    }
                                    if (coverUrl != null && cover == null) {
                                        tmp.delete()
                                        return@withContext AttemptResult(false, "封面获取失败，请重试")
                                    }
                                    savedCover = cover != null
                                    if (runCatching { AudioTags.write(tmp, song, lyrics, bundle?.roma, bundle?.yrc, cover) }.isFailure) {
                                        tmp.delete()
                                        return@withContext AttemptResult(false, "音频标签写入或校验失败")
                                    }
                                }
                                if (song.id in cancelRequests) {
                                    tmp.delete()
                                    return@withContext AttemptResult(false, null, cancelled = true)
                                }
                                val dst = commitToDownloadDir(tmp, "ncm_${song.id}.$ext")
                                val okFile = dst != null && dst.exists() && dst.length() > 0
                                if (okFile) {
                                    AUDIO_EXTS.filter { it != ext }.forEach { deleteEverywhere("ncm_${song.id}.$it") }
                                    if (embed) {
                                        // Only remove obsolete private copies when the replacement was verified.
                                        if (savedCover) File(assetDir(), "ncm_${song.id}.jpg").delete()
                                        if (!lyrics.isNullOrBlank()) File(assetDir(), "ncm_${song.id}.lrc").delete()
                                        if (!bundle?.roma.isNullOrBlank()) File(assetDir(), "ncm_${song.id}.roma").delete()
                                    } else {
                                        lyrics?.let { writePrivateText("ncm_${song.id}.lrc", it) }
                                        bundle?.roma?.let { writePrivateText("ncm_${song.id}.roma", it) }
                                        coverUrl?.let { fetchCover(song.id, it) }
                                    }
                                }
                                if (okFile) AttemptResult(true, null)
                                else AttemptResult(false, "落盘失败")
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            AttemptResult(false, "异常:${(e.message ?: e.javaClass.simpleName).take(80)}")
        }
    }

    

    fun enqueue(
        songs: List<Song>,
        autoRetryRound: Int = 0,
        

        autoDate: String? = null,
        

        source: DownloadSource? = null,
        onDone: (okCount: Int, failCount: Int, failReasons: String) -> Unit = { _, _, _ -> },
    ) {
        if (songs.isEmpty()) return
        if (autoDate == null) songs.forEach { DailyCachePrefs.markManual(it.id) }
        dlScope.launch {

            dlMutex.withLock {
            // 锁内「去重→过滤→入队」一体完成：多批次并发触发时同一首歌绝不会
            // 重复进入 pendingQueue（重复 key 会让下载管理页崩溃）
            fun admit(list: List<Song>): List<Song> = synchronized(queueLock) {
                list.distinctBy { it.id }.filter {
                    states[it.id] != 2 && states[it.id] != 1 && pendingQueue.none { p -> p.id == it.id }
                }.also {
                    if (it.isNotEmpty()) {
                        pendingQueue.addAll(it)
                        pendingVersion++
                    }
                }
            }

            var batch = admit(songs)
            if (batch.isEmpty()) return@launch
            var round = autoRetryRound
            var okN = 0
            val touched = LinkedHashSet<Long>()   // 本次批次碰过的歌（最终失败数只算这些）
            var streak = 0                        // 连续失败数（熔断判据）
            var gap = BATCH_GAP_MS                // 当前批间间隔（失败后退避放大）

            while (true) {
                for ((i, s) in batch.withIndex()) {
                    // 暂停：剩余歌曲留在队列，resumeAll 重新调度
                    if (paused) return@launch
                    // 他处抢先开始/完成的歌直接跳过：更多页单曲直下不经队列，批次循环
                    // 撞上时会误记「正在下载中」失败条目
                    if (states[s.id] == 2) continue
                    if (states[s.id] == 1 && currentDownload?.id != s.id) continue
                    // 已被长按删除移出队列的歌：跳过不再开下（下载管理页 removeTasks）
                    if (!synchronized(queueLock) { pendingQueue.any { p -> p.id == s.id } }) continue
                    touched.add(s.id)
                    val (ok, reason) = download(s, autoDate = autoDate, source = source)
                    when {
                        ok -> {
                            okN++
                            streak = 0
                            gap = BATCH_GAP_MS
                        }
                        reason == null -> Unit // 取消（长按删除）/暂停退回队列，都不是失败
                        else -> {
                            streak++
                            gap = (gap * 2).coerceAtMost(3_000L)
                        }
                    }

                    if (streak >= BREAKER_TRIP && i < batch.lastIndex) {
                        cooldownNotice = "网络受限，${BREAKER_COOLDOWN_MS / 1000} 秒后继续"
                        val woke = sleepInterruptible(BREAKER_COOLDOWN_MS)
                        cooldownNotice = null
                        streak = 0
                        gap = BATCH_GAP_MS
                        if (!woke) return@launch
                    }
                    if (i < batch.lastIndex && !sleepInterruptible(gap)) return@launch
                }

                
                //   条件：本批还剩 ≥3 首「可重试」失败、失败占比 ≥30%、用户没暂停。
                if (round >= 1 || paused) break
                val networkFails = synchronized(queueLock) {
                    failed.values.filter { it.song.id in touched && isRetryableFailure(it.reason) }
                }
                if (networkFails.size < 3) break
                val total = okN + networkFails.size
                if (total <= 0 || networkFails.size * 10 < total * 3) break
                retryNotice = "自动补跑 ${networkFails.size} 首"
                val woke = sleepInterruptible(6_000L)
                retryNotice = null
                if (!woke) return@launch
                // 期间可能被用户删掉部分失败条目 → 补跑前再确认一次
                val still = synchronized(queueLock) { failed.keys.toSet() }
                val again = admit(networkFails.map { it.song }.filter { it.id in still })
                if (again.isEmpty()) break
                round++
                batch = again
                streak = 0
                gap = BATCH_GAP_MS
            }

            // 最终结果按**失败表现存条目**统计：补跑成功的歌不再算失败
            val byReason = synchronized(queueLock) {
                failed.values.filter { it.song.id in touched }
                    .groupingBy { it.reason }.eachCount()
            }
            val failN = byReason.values.sum()
            val summary = byReason.entries.sortedByDescending { it.value }
                .joinToString("；") { (r, n) -> if (n > 1) "$r×$n" else r }
            onDone(okN, failN, summary)
            }
        }
    }
}
