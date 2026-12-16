package io.github.zaryob.fumiha.djvu

import kotlin.math.roundToInt

/** Page geometry as displayed: [width]/[height] already include [rotation] (degrees clockwise). */
data class DjvuPageInfo(val width: Int, val height: Int, val dpi: Int, val rotation: Int)

data class DjvuText(val text: String, val words: List<DjvuWord>)

/** A word box in displayed page pixels, top-left origin; [start] is its char offset in [DjvuText.text]. */
data class DjvuWord(val text: String, val start: Int, val left: Int, val top: Int, val right: Int, val bottom: Int)

/** [page] is 1-based, or -1 when the link does not resolve to a page of this document. */
data class DjvuBookmark(val title: String, val page: Int, val depth: Int)

class DjvuFormatException(message: String) : Exception(message)

interface DjvuSource {
    val length: Long
    fun readAt(offset: Long, length: Int): ByteArray
    fun close() {}
}

class ByteArrayDjvuSource(private val bytes: ByteArray) : DjvuSource {
    override val length: Long get() = bytes.size.toLong()
    override fun readAt(offset: Long, length: Int): ByteArray {
        val start = offset.toInt()
        return bytes.copyOfRange(start, start + length)
    }
}

/**
 * A DjVu document (single page `FORM:DJVU`, photo `FORM:BM44`/`PM44`, or bundled `FORM:DJVM`),
 * decoded in pure Kotlin. Chunks are read from [source] on demand; the decoded layers of the two
 * most recently used pages are cached.
 */
class DjvuFile(private val source: DjvuSource) : AutoCloseable {
    private val fileLength = source.length

    private class Chunk(val id: String, val dataOffset: Long, val size: Int, val formType: String?)

    private inner class Component(
        val id: String,
        val name: String,
        val title: String,
        val type: Int,
        val formOffset: Long,
    ) {
        var formType: String = ""
        private var cached: List<Chunk>? = null
        val chunks: List<Chunk>
            get() = cached ?: run {
                val hdr = readBytes(formOffset, 12)
                if (ascii(hdr, 0) != "FORM") throw DjvuFormatException("Component $id is not a FORM")
                val size = u32(hdr, 4)
                formType = ascii(hdr, 8)
                val list = readChunks(formOffset + 12, minOf(fileLength, formOffset + 8 + size))
                cached = list
                list
            }
    }

    private val components: List<Component>
    private val pages: List<Component>
    private var topChunks: List<Chunk> = emptyList()

    /** Problems met while decoding layers; layers that fail are left out of the render. */
    val warnings = ArrayList<String>()

    private val layerCache = LruCacheMap<Int, PageLayers>(LAYER_CACHE)
    private val dictCache = LruCacheMap<Long, Jb2Dict>(DICT_CACHE)
    private val infoCache = HashMap<Int, DjvuPageInfo>()

    init {
        try {
            val head = readBytes(0, 16)
            var base = 0L
            if (ascii(head, 0) == "AT&T") base = 4
            if (ascii(head, base.toInt()) != "FORM") throw DjvuFormatException("Not a DjVu file")
            val hdr = readBytes(base, 12)
            val type = ascii(hdr, 8)
            when (type) {
                "DJVU", "BM44", "PM44" -> {
                    val c = Component("", "", "", TYPE_PAGE, base)
                    components = listOf(c)
                    pages = components
                }
                "DJVM" -> {
                    val size = u32(hdr, 4)
                    topChunks = readChunks(base + 12, minOf(fileLength, base + 8 + size))
                    components = parseDirm(topChunks)
                    pages = components.filter { it.type == TYPE_PAGE }
                }
                else -> throw DjvuFormatException("Unsupported DjVu form $type")
            }
        } catch (e: Throwable) {
            source.close()
            throw e
        }
    }

    val pageCount: Int get() = pages.size

    fun pageInfo(index: Int): DjvuPageInfo {
        infoCache[index]?.let { return it }
        val raw = rawInfo(index)
        val info = if (raw.rotation == 90 || raw.rotation == 270) raw.copy(width = raw.height, height = raw.width) else raw
        infoCache[index] = info
        return info
    }

