package io.github.zaryob.fumiha.data

import io.github.zaryob.fumiha.engine.BookFormat

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import kotlin.coroutines.coroutineContext

internal data class FoundBook(val book: Book, val location: BookLocation)
internal data class ScannedSource(val folders: List<Folder>, val books: List<FoundBook>)

internal class DocumentSource(
    private val resolver: ContentResolver,
    private val metadata: DocumentMetadata,
    /** What a folder is called when its provider gives it no name. */
    private val untitledFolder: String,
) {
    fun describe(tree: Uri): Source {
        if (tree.scheme == "file") {
            val dir = File(tree.path ?: throw IOException("Folder path missing"))
            if (!dir.isDirectory || !dir.canRead()) throw IOException("Folder unavailable")
            return Source(tree.toString(), dir.name.ifBlank { dir.path })
        }
        val docId = DocumentsContract.getTreeDocumentId(tree)
        val root = DocumentsContract.buildDocumentUriUsingTree(tree, docId)
        val name = resolver.query(root, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }?.takeIf(String::isNotBlank)
            ?: docId.substringAfterLast(':').substringAfterLast('/').takeIf(String::isNotBlank)
            ?: untitledFolder
        return Source(tree.toString(), name)
    }

    suspend fun scan(source: Source, known: Map<String, Book>): ScannedSource {
        val tree = Uri.parse(source.uri)
        if (tree.scheme == "file") return scanFiles(source, known)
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
                val format = BookFormat.detect(document.name, document.mime)
                    ?: BookFormat.detect(document.id, document.mime)
                    ?: continue
                val uri = DocumentsContract.buildDocumentUriUsingTree(tree, document.id)
                val id = DocumentsContract.buildDocumentUri(tree.authority!!, document.id).toString()
                val previous = known[id]?.takeIf {
                    document.modified > 0 && it.modified == document.modified && it.size == document.size &&
                        it.filename == document.name && it.format == format && !titleNeedsRepair(it.title)
                }
                val book = previous ?: readBook(id, uri, document, format)
                books.add(FoundBook(book, BookLocation(source.uri, folder.id, uri.toString())))
            }
        }
        return ScannedSource(folders, books)
    }

    /**
     * Walks a folder the app reads directly, after the reader picked it in the built-in folder
     * browser. Hidden folders are skipped, as the device's own library does.
     */
    private suspend fun scanFiles(source: Source, known: Map<String, Book>): ScannedSource {
        val rootDir = File(Uri.parse(source.uri).path ?: throw IOException("Folder path missing"))
        if (!rootDir.isDirectory || !rootDir.canRead()) throw IOException("Folder unavailable")
        val root = Folder(source.uri, rootDir.absolutePath, null, source.name)
        val folders = mutableListOf(root)
        val books = mutableListOf<FoundBook>()
        val queued = ArrayDeque(listOf(rootDir to root))
        val visited = mutableSetOf(rootDir.canonicalPath)
        while (queued.isNotEmpty()) {
            coroutineContext.ensureActive()
            val (dir, folder) = queued.removeFirst()
            val children = dir.listFiles()?.sortedBy { it.name.lowercase() } ?: continue
            for (file in children) {
                coroutineContext.ensureActive()
                if (file.name.startsWith('.')) continue
                if (file.isDirectory) {
                    if (visited.add(runCatching { file.canonicalPath }.getOrDefault(file.absolutePath))) {
                        val child = Folder(source.uri, file.absolutePath, folder.id, file.name)
                        queued.addLast(file to child)
                        folders.add(child)
                    }
                    continue
                }
                val format = BookFormat.detect(file.name, "") ?: continue
                val uri = Uri.fromFile(file)
                val id = uri.toString()
                val modified = file.lastModified()
                val size = file.length()
                val previous = known[id]?.takeIf {
                    modified > 0 && it.modified == modified && it.size == size && it.filename == file.name && it.format == format &&
                        !titleNeedsRepair(it.title)
                }
                val book = previous ?: readBook(id, uri, Entry(id, file.name, format.mime, size, modified, 0), format)
                books.add(FoundBook(book, BookLocation(source.uri, folder.id, id)))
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
            id = id,
            filename = doc.name,
            format = format,
            title = resolveBookTitle(info.title, doc.name),
            author = info.author,
            pages = info.pages,
            size = doc.size,
            modified = doc.modified,
            series = info.series,
            seriesIndex = info.seriesIndex,
            tags = info.tags,
        )
    }

    private suspend fun children(tree: Uri, parent: String): List<Entry> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
        repeat(6) { attempt ->
            coroutineContext.ensureActive()
            val cursor = resolver.query(children, columns, null, null, null)
                ?: throw IOException("Unable to list folder")
            val (entries, loading, error) = cursor.use {
                val rows = buildList {
                    while (it.moveToNext()) add(it.document())
                }
                Triple(
                    rows,
                    it.extras?.getBoolean(DocumentsContract.EXTRA_LOADING) == true,
                    it.extras?.getString(DocumentsContract.EXTRA_ERROR),
                )
            }
            if (error != null && entries.isEmpty()) throw IOException(error)
            if (!loading || entries.isNotEmpty() || attempt == 5) return entries
            kotlinx.coroutines.delay(150)
        }
        return emptyList()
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
