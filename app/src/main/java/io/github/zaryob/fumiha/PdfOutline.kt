package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.data.decodePdfText
import io.github.zaryob.fumiha.engine.DocumentChapter
import io.github.zaryob.fumiha.prototype.data.isPageIndexOutline
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.Inflater

/** One bookmark of a PDF: its title, the page it opens (0 when it names none) and how deep it is nested. */
internal data class PdfOutlineEntry(val title: String, val page: Int, val level: Int)

/** Reads up to [length] bytes of the file from [position]; fewer only at the end of the file. */
internal fun interface PdfBytes {
    fun read(position: Long, length: Int): ByteArray
}

/**
 * The bookmarks of a PDF, in reading order. Android's renderer draws pages but does not give the
 * outline, so the file's own structure is read here: the cross-reference table or stream, objects
 * packed in object streams, the page tree, and destinations given by name.
 *
 * An encrypted file, a damaged one, or one that takes longer than [budgetMillis] gives no
 * bookmarks rather than wrong ones; the book opens all the same.
 */
internal fun readPdfOutline(size: Long, bytes: PdfBytes, budgetMillis: Long = 2_500): List<PdfOutlineEntry> = try {
    PdfStructure(size, bytes, System.nanoTime() + budgetMillis * 1_000_000).outline()
} catch (_: Exception) {
    emptyList()
} catch (_: StackOverflowError) {
    emptyList()
} catch (_: OutOfMemoryError) {
    emptyList()
}

/** What a PDF says of itself beyond its pages: its bookmarks, and whether it is read towards the left. */
internal class PdfBookStructure(val outline: List<PdfOutlineEntry> = emptyList(), val rightToLeft: Boolean = false)

/**
 * The bookmarks of a PDF as [readPdfOutline] gives them, together with the reading direction its
 * viewer preferences ask for. Either is left at its default when it cannot be read.
 */
internal fun readPdfStructure(size: Long, bytes: PdfBytes, budgetMillis: Long = 2_500): PdfBookStructure {
    val structure = PdfStructure(size, bytes, System.nanoTime() + budgetMillis * 1_000_000)
    fun <T> read(fallback: T, part: () -> T) = try {
        part()
    } catch (_: Exception) {
        fallback
    } catch (_: StackOverflowError) {
        fallback
    } catch (_: OutOfMemoryError) {
        fallback
    }
    val rightToLeft = read(false) { structure.rightToLeft() }
    return PdfBookStructure(read(emptyList()) { structure.outline() }, rightToLeft)
}

/**
 * The bookmarks as the reader's chapters. Only the top of the tree is taken, since the chapter list
 * is flat and a technical book's every subsection would bury its chapters; a tree whose top is a
 * single entry (the book's own title) is opened one level further.
 */
internal fun pdfChapters(entries: List<PdfOutlineEntry>, pages: Int): List<DocumentChapter> {
    val usable = entries.usable(pages)
    if (usable.isEmpty() || usable.isPageIndex(pages)) return emptyList()
    val level = usable.chapterLevel()
    return usable.filter { it.level <= level }
        .map { DocumentChapter(it.heading(), it.page) }
        .distinctBy { it.page }
        .sortedBy { it.page }
}

/**
 * The table of contents to list: the chapters with the headings nested under them, in the file's
 * own order, down to [PDF_SECTION_DEPTH] levels below a chapter. Empty when the bookmarks hold
 * nothing below the chapters, since the chapters alone are then the whole list.
 */
internal fun pdfSections(entries: List<PdfOutlineEntry>, pages: Int): List<DocumentChapter> {
    val usable = entries.usable(pages)
    if (usable.isEmpty() || usable.isPageIndex(pages)) return emptyList()
    val level = usable.chapterLevel()
    val listed = usable.filter { it.level <= level + PDF_SECTION_DEPTH }
    if (listed.none { it.level > level }) return emptyList()
    return listed.map { DocumentChapter(it.heading(), it.page, (it.level - level).coerceAtLeast(0)) }
}

private const val PDF_SECTION_DEPTH = 2

private fun List<PdfOutlineEntry>.usable(pages: Int) = filter { it.page in 1..pages && it.title.isNotBlank() }

/** Whether these bookmarks label every page rather than naming chapters; such a book has no chapters. */
private fun List<PdfOutlineEntry>.isPageIndex(pages: Int): Boolean =
    isPageIndexOutline(map { DocumentChapter(it.heading(), it.page, it.level) }, pages)