    /** Unrotated geometry; rotation is clockwise degrees to apply for display. */
    private fun rawInfo(index: Int): DjvuPageInfo {
        val page = page(index)
        val chunks = page.chunks
        if (page.formType == "DJVU") {
            val c = chunks.firstOrNull { it.id == "INFO" } ?: throw DjvuFormatException("Page ${index + 1} has no INFO")
            val d = readBytes(c.dataOffset, minOf(c.size, 10))
            if (d.size < 4) throw DjvuFormatException("Short INFO")
            val w = u16(d, 0)
            val h = u16(d, 2)
            var dpi = if (d.size >= 8) (d[6].toInt() and 0xff) or ((d[7].toInt() and 0xff) shl 8) else 300
            if (dpi < 25 || dpi > 6000) dpi = 300
            val flags = if (d.size >= 10) d[9].toInt() and 0x07 else 1
            val rotation = when (flags) {
                6 -> 270 // 90 degrees counter-clockwise
                2 -> 180
                5 -> 90 // 90 degrees clockwise
                else -> 0
            }
            return DjvuPageInfo(w, h, dpi, rotation)
        }
        val c = chunks.firstOrNull { it.id == "BM44" || it.id == "PM44" } ?: throw DjvuFormatException("Empty photo page")
        val d = readBytes(c.dataOffset, minOf(c.size, 9))
        if (d.size < 8 || d[0].toInt() != 0) throw DjvuFormatException("Bad IW44 header")
        return DjvuPageInfo(u16(d, 4), u16(d, 6), 100, 0)
    }

    fun render(index: Int, scale: Float, left: Int, top: Int, outWidth: Int, outHeight: Int): IntArray {
        val layers = layers(index)
        val raw = rawInfo(index)
        if (raw.rotation == 0) return DjvuRenderer.render(layers, scale, left, top, outWidth, outHeight)
        val sw = maxOf(1, (raw.width * scale).roundToInt())
        val sh = maxOf(1, (raw.height * scale).roundToInt())
        val out = IntArray(outWidth * outHeight)
        when (raw.rotation) {
            90 -> { // D(X, Y) = U(Y, SH-1-X)
                val ux = top; val uy = sh - left - outWidth; val uw = outHeight; val uh = outWidth
                val u = DjvuRenderer.render(layers, scale, ux, uy, uw, uh)
                for (y in 0 until outHeight) for (x in 0 until outWidth) {
                    out[y * outWidth + x] = u[(sh - 1 - (left + x) - uy) * uw + (top + y - ux)]
                }
            }
            180 -> { // D(X, Y) = U(SW-1-X, SH-1-Y)
                val ux = sw - left - outWidth; val uy = sh - top - outHeight
                val u = DjvuRenderer.render(layers, scale, ux, uy, outWidth, outHeight)
                for (y in 0 until outHeight) for (x in 0 until outWidth) {
                    out[y * outWidth + x] = u[(outHeight - 1 - y) * outWidth + (outWidth - 1 - x)]
                }
            }
            else -> { // 270: D(X, Y) = U(SW-1-Y, X)
                val ux = sw - top - outHeight; val uy = left; val uw = outHeight; val uh = outWidth
                val u = DjvuRenderer.render(layers, scale, ux, uy, uw, uh)
                for (y in 0 until outHeight) for (x in 0 until outWidth) {
                    out[y * outWidth + x] = u[(left + x - uy) * uw + (sw - 1 - (top + y) - ux)]
                }
            }
        }
        return out
    }

    fun renderRgba(index: Int, width: Int, height: Int): ByteArray {
        val info = pageInfo(index)
        if (info.width <= 0 || width <= 0 || height <= 0) return ByteArray(0)
        val scale = width.toFloat() / info.width.toFloat()
        val pixels = render(index, scale, 0, 0, width, height)
        val rgba = ByteArray(pixels.size * 4)
        for (i in pixels.indices) {
            val c = pixels[i]
            val o = i * 4
            rgba[o] = ((c ushr 16) and 0xff).toByte()
            rgba[o + 1] = ((c ushr 8) and 0xff).toByte()
            rgba[o + 2] = (c and 0xff).toByte()
            rgba[o + 3] = 0xff.toByte()
        }
        return rgba
    }

