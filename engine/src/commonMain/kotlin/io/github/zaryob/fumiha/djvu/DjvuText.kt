package io.github.zaryob.fumiha.djvu

/** Parsers for the hidden text layer (TXTa/TXTz), outlines (NAVM) and annotations (ANTa/ANTz). */
internal object DjvuTextParser {
    private const val ZONE_WORD = 6

    /** UTF-8 text plus, for every byte offset, the char offset it falls in. */
    private class Utf8(val text: String, val charAt: IntArray)

    private fun decodeUtf8(b: ByteArray, off: Int, len: Int): Utf8 {
        val sb = StringBuilder(len)
        val map = IntArray(len + 1)
        var i = 0
        while (i < len) {
            val c0 = b[off + i].toInt() and 0xff
            val need = when {
                c0 < 0x80 -> 0
                c0 in 0xc2..0xdf -> 1
                c0 in 0xe0..0xef -> 2
                c0 in 0xf0..0xf4 -> 3
                else -> -1
            }
            var cp = -1
            if (need == 0) cp = c0
            else if (need > 0 && i + need < len) {
                var v = c0 and (0x3f shr need)
                var ok = true
                for (k in 1..need) {
                    val cb = b[off + i + k].toInt() and 0xff
                    if (cb and 0xc0 != 0x80) { ok = false; break }
                    v = (v shl 6) or (cb and 0x3f)
                }
                if (ok) cp = v
            }
            val start = sb.length
            if (cp < 0) {
                map[i] = start
                sb.append('�')
                i++
                continue
            }
            // DjVu ends columns, regions and paragraphs with VT, GS and US: show them as line breaks
            // (one char for one char, so offsets stay valid).
            if (cp == 0x0b || cp == 0x1d || cp == 0x1f) cp = '\n'.code
            if (cp >= 0x10000) {
                val u = cp - 0x10000
                sb.append((0xD800 + (u ushr 10)).toChar())
                sb.append((0xDC00 + (u and 0x3FF)).toChar())
            } else {
                sb.append(cp.toChar())
            }
            for (k in 0..need) map[i + k] = start
            i += need + 1
        }
        map[len] = sb.length
        return Utf8(sb.toString(), map)
    }

    private class Reader(val b: ByteArray, var pos: Int, val end: Int) {
        fun u8(): Int { if (pos >= end) throw DjvuFormatException("text: truncated"); return b[pos++].toInt() and 0xff }
        fun u16(): Int = (u8() shl 8) or u8()
        fun u24(): Int = (u8() shl 16) or (u8() shl 8) or u8()
    }

    private class Zone(
        val type: Int, val xmin: Int, val ymin: Int, val xmax: Int, val ymax: Int,
        val textStart: Int, val textLength: Int,
    ) {
        val children = ArrayList<Zone>()
    }

    /** Parses decompressed TXTa data. Word boxes are converted to a top-left origin using [pageHeight]. */
    fun parseText(data: ByteArray, pageHeight: Int): DjvuText? {
        if (data.size < 3) return null
        val r = Reader(data, 0, data.size)
        val textSize = r.u24()
        if (textSize > data.size - 3) throw DjvuFormatException("text: bad length")
        val utf = decodeUtf8(data, 3, textSize)
        r.pos = 3 + textSize
        val words = ArrayList<DjvuWord>()
        if (r.pos < r.end) {
            r.u8() // version
            try {
                val page = decodeZone(r, textSize, null, null, 0)
                collectWords(page, utf, pageHeight, words)
            } catch (_: DjvuFormatException) {
                // Keep the plain text even if the zone tree is damaged.
            }
        }
        return DjvuText(utf.text, words)
    }

    private fun decodeZone(r: Reader, maxText: Int, parent: Zone?, prev: Zone?, depth: Int): Zone {
        if (depth > 64) throw DjvuFormatException("text: zones too deep")
        val type = r.u8()
        if (type < 1 || type > 7) throw DjvuFormatException("text: bad zone type")
        var x = r.u16() - 0x8000
        var y = r.u16() - 0x8000
        val width = r.u16() - 0x8000
        val height = r.u16() - 0x8000
        var textStart = r.u16() - 0x8000
        val textLength = r.u24()
        if (prev != null) {
            if (type == 1 || type == 4 || type == 5) {
                x += prev.xmin
                y = prev.ymin - (y + height)
            } else {
                x += prev.xmax
                y += prev.ymin
            }
            textStart += prev.textStart + prev.textLength
        } else if (parent != null) {
            x += parent.xmin
            y = parent.ymax - (y + height)
            textStart += parent.textStart
        }
        val zone = Zone(type, x, y, x + width, y + height, textStart, textLength)
        val n = r.u24()
        var prevChild: Zone? = null
        for (i in 0 until n) {
            val z = decodeZone(r, maxText, zone, prevChild, depth + 1)
            zone.children.add(z)
            prevChild = z
        }
        return zone
    }

    private fun collectWords(z: Zone, utf: Utf8, pageHeight: Int, out: MutableList<DjvuWord>) {
        if (z.type == ZONE_WORD || (z.type < ZONE_WORD && z.children.isEmpty() && z.type != 1)) {
            val len = utf.charAt.size - 1
            val bs = z.textStart.coerceIn(0, len)
            val be = (z.textStart + z.textLength).coerceIn(bs, len)
            var cs = utf.charAt[bs]
            var ce = utf.charAt[be]
            while (cs < ce && utf.text[cs].isWhitespace()) cs++
            while (ce > cs && utf.text[ce - 1].isWhitespace()) ce--
            if (ce > cs) {
                out.add(
                    DjvuWord(
                        utf.text.substring(cs, ce), cs,
                        z.xmin, pageHeight - z.ymax, z.xmax, pageHeight - z.ymin,
                    ),
                )
            }
            return
        }
        for (c in z.children) collectWords(c, utf, pageHeight, out)
    }

