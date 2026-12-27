package com.netmusiclite.data

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharsetDecoder
import java.nio.charset.CodingErrorAction
import android.util.LruCache
import kotlin.math.min

object LocalLyricStore {

     
    enum class Source { SIDECAR_LRC, SIDECAR_TTML, EMBEDDED }

     
    data class Hit(val raw: String, val from: Source)

     
    private val NONE = Any()
    private val memo by lazy {
        object : LruCache<Long, Any>(512 * 1024) {
            override fun sizeOf(key: Long, value: Any): Int = 128 + ((value as? Hit)?.raw?.length ?: 0) * 2
        }
    }
    private var memoGeneration = 0

    

    suspend fun read(ctx: Context, song: Song): Hit? = withContext(Dispatchers.IO) {
        val generation = synchronized(memo) {
            memo.get(song.id)?.let { return@withContext if (it === NONE) null else it as Hit }
            memoGeneration
        }
        val hit = runCatching { readInner(ctx, song) }.getOrNull()
        synchronized(memo) { if (generation == memoGeneration) memo.put(song.id, hit ?: NONE) }
        hit
    }

     
    fun invalidate() = trimMemory()

    fun trimMemory() = synchronized(memo) {
        memoGeneration++
        memo.evictAll()
    }

    

    suspend fun warmup(ctx: Context, songs: List<Song>) {
        songs.filter { it.id < 0 }.forEach { read(ctx, it) }
    }

    private fun readInner(ctx: Context, song: Song): Hit? {
        val uri = LocalMusic.localUri(song) ?: return null
        // ① 旁挂 .lrc 优先：下载器落盘的歌词比内嵌帧更新、且常带译文
        sidecar(ctx, uri)?.let { return it }
        // ② 音频内嵌歌词
        embeddedLyric(ctx, uri)?.let { return Hit(it, Source.EMBEDDED) }
        return null
    }

    // ---------------- ① 旁挂 .lrc ----------------

    private val SIDE_EXT = listOf("ttml", "TTML", "lrc", "LRC", "Lrc", "txt", "TXT")

    private fun sidecar(ctx: Context, uri: Uri): Hit? {
        val path = guessFilePath(ctx, uri) ?: return null
        val audio = File(path)
        val dir = audio.parentFile ?: return null
        val base = audio.nameWithoutExtension
        if (base.isBlank()) return null
        return readSidecar(dir, base)
    }

    internal fun readSidecar(dir: File, base: String): Hit? {
        for (ext in SIDE_EXT) {
            val f = File(dir, "$base.$ext")
            if (!f.isFile || f.length() !in 1L..2_097_152L) continue
            val text = runCatching { decodeBytes(f.readBytes()) }.getOrNull()
            // 只有真像歌词（含时间轴或足够多行）才认，避免把同名的歌词说明 txt 当歌词
            if (text.isNullOrBlank()) continue
            if (ext.equals("ttml", true) || TtmlLyrics.looksLikeXml(text)) {
                if (TtmlLyrics.parse(text).first.isNotEmpty()) return Hit(text, Source.SIDECAR_TTML)
            } else if (looksLikeLyric(text)) return Hit(text, Source.SIDECAR_LRC)
        }
        return null
    }

     
    private fun looksLikeLyric(text: String): Boolean {
        val tags = TAG.findAll(text).take(2).count()
        if (tags >= 1) return true
        return text.lineSequence().count { it.isNotBlank() } >= 4
    }

    

