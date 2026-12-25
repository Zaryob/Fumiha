package io.github.zaryob.fumiha.data

import io.github.zaryob.fumiha.engine.BookFormat
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Several devices and clouds from end to end. A [Device] keeps what the apps keep in their databases
 * and does in a sync what they do there, with the same shared code deciding all of it.
 */
class SyncDevicesTest {
    private class Cloud { var text: String? = null; var writes = 0; fun state() = SyncState.read(text!!) }

    /** The same file as each system reads its title. */
    private fun file(name: String, title: String = name) = BackupBookKey("$name.epub", BookFormat.EPUB, 1000L + name.length, title, "Yazar")

    private val wagner = file("wagner", "Wagner Olayı Bir")
    private val wagnerOnPhone = wagner.copy(title = "Wagner Olayı - Bir", author = "")

    private open class Device(val name: String, vararg val clouds: Cloud) {
        /** Books whose file is here, those with nothing kept of them too. */
        var own = emptyList<BackupBook>()
        var elsewhere = emptyList<BackupBook>()
        var log = ReadingLog.EMPTY
        var notebooks = emptyList<BackupStudyNotebook>()
        var entries = emptyList<BackupStudyEntry>()
        val held = HashMap<Cloud, Set<String>>()
        val agreed = HashMap<Cloud, String>()
        private var ids = 0

        fun book(key: BackupBookKey) = own.single { it.key.file == key.file }
        fun marks(key: BackupBookKey) = (own + elsewhere).single { it.key.file == key.file }.attachments.associate { it.slot to it.payload }

        private fun copies() = own.map { SyncCopy(it.id, it.key, true, it.opened) }

        fun library(): LibraryBackup {
            val known = held.values.flatten().toSet()
            val kept = own.filter { it.id in known || it.location != null || it.progress != null || it.attachments.isNotEmpty() }
            return LibraryBackup(emptyList(), kept + elsewhere, notebooks, entries)
        }

        fun add(key: BackupBookKey) {
            var book = BackupBook("$name${ids++}".padStart(64, '0'), key, null, null, null, null, emptyList())
            elsewhere.firstOrNull { it.key.file == key.file }?.let { waiting ->
                book = joinBooks(book, waiting)
                elsewhere = elsewhere - waiting
                for ((cloud, known) in held) if (waiting.id in known) held[cloud] = known + book.id
            }
            own = own + book
        }

        /** Says whether what was kept of the book is kept on for the other devices. */
        fun remove(key: BackupBookKey): Boolean {
            val book = book(key)
            own = own - book
            val shared = held.values.any { book.id in it }
            if (shared) elsewhere = elsewhere + book
            return shared
        }

        fun change(key: BackupBookKey, how: (BackupBook) -> BackupBook) { own = own.map { if (it.key.file == key.file) how(it) else it } }
        fun mark(key: BackupBookKey, slot: String, payload: String?, kind: String = "annotation") = change(key) { book ->
            val left = book.attachments.filterNot { it.slot == slot && it.kind == kind }
            book.copy(attachments = if (payload == null) left else left + BackupAttachment(kind, slot, payload))
        }

        fun place(key: BackupBookKey, location: String, at: Long, progress: Int = 5) =
            change(key) { it.copy(location = location, placedAt = at, opened = at, progress = progress) }

        fun read(key: BackupBookKey, start: Long, minutes: Long) {
            log += ReadingLog.of(listOf(ReadTime(name, key.file, listOf(ReadSpan(start, start + minutes * 60_000)))))
        }

        open fun sync(vararg reached: Cloud = clouds.toList().toTypedArray()) {
            var brought = false
            for (cloud in reached) brought = pass(cloud)
            if (reached.size > 1 && brought) pass(reached.first())
        }