private fun List<PdfOutlineEntry>.chapterLevel(): Int {
    val deepest = maxOf { it.level }
    var level = minOf { it.level }
    while (level < deepest && count { it.level <= level } < 2) level++
    return level
}

private fun PdfOutlineEntry.heading() = title.trim().replace(Regex("\\s+"), " ").take(160)

private class PdfRef(val number: Int)
private class PdfName(val value: String)
private class PdfString(val bytes: ByteArray)

/** Thrown when a value runs past the bytes read so far, so the read is tried again with more of the file. */
private class NeedMoreBytes : RuntimeException() {
    override fun fillInStackTrace(): Throwable = this
}

private const val MAX_OUTLINE_ENTRIES = 5_000
private const val MAX_OUTLINE_DEPTH = 12
private const val MAX_PAGES = 200_000
private const val MAX_NAMED_DESTINATIONS = 100_000
private const val MAX_STREAM_BYTES = 64 * 1024 * 1024
private val READ_WINDOWS = intArrayOf(4 * 1024, 64 * 1024, 1024 * 1024, 16 * 1024 * 1024)

private class PdfStructure(private val size: Long, private val bytes: PdfBytes, private val deadline: Long) {
    private val offsets = HashMap<Int, Long>()
    private val packed = HashMap<Int, Int>()
    private val trailer = HashMap<String, Any?>()
    private val objects = HashMap<Int, Any?>()
    private val objectStreams = HashMap<Int, Pair<ByteArray, Map<Int, Int>>>()

    private var mapped = false

    /** Whether the viewer preferences set the pages out from right to left. */
    fun rightToLeft(): Boolean {
        readCrossReferences()
        val preferences = dict(dict(trailer["Root"])?.get("ViewerPreferences")) ?: return false
        return (preferences["Direction"] as? PdfName)?.value == "R2L"
    }

    fun outline(): List<PdfOutlineEntry> {
        readCrossReferences()
        if (trailer["Encrypt"] != null) return emptyList()
        val catalog = dict(trailer["Root"]) ?: return emptyList()
        val first = dict(catalog["Outlines"])?.get("First") ?: return emptyList()
        val items = ArrayList<Triple<String, Any?, Int>>()
        collect(first, 0, HashSet(), items)
        if (items.isEmpty()) return emptyList()
        val pageOf = pageNumbers(catalog)
        val named by lazy { namedDestinations(catalog) }
        return items.map { (title, target, level) ->
            PdfOutlineEntry(title, destinationPage(target, pageOf) { named[it] }, level)
        }
    }

    private fun checkTime() {
        if (System.nanoTime() > deadline) throw IOException("PDF outline took too long")
    }

    // Cross-references

    private fun readCrossReferences() {
        if (mapped) return
        mapCrossReferences()
        mapped = true
    }

    private fun mapCrossReferences() {
        val tailStart = (size - 2048).coerceAtLeast(0)
        val tail = String(bytes.read(tailStart, (size - tailStart).toInt()), Charsets.ISO_8859_1)
        val marker = tail.lastIndexOf("startxref")
        if (marker < 0) throw IOException("No startxref")
        var next: Long? = tail.substring(marker + 9).trim().takeWhile { it.isDigit() }.toLongOrNull()
        val seen = HashSet<Long>()
        while (next != null && next in 0 until size && seen.add(next) && seen.size <= 64) {
            checkTime()
            val section = crossReferenceSection(next)
            for ((key, value) in section) trailer.putIfAbsent(key, value)
            // A hybrid file keeps its packed objects in a stream the classic table points to.
            (section["XRefStm"] as? Double)?.toLong()?.takeIf { it in 0 until size && seen.add(it) }?.let(::crossReferenceSection)
            next = (section["Prev"] as? Double)?.toLong()
        }
        if (trailer["Root"] == null) throw IOException("No catalog")
    }

    private fun crossReferenceSection(offset: Long): Map<String, Any?> = withWindow(offset) { lexer ->
        lexer.skipSpace()
        if (lexer.takeKeyword("xref")) classicTable(lexer) else crossReferenceStream(offset)
    }

