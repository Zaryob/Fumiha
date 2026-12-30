package io.github.zaryob.fumiha.data

import io.github.zaryob.fumiha.engine.BookFormat
import io.github.zaryob.fumiha.engine.normalizePaperTemplateId

enum class LibraryMode(val label: String) { SCAN("Scan"), DIRECTORY("Folders") }
enum class BookLayout(val label: String) { COVERS("Covers"), LIST("List"), DETAILS("Details") }
enum class SortOrder(val label: String) {
    TITLE("Title A–Z"), TITLE_DESC("Title Z–A"),
    AUTHOR("Author A–Z"), AUTHOR_DESC("Author Z–A"),
    ADDED("Recently added"), ADDED_ASC("Oldest added"),
    OPENED("Recently opened"), OPENED_ASC("Least recently opened"),
    SIZE("Size, smallest first"), SIZE_DESC("Size, largest first"),
}

data class Source(val uri: String, val name: String)

data class Folder(val source: String, val id: String, val parent: String?, val name: String)

data class BookLocation(val source: String, val folder: String, val uri: String)

data class Bookshelf(val id: Long, val name: String)

data class Book(
    val id: String,
    val filename: String,
    val format: BookFormat,
    val title: String,
    val author: String = "",
    val pages: Int? = null,
    val size: Long = 0,
    val modified: Long = 0,
    val added: Long = 0,
    val opened: Long? = null,
    val favorite: Boolean = false,
    val progress: Int? = null,
    /** The shelves it stands on; none, one or several. */
    val shelfIds: Set<Long> = emptySet(),
    val locations: List<BookLocation> = emptyList(),
    val series: String = "",
    val seriesIndex: Int = 0,
    val tags: List<String> = emptyList(),
    /** Where the reader left off, as the reader keeps it; only the library's snapshot carries it. */
    val position: String? = null,
) {
    fun location(source: String? = null, folder: String? = null): BookLocation? =
        locations.firstOrNull { it.source == source && (folder == null || it.folder == folder) }
            ?: locations.firstOrNull()
}

private val placeholderBookTitles = setOf("untitled", "untitled document", "document", "unknown", "adlanmamış", "adsız")

fun resolveBookTitle(title: String, filename: String): String {
    val cleanTitle = cleanMetadataText(title)
    val base = titleFromFilename(filename)
    if (cleanTitle.isNotEmpty() && cleanTitle.lowercase() !in placeholderBookTitles) {
        // A title signed by a download site, or carrying a checksum, was written into the file by
        // the site: it is the file's name over again, with the author, edition and publisher run in.
        val signed = fileSourceTag.containsMatchIn(cleanTitle) || fileChecksum.containsMatchIn(cleanTitle)
        if (!signed) return cleanTitle
        // The file's name keeps those fields apart, so its first field is the title alone.
        if (base.isNotEmpty() && cleanTitle.startsWith(base, ignoreCase = true)) return base
        val stripped = cleanTitle.replace(fileSourceTag, "").replace(fileChecksum, " ").replace(fileIsbn, " ")
            .replace(Regex("""\s+"""), " ").trim(' ', '-', '–', '—', ',')
        if (stripped.isNotEmpty()) return stripped
    }
    return base.ifEmpty { cleanTitle.ifEmpty { filename.trim() } }
}

/** "Anna's Archive", "libgen.li", "z-lib.org" and the like, as download sites sign the files they name. */
private const val FILE_SOURCES = """anna[’']?s[ _]archive|libgen(?:[._]?[a-z]{2,3})?|z[-_]?lib(?:rary)?(?:[._][a-z]{2,3})?|1lib(?:[._][a-z]{2,3})?"""
private val fileSourceTag = Regex("""\s*[-–—]*\s*[(\[]?\b(?:$FILE_SOURCES)\b[)\]]?\s*$""", RegexOption.IGNORE_CASE)
private val fileSourceName = Regex("""^(?:$FILE_SOURCES)$""", RegexOption.IGNORE_CASE)
private val fileChecksum = Regex("""\b[0-9a-fA-F]{32}\b""")
private val fileIsbn = Regex("""\b97[89][- ]?\d{1,5}[- ]?\d{1,7}[- ]?\d{1,7}[- ]?\d\b""")
private val fileEdition = Regex("""\s*\((?:1[5-9]|20)\d\d\s*,[^()]*\)\s*$""")