    private fun guessFilePath(ctx: Context, uri: Uri): String? {
        when (uri.scheme) {
            "file" -> return uri.path
        }
        val auth = uri.authority ?: return null
        if (auth.contains("media")) {
            return runCatching {
                ctx.contentResolver.query(uri, arrayOf(MediaStore.Audio.Media.DATA), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val i = c.getColumnIndex(MediaStore.Audio.Media.DATA)
                        if (i >= 0) c.getString(i)?.takeIf { it.isNotBlank() } else null
                    } else null
                }
            }.getOrNull()
        }
        if (auth.contains("documents")) {
            return runCatching {
                val docId = DocumentsContract.getDocumentId(uri)
                val parts = docId.split(":", limit = 2)
                if (parts.size != 2) return@runCatching null
                val root = if (parts[0].equals("primary", ignoreCase = true)) {
                    Environment.getExternalStorageDirectory()
                } else {
                    File("/storage/${parts[0]}")
                }
                File(root, parts[1]).absolutePath
            }.getOrNull()
        }
        return null
    }

    // ---------------- ② 音频内嵌歌词 ----------------

    private fun embeddedLyric(ctx: Context, uri: Uri): String? = runCatching {
        ctx.contentResolver.openInputStream(uri)?.use { ins ->
            val stream = ins.buffered()
            stream.mark(8)
            val head = ByteArray(8)
            if (readFully(stream, head) < 8) return@use null
            stream.reset()
            when {
                head[4] == 'f'.code.toByte() && head[5] == 't'.code.toByte() &&
                    head[6] == 'y'.code.toByte() && head[7] == 'p'.code.toByte() -> readMp4Lyric(ctx, uri)
                else -> readTextTags(stream)["LYRICS"]
            }
        }
    }.getOrNull()

    internal fun textTags(file: File): Map<String, String> = runCatching {
        file.inputStream().buffered().use { readTextTags(it) }
    }.getOrNull().orEmpty()

    private const val MAX_TEXT_BYTES = 1024 * 1024
    private val textKeys = setOf("TITLE", "LYRICS", "ROMANIZATION", "YRC")

    private fun readTextTags(ins: InputStream): Map<String, String> {
        val head = ByteArray(4)
        if (readFully(ins, head) != 4) return emptyMap()
        val tags = mutableMapOf<String, String>()
        when {
            String(head, Charsets.US_ASCII) == "fLaC" -> readFlacTags(ins, tags)
            String(head, 0, 3, Charsets.US_ASCII) == "ID3" -> readId3Tags(ins, head[3].toInt(), tags)
        }
        return tags
    }

    private fun readId3Tags(ins: InputStream, version: Int, tags: MutableMap<String, String>) {
        if (version !in 2..4) return
        val rest = ByteArray(6)
        if (readFully(ins, rest) != 6) return
        var left = syncSafe(rest, 2)
        if (left !in 1..(32 * 1024 * 1024)) return
        val legacy = version == 2
        if (!legacy && rest[1].toInt() and 0x40 != 0) {
            val ext = ByteArray(4)
            if (readFully(ins, ext) != 4) return
            left -= 4
            val extra = if (version == 4) syncSafe(ext, 0) - 4 else ByteBuffer.wrap(ext).int
            if (extra !in 0..left || !skip(ins, extra.toLong())) return
            left -= extra
        }
        val h = ByteArray(if (legacy) 6 else 10)
        repeat(512) {
            if (left < h.size || readFully(ins, h) != h.size || h[0].toInt() == 0) return
            left -= h.size
            val id = String(h, 0, if (legacy) 3 else 4, Charsets.US_ASCII)
            val size = when (version) {
                2 -> uint24(h, 3)
                3 -> ByteBuffer.wrap(h, 4, 4).int
                else -> syncSafe(h, 4)
            }
            if (size !in 1..left) return
            left -= size
            if (size > MAX_TEXT_BYTES || id !in textFrames) {
                if (!skip(ins, size.toLong())) return
                return@repeat
            }
            val data = ByteArray(size)
            if (readFully(ins, data) != size) return
            val enc = data[0].toInt()
            if (enc !in 0..3) return@repeat
            when (id) {
                "USLT", "ULT" -> readDescFrame(data, 0, size)?.let { tags.putIfAbsent("LYRICS", it) }
                "TIT2", "TT2" -> decodeByEnc(data, 1, size, enc)?.let { tags.putIfAbsent("TITLE", it) }
                "TXXX", "TXX" -> {
                    val start = indexTerminated(data, 1, size, enc)
                    if (start >= size) return@repeat
                    val key = decodeByEnc(data, 1, start, enc)?.uppercase() ?: return@repeat
                    val name = if ("LYRIC" in key) "LYRICS" else key
                    if (name in textKeys) decodeByEnc(data, start, size, enc)?.let { tags.putIfAbsent(name, it) }
                }
            }
        }
    }

    private val textFrames = setOf("USLT", "ULT", "TXXX", "TXX", "TIT2", "TT2")

    private fun uint24(h: ByteArray, offset: Int) =
        ((h[offset].toInt() and 255) shl 16) or ((h[offset + 1].toInt() and 255) shl 8) or
            (h[offset + 2].toInt() and 255)

    private fun syncSafe(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0x7F) shl 21) or
            ((b[off + 1].toInt() and 0x7F) shl 14) or
            ((b[off + 2].toInt() and 0x7F) shl 7) or
            (b[off + 3].toInt() and 0x7F)

     
    private fun readDescFrame(d: ByteArray, off: Int, size: Int): String? {
        if (size < 5) return null
        val enc = d[off].toInt() and 0xFF
        val end = off + size
        var p = off + 4 // 跳过 encoding + language
        p = skipTerminated(d, p, end, enc)
        if (p >= end) return null
        return decodeByEnc(d, p, end, enc)
    }

    private fun skipTerminated(d: ByteArray, start: Int, end: Int, enc: Int): Int =
        indexTerminated(d, start, end, enc)

     
    private fun indexTerminated(d: ByteArray, start: Int, end: Int, enc: Int): Int {
        var p = start
        if (enc == 1 || enc == 2) {
            while (p + 1 < end) {
                if (d[p] == 0.toByte() && d[p + 1] == 0.toByte()) return p + 2
                p += 2
            }
            return end
        }
        while (p < end) {
            if (d[p] == 0.toByte()) return p + 1
            p++
        }
        return end
    }

    private fun readFlacTags(ins: InputStream, tags: MutableMap<String, String>) {
        val h = ByteArray(4)
        var left = 32 * 1024 * 1024
        repeat(64) {
            if (readFully(ins, h) != 4) return
            val size = uint24(h, 1)
            if (size > left) return
            left -= size
            if (h[0].toInt() and 127 == 4) {
                if (size > 4 * MAX_TEXT_BYTES) return
                val data = ByteArray(size)
                if (readFully(ins, data) == size) parseVorbisComment(data, tags)
                return
            }
            if (h[0].toInt() and 128 != 0 || !skip(ins, size.toLong())) return
        }
    }

    private fun parseVorbisComment(data: ByteArray, tags: MutableMap<String, String>) {
        val buf = ByteBuffer.wrap(data).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        if (buf.remaining() < 8) return
        val vendor = buf.int
        if (vendor !in 0..(buf.remaining() - 4)) return
        buf.position(buf.position() + vendor)
        repeat(buf.int.coerceIn(0, 512)) {
            if (buf.remaining() < 4) return
            val len = buf.int
            if (len !in 0..buf.remaining()) return
            val start = buf.position()
            buf.position(start + len)
            if (len > MAX_TEXT_BYTES) return@repeat
            val eq = (start until min(start + len, start + 32)).firstOrNull { data[it].toInt() == 61 }
                ?: return@repeat
            val key = String(data, start, eq - start, Charsets.US_ASCII).uppercase()
            val name = if (key == "UNSYNCEDLYRICS" || key == "UNSYNCED LYRICS") "LYRICS" else key
            if (name in textKeys) {
                val value = String(data, eq + 1, start + len - eq - 1, Charsets.UTF_8).trimEnd('\u0000')
                if (value.isNotBlank()) tags.putIfAbsent(name, value)
            }
        }
    }

     
    private fun readMp4Lyric(ctx: Context, uri: Uri): String? = runCatching {
        ctx.contentResolver.openInputStream(uri)?.use { ins ->
            // ©lyr 一般在文件头附近，扫前 2MB 足够；解析完整 atom 树成本不值得
            val cap = 2 * 1024 * 1024
            val buf = ByteArray(cap)
            val got = readFully(ins, buf)
            if (got < 24) return@use null
            val d = if (got == cap) buf else buf.copyOf(got)
            val key = byteArrayOf(0xA9.toByte(), 'l'.code.toByte(), 'y'.code.toByte(), 'r'.code.toByte())
            var i = 0
            while (i + 16 <= d.size) {
                if (d[i] == key[0] && d[i + 1] == key[1] && d[i + 2] == key[2] && d[i + 3] == key[3]) {
                    var j = i + 4
                    while (j + 16 <= d.size &&
                        !(d[j + 4] == 'd'.code.toByte() && d[j + 5] == 'a'.code.toByte() &&
                            d[j + 6] == 't'.code.toByte() && d[j + 7] == 'a'.code.toByte())
                    ) {
                        j += 4
                    }
                    if (j + 16 > d.size) return@use null
                    val size = ((d[j].toInt() and 0xFF) shl 24) or ((d[j + 1].toInt() and 0xFF) shl 16) or
                        ((d[j + 2].toInt() and 0xFF) shl 8) or (d[j + 3].toInt() and 0xFF)
                    // data 原子 = size(4) + 'data'(4) + type/locale(8) + 正文
                    val bodyStart = j + 16
                    val bodyLen = size - 16
                    if (bodyLen > 0 && bodyStart + bodyLen <= d.size) {
                        val text = decodeBytes(d.copyOfRange(bodyStart, bodyStart + bodyLen))
                        if (text.isNotBlank()) return@use text
                    }
                }
                i++
            }
            null
        }
    }.getOrNull()

    // ---------------- 解析 ----------------

     
    private val TAG = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")

    

    private val WORD_TAG = Regex("""<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>""")

     
    private class RawLine(val timeMs: Long, val text: String, val words: List<LyricWord>?)

    private fun fracMs(s: String): Long = when {
        s.isEmpty() -> 0L
        s.length == 1 -> s.toLong() * 100
        s.length == 2 -> s.toLong() * 10
        else -> s.take(3).toLong()
    }

     
    private fun tagTimeMs(m: MatchResult): Long =
        m.groupValues[1].toLong() * 60_000 + m.groupValues[2].toLong() * 1_000 +
            fracMs(m.groupValues[3])

    

    fun parse(raw: String, durationMs: Int = 0): Pair<List<LyricLine>, Map<Long, String>> {
        if (TtmlLyrics.looksLikeXml(raw)) return TtmlLyrics.parse(raw)
        val pending = ArrayList<RawLine>()
        raw.lineSequence().forEach { rawLine -> parseLine(rawLine)?.let { pending.addAll(it) } }
        if (pending.isEmpty()) {
            // 无时间轴（不少内嵌歌词就是纯文本）：按行序在歌曲时长内均分，让它能跟唱
            val plain = raw.lineSequence().map { it.trim() }.filter { it.isNotBlank() }
                .filterNot { it.startsWith("[") && it.endsWith("]") } // 丢掉 [ti:] [ar:] 这类元信息
                .toList()
            if (plain.size < 2) return emptyList<LyricLine>() to emptyMap()
            val span = if (durationMs > 1_000) durationMs.toLong() else (plain.size * 4_000L)
            val step = span / plain.size
            return plain.mapIndexed { i, t -> LyricLine(i * step, t) } to emptyMap()
        }
        pending.sortBy { it.timeMs }
        val lines = ArrayList<LyricLine>(pending.size)
        val trans = HashMap<Long, String>()
        var prev = -1L
        pending.forEach { p ->
            if (p.timeMs == prev && lines.isNotEmpty()) {
                // 同时间戳的第二行 = 译文。但**内容与原文完全相同**时那是重复行、不是译文，
                
                if (p.text != lines.last().text) trans[p.timeMs] = p.text
            } else {
                lines.add(LyricLine(p.timeMs, p.text, p.words))
                prev = p.timeMs
            }
        }
        return fillWordTails(lines) to trans
    }

    

    private fun parseLine(rawLine: String): List<RawLine>? {
        if (rawLine.isBlank()) return null
        // ① 有尖括号词标签 → 按 A2 解析；畸形（缺行首行时间等）则返回 null 继续往下走
        if (rawLine.contains('<')) parseA2Line(rawLine)?.let { return it }
        val tags = TAG.findAll(rawLine).toList()
        if (tags.isEmpty()) return null
        // ②/③ 判据：标签是否全部落在正文之前（标签之间只允许空白）
        val prefix = tagsArePrefix(rawLine, tags)
        if (prefix) return parseLegacyLine(rawLine, tags)
        // ② 行内标签：先尝试逐字；解析不出至少 2 个词段再退回旧行为（保证不丢行）
        return parseInlineWordLine(rawLine, tags) ?: parseLegacyLine(rawLine, tags)
    }

     
    private fun tagsArePrefix(line: String, tags: List<MatchResult>): Boolean {
        if (line.substring(0, tags.first().range.first).isNotBlank()) return false
        for (i in 0 until tags.size - 1) {
            if (line.substring(tags[i].range.last + 1, tags[i + 1].range.first).isNotBlank()) return false
        }
        return true
    }

    

    private fun parseLegacyLine(line: String, tags: List<MatchResult>): List<RawLine>? {
        val text = TAG.replace(line, "").trim()
        if (text.isEmpty()) return null
        return tags.map { RawLine(tagTimeMs(it), text, null) }
    }

    

    private fun parseA2Line(line: String): List<RawLine>? {
        val firstWord = WORD_TAG.find(line) ?: return null
        // 行首行时间标签：都在第一个词标签之前、且标签前只能是空白
        val headTags = TAG.findAll(line).takeWhile { it.range.first < firstWord.range.first }.toList()
        if (headTags.isNotEmpty() && line.substring(0, headTags.first().range.first).isNotBlank()) return null
        // 畸形 A2（行首没写 [行时间]）：词标签前只有空白时，用第一个词的时间当行时间 ——
        // 总比把 `<mm:ss.xx>` 原样显示在歌词里好
        if (headTags.isEmpty() && line.substring(0, firstWord.range.first).isNotBlank()) return null
        val collects = WORD_TAG.findAll(line).toList()
        val rawWords = ArrayList<LyricWord>(collects.size)
        collects.forEachIndexed { i, m ->
            val start = m.range.last + 1
            val end = collects.getOrNull(i + 1)?.range?.first ?: line.length
            val text = line.substring(start, end)
            if (text.isEmpty()) return@forEachIndexed // 收尾标签：只提供时间，不出词
            val at = tagTimeMs(m)
            val nextAt = collects.getOrNull(i + 1)?.let { tagTimeMs(it) }
            rawWords.add(LyricWord(text, at, if (nextAt != null && nextAt > at) nextAt - at else 0L))
        }
        val lineTime = headTags.firstOrNull()?.let { tagTimeMs(it) }
            ?: rawWords.firstOrNull()?.startMs ?: return null
        val base = wordLine(lineTime, rawWords)?.firstOrNull() ?: return null
        return if (headTags.isEmpty()) listOf(base) else headTags.map { RawLine(tagTimeMs(it), base.text, base.words) }
    }

    

    private fun parseInlineWordLine(line: String, tags: List<MatchResult>): List<RawLine>? {
        val segs = tags.mapIndexed { i, m ->
            val start = m.range.last + 1
            val end = tags.getOrNull(i + 1)?.range?.first ?: line.length
            tagTimeMs(m) to line.substring(start, end)
        }
        val rawWords = ArrayList<LyricWord>(segs.size)
        segs.forEachIndexed { i, (at, text) ->
            if (text.isEmpty()) return@forEachIndexed
            val nextAt = segs.getOrNull(i + 1)?.first
            rawWords.add(LyricWord(text, at, if (nextAt != null && nextAt > at) nextAt - at else 0L))
        }
        return wordLine(segs.first().first, rawWords)
    }

    

    private fun wordLine(lineTime: Long, raw: List<LyricWord>): List<RawLine>? {
        if (raw.isEmpty()) return null
        val joined = buildString { raw.forEach { append(it.text) } }
        val first = joined.indexOfFirst { !it.isWhitespace() }
        if (first < 0) return null
        val last = joined.indexOfLast { !it.isWhitespace() }
        val text = joined.substring(first, last + 1)
        val words = ArrayList<LyricWord>(raw.size)
        var pos = 0
        raw.forEach { w ->
            val from = maxOf(pos, first)
            val to = minOf(pos + w.text.length, last + 1)
            pos += w.text.length
            if (from < to) words.add(w.copy(text = joined.substring(from, to)))
        }
        if (words.size < 2) return listOf(RawLine(lineTime, text, null))
        return listOf(RawLine(lineTime, text, words))
    }

    

    private fun fillWordTails(lines: List<LyricLine>): List<LyricLine> {
        if (lines.none { it.words?.isNotEmpty() == true }) return lines
        return lines.mapIndexed { i, line ->
            val w = line.words
            if (w.isNullOrEmpty()) return@mapIndexed line
            val tail = w.last()
            if (tail.durationMs > 0L) return@mapIndexed line
            val gap = (lines.getOrNull(i + 1)?.timeMs ?: (line.timeMs + 4_000L)) - tail.startMs
            line.copy(words = w.dropLast(1) + tail.copy(durationMs = gap.coerceIn(300L, 2_000L)))
        }
    }

    // ---------------- 文本解码 ----------------

     
    fun decodeBytes(b: ByteArray): String {
        if (b.size >= 3 && b[0] == 0xEF.toByte() && b[1] == 0xBB.toByte() && b[2] == 0xBF.toByte()) {
            return String(b, 3, b.size - 3, Charsets.UTF_8)
        }
        if (b.size >= 2 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte()) {
            return String(b, 2, b.size - 2, Charsets.UTF_16LE)
        }
        if (b.size >= 2 && b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte()) {
            return String(b, 2, b.size - 2, Charsets.UTF_16BE)
        }
        val strict: CharsetDecoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return runCatching { strict.decode(ByteBuffer.wrap(b)).toString() }
            .getOrElse {
                runCatching { String(b, charset("GBK")) }.getOrElse { String(b, Charsets.UTF_8) }
            }
    }

     
    private fun decodeByEnc(d: ByteArray, start: Int, end: Int, enc: Int): String? {
        if (end <= start) return null
        val s = when (enc) {
            0 -> {
                // ISO-8859-1 是「标称」值，但国产工具常往这里塞 GBK —— 有高位字节就按 GBK 再试
                val high = (start until end).count { (d[it].toInt() and 0xFF) >= 0x80 }
                if (high > 0) {
                    runCatching { String(d, start, end - start, charset("GBK")) }
                        .getOrElse { String(d, start, end - start, Charsets.ISO_8859_1) }
                } else {
                    String(d, start, end - start, Charsets.ISO_8859_1)
                }
            }
            1 -> {
                if (end - start >= 2 && d[start] == 0xFF.toByte() && d[start + 1] == 0xFE.toByte()) {
                    String(d, start + 2, end - start - 2, Charsets.UTF_16LE)
                } else if (end - start >= 2 && d[start] == 0xFE.toByte() && d[start + 1] == 0xFF.toByte()) {
                    String(d, start + 2, end - start - 2, Charsets.UTF_16BE)
                } else {
                    String(d, start, end - start, Charsets.UTF_16LE)
                }
            }
            2 -> String(d, start, end - start, Charsets.UTF_16BE)
            else -> String(d, start, end - start, Charsets.UTF_8)
        }
        return s.trimEnd('\u0000').takeIf { it.isNotBlank() }
    }

    // ---------------- 字节工具 ----------------

    private fun readFully(ins: InputStream, buf: ByteArray): Int {
        var off = 0
        while (off < buf.size) {
            val r = ins.read(buf, off, buf.size - off)
            if (r <= 0) break
            off += r
        }
        return off
    }

    private fun skip(ins: InputStream, n: Long): Boolean {
        var left = n
        val tmp = ByteArray(8192)
        while (left > 0) {
            val r = ins.read(tmp, 0, min(left, tmp.size.toLong()).toInt())
            if (r <= 0) return false
            left -= r
        }
        return true
    }
}
