package com.netmusiclite.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object OfflineCache {
    private lateinit var ctx: Context

    fun init(c: Context) {
        ctx = c.applicationContext
        
        // 避免第一轮读取把上一账号的私密列表当成当前账号。新文件全部带 _uid。
        runCatching {
            ctx.filesDir.listFiles()?.forEach { f ->
                val name = f.name
                val legacyExact = name in setOf(
                    "liked_cache.json", "liked_cache.tmp",
                    "playlists_cache.json", "playlists_cache.tmp",
                    "albums_cache.json", "albums_cache.tmp",
                    "liked_ids_cache.json", "liked_ids_cache.tmp",
                )
                val legacyDetail = Regex("^(?:pl|al)_detail_\\d+\\.(?:json|tmp)$").matches(name)
                if (legacyExact || legacyDetail) f.delete()
            }
        }
    }

     
    private fun key(uid: Long) = if (uid > 0L) uid.toString() else "0"

    private fun likedFile(uid: Long) = File(ctx.filesDir, "liked_cache_${key(uid)}.json")

    private fun songJson(s: Song) = JSONObject()
        .put("id", s.id).put("t", s.title).put("ar", s.artist).put("arid", s.artistId)
        .put("al", s.album).put("alid", s.albumId).put("dt", s.durationMs)
        .put("cv", s.coverUrl ?: "")

    private fun songFrom(o: JSONObject) = Song(
        o.optLong("id"), o.optString("t"), o.optString("ar"), o.optLong("arid"),
        o.optString("al"), o.optLong("alid"), o.optInt("dt"),
        o.optString("cv").ifEmpty { null },
    )

    fun saveLiked(uid: Long, songs: List<Song>) {
        runCatching {
            val arr = JSONArray()
            songs.forEach { arr.put(songJson(it)) }
            val tmp = File(ctx.filesDir, "liked_cache_${key(uid)}.tmp")
            tmp.writeText(JSONObject().put("songs", arr).toString())
            tmp.renameTo(likedFile(uid))
        }
    }

     
    fun loadLiked(uid: Long): List<Song>? {
        val f = likedFile(uid)
        if (!f.exists()) return null
        return runCatching {
            val arr = JSONObject(f.readText()).optJSONArray("songs") ?: return null
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { runCatching { songFrom(it) }.getOrNull() }
            }
        }.getOrNull()
    }

    
    // 只缓存列表元数据（歌单名/封面地址/曲目数），不含音频文件；
    // 仅在网络成功时覆写，断网读到缓存快照。

    private fun playlistsFile(uid: Long) = File(ctx.filesDir, "playlists_cache_${key(uid)}.json")

    private fun plJson(p: PlaylistItem) = JSONObject()
        .put("id", p.id).put("n", p.name).put("cv", p.coverUrl ?: "")
        .put("tc", p.trackCount).put("pc", p.playCount)
        .put("mine", p.isMine).put("sp", p.specialType).put("sub", p.subscribed)

    private fun plFrom(o: JSONObject) = PlaylistItem(
        o.optLong("id"), o.optString("n"), o.optString("cv").ifEmpty { null },
        o.optInt("tc"), o.optLong("pc"), o.optBoolean("mine"), o.optInt("sp"),
        o.optBoolean("sub"),
    )

    fun savePlaylists(uid: Long, list: List<PlaylistItem>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { arr.put(plJson(it)) }
            val tmp = File(ctx.filesDir, "playlists_cache_${key(uid)}.tmp")
            tmp.writeText(JSONObject().put("items", arr).toString())
            tmp.renameTo(playlistsFile(uid))
        }
    }

     
    fun loadPlaylists(uid: Long): List<PlaylistItem>? {
        val f = playlistsFile(uid)
        if (!f.exists()) return null
        return runCatching {
            val arr = JSONObject(f.readText()).optJSONArray("items") ?: return null
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { runCatching { plFrom(it) }.getOrNull() }
            }
        }.getOrNull()
    }

    // ---------- 歌单详情（每歌单一文件：点击过的歌单才落盘，天然满足「浏览过的才缓存」）----------

    private fun plDetailFile(uid: Long, id: Long) = File(ctx.filesDir, "pl_detail_${key(uid)}_$id.json")

    fun savePlaylistDetail(uid: Long, id: Long, pl: PlaylistItem, songs: List<Song>) {
        runCatching {
            val tmp = File(ctx.filesDir, "pl_detail_${key(uid)}_$id.tmp")
            tmp.writeText(
                JSONObject()
                    .put("pl", plJson(pl))
                    .put("songs", JSONArray().also { a -> songs.forEach { a.put(songJson(it)) } })
                    .toString()
            )
            tmp.renameTo(plDetailFile(uid, id))
            trimDetails("pl_detail_${key(uid)}_", PL_DETAIL_MAX)
        }
    }

     
    fun loadPlaylistDetail(uid: Long, id: Long): Pair<PlaylistItem, List<Song>>? {
        val f = plDetailFile(uid, id)
        if (!f.exists()) return null
        return runCatching {
            val o = JSONObject(f.readText())
            val pl = o.optJSONObject("pl")?.let { runCatching { plFrom(it) }.getOrNull() }
                ?: return null
            val songs = o.optJSONArray("songs")?.let { arr ->
                (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let { runCatching { songFrom(it) }.getOrNull() }
                }
            } ?: emptyList()
            pl to songs
        }.getOrNull()
    }

     
    private const val PL_DETAIL_MAX = 30
    private const val AL_DETAIL_MAX = 30

    private fun trimDetails(prefix: String, max: Int) {
        runCatching {
            val files = ctx.filesDir.listFiles { f -> f.name.startsWith(prefix) && f.name.endsWith(".json") }
                ?.sortedBy { it.lastModified() } ?: return
            if (files.size > max) {
                files.take(files.size - max).forEach { it.delete() }
            }
        }
    }

    
    // 只缓存列表元数据（专辑名/封面地址/歌手/曲目数），不含音频文件；
    // 仅在网络成功时覆写，断网读到缓存快照。

    private fun albumsFile(uid: Long) = File(ctx.filesDir, "albums_cache_${key(uid)}.json")

    private fun albumJson(a: AlbumItem) = JSONObject()
        .put("id", a.id).put("n", a.name).put("cv", a.coverUrl ?: "")
        .put("ar", a.artist).put("pt", a.publishTime).put("sc", a.songCount)

    private fun albumFrom(o: JSONObject) = AlbumItem(
        o.optLong("id"), o.optString("n"), o.optString("cv").ifEmpty { null },
        o.optString("ar"), o.optLong("pt"), o.optInt("sc"),
    )

    fun saveAlbums(uid: Long, list: List<AlbumItem>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { arr.put(albumJson(it)) }
            val tmp = File(ctx.filesDir, "albums_cache_${key(uid)}.tmp")
            tmp.writeText(JSONObject().put("items", arr).toString())
            tmp.renameTo(albumsFile(uid))
        }
    }

     
    fun loadAlbums(uid: Long): List<AlbumItem>? {
        val f = albumsFile(uid)
        if (!f.exists()) return null
        return runCatching {
            val arr = JSONObject(f.readText()).optJSONArray("items") ?: return null
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { runCatching { albumFrom(it) }.getOrNull() }
            }
        }.getOrNull()
    }

    // ---------- 专辑详情（每专辑一个文件：点开过的专辑才落盘，同歌单详情口径）----------

    private fun albumDetailFile(uid: Long, id: Long) = File(ctx.filesDir, "al_detail_${key(uid)}_$id.json")

    fun saveAlbumDetail(uid: Long, id: Long, detail: MusicGateway.AlbumDetail) {
        runCatching {
            val tmp = File(ctx.filesDir, "al_detail_${key(uid)}_$id.tmp")
            tmp.writeText(
                JSONObject()
                    .put("n", detail.name)
                    .put("cv", detail.coverUrl ?: "")
                    .put("sub", detail.subscribed)
                    .put("songs", JSONArray().also { a -> detail.songs.forEach { a.put(songJson(it)) } })
                    .toString()
            )
            tmp.renameTo(albumDetailFile(uid, id))
            trimDetails("al_detail_${key(uid)}_", AL_DETAIL_MAX)
        }
    }

     
    fun loadAlbumDetail(uid: Long, id: Long): MusicGateway.AlbumDetail? {
        val f = albumDetailFile(uid, id)
        if (!f.exists()) return null
        return runCatching {
            val o = JSONObject(f.readText())
            val songs = o.optJSONArray("songs")?.let { arr ->
                (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.let { runCatching { songFrom(it) }.getOrNull() }
                }
            } ?: emptyList()
            MusicGateway.AlbumDetail(
                o.optString("n"), o.optString("cv").ifEmpty { null }, songs, o.optBoolean("sub"),
            )
        }.getOrNull()
    }

    // ---------- 红心 id 集合（独立落盘：断网启动时歌单里所有歌的红心标识都来自它）----------

    private fun likedIdsFile(uid: Long) = File(ctx.filesDir, "liked_ids_cache_${key(uid)}.json")

    fun saveLikedIds(uid: Long, ids: Set<Long>) {
        runCatching {
            val tmp = File(ctx.filesDir, "liked_ids_cache_${key(uid)}.tmp")
            tmp.writeText(JSONArray().also { a -> ids.forEach { a.put(it) } }.toString())
            tmp.renameTo(likedIdsFile(uid))
        }
    }

     
    fun loadLikedIds(uid: Long): Set<Long>? {
        val f = likedIdsFile(uid)
        if (!f.exists()) return null
        return runCatching {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).mapNotNull { arr.optLong(it) }.toSet()
        }.getOrNull()
    }

    // 只在现有同步时对照最近七天的红心。其他设备取消也会表现为缺失。
    internal fun recordLike(uid: Long, id: Long, liked: Boolean) {
        val editor = ctx.getSharedPreferences("recent_likes_$uid", 0).edit()
        if (liked) editor.putLong(id.toString(), System.currentTimeMillis()) else editor.remove(id.toString())
        editor.apply()
    }

    internal fun checkRecentLikes(uid: Long, ids: Set<Long>, skip: Set<Long>) {
        val prefs = ctx.getSharedPreferences("recent_likes_$uid", 0)
        val editor = prefs.edit()
        val now = System.currentTimeMillis()
        for ((key, value) in prefs.all) {
            val id = key.toLongOrNull() ?: continue
            if (id in skip || value !is Long) continue
            val age = now - value
            if (age > 7 * 86_400_000L) editor.remove(key)
            else if (id !in ids) {
                android.util.Log.w("LTDiag", "like missing id=$id ageSec=${age / 1000}")
                editor.remove(key)
            }
        }
        editor.apply()
    }
}
