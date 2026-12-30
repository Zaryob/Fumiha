package io.github.zaryob.fumiha

import android.app.Activity
import android.app.Application
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import io.github.zaryob.fumiha.data.holdsSingleBooks
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.data.BookLocation
import io.github.zaryob.fumiha.data.LibraryPreferences
import io.github.zaryob.fumiha.core.ui.ProvideWindowLayout
import io.github.zaryob.fumiha.data.LibraryRepository
import io.github.zaryob.fumiha.data.Source
import io.github.zaryob.fumiha.ui.BooxTheme
import io.github.zaryob.fumiha.ui.LibraryScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

class MainActivity : ComponentActivity() {
    // Half of a phone in split screen is the size of a flip phone's cover screen; only the window
    // itself can say which one it is. Android has cover screens; iOS does not.
    private val windowSharing = WindowSharing(this)

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        windowSharing.refresh()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        windowSharing.refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        windowSharing.refresh()
        val status = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        val navigation = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = status, navigationBarStyle = navigation)
        setContent {
            val windowFold = rememberWindowFold(this@MainActivity)
            ProvideWindowLayout(
                fold = windowFold.fold,
                posture = windowFold.posture,
                sharesScreen = windowSharing.sharesScreen,
                hasCoverScreen = true,
            ) {
            BooxTheme {
                val model: LibraryViewModel = viewModel()
                LibraryScreen(
                    model,
                    openBook = { book, source, folder, choose ->
                        model.report(openBook(this, book, source, folder, choose) { model.opened(book) })
                    },
                    shareBook = { book, source, folder -> model.report(shareBook(this, book, source, folder)) },
                )
            }
            }
        }
    }
}

class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = LibraryRepository.get(application)
    val library = repository.library
    val coverUpdates = repository.coverUpdates
    private val settings = MutableStateFlow(repository.preferences())
    val preferences = settings.asStateFlow()
    private val running = MutableStateFlow(false)
    val busy = running.asStateFlow()
    private val notice = MutableStateFlow<String?>(null)
    val message = notice.asStateFlow()

    init {
        scan {
            repository.load()
            if (settings.value.autoScanFolders && library.value.sources.isNotEmpty()) {
                refreshFolders(announceSuccess = false)
            }
        }
    }

    fun report(message: String?) { notice.value = message }

    fun settings(change: (LibraryPreferences) -> LibraryPreferences) {
        val next = change(settings.value)
        settings.value = next
        repository.savePreferences(next)
    }

    fun addFolder(uri: Uri) = scan {
        repository.addFolder(uri)
        report("Folder added.")
    }

    fun refresh() = scan { refreshFolders(announceSuccess = true) }

    private suspend fun refreshFolders(announceSuccess: Boolean) {
        val failures = repository.refresh()
        when {
            failures.isNotEmpty() -> report("Could not refresh ${failures.joinToString()}. Check folder access.")
            announceSuccess -> report("Library refreshed.")
        }
    }

    fun removeFolder(source: Source) = scan {
        repository.removeFolder(source)
        report("Folder disconnected.")
    }

    suspend fun saveShelf(id: Long?, name: String) = repository.saveShelf(id, name)
    fun deleteShelf(id: Long) = write { repository.deleteShelf(id) }
    fun favorite(book: Book) = write { repository.favorite(book) }
    fun setOnShelf(books: Set<String>, shelf: Long, on: Boolean) = write { repository.setOnShelf(books, shelf, on) }
    fun progress(book: Book, percent: Int?) = write { repository.progress(book, percent) }
    fun hide(books: Set<String>) = write { repository.hide(books) }
    fun opened(book: Book) = write { repository.markOpened(book.id) }
    fun clearHistory(id: String?) = write { repository.clearHistory(id) }
    fun restoreHidden() = write {
        val count = repository.restoreHidden()
        report(if (count == 0) "There are no hidden books." else "Hidden books restored.")
    }

    suspend fun cover(book: Book) = repository.cover(book)

    private fun scan(action: suspend () -> Unit) {
        if (running.value) return
        running.value = true
        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                report("Could not access the library folder. Check access and try again.")
            } finally {
                running.value = false
            }
        }
    }

    private fun write(action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                report("Could not save the library change.")
            }
        }
    }
}

