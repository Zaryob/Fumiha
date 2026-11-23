package io.github.zaryob.fumiha

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.data.BookFormat
import io.github.zaryob.fumiha.data.LibraryRepository
import io.github.zaryob.fumiha.data.LibrarySnapshot
import io.github.zaryob.fumiha.data.digest
import io.github.zaryob.fumiha.prototype.data.CatalogFolder
import io.github.zaryob.fumiha.prototype.data.CatalogView
import io.github.zaryob.fumiha.prototype.data.DemoBook
import io.github.zaryob.fumiha.prototype.data.DemoShelf
import io.github.zaryob.fumiha.prototype.data.initialCatalogState
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.shared.publication.Locator

internal class ReadingModel(application: Application) : AndroidViewModel(application) {
    private val repository = LibraryRepository.get(application)
    private val preferences = application.getSharedPreferences("reading", Application.MODE_PRIVATE)
    private val uiIds = mutableMapOf<String, Int>()
    private var books = emptyMap<Int, Book>()
    private var lastSnapshot: LibrarySnapshot? = null
    private var readingBook: Book? = null
    private var opening: Job? = null
    private var lastWrite: Job? = null
    private var savedLocation: String? = null
    private var frame: PdfFrame? = null
    private val bookmarks = mutableMapOf<Int, String>()
    private var folderWork: Job? = null

    var state by mutableStateOf(restoreSettings())
        private set
    var document by mutableStateOf<ReadingDocument?>(null)
        private set
    var epubNavigator: EpubNavigatorFragment? = null
    val coverChanges = repository.coverUpdates

    init {
        viewModelScope.launch { repository.library.collect(::updateCatalog) }
        scan {
            repository.load()
            if (state.b("opt.autoScan")) refreshFolders()
        }
    }

    fun book(id: Int): Book? = books[id]
    suspend fun cover(id: Int): Bitmap? = books[id]?.let { repository.cover(it) }
    fun openedExternally(book: Book) = write { repository.markOpened(book.id) }

    fun report(message: String?) {
        state = state.update("msg" to message)
    }

    fun addFolder(uri: android.net.Uri) = scan { repository.addFolder(uri) }

    fun scopeLocation(book: Book): Pair<String?, String?> {
        val folderId = state.s("lib.dir")
        val location = book.locations.firstOrNull { folderKey(it.source, it.folder) == folderId }
        return location?.let { it.source to it.folder } ?: (null to null)
    }

    fun dispatch(action: String) {
        val command = action.substringBefore(':')
        val payload = action.substringAfter(':', "")
        when (command) {
            "catalog" -> catalogAction(payload)
            "open", "book" -> {
                val id = payload.toIntOrNull() ?: return
                if (command == "book" && state.b("lib.select")) reduce(action)
                else book(id)?.let { open(it, id) }
            }
            "finish" -> payload.toIntOrNull()?.let(::book)?.let { book ->
                write { if (book.progress == 100) repository.resetReadingPosition(book) else repository.progress(book, 100) }
            }
            "zone" -> {
                if (state.b("r.menu") || !state.b("r.touch")) reduce(action)
                else when (val zone = state.strings("zones").getOrNull(payload.toIntOrNull() ?: -1)) {
                    "next" -> dispatch("turn:1")
                    "prev" -> dispatch("turn:-1")
                    "nextch" -> dispatch("ch:1")
                    "prevch" -> dispatch("ch:-1")
                    "backpos", "bm" -> dispatch(zone)
                    "fplus", "fminus" -> if (document is EpubDocument) {
                        reduce("step:r.f.size:${if (zone == "fplus") 1 else -1}:12:36")
                    }
                    "menu", "goto", "toc" -> reduce("zact:$zone")
                }
            }
            "turn", "jump", "ch", "backpos", "bookmarkGo" -> navigate(action)
            "bm" -> toggleBookmark()
            "reader" -> movePdf(payload)
            "stub" -> Unit
            else -> {
                if (command == "set" && payload.startsWith("r.page:")) navigate(action)
                else reduce(action)
            }
        }
    }

    fun onPdfPageRendered(document: PdfDocument, viewport: PdfViewport, rendered: PdfFrame) {
        if (this.document !== document || viewport.page != state.i("r.page")) return
        frame = rendered
        val total = document.timeline.pages
        val progress = (viewport.page * 100.0 / total).roundToInt().coerceIn(1, if (viewport.page == total) 100 else 99)
        savePosition(viewport.page.toString(), progress)
    }