        fun pass(cloud: Cloud, meanwhile: () -> Unit = {}): Boolean {
            val local = library()
            val known = held[cloud]
            val plan = planSync(SyncState(local, emptyMap(), 0L, readingLog = log.takeIf { !it.isEmpty }), listOfNotNull(cloud.text), agreed[cloud], known)
            val json = plan.merged.toJson()
            if (plan.write) { cloud.text = json; cloud.writes++ }
            meanwhile()
            val taken = takeSync(local, library(), plan.merged.library, copies())
            val changes = taken.changes
            own = own.map { book ->
                var next = book
                changes.places.firstOrNull { taken.own[it.id] == book.id }?.let {
                    next = next.copy(progress = it.progress ?: next.progress, location = it.location ?: next.location,
                        opened = it.opened ?: next.opened, placedAt = it.placedAt ?: next.placedAt)
                }
                val gone = (changes.removeAttachments + changes.putAttachments).filter { taken.own[it.book.id] == book.id }
                    .mapTo(HashSet()) { it.attachment.kind to it.attachment.slot }
                next.copy(attachments = next.attachments.filter { (it.kind to it.slot) !in gone } +
                    changes.putAttachments.filter { taken.own[it.book.id] == book.id }.map { it.attachment })
            }
            val put = taken.putElsewhere.associateBy { it.key.file }
            elsewhere = elsewhere.filter { it.id !in taken.dropElsewhere && it.key.file !in put } + put.values
            notebooks = notebooks.filter { nb -> changes.putNotebooks.none { it.id == nb.id } && nb.id !in changes.binNotebooks } + changes.putNotebooks
            entries = entries.filter { e -> changes.putEntries.none { it.id == e.id } && e.id !in changes.removeEntries } + changes.putEntries
            plan.merged.readingLog?.let { log += it }
            held[cloud] = taken.held
            agreed[cloud] = json
            return plan.brought
        }
    }

    /**
     * The app as it was before reading time was synced: it knows a book by its title and author too,
     * shows and keeps no other books, counts everything it last saw as its own, and writes the file
     * back without what it does not know.
     */
    private class OldDevice(name: String, val cloud: Cloud) : Device(name, cloud) {
        override fun sync(vararg reached: Cloud) {
            val remote = cloud.text?.let { SyncState.read(it) }
            val base = agreed[cloud]?.let { SyncState.read(it) }?.library?.books.orEmpty().associateBy { it.key }
            val mine = library().books.associateBy { it.key }
            val theirs = remote?.library?.books.orEmpty().associateBy { it.key }
            fun one(book: BackupBook?) = LibraryBackup(emptyList(), listOfNotNull(book))
            val merged = (mine.keys + theirs.keys).map { key ->
                val here = mine[key]
                val there = theirs[key]
                if (here == null || there == null) (here ?: there)!!
                else mergeLibraries(one(here), one(there), if (agreed[cloud] == null) null else one(base[key] ?: here.copy(attachments = emptyList()))).books.single()
            }
            val state = SyncState(LibraryBackup(emptyList(), merged), emptyMap(), 0L, remote?.generation ?: "g")
            cloud.text = state.toJson()
            agreed[cloud] = state.toJson()
            own = own.map { book -> merged.firstOrNull { it.key == book.key }?.copy(id = book.id) ?: book }
        }
    }

    private val day = 86_400_000L
    private val hour = 3_600_000L

    // Reading time

    @Test
    fun timeReadOnThreeDevicesAndTwoCloudsIsTheSameEverywhereAndCountedOnce() {
        val icloud = Cloud(); val drive = Cloud()
        val phone = Device("phone", icloud, drive)
        val pad = Device("pad", icloud)
        val tablet = Device("tablet", drive)
        val dune = file("dune")
        phone.read(dune, 10 * hour, 30)
        tablet.read(dune, 10 * hour + 15 * 60_000, 30) // a quarter of an hour of it at once with the phone
        pad.read(wagner, 20 * hour, 60)
        tablet.read(wagner, day + hour, 10)
        for (order in listOf(listOf(pad, tablet, phone), listOf(phone, tablet, pad), listOf(tablet, phone, pad))) {
            repeat(3) { order.forEach { it.sync() } }
        }
        for (device in listOf(phone, pad, tablet)) {
            val log = device.log
            assertEquals((45 + 60 + 10) * 60_000L, log.totalMillis(), device.name)
            assertEquals(listOf(105 * 60_000L, 10 * 60_000L), log.daysMillis(listOf(0, day, 2 * day)), device.name)
            assertEquals(mapOf(dune.file to 45 * 60_000L, wagner.file to 70 * 60_000L), log.booksMillis(), device.name)
            assertEquals(mapOf(wagner.file to 10 * 60_000L), log.booksMillis(day, 2 * day), device.name)
            assertEquals(2, readingStreakDays(log))
        }
        val writes = icloud.writes + drive.writes
        repeat(3) { phone.sync(); pad.sync(); tablet.sync() }
        assertEquals(writes, icloud.writes + drive.writes)
    }