internal fun openBook(
    activity: Activity,
    book: Book,
    source: String?,
    folder: String?,
    alwaysChoose: Boolean,
    onDirectLaunch: () -> Unit,
): String? {
    val found = bookUri(activity, book, source, folder) ?: return "Folder access expired. Add the folder again."
    // Another app can't read a file path from here; it gets a content link to the same file.
    val uri = if (found.scheme == "file") {
        androidx.core.content.FileProvider.getUriForFile(activity, "${activity.packageName}.opened-books", java.io.File(found.path!!))
    } else found
    val view = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, book.format.mime)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        clipData = ClipData.newRawUri(book.filename, uri)
    }
    val manager = activity.packageManager
    val handlers = manager.queryIntentActivities(view, PackageManager.MATCH_DEFAULT_ONLY)
        .filterNot { it.activityInfo.packageName == activity.packageName }
    if (handlers.isEmpty()) return "Install a reader that supports ${book.format.label} files."
    val default = manager.resolveActivity(view, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo
    val hasDefault = handlers.any { it.activityInfo.packageName == default?.packageName && it.activityInfo.name == default?.name }
    return try {
        if (!alwaysChoose && (handlers.size == 1 || hasDefault)) {
            val target = if (hasDefault) checkNotNull(default) else handlers.single().activityInfo
            view.setClassName(target.packageName, target.name)
            activity.startActivity(view)
            onDirectLaunch()
        } else {
            val callback = Intent(activity, ReaderChosenReceiver::class.java)
                .setData(Uri.parse("fumiha:reader/${UUID.randomUUID()}"))
                .putExtra(ReaderChosenReceiver.BOOK_ID, book.id)
            val result = PendingIntent.getBroadcast(activity, 0, callback, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT)
            val exclude = android.content.ComponentName(activity, ReadingActivity::class.java)
            val chooser = Intent.createChooser(view, "Open with", result.intentSender)
                .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(exclude))
            activity.startActivity(chooser)
        }
        null
    } catch (_: ActivityNotFoundException) {
        "No compatible reader could open the file."
    } catch (_: SecurityException) {
        "The reader could not access this file. Check folder access or try another reader."
    }
}

internal fun shareBook(activity: Activity, book: Book, source: String?, folder: String?): String? {
    val uri = bookUri(activity, book, source, folder) ?: return "Folder access expired. Add the folder again."
    val share = Intent(Intent.ACTION_SEND).apply {
        type = book.format.mime
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(book.filename, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return try {
        activity.startActivity(Intent.createChooser(share, "Share book"))
        null
    } catch (_: ActivityNotFoundException) {
        "No app is available to share this file."
    } catch (_: SecurityException) {
        "Could not share this file. Check folder access and try again."
    }
}

internal fun bookUri(context: Context, book: Book, source: String?, folder: String?): Uri? =
    accessibleBookLocation(context, book, source, folder)?.let { Uri.parse(it.uri) }

/** A book in a folder picked in the built-in browser is readable while the app has storage access. */
private fun readableFile(uri: String): Boolean =
    Uri.parse(uri).path?.let { java.io.File(it).canRead() } == true

internal fun accessibleBookLocation(context: Context, book: Book, source: String?, folder: String?): BookLocation? {
    val grants = context.contentResolver.persistedUriPermissions
        .filter { it.isReadPermission }.mapTo(mutableSetOf()) { it.uri.toString() }
    val preferred = book.location(source, folder)
    return (listOfNotNull(preferred) + book.locations)
        .firstOrNull {
            it.source in grants || it.source.startsWith("file:") && readableFile(it.uri) || holdsSingleBooks(it.source) &&
                (it.uri in grants || Uri.parse(it.uri).authority == "${context.packageName}.opened-books")
        }
}

class ReaderChosenReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(BOOK_ID) ?: return
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                LibraryRepository.get(context).markOpened(id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.w("Fumiha", "Could not record the reader handoff", error)
            } finally {
                result.finish()
            }
        }
    }

    companion object { const val BOOK_ID = "io.github.zaryob.fumiha.BOOK_ID" }
}