    fun onEpubPosition(document: EpubDocument, locator: Locator) {
        if (this.document !== document) return
        document.current = locator
        val page = locator.locations.position ?: state.i("r.page")
        val progress = ((locator.locations.totalProgression ?: 0.0) * 100).roundToInt().coerceIn(0, 100)
        state = state.update(
            "r.page" to page.coerceIn(1, document.timeline.pages),
            "r.progress" to progress,
            "r.canReturn" to (document.previous != null),
        )
        savePosition(locator.toJSON().toString(), progress.coerceAtLeast(1))
    }

    fun documentError(document: ReadingDocument) {
        if (this.document === document) {
            closeDocument()
            state = state.update("r.err" to true)
        }
    }

    private fun open(book: Book, id: Int) {
        if (readingBook?.id == book.id && document != null) {
            state = state.reduce("open:$id")
            return
        }
        closeDocument()
        readingBook = book
        state = state.reduce("open:$id").update(
            "r.filename" to book.filename, "r.loading" to true, "r.page" to 1,
            "r.prev" to 1, "r.canReturn" to false, "r.progress" to (book.progress ?: 0),
            "r.epub" to (book.format == BookFormat.EPUB), "r.pdf.panX" to 0, "r.pdf.panY" to 0,
        )
        if (book.format == BookFormat.EPUB) loadTypography(book)
        loadBookmarks(book)
        opening = viewModelScope.launch {
            var created: ReadingDocument? = null
            try {
                val (source, folder) = scopeLocation(book)
                val uri = bookUri(getApplication<Application>(), book, source, folder)
                    ?: throw SecurityException("Folder access unavailable")
                lastWrite?.join()
                val location = repository.readingPosition(book)
                withContext(Dispatchers.IO) {
                    created = when (book.format) {
                        BookFormat.PDF -> PdfDocument.open(getApplication(), uri)
                        BookFormat.EPUB -> EpubDocument.open(getApplication(), uri)
                    }
                }
                val opened = checkNotNull(created)
                val page = when (opened) {
                    is PdfDocument -> location?.toIntOrNull() ?: 1
                    is EpubDocument -> opened.restore(location).also { opened.current = it }?.locations?.position ?: 1
                }
                savedLocation = location
                document = opened
                created = null
                state = state.withDocument(opened.timeline).update(
                    "r.page" to page.coerceIn(1, opened.timeline.pages),
                    "r.loading" to false,
                )
                write { repository.markOpened(book.id) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.w("Fumiha", "Could not open document", error)
                state = state.update(
                    "r.loading" to false, "r.err" to true,
                    "msg" to getApplication<Application>().getString(
                        if (error is SecurityException) R.string.catalog_access_error else R.string.document_open_error,
                    ),
                )
            } finally {
                withContext(NonCancellable + Dispatchers.IO) { created?.close() }
            }
        }
    }

    private fun navigate(action: String) {
        val command = action.substringBefore(':')
        val delta = action.substringAfterLast(':').toIntOrNull() ?: 0
        val epub = document as? EpubDocument
        if (epub != null) {
            val navigator = epubNavigator ?: return
            when (command) {
                "turn" -> if (delta > 0) navigator.goForward(false) else navigator.goBackward(false)
                "backpos" -> epub.previous?.let { target ->
                    if (navigator.go(target, false)) epub.previous = epub.current
                }
                else -> {
                    val previous = epub.current
                    val page = if (command == "bookmarkGo") delta else state.reduce(action).i("r.page")
                    if (page == state.i("r.page") && command != "bookmarkGo") return
                    val target = if (command == "bookmarkGo") epub.restore(bookmarks[page])
                    else epub.locator(page, chapter = command == "ch" || command == "jump")
                    if (target != null && navigator.go(target, false)) {
                        epub.previous = previous
                        state = state.update("r.canReturn" to (previous != null))
                    }
                }
            }
        } else if (document is PdfDocument) {
            val page = state.i("r.page")
            val next = state.reduce(if (command == "bookmarkGo") "jump:$delta" else action)
            if (next.i("r.page") == page) return
            val canReturn = state.b("r.canReturn") || command != "turn"
            state = next.update(
                "r.canReturn" to canReturn,
                "r.prev" to if (command == "turn") state.i("r.prev") else page,
                "r.pdf.panX" to 0, "r.pdf.panY" to 0,
            )
        }
    }

    private fun movePdf(payload: String) {
        val rendered = frame ?: return
        val delta = payload.removePrefix("pan:").split(':')
        val x = delta.getOrNull(0)?.toFloatOrNull() ?: return
        val y = delta.getOrNull(1)?.toFloatOrNull() ?: return
        state = state.update(
            "r.pdf.panX" to (state.i("r.pdf.panX") - x.roundToInt()).coerceIn(0, rendered.maxPanX),
            "r.pdf.panY" to (state.i("r.pdf.panY") - y.roundToInt()).coerceIn(0, rendered.maxPanY),
        )
    }

    private fun reduce(action: String) {
        val before = state
        state = state.reduce(action)
        if (before.s("screen") != state.s("screen") && state.s("screen") == "library" && readingBook != null) {
            closeDocument()
            write { repository.load() }
        }
        val visualKeys = listOf("r.f.size", "r.f.family", "r.f.line", "r.f.margin", "r.a.align")
        val typographyChanges = visualKeys.filter { before.value(it) != state.value(it) }
        if (typographyChanges.isNotEmpty()) saveTypography(typographyChanges)
        if (before.b("opt.autoScan") != state.b("opt.autoScan")) {
            repository.savePreferences(repository.preferences().copy(autoScanFolders = state.b("opt.autoScan")))
        }
        val stored = listOf("hand", "zp", "zones", "opt.volKeys", "r.status", "lib.view", "lib.sort", "lib.asc")
        val changed = stored.filter { before.value(it) != state.value(it) }
        if (changed.isNotEmpty()) preferences.edit().apply {
            for (key in changed) when (val value = state.value(key)) {
                is String -> putString(key, value)
                is Boolean -> putBoolean(key, value)
                is List<*> -> putString(key, JSONArray(value).toString())
            }
        }.apply()
    }

    private fun typographyDefaults(book: Book? = null): Map<String, String> =
        mapOf("r.f.size" to "19", "r.f.family" to "serif", "r.f.line" to "1.55", "r.f.margin" to "56", "r.a.align" to "justify")
            .mapValues { (key, default) ->
                val global = preferences.getString(key, default) ?: default
                book?.let { preferences.getString("${it.id.digest()}:$key", global) } ?: global
            }

    private fun loadTypography(book: Book) {
        val settings = typographyDefaults(book)
        state = state.update(*settings.map { (key, value) ->
            key to (value.toDoubleOrNull() ?: value)
        }.toTypedArray())
    }

    private fun saveTypography(keys: List<String>) {
        val book = readingBook
        val prefix = if (state.s("r.scope") == "book" && book != null) "${book.id.digest()}:" else ""
        preferences.edit().apply {
            for (key in keys) putString(prefix + key, state.value(key).toString())
        }.apply()
    }

    private fun restoreSettings(): io.github.zaryob.fumiha.prototype.data.UiState {
        val defaults = initialCatalogState()
        val hand = preferences.getString("hand", "right")
        val preset = preferences.getString("zp", "classic")
        val zones = preferences.getString("zones", null)?.let { raw ->
            runCatching { JSONArray(raw).let { array -> List(array.length()) { array.getString(it) } } }.getOrNull()
        }
        return defaults.update(
            "hand" to hand, "zp" to preset, "zones" to (zones ?: defaults.strings("zones")),
            "opt.autoScan" to repository.preferences().autoScanFolders,
            "opt.volKeys" to preferences.getBoolean("opt.volKeys", false),
            "r.status" to preferences.getBoolean("r.status", true),
            "lib.view" to preferences.getString("lib.view", "cover"),
            "lib.sort" to preferences.getString("lib.sort", "recent"),
            "lib.asc" to preferences.getBoolean("lib.asc", false),
        )
    }

    private fun catalogAction(action: String) {
        val chosen = if (state.b("lib.select")) state.ints("lib.sel") else listOf(state.i("lib.book"))
        val selected = chosen.mapNotNull(::book).mapTo(mutableSetOf(), Book::id)
        when (action.substringBefore(':')) {
            "refresh" -> scan { refreshFolders() }
            "restore" -> write { repository.restoreHidden() }
            "hide" -> write { repository.hide(selected); closeSheet() }
            "move" -> write { repository.move(selected, action.substringAfter(':').toLongOrNull()); closeSheet() }
            "newShelf" -> write { repository.saveShelf(null, action.substringAfter(':')); closeSheet() }
            "favorite" -> action.substringAfter(':').toIntOrNull()?.let(::book)?.let { write { repository.favorite(it) } }
        }
    }

    private fun closeSheet() {
        if (state.b("lib.select")) state = state.reduce("select")
        state = state.update("sheet" to null)
    }

    private fun loadBookmarks(book: Book) {
        bookmarks.clear()
        val json = preferences.getString("bookmarks:${book.id.digest()}", null)
            ?.let { runCatching { JSONObject(it) }.getOrNull() }
        json?.keys()?.forEach { key -> key.toIntOrNull()?.let { bookmarks[it] = json.getString(key) } }
        state = state.update("r.bms" to bookmarks.keys.sorted(), "r.toc" to "toc", "r.tocPage" to 0)
    }

    private fun toggleBookmark() {
        val book = readingBook ?: return
        val page = state.i("r.page")
        val location = if (document is PdfDocument) page.toString() else savedLocation ?: return
        if (bookmarks.remove(page) == null) bookmarks[page] = location
        val json = JSONObject().apply { bookmarks.forEach { (page, value) -> put(page.toString(), value) } }
        preferences.edit().putString("bookmarks:${book.id.digest()}", json.toString()).apply()
        state = state.update("r.bms" to bookmarks.keys.sorted())
    }

    private fun scan(action: suspend () -> Unit) {
        if (folderWork?.isActive == true) return
        folderWork = viewModelScope.launch {
            updateCatalog(repository.library.value, loading = true)
            try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                report(getApplication<Application>().getString(R.string.catalog_access_error))
            } finally {
                updateCatalog(repository.library.value, loading = false)
            }
        }
    }

