package io.github.zaryob.fumiha.data

import io.github.zaryob.fumiha.engine.BookFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LibrarySyncTest {
    private val key = BackupBookKey("dune.epub", BookFormat.EPUB, 1000L, "Dune", "Frank Herbert")
    // A book is known by the hex of its digest, 64 letters long.
    private fun id(n: String) = n.padStart(64, '0')
    private fun book(id: String, opened: Long?, location: String?, vararg marks: Pair<String, String>) = BackupBook(
        id(id), key, shelf = null, progress = opened?.let { (it % 100).toInt() }, location = location, opened = opened,
        attachments = marks.map { (slot, payload) -> BackupAttachment("annotation", slot, payload) },
    )
    private fun notebook(id: String, updatedAt: Long, title: String) =
        BackupStudyNotebook(id, title, "dot", bookId = null, bookKey = null, updatedAt = updatedAt)

    @Test
    fun thePlaceComesFromTheDeviceThatOpenedTheBookLastAndMarksFromBoth() {
        val phone = LibraryBackup(emptyList(), listOf(book("1", 10, "p10", "a" to "phone-a", "b" to "phone-b")))
        val tablet = LibraryBackup(emptyList(), listOf(book("7", 20, "p20", "b" to "tablet-b", "c" to "tablet-c")))
        val merged = mergeLibraries(phone, tablet).books.single()
        assertEquals(id("1"), merged.id)
        assertEquals("p20", merged.location)
        assertEquals(20L, merged.opened)
        assertEquals(mapOf("a" to "phone-a", "b" to "tablet-b", "c" to "tablet-c"), merged.attachments.associate { it.slot to it.payload })
    }

    @Test
    fun aBookOnlyTheOtherDeviceHasIsKeptForIt() {
        val other = book("9", 5, "p5").copy(key = key.copy(filename = "other.pdf", format = BookFormat.PDF))
        val merged = mergeLibraries(LibraryBackup(emptyList(), listOf(book("1", 1, "p1"))), LibraryBackup(listOf("Raf"), listOf(other)))
        assertEquals(2, merged.books.size)
        assertEquals(listOf("Raf"), merged.shelves)
    }

    @Test
    fun aNotebookComesFromItsLastWriterWithPagesOnlyTheOtherHas() {
        val mine = LibraryBackup(
            emptyList(), emptyList(), listOf(notebook("n", 100, "Eski")), emptyList(),
            listOf(BackupStudyPage("n", 0, "mine-0"), BackupStudyPage("n", 1, "mine-1")),
        )
        val theirs = LibraryBackup(
            emptyList(), emptyList(), listOf(notebook("n", 200, "Yeni")), emptyList(),
            listOf(BackupStudyPage("n", 0, "theirs-0")),
        )
        val merged = mergeLibraries(mine, theirs)
        assertEquals("Yeni", merged.studyNotebooks.single().title)
        assertEquals(mapOf(0 to "theirs-0", 1 to "mine-1"), merged.studyPages.associate { it.page to it.payload })
    }

    @Test
    fun settingsComeWholeFromTheDeviceChangedLastAndTheStateReadsBack() {
        val a = SyncState(LibraryBackup(emptyList(), listOf(book("1", 1, "p1"))), mapOf("r.a.size" to "19", "note" to "\"tırnak\"\n"), 50)
        val b = SyncState(LibraryBackup(emptyList(), emptyList()), mapOf("r.a.size" to "22"), 80)
        val merged = mergeSync(a, b)
        assertEquals(mapOf("r.a.size" to "22"), merged.settings)
        assertEquals(80L, merged.settingsAt)
        val again = SyncState.fromJson(a.toJson())!!
        assertEquals(a.settings, again.settings)
        assertEquals(a.library.books.single().location, again.library.books.single().location)
        assertNull(SyncState.fromJson("""{"version":99,"settings":{},"library":{}}"""))
        assertNull(SyncState.fromJson("nope"))
    }

    @Test
    fun whatOneDeviceRemovedSinceTheLastSyncStaysRemoved() {
        val base = LibraryBackup(
            emptyList(), listOf(book("1", 10, "p10", "a" to "x", "b" to "y")),
            listOf(notebook("n", 5, "Defter"), notebook("m", 5, "Öteki")), emptyList(),
            listOf(BackupStudyPage("n", 0, "n-0"), BackupStudyPage("m", 0, "m-0")),
        )
        // The phone removed mark "a"; the tablet removed notebook "m" and changed mark "b".
        val phone = base.copy(books = listOf(book("1", 10, "p10", "b" to "y")))
        val tablet = base.copy(
            books = listOf(book("1", 20, "p20", "a" to "x", "b" to "y2")),
            studyNotebooks = listOf(notebook("n", 5, "Defter")),
            studyPages = listOf(BackupStudyPage("n", 0, "n-0")),
        )
        val merged = mergeLibraries(phone, tablet, base)
        assertEquals(mapOf("b" to "y2"), merged.books.single().attachments.associate { it.slot to it.payload })
        assertEquals(listOf("n"), merged.studyNotebooks.map { it.id })
        assertEquals(listOf("n-0"), merged.studyPages.map { it.payload })
        // Without a base, nothing is taken away.
        assertEquals(2, mergeLibraries(phone, tablet).studyNotebooks.size)
    }
}
