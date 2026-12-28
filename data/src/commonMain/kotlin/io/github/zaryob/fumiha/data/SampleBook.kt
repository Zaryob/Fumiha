package io.github.zaryob.fumiha.data

import io.github.zaryob.fumiha.notebook.ScrapItem
import io.github.zaryob.fumiha.notebook.ScrapPage
import io.github.zaryob.fumiha.notebook.decodeScrapPage
import io.github.zaryob.fumiha.notebook.encode

/**
 * The book the guided tour leaves in the library. It is read, marked and removed like any other, but
 * it is not one of the reader's own: it takes no part in a sync, a backup or the reading statistics,
 * and does not count as the library's first book. Both apps know it by the name of its file.
 */
const val SAMPLE_BOOK_FILE = "fumiha-sample.epub"

/** What the sample book goes by where a book's id is not made from its file, and the place it is kept in. */
const val SAMPLE_BOOK_ID = "fumiha:sample"

/** How the ids of notebooks made only to hold the sample's quote begin. */
const val SAMPLE_NOTEBOOK = "nb-sample"

/** The quote the tour puts in a notebook. */
const val SAMPLE_QUOTE = "q-fumiha-sample"

private const val SAMPLE_MARK = "fumiha-sample-mark"
private const val SAMPLE_NOTE = "fumiha-sample-note"
private const val SAMPLE_NOTE_COLOUR = 2

fun isSampleBook(filename: String): Boolean = filename == SAMPLE_BOOK_FILE

/** Words of the sample book and where they stand: in which chapter, between what, and how far into it. */
data class SampleWords(val words: String, val chapter: Int, val before: String, val after: String, val share: Double)

/** Finds [words] in [chapter], given as its paragraphs; null when they are not there. */
fun sampleWords(words: String, chapter: Int, paragraphs: List<String>): SampleWords? {
    val index = paragraphs.indexOfFirst { words in it }
    if (index < 0 || words.isEmpty()) return null
    val paragraph = paragraphs[index]
    val at = paragraph.indexOf(words)
    val ahead = paragraphs.take(index).sumOf { it.length } + at
    return SampleWords(
        words, chapter, before = paragraph.take(at).takeLast(SAMPLE_CONTEXT),
        after = paragraph.drop(at + words.length).take(SAMPLE_CONTEXT), share = ahead.toDouble() / paragraphs.sumOf { it.length },
    )
}

private const val SAMPLE_CONTEXT = 32

/** Which mark the reader made in the tour: its style and colour as a mark's record has them. */
data class SampleMark(val style: String, val colour: Int)

/** The sample book as the tour hands it to the library, with what is written in it. */
data class SampleBook(
    val language: String,
    val title: String,
    /** The sentence the tour has the reader mark. */
    val marked: SampleWords,
    /** The mark the reader made there; null when that step was passed over, and the sentence gets a plain highlight. */
    val mark: SampleMark?,
    /** The sentence with a note on it, which is also the one in the notebook. */
    val noted: SampleWords,
    val note: String,
    /** What the notebook is called when it is the only one, and beside others. */
    val onlyNotebook: String,
    val notebook: String,
    /** Where the quote comes from, as its card says it. */
    val place: String,
) {
    /** The marks in the book, by the slot each is kept in. */
    fun marks(now: Long): Map<String, String> = mapOf(
        SAMPLE_MARK to markRecord(marked, mark ?: SampleMark("highlight", 0), "", now),
        SAMPLE_NOTE to markRecord(noted, SampleMark("highlight", SAMPLE_NOTE_COLOUR), note, now),
    )

    /** Only what the reader made in this walk through the tour, for a sample book that is in the library already. */
    fun ownMark(now: Long): Map<String, String> = if (mark == null) emptyMap() else marks(now).filterKeys { it == SAMPLE_MARK }

    /** The notebook page with the quote on it; [bookId] is what the library calls the book. */
    fun quotePage(bookId: String): String = ScrapPage(items = listOf(ScrapItem(
        SAMPLE_QUOTE, "quote", x = 90f, y = 150f, w = 790f, text = noted.words, bookKey = bookId, bookTitle = title,
        page = noted.chapter, location = citation(noted), pageLabel = place,
    ))).encode()
}