/**
 * A title to show for a book that carries none, from the name of its file. The name is read as a
 * person would read it: the site a file came from, its checksum, its ISBN and a closing
 * "(2006, Publisher)" are not part of the title, and where the fields are set apart by " -- " the
 * first of them is the title. Underscores and hyphens that join words become spaces; a hyphen
 * standing between spaces stays, since it sets a subtitle or an author apart.
 */
fun titleFromFilename(filename: String): String {
    var name = filename.trim().substringAfterLast('/').substringBeforeLast('.')
    val fields = name.split(" -- ").map(String::trim).filter(String::isNotEmpty)
    val catalogued = fields.size >= 3 && fields.drop(1).any { fileSourceName.matches(it) || fileChecksum.matches(it) }
    if (catalogued) name = fields.first()
    name = name.replace(fileSourceTag, "").replace(fileChecksum, " ").replace(fileIsbn, " ").replace(fileEdition, "")
    return name
        // A colon cannot be in a file name; the sites write "Title_ Subtitle" for it.
        .replace(Regex("""(?<=\S)_ +(?=\S)"""), ": ")
        .replace(Regex("""(?<=\S)[_-]+(?=\S)"""), " ")
        .replace('_', ' ')
        .replace(Regex("""\s+"""), " ")
        .trim(' ', '-', '–', '—', ',')
}

data class LibrarySnapshot(
    val sources: List<Source> = emptyList(),
    val folders: List<Folder> = emptyList(),
    val shelves: List<Bookshelf> = emptyList(),
    val books: List<Book> = emptyList(),
    /** Books synced from other devices whose file is not on this one: to be seen, not opened. */
    val elsewhere: List<Book> = emptyList(),
    /** Books read to the end that are not among [books], but count on the devices synced with. */
    val finishedElsewhere: Int = 0,
)

data class ReaderNotes(val annotations: Map<String, String>, val ink: Map<String, String>, val text: String)
data class ReadingSessionTotals(
    val daysMillis: List<Long>,
    val booksMillis: Map<String, Long>,
    val todayBooksMillis: Map<String, Long> = emptyMap(),
    val weekBooksMillis: Map<String, Long> = emptyMap(),
    /** All of it, a minute read on two devices at once counted once; less than the books' sum when two were read at once. */
    val totalMillis: Long = booksMillis.values.sum(),
)

data class LibraryPreferences(
    val mode: LibraryMode = LibraryMode.SCAN,
    val layout: BookLayout = BookLayout.COVERS,
    val sort: SortOrder = SortOrder.TITLE,
    val showCovers: Boolean = true,
    val showRecent: Boolean = true,
    val alwaysChooseReader: Boolean = false,
    val recentSort: SortOrder = SortOrder.OPENED,
    val autoScanFolders: Boolean = false,
)

private val ignoreCaseOrder = Comparator<String> { a, b -> a.compareTo(b, ignoreCase = true) }