    private fun readingStreakDays(log: ReadingLog) =
        io.github.zaryob.fumiha.state.readingStreakDays(log.daysMillis(listOf(0, day, 2 * day)))

    @Test
    fun anOldAppBetweenDropsTheTimeAndItIsPutBack() {
        val drive = Cloud()
        val phone = Device("phone", drive)
        val tablet = Device("tablet", drive)
        val old = OldDevice("old", drive)
        phone.read(file("dune"), 0, 10); tablet.read(file("dune"), hour, 10)
        phone.sync(); tablet.sync(); phone.sync()
        old.sync()
        assertNull(drive.state().readingLog)
        assertNotNull(drive.state().library)
        phone.sync()
        // The phone knows the tablet's time as well and puts back both.
        assertEquals(20 * 60_000L, drive.state().readingLog!!.totalMillis())
        old.sync(); tablet.sync(); phone.sync()
        assertEquals(20 * 60_000L, phone.log.totalMillis())
        assertEquals(phone.log, tablet.log)
    }

    @Test
    fun aRemovedBookKeepsItsTimeAndAnEmptyDeviceGetsAllOfIt() {
        val drive = Cloud()
        val phone = Device("phone", drive)
        val dune = file("dune")
        phone.add(dune); phone.place(dune, "p9", 9, progress = 100); phone.read(dune, 0, 25)
        phone.sync()
        phone.remove(dune)
        phone.sync()
        assertEquals(25 * 60_000L, phone.log.totalMillis())
        val fresh = Device("fresh", drive)
        fresh.sync(); phone.sync()
        assertEquals(phone.log, fresh.log)
        assertEquals(100, fresh.elsewhere.single().progress)
        assertTrue(fresh.own.isEmpty())
    }

    @Test
    fun clocksThatDifferLoseNoTime() {
        val drive = Cloud()
        val phone = Device("phone", drive)
        val tablet = Device("tablet", drive) // its clock is three days ahead
        phone.read(file("dune"), 5 * day, 20); tablet.read(file("dune"), 8 * day, 20)
        repeat(2) { tablet.sync(); phone.sync() }
        assertEquals(40 * 60_000L, phone.log.totalMillis())
        assertEquals(phone.log, tablet.log)
    }

    @Test
    fun aDeviceCopiedToANewOneDoesNotDoubleItsPast() {
        // Two phones restored from one backup, each naming itself afresh, hold the same past.
        val a = ReadingLog.of(listOf(ReadTime("a", file("dune").file, listOf(ReadSpan(0, 100), ReadSpan(500, 700)))))
        val b = ReadingLog.of(listOf(ReadTime("b", file("dune").file, listOf(ReadSpan(0, 100), ReadSpan(500, 700)))))
        assertEquals(300L, (a + b).totalMillis())
        assertEquals(300L, (a + b).booksMillis().values.single())
    }

    @Test
    fun aLogReadsBackAsItWasWrittenAndOneHalfReadStopsTheSync() {
        val odd = BackupBookKey("a \"library\": b\\.txt", BookFormat.TXT, 0, "Başlık", "Yazar")
        val log = ReadingLog.of(listOf(
            ReadTime("x", odd.file, listOf(ReadSpan(1_765_000_000_000, 1_765_000_600_001), ReadSpan(1_765_100_000_000, 1_765_100_000_001))),
            ReadTime("y", file("dune").file, listOf(ReadSpan(1_765_000_000_000, 1_765_000_600_000))),
        ))
        val state = SyncState(LibraryBackup(listOf("Raf"), emptyList()), emptyMap(), 0, readingLog = log)
        assertEquals(log, SyncState.read(state.toJson()).readingLog)
        assertEquals(listOf("Raf"), SyncState.read(state.toJson()).library.shelves)
        val broken = state.toJson().replace("\"read\":{", "\"red\":{")
        assertTrue(runCatching { SyncState.read(broken) }.exceptionOrNull() is SyncUnreadableException)
    }