    /** Flattened NAVM bookmarks: (title, url, depth). */
    fun parseNavm(data: ByteArray): List<Triple<String, String, Int>> {
        val r = Reader(data, 0, data.size)
        val out = ArrayList<Triple<String, String, Int>>()
        if (data.size < 2) return out
        val total = r.u16()
        // Each bookmark: child count, title, url; children follow in pre-order.
        val remaining = ArrayList<Int>() // children still expected at each open level
        try {
            for (i in 0 until total) {
                while (remaining.isNotEmpty() && remaining[remaining.size - 1] == 0) remaining.removeAt(remaining.size - 1)
                val depth = remaining.size
                if (remaining.isNotEmpty()) remaining[remaining.size - 1] = remaining[remaining.size - 1] - 1
                val count = r.u8()
                val tl = r.u24()
                val title = decodeUtf8(data, r.pos, minOf(tl, r.end - r.pos)).text; r.pos += tl
                val ul = r.u24()
                val url = decodeUtf8(data, r.pos, minOf(ul, r.end - r.pos)).text; r.pos += ul
                out.add(Triple(title.trim(), url.trim(), depth))
                if (count > 0) remaining.add(count)
            }
        } catch (e: DjvuFormatException) {
        }
        return out
    }

    // ---- annotations (S-expressions) ----------------------------------------------------

    /** Parses an annotation chunk into a list of top-level expressions (String atoms or Lists). */
    fun parseSexp(data: ByteArray): List<Any> {
        val s = decodeUtf8(data, 0, data.size).text
        val out = ArrayList<Any>()
        val pos = intArrayOf(0)
        while (true) {
            skipWs(s, pos)
            if (pos[0] >= s.length) break
            val e = readExpr(s, pos, 0) ?: break
            out.add(e)
        }
        return out
    }

    private fun skipWs(s: String, pos: IntArray) {
        while (pos[0] < s.length) {
            val c = s[pos[0]]
            if (c.isWhitespace() || c == '\u0000') pos[0]++
            else if (c == ';') { while (pos[0] < s.length && s[pos[0]] != '\n') pos[0]++ }
            else break
        }
    }

    private fun readExpr(s: String, pos: IntArray, depth: Int): Any? {
        skipWs(s, pos)
        if (pos[0] >= s.length || depth > 100) return null
        val c = s[pos[0]]
        if (c == '(') {
            pos[0]++
            val list = ArrayList<Any>()
            while (true) {
                skipWs(s, pos)
                if (pos[0] >= s.length) return list
                if (s[pos[0]] == ')') { pos[0]++; return list }
                val e = readExpr(s, pos, depth + 1) ?: return list
                list.add(e)
            }
        }
        if (c == ')') { pos[0]++; return "" }
        if (c == '"') {
            pos[0]++
            val sb = StringBuilder()
            while (pos[0] < s.length) {
                val ch = s[pos[0]++]
                if (ch == '"') break
                if (ch == '\\' && pos[0] < s.length) {
                    val e = s[pos[0]++]
                    when (e) {
                        'n' -> sb.append('\n'); 't' -> sb.append('\t'); 'r' -> sb.append('\r')
                        'b' -> sb.append('\b'); 'f' -> sb.append('\u000c'); 'v' -> sb.append('\u000b')
                        'a' -> sb.append('\u0007')
                        in '0'..'7' -> {
                            var v = e - '0'
                            var k = 0
                            while (k < 2 && pos[0] < s.length && s[pos[0]] in '0'..'7') { v = v * 8 + (s[pos[0]++] - '0'); k++ }
                            sb.append(v.toChar())
                        }
                        else -> sb.append(e)
                    }
                } else sb.append(ch)
            }
            return sb.toString()
        }
        val start = pos[0]
        while (pos[0] < s.length && !s[pos[0]].isWhitespace() && s[pos[0]] != '(' && s[pos[0]] != ')' && s[pos[0]] != '"') pos[0]++
        return s.substring(start, pos[0])
    }

    /** Collects (metadata (key "value") ...) entries, keys lowercased. */
    fun metadataFrom(exprs: List<Any>, into: MutableMap<String, String>) {
        for (e in exprs) {
            if (e !is List<*> || e.isEmpty() || e[0] != "metadata") continue
            for (i in 1 until e.size) {
                val kv = e[i] as? List<*> ?: continue
                if (kv.size < 2) continue
                val key = (kv[0] as? String)?.lowercase() ?: continue
                val value = kv[1] as? String ?: continue
                if (key.isNotEmpty() && value.isNotBlank() && key !in into) into[key] = value.trim()
            }
        }
    }

    /** METa chunks: either S-expressions or "key value" / "key\tvalue" lines. */
    fun metadataFromMeta(data: ByteArray, into: MutableMap<String, String>) {
        val exprs = parseSexp(data)
        val before = into.size
        metadataFrom(exprs, into)
        // Bare (key "value") pairs.
        for (e in exprs) {
            if (e is List<*> && e.size >= 2 && e[0] is String && e[1] is String && e[0] != "metadata") {
                val k = (e[0] as String).lowercase()
                if (k !in into && (e[1] as String).isNotBlank()) into[k] = (e[1] as String).trim()
            }
        }
        if (into.size == before) {
            for (line in decodeUtf8(data, 0, data.size).text.lines()) {
                val t = line.trim()
                val sp = t.indexOfFirst { it == '\t' || it == ' ' }
                if (sp <= 0) continue
                val k = t.substring(0, sp).lowercase()
                val v = t.substring(sp + 1).trim().removeSurrounding("\"")
                if (v.isNotEmpty() && k !in into) into[k] = v
            }
        }
    }
}
