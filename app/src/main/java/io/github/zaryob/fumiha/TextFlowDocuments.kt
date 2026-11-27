package io.github.zaryob.fumiha

import android.text.Html
import android.util.Xml
import io.github.zaryob.fumiha.engine.BookFormat
import io.github.zaryob.fumiha.data.Metadata
import io.github.zaryob.fumiha.engine.DocumentChapter
import io.github.zaryob.fumiha.engine.DocumentTimeline
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipFile
import kotlin.math.roundToInt

internal class DrmProtectedDocumentException : IOException("DRM-protected documents are not supported")
internal class UnsupportedCompressionException : IOException("Unsupported MOBI compression")

internal data class TextBlock(
    val text: String,
    val isHeading: Boolean = false,
)

internal data class ParsedTextContent(
    val metadata: Metadata,
    val blocks: List<TextBlock>,
    val coverBytes: ByteArray? = null,
)

internal class PagedTextDocument(
    val format: BookFormat,
    val blocks: List<TextBlock>,
    private val ownedTempFile: File? = null,
    val initialEncoding: String = "UTF-8",
) : ReadingDocument {
    val fullText: String
    val blockOffsets: List<IntRange>
    val chapterOffsets: List<Pair<String, Int>>
    val canonicalPages: List<IntRange>
    override var timeline: DocumentTimeline
        private set

    init {
        val sb = StringBuilder()
        val ranges = ArrayList<IntRange>(blocks.size)
        val rawChapters = mutableListOf<Pair<String, Int>>()
        for (block in blocks) {
            if (sb.isNotEmpty()) sb.append("\n\n")
            val start = sb.length
            sb.append(block.text)
            val end = sb.length
            ranges += start until end
            if (block.isHeading && block.text.isNotBlank()) {
                rawChapters += block.text.take(96) to start
            }
        }
        fullText = sb.toString()
        blockOffsets = ranges
        chapterOffsets = rawChapters
        canonicalPages = chunkCharacterPages(fullText.length, CANONICAL_PAGE_CHARS)
        val demoChapters = rawChapters.map { (title, charOff) ->
            DocumentChapter(title, canonicalPageForOffset(charOff))
        }.distinctBy { it.page }
        timeline = DocumentTimeline(canonicalPages.size.coerceAtLeast(1), demoChapters, emptyList())
    }

    fun canonicalPageForOffset(charOffset: Int): Int {
        if (canonicalPages.isEmpty()) return 1
        val clamped = charOffset.coerceIn(0, (fullText.length - 1).coerceAtLeast(0))
        val idx = canonicalPages.indexOfFirst { clamped <= it.last }
        return if (idx >= 0) idx + 1 else canonicalPages.size
    }

    fun search(query: String): List<TextTarget> {
        if (query.isBlank() || fullText.isEmpty()) return emptyList()
        val results = mutableListOf<TextTarget>()
        var cursor = 0
        while (results.size < READER_SEARCH_LIMIT) {
            val hit = fullText.indexOf(query, startIndex = cursor, ignoreCase = true)
            if (hit < 0) break
            val ctxStart = (hit - 36).coerceAtLeast(0)
            val ctxEnd = (hit + query.length + 48).coerceAtMost(fullText.length)
            val snippet = fullText.substring(ctxStart, ctxEnd).replace('\n', ' ').trim().ifBlank { query }
            val page = canonicalPageForOffset(hit)
            results += TextTarget(
                page = page,
                text = snippet,
                locator = encodePagedLocation(hit, page),
            )
            cursor = (hit + query.length).coerceAtLeast(hit + 1)
        }
        return results
    }

    fun pageText(page: Int): String {
        val range = canonicalPages.getOrNull(page - 1) ?: return ""
        return fullText.substring(range.first, (range.last + 1).coerceAtMost(fullText.length))
    }

    fun updateVisualTimeline(visualPages: List<IntRange>) {
        if (visualPages.isEmpty()) return
        val chapters = chapterOffsets.map { (title, offset) ->
            val p = (visualPages.indexOfFirst { offset <= it.last }.takeIf { it >= 0 } ?: visualPages.lastIndex) + 1
            DocumentChapter(title, p)
        }.distinctBy { it.page }
        timeline = DocumentTimeline(visualPages.size, chapters, emptyList())
    }

    fun reloadEncoding(encoding: String): PagedTextDocument? {
        if (format != BookFormat.TXT || ownedTempFile == null || !ownedTempFile.isFile) return null
        val bytes = ownedTempFile.readBytesLimit(MAX_TEXT_FILE_BYTES) ?: return null
        val parsed = parseTxtBytes(bytes, explicitEncoding = encoding)
        return PagedTextDocument(format, parsed.blocks, ownedTempFile, initialEncoding = encoding)
    }

    override fun close() {
        ownedTempFile?.delete()
    }

    companion object {
        private const val CANONICAL_PAGE_CHARS = 1800

        fun openFile(file: File, format: BookFormat, encoding: String?, deleteOnClose: Boolean): PagedTextDocument {
            val parsed = parseTextDocument(file, format, explicitEncoding = encoding)
            val blocks = parsed.blocks.ifEmpty { listOf(TextBlock("", isHeading = false)) }
            return PagedTextDocument(
                format = format,
                blocks = blocks,
                ownedTempFile = file.takeIf { deleteOnClose && format == BookFormat.TXT },
                initialEncoding = encoding ?: "UTF-8",
            ).also {
                if (deleteOnClose && format != BookFormat.TXT) file.delete()
            }
        }
    }
}

