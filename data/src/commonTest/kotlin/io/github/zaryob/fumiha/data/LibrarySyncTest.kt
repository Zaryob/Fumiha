package io.github.zaryob.fumiha.data

import io.github.zaryob.fumiha.engine.BookFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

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
    fun aNotebookBothChangedComesFromItsLastWriterWithPagesOnlyTheOtherHas() {
        val base = LibraryBackup(
            emptyList(), emptyList(), listOf(notebook("n", 50, "İlk")), emptyList(), listOf(BackupStudyPage("n", 0, "base-0")),
        )
        val mine = LibraryBackup(
            emptyList(), emptyList(), listOf(notebook("n", 100, "Eski")), emptyList(),
            listOf(BackupStudyPage("n", 0, "mine-0"), BackupStudyPage("n", 1, "mine-1")),
        )
        val theirs = LibraryBackup(
            emptyList(), emptyList(), listOf(notebook("n", 200, "Yeni")), emptyList(),
            listOf(BackupStudyPage("n", 0, "theirs-0")),
        )
        val merged = mergeLibraries(mine, theirs, base)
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

    @Test
    fun theSideThatChangedNothingSinceTheLastSyncGivesWay() {
        val base = LibraryBackup(
            emptyList(), listOf(book("1", 10, "p10", "a" to "old")),
            listOf(notebook("n", 5, "Defter")), emptyList(), listOf(BackupStudyPage("n", 0, "old-0"), BackupStudyPage("n", 1, "old-1")),
        )
        // The phone wrote on mark "a" and page 0; the tablet only opened the book later and renamed the notebook.
        val phone = base.copy(
            books = listOf(book("1", 10, "p10", "a" to "new")),
            studyPages = listOf(BackupStudyPage("n", 0, "new-0"), BackupStudyPage("n", 1, "old-1")),
        )
        val tablet = base.copy(
            books = listOf(book("7", 30, "p30", "a" to "old")),
            studyNotebooks = listOf(notebook("n", 90, "Yeni ad")),
        )
        for (merged in listOf(mergeLibraries(phone, tablet, base), mergeLibraries(tablet, phone, base))) {
            assertEquals("new", merged.books.single().attachments.single().payload)
            assertEquals("p30", merged.books.single().location)
            assertEquals("Yeni ad", merged.studyNotebooks.single().title)
            assertEquals(mapOf(0 to "new-0", 1 to "old-1"), merged.studyPages.associate { it.page to it.payload })
        }
    }

    @Test
    fun thePlaceSavedLastStandsNotTheBookOpenedLast() {
        val base = LibraryBackup(emptyList(), listOf(book("1", 5, "p5").copy(placedAt = 500)))
        // The phone read on from ten to twelve; the tablet opened the book at eleven and turned one page.
        val phone = LibraryBackup(emptyList(), listOf(book("1", 1000, "p80").copy(placedAt = 1200)))
        val tablet = LibraryBackup(emptyList(), listOf(book("7", 1100, "p6").copy(placedAt = 1101)))
        for (merged in listOf(mergeLibraries(phone, tablet, base), mergeLibraries(tablet, phone, base))) {
            assertEquals("p80", merged.books.single().location)
            assertEquals(1200L, merged.books.single().placedAt)
        }
        // A place kept before its time was written is still judged by when the book was opened.
        val old = LibraryBackup(emptyList(), listOf(book("7", 1100, "p6")))
        assertEquals("p6", mergeLibraries(phone, old, base).books.single().location)
        // The time goes into the file and comes back out of it.
        val again = SyncState.read(SyncState(phone, emptyMap(), 0).toJson())
        assertEquals(1200L, again.library.books.single().placedAt)
    }

    @Test
    fun theFirstNotebookOfTwoNewInstallsIsKeptTwice() {
        val phone = LibraryBackup(
            emptyList(), emptyList(), listOf(notebook("nb-default", 10, "Notlar")), emptyList(),
            listOf(BackupStudyPage("nb-default", 0, "phone-0")),
        )
        val tablet = LibraryBackup(
            emptyList(), emptyList(), listOf(notebook("nb-default", 20, "Notlar")), emptyList(),
            listOf(BackupStudyPage("nb-default", 0, "tablet-0"), BackupStudyPage("nb-default", 1, "tablet-1")),
        )
        val merged = mergeLibraries(phone, tablet)
        assertEquals(2, merged.studyNotebooks.size)
        assertEquals(setOf("phone-0", "tablet-0", "tablet-1"), merged.studyPages.mapTo(HashSet()) { it.payload })
        val copy = merged.studyNotebooks.single { it.id != "nb-default" }.id
        assertEquals(listOf("phone-0"), merged.studyPages.filter { it.notebookId == "nb-default" }.map { it.payload })
        assertEquals(listOf("tablet-0", "tablet-1"), merged.studyPages.filter { it.notebookId == copy }.map { it.payload })
        // Once both agreed on it, the same notebook is one notebook again.
        assertEquals(1, mergeLibraries(phone, phone.copy(studyNotebooks = listOf(notebook("nb-default", 30, "Notlar"))), phone).studyNotebooks.size)
    }

    private fun state(library: LibraryBackup, generation: String = "") = SyncState(library, emptyMap(), 0, generation)

    @Test
    fun aCloudCopyThatCannotBeReadStopsTheSyncInsteadOfBeingWrittenOver() {
        val local = state(LibraryBackup(emptyList(), listOf(book("1", 1, "p1"))))
        assertFailsWith<SyncUnreadableException> { planSync(local, listOf("""{"version":99,"settings":{},"library":{}}"""), null) }
        assertFailsWith<SyncUnreadableException> { planSync(local, listOf("nope"), null) }
        val withUnknownBook = state(LibraryBackup(emptyList(), listOf(book("2", 2, "p2")))).toJson().replace("\"EPUB\"", "\"HOLOGRAM\"")
        assertNotEquals(state(LibraryBackup(emptyList(), listOf(book("2", 2, "p2")))).toJson(), withUnknownBook)
        assertFailsWith<SyncUnreadableException> { planSync(local, listOf(withUnknownBook), null) }
        // No copy at all starts a new one.
        val fresh = planSync(local, emptyList(), null)
        assertTrue(fresh.write)
        assertTrue(fresh.merged.generation.isNotEmpty())
        assertEquals(fresh.merged, SyncState.read(fresh.merged.toJson()))
    }

    @Test
    fun whatThisDeviceKeptOfAnOldCloudCopyIsNotHeldAgainstANewOne() {
        val mine = LibraryBackup(emptyList(), emptyList(), listOf(notebook("n", 5, "Defter")), emptyList(), listOf(BackupStudyPage("n", 0, "n-0")))
        val base = state(mine, "old").toJson()
        // Another device deleted the copy and a third started a new, empty one.
        val plan = planSync(state(mine), listOf(state(LibraryBackup(emptyList(), emptyList()), "new").toJson()), base)
        assertEquals(listOf("n"), plan.merged.library.studyNotebooks.map { it.id })
        assertEquals("new", plan.merged.generation)
        // Against the same copy the base counts: the notebook was removed on the other device.
        val same = planSync(state(mine), listOf(state(LibraryBackup(emptyList(), emptyList()), "old").toJson()), base)
        assertTrue(same.merged.library.studyNotebooks.isEmpty())
    }

    @Test
    fun versionsTheCloudKeptSideBySideAreJoined() {
        val a = state(LibraryBackup(emptyList(), listOf(book("1", 1, "p1", "a" to "x"))), "g")
        val b = state(LibraryBackup(emptyList(), listOf(book("1", 2, "p2", "b" to "y"))), "g")
        val plan = planSync(state(LibraryBackup(emptyList(), emptyList())), listOf(a.toJson(), b.toJson()), a.toJson())
        assertTrue(plan.write)
        assertEquals(setOf("a", "b"), plan.merged.library.books.single().attachments.mapTo(HashSet()) { it.slot })
    }

    @Test
    fun whatChangedHereWhileTheSyncWasAwayIsLeftAlone() {
        val local = LibraryBackup(
            emptyList(), listOf(book("1", 10, "p10", "a" to "x", "b" to "y", "c" to "z")),
            listOf(notebook("n", 5, "Defter")), emptyList(), listOf(BackupStudyPage("n", 0, "n-0"), BackupStudyPage("n", 1, "n-1")),
        )
        // Meanwhile the pen wrote on mark "a" and page 1.
        val current = local.copy(
            books = listOf(book("1", 10, "p10", "a" to "x-pen", "b" to "y", "c" to "z")),
            studyPages = listOf(BackupStudyPage("n", 0, "n-0"), BackupStudyPage("n", 1, "n-1-pen")),
        )
        // The other device changed "a" and "b", removed "c", and changed both pages.
        val merged = local.copy(
            books = listOf(book("1", 10, "p10", "a" to "x-other", "b" to "y-other")),
            studyPages = listOf(BackupStudyPage("n", 0, "n-0-other"), BackupStudyPage("n", 1, "n-1-other")),
        )
        val changes = syncChanges(local, current, merged)
        assertEquals(listOf("b" to "y-other"), changes.putAttachments.map { it.attachment.slot to it.attachment.payload })
        assertEquals(listOf("c"), changes.removeAttachments.map { it.attachment.slot })
        assertEquals(listOf("n-0-other"), changes.putPages.map { it.payload })
        assertTrue(changes.places.isEmpty())
        assertTrue(changes.putNotebooks.isEmpty())
        assertTrue(syncChanges(local, local, local).let { !it.touchesNotebooks && it.touchedBooks.isEmpty() })
    }

    // The profile travels as one optional part of the same file; see SyncProfile.

    private fun profile(
        updatedAt: Long,
        name: String = "Ada",
        photo: String = "",
        hash: String = "",
        removed: Boolean? = null,
    ) = SyncProfile(
        name = name, bio = "Kıyıda bir yaz", genres = listOf("Şiir", "Roman"), current = "Dune",
        accent = "sage", photoHash = hash, photo = photo, updatedAt = updatedAt, photoRemoved = removed,
    )

    private fun profileState(profile: SyncProfile?) =
        SyncState(LibraryBackup(emptyList(), listOf(book("1", 1, "p1"))), emptyMap(), 0, "", profile)

    @Test
    fun theProfileAndItsPhotoGoIntoTheFileOnceAndComeBackOut() {
        val photo = "aGVsbG8taGVsbG8="
        val profile = profile(updatedAt = 70, photo = photo, hash = "abc123")
        val raw = profileState(profile).toJson()
        // One copy of the photo, not one in the state and another in the file.
        assertEquals(1, raw.windowed(photo.length).count { it == photo })
        val again = SyncState.read(raw)
        assertEquals(profile, again.profile)
        assertEquals("p1", again.library.books.single().location)
        // A file with no photo carries no photo bytes at all.
        val noPhoto = SyncState.read(profileState(profile(updatedAt = 71, hash = "")).toJson()).profile!!
        assertTrue(noPhoto.photo.isEmpty())
        assertTrue(noPhoto.photoHash.isEmpty())
    }

    @Test
    fun theProfileSavedLastWinsAndATieKeepsThisDevice() {
        val older = profileState(profile(updatedAt = 10, name = "Eski"))
        val newer = profileState(profile(updatedAt = 20, name = "Yeni"))
        assertEquals("Yeni", mergeSync(older, newer).profile!!.name)
        assertEquals("Yeni", mergeSync(newer, older).profile!!.name)
        // The same moment on both devices: each keeps the profile it holds.
        val tie = profileState(profile(updatedAt = 20, name = "Burada"))
        assertEquals("Burada", mergeSync(tie, newer).profile!!.name)
        assertEquals("Yeni", mergeSync(newer, tie).profile!!.name)
    }

    @Test
    fun aDeviceThatNeverSavedAProfileNeverWritesOverOneThatWasSaved() {
        val untouched = profileState(profile(updatedAt = 0, name = ""))
        val saved = profileState(profile(updatedAt = 50, name = "Ada"))
        assertEquals("Ada", mergeSync(untouched, saved).profile!!.name)
        assertEquals("Ada", mergeSync(saved, untouched).profile!!.name)
        // No profile at all on the other side is not a profile either.
        assertEquals("Ada", mergeSync(saved, profileState(null)).profile!!.name)
        assertEquals("Ada", mergeSync(profileState(null), saved).profile!!.name)
        // Nothing saved on either side leaves nothing to carry.
        assertEquals(null, mergeSync(profileState(null), untouched).profile)
    }

    @Test
    fun removingThePhotoTravelsToTheOtherDevice() {
        val withPhoto = profileState(profile(updatedAt = 10, photo = "cGhvdG8=", hash = "h1"))
        val without = profileState(profile(updatedAt = 20, name = "Ada", removed = true))
        val merged = mergeSync(withPhoto, without).profile!!
        assertEquals("", merged.photo)
        assertEquals("", merged.photoHash)
        assertEquals(20L, merged.updatedAt)
        // The older photo does not come back, whichever way round the merge runs.
        assertEquals("", mergeSync(without, withPhoto).profile!!.photo)
    }

    @Test
    fun aProfileSavedWithoutAPhotoKeepsTheOtherDevicesPhoto() {
        // A new device saves a name and a bio; it never had a photo, so its silence about the
        // photo is not a removal and must not wipe the one the other device holds.
        val withPhoto = profileState(profile(updatedAt = 10, photo = "cGhvdG8=", hash = "h1", removed = false))
        val without = profileState(profile(updatedAt = 20, name = "Ada Lovelace", removed = false))
        val there = mergeSync(withPhoto, without).profile!!
        assertEquals("Ada Lovelace", there.name)
        assertEquals(20L, there.updatedAt)
        assertEquals("cGhvdG8=", there.photo)
        assertEquals("h1", there.photoHash)
        // And the same when the photo-carrying side is this device.
        val here = mergeSync(without, withPhoto).profile!!
        assertEquals("cGhvdG8=", here.photo)
        assertEquals("h1", here.photoHash)
    }

    @Test
    fun aFileFromBeforeRemovalWasStatedStillMeansThePhotoWasRemoved() {
        // Old files have no photoRemoved key at all; that silence is the old meaning: removed.
        val withPhoto = profileState(profile(updatedAt = 10, photo = "cGhvdG8=", hash = "h1"))
        val older = profileState(profile(updatedAt = 20, name = "Ada"))
        assertEquals("", mergeSync(withPhoto, older).profile!!.photo)
        assertEquals("", mergeSync(older, withPhoto).profile!!.photo)
    }

    @Test
    fun whatTheProfileSaysAboutItsPhotoSurvivesTheFile() {
        fun readBack(removed: Boolean?) =
            SyncState.read(profileState(profile(updatedAt = 30, removed = removed)).toJson()).profile!!
        assertEquals(false, readBack(false).photoRemoved)
        assertEquals(true, readBack(true).photoRemoved)
        assertEquals(null, readBack(null).photoRemoved)
    }

    @Test
    fun aFileWrittenByAnOlderVersionStillReadsAndThisDevicesProfileSurvives() {
        val mine = profileState(profile(updatedAt = 40, photo = "cGhvdG8=", hash = "h1"))
        // An older app reads the same file and writes it back without the profile field.
        val rewritten = mine.copy(profile = null)
        val raw = rewritten.toJson()
        val read = SyncState.read(raw)
        assertEquals(null, read.profile)
        assertEquals("p1", read.library.books.single().location)

        val plan = planSync(mine, listOf(raw), base = null)
        assertEquals(mine.profile, plan.merged.profile)
        // The profile was not in the cloud copy, so this device puts it back.
        assertTrue(plan.write)
        assertEquals(mine.profile, SyncState.read(plan.merged.toJson()).profile)

        // And if the older app rewrites it again after that, the profile comes back again.
        val again = planSync(mine, listOf(raw), base = plan.merged.toJson())
        assertEquals(mine.profile, again.merged.profile)
        assertTrue(again.write)
    }
}
