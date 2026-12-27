package com.netmusiclite.data

import android.content.Context

object SongAliasStore {
    private const val FILE = "song_alias_index"
    private const val SEP_FIELD = '\u0001' // 歌名+艺人 与 别名串 之间
    private const val SEP_ALIAS = '\u0002' // 别名之间

     
    const val BATCH = 8
    private const val DELAY_MS = 260L

    private fun key(title: String, artist: String) =
        title.trim() + SEP_FIELD + artist.trim()

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

     
    fun cached(ctx: Context, title: String, artist: String): List<String>? {
        val raw = prefs(ctx).getString(key(title, artist), null) ?: return null
        return raw.takeIf { it.isNotEmpty() }?.split(SEP_ALIAS) ?: emptyList()
    }

    private fun save(ctx: Context, title: String, artist: String, aliases: List<String>) {
        prefs(ctx).edit()
            .putString(key(title, artist), aliases.joinToString(SEP_ALIAS.toString()))
            .apply()
    }

     
    fun cachedCount(ctx: Context, songs: List<Song>): Int {
        val all = readAll(ctx)
        return songs.count { all[key(it.title, it.artist)] != null }
    }

    

    fun inject(ctx: Context, songs: List<Song>): List<Song> {
        val all = readAll(ctx)
        if (all.isEmpty()) return songs
        var changed = false
        val out = songs.map { s ->
            if (s.aliases.isNotEmpty()) return@map s
            val raw = all[key(s.title, s.artist)] as? String
            if (raw.isNullOrEmpty()) {
                s
            } else {
                changed = true
                s.copy(aliases = raw.split(SEP_ALIAS))
            }
        }
        return if (changed) out else songs
    }

    private fun readAll(ctx: Context): Map<String, *> =
        runCatching { prefs(ctx).all }.getOrNull() ?: emptyMap<String, Any>()

    

    suspend fun resolveMissing(ctx: Context, songs: List<Song>, batch: Int = BATCH): Map<String, List<String>> {
        val all = readAll(ctx)
        val pending = songs
            .filter { it.aliases.isEmpty() && all[key(it.title, it.artist)] == null }
            .filter { it.title.any { ch -> !isCjk(ch) } }
            .take(batch)
        if (pending.isEmpty()) return emptyMap()

        val added = LinkedHashMap<String, List<String>>()
        for (song in pending) {
            val aliases = runCatching { lookup(ctx, song.title, song.artist) }.getOrDefault(emptyList())
            save(ctx, song.title, song.artist, aliases)
            if (aliases.isNotEmpty()) added[key(song.title, song.artist)] = aliases
            kotlinx.coroutines.delay(DELAY_MS)
        }
        return added
    }

    

    private suspend fun lookup(ctx: Context, title: String, artist: String): List<String> {
        val art = artist.substringBefore('/').substringBefore('&').trim()
        val queries = buildList {
            if (art.isNotEmpty() && art != "未知艺人") add("$title $art")
            add(title)
        }
        val localNorm = SongQuery.normalize(title)
        for (q in queries) {
            val hit = MusicGateway.aliasCandidates(q, limit = 5).firstOrNull { (name, _) ->
                val n = SongQuery.normalize(name)
                n.isNotEmpty() && localNorm.isNotEmpty() &&
                    (n.contains(localNorm) || localNorm.contains(n))
            }
            if (hit != null && hit.second.isNotEmpty()) return hit.second
        }
        return emptyList()
    }

     
    private fun isCjk(ch: Char): Boolean =
        ch.code in 0x4E00..0x9FFF || ch.code in 0x3400..0x4DBF
}