    @Test
    fun joiningLogsDoesNotDependOnOrderOrRepetition() {
        repeat(40) { seed ->
            val random = Random(seed)
            fun log() = ReadingLog.of(List(12) {
                val start = random.nextLong(1000)
                ReadTime("d${random.nextInt(3)}", file("b${random.nextInt(2)}").file, listOf(ReadSpan(start, start + random.nextLong(80))))
            })
            val (a, b, c) = List(3) { log() }
            assertEquals((a + b) + c, a + (b + c))
            assertEquals(a + b, b + a)
            assertEquals(a + b, (a + b) + a)
            assertEquals(a + b, ReadingLog.of((a + b).times.shuffled(random)))
        }
    }

    @Test
    fun aYearOfDailyReadingStaysSmall() {
        val random = Random(1)
        val spans = ArrayList<ReadSpan>()
        for (d in 0 until 365) {
            var at = 1_765_000_000_000 + d * day + random.nextLong(6 * hour)
            repeat(12) {
                val length = 60_000 + random.nextLong(15 * 60_000)
                spans += ReadSpan(at, at + length)
                at += length + 30_000 + random.nextLong(hour)
            }
        }
        val times = spans.groupBy { random.nextInt(40) }.map { (book, read) -> ReadTime("0123456789abcdef01234567", file("Bir kitabın uzunca adı - yazarı $book").file, read) }
        val size = ReadingLog.of(times).toJson().encodeToByteArray().size
        println("A year of 12 sessions a day over 40 books: $size bytes")
        assertTrue(size < 64 * 1024, "$size")
    }

    // Matching

    @Test
    fun aBookWhoseTitleIsReadDifferentlyIsOneBook() {
        val drive = Cloud()
        val phone = Device("phone", drive)
        val tablet = Device("tablet", drive)
        phone.add(wagnerOnPhone); tablet.add(wagner)
        phone.place(wagnerOnPhone, "p10", 100); tablet.place(wagner, "p20", 200)
        phone.mark(wagnerOnPhone, "a", "phone"); tablet.mark(wagner, "b", "tablet")
        repeat(2) { phone.sync(); tablet.sync() }
        for (device in listOf(phone, tablet)) {
            assertTrue(device.elsewhere.isEmpty())
            assertEquals(mapOf("a" to "phone", "b" to "tablet"), device.marks(wagner))
            assertEquals("p20", device.book(wagner).location)
        }
        assertEquals(1, drive.state().library.books.size)
        // Each goes on showing the title it read itself.
        assertEquals("Wagner Olayı - Bir", phone.book(wagner).key.title)
        assertEquals("Wagner Olayı Bir", tablet.book(wagner).key.title)
    }

    @Test
    fun aNameSpelledWithSeparateAccentsIsTheSameName() {
        val composed = BackupBookKey("\u00d6l\u00fc.pdf", BookFormat.PDF, 5, "", "")
        val apart = BackupBookKey("O\u0308lu\u0308.pdf", BookFormat.PDF, 5, "", "")
        assertEquals(composed.file, apart.file)
        // A file whose size is not known needs more than its name.
        assertFalse(composed.copy(size = 0, title = "A").file == composed.copy(size = 0, title = "B").file)
    }