fun List<Book>.matching(query: String, format: BookFormat?, order: SortOrder): List<Book> {
    val tokens = query.trim().split(Regex("\\s+")).filter(String::isNotEmpty)
    val byTitle = compareBy<Book, String>(ignoreCaseOrder) { it.title }
        .thenBy { it.id }
    val comparator = when (order) {
        SortOrder.TITLE -> byTitle
        SortOrder.TITLE_DESC -> compareByDescending<Book, String>(ignoreCaseOrder) { it.title }.thenBy { it.id }
        SortOrder.AUTHOR -> compareBy<Book> { it.author.isBlank() }
            .thenBy(ignoreCaseOrder) { it.author }.then(byTitle)
        SortOrder.AUTHOR_DESC -> compareBy<Book> { it.author.isBlank() }
            .thenByDescending(ignoreCaseOrder) { it.author }.then(byTitle)
        SortOrder.ADDED -> compareByDescending<Book> { it.added }.then(byTitle)
        SortOrder.ADDED_ASC -> compareBy<Book> { it.added }.then(byTitle)
        SortOrder.OPENED -> compareByDescending<Book> { it.opened }.then(byTitle)
        SortOrder.OPENED_ASC -> compareBy<Book> { it.opened == null }.thenBy { it.opened }.then(byTitle)
        SortOrder.SIZE -> compareBy<Book> { it.size <= 0 }.thenBy { it.size }.then(byTitle)
        SortOrder.SIZE_DESC -> compareByDescending<Book> { it.size }.then(byTitle)
    }
    return filter { book ->
        (format == null || format == book.format) && tokens.all { term ->
            book.title.contains(term, ignoreCase = true) ||
                book.author.contains(term, ignoreCase = true) ||
                book.filename.contains(term, ignoreCase = true) ||
                book.series.contains(term, ignoreCase = true) ||
                book.tags.any { it.contains(term, ignoreCase = true) }
        }
    }.sortedWith(comparator)
}

/** How long a deleted notebook can be brought back. */
const val NOTEBOOK_BIN_DAYS = 30

data class NotePaperTemplate(val id: String) {
    companion object {
        val DOT = NotePaperTemplate("dot")
        val RULED = NotePaperTemplate("ruled")
        val GRID = NotePaperTemplate("grid")
        val BLANK = NotePaperTemplate("blank")

        fun fromId(raw: String): NotePaperTemplate =
            NotePaperTemplate(normalizePaperTemplateId(raw))
    }
}

data class StudyNotebook(
    val id: String,
    val title: String,
    val template: NotePaperTemplate,
    val bookId: String? = null,
    val updatedAt: Long,
    val entryCount: Int = 0,
    /** Its cover, see NotebookCover; empty until one is chosen. */
    val cover: String = "",
    /** When it was deleted, while it can still be brought back; 0 for a notebook in use. */
    val deletedAt: Long = 0,
    /** How many pages it has, or 0 where none was kept yet. */
    val pageCount: Int = 0,
)

// PDFDocEncoding differs from Latin-1 only in 0x80–0xA0; 0x9A is the Turkish dotless ı.
private val pdfDocHigh = charArrayOf(
    '\u2022', '\u2020', '\u2021', '\u2026', '\u2014', '\u2013', '\u0192', '\u2044',
    '\u2039', '\u203A', '\u2212', '\u2030', '\u201E', '\u201C', '\u201D', '\u2018',
    '\u2019', '\u201A', '\u2122', '\uFB01', '\uFB02', '\u0141', '\u0152', '\u0160',
    '\u0178', '\u017D', '\u0131', '\u0142', '\u0153', '\u0161', '\u017E', '\uFFFD', '\u20AC',
)

/**
 * Decodes a PDF text string: UTF-16 or UTF-8 when it carries a byte order mark, UTF-8 when its
 * bytes are valid UTF-8 (many tools write Turkish titles that way without saying so), and
 * PDFDocEncoding otherwise.
 */
fun decodePdfText(bytes: ByteArray): String {
    if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
        return buildString((bytes.size - 2) / 2) {
            var index = 2
            while (index + 1 < bytes.size) {
                val code = ((bytes[index].toInt() and 0xff) shl 8) or (bytes[index + 1].toInt() and 0xff)
                append(code.toChar())
                index += 2
            }
        }.trim()
    }
    if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
        return bytes.decodeToString(startIndex = 3, endIndex = bytes.size, throwOnInvalidSequence = false).trim()
    }
    strictUtf8(bytes)?.let { return it.trim() }
    return buildString(bytes.size) {
        for (byte in bytes) {
            val code = byte.toInt() and 0xff
            append(if (code in 0x80..0xA0) pdfDocHigh[code - 0x80] else code.toChar())
        }
    }.trim()
}