    private fun classicTable(lexer: PdfLexer): Map<String, Any?> {
        while (true) {
            lexer.skipSpace()
            if (lexer.takeKeyword("trailer")) break
            val start = lexer.integer()
            val count = lexer.integer()
            for (index in 0 until count) {
                val offset = lexer.long()
                lexer.integer()
                lexer.skipSpace()
                val inUse = lexer.takeKeyword("n")
                if (!inUse) lexer.takeKeyword("f")
                val number = start + index
                if (inUse && offset > 0 && number !in offsets && number !in packed) offsets[number] = offset
            }
        }
        @Suppress("UNCHECKED_CAST")
        return lexer.value() as? Map<String, Any?> ?: throw IOException("No trailer")
    }

    private fun crossReferenceStream(offset: Long): Map<String, Any?> {
        val (header, data) = streamObjectAt(offset)
        if ((header["Type"] as? PdfName)?.value != "XRef") throw IOException("Not a cross-reference stream")
        val widths = (header["W"] as? List<*>)?.map { (it as? Double)?.toInt() ?: 0 } ?: throw IOException("No widths")
        if (widths.size < 3 || widths.any { it !in 0..8 }) throw IOException("Bad widths")
        val total = (header["Size"] as? Double)?.toInt() ?: 0
        val ranges = (header["Index"] as? List<*>)?.map { (it as? Double)?.toInt() ?: 0 } ?: listOf(0, total)
        val row = widths.sum()
        if (row == 0) return header
        var at = 0
        fun field(width: Int): Long {
            var value = 0L
            repeat(width) { value = (value shl 8) or (data[at++].toLong() and 0xff) }
            return value
        }
        for (range in ranges.chunked(2)) {
            if (range.size < 2) break
            for (index in 0 until range[1]) {
                if (at + row > data.size) return header
                val type = if (widths[0] == 0) 1L else field(widths[0])
                val second = field(widths[1])
                field(widths[2])
                val number = range[0] + index
                if (number in offsets || number in packed) continue
                when (type) {
                    1L -> if (second > 0) offsets[number] = second
                    2L -> packed[number] = second.toInt()
                }
            }
        }
        return header
    }

    // Objects

    /** Parses from [offset] with a growing window of the file, until the value fits in it. */
    private fun <T> withWindow(offset: Long, parse: (PdfLexer) -> T): T {
        for (window in READ_WINDOWS) {
            checkTime()
            val data = bytes.read(offset, window)
            val complete = data.size < window || offset + data.size >= size
            try {
                return parse(PdfLexer(data, complete))
            } catch (_: NeedMoreBytes) {
                if (complete) break
            }
        }
        throw IOException("PDF object does not end")
    }

    /** The object at [offset], and where its stream's bytes begin when it has one. */
    private fun objectAt(offset: Long): Pair<Any?, Long?> = withWindow(offset) { lexer ->
        lexer.integer()
        lexer.integer()
        lexer.skipSpace()
        if (!lexer.takeKeyword("obj")) throw IOException("No object at offset")
        val value = lexer.value()
        lexer.skipSpace()
        val stream = if (lexer.takeKeyword("stream")) offset + lexer.afterStreamKeyword() else null
        value to stream
    }

    private fun streamObjectAt(offset: Long): Pair<Map<String, Any?>, ByteArray> {
        val (value, start) = objectAt(offset)
        @Suppress("UNCHECKED_CAST")
        val header = value as? Map<String, Any?> ?: throw IOException("Stream without a dictionary")
        val length = (resolve(header["Length"]) as? Double)?.toInt() ?: throw IOException("Stream without a length")
        if (start == null || length !in 0..MAX_STREAM_BYTES) throw IOException("Bad stream")
        val raw = bytes.read(start, length)
        if (raw.size < length) throw IOException("Stream cut short")
        return header to decodeStream(header, raw)
    }