private fun markRecord(at: SampleWords, mark: SampleMark, note: String, now: Long): String = buildString {
    val json = JsonTextWriter(this)
    json.obj {
        json.field("v", READING_RECORD_FORMAT.toLong())
        json.field("page", at.chapter.toLong())
        json.field("text", at.words)
        json.field("locator", locator(at))
        json.field("note", note)
        json.fieldName("underline")
        append(markSaysUnderline(mark.style))
        json.field("style", mark.style)
        if (markHasColour(mark.style) && mark.colour >= 0) json.field("hlc", mark.colour.toLong())
        json.field("createdAt", now)
        json.fieldArray("boxes", emptyList<Unit>()) { }
    }
}

private fun citation(at: SampleWords): String = buildString {
    val json = JsonTextWriter(this)
    json.obj {
        json.field("page", at.chapter.toLong())
        json.field("text", at.words)
        json.field("locator", locator(at))
        json.fieldArray("boxes", emptyList<Unit>()) { }
    }
}

/** The place as an EPUB's places are kept; the files are named as scripts/make-sample-book.py names them. */
private fun locator(at: SampleWords): String = buildString {
    val json = JsonTextWriter(this)
    json.obj {
        json.field("href", "OEBPS/chapter-${at.chapter}.xhtml")
        json.field("type", "application/xhtml+xml")
        json.fieldName("locations")
        json.obj {
            json.fieldName("progression")
            append(at.share)
        }
        json.fieldName("text")
        json.obj {
            json.field("before", at.before)
            json.field("highlight", at.words)
            json.field("after", at.after)
        }
    }
}

/**
 * The notebook the sample's quote goes into, of the [notebooks] there are, by id: the one the app made
 * by itself while there is nothing in it, that is, none of [written]. Null when it needs one of its own.
 */
fun sampleNotebookAmong(notebooks: List<String>, written: Set<String>): String? =
    "nb-default".takeIf { it in notebooks && it !in written }

/** What the library says of the sample book while it has no other: what is marked in it, and its quote's notebook. */
data class SampleShelf(val highlights: Int, val notes: Int, val notebook: String = "", val quotes: Int = 0)

/** Counts the [marks] in the sample book and the quotes in the notebook its own is in; [pages] are notebook ids and their pages. */
fun sampleShelf(marks: Collection<String>, pages: List<Pair<String, String>>): SampleShelf {
    val read = marks.mapNotNull(::readMarkRecord)
    val notes = read.count { it.note.isNotBlank() || it.inkStrokes > 0 }
    val notebook = pages.firstOrNull { SAMPLE_QUOTE in it.second }?.first.orEmpty()
    val quotes = pages.filter { it.first == notebook }.sumOf { (_, page) -> decodeScrapPage(page).items.count { it.isQuote } }
    return SampleShelf(read.size - notes, notes, notebook, quotes)
}

/**
 * The library as it leaves this device, in a backup or a sync: without the sample book and the quote
 * the tour took from it. What the reader wrote beside that quote goes, and a notebook that holds
 * nothing else stays here.
 */
fun LibraryBackup.withoutSample(): LibraryBackup {
    val pages = studyPages.mapNotNull { page ->
        if (SAMPLE_QUOTE !in page.payload) return@mapNotNull page
        val whole = decodeScrapPage(page.payload)
        val rest = whole.copy(items = whole.items.filter { it.id != SAMPLE_QUOTE })
        when {
            // A page that could not be read is taken as it is.
            rest.items.size == whole.items.size -> page
            rest.isEmpty -> null
            else -> page.copy(payload = rest.encode())
        }
    }
    val written = pages.mapTo(HashSet()) { it.notebookId } + studyEntries.map { it.notebookId }
    fun BackupBookKey?.sample() = this != null && isSampleBook(filename)
    return copy(
        books = books.filterNot { it.key.sample() },
        studyNotebooks = studyNotebooks.filter { !it.id.startsWith(SAMPLE_NOTEBOOK) || it.id in written }
            .map { if (it.bookKey.sample()) it.copy(bookId = null, bookKey = null) else it },
        studyEntries = studyEntries.map { if (it.bookKey.sample()) it.copy(bookId = null, bookKey = null) else it },
        studyPages = pages,
    )
}