    @Test
    fun recordsKeptApartAreJoinedWithNothingLost() {
        val drive = Cloud()
        fun stroke(n: Int) = """{"w":$n,"p":[[1,2],[3,4.5]],"t":"], \"{"}"""
        val apart = listOf(
            BackupBook("1".padStart(64, '0'), wagnerOnPhone, null, 40, "p40", 300, listOf(
                BackupAttachment("annotation", "a", "phone"), BackupAttachment("ink", "3", "[${stroke(1)},${stroke(2)}]"),
                BackupAttachment("notebook", "text", "Telefonda"), BackupAttachment("bookmark", "4", "p4"),
            ), placedAt = 300),
            BackupBook("2".padStart(64, '0'), wagner, null, 60, "p60", 200, listOf(
                BackupAttachment("annotation", "b", "tablet"), BackupAttachment("ink", "3", """[{"p":[[1.0,2.0],[3,4.5]],"t":"], \"{","w":2},${stroke(3)}]"""),
                BackupAttachment("notebook", "text", "Tablette"), BackupAttachment("bookmark", "9", "p9"),
            ), placedAt = 400),
        )
        // As 1.1.3 left it: the phone's own, and the tablet's beside it, in the cloud and in what the phone kept.
        val before = SyncState(LibraryBackup(emptyList(), apart), emptyMap(), 0, "g").toJson()
        drive.text = before
        val phone = Device("phone", drive)
        phone.own = listOf(apart[0])
        phone.agreed[drive] = before
        val tablet = Device("tablet", drive)
        tablet.own = listOf(apart[1])
        tablet.agreed[drive] = before
        repeat(2) { phone.sync(); tablet.sync() }
        assertEquals(1, drive.state().library.books.size)
        for (device in listOf(phone, tablet)) {
            assertTrue(device.elsewhere.isEmpty())
            val book = device.own.single()
            assertEquals("p60" to 60, book.location to book.progress)
            val kept = book.attachments.associate { (it.kind to it.slot) to it.payload }
            assertEquals("phone", kept["annotation" to "a"]); assertEquals("tablet", kept["annotation" to "b"])
            assertEquals("p4", kept["bookmark" to "4"]); assertEquals("p9", kept["bookmark" to "9"])
            assertEquals(setOf("Telefonda", "Tablette"), kept.getValue("notebook" to "text").split("\n\n").toSet())
            val strokes = parseRecord(kept.getValue("ink" to "3")) as List<*>
            assertEquals(listOf(1, 2, 3), strokes.map { ((it as Map<*, *>)["w"] as Number).toInt() }.sorted())
        }
        val writes = drive.writes
        repeat(2) { phone.sync(); tablet.sync() }
        assertEquals(writes, drive.writes)
    }

    @Test
    fun aFileRenamedSinceTheLastSyncLeavesTheCopyReadable() {
        val drive = Cloud()
        val tablet = Device("tablet", drive)
        val dune = file("dune")
        tablet.add(dune); tablet.mark(dune, "a", "x"); tablet.sync()
        // The same document under another name and size: its id stays, its file is another.
        val renamed = dune.copy(filename = "dune 2.epub", size = 9)
        tablet.own = tablet.own.map { it.copy(key = renamed) }
        tablet.sync()
        assertEquals(listOf("dune 2.epub"), drive.state().library.books.map { it.key.filename })
        assertEquals(mapOf("a" to "x"), tablet.marks(renamed))
        // Another file taking the old name does not take the id.
        val other = Device("other", drive)
        other.own = listOf(tablet.own.single().copy(key = dune, attachments = emptyList(), location = "p"))
        val plan = planSync(SyncState(LibraryBackup(emptyList(), other.own + tablet.own.single().copy(id = "f".padStart(64, '0'))), emptyMap(), 0),
            listOf(drive.text!!), null, null)
        assertEquals(plan.merged, SyncState.read(plan.merged.toJson()))
    }

    // Books whose file is on another device

    @Test
    fun aBookOfAnotherDeviceWaitsForItsFileAndComesWithEverything() {
        val drive = Cloud()
        val tablet = Device("tablet", drive)
        val phone = Device("phone", drive)
        tablet.add(wagner); tablet.place(wagner, "p50", 50, progress = 50); tablet.mark(wagner, "a", "x"); tablet.mark(wagner, "b", "y")
        tablet.sync(); phone.sync()
        assertEquals(50, phone.elsewhere.single().progress)
        assertTrue(phone.own.isEmpty())
        // The file is added and read on at once, before any sync.
        phone.add(wagnerOnPhone)
        assertEquals("p50", phone.book(wagner).location)
        assertEquals(mapOf("a" to "x", "b" to "y"), phone.marks(wagner))
        phone.place(wagnerOnPhone, "p51", 60, progress = 51); phone.mark(wagnerOnPhone, "b", null)
        phone.sync(); tablet.sync()
        for (device in listOf(phone, tablet)) {
            assertEquals("p51", device.book(wagner).location)
            assertEquals(mapOf("a" to "x"), device.marks(wagner))
            assertTrue(device.elsewhere.isEmpty())
        }
    }