private fun strictUtf8(bytes: ByteArray): String? = runCatching {
    bytes.decodeToString(throwOnInvalidSequence = true)
}.getOrNull()

/**
 * Repairs text that was UTF-8 read as Latin-1 ("YarÄ±nÄ±n" back to "Yarının"), and drops text that
 * is still unreadable afterwards, such as the scrambled strings of an encrypted PDF, so the file
 * name is shown instead.
 */
fun cleanMetadataText(text: String): String {
    var value = text.trim()
    if (value.isEmpty()) return ""
    if (value.all { it.code <= 0xff } && value.any { it.code >= 0x80 }) {
        val bytes = ByteArray(value.length) { value[it].code.toByte() }
        val repaired = strictUtf8(bytes) ?: turkishWindowsText(value, bytes)
        repaired?.let { value = it.trim() }
    }
    return value.takeIf(::readableText).orEmpty()
}

/** The letters a Turkish Windows title shows when read as Latin-1: ı ş ğ İ Ş Ğ as ý þ ð Ý Þ Ð. */
private const val TURKISH_WINDOWS_TELLS = "ýþðÝÞÐ"

private val windows1254C1 = charArrayOf(
    '\u20AC', '\u0081', '\u201A', '\u0192', '\u201E', '\u2026', '\u2020', '\u2021',
    '\u02C6', '\u2030', '\u0160', '\u2039', '\u0152', '\u008D', '\u008E', '\u008F',
    '\u0090', '\u2018', '\u2019', '\u201C', '\u201D', '\u2022', '\u2013', '\u2014',
    '\u02DC', '\u2122', '\u0161', '\u203A', '\u0153', '\u009D', '\u009E', '\u0178',
)

/**
 * Reads again, as Windows-1254, a title written on Turkish Windows ("Aþkýn Metafiziði" back to
 * "Aşkın Metafiziği"). Those six letters are otherwise met almost only in Icelandic.
 */
private fun turkishWindowsText(value: String, bytes: ByteArray): String? {
    if (value.none { it in TURKISH_WINDOWS_TELLS }) return null
    return buildString(bytes.size) {
        for (byte in bytes) {
            val code = byte.toInt() and 0xff
            append(
                when (code) {
                    in 0x80..0x9F -> windows1254C1[code - 0x80]
                    0xD0 -> '\u011E'
                    0xDD -> '\u0130'
                    0xDE -> '\u015E'
                    0xF0 -> '\u011F'
                    0xFD -> '\u0131'
                    0xFE -> '\u015F'
                    else -> code.toChar()
                },
            )
        }
    }
}

private val titlePunctuation = setOf(
    '.', ',', ':', ';', '\'', '"', '!', '?', '(', ')', '[', ']', '-', '–', '—', '&', '/', '’', '‘',
    '“', '”', '«', '»', '+', '#', '*', '_', '…', '·',
)

private fun readableText(value: String): Boolean {
    if (value.isBlank()) return false
    if (value.any { (it.isISOControl() && !it.isWhitespace()) || it == '\uFFFD' || it in '\uE000'..'\uF8FF' }) return false
    val plain = value.count { it.isLetterOrDigit() || it.isWhitespace() || it in titlePunctuation }
    // Latin letters with stray symbols between them are what a wrong decoding leaves behind.
    val odd = value.count { it.code in 0x80..0xBF || it in "¤¦§¨©ª«¬®¯°±²³´µ¶¸¹º¼½¾¿×÷" }
    return plain >= value.length * 0.85 && odd <= value.length * 0.1
}

/** A title saved before decoding was fixed, which a rescan should read again. */
fun titleNeedsRepair(title: String): Boolean = title.isNotBlank() && cleanMetadataText(title) != title.trim()