internal fun encodePagedLocation(charOffset: Int, page: Int): String = "txt1:${charOffset.coerceAtLeast(0)}:${page.coerceAtLeast(1)}"

internal fun decodePagedOffset(raw: String?): Pair<Int, Int>? {
    if (raw == null || !raw.startsWith("txt1:")) return null
    val parts = raw.split(':')
    if (parts.size < 3) return null
    val offset = parts[1].toIntOrNull()?.coerceAtLeast(0) ?: return null
    val page = parts[2].toIntOrNull()?.coerceAtLeast(1) ?: 1
    return offset to page
}

internal fun parseTextDocument(file: File, format: BookFormat, explicitEncoding: String? = null): ParsedTextContent = when (format) {
    BookFormat.TXT -> {
        val bytes = file.readBytesLimit(MAX_TEXT_FILE_BYTES) ?: throw IOException("Text file exceeds limit")
        parseTxtBytes(bytes, explicitEncoding)
    }
    BookFormat.FB2 -> parseFb2File(file)
    BookFormat.MOBI -> {
        val bytes = file.readBytesLimit(MAX_TEXT_FILE_BYTES) ?: throw IOException("MOBI file exceeds limit")
        parseMobiBytes(bytes)
    }
    else -> throw IOException("Not a text-flow document: $format")
}

internal fun parseTxtBytes(bytes: ByteArray, explicitEncoding: String? = null): ParsedTextContent {
    val text = decodeTxtBytes(bytes, explicitEncoding)
    val paragraphs = splitTextIntoBlocks(text)
    val charCount = paragraphs.sumOf { it.text.length }
    return ParsedTextContent(
        metadata = Metadata(pages = estimateTextPages(charCount)),
        blocks = paragraphs,
    )
}

private fun decodeTxtBytes(bytes: ByteArray, explicitEncoding: String?): String {
    if (bytes.isEmpty()) return ""
    if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
        return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
    }
    if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
        return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
    }
    if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
        return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
    }
    if (!explicitEncoding.isNullOrBlank()) {
        val charset = runCatching { Charset.forName(explicitEncoding) }.getOrNull() ?: Charsets.UTF_8
        return String(bytes, charset)
    }
    val strict = Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
    return runCatching { strict.decode(ByteBuffer.wrap(bytes)).toString() }.getOrElse {
        String(bytes, Charset.forName("Windows-1254"))
    }
}

