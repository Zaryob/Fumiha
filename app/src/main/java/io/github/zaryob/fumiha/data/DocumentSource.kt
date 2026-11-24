package io.github.zaryob.fumiha.data

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import java.io.IOException
import kotlin.coroutines.coroutineContext

internal data class FoundBook(val book: Book, val location: BookLocation)
internal data class ScannedSource(val folders: List<Folder>, val books: List<FoundBook>)

internal class DocumentSource(
    private val resolver: ContentResolver,
    private val metadata: DocumentMetadata,
) {
    fun describe(tree: Uri): Source {
        val root = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val name = resolver.query(root, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: throw IOException("The selected folder is unavailable")
        return Source(tree.toString(), name)
    }

    suspend fun scan(source: Source, known: Map<String, Book>): ScannedSource {
        val tree = Uri.parse(source.uri)
        val root = Folder(source.uri, DocumentsContract.getTreeDocumentId(tree), null, source.name)
        val folders = mutableListOf(root)
        val books = mutableListOf<FoundBook>()
        val queued = ArrayDeque(listOf(root))
        val visited = mutableSetOf(root.id)
        while (queued.isNotEmpty()) {
            coroutineContext.ensureActive()
            val folder = queued.removeFirst()
            for (document in children(tree, folder.id)) {
                coroutineContext.ensureActive()
                if (document.mime == Document.MIME_TYPE_DIR) {
                    if (visited.add(document.id)) {
                        val child = Folder(source.uri, document.id, folder.id, document.name)
                        queued.addLast(child)
                        folders.add(child)
                    }
                    continue
                }
                if (document.flags and Document.FLAG_VIRTUAL_DOCUMENT != 0) continue
                val format = BookFormat.detect(document.name, document.mime) ?: continue
                val uri = DocumentsContract.buildDocumentUriUsingTree(tree, document.id)
                val id = DocumentsContract.buildDocumentUri(tree.authority!!, document.id).toString()
                val previous = known[id]?.takeIf {
                    document.modified > 0 && it.modified == document.modified && it.size == document.size &&
                        it.filename == document.name && it.format == format
                }
                val book = previous ?: readBook(id, uri, document, format)
                books.add(FoundBook(book, BookLocation(source.uri, folder.id, uri.toString())))
            }
        }
        return ScannedSource(folders, books)
    }

    suspend fun readFile(id: String, uri: Uri, name: String, format: BookFormat): Book {
        val size = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
                if (it.moveToFirst()) it.getLong(0) else 0L
            } ?: 0L
        }.getOrDefault(0L)
        return readBook(id, uri, Entry(id, name, format.mime, size, 0, 0), format)
    }

    private suspend fun readBook(id: String, uri: Uri, doc: Entry, format: BookFormat): Book {
        val info = try {
            metadata.read(uri, format)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Metadata()
        }
        return Book(
            id, doc.name, format, info.title.ifBlank { doc.name.substringBeforeLast('.').ifBlank { doc.name } },
            info.author, info.pages, doc.size, doc.modified,
        )
    }

    private fun children(tree: Uri, parent: String): List<Entry> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
        val cursor = resolver.query(children, columns, null, null, null)
            ?: throw IOException("Unable to list folder")
        return cursor.use {
            buildList {
                while (it.moveToNext()) add(it.document())
                if (it.extras.getBoolean(DocumentsContract.EXTRA_LOADING) ||
                    it.extras.getString(DocumentsContract.EXTRA_ERROR) != null
                ) throw IOException("The document provider returned an incomplete listing")
            }
        }
    }

    private fun Cursor.document(): Entry = Entry(
        getString(0) ?: throw IOException("Document provider omitted its ID"),
        getString(1).orEmpty().ifBlank { "Untitled" },
        getString(2).orEmpty(), getLong(3), getLong(4), getInt(5),
    )

    private data class Entry(
        val id: String, val name: String, val mime: String, val size: Long, val modified: Long, val flags: Int,
    )

    private companion object {
        val columns = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED, Document.COLUMN_FLAGS,
        )
    }
}
