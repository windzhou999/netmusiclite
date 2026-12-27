package com.netmusiclite.data

object SongQuery {

    

    fun normalize(raw: String): String {
        if (raw.isEmpty()) return ""
        val out = StringBuilder(raw.length)
        for (ch in raw) {
            val c = when {
                ch.code in 0xFF01..0xFF5E -> (ch.code - 0xFEE0).toChar() // 全角 ASCII → 半角
                ch == '\u3000' -> ' '                                    // 全角空格
                else -> ch
            }
            when {
                c.isWhitespace() -> {}
                c == '-' || c == '_' || c == '.' || c == '\'' || c == '"' || c == '·' -> {}
                c == '(' || c == ')' || c == '[' || c == ']' || c == '（' || c == '）' -> {}
                c == '「' || c == '」' || c == '《' || c == '》' || c == '【' || c == '】' -> {}
                else -> out.append(c.lowercaseChar())
            }
        }
        return out.toString()
    }

    

    fun matches(song: Song, query: String): Boolean {
        val q = normalize(query)
        if (q.isEmpty()) return true
        if (hit(normalize(song.title), q)) return true
        if (hit(normalize(song.artist), q)) return true
        if (hit(normalize(song.album), q)) return true
        for (a in song.aliases) if (hit(normalize(a), q)) return true
        return false
    }

    private fun hit(field: String, query: String): Boolean {
        if (field.isEmpty() || query.isEmpty()) return false
        if (field.contains(query)) return true
        return field.length >= 2 && query.length > field.length && query.contains(field)
    }

    

    fun matchedAlias(song: Song, query: String): String? {
        val q = normalize(query)
        if (q.isEmpty()) return null
        if (normalize(song.title).contains(q)) return null
        if (normalize(song.artist).contains(q)) return null
        if (normalize(song.album).contains(q)) return null
        return song.aliases.firstOrNull { normalize(it).contains(q) }
    }

     
    fun displayAlias(song: Song): String? {
        val t = normalize(song.title)
        return song.aliases.firstOrNull { it.isNotBlank() && normalize(it) != t && normalize(it).isNotEmpty() }
    }
}
