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

internal class LibraryDatabase(context: Context, name: String = "fumiha.db") : SQLiteOpenHelper(context, name, null, 10) {
    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onOpen(db: SQLiteDatabase) {
        // When each place was saved, for telling two devices' places apart in a sync. A table of its
        // own, made where it is missing, so that the library's own tables stay as every version knows them.
        if (!db.isReadOnly) db.execSQL(
            "CREATE TABLE IF NOT EXISTS reading_position_times (book TEXT PRIMARY KEY NOT NULL, saved_at INTEGER NOT NULL)",
        )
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
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        check(oldVersion in 1..9 && newVersion == 10)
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

    /** All the time recorded in one book. */
    fun readingMillis(book: String): Long =
        readableDatabase.rawQuery("SELECT COALESCE(SUM(duration), 0) FROM reading_sessions WHERE book = ?", arrayOf(book)).use {
            if (it.moveToFirst()) it.getLong(0) else 0L
        }

    /** Time per day between [dayBoundaries], and per book: ever, on the day starting at [today], and over the whole span. */
    fun readingSessions(dayBoundaries: List<Long>, today: Long = dayBoundaries.first()): ReadingSessionTotals = readableDatabase.run {
        val byBook = rows("SELECT book, SUM(duration) FROM reading_sessions GROUP BY book ORDER BY SUM(duration) DESC, book") {
            getString(0) to getLong(1)
        }.toMap()
        fun booksBetween(from: Long, to: Long) = rows(
            "SELECT book, SUM(duration) FROM reading_sessions WHERE started >= CAST(? AS INTEGER) AND started < CAST(? AS INTEGER) " +
                "GROUP BY book ORDER BY SUM(duration) DESC, book",
            arrayOf(from.toString(), to.toString()),
        ) { getString(0) to getLong(1) }.toMap()
        val days = dayTotals(dayBoundaries)
        ReadingSessionTotals(
            days.toList(),
            byBook,
            todayBooksMillis = booksBetween(today, today + 86_400_000L),
            weekBooksMillis = booksBetween(dayBoundaries.first(), dayBoundaries.last()),
        )
    }

    /** Reading time per day between [dayBoundaries], a session that runs past midnight split between the days. */
    private fun dayTotals(dayBoundaries: List<Long>): LongArray {
        val days = LongArray(dayBoundaries.size - 1)
        readableDatabase.rawQuery("SELECT started, duration FROM reading_sessions WHERE started < ? AND started + duration > CAST(? AS INTEGER)",
            arrayOf(dayBoundaries.last().toString(), dayBoundaries.first().toString())).use { cursor ->
            while (cursor.moveToNext()) {
                val start = cursor.getLong(0)
                val end = start + cursor.getLong(1)
                for (index in days.indices) {
                    days[index] += (minOf(end, dayBoundaries[index + 1]) - maxOf(start, dayBoundaries[index])).coerceAtLeast(0)
                }
            }
        }
        return days
    }

    /** Reading time per day between the calendar days in [dayBoundaries], oldest first. */
    fun readingDays(dayBoundaries: List<Long>): List<Long> = dayTotals(dayBoundaries).toList()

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
        )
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

    fun backup(): LibraryBackup = readableDatabase.run {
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
            val shelf = shelves[book.shelfId]
            val position = positions[book.id]
            val notes = attachments[book.id].orEmpty()
            if (shelf == null && position == null && book.progress == null && notes.isEmpty()) return@mapNotNull null
            BackupBook(book.id.digest(), BackupBookKey(book), shelf, book.progress, position, book.opened, notes,
                placedAt[book.id].takeIf { position != null })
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
        LibraryBackup(shelves.values.toList(), books, studyNotebooks, studyEntries, studyPages)
    }