internal fun parseFb2File(file: File): ParsedTextContent {
    val header = ByteArray(4)
    val read = file.inputStream().use { it.read(header) }
    return if (read >= 4 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() &&
        header[2] == 0x03.toByte() && header[3] == 0x04.toByte()
    ) {
        ZipFile(file).use { zip ->
            val fb2Entry = zip.entries().asSequence().firstOrNull {
                !it.isDirectory && it.name.endsWith(".fb2", ignoreCase = true)
            } ?: throw IOException("Empty FB2 zip archive")
            zip.getInputStream(fb2Entry).use(::parseFb2Stream)
        }
    } else {
        file.inputStream().use(::parseFb2Stream)
    }
}

private fun parseFb2Stream(stream: InputStream): ParsedTextContent {
    val parser = Xml.newPullParser().apply {
        setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
        setInput(stream, null)
    }
    var title = ""
    val authors = mutableListOf<String>()
    var firstName = ""
    var middleName = ""
    var lastName = ""
    var series = ""
    var seriesIndex = 0
    val tags = linkedSetOf<String>()
    var coverId: String? = null
    val binaries = mutableMapOf<String, ByteArray>()
    val blocks = mutableListOf<TextBlock>()

    var inTitleInfo = false
    var inAuthor = false
    var inCoverpage = false
    var inBody = false
    var inNotesBody = false
    var inTitle = false
    var currentHeading = StringBuilder()

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
        when (event) {
            XmlPullParser.START_TAG -> {
                val tag = parser.name
                when (tag) {
                    "title-info" -> inTitleInfo = true
                    "author" -> if (inTitleInfo) {
                        inAuthor = true
                        firstName = ""
                        middleName = ""
                        lastName = ""
                    }
                    "book-title" -> if (inTitleInfo && title.isEmpty()) title = readTagText(parser)
                    "first-name" -> if (inAuthor) firstName = readTagText(parser)
                    "middle-name" -> if (inAuthor) middleName = readTagText(parser)
                    "last-name" -> if (inAuthor) lastName = readTagText(parser)
                    "genre" -> if (inTitleInfo) {
                        val g = readTagText(parser).take(48)
                        if (g.isNotBlank() && tags.size < 8) tags.add(g)
                    }
                    "sequence" -> if (inTitleInfo && series.isEmpty()) {
                        series = parser.getAttributeValue(null, "name").orEmpty().trim().take(256)
                        seriesIndex = parser.getAttributeValue(null, "number").orEmpty()
                            .toDoubleOrNull()?.roundToInt()?.coerceAtLeast(0) ?: 0
                    }
                    "coverpage" -> if (inTitleInfo) inCoverpage = true
                    "image" -> if (inCoverpage && coverId == null) {
                        val href = parser.getAttributeValue(null, "href")
                            ?: parser.getAttributeValue("http://www.w3.org/1999/xlink", "href")
                        coverId = href?.removePrefix("#")?.takeIf(String::isNotBlank)
                    }
                    "body" -> {
                        inBody = true
                        inNotesBody = parser.getAttributeValue(null, "name") == "notes"
                    }
                    "title" -> if (inBody && !inNotesBody) {
                        inTitle = true
                        currentHeading.setLength(0)
                    }
                    "subtitle" -> if (inBody && !inNotesBody) {
                        val text = readTagText(parser)
                        if (text.isNotBlank()) blocks += TextBlock(text, isHeading = true)
                    }
                    "p", "v" -> if (inBody && !inNotesBody) {
                        val text = readTagText(parser)
                        if (text.isNotBlank()) {
                            if (inTitle) {
                                if (currentHeading.isNotEmpty()) currentHeading.append(" ")
                                currentHeading.append(text)
                            } else {
                                splitOversizedParagraph(text).forEach { blocks += TextBlock(it, isHeading = false) }
                            }
                        }
                    }
                    "binary" -> {
                        val id = parser.getAttributeValue(null, "id").orEmpty()
                        if (id.isNotBlank() && (coverId == null || id == coverId) && binaries.size < 4) {
                            val b64 = readTagText(parser)
                            runCatching {
                                android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                            }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { binaries[id] = it }
                        }
                    }
                }
            }
            XmlPullParser.END_TAG -> {
                when (parser.name) {
                    "title-info" -> inTitleInfo = false
                    "author" -> if (inAuthor) {
                        inAuthor = false
                        val combined = listOf(firstName, middleName, lastName).filter { it.isNotBlank() }.joinToString(" ")
                        if (combined.isNotBlank()) authors += combined
                    }
                    "coverpage" -> inCoverpage = false
                    "title" -> if (inTitle) {
                        inTitle = false
                        val heading = currentHeading.toString().trim()
                        if (heading.isNotEmpty()) blocks += TextBlock(heading, isHeading = true)
                    }
                    "body" -> {
                        inBody = false
                        inNotesBody = false
                    }
                }
            }
        }
        event = parser.next()
    }

    val coverBytes = (coverId?.let(binaries::get) ?: binaries.values.firstOrNull())
    val charCount = blocks.sumOf { it.text.length }
    return ParsedTextContent(
        metadata = Metadata(
            title = title.take(512),
            author = authors.joinToString(", ").take(512),
            pages = estimateTextPages(charCount),
            series = series,
            seriesIndex = seriesIndex,
            tags = tags.toList(),
        ),
        blocks = blocks,
        coverBytes = coverBytes,
    )
}

