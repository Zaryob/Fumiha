package io.github.zaryob.fumiha
import io.github.zaryob.fumiha.pdf.READER_SEARCH_LIMIT
import io.github.zaryob.fumiha.pdf.ReadingDocument
import io.github.zaryob.fumiha.pdf.TextTarget

import android.text.Html
import android.util.Xml
import io.github.zaryob.fumiha.convert.AozoraToEpub
import io.github.zaryob.fumiha.convert.MobiDrmException
import io.github.zaryob.fumiha.convert.MobiFile
import io.github.zaryob.fumiha.convert.MobiToEpub
import io.github.zaryob.fumiha.convert.imageMediaType
import io.github.zaryob.fumiha.convert.mobiRawHtml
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
    val (title, author) = if (isJapaneseText(text)) AozoraToEpub.names(text) else "" to ""
    return ParsedTextContent(
        metadata = Metadata(title = title, author = author, pages = estimateTextPages(charCount)),
        blocks = paragraphs,
    )
}

/** The letters of [file] when it is a Japanese text, which is read as a book of vertical lines. */
internal fun japaneseText(file: File, explicitEncoding: String?): String? {
    val bytes = file.readBytesLimit(MAX_TEXT_FILE_BYTES) ?: return null
    return decodeTxtBytes(bytes, explicitEncoding).takeIf(::isJapaneseText)
}

/** Whether [text] is Japanese: nothing else is written with this much hiragana. */
internal fun isJapaneseText(text: String): Boolean {
    val sample = text.take(JAPANESE_SAMPLE_CHARS)
    val letters = sample.count(Char::isLetter)
    return letters > 0 && sample.count { it in HIRAGANA } * 10 >= letters
}

/**
 * Reads the letters of a text file. A byte order mark says how, and text that is sound UTF-8 is taken
 * as that whatever the reader set, since no other encoding passes for it by chance. A Japanese file in
 * one of its older encodings is told by the hiragana it yields; anything else is read as the reader
 * set. Where that is UTF-8, which every reader starts with, a file that is not UTF-8 is read as Turkish.
 */
internal fun decodeTxtBytes(bytes: ByteArray, explicitEncoding: String?): String {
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
    val strict = Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
    runCatching { strict.decode(ByteBuffer.wrap(bytes)).toString() }.getOrNull()?.let { return it }
    japaneseCharset(bytes)?.let { return String(bytes, it) }
    val charset = explicitEncoding?.takeIf { it.isNotBlank() }?.let { runCatching { Charset.forName(it) }.getOrNull() }
    if (charset != null && charset != Charsets.UTF_8) return String(bytes, charset)
    val asUtf8 = String(bytes, Charsets.UTF_8)
    return if (isDamagedUtf8(asUtf8)) asUtf8 else String(bytes, Charset.forName("Windows-1254"))
}

/** Whether [text], read as UTF-8 with letters missing, is UTF-8 all the same: more of its letters beyond ASCII came through than were lost. */
private fun isDamagedUtf8(text: String): Boolean {
    val lost = text.count { it == '\uFFFD' }
    return text.count { it > '\u007F' } - lost > lost
}

/** The older Japanese encoding [bytes] are written in, or null when they are not Japanese text. */
private fun japaneseCharset(bytes: ByteArray): Charset? {
    val sample = ByteBuffer.wrap(bytes, 0, minOf(bytes.size, JAPANESE_SAMPLE_BYTES))
    return JAPANESE_CHARSETS
        .mapNotNull { name -> runCatching { Charset.forName(name) }.getOrNull() }
        .mapNotNull { charset ->
            val text = charset.decode(sample.duplicate()).toString()
            val letters = text.count(Char::isLetter)
            val kana = text.count { it in HIRAGANA }
            // The sample may end inside a letter, which costs one broken sign at most.
            val broken = text.count { it == '\uFFFD' }
            (charset to kana).takeIf { kana * 100 >= letters && kana > 0 && (broken - 1) * 1000 <= text.length }
        }
        .maxByOrNull { it.second }
        ?.first
}

private val HIRAGANA = '\u3041'..'\u3096'
private val JAPANESE_CHARSETS = listOf("windows-31j", "EUC-JP")
private const val JAPANESE_SAMPLE_BYTES = 64 * 1024
private const val JAPANESE_SAMPLE_CHARS = 20_000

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
    val mobi = try {
        MobiFile(bytes)
    } catch (_: MobiDrmException) {
        throw DrmProtectedDocumentException()
    }
    val header = mobi.kf8 ?: mobi.mobi6
    val metadata = MobiToEpub.metadata(mobi, header)
    // The text of KF8 and of "high compression" (HUFF/CDIC) books is read like any other.
    val blocks = extractHtmlBlocks(mobiRawHtml(mobi))
    val coverIndex = header.exthInt(201)?.takeIf { it >= 0 }
    val firstResource = mobi.firstResource
    val coverBytes = if (coverIndex != null && firstResource >= 0) {
        mobi.db.record(firstResource + coverIndex).takeIf { imageMediaType(it) != null }
    } else null
    val charCount = blocks.sumOf { it.text.length }
    return ParsedTextContent(
        metadata = Metadata(
            title = metadata.title.take(512),
            author = metadata.authors.joinToString(", ").take(512),
            pages = estimateTextPages(charCount),
            tags = metadata.subjects.take(8),
        ),
        blocks = blocks,
        coverBytes = coverBytes,
    )
}

internal fun decompressPalmDoc(input: ByteArray, out: ByteArrayOutputStream) =
    io.github.zaryob.fumiha.convert.decompressPalmDoc(input, out)

private fun extractHtmlBlocks(rawHtml: String): List<TextBlock> {
    if (!rawHtml.contains('<')) return splitTextIntoBlocks(rawHtml)
    // The plain-text reader has no images: Html.fromHtml would leave an "OBJ" placeholder for each.
    val cleanHtml = rawHtml
        .replace(STYLE_SCRIPT_RE, " ")
        .replace(IMAGE_RE, " ")
        .replace(PAGEBREAK_RE, "<br><br>")
    val headingMatches = HEADING_RE.findAll(cleanHtml).map {
        Html.fromHtml(it.groupValues[1], Html.FROM_HTML_MODE_COMPACT).toString().trim()
    }.filter { it.isNotEmpty() }.toHashSet()
    val separatedHtml = cleanHtml.replace(HTML_BLOCK_BREAK_RE, "<br><br>")
    val plain = Html.fromHtml(separatedHtml, Html.FROM_HTML_MODE_COMPACT).toString().replace(OBJECT_CHAR, "")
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

private val WHITESPACE_RE = Regex("\\s+")
private val BLANK_LINE_RE = Regex("\\n\\s*\\n+")
private val MULTI_SPACE_RE = Regex("[ \\t\\n]+")
private val STYLE_SCRIPT_RE = Regex("(?is)<(style|script|head)[^>]*>.*?</\\1>")
private val IMAGE_RE = Regex("(?is)<svg\\b.*?</svg>|<(?:img|image)\\b[^>]*>")
private const val OBJECT_CHAR = "\uFFFC"
private val PAGEBREAK_RE = Regex("(?i)<mbp:pagebreak\\s*/?>")
private val HTML_BLOCK_BREAK_RE = Regex("(?is)</?(?:p|div|h[1-6]|blockquote|li)(?:\\s[^>]*)?>")
private val HEADING_RE = Regex("(?is)<h[1-3][^>]*>(.*?)</h[1-3]>")
private const val MAX_TEXT_FILE_BYTES = 24 * 1024 * 1024