    @Test
    fun aBookRemovedAndAddedAgainKeepsItsMarksOnEveryDevice() {
        val drive = Cloud()
        val phone = Device("phone", drive)
        val tablet = Device("tablet", drive)
        phone.add(wagnerOnPhone); tablet.add(wagner)
        phone.mark(wagnerOnPhone, "a", "x"); phone.place(wagnerOnPhone, "p3", 3)
        phone.sync(); tablet.sync(); phone.sync()
        // Away and back with no sync between, and away with one.
        phone.remove(wagnerOnPhone); phone.add(wagnerOnPhone); phone.sync(); tablet.sync()
        assertEquals(mapOf("a" to "x"), tablet.marks(wagner))
        phone.remove(wagnerOnPhone); phone.sync(); tablet.sync()
        assertEquals(mapOf("a" to "x"), tablet.marks(wagner))
        phone.add(wagnerOnPhone); phone.sync(); tablet.sync()
        assertEquals(mapOf("a" to "x"), phone.marks(wagner))
        assertEquals(mapOf("a" to "x"), tablet.marks(wagner))
    }

    /** What 1.1.3 kept named the books of other devices too; a file added since must not empty them. */
    @Test
    fun aFileAddedBeforeTheFirstSyncOfThisVersionTakesNothingAway() {
        val drive = Cloud()
        val tablet = Device("tablet", drive)
        tablet.add(wagner); tablet.mark(wagner, "a", "x"); tablet.place(wagner, "p50", 50); tablet.sync()
        val phone = Device("phone", drive)
        phone.agreed[drive] = drive.text!!
        phone.add(wagnerOnPhone); phone.place(wagnerOnPhone, "p1", 60, progress = 1)
        phone.sync(); tablet.sync()
        assertEquals(mapOf("a" to "x"), phone.marks(wagner))
        assertEquals(mapOf("a" to "x"), tablet.marks(wagner))
    }

    /** A removal made just before the update still stands, as 1.1.3 kept enough to know the book was here. */
    @Test
    fun aRemovalMadeBeforeTheFirstSyncOfThisVersionStands() {
        val drive = Cloud()
        val phone = Device("phone", drive)
        phone.add(wagner); phone.mark(wagner, "a", "x"); phone.mark(wagner, "b", "y"); phone.sync()
        phone.held.clear()
        phone.mark(wagner, "a", null)
        phone.sync()
        assertEquals(mapOf("b" to "y"), phone.marks(wagner))
    }

    @Test
    fun whatHappensToABookDuringASyncIsNotUndone() {
        val drive = Cloud()
        val tablet = Device("tablet", drive)
        val phone = Device("phone", drive)
        tablet.add(wagner); tablet.mark(wagner, "a", "x"); tablet.sync(); phone.sync()
        tablet.mark(wagner, "b", "y"); tablet.sync()
        phone.pass(drive) { phone.add(wagnerOnPhone); phone.mark(wagnerOnPhone, "c", "z") }
        assertEquals(mapOf("a" to "x", "b" to "y", "c" to "z"), phone.marks(wagner))
        phone.sync(); tablet.sync()
        assertEquals(mapOf("a" to "x", "b" to "y", "c" to "z"), tablet.marks(wagner))
        tablet.mark(wagner, "d", "w"); tablet.sync()
        phone.pass(drive) { phone.mark(wagnerOnPhone, "e", "v"); phone.remove(wagnerOnPhone) }
        repeat(2) { phone.sync(); tablet.sync() }
        assertEquals(setOf("a", "b", "c", "d", "e"), tablet.marks(wagner).keys)
        assertEquals(tablet.marks(wagner), phone.marks(wagner))
    }