private fun readTagText(parser: XmlPullParser): String {
    val sb = StringBuilder()
    var depth = 1
    while (depth > 0) {
        when (parser.next()) {
            XmlPullParser.TEXT -> sb.append(parser.text)
            XmlPullParser.START_TAG -> depth++
            XmlPullParser.END_TAG -> depth--
            XmlPullParser.END_DOCUMENT -> break
        }
    }
    return sb.toString().replace(WHITESPACE_RE, " ").trim()
}

internal fun parseMobiBytes(bytes: ByteArray): ParsedTextContent {
    if (bytes.size < 86) throw IOException("Invalid MOBI/PDB header")
    val pdbName = decodeFixedString(bytes, 0, 32)
    val numRecords = be16(bytes, 76)
    if (numRecords <= 0 || 78 + numRecords * 8 > bytes.size) throw IOException("Invalid PDB record table")

    fun recordSlice(index: Int): ByteArray? {
        if (index !in 0 until numRecords) return null
        val start = be32(bytes, 78 + index * 8).toInt()
        val next = if (index + 1 < numRecords) be32(bytes, 78 + (index + 1) * 8).toInt() else bytes.size
        if (start < 0 || next < start || next > bytes.size) return null
        return bytes.copyOfRange(start, next)
    }

    val rec0 = recordSlice(0) ?: throw IOException("Missing PalmDOC header")
    if (rec0.size < 16) throw IOException("Truncated PalmDOC header")
    val compression = be16(rec0, 0)
    val textRecordCount = be16(rec0, 8)
    val encryptionType = be16(rec0, 12)
    if (encryptionType != 0) throw DrmProtectedDocumentException()
    if (compression != 1 && compression != 2) throw UnsupportedCompressionException()

    val hasMobi = rec0.size >= 132 && String(rec0, 16, 4, Charsets.US_ASCII) == "MOBI"
    var charset: Charset = Charsets.UTF_8
    var title = ""
    var author = ""
    val tags = linkedSetOf<String>()
    var firstImageIndex = -1
    var coverOffset = -1

    if (hasMobi) {
        val mobiHeaderLen = be32(rec0, 20).toInt().coerceAtLeast(16)
        val encodingCode = be32(rec0, 28).toInt()
        charset = when (encodingCode) {
            1252 -> Charset.forName("windows-1252")
            65001 -> Charsets.UTF_8
            else -> Charsets.UTF_8
        }
        val fullNameOffset = be32(rec0, 84).toInt()
        val fullNameLength = be32(rec0, 88).toInt()
        if (fullNameOffset > 0 && fullNameLength > 0 && fullNameOffset + fullNameLength <= rec0.size) {
            title = String(rec0, fullNameOffset, fullNameLength, charset).trim()
        }
        if (rec0.size >= 112) {
            firstImageIndex = be32(rec0, 108).toInt()
        }
        if (rec0.size >= 184) {
            val drmOffset = be32(rec0, 168)
            val drmCount = be32(rec0, 172)
            if (drmOffset != 0xFFFFFFFFL && drmCount > 0L) throw DrmProtectedDocumentException()
        }
        val exthFlag = if (rec0.size >= 132) be32(rec0, 128).toInt() else 0
        val exthPos = 16 + mobiHeaderLen
        if ((exthFlag and 0x40) != 0 && exthPos + 12 <= rec0.size &&
            String(rec0, exthPos, 4, Charsets.US_ASCII) == "EXTH"
        ) {
            val exthCount = be32(rec0, exthPos + 8).toInt().coerceAtMost(512)
            var cursor = exthPos + 12
            repeat(exthCount) {
                if (cursor + 8 > rec0.size) return@repeat
                val recType = be32(rec0, cursor).toInt()
                val recLen = be32(rec0, cursor + 4).toInt()
                if (recLen < 8 || cursor + recLen > rec0.size) return@repeat
                val payloadStart = cursor + 8
                val payloadLen = recLen - 8
                when (recType) {
                    100 -> author = String(rec0, payloadStart, payloadLen, charset).trim()
                    105 -> {
                        val subject = String(rec0, payloadStart, payloadLen, charset).trim().take(48)
                        if (subject.isNotBlank() && tags.size < 8) tags.add(subject)
                    }
                    201 -> if (payloadLen >= 4) coverOffset = be32(rec0, payloadStart).toInt()
                    503 -> {
                        val exthTitle = String(rec0, payloadStart, payloadLen, charset).trim()
                        if (exthTitle.isNotBlank()) title = exthTitle
                    }
                }
                cursor += recLen
            }
        }
    }

    val coverBytes = if (firstImageIndex > 0 && coverOffset >= 0) recordSlice(firstImageIndex + coverOffset) else null

    val textStream = ByteArrayOutputStream()
    val maxRecord = textRecordCount.coerceAtMost(numRecords - 1)
    for (idx in 1..maxRecord) {
        val raw = recordSlice(idx) ?: continue
        when (compression) {
            1 -> textStream.write(raw)
            2 -> decompressPalmDoc(raw, textStream)
        }
        if (textStream.size() > MAX_TEXT_FILE_BYTES) break
    }
    val rawHtml = String(textStream.toByteArray(), charset)
    val blocks = extractHtmlBlocks(rawHtml)
    val finalTitle = title.ifBlank { pdbName }.take(512)
    val charCount = blocks.sumOf { it.text.length }
    return ParsedTextContent(
        metadata = Metadata(
            title = finalTitle,
            author = author.take(512),
            pages = estimateTextPages(charCount),
            tags = tags.toList(),
        ),
        blocks = blocks,
        coverBytes = coverBytes,
    )
}