    fun restoreBackup(backup: LibraryBackup): RestoreResult {
        var matched = 0
        writableDatabase.transaction {
            val books = readBooks()
            val byId = books.associateBy { it.id.digest() }
            val byKey = books.groupBy(::BackupBookKey)
            val incomingKeys = backup.books.groupingBy { it.key }.eachCount()
            val exactMatches = backup.books.mapNotNull { record ->
                byId[record.id]?.takeIf { it.format == record.key.format }?.let { record.id to it }
            }.toMap()
            val restored = exactMatches.values.mapTo(mutableSetOf()) { it.id }
            val shelfNames = (backup.shelves + backup.books.mapNotNull { it.shelf }).distinct()
            for (name in shelfNames) {
                execSQL("INSERT OR IGNORE INTO shelves (name, name_key) VALUES (?, ?)", arrayOf(name, name.lowercase(Locale.ROOT)))
            }
            val resolvedBookByDigest = mutableMapOf<String, Book>()
            for (record in backup.books) {
                val book = exactMatches[record.id] ?: byKey[record.key]?.singleOrNull()?.takeIf {
                    record.key.size > 0 && incomingKeys[record.key] == 1 && restored.add(it.id)
                } ?: continue
                resolvedBookByDigest[record.id] = book
                matched++
                val shelf = record.shelf
                if (shelf != null && book.shelfId == null) {
                    execSQL("UPDATE books SET shelf_id = (SELECT id FROM shelves WHERE name_key = ?) WHERE id = ?",
                        arrayOf(shelf.lowercase(Locale.ROOT), book.id))
                }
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
                return key?.let { byKey[it]?.singleOrNull()?.id }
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
     * the sync began. What changed here since is left as it is now, and only what differs is written
     * (see syncChanges). What [merged] dropped was removed on the other device: a mark goes, a notebook
     * goes to the bin, from which it can still be brought back.
     */
    fun applySync(local: LibraryBackup, merged: LibraryBackup): SyncApplied = writableDatabase.transaction {
        val changes = syncChanges(local, backup(), merged)
        val books = readBooks()
        val byId = books.associateBy { it.id.digest() }
        val byKey = books.groupBy(::BackupBookKey)
        fun bookFor(record: BackupBook) =
            byId[record.id]?.takeIf { it.format == record.key.format } ?: byKey[record.key]?.singleOrNull()
        for (name in merged.shelves) {
            execSQL("INSERT OR IGNORE INTO shelves (name, name_key) VALUES (?, ?)", arrayOf(name, name.lowercase(Locale.ROOT)))
        }
        for (record in changes.places) {
            val book = bookFor(record) ?: continue
            if (record.location != null) {
                execSQL("INSERT OR REPLACE INTO reading_positions VALUES (?, ?)", arrayOf(book.id, record.location))
                record.placedAt?.let { at ->
                    execSQL("INSERT OR REPLACE INTO reading_position_times VALUES (?, ?)", arrayOf<Any>(book.id, at))
                }
            }
            execSQL("UPDATE books SET progress = COALESCE(?, progress), opened = COALESCE(?, opened) WHERE id = ?",
                arrayOf<Any?>(record.progress, record.opened, book.id))
        }
        val touched = HashSet<String>()
        for (change in changes.removeAttachments) {
            val book = bookFor(change.book) ?: continue
            execSQL("DELETE FROM reader_attachments WHERE book = ? AND kind = ? AND slot = ?",
                arrayOf(book.id, change.attachment.kind, change.attachment.slot))
            touched += book.id
        }
        for (change in changes.putAttachments) {
            val book = bookFor(change.book) ?: continue
            execSQL("INSERT OR REPLACE INTO reader_attachments VALUES (?, ?, ?, ?)",
                arrayOf(book.id, change.attachment.kind, change.attachment.slot, change.attachment.payload))
            touched += book.id
        }
        fun studyBook(digestId: String?, key: BackupBookKey?): String? =
            digestId?.let { byId[it]?.id } ?: key?.let { byKey[it]?.singleOrNull()?.id }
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
        SyncApplied(touched, changes.touchesNotebooks)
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
    }

    fun addOpenedBook(source: Source, found: FoundBook, added: Long) = writableDatabase.transaction {
        execSQL("INSERT OR IGNORE INTO sources VALUES (?, ?)", arrayOf(source.uri, source.name))
        execSQL("INSERT OR IGNORE INTO folders VALUES (?, ?, NULL, ?)", arrayOf(source.uri, source.uri, source.name))
        upsertBook(found, added)
        execSQL("UPDATE books SET hidden = 0 WHERE id = ?", arrayOf(found.book.id))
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
        for (table in listOf("reading_positions", "reader_attachments", "reading_history", "reading_sessions", "reading_coverage")) {
            execSQL("UPDATE OR IGNORE $table SET book = ? WHERE book = ?", arrayOf(into, from))
        }
        execSQL(
            """UPDATE books SET
                progress = COALESCE(progress, (SELECT progress FROM books WHERE id = ?1)),
                opened = MAX(COALESCE(opened, 0), COALESCE((SELECT opened FROM books WHERE id = ?1), 0)),
                favorite = MAX(favorite, (SELECT favorite FROM books WHERE id = ?1)),
                shelf_id = COALESCE(shelf_id, (SELECT shelf_id FROM books WHERE id = ?1))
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

    fun saveShelf(id: Long?, name: String) {
        val values = ContentValues().apply {
            put("name", name)
            put("name_key", name.lowercase(Locale.ROOT))
        }
        if (id == null) writableDatabase.insertOrThrow("shelves", null, values)
        else writableDatabase.update("shelves", values, "id = ?", arrayOf(id.toString()))
    }

    fun deleteShelf(id: Long) {
        writableDatabase.delete("shelves", "id = ?", arrayOf(id.toString()))
    }

    fun updateBook(id: String, fields: ContentValues) {
        writableDatabase.update("books", fields, "id = ?", arrayOf(id))
    }

    fun updateBooks(ids: Set<String>, fields: ContentValues) = writableDatabase.transaction {
        ids.forEach { id -> update("books", fields, "id = ?", arrayOf(id)) }
    }

    fun restoreHidden(): Int = writableDatabase.update(
        "books", ContentValues().apply { put("hidden", 0) }, "hidden = 1", null,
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
        rawQuery("SELECT notebook_id, payload FROM study_pages", null).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0)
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

    private fun SQLiteDatabase.readBooks(where: String = "") = rows(
        "SELECT id, filename, format, title, author, pages, size, modified, added, opened, favorite, progress, shelf_id, series, series_index, tags FROM books $where",
    ) {
        Book(
            // Titles saved before PDF text decoding was fixed are repaired as they are read.
            getString(0), getString(1), BookFormat.valueOf(getString(2)),
            resolveBookTitle(getString(3).orEmpty(), getString(1).orEmpty()), cleanMetadataText(getString(4).orEmpty()),
            if (isNull(5)) null else getInt(5), getLong(6), getLong(7), getLong(8),
            if (isNull(9)) null else getLong(9), getInt(10) != 0,
            if (isNull(11)) null else getInt(11), if (isNull(12)) null else getLong(12),
            series = getString(13).orEmpty(),
            seriesIndex = getInt(14),
            tags = decodeTags(getString(15).orEmpty()),
        )
    }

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
