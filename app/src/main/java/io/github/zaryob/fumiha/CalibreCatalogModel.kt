package io.github.zaryob.fumiha

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.zaryob.fumiha.data.CalibreAuthentication
import io.github.zaryob.fumiha.data.CalibreCatalog
import io.github.zaryob.fumiha.data.CalibreDownload
import io.github.zaryob.fumiha.data.CalibreEntry
import io.github.zaryob.fumiha.data.CalibreFeed
import io.github.zaryob.fumiha.data.LibraryRepository
import io.github.zaryob.fumiha.data.calibreRoot
import java.net.URI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class CalibreCatalogModel(application: Application) : AndroidViewModel(application) {
    private val repository = LibraryRepository.get(application)
    private val settings = application.getSharedPreferences("calibre", Application.MODE_PRIVATE)
    private var catalog: CalibreCatalog? = null
    private var job: Job? = null
    private var generation = 0
    private val history = ArrayDeque<CalibreFeed>()

    var visible by mutableStateOf(false)
        private set
    var address by mutableStateOf(settings.getString("address", "").orEmpty())
    var username by mutableStateOf("")
    var password by mutableStateOf("")
    var feed by mutableStateOf<CalibreFeed?>(null)
        private set
    var message by mutableStateOf<Int?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var canGoBack by mutableStateOf(false)
        private set

    fun open() {
        visible = true
    }

    fun close() {
        visible = false
        generation++
        job?.cancel()
        job = null
        busy = false
        password = ""
        catalog = null
        feed = null
        history.clear()
        canGoBack = false
        message = null
    }

    fun connect() {
        if (busy) return
        val root = runCatching { calibreRoot(address) }.getOrNull()
        if (root == null) {
            message = R.string.calibre_invalid_address
            return
        }
        history.clear()
        canGoBack = false
        catalog = CalibreCatalog(root, username.trim(), password)
        load(root) {
            settings.edit { putString("address", address.trim()) }
        }
    }

    fun load(url: URI, connected: (() -> Unit)? = null) {
        val client = catalog ?: return
        runTask {
            val result = withContext(Dispatchers.IO) { client.feed(url) }
            feed?.let(history::addLast)
            feed = result
            canGoBack = history.isNotEmpty()
            connected?.invoke()
        }
    }

    fun back() {
        if (busy) return
        message = null
        if (history.isNotEmpty()) {
            feed = history.removeLast()
            canGoBack = history.isNotEmpty()
        } else {
            feed = null
        }
    }

    fun search(query: String) {
        val current = feed ?: return
        val text = query.trim()
        if (text.isNotEmpty()) catalog?.search(current, text)?.let { load(it) }
    }

    fun download(entry: CalibreEntry, item: CalibreDownload) {
        val client = catalog ?: return
        runTask {
            repository.importCalibreBook(entry, item) { output -> client.download(item, output) }
            message = R.string.calibre_added
        }
    }

    private fun runTask(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        val request = ++generation
        job = viewModelScope.launch {
            try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (_: CalibreAuthentication) {
                message = R.string.calibre_auth_error
            } catch (_: Exception) {
                message = R.string.calibre_connection_error
            } finally {
                if (generation == request) busy = false
            }
        }
    }
}
