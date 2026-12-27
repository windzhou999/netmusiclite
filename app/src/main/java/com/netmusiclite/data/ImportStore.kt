package com.netmusiclite.data

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

object ImportStore {

    private const val SP_NAME = "local_imports"
    private const val KEY_LIST = "list"
    private const val KEY_NEXT = "next_num"

     
    private const val BASE_NUM = 1_000_000_000L

    data class Entry(
        val id: Long,
        val uri: String,
        val title: String,
        val artist: String,
        val album: String,
        val durationMs: Int,
    )

    @Volatile
    private var loaded = false

    private val entries = ConcurrentHashMap<Long, Entry>()

     
    private var nextNum = BASE_NUM

    private fun sp(ctx: Context) = ctx.getSharedPreferences(SP_NAME, Context.MODE_PRIVATE)

     
    private fun ensure(ctx: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val p = sp(ctx)
            nextNum = p.getLong(KEY_NEXT, BASE_NUM)
            p.getString(KEY_LIST, null)?.let { raw ->
                runCatching {
                    val arr = JSONObject(raw).getJSONArray("list")
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val e = Entry(
                            id = o.getLong("id"),
                            uri = o.getString("uri"),
                            title = o.getString("title"),
                            artist = o.optString("artist").ifBlank { "未知艺人" },
                            album = o.optString("album"),
                            durationMs = o.optInt("dur"),
                        )
                        entries[e.id] = e
                    }
                }
            }
            loaded = true
        }
    }

    private fun persist(ctx: Context) {
        val arr = JSONArray()
        entries.values.sortedBy { it.id }.forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("uri", e.uri)
                put("title", e.title)
                put("artist", e.artist)
                put("album", e.album)
                put("dur", e.durationMs)
            })
        }
        
        //   apply() 是**异步**写盘，导入之后若进程立刻被杀、或紧接着走更新安装，
        //   这一次导入就可能压根没落到磁盘 —— 表现正是「更新后之前导入的全没了」。
        //   导入是低频动作，同步写这点开销完全值得。
        sp(ctx).edit()
            .putString(KEY_LIST, JSONObject().apply { put("list", arr) }.toString())
            .putLong(KEY_NEXT, nextNum)
            .commit()
    }

    private data class Meta(val title: String?, val artist: String?, val album: String?, val durationMs: Int)

     
    private fun readMeta(ctx: Context, uri: Uri): Meta = runCatching {
        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(ctx, uri)
            Meta(
                title = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() },
                artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() },
                album = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.takeIf { it.isNotBlank() },
                durationMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toIntOrNull() ?: 0,
            )
        } finally {
            runCatching { mmr.release() }
        }
    }.getOrDefault(Meta(null, null, null, 0))

     
    private fun fallbackTitle(uri: Uri): String {
        val seg = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')
        val decoded = seg?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrNull() }
        return decoded?.takeIf { it.isNotBlank() } ?: "未知歌曲"
    }

     
    suspend fun add(ctx: Context, uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        ensure(ctx)
        val known = entries.values.map { it.uri }.toHashSet()
        var added = 0
        uris.forEach { uri ->
            val s = uri.toString()
            if (!known.add(s)) return@forEach
            // 持久化读权限：重启后 uri 仍可读（个别 provider 不支持时导入继续，仅当次有效）
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val meta = readMeta(ctx, uri)
            val e = Entry(
                id = -(nextNum++),
                uri = s,
                title = meta.title ?: fallbackTitle(uri),
                artist = meta.artist ?: "未知艺人",
                album = meta.album ?: "",
                durationMs = meta.durationMs,
            )
            entries[e.id] = e
            added++
        }
        if (added > 0) persist(ctx)
        added
    }

     
    fun remove(ctx: Context, ids: Collection<Long>) {
        ensure(ctx)
        var changed = false
        ids.forEach { id ->
            entries.remove(id)?.let { e ->
                changed = true
                runCatching {
                    ctx.contentResolver.releasePersistableUriPermission(
                        Uri.parse(e.uri), Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
            }
        }
        if (changed) persist(ctx)
    }

     
    fun isImported(ctx: Context, id: Long): Boolean {
        ensure(ctx)
        return entries.containsKey(id)
    }

     
    fun uris(ctx: Context): Set<String> {
        ensure(ctx)
        return entries.values.map { it.uri }.toSet()
    }

     
    fun list(ctx: Context): List<Song> {
        ensure(ctx)
        healIfNeeded(ctx)
        return entries.values.sortedBy { it.id }.map(::toSong)
    }

    /* ==================== uri 失效自愈（2026-10-04） ==================== */

     
    @Volatile
    private var healed = false

    

    private fun healIfNeeded(ctx: Context) {
        if (healed) return
        if (!hasAudioPermission(ctx)) return
        healed = true
        val bad = entries.values.filter { !readable(ctx, Uri.parse(it.uri)) }
        if (bad.isEmpty()) return
        val index = queryMediaIndex(ctx)
        if (index.isEmpty()) return
        var changed = false
        bad.forEach { e ->
            val newUri = index["${e.title}|${e.artist}"] ?: return@forEach
            entries[e.id] = e.copy(uri = newUri)
            changed = true
        }
        if (changed) persist(ctx)
    }

     
    private fun readable(ctx: Context, uri: Uri): Boolean = runCatching {
        ctx.contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
    }.getOrDefault(false)

     
    private fun hasAudioPermission(ctx: Context): Boolean {
        val perm = if (android.os.Build.VERSION.SDK_INT >= 33) {
            android.Manifest.permission.READ_MEDIA_AUDIO
        } else {
            android.Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ctx.checkSelfPermission(perm) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

     
    private fun queryMediaIndex(ctx: Context): Map<String, String> = runCatching {
        val collection: Uri = if (android.os.Build.VERSION.SDK_INT >= 29) {
            android.provider.MediaStore.Audio.Media.getContentUri(
                android.provider.MediaStore.VOLUME_EXTERNAL,
            )
        } else {
            android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val proj = arrayOf(
            android.provider.MediaStore.Audio.Media._ID,
            android.provider.MediaStore.Audio.Media.TITLE,
            android.provider.MediaStore.Audio.Media.ARTIST,
        )
        val out = HashMap<String, String>()
        ctx.contentResolver.query(collection, proj, null, null, null)?.use { c ->
            val iId = c.getColumnIndexOrThrow(android.provider.MediaStore.Audio.Media._ID)
            val iTitle = c.getColumnIndexOrThrow(android.provider.MediaStore.Audio.Media.TITLE)
            val iArtist = c.getColumnIndexOrThrow(android.provider.MediaStore.Audio.Media.ARTIST)
            while (c.moveToNext()) {
                val t = c.getString(iTitle) ?: continue
                val a = c.getString(iArtist) ?: "未知艺人"
                val uri = android.content.ContentUris.withAppendedId(collection, c.getLong(iId))
                out.putIfAbsent("$t|$a", uri.toString())
            }
        }
        out
    }.getOrDefault(emptyMap())

    private fun toSong(e: Entry): Song = Song(
        id = e.id,
        title = e.title,
        artist = e.artist,
        artistId = 0,
        album = e.album,
        albumId = 0,
        durationMs = e.durationMs,
        coverUrl = "local://${e.uri}",
    )
}
