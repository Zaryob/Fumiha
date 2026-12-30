package io.github.zaryob.fumiha.data

import io.github.zaryob.fumiha.engine.BookFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A book on several shelves, in backups and between devices of this version and of the one that knew one shelf. */
class BookShelvesTest {
    private val key = BackupBookKey("dune.epub", BookFormat.EPUB, 1000L, "Dune", "Frank Herbert")
    private val id = "1".padStart(64, '0')
    private fun book(vararg shelves: String) =
        BackupBook(id, key, shelves.firstOrNull(), 5, "p5", 5, emptyList(), 5, shelves.toList())
    private fun oldBook(shelf: String?) = book().copy(shelf = shelf, shelves = null)
    private fun library(book: BackupBook, vararg more: String) = LibraryBackup((book.onShelves + more).distinct(), listOf(book))
    private fun LibraryBackup.on() = books.single().onShelves.toSet()
    private fun merged(mine: BackupBook, theirs: BackupBook, old: BackupBook?) =
        mergeLibraries(library(mine), library(theirs), old?.let { library(it) }).on()

    @Test
    fun theListIsWrittenBesideTheOneShelfOlderVersionsRead() {
        val json = library(book("Deniz", "Okul")).toJson()
        assertTrue(""""shelf":"Deniz","shelves":["Deniz","Okul"]""" in json, json)
        assertEquals(listOf("Deniz", "Okul"), LibraryBackup.fromJson(json).books.single().shelves)
        // On no shelf is said; on one shelf, by an older version, says nothing of the others.
        assertEquals(emptyList(), LibraryBackup.fromJson(library(book()).toJson()).books.single().shelves)
        val old = LibraryBackup.fromJson(library(oldBook("Deniz")).toJson()).books.single()
        assertNull(old.shelves)
        assertEquals(listOf("Deniz"), old.onShelves)
    }

    @Test
    fun aShelfEitherDeviceAddsIsKeptAndOneEitherRemovesIsGone() {
        assertEquals(setOf("Deniz", "Okul", "Yaz"), merged(book("Deniz", "Okul"), book("Deniz", "Yaz"), book("Deniz")))
        assertEquals(setOf("Deniz"), merged(book("Deniz", "Okul"), book("Deniz"), book("Deniz", "Okul")))
        assertEquals(setOf("Deniz"), merged(book("Deniz"), book("Deniz", "Okul"), book("Deniz", "Okul")))
        assertEquals(emptySet(), merged(book(), book("Deniz"), book("Deniz")))
        // One device removed one, the other added another.
        assertEquals(setOf("Yaz"), merged(book(), book("Deniz", "Yaz"), book("Deniz")))
        // Never agreed on, or agreed on by a version that knew one shelf: nothing is taken for removed.
        assertEquals(setOf("Deniz", "Okul"), merged(book("Deniz"), book("Okul"), null))
        assertEquals(setOf("Deniz", "Okul"), merged(book("Okul"), book("Deniz"), oldBook("Deniz")))
        // The case of the letters makes no other shelf.
        assertEquals(setOf("Deniz"), merged(book("Deniz"), book("deniz"), null))
    }

    @Test
    fun anOlderDeviceThatWritesTheBookBackTakesNoShelfAway() {
        val all = book("Deniz", "Okul", "Yaz")
        assertEquals(setOf("Deniz", "Okul", "Yaz"), merged(all, oldBook("Deniz"), all))
        assertEquals(setOf("Deniz", "Okul", "Yaz"), merged(all, oldBook(null), all))
        // The shelf it put the book on is one more.
        assertEquals(setOf("Deniz", "Okul", "Yaz", "Bilim"), merged(all, oldBook("Bilim"), all))
        // The list comes back into the file.
        assertEquals(setOf("Deniz", "Okul", "Yaz"), mergeLibraries(library(all), library(oldBook("Deniz")), library(all)).books.single().shelves!!.toSet())
    }

    @Test
    fun aRemovalHereWinsOverWhatAnOlderDeviceStillWrites() {
        assertEquals(setOf("Okul"), merged(book("Okul"), oldBook("Deniz"), book("Deniz", "Okul")))
        assertEquals(emptySet(), merged(book(), oldBook("Deniz"), book("Deniz")))
        // Agreed on, and named again by the older one: it may be there anew, so it is not lost.
        assertEquals(setOf("Okul", "Deniz"), merged(book("Okul"), oldBook("Deniz"), book("Okul")))
    }

    @Test
    fun aRemovedOrRenamedShelfGoesEverywhereUnlessABookIsStillOnIt() {
        val base = library(book("Deniz"), "Eski")
        assertEquals(listOf("Deniz"), mergeLibraries(library(book("Deniz")), base, base).shelves)
        assertEquals(listOf("Deniz"), mergeLibraries(base, library(book("Deniz")), base).shelves)
        val renamed = mergeLibraries(library(book("Mavi"), "Eski"), base, base)
        assertEquals(setOf("Mavi", "Eski"), renamed.shelves.toSet())
        assertEquals(setOf("Mavi"), renamed.on())
        // Meanwhile the other device put a book on it.
        val filled = mergeLibraries(library(book()), library(book("Eski")), library(book(), "Eski"))
        assertEquals(listOf("Eski"), filled.shelves)
        assertEquals(setOf("Eski"), filled.on())
        // Without anything agreed on, every shelf of both stays.
        assertEquals(setOf("Deniz", "Eski"), mergeLibraries(library(book("Deniz")), base).shelves.toSet())
    }

