package io.github.zaryob.fumiha.data

enum class BookFormat(
    val label: String,
    val mime: String,
    private val extensions: Set<String> = setOf(label.lowercase()),
) {
    PDF("PDF", "application/pdf"),
    EPUB("EPUB", "application/epub+zip"),
    CBZ("CBZ", "application/vnd.comicbook+zip"),
    CBR("CBR", "application/vnd.comicbook-rar"),
    TXT("TXT", "text/plain"),
    FB2("FB2", "application/x-fictionbook+xml"),
    MOBI("MOBI", "application/x-mobipocket-ebook", setOf("mobi", "prc", "azw"));

    companion object {
        private val pdfMimes = setOf(
            "application/pdf",
            "application/x-pdf",
            "application/acrobat",
            "application/vnd.pdf",
        )
        private val epubMimes = setOf(
            "application/epub+zip",
            "application/epub",
        )
        private val cbzMimes = setOf(
            "application/vnd.comicbook+zip",
            "application/x-cbz",
        )
        private val cbrMimes = setOf(
            "application/vnd.comicbook-rar",
            "application/x-cbr",
        )
        private val fb2Mimes = setOf(
            "application/x-fictionbook+xml",
            "application/x-fictionbook",
        )
        private val mobiMimes = setOf(
            "application/x-mobipocket-ebook",
        )

        fun detect(name: String, mime: String): BookFormat? {
            val trimmedName = name.trim()
            val extension = trimmedName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
            if (extension.isNotEmpty()) {
                val byExtension = entries.firstOrNull { extension in it.extensions }
                if (byExtension != null) return byExtension
            }
            val normalizedMime = mime.substringBefore(';').trim().lowercase()
            return when {
                normalizedMime in pdfMimes -> PDF
                normalizedMime in epubMimes -> EPUB
                normalizedMime in cbzMimes -> CBZ
                normalizedMime in cbrMimes -> CBR
                normalizedMime in fb2Mimes -> FB2
                normalizedMime in mobiMimes -> MOBI
                else -> entries.firstOrNull { it != TXT && it.mime.equals(normalizedMime, ignoreCase = true) }
            }
        }
    }
}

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
    val shelfId: Long? = null,
    val locations: List<BookLocation> = emptyList(),
    val series: String = "",
    val seriesIndex: Int = 0,
    val tags: List<String> = emptyList(),
) {
    fun location(source: String? = null, folder: String? = null): BookLocation? =
        locations.firstOrNull { it.source == source && (folder == null || it.folder == folder) }
            ?: locations.firstOrNull()
}

data class LibrarySnapshot(
    val sources: List<Source> = emptyList(),
    val folders: List<Folder> = emptyList(),
    val shelves: List<Bookshelf> = emptyList(),
    val books: List<Book> = emptyList(),
)

internal data class ReaderNotes(val annotations: Map<String, String>, val ink: Map<String, String>, val text: String)
internal data class ReadingSessionTotals(val daysMillis: List<Long>, val booksMillis: Map<String, Long>)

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

fun List<Book>.matching(query: String, format: BookFormat?, order: SortOrder): List<Book> {
    val tokens = query.trim().split(Regex("\\s+")).filter(String::isNotEmpty)
    val byTitle = compareBy<Book, String>(String.CASE_INSENSITIVE_ORDER) { it.title }
        .thenBy { it.id }
    val comparator = when (order) {
        SortOrder.TITLE -> byTitle
        SortOrder.TITLE_DESC -> compareByDescending<Book, String>(String.CASE_INSENSITIVE_ORDER) { it.title }.thenBy { it.id }
        SortOrder.AUTHOR -> compareBy<Book> { it.author.isBlank() }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.author }.then(byTitle)
        SortOrder.AUTHOR_DESC -> compareBy<Book> { it.author.isBlank() }
            .thenByDescending(String.CASE_INSENSITIVE_ORDER) { it.author }.then(byTitle)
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

enum class NotePaperTemplate(val id: String) {
    DOT("dot"),
    RULED("ruled"),
    GRID("grid"),
    BLANK("blank");

    companion object {
        fun fromId(raw: String): NotePaperTemplate = entries.firstOrNull { it.id == raw } ?: DOT
    }
}

data class StudyNotebook(
    val id: String,
    val title: String,
    val template: NotePaperTemplate,
    val bookId: String? = null,
    val updatedAt: Long,
    val entryCount: Int = 0,
)

data class StudyNoteEntry(
    val id: String,
    val notebookId: String,
    val kind: String,
    val body: String = "",
    val quote: String = "",
    val bookId: String? = null,
    val bookTitle: String = "",
    val page: Int? = null,
    val location: String? = null,
    val inkPayload: String? = null,
    val createdAt: Long,
    val sortOrder: Int = 0,
)