    private fun decodeStream(header: Map<String, Any?>, raw: ByteArray): ByteArray {
        val filters = when (val filter = resolve(header["Filter"])) {
            null -> emptyList()
            is PdfName -> listOf(filter.value)
            is List<*> -> filter.map { (resolve(it) as? PdfName)?.value ?: throw IOException("Bad filter") }
            else -> throw IOException("Bad filter")
        }
        if (filters.isEmpty()) return raw
        if (filters != listOf("FlateDecode")) throw IOException("Unsupported filter")
        val inflater = Inflater()
        val inflated = try {
            inflater.setInput(raw)
            val out = ByteArrayOutputStream(raw.size * 3)
            val chunk = ByteArray(16 * 1024)
            while (!inflater.finished()) {
                val read = inflater.inflate(chunk)
                if (read == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
                out.write(chunk, 0, read)
                if (out.size() > MAX_STREAM_BYTES) throw IOException("Stream too large")
            }
            out.toByteArray()
        } finally {
            inflater.end()
        }
        val parameters = when (val parms = resolve(header["DecodeParms"])) {
            is Map<*, *> -> parms
            is List<*> -> resolve(parms.firstOrNull()) as? Map<*, *>
            else -> null
        }
        val predictor = (parameters?.get("Predictor") as? Double)?.toInt() ?: 1
        if (predictor < 10) return inflated
        val columns = (parameters?.get("Columns") as? Double)?.toInt()?.takeIf { it > 0 } ?: 1
        return undoPngPredictor(inflated, columns)
    }

    /** PNG row filters over one-byte samples, as cross-reference streams are written. */
    private fun undoPngPredictor(data: ByteArray, columns: Int): ByteArray {
        val rows = data.size / (columns + 1)
        val out = ByteArray(rows * columns)
        for (row in 0 until rows) {
            val source = row * (columns + 1)
            val target = row * columns
            val filter = data[source].toInt()
            for (column in 0 until columns) {
                val value = data[source + 1 + column].toInt() and 0xff
                val left = if (column > 0) out[target + column - 1].toInt() and 0xff else 0
                val up = if (row > 0) out[target - columns + column].toInt() and 0xff else 0
                val upLeft = if (row > 0 && column > 0) out[target - columns + column - 1].toInt() and 0xff else 0
                val predicted = when (filter) {
                    1 -> left
                    2 -> up
                    3 -> (left + up) / 2
                    4 -> {
                        val estimate = left + up - upLeft
                        val toLeft = kotlin.math.abs(estimate - left)
                        val toUp = kotlin.math.abs(estimate - up)
                        val toUpLeft = kotlin.math.abs(estimate - upLeft)
                        if (toLeft <= toUp && toLeft <= toUpLeft) left else if (toUp <= toUpLeft) up else upLeft
                    }
                    else -> 0
                }
                out[target + column] = (value + predicted).toByte()
            }
        }
        return out
    }

    private fun load(number: Int): Any? {
        if (objects.containsKey(number)) return objects[number]
        checkTime()
        val value = when {
            number in offsets -> objectAt(offsets.getValue(number)).first
            number in packed -> packedObject(packed.getValue(number), number)
            else -> null
        }
        if (objects.size < 400_000) objects[number] = value
        return value
    }

    private fun packedObject(stream: Int, number: Int): Any? {
        val (data, index) = objectStreams.getOrPut(stream) {
            val offset = offsets[stream] ?: throw IOException("Object stream missing")
            val (header, data) = streamObjectAt(offset)
            val count = (header["N"] as? Double)?.toInt() ?: 0
            val first = (header["First"] as? Double)?.toInt() ?: 0
            val lexer = PdfLexer(data, complete = true)
            val index = HashMap<Int, Int>(count * 2)
            repeat(count) {
                val member = lexer.integer()
                index[member] = first + lexer.integer()
            }
            if (objectStreams.size >= 64) objectStreams.clear()
            data to index
        }
        val at = index[number] ?: return null
        return PdfLexer(data, complete = true, start = at).value()
    }

    private fun resolve(value: Any?): Any? {
        var current = value
        var hops = 0
        while (current is PdfRef && hops++ < 16) current = load(current.number)
        return if (current is PdfRef) null else current
    }

    @Suppress("UNCHECKED_CAST")
    private fun dict(value: Any?): Map<String, Any?>? = resolve(value) as? Map<String, Any?>

    // Outline

    private fun collect(first: Any?, level: Int, seen: HashSet<Int>, out: MutableList<Triple<String, Any?, Int>>) {
        var current = first
        while (current is PdfRef && seen.add(current.number) && out.size < MAX_OUTLINE_ENTRIES) {
            checkTime()
            val item = dict(current) ?: return
            val title = (resolve(item["Title"]) as? PdfString)?.let { decodePdfText(it.bytes) }.orEmpty()
            val action = dict(item["A"])
            val target = item["Dest"] ?: action?.takeIf { (it["S"] as? PdfName)?.value == "GoTo" }?.get("D")
            out += Triple(title, target, level)
            if (level < MAX_OUTLINE_DEPTH) collect(item["First"], level + 1, seen, out)
            current = item["Next"]
        }
    }

    private fun destinationPage(target: Any?, pageOf: Map<Int, Int>, named: (String) -> Any?): Int {
        var destination = target
        if (destination is PdfRef) destination = resolve(destination)
        if (destination is PdfName) destination = resolve(named(destination.value))
        if (destination is PdfString) destination = resolve(named(String(destination.bytes, Charsets.ISO_8859_1)))
        if (destination is Map<*, *>) destination = resolve(destination["D"])
        val page = (destination as? List<*>)?.firstOrNull() ?: return 0
        return when (page) {
            is PdfRef -> pageOf[page.number] ?: 0
            is Double -> page.toInt() + 1
            else -> 0
        }
    }

    /** Each page object's number in the book, from walking the page tree in order. */
    private fun pageNumbers(catalog: Map<String, Any?>): Map<Int, Int> {
        val pageOf = HashMap<Int, Int>()
        val seen = HashSet<Int>()
        val stack = ArrayDeque<Any?>()
        stack.addLast(catalog["Pages"])
        while (stack.isNotEmpty() && pageOf.size < MAX_PAGES) {
            checkTime()
            val reference = stack.removeLast() as? PdfRef ?: continue
            if (!seen.add(reference.number)) continue
            val node = dict(reference) ?: continue
            val kids = resolve(node["Kids"]) as? List<*>
            if (kids != null) for (kid in kids.asReversed()) stack.addLast(kid)
            else pageOf[reference.number] = pageOf.size + 1
        }
        return pageOf
    }

    /** Destinations by name: the catalog's own dictionary of them, and the name tree newer files use. */
    private fun namedDestinations(catalog: Map<String, Any?>): Map<String, Any?> {
        val named = HashMap<String, Any?>()
        dict(catalog["Dests"])?.let { named.putAll(it) }
        val seen = HashSet<Int>()
        val stack = ArrayDeque<Any?>()
        stack.addLast(dict(catalog["Names"])?.get("Dests"))
        while (stack.isNotEmpty() && named.size < MAX_NAMED_DESTINATIONS) {
            checkTime()
            val entry = stack.removeLast()
            if (entry is PdfRef && !seen.add(entry.number)) continue
            val node = dict(entry) ?: continue
            (resolve(node["Kids"]) as? List<*>)?.forEach { stack.addLast(it) }
            (resolve(node["Names"]) as? List<*>)?.chunked(2)?.forEach { pair ->
                val key = resolve(pair.getOrNull(0)) as? PdfString
                if (key != null && pair.size == 2) named.putIfAbsent(String(key.bytes, Charsets.ISO_8859_1), pair[1])
            }
        }
        return named
    }
}

/** Reads PDF syntax from [data]; [complete] says the bytes run to the end of what there is to read. */
private class PdfLexer(private val data: ByteArray, private val complete: Boolean, start: Int = 0) {
    private var at = start

