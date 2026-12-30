package io.github.zaryob.fumiha.data

import io.github.zaryob.fumiha.engine.BookFormat

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import io.github.zaryob.fumiha.scrapPageItemCount
import java.util.BitSet
import java.util.Locale
import org.json.JSONObject

internal class LibraryDatabase(context: Context, name: String = "fumiha.db") : SQLiteOpenHelper(context, name, null, 11) {
    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onOpen(db: SQLiteDatabase) {
        // When each place was saved, for telling two devices' places apart in a sync. A table of its
        // own, made where it is missing, so that the library's own tables stay as every version knows them.
        if (!db.isReadOnly) db.execSQL(
            "CREATE TABLE IF NOT EXISTS reading_position_times (book TEXT PRIMARY KEY NOT NULL, saved_at INTEGER NOT NULL)",
        )
        if (!db.isReadOnly) SYNC_TABLES.forEach(db::execSQL)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE sources (uri TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL)")
        db.execSQL("""
            CREATE TABLE folders (
                source TEXT NOT NULL REFERENCES sources(uri) ON DELETE CASCADE,
                id TEXT NOT NULL, parent TEXT, name TEXT NOT NULL, PRIMARY KEY (source, id)
            )
        """.trimIndent())
        db.execSQL("CREATE TABLE shelves (id INTEGER PRIMARY KEY, name TEXT NOT NULL, name_key TEXT UNIQUE NOT NULL)")
        db.execSQL("""
            CREATE TABLE books (
                id TEXT PRIMARY KEY NOT NULL, filename TEXT NOT NULL, format TEXT NOT NULL,
                title TEXT NOT NULL, author TEXT NOT NULL, pages INTEGER, size INTEGER NOT NULL,
                modified INTEGER NOT NULL, added INTEGER NOT NULL, opened INTEGER,
                favorite INTEGER NOT NULL DEFAULT 0, progress INTEGER, hidden INTEGER NOT NULL DEFAULT 0,
                shelf_id INTEGER REFERENCES shelves(id) ON DELETE SET NULL,
                series TEXT NOT NULL DEFAULT '',
                series_index INTEGER NOT NULL DEFAULT 0,
                tags TEXT NOT NULL DEFAULT ''
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE locations (
                book TEXT NOT NULL REFERENCES books(id) ON DELETE CASCADE,
                source TEXT NOT NULL, folder TEXT NOT NULL, uri TEXT NOT NULL,
                PRIMARY KEY (book, source, folder),
                FOREIGN KEY (source, folder) REFERENCES folders(source, id) ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX locations_by_folder ON locations(source, folder)")
        db.execSQL("CREATE INDEX books_by_shelf ON books(shelf_id)")
        db.execSQL("""
            CREATE TABLE reading_history (
                id INTEGER PRIMARY KEY, book TEXT NOT NULL REFERENCES books(id) ON DELETE CASCADE,
                opened INTEGER NOT NULL
            )
        """.trimIndent())
        createReadingPositions(db)
        createReaderAttachments(db)
        createReadingSessions(db)
        createReadingCoverage(db)
        createStudyNotebooks(db)
        createStudyPages(db)
        BOOK_SHELVES.forEach(db::execSQL)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        check(oldVersion in 1..10 && newVersion == 11)
        if (oldVersion < 2) createReadingPositions(db)
        if (oldVersion < 3) createReaderAttachments(db)
        if (oldVersion < 4) createReadingSessions(db)
        if (oldVersion < 5) createReadingCoverage(db)
        if (oldVersion < 6) createStudyNotebooks(db)
        if (oldVersion in 6..<7 && !db.hasColumn("study_entries", "sort_order")) {
            db.execSQL("ALTER TABLE study_entries ADD COLUMN sort_order INTEGER NOT NULL DEFAULT 0")
            db.execSQL("CREATE INDEX IF NOT EXISTS study_entries_notebook_order ON study_entries (notebook_id, sort_order ASC, created_at DESC)")
        }
        if (oldVersion < 8) {
            if (!db.hasColumn("books", "series")) db.execSQL("ALTER TABLE books ADD COLUMN series TEXT NOT NULL DEFAULT ''")
            if (!db.hasColumn("books", "series_index")) db.execSQL("ALTER TABLE books ADD COLUMN series_index INTEGER NOT NULL DEFAULT 0")
            if (!db.hasColumn("books", "tags")) db.execSQL("ALTER TABLE books ADD COLUMN tags TEXT NOT NULL DEFAULT ''")
        }
        if (oldVersion < 9) createStudyPages(db)
        if (oldVersion < 10) {
            if (!db.hasColumn("study_notebooks", "cover")) db.execSQL("ALTER TABLE study_notebooks ADD COLUMN cover TEXT NOT NULL DEFAULT ''")
            if (!db.hasColumn("study_notebooks", "deleted_at")) db.execSQL("ALTER TABLE study_notebooks ADD COLUMN deleted_at INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 11) BOOK_SHELVES.forEach(db::execSQL)
    }

    /** A notebook's free-form pages: each row is one page's cards, text boxes and ink as JSON. */
    private fun createStudyPages(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS study_pages (
                notebook_id TEXT NOT NULL REFERENCES study_notebooks(id) ON DELETE CASCADE,
                page INTEGER NOT NULL,
                payload TEXT NOT NULL,
                updated_at INTEGER NOT NULL,
                PRIMARY KEY (notebook_id, page)
            )
        """.trimIndent())
    }