    /** The same file in two folders, or in a folder chosen again under another name. */
    @Test
    fun ofTwoCopiesOneTakesPartAndTheOtherIsNeverTakenForRemovals() {
        fun copy(id: String, here: Boolean, opened: Long?) = SyncCopy(id.padStart(64, '0'), wagner, here, opened)
        fun chosen(held: String, vararg copies: SyncCopy) = syncedCopies(copies.toList(), setOf(held.padStart(64, '0'))).single().id.trimStart('0')
        assertEquals("b", chosen("a", copy("a", false, 9), copy("b", true, null)))
        assertEquals("a", chosen("a", copy("a", true, 1), copy("b", true, 9)))
        assertEquals("b", chosen("x", copy("a", true, 1), copy("b", true, 9)))

        // The copy the sync began with gives way, while it is away, to one that has none of its marks.
        val mark = BackupAttachment("annotation", "a", "x")
        val old = BackupBook("a".padStart(64, '0'), wagner, null, 5, "p5", 5, listOf(mark))
        val library = LibraryBackup(emptyList(), listOf(old))
        val taken = takeSync(library, LibraryBackup(emptyList(), emptyList()), library, listOf(copy("b", true, null)))
        assertTrue(taken.held.isEmpty())
        assertTrue(taken.putElsewhere.isEmpty())
        // At the next sync it has nothing of it, and is given all.
        val agreed = SyncState(library, emptyMap(), 0, "g").toJson()
        val plan = planSync(SyncState(LibraryBackup(emptyList(), listOf(old.copy(id = "b".padStart(64, '0'), attachments = emptyList()))), emptyMap(), 0),
            listOf(agreed), agreed, taken.held)
        assertEquals(listOf(mark), plan.merged.library.books.single().attachments)
    }

    @Test
    fun anEntryKeepsItsBookThroughADeviceWithoutIt() {
        val drive = Cloud()
        val tablet = Device("tablet", drive)
        val phone = Device("phone", drive)
        tablet.add(wagner); tablet.mark(wagner, "a", "x")
        val id = tablet.own.single().id
        tablet.notebooks = listOf(BackupStudyNotebook("n", "Defter", "dot", id, wagner, 5))
        tablet.entries = listOf(BackupStudyEntry("e", "n", "quote", "", "Alıntı", id, wagner, "Wagner", 1, null, null, 5, 0))
        tablet.sync()
        phone.sync()
        // The phone cannot keep a link to a book it does not have.
        phone.notebooks = phone.notebooks.map { it.copy(bookId = null, bookKey = null) }
        phone.entries = phone.entries.map { it.copy(bookId = null, bookKey = null) }
        phone.sync()
        assertEquals(wagner, drive.state().library.studyEntries.single().bookKey)
        assertEquals(wagner, drive.state().library.studyNotebooks.single().bookKey)
        val merged = drive.state().library
        val changes = syncChanges(phone.library(), phone.library(), merged)
        assertEquals(listOf("e"), changes.linkEntries.map { it.id })
        assertEquals(listOf("n"), changes.linkNotebooks.map { it.id })
        assertFalse(changes.touchesNotebooks)
    }

    // Two clouds

    @Test
    fun aBookThePhoneDoesNotHavePassesBetweenItsClouds() {
        val icloud = Cloud(); val drive = Cloud()
        val phone = Device("phone", icloud, drive)
        val pad = Device("pad", icloud)
        val tablet = Device("tablet", drive)
        val build = file("build"); val puslu = file("puslu")
        tablet.add(build); tablet.mark(build, "a", "x"); tablet.mark(build, "b", "y"); tablet.place(build, "p79", 10, progress = 79)
        pad.add(puslu); pad.mark(puslu, "c", "z")
        tablet.sync(); pad.sync(); phone.sync(); tablet.sync(); pad.sync()
        assertEquals(setOf(build.file, puslu.file), icloud.state().library.books.mapTo(HashSet()) { it.key.file })
        assertEquals(setOf(build.file, puslu.file), drive.state().library.books.mapTo(HashSet()) { it.key.file })
        assertEquals(mapOf("a" to "x", "b" to "y"), pad.marks(build))
        // Removals pass as well, both ways, and do not come back.
        tablet.mark(build, "a", null); pad.mark(puslu, "c", null)
        tablet.sync(); pad.sync(); phone.sync(); tablet.sync(); pad.sync()
        repeat(2) { phone.sync(); pad.sync(); tablet.sync() }
        assertEquals(mapOf("b" to "y"), pad.marks(build))
        assertEquals(emptyMap(), tablet.marks(puslu))
        for (cloud in listOf(icloud, drive)) assertEquals(1, cloud.state().library.books.sumOf { it.attachments.size })
        assertTrue(phone.own.isEmpty())
    }