    private suspend fun refreshFolders() {
        if (repository.refresh().isNotEmpty()) {
            report(getApplication<Application>().getString(R.string.catalog_access_error))
        }
    }

    private fun updateCatalog(snapshot: LibrarySnapshot) = updateCatalog(snapshot, state.catalog?.loading == true)

    private fun updateCatalog(snapshot: LibrarySnapshot, loading: Boolean) {
        val existing = state.catalog
        if (snapshot === lastSnapshot && existing != null) {
            if (existing.loading != loading) state = state.withCatalog(state.books, existing.copy(loading = loading))
            return
        }
        lastSnapshot = snapshot
        val current = System.currentTimeMillis()
        books = snapshot.books.associateBy { uiIds.getOrPut(it.id) { uiIds.size + 1 } }
        val folderCounts = mutableMapOf<String, Int>()
        val views = books.map { (id, book) ->
            val folders = book.locations.mapTo(mutableSetOf()) { folderKey(it.source, it.folder) }
            for (folder in folders) folderCounts[folder] = (folderCounts[folder] ?: 0) + 1
            DemoBook(
                id, book.title, book.author, book.format.label, book.progress ?: 0,
                "", 0, emptyList(), book.size / 1048576.0, "", book.opened?.let {
                    TimeUnit.MILLISECONDS.toDays((current - it).coerceAtLeast(0)).coerceAtMost(998).toInt()
                } ?: 999, 0, book.pages ?: 0, book.format == BookFormat.PDF, book.filename,
                book.favorite, folders, book.opened ?: 0, book.added,
            )
        }
        val shelfBooks = books.entries.groupBy({ it.value.shelfId }, { it.key })
        val catalog = CatalogView(
            folders = snapshot.folders.map {
                val id = folderKey(it.source, it.id)
                CatalogFolder(id, it.name, it.parent?.let { parent -> folderKey(it.source, parent) }, folderCounts[id] ?: 0)
            },
            shelves = snapshot.shelves.map { DemoShelf(it.name, shelfBooks[it.id].orEmpty(), it.id) },
            recent = views.filter { it.openedAt > 0 && it.p in 1..99 }.sortedByDescending { it.openedAt }.take(12),
            loading = loading, hasSources = snapshot.sources.isNotEmpty(),
        )
        state = state.withCatalog(views, catalog)
    }

    private fun savePosition(location: String, progress: Int) {
        val book = readingBook ?: return
        if (location == savedLocation) return
        savedLocation = location
        write { repository.saveReadingPosition(book, location, progress) }
    }

    private fun write(action: suspend () -> Unit) {
        val previous = lastWrite
        lastWrite = viewModelScope.launch {
            previous?.join()
            try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                report(getApplication<Application>().getString(R.string.catalog_write_error))
            }
        }
    }

    private fun closeDocument() {
        opening?.cancel()
        opening = null
        val old = document
        document = null
        epubNavigator = null
        readingBook = null
        savedLocation = null
        frame = null
        state = state.withDocument(null)
        if (old != null) viewModelScope.launch(Dispatchers.IO) { old.close() }
    }

    override fun onCleared() {
        document?.close()
    }
}

private fun folderKey(source: String, folder: String): String = "$source\n$folder"