    private fun SQLiteDatabase.hasColumn(table: String, column: String): Boolean {
        rawQuery("PRAGMA table_info($table)", null).use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (nameIdx >= 0 && cursor.getString(nameIdx) == column) return true
            }
        }
        return false
    }

    private fun createStudyNotebooks(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS study_notebooks (
                id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL,
                template TEXT NOT NULL DEFAULT 'dot',
                book_id TEXT,
                updated_at INTEGER NOT NULL,
                cover TEXT NOT NULL DEFAULT '',
                deleted_at INTEGER NOT NULL DEFAULT 0
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS study_entries (
                id TEXT PRIMARY KEY NOT NULL,
                notebook_id TEXT NOT NULL REFERENCES study_notebooks(id) ON DELETE CASCADE,
                kind TEXT NOT NULL,
                body TEXT NOT NULL DEFAULT '',
                quote TEXT NOT NULL DEFAULT '',
                book_id TEXT,
                book_title TEXT NOT NULL DEFAULT '',
                page INTEGER,
                location TEXT,
                ink_payload TEXT,
                created_at INTEGER NOT NULL,
                sort_order INTEGER NOT NULL DEFAULT 0
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS study_entries_notebook ON study_entries (notebook_id, created_at DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS study_entries_notebook_order ON study_entries (notebook_id, sort_order ASC, created_at DESC)")
    }

    private fun createReadingCoverage(db: SQLiteDatabase) = db.execSQL("""
        CREATE TABLE IF NOT EXISTS reading_coverage (
            book TEXT NOT NULL REFERENCES books(id) ON DELETE CASCADE,
            revision TEXT NOT NULL, visited BLOB NOT NULL, PRIMARY KEY (book, revision)
        ) WITHOUT ROWID
    """.trimIndent())

    fun readingCoverage(book: Book): BitSet = readableDatabase.readCoverage(book)

    fun addReadingCoverage(book: Book, changes: BitSet) = writableDatabase.transaction {
        val visited = readCoverage(book).apply { or(changes) }
        execSQL("INSERT OR REPLACE INTO reading_coverage VALUES (?, ?, ?)",
            arrayOf(book.id, book.coverageRevision(), visited.toByteArray()))
    }

    private fun SQLiteDatabase.readCoverage(book: Book): BitSet =
        rawQuery("SELECT visited FROM reading_coverage WHERE book = ? AND revision = ?",
            arrayOf(book.id, book.coverageRevision())).use {
            if (it.moveToFirst()) BitSet.valueOf(it.getBlob(0)) else BitSet()
        }

    private fun Book.coverageRevision() = "${format.name}:$size:$modified"

    private fun createReadingSessions(db: SQLiteDatabase) = db.execSQL("""
        CREATE TABLE reading_sessions (
            id INTEGER PRIMARY KEY,
            book TEXT NOT NULL REFERENCES books(id) ON DELETE CASCADE,
            started INTEGER NOT NULL,
            duration INTEGER NOT NULL CHECK (duration > 0)
        )
    """.trimIndent())

    fun recordReadingSession(book: String, started: Long, duration: Long) {
        writableDatabase.execSQL("""
            INSERT INTO reading_sessions (book, started, duration) SELECT id, ?, ? FROM books WHERE id = ?
        """.trimIndent(), arrayOf<Any>(started, duration, book))
    }

    /** All the time recorded in one book on this device, which is what its pace here is judged by. */
    /** When the book was last read, here or on a device it is synced with; null when it never was. */
    fun lastReadAt(book: String): Long? = readableDatabase.rawQuery(
        "SELECT MAX(COALESCE(opened, 0), COALESCE((SELECT saved_at FROM reading_position_times WHERE book = books.id), 0)) FROM books WHERE id = ?",
        arrayOf(book),
    ).use { if (it.moveToFirst()) it.getLong(0).takeIf { at -> at > 0 } else null }

    fun readingMillis(book: String): Long =
        readableDatabase.rawQuery("SELECT COALESCE(SUM(duration), 0) FROM reading_sessions WHERE book = ?", arrayOf(book)).use {
            if (it.moveToFirst()) it.getLong(0) else 0L
        }

    /**
     * Time per day between [dayBoundaries], and per book: ever, on the day starting at [today], and over
     * the whole span. It is the time read on every device synced with, each minute once.
     */
    fun readingSessions(dayBoundaries: List<Long>, today: Long = dayBoundaries.first()): ReadingSessionTotals = readableDatabase.run {
        val log = readingLog()
        val ids = HashMap<BookFile, MutableList<String>>()
        for (book in readBooks()) ids.getOrPut(BackupBookKey(book).file, ::ArrayList) += book.id
        for (book in elsewhereBooks()) ids.getOrPut(book.key.file, ::ArrayList) += ELSEWHERE_ID + book.id
        fun Map<BookFile, Long>.byId() = entries.sortedByDescending { it.value }
            .flatMap { (file, millis) -> ids[file].orEmpty().map { it to millis } }.toMap()
        ReadingSessionTotals(
            log.daysMillis(dayBoundaries),
            log.booksMillis().byId(),
            todayBooksMillis = log.booksMillis(today, today + 86_400_000L).byId(),
            weekBooksMillis = log.booksMillis(dayBoundaries.first(), dayBoundaries.last()).byId(),
            totalMillis = log.totalMillis(),
        )
    }

    /** Reading time per day between the calendar days in [dayBoundaries], oldest first, on every device. */
    fun readingDays(dayBoundaries: List<Long>): List<Long> = readableDatabase.readingLog().daysMillis(dayBoundaries)

    fun bookRead(book: Book): BookRead {
        val zone = java.time.ZoneId.systemDefault()
        return readableDatabase.readingLog(sample = isSampleBook(book.filename)).bookRead(BackupBookKey(book).file) { java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toEpochDay() }
    }

    /** The name this device reads under in the log, made up the first time. */
    private fun SQLiteDatabase.syncDevice(): String {
        rows("SELECT id FROM sync_device LIMIT 1") { getString(0) }.firstOrNull()?.let { return it }
        return newSyncId().also { execSQL("INSERT INTO sync_device VALUES (?)", arrayOf(it)) }
    }

    /**
     * When every book was read on every device: what syncs brought, and what this device recorded itself.
     * The time in the tour's sample book is none of the reader's; only what is said of that book itself asks for it with [sample].
     */
    private fun SQLiteDatabase.readingLog(sample: Boolean = false): ReadingLog {
        val device = syncDevice()
        val files = readBooks().filter { sample || !isSampleBook(it.filename) }.associate { it.id to BackupBookKey(it).file }
        val own = rows("SELECT book, started, duration FROM reading_sessions") {
            files[getString(0)]?.let { ReadTime(device, it, listOf(ReadSpan(getLong(1), getLong(1) + getLong(2)))) }
        }.filterNotNull()
        return keptReadingLog() + ReadingLog.of(own)
    }

    private fun SQLiteDatabase.keptReadingLog() = ReadingLog.of(
        rows("SELECT device, filename, format, size, title, author, spans FROM reading_log") {
            ReadTime(getString(0), BookFile(getString(1), getString(2), getLong(3), getString(4), getString(5)), readSpans(getString(6)))
        },
    )

    /** Adds [log] to what is kept; nothing kept is ever taken away. */
    private fun SQLiteDatabase.keepReadingLog(log: ReadingLog) {
        val kept = keptReadingLog()
        val known = kept.times.toHashSet()
        for (time in (kept + log).times) {
            if (time in known) continue
            val (device, book, spans) = time
            execSQL("INSERT OR REPLACE INTO reading_log VALUES (?, ?, ?, ?, ?, ?, ?)",
                arrayOf<Any>(device, book.filename, book.format, book.size, book.title, book.author, writeSpans(spans)))
        }
    }

    private fun createReaderAttachments(db: SQLiteDatabase) = db.execSQL("""
        CREATE TABLE reader_attachments (
            book TEXT NOT NULL REFERENCES books(id) ON DELETE CASCADE,
            kind TEXT NOT NULL, slot TEXT NOT NULL, payload TEXT NOT NULL,
            PRIMARY KEY (book, kind, slot)
        )
    """.trimIndent())

    fun readerAttachments(id: String, kind: String): Map<String, String> = readableDatabase.run {
        rows("SELECT slot, payload FROM reader_attachments WHERE book = ? AND kind = ? ORDER BY slot", arrayOf(id, kind)) {
            getString(0) to getString(1)
        }.toMap()
    }

    fun <T> findNoteAttachments(limit: Int, match: (book: String, kind: String, slot: String, payload: String) -> T?): List<T> =
        readableDatabase.rawQuery("""
            SELECT a.book, a.kind, a.slot, a.payload
            FROM books b JOIN reader_attachments a ON a.book = b.id
            WHERE b.hidden = 0 AND a.kind IN ('annotation', 'notebook')
                AND EXISTS (SELECT 1 FROM locations WHERE book = b.id)
            ORDER BY b.opened DESC, b.id, a.kind, a.slot
        """.trimIndent(), null).use { cursor ->
            buildList {
                while (size < limit && cursor.moveToNext()) {
                    match(cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getString(3))?.let(::add)
                }
            }
        }

    fun saveReaderAttachment(id: String, kind: String, slot: String, payload: String?) {
        val db = writableDatabase
        if (payload == null) {
            db.delete("reader_attachments", "book = ? AND kind = ? AND slot = ?", arrayOf(id, kind, slot))
            return
        }
        db.execSQL("INSERT OR REPLACE INTO reader_attachments VALUES (?, ?, ?, ?)", arrayOf(id, kind, slot, payload))
    }

    private fun createReadingPositions(db: SQLiteDatabase) = db.execSQL("""
        CREATE TABLE reading_positions (
            book TEXT PRIMARY KEY NOT NULL REFERENCES books(id) ON DELETE CASCADE,
            location TEXT NOT NULL
        )
    """.trimIndent())

    fun readingPosition(id: String): String? = readableDatabase.rawQuery(
        "SELECT location FROM reading_positions WHERE book = ?", arrayOf(id),
    ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

    fun saveReadingPosition(id: String, location: String, progress: Int) = writableDatabase.transaction {
        val values = ContentValues().apply { put("book", id); put("location", location) }
        insertWithOnConflict("reading_positions", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        execSQL("INSERT OR REPLACE INTO reading_position_times VALUES (?, ?)", arrayOf<Any>(id, System.currentTimeMillis()))
        update("books", ContentValues().apply { put("progress", progress) },
            "id = ? AND (progress IS NULL OR progress < 100)", arrayOf(id))
    }

    fun resetReadingPosition(id: String) = writableDatabase.transaction {
        delete("reading_positions", "book = ?", arrayOf(id))
        delete("reading_position_times", "book = ?", arrayOf(id))
        update("books", ContentValues().apply { putNull("progress") }, "id = ?", arrayOf(id))
    }

    fun snapshot(): LibrarySnapshot = readableDatabase.run {
        val locations = rows("SELECT book, source, folder, uri FROM locations ORDER BY source, folder") {
            getString(0) to BookLocation(getString(1), getString(2), getString(3))
        }.groupBy({ it.first }, { it.second })
        val positions = rows("SELECT book, location FROM reading_positions") { getString(0) to getString(1) }.toMap()
        val books = readBooks("WHERE hidden = 0 AND EXISTS (SELECT 1 FROM locations WHERE book = books.id)")
            .map { it.copy(locations = locations.getValue(it.id), position = positions[it.id]) }
        LibrarySnapshot(
            rows("SELECT uri, name FROM sources ORDER BY name COLLATE NOCASE, uri") { Source(getString(0), getString(1)) },
            rows("SELECT source, id, parent, name FROM folders ORDER BY name COLLATE NOCASE, id") {
                Folder(getString(0), getString(1), getString(2), getString(3))
            },
            rows("SELECT id, name FROM shelves ORDER BY name COLLATE NOCASE, id") {
                Bookshelf(getLong(0), getString(1))
            },
            books,
            elsewhereShown(books),
            finishedElsewhere(books),
        )
    }

    /** The books of other devices the library shows; those a sync names again as books of this one are not among them. */
    private fun SQLiteDatabase.elsewhereShown(books: List<Book>): List<Book> {
        val here = books.mapTo(HashSet()) { BackupBookKey(it).file }
        return elsewhereRows().filter { it.shown && it.key.file !in here }.map { book ->
            Book(
                ELSEWHERE_ID + book.id, book.key.filename, book.key.format, book.key.title, book.key.author,
                size = book.key.size, opened = book.opened, progress = book.progress,
            )
        }
    }

    /**
     * How many books were read to the end that are not among the [books] the library shows, so that
     * the count is the same on every device: those of other devices, and those put away here that the
     * other devices know of.
     */
    private fun SQLiteDatabase.finishedElsewhere(books: List<Book>): Int {
        val here = books.mapTo(HashSet()) { BackupBookKey(it).file }
        val synced = everHeld()
        val away = readBooks("WHERE progress = 100").filter { it.id.digest() in synced }.map { BackupBookKey(it).file } +
            elsewhereRows().filter { it.progress == 100 }.map { it.key.file }
        return away.filterTo(HashSet()) { it !in here }.size
    }

    fun knownBooks(): Map<String, Book> = readableDatabase.readBooks().associateBy(Book::id)

    fun migrateBookmarks(legacy: Map<String, *>) = writableDatabase.transaction {
        for (book in readBooks()) {
            val raw = legacy["bookmarks:${book.id.digest()}"] as? String ?: continue
            val marks = runCatching { JSONObject(raw) }.getOrNull() ?: continue
            for (slot in marks.keys()) {
                val position = marks.optString(slot).takeIf(String::isNotBlank) ?: continue
                if (slot.toIntOrNull()?.let { it > 0 } != true) continue
                insertBackupAttachment(book.id, BackupAttachment("bookmark", slot, position))
            }
        }
    }

    fun backup(): LibraryBackup = readableDatabase.backup()

    /** The library with what the books in [always] keep too when that is nothing, and without the copies in [without]. */
    private fun SQLiteDatabase.backup(always: Set<String> = emptySet(), without: Set<String> = emptySet()): LibraryBackup {
        val shelves = rows("SELECT id, name FROM shelves ORDER BY id") { getLong(0) to getString(1) }.toMap()
        val positions = rows("SELECT book, location FROM reading_positions") { getString(0) to getString(1) }.toMap()
        val placedAt = rows("SELECT book, saved_at FROM reading_position_times") { getString(0) to getLong(1) }.toMap()
        val attachments = rows("""
            SELECT book, kind, slot, payload FROM reader_attachments
            WHERE kind IN ('annotation', 'ink', 'notebook', 'bookmark') ORDER BY book, kind, slot
        """.trimIndent()) {
            getString(0) to BackupAttachment(getString(1), getString(2), getString(3))
        }.groupBy({ it.first }, { it.second })
        val allBooks = readBooks()
        val booksById = allBooks.associateBy(Book::id)
        val books = allBooks.mapNotNull { book ->
            val digest = book.id.digest()
            if (digest in without) return@mapNotNull null
            val names = shelves.filterKeys { it in book.shelfIds }.values.toList()
            val position = positions[book.id]
            val notes = attachments[book.id].orEmpty()
            if (names.isEmpty() && position == null && book.progress == null && notes.isEmpty() && digest !in always) return@mapNotNull null
            BackupBook(digest, BackupBookKey(book), names.firstOrNull(), book.progress, position, book.opened, notes,
                placedAt[book.id].takeIf { position != null }, names)
        }
        val studyNotebooks = rows("SELECT id, title, template, book_id, updated_at, cover FROM study_notebooks WHERE deleted_at = 0") {
            val rawBookId = if (isNull(3)) null else getString(3)
            val resolvedBook = rawBookId?.let(booksById::get)
            BackupStudyNotebook(
                id = getString(0),
                title = getString(1),
                template = getString(2),
                bookId = rawBookId?.digest(),
                bookKey = resolvedBook?.let(::BackupBookKey),
                updatedAt = getLong(4),
                cover = getString(5),
            )
        }
        val studyEntries = rows(
            """
            SELECT id, notebook_id, kind, body, quote, book_id, book_title, page, location, ink_payload, created_at, sort_order
            FROM study_entries WHERE notebook_id IN (SELECT id FROM study_notebooks WHERE deleted_at = 0)
            """.trimIndent(),
        ) {
            val rawBookId = if (isNull(5)) null else getString(5)
            val resolvedBook = rawBookId?.let(booksById::get)
            BackupStudyEntry(
                id = getString(0),
                notebookId = getString(1),
                kind = getString(2),
                body = getString(3),
                quote = getString(4),
                bookId = rawBookId?.digest(),
                bookKey = resolvedBook?.let(::BackupBookKey),
                bookTitle = getString(6),
                page = if (isNull(7)) null else getInt(7),
                location = if (isNull(8)) null else getString(8),
                inkPayload = if (isNull(9)) null else getString(9),
                createdAt = getLong(10),
                sortOrder = getInt(11),
            )
        }
        val studyPages = rows(
            "SELECT notebook_id, page, payload FROM study_pages " +
                "WHERE notebook_id IN (SELECT id FROM study_notebooks WHERE deleted_at = 0) ORDER BY notebook_id, page",
        ) {
            BackupStudyPage(getString(0), getInt(1), getString(2))
        }
        return LibraryBackup(shelves.values.toList(), books, studyNotebooks, studyEntries, studyPages).withoutSample()
    }

    /** What this device brings to a sync with [place]: its own library, and what it keeps for other devices. */
    fun syncLibrary(place: String): SyncLibrary = writableDatabase.transaction {
        takeWaiting()
        val held = rows("SELECT book FROM sync_held WHERE place = ?", arrayOf(place)) { getString(0) }.toSet()
        SyncLibrary(librarySynced(syncCopies()), readingLog(), held.takeIf { it.isNotEmpty() })
    }

    /** The books that take part in a sync, one for each file; see [syncedCopies]. */
    private fun SQLiteDatabase.syncCopies(): List<SyncCopy> {
        val here = rows("SELECT DISTINCT book FROM locations") { getString(0) }.toSet()
        return syncedCopies(readBooks().filterNot { isSampleBook(it.filename) }.map { SyncCopy(it.id.digest(), BackupBookKey(it), it.id in here, it.opened) }, everHeld())
    }

    private fun SQLiteDatabase.everHeld(): Set<String> = rows("SELECT DISTINCT book FROM sync_held") { getString(0) }.toSet()

    private fun SQLiteDatabase.librarySynced(copies: List<SyncCopy>): LibraryBackup {
        val taking = copies.mapTo(HashSet()) { it.id }
        val library = backup(always = everHeld(), without = readBooks().map { it.id.digest() }.filterTo(HashSet()) { it !in taking })
        return library.copy(books = library.books + elsewhereRecords())
    }

    /** The books whose file is on another device, those the reader removed here among them. */
    fun elsewhereBooks(): List<ElsewhereBook> = readableDatabase.elsewhereRows()

    private fun SQLiteDatabase.elsewhereRows() = rows(
        "SELECT id, filename, format, size, title, author, progress, opened, removed_at FROM elsewhere_books",
    ) {
        ElsewhereBook(
            getString(0),
            BackupBookKey(getString(1), BookFormat.valueOf(getString(2)), getLong(3), getString(4), getString(5)),
            if (isNull(6)) null else getInt(6), if (isNull(7)) null else getLong(7), if (isNull(8)) null else getLong(8),
        )
    }

    private fun SQLiteDatabase.elsewhereRecords(): List<BackupBook> {
        val attachments = rows("SELECT book, kind, slot, payload FROM elsewhere_attachments ORDER BY book, kind, slot") {
            getString(0) to BackupAttachment(getString(1), getString(2), getString(3))
        }.groupBy({ it.first }, { it.second })
        val shelves = rows("SELECT book, names FROM elsewhere_shelves") { getString(0) to readShelves(getString(1)) }.toMap()
        return rows("SELECT id, filename, format, size, title, author, shelf, progress, location, opened, placed_at FROM elsewhere_books ORDER BY id") {
            BackupBook(
                id = getString(0),
                key = BackupBookKey(getString(1), BookFormat.valueOf(getString(2)), getLong(3), getString(4), getString(5)),
                shelf = if (isNull(6)) null else getString(6),
                progress = if (isNull(7)) null else getInt(7),
                location = if (isNull(8)) null else getString(8),
                opened = if (isNull(9)) null else getLong(9),
                attachments = attachments[getString(0)].orEmpty(),
                placedAt = if (isNull(10)) null else getLong(10),
                shelves = shelves[getString(0)],
            )
        }
    }

    private fun SQLiteDatabase.putElsewhere(record: BackupBook) {
        val removedAt = rows("SELECT removed_at FROM elsewhere_books WHERE id = ? AND removed_at IS NOT NULL", arrayOf(record.id)) { getLong(0) }.firstOrNull()
        execSQL("DELETE FROM elsewhere_books WHERE id = ?", arrayOf(record.id))
        execSQL("INSERT INTO elsewhere_books VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", arrayOf<Any?>(
            record.id, record.key.filename, record.key.format.name, record.key.size, record.key.title, record.key.author,
            record.shelf, record.progress, record.location, record.opened, record.placedAt, removedAt,
        ))
        record.shelves?.let { execSQL("INSERT INTO elsewhere_shelves VALUES (?, ?)", arrayOf(record.id, writeShelves(it))) }
        for (attachment in record.attachments) {
            execSQL("INSERT OR REPLACE INTO elsewhere_attachments VALUES (?, ?, ?, ?)",
                arrayOf(record.id, attachment.kind, attachment.slot, attachment.payload))
        }
    }

    /**
     * Gives every book here what was kept of it while its file was on other devices alone: the place,
     * the shelves, the marks and the notes. It is done as the file comes, before the book can be opened at its
     * first page and that taken for the place last reached.
     */
    private fun SQLiteDatabase.takeWaiting() {
        if (rows("SELECT 1 FROM elsewhere_books LIMIT 1") { true }.isEmpty()) return
        val copies = syncCopies().filter { it.here }.associateBy { it.key.file }
        val waiting = elsewhereRecords().filter { it.key.file in copies }
        if (waiting.isEmpty()) return
        val ids = readBooks().associate { it.id.digest() to it.id }
        val library = backup().books.associateBy { it.id }
        for (record in waiting) {
            val copy = copies.getValue(record.key.file)
            val book = ids.getValue(copy.id)
            val joined = joinBooks(library[copy.id]
                ?: BackupBook(copy.id, copy.key, null, null, null, copy.opened, emptyList()), record)
            writePlace(book, joined)
            for (shelf in joined.onShelves) putOnShelf(book, shelf)
            for (attachment in joined.attachments) writeAttachment(book, attachment)
            // What each cloud's last sync knew of the record, it now knows of the book.
            execSQL("INSERT OR IGNORE INTO sync_held (place, book) SELECT place, ? FROM sync_held WHERE book = ?", arrayOf(copy.id, record.id))
            if (record.id != copy.id) execSQL("DELETE FROM sync_held WHERE book = ?", arrayOf(record.id))
            execSQL("DELETE FROM elsewhere_books WHERE id = ?", arrayOf(record.id))
        }
    }

    private fun SQLiteDatabase.writePlace(book: String, record: BackupBook) {
        if (record.location != null) {
            execSQL("INSERT OR REPLACE INTO reading_positions VALUES (?, ?)", arrayOf(book, record.location))
            record.placedAt?.let { at ->
                execSQL("INSERT OR REPLACE INTO reading_position_times VALUES (?, ?)", arrayOf<Any>(book, at))
            }
        }
        execSQL("UPDATE books SET progress = COALESCE(?, progress), opened = COALESCE(?, opened) WHERE id = ?",
            arrayOf<Any?>(record.progress, record.opened, book))
    }

    /** Puts [book] on the shelf named [shelf], made if there is none, and leaves it on its others. */
    private fun SQLiteDatabase.putOnShelf(book: String, shelf: String) {
        addShelfName(shelf)
        execSQL("INSERT OR IGNORE INTO book_shelves (book, shelf) SELECT ?, id FROM shelves WHERE name_key = ?",
            arrayOf(book, shelf.lowercase(Locale.ROOT)))
    }

    private fun SQLiteDatabase.addShelfName(name: String) =
        execSQL("INSERT OR IGNORE INTO shelves (name, name_key) VALUES (?, ?)", arrayOf(name, name.lowercase(Locale.ROOT)))

    private fun SQLiteDatabase.writeAttachment(book: String, attachment: BackupAttachment) {
        execSQL("INSERT OR REPLACE INTO reader_attachments VALUES (?, ?, ?, ?)",
            arrayOf(book, attachment.kind, attachment.slot, attachment.payload))
    }

    fun restoreBackup(backup: LibraryBackup): RestoreResult {
        var matched = 0
        writableDatabase.transaction {
            val books = readBooks()
            val byId = books.associateBy { it.id.digest() }
            val byKey = books.groupBy { BackupBookKey(it).file }
            val incomingKeys = backup.books.groupingBy { it.key.file }.eachCount()
            val exactMatches = backup.books.mapNotNull { record ->
                byId[record.id]?.takeIf { it.format == record.key.format }?.let { record.id to it }
            }.toMap()
            val restored = exactMatches.values.mapTo(mutableSetOf()) { it.id }
            val shelfNames = (backup.shelves + backup.books.flatMap { it.onShelves }).distinct()
            for (name in shelfNames) addShelfName(name)
            val resolvedBookByDigest = mutableMapOf<String, Book>()
            for (record in backup.books) {
                val book = exactMatches[record.id] ?: byKey[record.key.file]?.singleOrNull()?.takeIf {
                    record.key.size > 0 && incomingKeys[record.key.file] == 1 && restored.add(it.id)
                } ?: continue
                resolvedBookByDigest[record.id] = book
                matched++
                // A backup puts a book back on its shelves and takes it from none it has come to stand on since.
                for (shelf in record.onShelves) putOnShelf(book.id, shelf)
                if (readingPosition(book.id) == null && book.progress == null) {
                    if (record.location != null) {
                        execSQL("INSERT INTO reading_positions VALUES (?, ?)", arrayOf(book.id, record.location))
                    }
                    if (record.progress != null || record.opened != null) {
                        execSQL("UPDATE books SET progress = ?, opened = COALESCE(opened, ?) WHERE id = ?",
                            arrayOf<Any?>(record.progress, record.opened, book.id))
                    }
                }
                record.attachments.forEach { insertBackupAttachment(book.id, it) }
            }
            fun resolveStudyBookId(digestId: String?, key: BackupBookKey?): String? {
                if (digestId != null) {
                    resolvedBookByDigest[digestId]?.let { return it.id }
                    byId[digestId]?.let { return it.id }
                }
                return key?.let { byKey[it.file]?.singleOrNull()?.id }
            }
            for (nb in backup.studyNotebooks) {
                execSQL(
                    "INSERT OR IGNORE INTO study_notebooks (id, title, template, book_id, updated_at, cover) VALUES (?, ?, ?, ?, ?, ?)",
                    arrayOf<Any?>(nb.id, nb.title, nb.template, resolveStudyBookId(nb.bookId, nb.bookKey), nb.updatedAt, nb.cover),
                )
                // One that was deleted here since the backup was made comes back with it.
                execSQL("UPDATE study_notebooks SET deleted_at = 0 WHERE id = ?", arrayOf<Any>(nb.id))
            }
            for (entry in backup.studyEntries) {
                execSQL(
                    """
                    INSERT OR IGNORE INTO study_entries (
                        id, notebook_id, kind, body, quote, book_id, book_title, page, location, ink_payload, created_at, sort_order
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                    arrayOf<Any?>(
                        entry.id, entry.notebookId, entry.kind, entry.body, entry.quote,
                        resolveStudyBookId(entry.bookId, entry.bookKey), entry.bookTitle, entry.page,
                        entry.location, entry.inkPayload, entry.createdAt, entry.sortOrder,
                    ),
                )
            }
            for (page in backup.studyPages) {
                execSQL(
                    "INSERT OR IGNORE INTO study_pages (notebook_id, page, payload, updated_at) " +
                        "SELECT ?, ?, ?, ? WHERE EXISTS (SELECT 1 FROM study_notebooks WHERE id = ?)",
                    arrayOf<Any?>(page.notebookId, page.page, page.payload, System.currentTimeMillis(), page.notebookId),
                )
            }
        }
        return RestoreResult(matched, backup.books.size - matched)
    }

    /** What a sync changed here: the books (by id) whose marks, notes or ink changed, and whether notebooks did. */
    class SyncApplied(val books: Set<String>, val notebooks: Boolean)

    /**
     * Makes this library hold [merged], the state two devices agreed on, where it held [local] when
     * the sync with [place] began. What changed here since is left as it is now, and only what differs
     * is written (see takeSync). What [merged] dropped was removed on the other device: a mark goes, a
     * notebook goes to the bin, from which it can still be brought back. A book whose file is not here
     * is kept as it is for the devices that have it, and [log] is the reading time of all of them.
     */
    fun applySync(
        local: LibraryBackup,
        merged: LibraryBackup,
        log: ReadingLog? = null,
        place: String = DRIVE_PLACE,
    ): SyncApplied = writableDatabase.transaction {
        val copies = syncCopies()
        val taken = takeSync(local, librarySynced(copies), merged, copies)
        val changes = taken.changes
        val books = readBooks()
        val byId = books.associateBy { it.id.digest() }
        val byFile = copies.associate { it.key.file to byId.getValue(it.id) }
        fun bookFor(record: BackupBook) = taken.own[record.id]?.let(byId::get)
        for (name in merged.shelves) addShelfName(name)
        for (change in changes.putOnShelves) putOnShelf((bookFor(change.book) ?: continue).id, change.shelf)
        for (change in changes.takeOffShelves) {
            val book = bookFor(change.book) ?: continue
            execSQL("DELETE FROM book_shelves WHERE book = ? AND shelf IN (SELECT id FROM shelves WHERE name_key = ?)",
                arrayOf(book.id, change.shelf.lowercase(Locale.ROOT)))
        }
        for (name in changes.removeShelves) {
            execSQL("DELETE FROM shelves WHERE name_key = ? AND id NOT IN (SELECT shelf FROM book_shelves)", arrayOf(name.lowercase(Locale.ROOT)))
        }
        for (record in changes.places) writePlace((bookFor(record) ?: continue).id, record)
        val touched = HashSet<String>()
        for (change in changes.removeAttachments) {
            val book = bookFor(change.book) ?: continue
            execSQL("DELETE FROM reader_attachments WHERE book = ? AND kind = ? AND slot = ?",
                arrayOf(book.id, change.attachment.kind, change.attachment.slot))
            touched += book.id
        }
        for (change in changes.putAttachments) {
            val book = bookFor(change.book) ?: continue
            writeAttachment(book.id, change.attachment)
            touched += book.id
        }
        for (id in taken.dropElsewhere) execSQL("DELETE FROM elsewhere_books WHERE id = ?", arrayOf(id))
        taken.putElsewhere.forEach { putElsewhere(it) }
        execSQL("DELETE FROM sync_held WHERE place = ?", arrayOf(place))
        for (id in taken.held + SYNC_HELD_KNOWN) execSQL("INSERT INTO sync_held VALUES (?, ?)", arrayOf(place, id))
        log?.let { keepReadingLog(it) }
        fun studyBook(digestId: String?, key: BackupBookKey?): String? =
            digestId?.let { byId[it]?.id } ?: key?.let { byFile[it.file]?.id }
        val now = System.currentTimeMillis()
        for (nb in changes.putNotebooks) {
            execSQL(
                "INSERT OR IGNORE INTO study_notebooks (id, title, template, book_id, updated_at, cover) VALUES (?, ?, ?, ?, ?, ?)",
                arrayOf<Any?>(nb.id, nb.title, nb.template, studyBook(nb.bookId, nb.bookKey), nb.updatedAt, nb.cover),
            )
            // One put in the bin here after the other device last changed it stays there.
            execSQL(
                "UPDATE study_notebooks SET title = ?, template = ?, updated_at = ?, cover = ?, deleted_at = 0 " +
                    "WHERE id = ? AND deleted_at <= ?",
                arrayOf<Any?>(nb.title, nb.template, nb.updatedAt, nb.cover, nb.id, nb.updatedAt),
            )
        }
        for (id in changes.binNotebooks) {
            execSQL("UPDATE study_notebooks SET deleted_at = ? WHERE id = ? AND deleted_at = 0", arrayOf<Any>(now, id))
        }
        for (id in changes.removeEntries) {
            execSQL("DELETE FROM study_entries WHERE id = ?", arrayOf<Any>(id))
        }
        for (entry in changes.putEntries) {
            execSQL(
                """
                INSERT OR REPLACE INTO study_entries (
                    id, notebook_id, kind, body, quote, book_id, book_title, page, location, ink_payload, created_at, sort_order
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf<Any?>(
                    entry.id, entry.notebookId, entry.kind, entry.body, entry.quote,
                    studyBook(entry.bookId, entry.bookKey), entry.bookTitle, entry.page,
                    entry.location, entry.inkPayload, entry.createdAt, entry.sortOrder,
                ),
            )
        }
        for (page in changes.removePages) {
            execSQL("DELETE FROM study_pages WHERE notebook_id = ? AND page = ?", arrayOf<Any>(page.notebookId, page.page))
        }
        for (page in changes.putPages) {
            execSQL(
                "INSERT OR REPLACE INTO study_pages (notebook_id, page, payload, updated_at) VALUES (?, ?, ?, ?)",
                arrayOf<Any?>(page.notebookId, page.page, page.payload, now),
            )
        }
        var linked = false
        for (nb in changes.linkNotebooks) {
            val book = studyBook(nb.bookId, nb.bookKey) ?: continue
            execSQL("UPDATE study_notebooks SET book_id = ? WHERE id = ? AND book_id IS NULL", arrayOf(book, nb.id))
            linked = true
        }
        for (entry in changes.linkEntries) {
            val book = studyBook(entry.bookId, entry.bookKey) ?: continue
            execSQL("UPDATE study_entries SET book_id = ? WHERE id = ? AND book_id IS NULL", arrayOf(book, entry.id))
            linked = true
        }
        SyncApplied(touched, linked || changes.touchesNotebooks)
    }

    private fun SQLiteDatabase.insertBackupAttachment(book: String, attachment: BackupAttachment) {
        execSQL("INSERT OR IGNORE INTO reader_attachments VALUES (?, ?, ?, ?)",
            arrayOf(book, attachment.kind, attachment.slot, attachment.payload))
    }

    fun replaceSource(source: Source, scan: ScannedSource, added: Long) = writableDatabase.transaction {
        val sourceValues = ContentValues().apply { put("uri", source.uri); put("name", source.name) }
        insertWithOnConflict("sources", null, sourceValues, SQLiteDatabase.CONFLICT_IGNORE)
        update("sources", sourceValues, "uri = ?", arrayOf(source.uri))
        delete("folders", "source = ?", arrayOf(source.uri))
        for (folder in scan.folders) {
            insertOrThrow("folders", null, ContentValues().apply {
                put("source", folder.source)
                put("id", folder.id)
                put("parent", folder.parent)
                put("name", folder.name)
            })
        }
        for (found in scan.books) upsertBook(found, added)
        takeWaiting()
    }

    fun addOpenedBook(source: Source, found: FoundBook, added: Long) = writableDatabase.transaction {
        execSQL("INSERT OR IGNORE INTO sources VALUES (?, ?)", arrayOf(source.uri, source.name))
        execSQL("INSERT OR IGNORE INTO folders VALUES (?, ?, NULL, ?)", arrayOf(source.uri, source.uri, source.name))
        upsertBook(found, added)
        execSQL("UPDATE books SET hidden = 0 WHERE id = ?", arrayOf(found.book.id))
        takeWaiting()
    }

    /** Adds the tour's sample book with its [marks], as it is made: one removed before leaves nothing behind. */
    fun addSampleBook(source: Source, found: FoundBook, marks: Map<String, String>, added: Long) = writableDatabase.transaction {
        delete("books", "id = ?", arrayOf(found.book.id))
        execSQL("INSERT OR IGNORE INTO sources VALUES (?, ?)", arrayOf(source.uri, source.name))
        execSQL("INSERT OR IGNORE INTO folders VALUES (?, ?, NULL, ?)", arrayOf(source.uri, source.uri, source.name))
        upsertBook(found, added)
        for ((slot, payload) in marks) writeAttachment(found.book.id, BackupAttachment("annotation", slot, payload))
    }

    private fun SQLiteDatabase.upsertBook(found: FoundBook, added: Long) {
        val (book, location) = found
        val fields = ContentValues().apply {
            put("filename", book.filename)
            put("format", book.format.name)
            put("title", book.title)
            put("author", book.author)
            put("pages", book.pages)
            put("size", book.size)
            put("modified", book.modified)
            put("series", book.series)
            put("series_index", book.seriesIndex)
            put("tags", encodeTags(book.tags))
        }
        if (update("books", fields, "id = ?", arrayOf(book.id)) == 0) {
            fields.put("id", book.id)
            fields.put("added", added)
            insertOrThrow("books", null, fields)
        }
        insertWithOnConflict("locations", null, ContentValues().apply {
            put("book", book.id)
            put("source", location.source)
            put("folder", location.folder)
            put("uri", location.uri)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /**
     * Moves what was read and written in book [from] to book [into], the same file reached
     * another way, and removes [from]. Where both hold the same record, [into] keeps its own.
     */
    fun mergeBook(from: String, into: String) = writableDatabase.transaction {
        for (table in listOf("reading_positions", "reader_attachments", "reading_history", "reading_sessions", "reading_coverage", "book_shelves")) {
            execSQL("UPDATE OR IGNORE $table SET book = ? WHERE book = ?", arrayOf(into, from))
        }
        execSQL(
            """UPDATE books SET
                progress = COALESCE(progress, (SELECT progress FROM books WHERE id = ?1)),
                opened = MAX(COALESCE(opened, 0), COALESCE((SELECT opened FROM books WHERE id = ?1), 0)),
                favorite = MAX(favorite, (SELECT favorite FROM books WHERE id = ?1))
            WHERE id = ?2""",
            arrayOf(from, into),
        )
        execSQL("UPDATE books SET opened = NULL WHERE id = ? AND opened = 0", arrayOf(into))
        // Notebook pages and entries name the book they quote, in JSON that may escape slashes.
        for ((old, new) in listOf(from to into, from.replace("/", "\\/") to into.replace("/", "\\/"))) {
            execSQL("UPDATE study_pages SET payload = replace(payload, ?, ?) WHERE instr(payload, ?) > 0", arrayOf(old, new, old))
            execSQL("UPDATE study_entries SET body = replace(body, ?, ?) WHERE instr(body, ?) > 0", arrayOf(old, new, old))
        }
        delete("books", "id = ?", arrayOf(from))
    }

    fun removeSource(uri: String) {
        writableDatabase.delete("sources", "uri = ?", arrayOf(uri))
    }

    fun saveShelf(id: Long?, name: String) = writableDatabase.transaction {
        val values = ContentValues().apply {
            put("name", name)
            put("name_key", name.lowercase(Locale.ROOT))
        }
        if (id == null) insertOrThrow("shelves", null, values)
        else {
            changeShelfElsewhere(id, name)
            update("shelves", values, "id = ?", arrayOf(id.toString()))
        }
    }

    /** Removes a shelf; the books on it stay in the library and on their other shelves. */
    fun deleteShelf(id: Long) = writableDatabase.transaction {
        changeShelfElsewhere(id, null)
        delete("shelves", "id = ?", arrayOf(id.toString()))
    }

    /** The books of other devices follow a shelf that is renamed here, or removed; without that a sync would bring it back for them. */
    private fun SQLiteDatabase.changeShelfElsewhere(id: Long, renamed: String?) {
        val name = rows("SELECT name FROM shelves WHERE id = ?", arrayOf(id.toString())) { getString(0) }.firstOrNull() ?: return
        for (record in elsewhereRecords()) record.withShelfChanged(name, renamed).let { if (it != record) putElsewhere(it) }
    }

    /** Puts [books] on the shelf [shelf] or takes them from it; what other shelves they stand on stays as it is. */
    fun setOnShelf(books: Set<String>, shelf: Long, on: Boolean) = writableDatabase.transaction {
        for (book in books) {
            if (on) execSQL("INSERT OR IGNORE INTO book_shelves (book, shelf) SELECT b.id, s.id FROM books b, shelves s WHERE b.id = ? AND s.id = ?",
                arrayOf<Any>(book, shelf))
            else execSQL("DELETE FROM book_shelves WHERE book = ? AND shelf = ?", arrayOf<Any>(book, shelf))
        }
    }

    fun updateBook(id: String, fields: ContentValues) {
        writableDatabase.update("books", fields, "id = ?", arrayOf(id))
    }

    fun updateBooks(ids: Set<String>, fields: ContentValues) = writableDatabase.transaction {
        ids.forEach { id -> update("books", fields, "id = ?", arrayOf(id)) }
    }

    fun restoreHidden(): Int = writableDatabase.update(
        // The tour's sample book, once removed, comes back only with the tour.
        "books", ContentValues().apply { put("hidden", 0) }, "hidden = 1 AND filename != ?", arrayOf(SAMPLE_BOOK_FILE),
    )

    fun markOpened(id: String, timestamp: Long) = writableDatabase.transaction {
        if (update("books", ContentValues().apply { put("opened", timestamp) }, "id = ?", arrayOf(id)) > 0) {
            insertOrThrow("reading_history", null, ContentValues().apply {
                put("book", id)
                put("opened", timestamp)
            })
        }
    }

    fun clearHistory(id: String?) = writableDatabase.transaction {
        val args = id?.let { arrayOf(it) }
        delete("reading_history", id?.let { "book = ?" }, args)
        update("books", ContentValues().apply { putNull("opened") }, id?.let { "id = ?" }, args)
    }

    fun ensureDefaultStudyNotebook(defaultTitle: String, now: Long): StudyNotebook = writableDatabase.transaction {
        val existing = readStudyNotebooks()
        existing.firstOrNull()?.let { return@transaction it }
        // The first default one may be waiting among the deleted; a new one must not take its place.
        val taken = rows("SELECT id FROM study_notebooks WHERE id = 'nb-default'") { getString(0) }.isNotEmpty()
        createStudyNotebookInDb(if (taken) "nb-$now" else "nb-default", defaultTitle, NotePaperTemplate.DOT, null, now)
    }

    fun studyNotebooks(): List<StudyNotebook> = readableDatabase.readStudyNotebooks()

    fun studyPages(notebookId: String): List<Pair<Int, String>> = readableDatabase.rows(
        "SELECT page, payload FROM study_pages WHERE notebook_id = ? ORDER BY page ASC",
        arrayOf(notebookId),
    ) { getInt(0) to getString(1) }

    /** Every paper the user brought that a page of any notebook, in the bin too, stands on. */
    fun customTemplatesOnPages(): Set<String> = readableDatabase.rows(
        "SELECT payload FROM study_pages WHERE instr(payload, ?) > 0",
        arrayOf("\"template\":\"custom:"),
    ) { getString(0) }.flatMapTo(HashSet()) { payload ->
        CUSTOM_TEMPLATE_ON_PAGE.findAll(payload).map { it.groupValues[1] }.asIterable()
    }

    fun allStudyPages(): List<Triple<String, Int, String>> = readableDatabase.rows(
        "SELECT notebook_id, page, payload FROM study_pages " +
            "WHERE notebook_id IN (SELECT id FROM study_notebooks WHERE deleted_at = 0) ORDER BY notebook_id ASC, page ASC",
    ) { Triple(getString(0), getInt(1), getString(2)) }

    fun saveStudyPages(notebookId: String, pages: List<Pair<Int, String>>, now: Long) {
        writableDatabase.transaction {
            for ((page, payload) in pages) {
                // An empty payload is a page number that no longer exists after pages were deleted.
                if (payload.isEmpty()) {
                    execSQL("DELETE FROM study_pages WHERE notebook_id = ? AND page = ?", arrayOf<Any>(notebookId, page))
                    continue
                }
                execSQL(
                    "INSERT OR REPLACE INTO study_pages (notebook_id, page, payload, updated_at) " +
                        "SELECT ?, ?, ?, ? WHERE EXISTS (SELECT 1 FROM study_notebooks WHERE id = ?)",
                    arrayOf<Any>(notebookId, page, payload, now, notebookId),
                )
            }
            execSQL("UPDATE study_notebooks SET updated_at = ? WHERE id = ?", arrayOf<Any>(now, notebookId))
        }
    }

    fun studyEntries(notebookId: String): List<StudyNoteEntry> = readableDatabase.rows(
        """
        SELECT id, notebook_id, kind, body, quote, book_id, book_title, page, location, ink_payload, created_at, sort_order
        FROM study_entries
        WHERE notebook_id = ?
        ORDER BY sort_order ASC, created_at DESC
        """.trimIndent(),
        arrayOf(notebookId),
    ) {
        StudyNoteEntry(
            id = getString(0),
            notebookId = getString(1),
            kind = getString(2),
            body = getString(3),
            quote = getString(4),
            bookId = if (isNull(5)) null else getString(5),
            bookTitle = getString(6),
            page = if (isNull(7)) null else getInt(7),
            location = if (isNull(8)) null else getString(8),
            inkPayload = if (isNull(9)) null else getString(9),
            createdAt = getLong(10),
            sortOrder = getInt(11),
        )
    }

    fun createStudyNotebook(
        id: String,
        title: String,
        template: NotePaperTemplate,
        bookId: String?,
        now: Long,
        cover: String = "",
    ): StudyNotebook = writableDatabase.transaction {
        createStudyNotebookInDb(id, title, template, bookId, now, cover)
    }

    fun setStudyNotebookCover(notebookId: String, cover: String) = writableDatabase.transaction {
        val values = ContentValues().apply {
            put("cover", cover)
            put("updated_at", System.currentTimeMillis())
        }
        update("study_notebooks", values, "id = ?", arrayOf(notebookId))
    }

    /** A notebook counts as changed when anything in it is: a sync tells two copies apart by this. */
    private fun SQLiteDatabase.touchStudyNotebook(notebookId: String) {
        update("study_notebooks", ContentValues().apply { put("updated_at", System.currentTimeMillis()) }, "id = ?", arrayOf(notebookId))
    }

    /**
     * Puts a notebook among the deleted ones with everything in it, or with [now] null takes it back
     * out. Either counts as a change to it, so a sync carries a notebook brought back to the other devices.
     */
    fun binStudyNotebook(notebookId: String, now: Long?) = writableDatabase.transaction {
        val values = ContentValues().apply {
            put("deleted_at", now ?: 0L)
            put("updated_at", now ?: System.currentTimeMillis())
        }
        update("study_notebooks", values, "id = ?", arrayOf(notebookId))
    }

    /** Takes a notebook back out of the deleted ones, last changed at [updatedAt]. */
    fun putStudyNotebookBack(notebookId: String, updatedAt: Long) = writableDatabase.transaction {
        val values = ContentValues().apply {
            put("deleted_at", 0L)
            put("updated_at", updatedAt)
        }
        update("study_notebooks", values, "id = ?", arrayOf(notebookId))
    }

    fun binnedStudyNotebooks(): List<StudyNotebook> = readableDatabase.readStudyNotebooks(binned = true)

    /** Removes for good what was deleted before [before]. */
    fun emptyNotebookBin(before: Long) = writableDatabase.transaction {
        delete("study_notebooks", "deleted_at > 0 AND deleted_at < ?", arrayOf(before.toString()))
    }

    fun renameStudyNotebook(notebookId: String, title: String, now: Long) = writableDatabase.transaction {
        update(
            "study_notebooks",
            ContentValues().apply {
                put("title", title)
                put("updated_at", now)
            },
            "id = ?",
            arrayOf(notebookId),
        )
    }

    fun deleteStudyNotebook(notebookId: String) = writableDatabase.transaction {
        delete("study_notebooks", "id = ?", arrayOf(notebookId))
    }

    fun updateStudyNotebookTemplate(notebookId: String, template: NotePaperTemplate, now: Long) = writableDatabase.transaction {
        update(
            "study_notebooks",
            ContentValues().apply {
                put("template", template.id)
                put("updated_at", now)
            },
            "id = ?",
            arrayOf(notebookId),
        )
    }

    fun addStudyEntry(entry: StudyNoteEntry, submittedDraft: String? = null) = writableDatabase.transaction {
        val nextSortOrder = if (entry.sortOrder != 0) entry.sortOrder else {
            val currentMin = rawQuery("SELECT MIN(sort_order) FROM study_entries WHERE notebook_id = ?", arrayOf(entry.notebookId)).use {
                if (it.moveToFirst() && !it.isNull(0)) it.getInt(0) else 1
            }
            minOf(0, currentMin) - 1
        }
        insertWithOnConflict(
            "study_entries",
            null,
            ContentValues().apply {
                put("id", entry.id)
                put("notebook_id", entry.notebookId)
                put("kind", entry.kind)
                put("body", entry.body)
                put("quote", entry.quote)
                put("book_id", entry.bookId)
                put("book_title", entry.bookTitle)
                put("page", entry.page)
                put("location", entry.location)
                put("ink_payload", entry.inkPayload)
                put("created_at", entry.createdAt)
                put("sort_order", nextSortOrder)
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
        update(
            "study_notebooks",
            ContentValues().apply { put("updated_at", entry.createdAt) },
            "id = ?",
            arrayOf(entry.notebookId),
        )
        if (submittedDraft != null && entry.bookId != null) {
            delete("reader_attachments",
                "book = ? AND kind = 'notebook' AND slot = 'text' AND payload = ?",
                arrayOf(entry.bookId, submittedDraft))
        }
    }

    fun updateStudyEntry(entryId: String, body: String, now: Long) = writableDatabase.transaction {
        update("study_entries", ContentValues().apply { put("body", body) }, "id = ?", arrayOf(entryId))
        rawQuery("SELECT notebook_id FROM study_entries WHERE id = ?", arrayOf(entryId)).use {
            if (it.moveToFirst()) {
                val nbId = it.getString(0)
                update("study_notebooks", ContentValues().apply { put("updated_at", now) }, "id = ?", arrayOf(nbId))
            }
        }
    }

    fun reorderStudyEntry(notebookId: String, entryId: String, delta: Int) = writableDatabase.transaction {
        if (delta == 0) return@transaction
        val ids = rows(
            "SELECT id FROM study_entries WHERE notebook_id = ? ORDER BY sort_order ASC, created_at DESC",
            arrayOf(notebookId),
        ) { getString(0) }.toMutableList()
        val index = ids.indexOf(entryId)
        val target = (index + delta).coerceIn(0, (ids.size - 1).coerceAtLeast(0))
        if (index < 0 || index == target) return@transaction
        val item = ids.removeAt(index)
        ids.add(target, item)
        ids.forEachIndexed { order, id ->
            update("study_entries", ContentValues().apply { put("sort_order", order) }, "id = ?", arrayOf(id))
        }
        touchStudyNotebook(notebookId)
    }

    fun deleteStudyEntry(entryId: String) = writableDatabase.transaction {
        val notebook = rows("SELECT notebook_id FROM study_entries WHERE id = ?", arrayOf(entryId)) { getString(0) }.firstOrNull()
        delete("study_entries", "id = ?", arrayOf(entryId))
        notebook?.let { touchStudyNotebook(it) }
    }

    fun relinkStudyBook(
        oldBookId: String?,
        newBookId: String,
        newBookTitle: String,
        oldBookTitle: String = "",
        entryId: String? = null,
    ) = writableDatabase.transaction {
        if (!oldBookId.isNullOrBlank()) {
            update(
                "study_notebooks",
                ContentValues().apply { put("book_id", newBookId) },
                "book_id = ?",
                arrayOf(oldBookId),
            )
            update(
                "study_entries",
                ContentValues().apply {
                    put("book_id", newBookId)
                    if (newBookTitle.isNotBlank()) put("book_title", newBookTitle)
                },
                "book_id = ?",
                arrayOf(oldBookId),
            )
        }
        if (oldBookTitle.isNotBlank()) {
            update(
                "study_entries",
                ContentValues().apply {
                    put("book_id", newBookId)
                    if (newBookTitle.isNotBlank()) put("book_title", newBookTitle)
                },
                "(book_id IS NULL OR book_id = '') AND book_title = ?",
                arrayOf(oldBookTitle),
            )
        }
        if (!entryId.isNullOrBlank()) {
            update(
                "study_entries",
                ContentValues().apply {
                    put("book_id", newBookId)
                    if (newBookTitle.isNotBlank()) put("book_title", newBookTitle)
                },
                "id = ?",
                arrayOf(entryId),
            )
        }
    }

    private fun SQLiteDatabase.createStudyNotebookInDb(
        id: String,
        title: String,
        template: NotePaperTemplate,
        bookId: String?,
        now: Long,
        cover: String = "",
    ): StudyNotebook {
        insertWithOnConflict(
            "study_notebooks",
            null,
            ContentValues().apply {
                put("id", id)
                put("title", title)
                put("template", template.id)
                put("book_id", bookId)
                put("updated_at", now)
                put("cover", cover)
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
        return StudyNotebook(id, title, template, bookId, now, 0, cover)
    }

    private fun SQLiteDatabase.readStudyNotebooks(binned: Boolean = false): List<StudyNotebook> {
        val pageCounts = mutableMapOf<String, Int>()
        val pages = mutableMapOf<String, Int>()
        rawQuery("SELECT notebook_id, payload FROM study_pages", null).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0)
                pages[id] = (pages[id] ?: 0) + 1
                pageCounts[id] = (pageCounts[id] ?: 0) + countScrapPageItems(cursor.getString(1))
            }
        }
        return rows(
            """
            SELECT n.id, n.title, n.template, n.book_id, n.updated_at, COUNT(e.id), n.cover, n.deleted_at
            FROM study_notebooks n
            LEFT JOIN study_entries e ON e.notebook_id = n.id
            WHERE ${if (binned) "n.deleted_at > 0" else "n.deleted_at = 0"}
            GROUP BY n.id
            ORDER BY n.deleted_at DESC, n.updated_at DESC, n.title ASC
            """.trimIndent(),
        ) {
            val id = getString(0)
            StudyNotebook(
                id = id,
                title = getString(1),
                template = NotePaperTemplate.fromId(getString(2)),
                bookId = if (isNull(3)) null else getString(3),
                updatedAt = getLong(4),
                entryCount = pageCounts[id] ?: getInt(5),
                pageCount = pages[id] ?: 0,
                cover = getString(6),
                deletedAt = getLong(7),
            )
        }
    }

    private fun countScrapPageItems(raw: String): Int = runCatching {
        val json = org.json.JSONObject(raw)
        val items = json.optJSONArray("items")?.length() ?: 0
        val hasInk = (json.optJSONArray("strokes")?.length() ?: 0) > 0
        scrapPageItemCount(items, hasInk)
    }.getOrDefault(0)

    private fun SQLiteDatabase.readBooks(where: String = ""): List<Book> {
        val shelves = rows("SELECT book, shelf FROM book_shelves") { getString(0) to getLong(1) }.groupBy({ it.first }, { it.second })
        return rows(
            "SELECT id, filename, format, title, author, pages, size, modified, added, opened, favorite, progress, series, series_index, tags FROM books $where",
        ) { readBook(shelves[getString(0)].orEmpty().toSet()) }
    }

    private fun Cursor.readBook(shelves: Set<Long>) =
        Book(
            // Titles saved before PDF text decoding was fixed are repaired as they are read.
            getString(0), getString(1), BookFormat.valueOf(getString(2)),
            resolveBookTitle(getString(3).orEmpty(), getString(1).orEmpty()), cleanMetadataText(getString(4).orEmpty()),
            if (isNull(5)) null else getInt(5), getLong(6), getLong(7), getLong(8),
            if (isNull(9)) null else getLong(9), getInt(10) != 0,
            if (isNull(11)) null else getInt(11), shelves,
            series = getString(12).orEmpty(),
            seriesIndex = getInt(13),
            tags = decodeTags(getString(14).orEmpty()),
        )

    private fun encodeTags(tags: List<String>): String =
        if (tags.isEmpty()) "" else org.json.JSONArray(tags).toString()

    private fun decodeTags(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i).trim()
                    if (value.isNotEmpty()) add(value)
                }
            }
        }.getOrElse {
            raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        }
    }

    private inline fun <T> SQLiteDatabase.rows(sql: String, arguments: Array<String>? = null, read: Cursor.() -> T): List<T> =
        rawQuery(sql, arguments).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.read()) } }

    private inline fun <T> SQLiteDatabase.transaction(block: SQLiteDatabase.() -> T): T {
        beginTransaction()
        try {
            return block().also { setTransactionSuccessful() }
        } finally {
            endTransaction()
        }
    }
}

private val CUSTOM_TEMPLATE_ON_PAGE = Regex(""""template":"(custom:[^"]+)"""")

/** Google Drive among the clouds a book may be held from; the only one on Android. */
internal const val DRIVE_PLACE = "drive"

/** Before the id of a book whose file is on another device, so that no file here can have the same. */
internal const val ELSEWHERE_ID = "elsewhere:"
