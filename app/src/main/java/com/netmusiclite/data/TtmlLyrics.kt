package com.netmusiclite.data

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.StringReader
import javax.xml.parsers.SAXParserFactory

 
internal object TtmlLyrics {
    private val clock = Regex("""(?:(\d+):)?(\d{1,2}):(\d{2})(?:\.(\d+))?""")
    private val offset = Regex("""(\d+(?:\.\d+)?)(ms|s|m|h)""")
    private val xmlStart = Regex("""^<(?:\?xml|!--|!DOCTYPE|(?:[\w.-]+:)?tt\b)""")
    fun looksLikeXml(text: String) =
        xmlStart.containsMatchIn(text.trimStart().removePrefix("\uFEFF").trimStart())

    fun time(value: String): Long? {
        clock.matchEntire(value)?.destructured?.let { (h, m, s, f) ->
            val hours = h.ifEmpty { "0" }.toLongOrNull() ?: return null
            if (hours > 10000 || m.toInt() >= 60 || s.toInt() >= 60) return null
            return hours * 3600000 + m.toInt() * 60000 + s.toInt() * 1000 + f.take(3).padEnd(3, '0').toLong()
        }
        val (n, unit) = offset.matchEntire(value)?.destructured ?: return null
        val scale = when (unit) {
            "ms" -> 1
            "s" -> 1000
            "m" -> 60000
            else -> 3600000
        }
        return (n.toDouble() * scale).takeIf { it <= 36_000_000_000.0 }?.toLong()
    }

    private data class Window(val start: Long, val end: Long?, val role: String, val timed: Boolean)
    private data class Part(val text: StringBuilder, val window: Window)

    fun parse(raw: String): Pair<List<LyricLine>, Map<Long, String>> {
        val empty = emptyList<LyricLine>() to emptyMap<Long, String>()
        if (raw.length > 2_097_152 || raw.contains("<!DOCTYPE", true)) return empty
        val lines = mutableListOf<LyricLine>()
        val translations = mutableMapOf<Long, String>()
        val stack = mutableListOf(Window(0, null, "", false))
        val parts = mutableListOf<Part>()
        val translation = StringBuilder()
        var inLine = false
        val handler = object : DefaultHandler() {
            override fun startElement(uri: String, name: String, qName: String, a: Attributes) {
                require(stack.size < 64 && (stack.size > 1 || name == "tt"))
                val parent = stack.last()
                fun attr(key: String) = (0 until a.length).firstOrNull { a.getLocalName(it) == key }?.let { a.getValue(it) }
                fun ms(key: String) = attr(key)?.let { requireNotNull(time(it)) }
                val begin = ms("begin")
                val start = parent.start + (begin ?: 0L)
                val end = ms("end")?.plus(parent.start) ?: ms("dur")?.plus(start) ?: parent.end
                val role = attr("role") ?: parent.role
                stack.add(Window(start, end, role, begin != null || parent.timed))
                if (name == "p") {
                    require(!inLine)
                    inLine = true
                    parts.clear()
                    translation.clear()
                } else if (inLine && name == "br") append("\n")
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inLine) {
                    val text = String(ch, start, length)
                    if (!text.isBlank() || !text.contains('\n')) append(text)
                }
            }

            private fun append(value: String) {
                val w = stack.last()
                when (w.role.substringAfter(':').removePrefix("x-")) {
                    "translation" -> translation.append(value)
                    "roman", "romanization", "bg" -> return
                    else -> {
                        if (parts.lastOrNull()?.window != w) parts.add(Part(StringBuilder(), w))
                        parts.last().text.append(value)
                    }
                }
            }

            override fun endElement(uri: String, name: String, qName: String) {
                val w = stack.removeAt(stack.lastIndex)
                if (name != "p") return
                inLine = false
                val first = parts.indexOfFirst { it.text.isNotBlank() }
                if (first < 0) return
                val last = parts.indexOfLast { it.text.isNotBlank() }
                val start = if (w.timed) w.start else parts[first].window.takeIf { it.timed }?.start ?: return
                val words = mutableListOf<LyricWord>()
                for (i in first..last) {
                    val part = parts[i]
                    var text = part.text.toString()
                    if (i == first) text = text.trimStart()
                    if (i == last) text = text.trimEnd()
                    if (text.isBlank() && words.isNotEmpty()) {
                        words[words.lastIndex] = words.last().copy(text = words.last().text + text)
                        continue
                    }
                    val at = part.window.start.coerceAtLeast(words.lastOrNull()?.startMs ?: start)
                    val next = parts.getOrNull(i + 1)?.window?.start
                    val end = listOfNotNull(part.window.end, next, w.end).filter { it > at }.minOrNull()
                    words.add(LyricWord(text, at, (end ?: at) - at))
                }
                lines.add(LyricLine(start, words.joinToString("") { it.text }, words.takeIf { it.size > 1 }))
                if (translation.isNotBlank()) translations[start] = translation.toString().trim()
            }
        }
        return try {
            SAXParserFactory.newInstance().apply { isNamespaceAware = true }.newSAXParser()
                .parse(InputSource(StringReader(raw.removePrefix("\uFEFF"))), handler)
            lines.sortedBy { it.timeMs } to translations
        } catch (_: Exception) {
            empty
        }
    }
}