    /** What the phone holds now: two clouds already apart, each with what this version did not write down. */
    @Test
    fun cloudsLeftApartByTheVersionBeforeComeTogether() {
        val icloud = Cloud(); val drive = Cloud()
        fun left(vararg names: String) = SyncState(LibraryBackup(emptyList(), names.map {
            BackupBook("$it-id".padStart(64, '0'), file(it), null, 5, "p-$it", 5, listOf(BackupAttachment("annotation", "m-$it", it)), 5)
        }), emptyMap(), 0, "g").toJson()
        icloud.text = left("shared", "only-icloud"); drive.text = left("shared", "only-drive", "too")
        val phone = Device("phone", icloud, drive)
        phone.agreed[icloud] = icloud.text!!; phone.agreed[drive] = drive.text!!
        phone.own = listOf(icloud.state().library.books.first())
        phone.sync(); phone.sync()
        for (cloud in listOf(icloud, drive)) {
            assertEquals(setOf("m-shared", "m-only-icloud", "m-only-drive", "m-too"),
                cloud.state().library.books.flatMap { it.attachments }.mapTo(HashSet()) { it.slot })
        }
        assertEquals(3, phone.elsewhere.size)
    }

    // All of it at once

    /**
     * Whatever is read, marked, added and removed wherever, in whatever order and with an old app
     * writing in between or not: no time and no mark is lost, and the devices end alike.
     */
    @Test
    fun devicesEndAlikeWithNothingLostWhateverHappens() {
        for (seed in 0 until 150) {
            val random = Random(seed)
            val icloud = Cloud(); val drive = Cloud()
            val old = if (seed % 3 == 0) OldDevice("old", drive).also { it.own = listOf(
                BackupBook("old".padStart(64, '0'), file("b0", "Eski ad"), null, null, null, null, emptyList())) } else null
            val devices = listOf(Device("phone", icloud, drive), Device("pad", icloud), Device("tablet", drive))
            val keys = List(3) { file("b$it") }
            val kept = HashMap<String, BookFile>() // marks nobody took away
            var read = ReadingLog.EMPTY
            var next = 0
            repeat(80) { step ->
                val device = devices.random(random)
                val key = keys.random(random).let { it.copy(title = "${it.title} ${device.name}") }
                val here = device.own.any { it.key.file == key.file }
                when (random.nextInt(9)) {
                    0, 1 -> if (!here) device.add(key) else { val slot = "m${next++}"; device.mark(key, slot, "$step"); kept[slot] = key.file }
                    2 -> if (here) device.place(key, "p$step", step.toLong(), step)
                    3 -> if (here) device.book(key).attachments.randomOrNull(random)?.let { device.mark(key, it.slot, null); kept -= it.slot }
                    4 -> if (here && random.nextInt(3) == 0) {
                        val marks = device.book(key).attachments
                        if (!device.remove(key)) marks.forEach { kept -= it.slot }
                    }
                    5 -> if (here) { device.read(key, random.nextLong(1000) * 60_000, random.nextLong(1, 30)); read += device.log }
                    6 -> old?.let { if (random.nextBoolean()) { val slot = "o${next++}"; it.mark(it.own[0].key, slot, "$step"); kept[slot] = it.own[0].key.file } else it.sync() }
                    7 -> device.sync(device.clouds.random(random))
                    else -> device.sync()
                }
            }
            // An old app that writes between every two syncs keeps the time from passing; it waits until it does not.
            old?.sync()
            repeat(4) { devices.forEach { it.sync() } }
            fun Device.known() = (own + elsewhere).filter { it.attachments.isNotEmpty() }
                .associate { it.key.file to it.attachments.associate { mark -> mark.slot to mark.payload } }
            for (device in devices) {
                assertEquals(read, device.log, "seed $seed ${device.name}")
                val marks = device.known()
                for ((slot, file) in kept) assertTrue(slot in marks[file].orEmpty(), "seed $seed ${device.name} lost $slot")
                assertEquals(devices[0].known(), marks, "seed $seed ${device.name}")
                val files = (device.own + device.elsewhere).map { it.key.file }
                assertEquals(files.distinct(), files, "seed $seed ${device.name} twice")
            }
            if (old == null) assertEquals(kept.keys, devices[0].known().values.flatMapTo(HashSet()) { it.keys }, "seed $seed brought back")
        }
    }
}
