package com.netmusiclite.data

import kotlin.math.abs

internal fun brokenLyrics(lines: List<LyricLine>, durationMs: Int): Boolean {
    if (lines.isEmpty()) return false
    val first = lines.first().timeMs
    val atEnd = durationMs > 1000 && first >= durationMs - 1000L
    if (atEnd && lines.size > 1) return true
    return (atEnd || lines.size >= 3 || durationMs <= 0) && lines.all { line ->
        line.text.all { it == '?' || it == '？' || it == '�' || it.isWhitespace() }
    }
}

internal fun matchingLyricSong(song: Song, candidates: List<Song>): Song? {
    if (song.durationMs <= 0 || song.title.isBlank()) return null
    val titles = song.aliases + song.title
    return candidates.filter { candidate ->
        val sameArtist = if (song.artistId > 0 && candidate.artistId > 0) {
            song.artistId == candidate.artistId
        } else {
            song.artist.isNotBlank() && song.artist.equals(candidate.artist, ignoreCase = true)
        }
        candidate.id != song.id && sameArtist && candidate.durationMs > 0 &&
            abs(candidate.durationMs - song.durationMs) <= 2000 &&
            (candidate.aliases + candidate.title).any { title ->
                title.isNotBlank() && titles.any { it.equals(title, ignoreCase = true) }
            }
    }.minByOrNull { abs(it.durationMs - song.durationMs) }
}

internal fun parseYrc(raw: String): List<LyricLine> {
    if (raw.isBlank()) return emptyList()
    val out = LinkedHashMap<Long, LyricLine>()
    raw.lines().forEach { line ->
        if (line.startsWith("{")) return@forEach          // yrc 头部可能带一串 JSON 元信息
        val head = YRC_LINE_REGEX.find(line) ?: return@forEach
        val startMs = head.groupValues[1].toLongOrNull() ?: return@forEach
        val body = line.substring(head.range.last + 1)
        val words = ArrayList<LyricWord>(body.length / 8 + 1)
        val text = StringBuilder(body.length / 4)
        YRC_WORD_REGEX.findAll(body).forEach { m ->
            val ws = m.groupValues[1].toLongOrNull() ?: return@forEach
            val wd = m.groupValues[2].toLongOrNull() ?: 0L
            val t = m.groupValues[4]
            if (t.isNotEmpty()) {
                words.add(LyricWord(t, ws, wd))
                text.append(t)
            }
        }
        val joined = text.toString()
        if (joined.isBlank() || words.isEmpty()) return@forEach
        
        out[startMs] = LyricLine(startMs, joined, words)
    }
    return out.values.sortedBy { it.timeMs }
}

// A word timeline is authoritative: the ordinary LRC often starts hundreds of ms later.
internal fun mergeWords(lines: List<LyricLine>, yrc: List<LyricLine>): List<LyricLine> {
    if (yrc.isEmpty()) return lines
    if (lines.isEmpty()) return yrc
    if (lines.size == yrc.size && lines.zip(yrc).all { (a,b) -> abs(a.timeMs - b.timeMs) <= 3000 }) return yrc
    val remaining = lines.toMutableList()
    for (timed in yrc) {
        val nearest = remaining.minByOrNull { abs(it.timeMs - timed.timeMs) } ?: break
        val same = remaining.firstOrNull {
            abs(it.timeMs - timed.timeMs) < 3000 && it.text.trim() == timed.text.trim()
        }
        if (same != null) remaining.remove(same)
        else if (abs(nearest.timeMs - timed.timeMs) < 1000) remaining.remove(nearest)
    }
    return (yrc + remaining).sortedBy { it.timeMs }
}

private val YRC_LINE_REGEX = Regex("^\\[(\\d+),(\\d+)]")
private val YRC_WORD_REGEX = Regex("\\((\\d+),(\\d+),(\\d+)\\)(.*?)(?=\\(\\d+,\\d+,\\d+\\)|$)")

internal fun timedLrc(yrc: String?): String? {
    val lines = parseYrc(yrc.orEmpty())
    if (lines.isEmpty()) return null
    return lines.joinToString("\n") {
        val ms = it.timeMs
        java.lang.String.format(java.util.Locale.ROOT, "[%02d:%02d.%03d]%s",
            ms / 60000, ms / 1000 % 60, ms % 1000, it.text)
    }
}