internal fun decompressPalmDoc(input: ByteArray, out: ByteArrayOutputStream) {
    var i = 0
    val temp = mutableListOf<Byte>()
    while (i < input.size) {
        val c = input[i++].toInt() and 0xFF
        when {
            c == 0 -> temp += c.toByte()
            c in 1..8 -> {
                val count = c.coerceAtMost(input.size - i)
                repeat(count) { temp += input[i++] }
            }
            c in 0x09..0x7F -> temp += c.toByte()
            c in 0x80..0xBF -> {
                if (i >= input.size) break
                val next = input[i++].toInt() and 0xFF
                val pair = (c shl 8) or next
                val distance = (pair shr 3) and 0x07FF
                val length = (pair and 0x07) + 3
                val start = temp.size - distance
                if (distance in 1..temp.size && start >= 0) {
                    repeat(length) { offset ->
                        temp += temp[start + (offset % distance)]
                    }
                }
            }
            else -> {
                temp += ' '.code.toByte()
                temp += (c xor 0x80).toByte()
            }
        }
    }
    val arr = ByteArray(temp.size) { temp[it] }
    out.write(arr)
}

private fun extractHtmlBlocks(rawHtml: String): List<TextBlock> {
    if (!rawHtml.contains('<')) return splitTextIntoBlocks(rawHtml)
    val cleanHtml = rawHtml
        .replace(STYLE_SCRIPT_RE, " ")
        .replace(PAGEBREAK_RE, "<br><br>")
    val headingMatches = HEADING_RE.findAll(cleanHtml).map {
        Html.fromHtml(it.groupValues[1], Html.FROM_HTML_MODE_COMPACT).toString().trim()
    }.filter { it.isNotEmpty() }.toHashSet()
    val separatedHtml = cleanHtml.replace(HTML_BLOCK_BREAK_RE, "<br><br>")
    val plain = Html.fromHtml(separatedHtml, Html.FROM_HTML_MODE_COMPACT).toString()
    return splitTextIntoBlocks(plain).map { block ->
        if (block.text in headingMatches) block.copy(isHeading = true) else block
    }
}