    fun pageText(index: Int): DjvuText? {
        val raw = rawInfo(index)
        val chunks = gather(page(index))
        val c = chunks.firstOrNull { it.second.id == "TXTz" || it.second.id == "TXTa" }?.second ?: return null
        val bytes = readChunk(c)
        val data = if (c.id == "TXTz") Bzz.decode(bytes) else bytes
        val text = DjvuTextParser.parseText(data, raw.height) ?: return null
        if (raw.rotation == 0) return text
        val w = raw.width
        val h = raw.height
        return text.copy(words = text.words.map {
            when (raw.rotation) {
                90 -> it.copy(left = h - it.bottom, right = h - it.top, top = it.left, bottom = it.right)
                180 -> it.copy(left = w - it.right, right = w - it.left, top = h - it.bottom, bottom = h - it.top)
                else -> it.copy(left = it.top, right = it.bottom, top = w - it.right, bottom = w - it.left)
            }
        })
    }

    fun outline(): List<DjvuBookmark> {
        val navm = topChunks.firstOrNull { it.id == "NAVM" }
            ?: if (topChunks.isEmpty() && pages.isNotEmpty()) pages[0].chunks.firstOrNull { it.id == "NAVM" } else null
        navm ?: return emptyList()
        val entries = try {
            DjvuTextParser.parseNavm(Bzz.decode(readChunk(navm)))
        } catch (e: DjvuFormatException) {
            return emptyList()
        }
        return entries.map { (title, url, depth) -> DjvuBookmark(title, resolvePage(url), depth) }
    }

    private fun resolvePage(url: String): Int {
        if (!url.startsWith("#")) return -1
        val target = url.substring(1)
        target.toIntOrNull()?.let { return if (it in 1..pages.size) it else -1 }
        val i = pages.indexOfFirst { it.id == target || it.name == target || it.title == target }
        return if (i >= 0) i + 1 else -1
    }

