package io.github.zaryob.fumiha

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.data.BookLocation
import io.github.zaryob.fumiha.data.Folder
import io.github.zaryob.fumiha.data.FoundBook
import io.github.zaryob.fumiha.data.LibraryDatabase
import io.github.zaryob.fumiha.data.NotePaperTemplate
import io.github.zaryob.fumiha.data.ScannedSource
import io.github.zaryob.fumiha.data.Source
import io.github.zaryob.fumiha.data.mergeLibraries
import io.github.zaryob.fumiha.engine.BookFormat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Taking a synced state into the library, in a database of its own. */
@RunWith(AndroidJUnit4::class)
class DriveSyncApplyTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "drive-sync-test.db"
    private lateinit var db: LibraryDatabase

    @Before fun setUp() {
        context.deleteDatabase(name)
        db = LibraryDatabase(context, name)
        val uri = "content://test/sync"
        val book = Book(
            id = "sync-book", filename = "dune.epub", format = BookFormat.EPUB, title = "Dune", author = "Frank Herbert",
            pages = 300, size = 4096L, modified = 1L, added = 1L, opened = 100L, progress = 10,
        )
        db.replaceSource(
            Source(uri, "Sync"),
            ScannedSource(listOf(Folder(uri, "root", null, "Sync")), listOf(FoundBook(book, BookLocation(uri, "root", "$uri/dune")))),
            added = 1L,
        )
        db.saveReaderAttachment("sync-book", "annotation", "a", "{\"v\":1,\"page\":1,\"text\":\"a\"}")
        db.saveReaderAttachment("sync-book", "annotation", "b", "{\"v\":1,\"page\":2,\"text\":\"b\"}")
        db.createStudyNotebook("nb-1", "Defter", NotePaperTemplate.DOT, null, now = 50L)
        db.saveStudyPages("nb-1", listOf(0 to "page-0", 1 to "page-1"), now = 50L)
    }

    @After fun tearDown() {
        db.close()
        context.deleteDatabase(name)
    }

    @Test fun theOtherDevicesPlaceMarksAndRemovalsAreTaken() {
        val base = db.backup()
        val local = base
        val record = local.books.single()
        // The tablet read further, changed mark "b", removed mark "a" and page 1, and made a new mark.
        val remote = local.copy(
            books = listOf(record.copy(
                progress = 40, location = "{\"href\":\"c9\"}", opened = 500L,
                attachments = listOf(
                    record.attachments.single { it.slot == "b" }.copy(payload = "{\"v\":1,\"page\":2,\"text\":\"b2\"}"),
                    record.attachments.first().copy(slot = "c", payload = "{\"v\":1,\"page\":3,\"text\":\"c\"}"),
                ),
            )),
            studyNotebooks = local.studyNotebooks.map { it.copy(updatedAt = 600L, title = "Defter 2") },
            studyPages = local.studyPages.filter { it.page == 0 },
        )
        val merged = mergeLibraries(local, remote, base)
        db.applySync(local, merged)

        val after = db.backup()
        val book = after.books.single()
        assertEquals(40, book.progress)
        assertEquals("{\"href\":\"c9\"}", book.location)
        assertEquals(
            mapOf("b" to "{\"v\":1,\"page\":2,\"text\":\"b2\"}", "c" to "{\"v\":1,\"page\":3,\"text\":\"c\"}"),
            book.attachments.filter { it.kind == "annotation" }.associate { it.slot to it.payload },
        )
        assertEquals("Defter 2", after.studyNotebooks.single().title)
        assertEquals(listOf(0), db.studyPages("nb-1").map { it.first })
    }

    @Test fun aNotebookTheOtherDeviceRemovedGoesToTheBin() {
        val base = db.backup()
        val remote = base.copy(studyNotebooks = emptyList(), studyPages = emptyList())
        db.applySync(base, mergeLibraries(base, remote, base))
        assertEquals(emptyList<Any>(), db.backup().studyNotebooks)
        // Still in the bin, so it can be brought back.
        assertEquals(1, db.readableDatabase.rawQuery("SELECT COUNT(*) FROM study_notebooks WHERE deleted_at > 0", null)
            .use { it.moveToFirst(); it.getInt(0) })
    }

    @Test fun whatWasWrittenHereWhileTheSyncWasAwayStays() {
        val local = db.backup()
        // While the network was slow the pen wrote on mark "a" and page 1.
        db.saveReaderAttachment("sync-book", "annotation", "a", "{\"v\":1,\"page\":1,\"text\":\"a-pen\"}")
        db.saveStudyPages("nb-1", listOf(0 to "page-0", 1 to "page-1-pen"), now = 70L)
        val record = local.books.single()
        val merged = local.copy(
            books = listOf(record.copy(attachments = record.attachments.map {
                it.copy(payload = it.payload.replace("\"text\":\"", "\"text\":\"other-"))
            })),
            studyPages = local.studyPages.map { it.copy(payload = "${it.payload}-other") },
        )
        val applied = db.applySync(local, merged)
        assertEquals(setOf("sync-book"), applied.books)
        val marks = db.backup().books.single().attachments.filter { it.kind == "annotation" }.associate { it.slot to it.payload }
        assertEquals("{\"v\":1,\"page\":1,\"text\":\"a-pen\"}", marks["a"])
        assertEquals("{\"v\":1,\"page\":2,\"text\":\"other-b\"}", marks["b"])
        assertEquals(listOf("page-0-other", "page-1-pen"), db.studyPages("nb-1").map { it.second })
    }

    @Test fun aPlaceIsKeptWithTheTimeItWasSaved() {
        assertEquals(null, db.backup().books.single().placedAt)
        val before = System.currentTimeMillis()
        db.saveReadingPosition("sync-book", "{\"href\":\"c2\"}", 12)
        val saved = db.backup().books.single()
        assertTrue(saved.placedAt!! >= before)
        // A place taken from another device comes with that device's time.
        db.applySync(db.backup(), db.backup().copy(books = listOf(saved.copy(location = "{\"href\":\"c9\"}", placedAt = saved.placedAt!! + 5000))))
        val taken = db.backup().books.single()
        assertEquals("{\"href\":\"c9\"}", taken.location)
        assertEquals(saved.placedAt!! + 5000, taken.placedAt)
        db.resetReadingPosition("sync-book")
        assertEquals(null, db.backup().books.singleOrNull()?.placedAt)
    }

    @Test fun changingWhatIsInANotebookCountsAsChangingIt() {
        val before = db.backup().studyNotebooks.single().updatedAt
        db.setStudyNotebookCover("nb-1", "cloth:red")
        assertTrue(db.backup().studyNotebooks.single().updatedAt > before)
    }

    @Test fun aNotebookBroughtBackFromTheBinCountsAsChanged() {
        val before = db.backup().studyNotebooks.single().updatedAt
        db.binStudyNotebook("nb-1", now = before + 10)
        db.binStudyNotebook("nb-1", now = null)
        val after = db.backup().studyNotebooks.single().updatedAt
        assertTrue(after > before + 10)
    }
}
