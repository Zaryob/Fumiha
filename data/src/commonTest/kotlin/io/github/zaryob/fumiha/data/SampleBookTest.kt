package io.github.zaryob.fumiha.data

import io.github.zaryob.fumiha.engine.BookFormat
import io.github.zaryob.fumiha.notebook.ScrapItem
import io.github.zaryob.fumiha.notebook.ScrapPage
import io.github.zaryob.fumiha.notebook.decodeScrapPage
import io.github.zaryob.fumiha.notebook.encode
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.initialCatalogState
import io.github.zaryob.fumiha.state.removing
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SampleBookTest {
    private val chapter = listOf("One “bird” came. It sang. It left.", "She read the sky before books.")

    private fun book(mark: SampleMark? = null) = SampleBook(
        language = "en", title = "The Way", marked = assertNotNull(sampleWords("It sang.", 1, chapter)), mark = mark,
        noted = assertNotNull(sampleWords("She read the sky", 1, chapter)), note = "A note", onlyNotebook = "Notebook",
        notebook = "Sample notebook", place = "Page 1",
    )

    @Test fun wordsAreFoundWithWhatStandsAroundThem() {
        val words = assertNotNull(sampleWords("It sang.", 1, chapter))
        assertEquals("One “bird” came. ", words.before)
        assertEquals(" It left.", words.after)
        assertNull(sampleWords("nowhere", 1, chapter))
    }

    @Test fun theBookHasAHighlightAndANoteThatBothAppsCanRead() {
        val (highlight, note) = book().marks(5).values.map { assertNotNull(readMarkRecord(it)) }
        assertEquals("highlight" to 0, highlight.style to highlight.colorIndex)
        assertEquals("", highlight.note)
        assertEquals("A note", note.note)
        assertEquals(2, note.colorIndex)
        val place = parseRecord(assertNotNull(highlight.locator)) as Map<*, *>
        assertEquals("OEBPS/chapter-1.xhtml", place["href"])
        assertEquals("It sang.", (place["text"] as Map<*, *>)["highlight"])
    }

    @Test fun theReadersOwnMarkIsKeptAsTheyMadeIt() {
        val made = book(SampleMark("underline", 1))
        val record = assertNotNull(readMarkRecord(made.marks(5).values.first()))
        assertEquals("underline", record.style)
        assertEquals(-1, record.colorIndex)
        assertEquals(1, made.ownMark(5).size)
        assertEquals(0, book().ownMark(5).size)
    }

    @Test fun theShelfCountsWhatIsThere() {
        val shelf = sampleShelf(book().marks(5).values, listOf("nb-a" to ScrapPage().encode(), "nb-b" to book().quotePage("id")))
        assertEquals(SampleShelf(1, 1, "nb-b", 1), shelf)
        assertEquals(SampleShelf(0, 0), sampleShelf(emptyList(), emptyList()))
    }

    @Test fun theQuoteGoesIntoTheAppsOwnEmptyNotebook() {
        assertEquals("nb-default", sampleNotebookAmong(listOf("nb-x", "nb-default"), setOf("nb-x")))
        assertNull(sampleNotebookAmong(listOf("nb-default"), setOf("nb-default")))
        assertNull(sampleNotebookAmong(emptyList(), emptySet()))
    }

    @Test fun theSampleIsNotAmongTheReadersOwnBooks() {
        fun shelved(id: Int, file: String) = DemoBook(
            id = id, t = "T", a = "A", f = "EPUB", p = 100, series = "", sn = 0, tags = emptyList(), mb = 0.1, dir = "", last = 0, added = 0,
            pages = 2, fixed = false, filename = file,
        )
        val alone = initialCatalogState().copy(books = listOf(shelved(1, SAMPLE_BOOK_FILE)))
        assertFalse(alone.hasOwnBooks)
        assertEquals(0, alone.finishedBooks)
        assertTrue(alone.removing(listOf(1)).sample)
        val both = alone.copy(books = alone.books + shelved(2, "own.epub"))
        assertTrue(both.hasOwnBooks)
        assertEquals(1, both.finishedBooks)
        assertFalse(both.removing(listOf(1, 2)).sample)
    }

    @Test fun neitherABackupNorASyncTakesTheSample() {
        fun key(file: String) = BackupBookKey(file, BookFormat.EPUB, 1, "T", "A")
        fun saved(id: String, file: String) = BackupBook(id, key(file), null, 3, null, null, emptyList())
        fun notebook(id: String) = BackupStudyNotebook(id, id, "dot", null, null, 1)
        val quote = book().quotePage("id")
        val own = ScrapItem("mine", "text", 1f, 1f, 1f, "Mine")
        val mixed = decodeScrapPage(quote).let { it.copy(items = it.items + own) }.encode()
        val backup = LibraryBackup(
            emptyList(), listOf(saved("a", SAMPLE_BOOK_FILE), saved("b", "own.epub")),
            listOf(notebook("nb-default"), notebook("$SAMPLE_NOTEBOOK-1"), notebook("$SAMPLE_NOTEBOOK-2")), emptyList(),
            listOf(BackupStudyPage("nb-default", 0, mixed), BackupStudyPage("$SAMPLE_NOTEBOOK-1", 0, quote),
                BackupStudyPage("$SAMPLE_NOTEBOOK-2", 0, quote), BackupStudyPage("$SAMPLE_NOTEBOOK-2", 1, ScrapPage(items = listOf(own)).encode())),
        ).withoutSample()
        assertEquals(listOf("b"), backup.books.map { it.id })
        assertEquals(listOf("nb-default", "$SAMPLE_NOTEBOOK-2"), backup.studyNotebooks.map { it.id })
        assertEquals(listOf("mine"), decodeScrapPage(backup.studyPages.first().payload).items.map { it.id })
        assertEquals(listOf("nb-default" to 0, "$SAMPLE_NOTEBOOK-2" to 1), backup.studyPages.map { it.notebookId to it.page })
    }
}