    @Test
    fun onlyWhatDiffersIsWrittenAndWhatChangedMeanwhileStays() {
        val local = library(book("Deniz", "Okul"), "Eski")
        val merged = library(book("Okul", "Yaz"))
        val changes = syncChanges(local, local, merged)
        assertEquals(listOf("Yaz"), changes.putOnShelves.map { it.shelf })
        assertEquals(listOf("Deniz"), changes.takeOffShelves.map { it.shelf })
        assertEquals(setOf("Deniz", "Eski"), changes.removeShelves.toSet())
        // Put on "Bilim" and taken from "Okul" while the sync was away.
        val current = library(book("Deniz", "Bilim"), "Eski")
        val later = syncChanges(local, current, merged)
        assertEquals(listOf("Yaz"), later.putOnShelves.map { it.shelf })
        assertEquals(listOf("Deniz"), later.takeOffShelves.map { it.shelf })
        // A record that knows one shelf takes the book from none.
        assertTrue(syncChanges(local, local, library(oldBook("Okul"))).takeOffShelves.isEmpty())
    }

    @Test
    fun anotherCopyOfTheFileThatStandsOnFewerShelvesIsNotTakenForARemoval() {
        val other = book().copy(id = "2".padStart(64, '0'))
        val copies = listOf(SyncCopy(other.id, key, true, 9))
        val taken = takeSync(library(book("Deniz")), library(other), library(book("Deniz")), copies)
        assertTrue(other.id !in taken.held)
    }

    /** A device of this version, or an [old] one, with the one book and a cloud between them. */
    private inner class Device(var mine: BackupBook, val old: Boolean = false) {
        var names = mine.onShelves
        private var base: String? = null
        private var held: Set<String>? = emptySet()

        /** Whether the cloud's file was written. */
        fun sync(cloud: Array<String?>): Boolean {
            val local = SyncState(LibraryBackup(names, listOf(mine)), emptyMap(), 0L)
            if (old) {
                // It reads no list of shelves, keeps its own shelf, and writes the file back without the list.
                val remote = SyncState.read(cloud[0]!!)
                val theirs = remote.library.books.single()
                val shelf = mine.shelf ?: theirs.shelf
                if ((shelf != null) == (theirs.shelf != null)) return false
                cloud[0] = remote.copy(library = LibraryBackup((names + remote.library.shelves).distinct(), listOf(mine.copy(shelf = shelf)))).toJson()
                return true
            }
            val plan = planSync(local, listOfNotNull(cloud[0]), base, held)
            val json = plan.merged.toJson()
            if (plan.write) cloud[0] = json
            val taken = takeSync(local.library, local.library, plan.merged.library, listOf(SyncCopy(mine.id, key, true, mine.opened)))
            val off = taken.changes.takeOffShelves.map { it.shelf }
            val on = mine.onShelves - off.toSet() + taken.changes.putOnShelves.map { it.shelf }
            mine = mine.copy(shelf = on.firstOrNull(), shelves = on)
            names = (names + plan.merged.library.shelves).distinct() - taken.changes.removeShelves.toSet()
            base = json
            held = taken.held
            return plan.write
        }

        fun put(vararg shelves: String) { mine = book(*shelves); names = (names + shelves).distinct() }
    }

    @Test
    fun twoDevicesComeToTheSameShelvesAndThenRest() {
        val cloud = arrayOf<String?>(null)
        val phone = Device(book("Deniz"))
        val tablet = Device(book("Okul"))
        phone.sync(cloud); tablet.sync(cloud); phone.sync(cloud)
        assertEquals(setOf("Deniz", "Okul"), phone.mine.onShelves.toSet())
        assertEquals(setOf("Deniz", "Okul"), tablet.mine.onShelves.toSet())
        phone.put("Okul")
        phone.sync(cloud); tablet.sync(cloud)
        assertEquals(listOf("Okul"), tablet.mine.onShelves)
        repeat(3) { assertFalse(phone.sync(cloud)); assertFalse(tablet.sync(cloud)) }
        assertEquals(listOf("Okul"), phone.mine.onShelves)
    }

    @Test
    fun anOlderDeviceBetweenTwoLosesNoShelf() {
        val cloud = arrayOf<String?>(null)
        val phone = Device(book("Deniz", "Okul"))
        val tablet = Device(book())
        val old = Device(oldBook("Deniz"), old = true)
        phone.sync(cloud); tablet.sync(cloud)
        // As an older version writes it back.
        cloud[0] = SyncState.read(cloud[0]!!).let { it.copy(library = LibraryBackup(it.library.shelves, listOf(oldBook("Deniz")))) }.toJson()
        tablet.sync(cloud); phone.sync(cloud)
        for (device in listOf(phone, tablet)) assertEquals(setOf("Deniz", "Okul"), device.mine.onShelves.toSet())
        // Taken from its last shelf here, the older one names its own again: it cannot be told from a new one, and stays.
        phone.put()
        phone.sync(cloud)
        assertEquals(emptyList(), SyncState.read(cloud[0]!!).library.books.single().onShelves)
        assertTrue(old.sync(cloud))
        phone.sync(cloud)
        assertEquals(listOf("Deniz"), phone.mine.onShelves)
    }

    @Test
    fun theBooksOfOtherDevicesFollowAShelfRenamedOrRemovedHere() {
        assertEquals(listOf("Mavi", "Okul"), book("Deniz", "Okul").withShelfChanged("deniz", "Mavi").shelves)
        assertEquals(listOf("Okul"), book("Deniz", "Okul").withShelfChanged("Deniz", null).shelves)
        assertEquals("Okul", book("Deniz", "Okul").withShelfChanged("Deniz", null).shelf)
        assertNull(oldBook("Deniz").withShelfChanged("Deniz", null).shelves)
        val names = listOf("Deniz \"mavi\"", "本棚\\")
        assertEquals(names, readShelves(writeShelves(names)))
        assertEquals(emptyList(), readShelves(writeShelves(emptyList())))
    }
}
