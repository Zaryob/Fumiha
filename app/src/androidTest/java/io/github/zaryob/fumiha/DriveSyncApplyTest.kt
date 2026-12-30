package io.github.zaryob.fumiha

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zaryob.fumiha.data.BackupAttachment
import io.github.zaryob.fumiha.data.BackupBook
import io.github.zaryob.fumiha.data.BackupBookKey
import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.data.BookLocation
import io.github.zaryob.fumiha.data.DRIVE_PLACE
import io.github.zaryob.fumiha.data.ELSEWHERE_ID
import io.github.zaryob.fumiha.data.Folder
import io.github.zaryob.fumiha.data.FoundBook
import io.github.zaryob.fumiha.data.LibraryBackup
import io.github.zaryob.fumiha.data.LibraryDatabase
import io.github.zaryob.fumiha.data.NotePaperTemplate
import io.github.zaryob.fumiha.data.ReadSpan
import io.github.zaryob.fumiha.data.ReadTime
import io.github.zaryob.fumiha.data.ReadingLog
import io.github.zaryob.fumiha.data.ScannedSource
import io.github.zaryob.fumiha.data.Source
import io.github.zaryob.fumiha.data.file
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

    private val elsewhere = BackupBook(
        "e".padStart(64, '0'), BackupBookKey("emma.epub", BookFormat.EPUB, 2048L, "Emma - Bir", "Austen"), shelf = null,
        progress = 60, location = "{\"href\":\"c6\"}", opened = 700L,
        attachments = listOf(BackupAttachment("annotation", "m", "{\"v\":1,\"page\":6,\"text\":\"m\"}")), placedAt = 700L,
    )

    private fun addEmma() {
        val uri = "content://test/emma"
        val book = Book("emma-book", "emma.epub", BookFormat.EPUB, "Emma Bir", "Jane Austen", size = 2048L, modified = 1L)
        db.replaceSource(
            Source(uri, "Emma"),
            ScannedSource(listOf(Folder(uri, "root", null, "Emma")), listOf(FoundBook(book, BookLocation(uri, "root", "$uri/emma")))),
            added = 2L,
        )
    }

    @Test fun aBookOfAnotherDeviceIsKeptAndComesWithItsFile() {
        val before = db.syncLibrary(DRIVE_PLACE)
        assertEquals(null, before.held)
        db.applySync(before.library, before.library.copy(books = before.library.books + elsewhere))
        val waiting = db.snapshot().elsewhere.single()
        assertEquals("Emma - Bir", waiting.title)
        assertEquals(60, waiting.progress)
        assertEquals(1, db.snapshot().books.size)
        val kept = db.syncLibrary(DRIVE_PLACE)
        assertTrue(elsewhere in kept.library.books)
        assertTrue(elsewhere.id in kept.held!!)
        // The user's own backup file is of this device's books alone.
        assertEquals(1, db.backup().books.size)

        addEmma()
        assertEquals(emptyList<Book>(), db.snapshot().elsewhere)
        assertEquals("{\"href\":\"c6\"}", db.readingPosition("emma-book"))
        assertEquals(setOf("m"), db.readerAttachments("emma-book", "annotation").keys)
        val own = db.syncLibrary(DRIVE_PLACE)
        val record = own.library.books.single { it.key.filename == "emma.epub" }
        assertTrue(record.id in own.held!!)
        assertEquals("Emma Bir", record.key.title)
        assertEquals(700L, record.placedAt)
    }

    private fun shelves(book: String = "sync-book") = db.snapshot().let { library ->
        val on = library.books.single { it.id == book }.shelfIds
        library.shelves.filter { it.id in on }.map { it.name }
    }

    private fun LibraryBackup.on(vararg names: String) =
        copy(shelves = (shelves + names).distinct(), books = books.map { it.copy(shelf = names.firstOrNull(), shelves = names.toList()) })

    @Test fun shelvesComeAndGoWithASyncAndADeletedOneTakesNoBookWithIt() {
        db.saveShelf(null, "Deniz")
        db.setOnShelf(setOf("sync-book"), db.snapshot().shelves.single().id, on = true)
        val first = db.syncLibrary(DRIVE_PLACE).library
        assertEquals(listOf("Deniz"), first.books.single().shelves)
        db.applySync(first, first.on("Deniz", "Okul"))
        assertEquals(listOf("Deniz", "Okul"), shelves())
        val second = db.syncLibrary(DRIVE_PLACE).library
        db.applySync(second, second.on("Okul").copy(shelves = listOf("Okul")))
        assertEquals(listOf("Okul"), shelves())
        assertEquals(listOf("Okul"), db.snapshot().shelves.map { it.name })
        // A backup of the version that knew one shelf adds that one.
        db.restoreBackup(db.backup().let { old -> old.copy(books = old.books.map { it.copy(shelf = "Yaz", shelves = null) }) })
        assertEquals(listOf("Okul", "Yaz"), shelves())
        db.deleteShelf(db.snapshot().shelves.single { it.name == "Yaz" }.id)
        assertEquals(listOf("Okul"), shelves())
    }

    @Test fun aBookOfAnotherDeviceComesWithAllItsShelves() {
        val before = db.syncLibrary(DRIVE_PLACE).library
        val there = elsewhere.copy(shelf = "Deniz", shelves = listOf("Deniz", "Okul"))
        db.applySync(before, before.copy(shelves = listOf("Deniz", "Okul"), books = before.books + there))
        assertTrue(there in db.syncLibrary(DRIVE_PLACE).library.books)
        db.saveShelf(db.snapshot().shelves.first { it.name == "Deniz" }.id, "Mavi")
        addEmma()
        assertEquals(listOf("Mavi", "Okul"), shelves("emma-book"))
    }

    @Test fun aLibraryOfVersionTenKeepsEveryShelf() {
        db.saveShelf(null, "Deniz")
        addEmma()
        db.saveReadingPosition("sync-book", "{\"href\":\"c2\"}", 12)
        val before = db.snapshot().books
        val shelf = db.snapshot().shelves.single().id
        db.close()
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { old ->
            old.execSQL("DROP TABLE book_shelves")
            old.execSQL("UPDATE books SET shelf_id = ? WHERE id = 'sync-book'", arrayOf(shelf))
            old.version = 10
        }
        db = LibraryDatabase(context, name)
        assertEquals(listOf("Deniz"), shelves())
        assertEquals(emptyList<String>(), shelves("emma-book"))
        // Everything else a book has is as it was.
        val after = db.snapshot().books
        assertEquals(12, after.single { it.id == "sync-book" }.progress)
        assertEquals(before.map { listOf(it.id, it.title, it.progress, it.opened, it.pages) }, after.map { listOf(it.id, it.title, it.progress, it.opened, it.pages) })
    }

    @Test fun timeReadOnEveryDeviceIsCountedOnce() {
        db.recordReadingSession("sync-book", 1_000L, 10_000L)
        val local = db.syncLibrary(DRIVE_PLACE)
        val dune = local.library.books.single().key.file
        val other = ReadingLog.of(listOf(
            ReadTime("tablet", dune, listOf(ReadSpan(6_000L, 21_000L))),
            ReadTime("tablet", elsewhere.key.file, listOf(ReadSpan(30_000L, 35_000L))),
        ))
        repeat(2) { db.applySync(local.library, local.library.copy(books = local.library.books + elsewhere), local.log + other) }
        val stats = db.readingSessions(listOf(0L, 16_000L, 40_000L))
        assertEquals(25_000L, stats.totalMillis)
        assertEquals(listOf(15_000L, 10_000L), stats.daysMillis)
        assertEquals(mapOf("sync-book" to 20_000L, ELSEWHERE_ID + elsewhere.id to 5_000L), stats.booksMillis)
        // The pace is worked out from what was read here, beside the pages seen here.
        assertEquals(10_000L, db.readingMillis("sync-book"))
        assertEquals(local.log + other, db.syncLibrary(DRIVE_PLACE).log)
    }

    /** A library of the version before opens with all it had, and its sessions take part at once. */
    @Test fun aLibraryFromBeforeOpensWithEverythingInIt() {
        db.recordReadingSession("sync-book", 1_000L, 10_000L)
        val before = db.backup()
        val old = db.writableDatabase
        for (table in listOf("elsewhere_attachments", "elsewhere_books", "sync_held", "reading_log", "sync_device")) old.execSQL("DROP TABLE $table")
        val present = old.version
        assertTrue(present > 0)
        db.close()
        db = LibraryDatabase(context, name)
        assertEquals(before, db.backup())
        val local = db.syncLibrary(DRIVE_PLACE)
        assertEquals(10_000L, local.log.totalMillis())
        assertEquals(null, local.held)
        // The name this device reads under stays the same from then on.
        assertEquals(local.log, db.syncLibrary(DRIVE_PLACE).log)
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