    fun metadata(): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        val sources = ArrayList<Chunk>()
        for (c in components) if (c.type == TYPE_SHARED_ANNO) sources.addAll(safeChunks(c))
        if (pages.isNotEmpty()) sources.addAll(gather(pages[0]).map { it.second })
        sources.addAll(topChunks)
        for (c in sources) {
            try {
                when (c.id) {
                    "ANTa" -> DjvuTextParser.metadataFrom(DjvuTextParser.parseSexp(readChunk(c)), out)
                    "ANTz" -> DjvuTextParser.metadataFrom(DjvuTextParser.parseSexp(Bzz.decode(readChunk(c))), out)
                    "METa" -> DjvuTextParser.metadataFromMeta(readChunk(c), out)
                    "METz" -> DjvuTextParser.metadataFromMeta(Bzz.decode(readChunk(c)), out)
                }
            } catch (e: DjvuFormatException) {
                warnings.add("metadata: ${e.message}")
            }
        }
        return out
    }

    override fun close() {
        layerCache.clear()
        dictCache.clear()
        source.close()
    }

    // ---- layer decoding ------------------------------------------------------------------

    fun layers(index: Int): PageLayers {
        layerCache[index]?.let { return it }
        val l = decodeLayers(index)
        layerCache[index] = l
        return l
    }

    private fun decodeLayers(index: Int): PageLayers {
        val raw = rawInfo(index)
        val page = page(index)
        val w = raw.width
        val h = raw.height
        val all = gather(page)
        val own = page.chunks
        if (page.formType != "DJVU") {
            val iw = Iw44Decoder()
            for (c in own) if (c.id == "BM44" || c.id == "PM44") feed(iw, c)
            val bg = if (iw.isEmpty) null else Plane.forPage(iw.width, iw.height, iw.toPlane(), w, h)
            return PageLayers(w, h, null, bg, null, 0)
        }
        var mask: Mask? = null
        var fg: Plane? = null
        var fgColor = 0
        var hasPalette = false
        val sjbz = own.firstOrNull { it.id == "Sjbz" }
        if (sjbz != null) {
            try {
                val data = readChunk(sjbz)
                val img = Jb2Decoder(data, 0, data.size) { sharedDict(page, all) }.decodeImage()
                var colors: IntArray? = null
                var colorData: IntArray? = null
                own.firstOrNull { it.id == "FGbz" }?.let { c ->
                    try {
                        val pal = parsePalette(readChunk(c))
                        colors = pal.first; colorData = pal.second
                    } catch (e: DjvuFormatException) {
                        warnings.add("page ${index + 1} FGbz: ${e.message}")
                    }
                }
                val cols = colors
                hasPalette = cols != null && cols.isNotEmpty()
                val cdata = colorData
                val distinct = cols?.let { c -> if (cdata == null) c.take(1).toSet() else cdata.map { c.getOrElse(it) { 0 } }.toSet() }
                val multi = cols != null && distinct != null && distinct.size > 1
                if (cols != null && !multi) fgColor = distinct?.firstOrNull() ?: cols.firstOrNull() ?: 0
                val paintPlane = if (multi) PalettePainter(w, h) else null
                mask = buildMask(img, w, h, paintPlane, cols, colorData)
                if (paintPlane != null) fg = paintPlane.finish()
            } catch (e: DjvuFormatException) {
                warnings.add("page ${index + 1} Sjbz: ${e.message}")
            }
        } else if (own.any { it.id == "Smmr" }) {
            warnings.add("page ${index + 1}: Smmr (G4) masks are not supported")
        }
        if (fg == null && !hasPalette) {
            val iw = Iw44Decoder()
            for (c in own) if (c.id == "FG44") feed(iw, c)
            if (!iw.isEmpty) fg = Plane.forPage(iw.width, iw.height, iw.toPlane(), w, h)
        }
        val iw = Iw44Decoder()
        for (c in own) if (c.id == "BG44") feed(iw, c)
        val bg = if (iw.isEmpty) null else Plane.forPage(iw.width, iw.height, iw.toPlane(), w, h)
        return PageLayers(w, h, mask, bg, if (mask != null) fg else null, fgColor)
    }

    private fun feed(iw: Iw44Decoder, c: Chunk) {
        try {
            val d = readChunk(c)
            iw.decodeChunk(d, 0, d.size)
        } catch (e: DjvuFormatException) {
            warnings.add("${c.id}: ${e.message}")
        }
    }

    /** Paints palette colours at quarter resolution so the compositor can look them up. */
    private class PalettePainter(val pageW: Int, val pageH: Int) {
        val w = (pageW + 3) / 4
        val h = (pageH + 3) / 4
        val rgb = IntArray(w * h) { -1 }

        fun paint(x: Int, y: Int, color: Int) {
            rgb[(y shr 2) * w + (x shr 2)] = color and 0xffffff
        }

        fun finish(): Plane {
            // Grow painted cells into their unpainted neighbours so sampling never misses ink.
            repeat(3) {
                val src = rgb.copyOf()
                for (y in 0 until h) for (x in 0 until w) {
                    val i = y * w + x
                    if (src[i] != -1) continue
                    var v = -1
                    if (x > 0 && src[i - 1] != -1) v = src[i - 1]
                    else if (x + 1 < w && src[i + 1] != -1) v = src[i + 1]
                    else if (y > 0 && src[i - w] != -1) v = src[i - w]
                    else if (y + 1 < h && src[i + w] != -1) v = src[i + w]
                    rgb[i] = v
                }
            }
            for (i in rgb.indices) if (rgb[i] == -1) rgb[i] = 0
            return Plane(w, h, rgb, 4, 0.0)
        }
    }

    private fun buildMask(
        img: Jb2Image, w: Int, h: Int,
        painter: PalettePainter?, colors: IntArray?, colorData: IntArray?,
    ): Mask {
        val mask = Mask(w, h)
        val blits = img.blits
        for (bi in 0 until img.blitCount) {
            val shape = img.shapes.getOrNull(blits[bi * 3]) ?: continue
            val left = blits[bi * 3 + 1]
            val bottom = blits[bi * 3 + 2]
            val color = if (painter != null && colors != null) {
                val ci = if (colorData != null) colorData.getOrElse(bi) { 0 } else 0
                colors.getOrElse(ci) { 0 }
            } else 0
            val sw = shape.w
            val bits = shape.bits
            for (r in 0 until shape.h) {
                val y = h - 1 - (bottom + r)
                if (y < 0 || y >= h) continue
                val ro = r * sw
                var c = 0
                if (left < 0) c = -left
                val cEnd = minOf(sw, w - left)
                while (c < cEnd) {
                    if (bits[ro + c].toInt() != 0) {
                        val x = left + c
                        mask.set(x, y)
                        painter?.paint(x, y, color)
                    }
                    c++
                }
            }
        }
        return mask
    }

    /** Returns (0xRRGGBB colours, per-blit colour indices or null). */
    private fun parsePalette(d: ByteArray): Pair<IntArray, IntArray?> {
        if (d.size < 3) throw DjvuFormatException("short FGbz")
        val version = d[0].toInt() and 0xff
        if ((version and 0x7f) != 0) throw DjvuFormatException("unsupported FGbz version")
        val n = u16(d, 1)
        if (d.size < 3 + n * 3) throw DjvuFormatException("short FGbz palette")
        val colors = IntArray(n) {
            val b = d[3 + it * 3].toInt() and 0xff
            val g = d[4 + it * 3].toInt() and 0xff
            val r = d[5 + it * 3].toInt() and 0xff
            (r shl 16) or (g shl 8) or b
        }
        var data: IntArray? = null
        val p = 3 + n * 3
        if (version and 0x80 != 0 && d.size >= p + 3) {
            val count = ((d[p].toInt() and 0xff) shl 16) or ((d[p + 1].toInt() and 0xff) shl 8) or (d[p + 2].toInt() and 0xff)
            val z = Bzz.decode(d, p + 3, d.size - p - 3)
            val m = minOf(count, z.size / 2)
            data = IntArray(m) { u16(z, it * 2) }
        }
        return colors to data
    }

    /** The shared shape dictionary of a page: its own Djbz, or the first one it includes. */
    private fun sharedDict(page: Component, all: List<Pair<Component, Chunk>>): Jb2Dict? {
        val (owner, chunk) = all.firstOrNull { it.second.id == "Djbz" } ?: return null
        dictCache[chunk.dataOffset]?.let { return it }
        val data = readChunk(chunk)
        val ownerAll = if (owner === page) all else gather(owner)
        val dict = Jb2Decoder(data, 0, data.size) {
            // A dictionary may itself inherit from another included dictionary.
            val nested = ownerAll.firstOrNull { it.second.id == "Djbz" && it.second !== chunk }
            nested?.let { n -> sharedDict(n.first, gather(n.first)) }
        }.decodeDict()
        dictCache[chunk.dataOffset] = dict
        return dict
    }

    // ---- container -----------------------------------------------------------------------

    private fun page(index: Int): Component {
        if (index < 0 || index >= pages.size) throw IndexOutOfBoundsException("page $index of ${pages.size}")
        val p = pages[index]
        p.chunks // loads formType
        return p
    }

    private fun safeChunks(c: Component): List<Chunk> = try { c.chunks } catch (e: Exception) { emptyList() }

    /** The chunks of a component followed by those of every component it INCLudes (recursively). */
    private fun gather(c: Component): List<Pair<Component, Chunk>> {
        val out = ArrayList<Pair<Component, Chunk>>()
        val seen = HashSet<Component>()
        fun walk(comp: Component, depth: Int) {
            if (!seen.add(comp) || depth > 8) return
            val chunks = safeChunks(comp)
            for (ch in chunks) out.add(comp to ch)
            for (ch in chunks) {
                if (ch.id != "INCL") continue
                val id = readChunk(ch).decodeToString().trim { it <= ' ' }
                val inc = components.firstOrNull { it.id == id } ?: components.firstOrNull { it.name == id } ?: continue
                walk(inc, depth + 1)
            }
        }
        walk(c, 0)
        return out
    }

    private fun parseDirm(top: List<Chunk>): List<Component> {
        val dirm = top.firstOrNull { it.id == "DIRM" } ?: throw DjvuFormatException("DJVM without DIRM")
        val d = readChunk(dirm)
        if (d.size < 3) throw DjvuFormatException("short DIRM")
        val flags = d[0].toInt() and 0xff
        if (flags and 0x80 == 0) throw DjvuFormatException("Indirect (non-bundled) DjVu documents are not supported")
        val version = flags and 0x7f
        val n = u16(d, 1)
        if (d.size < 3 + 4 * n) throw DjvuFormatException("short DIRM offsets")
        val offsets = LongArray(n) { u32(d, 3 + it * 4).toLong() }
        val z = Bzz.decode(d, 3 + 4 * n, d.size - 3 - 4 * n)
        var p = 0
        fun need(k: Int) { if (p + k > z.size) throw DjvuFormatException("short DIRM directory") }
        need(n * 3)
        p += n * 3 // sizes, not needed: each FORM header carries its own
        need(n)
        val fileFlags = IntArray(n) { z[p + it].toInt() and 0xff }
        p += n
        fun cstr(): String {
            val s = p
            while (p < z.size && z[p].toInt() != 0) p++
            val str = z.decodeToString(s, p)
            if (p < z.size) p++
            return str
        }
        val forms = top.filter { it.id == "FORM" }
        val list = ArrayList<Component>(n)
        for (i in 0 until n) {
            val f = fileFlags[i]
            val id = cstr()
            val name = if (version == 0 || f and 0x80 != 0) cstr() else id
            val title = if (version == 0 || f and 0x40 != 0) cstr() else id
            val type = if (version == 0) (if (f and 1 != 0) TYPE_PAGE else TYPE_INCLUDE) else f and 0x3f
            var off = offsets[i]
            if (!isForm(off)) {
                off = when {
                    isForm(off + 4) -> off + 4
                    i < forms.size -> forms[i].dataOffset - 8
                    else -> throw DjvuFormatException("DIRM offset of $id is invalid")
                }
            }
            list.add(Component(id, name.ifEmpty { id }, title.ifEmpty { id }, type, off))
        }
        return list
    }

    private fun isForm(off: Long): Boolean {
        if (off < 0 || off + 12 > fileLength) return false
        return ascii(readBytes(off, 4), 0) == "FORM"
    }

    private fun readChunks(start: Long, end: Long): List<Chunk> {
        val out = ArrayList<Chunk>()
        var p = start
        while (p + 8 <= end) {
            val h = readBytes(p, 12.coerceAtMost((end - p).toInt()))
            val id = ascii(h, 0)
            val size = u32(h, 4)
            if (size < 0) throw DjvuFormatException("bad chunk size")
            val data = p + 8
            val formType = if (id == "FORM" && h.size >= 12) ascii(h, 8) else null
            out.add(Chunk(id, data, minOf(size.toLong(), end - data).toInt(), formType))
            p = data + size
            if (p and 1L != 0L) p++
        }
        return out
    }

    private fun readChunk(c: Chunk): ByteArray = readBytes(c.dataOffset, c.size)

    private fun readBytes(off: Long, len: Int): ByteArray {
        if (off < 0 || len < 0 || off + len > fileLength) throw DjvuFormatException("Chunk outside the file")
        return source.readAt(off, len)
    }

    private companion object {
        const val TYPE_INCLUDE = 0
        const val TYPE_PAGE = 1
        const val TYPE_SHARED_ANNO = 3
        const val LAYER_CACHE = 2
        const val DICT_CACHE = 4

        fun ascii(b: ByteArray, off: Int): String =
            if (b.size < off + 4) "" else CharArray(4) { (b[off + it].toInt() and 0xff).toChar() }.concatToString()

        fun u16(b: ByteArray, off: Int): Int = ((b[off].toInt() and 0xff) shl 8) or (b[off + 1].toInt() and 0xff)

        fun u32(b: ByteArray, off: Int): Int =
            ((b[off].toInt() and 0xff) shl 24) or ((b[off + 1].toInt() and 0xff) shl 16) or
                ((b[off + 2].toInt() and 0xff) shl 8) or (b[off + 3].toInt() and 0xff)
    }
}

private class LruCacheMap<K, V>(private val maxSize: Int) {
    private val entries = mutableListOf<Pair<K, V>>()

    operator fun get(key: K): V? {
        val idx = entries.indexOfFirst { it.first == key }
        if (idx < 0) return null
        val item = entries.removeAt(idx)
        entries.add(item)
        return item.second
    }

    operator fun set(key: K, value: V) {
        val idx = entries.indexOfFirst { it.first == key }
        if (idx >= 0) entries.removeAt(idx)
        entries.add(key to value)
        if (entries.size > maxSize) entries.removeAt(0)
    }

    fun clear() = entries.clear()
}