    private fun peek(offset: Int = 0): Int {
        val index = at + offset
        if (index < data.size) return data[index].toInt() and 0xff
        if (complete) return -1
        throw NeedMoreBytes()
    }

    private fun isSpace(byte: Int) = byte == 0 || byte == 9 || byte == 10 || byte == 12 || byte == 13 || byte == 32
    private fun isDelimiter(byte: Int) = byte == -1 || isSpace(byte) || byte.toChar() in "()<>[]{}/%"

    fun skipSpace() {
        while (true) {
            val byte = peek()
            when {
                byte == '%'.code -> while (peek() != -1 && peek() != 10 && peek() != 13) at++
                byte != -1 && isSpace(byte) -> at++
                else -> return
            }
        }
    }

    /** Takes [word] when it is next and stands alone; otherwise leaves the position where it was. */
    fun takeKeyword(word: String): Boolean {
        for (index in word.indices) if (peek(index) != word[index].code) return false
        if (!isDelimiter(peek(word.length))) return false
        at += word.length
        return true
    }

    /** With `stream` just taken: the position of the first byte of the stream's data. */
    fun afterStreamKeyword(): Int {
        if (peek() == 13) at++
        if (peek() == 10) at++
        return at
    }

    fun long(): Long {
        skipSpace()
        val begin = at
        if (peek() == '+'.code || peek() == '-'.code) at++
        while (peek() in '0'.code..'9'.code) at++
        if (at == begin) throw IOException("Number expected")
        return String(data, begin, at - begin, Charsets.ISO_8859_1).toLongOrNull() ?: throw IOException("Bad number")
    }

    fun integer(): Int = long().toInt()

