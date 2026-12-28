package io.github.zaryob.fumiha.data

import io.github.zaryob.fumiha.engine.BookFormat

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive

internal const val OPENED_BOOKS = "fumiha:opened-files"

/** Whether [source] is no folder but books the app holds one by one: files opened or received, and the tour's sample book. */
internal fun holdsSingleBooks(source: String): Boolean = source == OPENED_BOOKS || source == SAMPLE_BOOK_ID

internal class OpenedBooks(private val context: Context) {
    private val resolver = context.contentResolver
    private val authority = "${context.packageName}.opened-books"

    fun id(uri: Uri): String {
        require(uri.scheme == "content")
        return if (DocumentsContract.isDocumentUri(context, uri)) {
            DocumentsContract.buildDocumentUri(uri.authority!!, DocumentsContract.getDocumentId(uri)).toString()
        } else uri.toString()
    }

    fun describe(uri: Uri, mime: String?): Pair<String, BookFormat> {
        val name = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull()?.takeIf(String::isNotBlank)
        val format = BookFormat.detect(name.orEmpty(), resolver.getType(uri).orEmpty())
            ?: BookFormat.detect("", mime.orEmpty()) ?: throw IOException("Unsupported document format")
        return (name ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf {
            BookFormat.detect(it, "") == format
        } ?: "Book.${format.label.lowercase()}") to format
    }

    suspend fun keep(uri: Uri, id: String, filename: String, format: BookFormat): Uri {
        if (uri.authority == authority) return uri
        try {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            return uri
        } catch (_: SecurityException) {
            // Some providers grant access only while their receiving activity is open.
        }
        return save(id, filename, format) { output ->
            val input = resolver.openInputStream(uri) ?: throw IOException("Cannot open book")
            input.use {
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    coroutineContext.ensureActive()
                    val bytes = input.read(buffer)
                    if (bytes < 0) break
                    output.write(buffer, 0, bytes)
                }
            }
        }
    }

    suspend fun save(id: String, filename: String, format: BookFormat, write: suspend (OutputStream) -> Unit): Uri {
        val directory = context.filesDir.resolve("opened-books").resolve(id.digest())
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Cannot create a private book directory")
        val book = directory.resolve("book.${format.label.lowercase()}")
        val temporary = File.createTempFile("book-", ".tmp", directory)
        try {
            temporary.outputStream().use { write(it) }
            if (temporary.length() == 0L || !temporary.renameTo(book)) throw IOException("Cannot save book")
            return FileProvider.getUriForFile(context, authority, book, filename)
        } finally {
            temporary.delete()
        }
    }
}
