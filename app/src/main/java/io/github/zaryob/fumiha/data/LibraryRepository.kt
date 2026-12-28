package io.github.zaryob.fumiha.data

import android.content.ContentValues
import io.github.zaryob.fumiha.engine.BookFormat
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.edit
import io.github.zaryob.fumiha.R
import io.github.zaryob.fumiha.bookUri
import java.io.IOException
import java.io.OutputStream
import java.util.BitSet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class LibraryRepository private constructor(private val context: Context) {
    private val database = LibraryDatabase(context)
    private val resolver = context.contentResolver
    private val metadata = DocumentMetadata(resolver, context.cacheDir)
    private val documents = DocumentSource(resolver, metadata, context.getString(io.github.zaryob.fumiha.R.string.folder_untitled))
    private val openedBooks = OpenedBooks(context)
    private val covers = CoverCache(context.cacheDir.resolve("covers"), metadata::cover)
    private val preferences = context.getSharedPreferences("library", Context.MODE_PRIVATE)
    private val readingPreferences = context.getSharedPreferences("reading", Context.MODE_PRIVATE)
    private val mutex = Mutex()
    private val scanMutex = Mutex()
    private val readingSessionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastReadingSession: Job? = null
    private val snapshot = MutableStateFlow(LibrarySnapshot())
    val library = snapshot.asStateFlow()
    val coverUpdates = covers.updates

    fun trimMemory() = covers.trimMemory()

    init {
        // Private temporary files from an interrupted process cannot be reused.
        Dispatchers.IO.dispatch(kotlin.coroutines.EmptyCoroutineContext) {
            context.cacheDir.listFiles()?.filter {
                it.name.startsWith("document-") && it.extension == "tmp" &&
                    it.lastModified() < System.currentTimeMillis() - 24 * 60 * 60 * 1000
            }?.forEach { it.delete() }
        }
    }

    fun preferences() = LibraryPreferences(
        enumValue(preferences.getString("mode", null), LibraryMode.SCAN),
        enumValue(preferences.getString("layout", null), BookLayout.COVERS),
        enumValue(preferences.getString("sort", null), SortOrder.TITLE),
        preferences.getBoolean("covers", true),
        preferences.getBoolean("recent", true),
        preferences.getBoolean("always_choose_reader", false),
        enumValue(preferences.getString("recent_sort", null), SortOrder.OPENED),
        preferences.getBoolean("scan_on_start", false),
    )

    fun savePreferences(value: LibraryPreferences) {
        preferences.edit()
            .putString("mode", value.mode.name)
            .putString("layout", value.layout.name)
            .putString("sort", value.sort.name)
            .putBoolean("covers", value.showCovers)
            .putBoolean("recent", value.showRecent)
            .putBoolean("always_choose_reader", value.alwaysChooseReader)
            .putString("recent_sort", value.recentSort.name)
            .putBoolean("scan_on_start", value.autoScanFolders)
            .apply()
    }

    suspend fun load() = change { migrateBookmarks() }

    private fun migrateBookmarks() {
        if (readingPreferences.getBoolean("bookmarks.migrated", false)) return
        val legacy = readingPreferences.all.filterKeys { it.startsWith("bookmarks:") }
        if (legacy.isNotEmpty()) database.migrateBookmarks(legacy)
        readingPreferences.edit(commit = true) {
            legacy.keys.forEach { remove(it) }
            putBoolean("bookmarks.migrated", true)
        }
    }

    internal suspend fun exportBackup(uri: Uri) = withContext(Dispatchers.IO) {
        val backup = mutex.withLock {
            migrateBookmarks()
            database.backup()
        }
        val stream = resolver.openOutputStream(uri, "wt") ?: throw IOException("Cannot write backup")
        backup.writeTo(stream.bufferedWriter())
    }

    internal suspend fun restoreBackup(uri: Uri): RestoreResult = withContext(Dispatchers.IO) {
        val stream = resolver.openInputStream(uri) ?: throw IOException("Cannot read backup")
        val backup = LibraryBackup.readFrom(stream.bufferedReader())
        change {
            migrateBookmarks()
            database.restoreBackup(backup)
        }
    }

    /** What a sync brought: the state taken, and the books (by id) and notebooks it changed here. */
    internal class DriveSyncResult(val merged: SyncState, val touchedBooks: Set<String>, val touchedNotebooks: Boolean)

    /**
     * This device's part of a sync: its library now, merged with the Drive copy and taken back. It
     * runs to its end even when the screen that asked for it goes, and the merged state counts as
     * agreed for the next sync only once this library holds it.
     */
    internal suspend fun syncDrive(
        drive: DriveSync,
        settings: Map<String, String>,
        settingsAt: Long,
        profile: SyncProfile? = null,
    ): DriveSyncResult =
        readingSessionScope.async {
            synchronized(this@LibraryRepository) { lastReadingSession }?.join()
            val local = mutex.withLock {
                migrateBookmarks()
                database.syncLibrary(DRIVE_PLACE)
            }
            val pending = drive.sync(
                SyncState(local.library, settings, settingsAt, profile = profile, readingLog = local.log.takeIf { !it.isEmpty }),
                local.held,
            )
            withContext(NonCancellable) {
                val applied = change { database.applySync(local.library, pending.merged.library, pending.merged.readingLog) }
                drive.accept(pending)
                DriveSyncResult(pending.merged, applied.books, applied.notebooks)
            }
        }.await()

    suspend fun addFolder(uri: Uri) = withContext(Dispatchers.IO) {
        scanMutex.withLock {
            if (uri.scheme == "file") {
                // A folder from the built-in browser is read directly; there is no grant to keep.
                scan(documents.describe(uri))
                return@withLock
            }
            require(DocumentsContract.isTreeUri(uri)) { "Select a folder in Android’s file picker." }
            val alreadyGranted = resolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
            try {
                resolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            } catch (_: SecurityException) {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            try {
                scan(documents.describe(uri))
            } finally {
                if (!alreadyGranted && snapshot.value.sources.none { it.uri == uri.toString() }) release(uri)
            }
        }
    }

    suspend fun refresh(): List<String> = withContext(Dispatchers.IO) {
        scanMutex.withLock {
            val failures = mutableListOf<String>()
            for (source in snapshot.value.sources) {
                // A folder an earlier build read directly waits to be chosen again in the picker.
                if (holdsSingleBooks(source.uri) || source.uri.startsWith("file:")) continue
                try {
                    scan(documents.describe(Uri.parse(source.uri)))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    failures.add(source.name)
                }
            }
            covers.refresh()
            failures
        }
    }

    internal suspend fun openFile(uri: Uri, mime: String?): Book = withContext(Dispatchers.IO) {
        scanMutex.withLock {
            val id = openedBooks.id(uri)
            val catalog = mutex.withLock { database.snapshot().also { snapshot.value = it } }
            val current = catalog.books.firstOrNull { book ->
                book.id == id || book.locations.any { it.uri == uri.toString() }
            }
            if (current != null && bookUri(context, current, null, null) != null) return@withLock current
            val (filename, format) = openedBooks.describe(uri, mime)
            val retained = openedBooks.keep(uri, id, filename, format)
            val source = Source(OPENED_BOOKS, context.getString(R.string.tools_opened_files))
            val found = FoundBook(
                documents.readFile(id, retained, filename, format),
                BookLocation(source.uri, source.uri, retained.toString()),
            )
            change { database.addOpenedBook(source, found, System.currentTimeMillis()) }
            snapshot.value.books.first { it.id == id }
        }
    }

    internal suspend fun importCalibreBook(
        listing: CalibreEntry,
        download: CalibreDownload,
        transfer: suspend (OutputStream) -> Unit,
    ): Book = withContext(Dispatchers.IO) {
        scanMutex.withLock {
            val id = "fumiha:calibre:" + download.url.toString().digest()
            val current = mutex.withLock { database.snapshot().books.firstOrNull { it.id == id } }
            if (current != null && bookUri(context, current, null, null) != null) return@withLock current
            val safeTitle = listing.title.map { if (it == '/' || it == '\\' || it.isISOControl()) ' ' else it }
                .joinToString("").trim().take(140).ifBlank { "Calibre" }
            val filename = "$safeTitle.${download.format.label.lowercase()}"
            val retained = openedBooks.save(id, filename, download.format, transfer)
            val source = Source(OPENED_BOOKS, context.getString(R.string.tools_opened_files))
            val metadata = documents.readFile(id, retained, filename, download.format)
            val book = metadata.copy(title = listing.title, author = listing.author.ifBlank { metadata.author })
            val found = FoundBook(book, BookLocation(source.uri, source.uri, retained.toString()))
            change { database.addOpenedBook(source, found, System.currentTimeMillis()) }
            snapshot.value.books.first { it.id == id }
        }
    }

    /** A book that came from a nearby device; [header] is what its sender said of it. */
    internal suspend fun importNearbyBook(
        header: org.json.JSONObject,
        transfer: suspend (OutputStream) -> Unit,
    ): Book = withContext(Dispatchers.IO) {
        scanMutex.withLock {
            val format = BookFormat.entries.firstOrNull { it.name == header.optString("format") }
                ?: throw IOException("Unknown format")
            val name = header.optString("name").map { if (it == '/' || it == '\\' || it.isISOControl()) ' ' else it }
                .joinToString("").trim().take(140).ifBlank { "Book.${format.label.lowercase()}" }
            val id = "fumiha:nearby:" + "$name|${header.optLong("size")}|${header.optString("title")}".digest()
            val books = mutex.withLock { database.snapshot().books }
            val current = books.firstOrNull { it.id == id } ?: books.sameFile(name, format, header.optLong("size"))
            if (current != null && bookUri(context, current, null, null) != null) return@withLock current
            val retained = openedBooks.save(id, name, format, transfer)
            val source = Source(OPENED_BOOKS, context.getString(R.string.tools_opened_files))
            val metadata = documents.readFile(id, retained, name, format)
            val book = metadata.copy(
                title = header.optString("title").ifBlank { metadata.title },
                author = header.optString("author").ifBlank { metadata.author },
            )
            change { database.addOpenedBook(source, FoundBook(book, BookLocation(source.uri, source.uri, retained.toString())), System.currentTimeMillis()) }
            snapshot.value.books.first { it.id == id }
        }
    }

    /**
     * Puts the tour's [sample] book in the library with its marks, and its quote in a notebook; [file]
     * is the book itself. One that is there already is left as the reader has it, but for the mark made
     * in this walk through the tour. Returns the notebook a quote was put into.
     */
    internal suspend fun keepSampleBook(sample: SampleBook, file: ByteArray): String? = withContext(Dispatchers.IO) {
        scanMutex.withLock {
            val now = System.currentTimeMillis()
            val current = mutex.withLock { database.snapshot().books.firstOrNull { it.id == SAMPLE_BOOK_ID } }
            if (current != null) {
                for ((slot, payload) in sample.ownMark(now)) saveReaderAttachment(current, "annotation", slot, payload)
                return@withLock null
            }
            val retained = openedBooks.save(SAMPLE_BOOK_ID, SAMPLE_BOOK_FILE, BookFormat.EPUB) { it.write(file) }
            // A source of its own, so that no folder of the reader's is named for it.
            val source = Source(SAMPLE_BOOK_ID, sample.title)
            val book = documents.readFile(SAMPLE_BOOK_ID, retained, SAMPLE_BOOK_FILE, BookFormat.EPUB).copy(title = sample.title)
            change {
                database.addSampleBook(source, FoundBook(book, BookLocation(source.uri, source.uri, retained.toString())), sample.marks(now), now)
                val pages = database.allStudyPages()
                if (pages.any { SAMPLE_QUOTE in it.third }) return@change null
                val notebooks = database.studyNotebooks()
                val written = pages.map { it.first } + notebooks.filter { it.entryCount > 0 }.map { it.id }
                val notebook = sampleNotebookAmong(notebooks.map { it.id }, written.toSet()) ?: "$SAMPLE_NOTEBOOK-$now".also { id ->
                    val title = if (notebooks.isEmpty()) sample.onlyNotebook else sample.notebook
                    database.createStudyNotebook(id, title, NotePaperTemplate.DOT, null, now)
                }
                database.saveStudyPages(notebook, listOf(0 to sample.quotePage(SAMPLE_BOOK_ID)), now)
                notebook
            }
        }
    }

    /** What the library's page says of the sample book while it is the only one. */
    internal suspend fun sampleShelf(): SampleShelf = withContext(Dispatchers.IO) {
        mutex.withLock {
            sampleShelf(database.readerAttachments(SAMPLE_BOOK_ID, "annotation").values, database.allStudyPages().map { it.first to it.third })
        }
    }

    /**
     * After [previous], a folder an earlier build saved by its path, has been chosen again in
     * the picker, moves each of its books' records to the same book found there and removes
     * [previous] once all of them are found. Returns the pairs of old and new ids that were merged, and how many books
     * [previous] had.
     */
    suspend fun mergeLegacyFolder(previous: Source, documentFor: (String) -> String?): Pair<Map<String, String>, Int> =
        withContext(Dispatchers.IO) {
            scanMutex.withLock {
                change {
                    val known = database.knownBooks().keys
                    val prefix = previous.uri.trimEnd('/') + "/"
                    val legacy = known.filter { it.startsWith(prefix) }
                    val merged = legacy.mapNotNull { old -> documentFor(old)?.takeIf { it in known }?.let { old to it } }.toMap()
                    merged.forEach { (old, new) -> database.mergeBook(old, new) }
                    // Books not found yet keep the old folder, so it can be chosen again for them.
                    if (merged.size == legacy.size) database.removeSource(previous.uri)
                    merged to legacy.size
                }
            }
        }

    suspend fun removeFolder(source: Source) = withContext(Dispatchers.IO) {
        scanMutex.withLock {
            change { database.removeSource(source.uri) }
            if (source.uri != OPENED_BOOKS) release(Uri.parse(source.uri))
        }
    }

    suspend fun saveShelf(id: Long?, name: String) = change {
        database.saveShelf(id, name.trim().also { require(it.isNotEmpty() && it.length <= 80) })
    }

    suspend fun deleteShelf(id: Long) = change { database.deleteShelf(id) }

    suspend fun favorite(book: Book) = change {
        database.updateBook(book.id, ContentValues().apply { put("favorite", if (book.favorite) 0 else 1) })
    }

    suspend fun move(books: Set<String>, shelf: Long?) = change {
        database.updateBooks(books, ContentValues().apply { put("shelf_id", shelf) })
    }

    suspend fun progress(book: Book, percent: Int?) = change {
        database.updateBook(book.id, ContentValues().apply { put("progress", percent?.coerceIn(0, 100)) })
    }

    suspend fun readingPosition(book: Book): String? = withContext(Dispatchers.IO) {
        mutex.withLock { database.readingPosition(book.id) }
    }

    internal suspend fun lastReadAt(book: Book): Long? = withContext(Dispatchers.IO) {
        mutex.withLock { database.lastReadAt(book.id) }
    }

    internal suspend fun readingCoverage(book: Book): BitSet = withContext(Dispatchers.IO) {
        mutex.withLock { database.readingCoverage(book) }
    }

    internal suspend fun copyToLocalTemp(uri: Uri): java.io.File = withContext(Dispatchers.IO) {
        metadata.copyToLocalTemp(uri)
    }

    internal suspend fun addReadingCoverage(book: Book, changes: BitSet) = withContext(Dispatchers.IO) {
        mutex.withLock { database.addReadingCoverage(book, changes) }
    }

    suspend fun saveReadingPosition(book: Book, location: String, progress: Int) = withContext(Dispatchers.IO) {
        mutex.withLock { database.saveReadingPosition(book.id, location, progress.coerceIn(0, 100)) }
    }

    suspend fun resetReadingPosition(book: Book) = change { database.resetReadingPosition(book.id) }

    suspend fun readerAttachments(book: Book, kind: String): Map<String, String> = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (kind == "bookmark") migrateBookmarks()
            database.readerAttachments(book.id, kind)
        }
    }

    internal suspend fun <T> findNoteAttachments(
        limit: Int,
        match: (book: String, kind: String, slot: String, payload: String) -> T?,
    ): List<T> = withContext(Dispatchers.IO) {
        mutex.withLock {
            database.findNoteAttachments(limit) { book, kind, slot, payload ->
                coroutineContext.ensureActive()
                match(book, kind, slot, payload)
            }
        }
    }

    internal suspend fun readerNotes(bookId: String): ReaderNotes = withContext(Dispatchers.IO) {
        mutex.withLock {
            ReaderNotes(
                database.readerAttachments(bookId, "annotation"),
                database.readerAttachments(bookId, "ink"),
                database.readerAttachments(bookId, "notebook")["text"].orEmpty(),
            )
        }
    }

    suspend fun saveReaderAttachment(book: Book, kind: String, slot: String, payload: String?) = withContext(Dispatchers.IO) {
        mutex.withLock { database.saveReaderAttachment(book.id, kind, slot, payload) }
    }

    suspend fun hide(books: Set<String>) = change {
        database.updateBooks(books, ContentValues().apply { put("hidden", 1) })
    }

    /** Shows [books] again, with all that was kept of them. */
    suspend fun unhide(books: Set<String>) = change {
        database.updateBooks(books, ContentValues().apply { put("hidden", 0) })
    }

    suspend fun restoreHidden() = change { database.restoreHidden() }

    suspend fun markOpened(id: String) = change { database.markOpened(id, System.currentTimeMillis()) }

    suspend fun clearHistory(id: String?) = change { database.clearHistory(id) }

    @Synchronized
    internal fun recordReadingSession(book: String, started: Long, duration: Long) {
        val previous = lastReadingSession
        lastReadingSession = readingSessionScope.launch {
            previous?.join()
            try {
                mutex.withLock { database.recordReadingSession(book, started, duration) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.w("Fumiha", "Could not save reading duration", error)
            }
        }
    }

    internal suspend fun readingMillis(book: String): Long {
        synchronized(this) { lastReadingSession }?.join()
        return withContext(Dispatchers.IO) { mutex.withLock { database.readingMillis(book) } }
    }

    internal suspend fun readingSessions(dayBoundaries: List<Long>, today: Long): ReadingSessionTotals {
        synchronized(this) { lastReadingSession }?.join()
        return withContext(Dispatchers.IO) { mutex.withLock { database.readingSessions(dayBoundaries, today) } }
    }

    /** What reading [book] took: the days it was read on and the time, on every device. */
    internal suspend fun bookRead(book: Book): BookRead {
        synchronized(this) { lastReadingSession }?.join()
        return withContext(Dispatchers.IO) { mutex.withLock { database.bookRead(book) } }
    }

    internal suspend fun readingDays(dayBoundaries: List<Long>): List<Long> {
        synchronized(this) { lastReadingSession }?.join()
        return withContext(Dispatchers.IO) { mutex.withLock { database.readingDays(dayBoundaries) } }
    }

    suspend fun cover(book: Book) = covers.get(book)

    internal suspend fun ensureDefaultStudyNotebook(title: String): StudyNotebook = withContext(Dispatchers.IO) {
        mutex.withLock { database.ensureDefaultStudyNotebook(title, System.currentTimeMillis()) }
    }

    internal suspend fun studyNotebooks(): List<StudyNotebook> = withContext(Dispatchers.IO) {
        mutex.withLock { database.studyNotebooks() }
    }

    internal suspend fun studyPages(notebookId: String): List<Pair<Int, String>> = withContext(Dispatchers.IO) {
        mutex.withLock { database.studyPages(notebookId) }
    }

    internal suspend fun customTemplatesOnPages(): Set<String> = withContext(Dispatchers.IO) {
        mutex.withLock { database.customTemplatesOnPages() }
    }

    internal suspend fun allStudyPages(): List<Triple<String, Int, String>> = withContext(Dispatchers.IO) {
        mutex.withLock { database.allStudyPages() }
    }

    internal suspend fun saveStudyPages(notebookId: String, pages: List<Pair<Int, String>>) = withContext(Dispatchers.IO) {
        mutex.withLock { database.saveStudyPages(notebookId, pages, System.currentTimeMillis()) }
    }

    internal suspend fun studyEntries(notebookId: String): List<StudyNoteEntry> = withContext(Dispatchers.IO) {
        mutex.withLock { database.studyEntries(notebookId) }
    }

    internal suspend fun createStudyNotebook(
        id: String,
        title: String,
        template: NotePaperTemplate,
        bookId: String? = null,
        cover: String = "",
    ): StudyNotebook = withContext(Dispatchers.IO) {
        mutex.withLock { database.createStudyNotebook(id, title.trim(), template, bookId, System.currentTimeMillis(), cover) }
    }

    internal suspend fun setStudyNotebookCover(notebookId: String, cover: String) =
        withContext(Dispatchers.IO) { mutex.withLock { database.setStudyNotebookCover(notebookId, cover) } }

    /** Deleted notebooks stay for [NOTEBOOK_BIN_DAYS] days and can be brought back until then. */
    internal suspend fun binStudyNotebook(notebookId: String, binned: Boolean) = withContext(Dispatchers.IO) {
        mutex.withLock { database.binStudyNotebook(notebookId, if (binned) System.currentTimeMillis() else null) }
    }

    /** Takes back a deletion made a moment ago; see [io.github.zaryob.fumiha.state.notebookBackTime] for [updatedAt]. */
    internal suspend fun putStudyNotebookBack(notebookId: String, updatedAt: Long) = withContext(Dispatchers.IO) {
        mutex.withLock { database.putStudyNotebookBack(notebookId, updatedAt) }
    }

    internal suspend fun binnedStudyNotebooks(): List<StudyNotebook> = withContext(Dispatchers.IO) {
        mutex.withLock {
            database.emptyNotebookBin(System.currentTimeMillis() - NOTEBOOK_BIN_DAYS * 86_400_000L)
            database.binnedStudyNotebooks()
        }
    }

    internal suspend fun updateStudyNotebookTemplate(notebookId: String, template: NotePaperTemplate) =
        withContext(Dispatchers.IO) {
            mutex.withLock { database.updateStudyNotebookTemplate(notebookId, template, System.currentTimeMillis()) }
        }

    internal suspend fun renameStudyNotebook(notebookId: String, title: String) =
        withContext(Dispatchers.IO) {
            mutex.withLock { database.renameStudyNotebook(notebookId, title.trim(), System.currentTimeMillis()) }
        }

    internal suspend fun deleteStudyNotebook(notebookId: String) =
        withContext(Dispatchers.IO) {
            mutex.withLock { database.deleteStudyNotebook(notebookId) }
        }

    internal suspend fun addStudyEntry(entry: StudyNoteEntry, submittedDraft: String? = null) = withContext(Dispatchers.IO) {
        mutex.withLock { database.addStudyEntry(entry, submittedDraft) }
    }

    internal suspend fun updateStudyEntry(entryId: String, body: String) = withContext(Dispatchers.IO) {
        mutex.withLock { database.updateStudyEntry(entryId, body.trim(), System.currentTimeMillis()) }
    }

    internal suspend fun reorderStudyEntry(notebookId: String, entryId: String, delta: Int) =
        withContext(Dispatchers.IO) {
            mutex.withLock { database.reorderStudyEntry(notebookId, entryId, delta) }
        }

    internal suspend fun deleteStudyEntry(entryId: String) = withContext(Dispatchers.IO) {
        mutex.withLock { database.deleteStudyEntry(entryId) }
    }

    internal suspend fun relinkStudyBook(
        oldBookId: String?,
        newBookId: String,
        newBookTitle: String,
        oldBookTitle: String = "",
        entryId: String? = null,
    ) = withContext(Dispatchers.IO) {
        mutex.withLock { database.relinkStudyBook(oldBookId, newBookId, newBookTitle, oldBookTitle, entryId) }
    }

    private suspend fun scan(source: Source) {
        val known = mutex.withLock { database.knownBooks() }
        val result = documents.scan(source, known)
        change { database.replaceSource(source, result, System.currentTimeMillis()) }
    }

    private suspend fun <T> change(action: () -> T): T = withContext(Dispatchers.IO) {
        mutex.withLock {
            val result = action()
            snapshot.value = database.snapshot()
            result
        }
    }

    private fun release(uri: Uri) {
        if (uri.scheme == "file") return
        try {
            resolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: SecurityException) {
            // Android or the provider already revoked the grant.
        }
    }

    private inline fun <reified T : Enum<T>> enumValue(name: String?, default: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: default

    companion object {
        @Volatile private var instance: LibraryRepository? = null

        fun get(context: Context): LibraryRepository = instance ?: synchronized(this) {
            instance ?: LibraryRepository(context.applicationContext).also { instance = it }
        }
    }
}

/** The book already here that is the file offered: the same name, kind and length to the byte. */
internal fun List<Book>.sameFile(name: String, format: BookFormat, size: Long): Book? =
    if (size <= 0L) null else firstOrNull { it.size == size && it.format == format && it.filename.equals(name, ignoreCase = true) }
