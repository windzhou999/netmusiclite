package com.netmusiclite.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

object LocalLyricMatch {

     
    data class Hit(
        val onlineId: Long,
        val title: String,
        val artist: String,
        val bundle: MusicGateway.LyricBundle,
    )

    private val NONE = Any()
    private val memo = ConcurrentHashMap<String, Any>()

     
    private const val THRESHOLD = 70

    suspend fun find(song: Song): Hit? = withContext(Dispatchers.IO) {
        val key = "${song.title}\u0000${song.artist}"
        memo[key]?.let { return@withContext if (it === NONE) null else it as Hit }
        val hit = runCatching { findInner(song) }.getOrNull()
        memo[key] = hit ?: NONE
        hit
    }

    private suspend fun findInner(song: Song): Hit? {
        val kw = listOf(song.title, song.artist)
            .filter { it.isNotBlank() && it != "未知艺人" && it != "未知歌曲" }
            .joinToString(" ")
        if (kw.isBlank()) return null
        val cands = MusicGateway.searchSongs(kw, limit = 10)
        if (cands.isEmpty()) return null
        val best = cands.map { it to score(song, it) }.filter { it.second >= THRESHOLD }
            .maxByOrNull { it.second }?.first ?: return null
        val bundle = MusicGateway.lyricV1(best.id)
        if (bundle.lrc.isNullOrBlank()) return null
        return Hit(best.id, best.title, best.artist, bundle)
    }

     
    private fun score(local: Song, cand: Song): Int {
        val lt = norm(local.title)
        val ct = norm(cand.title)
        if (lt.isEmpty() || ct.isEmpty()) return 0
        var s = when {
            lt == ct -> 100
            ct.contains(lt) || lt.contains(ct) -> {
                val ratio = minOf(lt.length, ct.length).toDouble() / maxOf(lt.length, ct.length)
                // 长度差太多（如「夜曲」命中「夜曲( Live )」之外的杂项）不给满分
                if (ratio >= 0.6) 70 else 0
            }
            else -> 0
        }
        if (s == 0) return 0
        val la = norm(local.artist)
        val ca = norm(cand.artist)
        if (la.isNotEmpty() && ca.isNotEmpty()) {
            if (la == ca) s += 25
            else if (ca.contains(la) || la.contains(ca)) s += 15
        }
        return s
    }

    

    private fun norm(raw: String): String {
        var s = raw
        s = s.replace(Regex("""[（(\[【][^)）\]】]*[)）\]】]"""), "")
        val sb = StringBuilder(s.length)
        for (ch in s) {
            val c = when {
                ch.code == 0x3000 -> ' '
                ch.code in 0xFF01..0xFF5E -> (ch.code - 0xFEE0).toChar()
                else -> ch
            }
            if (c.isLetterOrDigit()) sb.append(c.lowercaseChar())
        }
        return sb.toString()
    }
}