private fun splitTextIntoBlocks(text: String): List<TextBlock> {
    val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
    val paragraphs = normalized.split(BLANK_LINE_RE)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    val source = if (paragraphs.size == 1 && paragraphs[0].count { it == '\n' } > 4) {
        normalized.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    } else paragraphs
    return source.flatMap { para ->
        val singleLine = para.replace(MULTI_SPACE_RE, " ").trim()
        splitOversizedParagraph(singleLine).map { TextBlock(it, isHeading = false) }
    }
}

private fun splitOversizedParagraph(text: String, maxChars: Int = 1600): List<String> {
    if (text.length <= maxChars) return listOf(text)
    val parts = mutableListOf<String>()
    var start = 0
    while (start < text.length) {
        if (text.length - start <= maxChars) {
            parts += text.substring(start).trim()
            break
        }
        var cut = text.lastIndexOf(". ", startIndex = start + maxChars)
        if (cut <= start + maxChars / 2) cut = text.lastIndexOf(' ', startIndex = start + maxChars)
        if (cut <= start) cut = start + maxChars else cut += 1
        parts += text.substring(start, cut).trim()
        start = cut
        while (start < text.length && text[start].isWhitespace()) start++
    }
    return parts.filter { it.isNotEmpty() }
}

private fun chunkCharacterPages(length: Int, targetChars: Int): List<IntRange> {
    if (length <= 0) return listOf(0..0)
    val pages = mutableListOf<IntRange>()
    var start = 0
    while (start < length) {
        val end = (start + targetChars - 1).coerceAtMost(length - 1)
        pages += start..end
        start = end + 1
    }
    return pages
}

private fun estimateTextPages(chars: Int): Int = ((chars + 1799) / 1800).coerceAtLeast(1)

private fun File.readBytesLimit(limit: Int): ByteArray? =
    if (length() > limit.toLong()) null else runCatching { readBytes() }.getOrNull()

private fun decodeFixedString(buf: ByteArray, offset: Int, length: Int): String {
    var end = offset
    val max = (offset + length).coerceAtMost(buf.size)
    while (end < max && buf[end] != 0.toByte()) end++
    return String(buf, offset, end - offset, Charsets.UTF_8).replace('_', ' ').trim()
}

private fun be16(buf: ByteArray, off: Int): Int =
    ((buf[off].toInt() and 0xFF) shl 8) or (buf[off + 1].toInt() and 0xFF)

private fun be32(buf: ByteArray, off: Int): Long =
    ((buf[off].toLong() and 0xFFL) shl 24) or
        ((buf[off + 1].toLong() and 0xFFL) shl 16) or
        ((buf[off + 2].toLong() and 0xFFL) shl 8) or
        (buf[off + 3].toLong() and 0xFFL)

private val WHITESPACE_RE = Regex("\\s+")
private val BLANK_LINE_RE = Regex("\\n\\s*\\n+")
private val MULTI_SPACE_RE = Regex("[ \\t\\n]+")
private val STYLE_SCRIPT_RE = Regex("(?is)<(style|script|head)[^>]*>.*?</\\1>")
private val PAGEBREAK_RE = Regex("(?i)<mbp:pagebreak\\s*/?>")
private val HTML_BLOCK_BREAK_RE = Regex("(?is)</?(?:p|div|h[1-6]|blockquote|li)(?:\\s[^>]*)?>")
private val HEADING_RE = Regex("(?is)<h[1-3][^>]*>(.*?)</h[1-3]>")
private const val MAX_TEXT_FILE_BYTES = 24 * 1024 * 1024