    fun value(depth: Int = 0): Any? {
        if (depth > 64) throw IOException("PDF value nested too deep")
        skipSpace()
        val byte = peek()
        return when {
            byte == -1 -> throw IOException("PDF value expected")
            byte == '<'.code && peek(1) == '<'.code -> {
                at += 2
                val map = LinkedHashMap<String, Any?>()
                while (true) {
                    skipSpace()
                    if (peek() == '>'.code && peek(1) == '>'.code) {
                        at += 2
                        break
                    }
                    if (peek() != '/'.code) throw IOException("Dictionary key expected")
                    val key = name()
                    map[key] = value(depth + 1)
                }
                map
            }
            byte == '<'.code -> hexString()
            byte == '('.code -> literalString()
            byte == '/'.code -> PdfName(name())
            byte == '['.code -> {
                at++
                val list = ArrayList<Any?>()
                while (true) {
                    skipSpace()
                    if (peek() == ']'.code) {
                        at++
                        break
                    }
                    list += value(depth + 1)
                }
                list
            }
            byte == '+'.code || byte == '-'.code || byte == '.'.code || byte in '0'.code..'9'.code -> numberOrReference()
            takeKeyword("true") -> true
            takeKeyword("false") -> false
            takeKeyword("null") -> null
            else -> throw IOException("Unexpected PDF token")
        }
    }

    private fun name(): String {
        at++
        val out = ByteArrayOutputStream()
        while (!isDelimiter(peek())) {
            val byte = peek()
            if (byte == '#'.code) {
                val code = String(byteArrayOf(peek(1).toByte(), peek(2).toByte()), Charsets.ISO_8859_1).toIntOrNull(16)
                if (code != null) {
                    out.write(code)
                    at += 3
                    continue
                }
            }
            out.write(byte)
            at++
        }
        return String(out.toByteArray(), Charsets.UTF_8)
    }

    private fun numberOrReference(): Any {
        val begin = at
        if (peek() == '+'.code || peek() == '-'.code) at++
        var whole = true
        while (true) {
            val byte = peek()
            if (byte == '.'.code) whole = false else if (byte !in '0'.code..'9'.code) break
            at++
        }
        val text = String(data, begin, at - begin, Charsets.ISO_8859_1)
        val number = text.toDoubleOrNull() ?: throw IOException("Bad number")
        if (!whole || text.startsWith("-") || text.startsWith("+")) return number
        // Two whole numbers and an R make a reference to another object.
        val afterNumber = at
        skipSpace()
        val generationStart = at
        while (peek() in '0'.code..'9'.code) at++
        if (at > generationStart) {
            skipSpace()
            if (peek() == 'R'.code && isDelimiter(peek(1))) {
                at++
                return PdfRef(number.toInt())
            }
        }
        at = afterNumber
        return number
    }

    private fun hexString(): PdfString {
        at++
        val out = ByteArrayOutputStream()
        var high = -1
        while (true) {
            val byte = peek()
            at++
            if (byte == -1) throw IOException("String does not end")
            if (byte == '>'.code) break
            val digit = Character.digit(byte, 16)
            if (digit < 0) continue
            if (high < 0) high = digit else {
                out.write(high * 16 + digit)
                high = -1
            }
        }
        if (high >= 0) out.write(high * 16)
        return PdfString(out.toByteArray())
    }

    private fun literalString(): PdfString {
        at++
        val out = ByteArrayOutputStream()
        var depth = 1
        while (true) {
            val byte = peek()
            at++
            when (byte) {
                -1 -> throw IOException("String does not end")
                '\\'.code -> {
                    val escaped = peek()
                    at++
                    when (escaped) {
                        'n'.code -> out.write(10)
                        'r'.code -> out.write(13)
                        't'.code -> out.write(9)
                        'b'.code -> out.write(8)
                        'f'.code -> out.write(12)
                        13 -> if (peek() == 10) at++
                        10 -> Unit
                        in '0'.code..'7'.code -> {
                            var code = escaped - '0'.code
                            repeat(2) {
                                val next = peek()
                                if (next in '0'.code..'7'.code) {
                                    code = code * 8 + (next - '0'.code)
                                    at++
                                }
                            }
                            out.write(code and 0xff)
                        }
                        -1 -> throw IOException("String does not end")
                        else -> out.write(escaped)
                    }
                }
                '('.code -> {
                    depth++
                    out.write(byte)
                }
                ')'.code -> {
                    if (--depth == 0) return PdfString(out.toByteArray())
                    out.write(byte)
                }
                else -> out.write(byte)
            }
        }
    }
}
