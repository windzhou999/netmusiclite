package com.netmusiclite.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

 
object LocalMusic {

    suspend fun scan(ctx: Context): List<Song> = withContext(Dispatchers.IO) {
        DownloadStore.awaitReady()
        val downloaded = DownloadStore.allDownloaded()
        val ownedUris = mutableSetOf<String>()
        val device = queryMediaStore(ctx, downloaded, ownedUris)
        val imported = ImportStore.list(ctx).filterNot { it.coverUrl in ownedUris }
        // 同一文件始终保留下载 ID，封面和歌词均以它为键。其他文件不按歌名误合并。
        val importedUris = imported.mapNotNullTo(hashSetOf()) { it.coverUrl }
        imported + downloaded + device.filterNot { it.coverUrl in importedUris }
    }

     
    suspend fun scanDevice(ctx: Context): List<Song> = withContext(Dispatchers.IO) {
        DownloadStore.awaitReady()
        queryMediaStore(ctx, DownloadStore.allDownloaded())
    }

    @Suppress("DEPRECATION") // DATA 只用于比较路径，播放仍使用 content URI
    private fun queryMediaStore(
        ctx: Context, downloaded: List<Song>, ownedUris: MutableSet<String>? = null
    ): List<Song> {
        val ids = downloaded.mapTo(hashSetOf()) { it.id }
        val out = mutableListOf<Song>()
        val collection: Uri = if (android.os.Build.VERSION.SDK_INT >= 29)
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        runCatching {
            val proj = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.DATA,
            )
            ctx.contentResolver.query(collection, proj,
                "${MediaStore.Audio.Media.IS_MUSIC} != 0", null,
                "${MediaStore.Audio.Media.DATE_ADDED} DESC")?.use { c ->
                val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val iT = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val iAr = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val iAl = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val iD = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val iPath = c.getColumnIndex(MediaStore.Audio.Media.DATA)
                while (c.moveToNext()) {
                    val dur = c.getLong(iD)
                    if (dur < 30_000) continue
                    val uri = ContentUris.withAppendedId(collection, c.getLong(iId))
                    if (iPath >= 0 && DownloadStore.downloadIdForPath(c.getString(iPath)) in ids) {
                        ownedUris?.add("local://$uri")
                        continue
                    }
                    out.add(Song(
                        id = -c.getLong(iId), // 负 id 区分本地
                        title = c.getString(iT) ?: "未知",
                        artist = c.getString(iAr) ?: "未知艺人",
                        artistId = 0,
                        album = c.getString(iAl) ?: "",
                        albumId = 0,
                        durationMs = dur.toInt(),
                        coverUrl = "local://$uri",
                    ))
                }
            }
        }
        return out
    }

     
    fun localUri(song: Song): Uri? =
        song.coverUrl?.takeIf { it.startsWith("local://") }?.removePrefix("local://")?.let(Uri::parse)
}
