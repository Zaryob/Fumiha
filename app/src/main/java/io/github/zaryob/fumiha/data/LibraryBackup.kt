package io.github.zaryob.fumiha.data

import io.github.zaryob.fumiha.engine.BookFormat

import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import java.io.Reader
import java.io.Writer

internal data class BackupBookKey(
    val filename: String,
    val format: BookFormat,
    val size: Long,
    val title: String,
    val author: String,
) {
    constructor(book: Book) : this(book.filename, book.format, book.size.coerceAtLeast(0), book.title, book.author)
}

internal data class BackupAttachment(val kind: String, val slot: String, val payload: String)

internal data class BackupBook(
    val id: String,
    val key: BackupBookKey,
    val shelf: String?,
    val progress: Int?,
    val location: String?,
    val opened: Long?,
    val attachments: List<BackupAttachment>,
)

internal data class BackupStudyNotebook(
    val id: String,
    val title: String,
    val template: String,
    val bookId: String?,
    val bookKey: BackupBookKey?,
    val updatedAt: Long,
    val cover: String = "",
)

internal data class BackupStudyEntry(
    val id: String,
    val notebookId: String,
    val kind: String,
    val body: String,
    val quote: String,
    val bookId: String?,
    val bookKey: BackupBookKey?,
    val bookTitle: String,
    val page: Int?,
    val location: String?,
    val inkPayload: String?,
    val createdAt: Long,
    val sortOrder: Int,
)

/** One free-form notebook page; the payload is the page's own JSON. */
internal data class BackupStudyPage(val notebookId: String, val page: Int, val payload: String)

internal data class RestoreResult(val matched: Int, val unmatched: Int)

internal data class LibraryBackup(
    val shelves: List<String>,
    val books: List<BackupBook>,
    val studyNotebooks: List<BackupStudyNotebook> = emptyList(),
    val studyEntries: List<BackupStudyEntry> = emptyList(),
    val studyPages: List<BackupStudyPage> = emptyList(),
) {
    fun writeTo(output: Writer): Unit = JsonWriter(output).use { json ->
        json.beginObject().name("version").value(VERSION)
        json.name("shelves").beginArray()
        shelves.forEach { json.value(it) }
        json.endArray().name("books").beginArray()
        for (book in books) {
            json.beginObject()
                .name("id").value(book.id)
                .name("filename").value(book.key.filename)
                .name("format").value(book.key.format.name)
                .name("size").value(book.key.size)
                .name("title").value(book.key.title)
                .name("author").value(book.key.author)
            book.shelf?.let { json.name("shelf").value(it) }
            book.progress?.let { json.name("progress").value(it.toLong()) }
            book.location?.let { json.name("location").value(it) }
            book.opened?.let { json.name("opened").value(it) }
            json.name("attachments").beginArray()
            for (attachment in book.attachments) {
                json.beginArray().value(attachment.kind).value(attachment.slot).value(attachment.payload).endArray()
            }
            json.endArray().endObject()
        }
        json.endArray()
        json.name("studyNotebooks").beginArray()
        for (nb in studyNotebooks) {
            json.beginObject()
                .name("id").value(nb.id)
                .name("title").value(nb.title)
                .name("template").value(nb.template)
                .name("updatedAt").value(nb.updatedAt)
            if (nb.cover.isNotEmpty()) json.name("cover").value(nb.cover)
            nb.bookId?.let { json.name("bookId").value(it) }
            nb.bookKey?.let { key -> json.name("bookKey"); json.writeBookKey(key) }
            json.endObject()
        }
        json.endArray()
        json.name("studyEntries").beginArray()
        for (entry in studyEntries) {
            json.beginObject()
                .name("id").value(entry.id)
                .name("notebookId").value(entry.notebookId)
                .name("kind").value(entry.kind)
                .name("body").value(entry.body)
                .name("quote").value(entry.quote)
                .name("bookTitle").value(entry.bookTitle)
                .name("createdAt").value(entry.createdAt)
                .name("sortOrder").value(entry.sortOrder.toLong())
            entry.bookId?.let { json.name("bookId").value(it) }
            entry.bookKey?.let { key -> json.name("bookKey"); json.writeBookKey(key) }
            entry.page?.let { json.name("page").value(it.toLong()) }
            entry.location?.let { json.name("location").value(it) }
            entry.inkPayload?.let { json.name("inkPayload").value(it) }
            json.endObject()
        }
        json.endArray()
        json.name("studyPages").beginArray()
        for (page in studyPages) {
            json.beginObject().name("notebookId").value(page.notebookId).name("page").value(page.page.toLong())
                .name("payload").value(page.payload).endObject()
        }
        json.endArray()
        json.endObject()
    }

    private fun JsonWriter.writeBookKey(key: BackupBookKey) {
        beginObject()
            .name("filename").value(key.filename)
            .name("format").value(key.format.name)
            .name("size").value(key.size)
            .name("title").value(key.title)
            .name("author").value(key.author)
            .endObject()
    }

    companion object {
        private const val VERSION = 2L

        fun readFrom(input: Reader): LibraryBackup = JsonReader(input).use { json ->
            var version = 0L
            var shelves: List<String>? = null
            var books: List<BackupBook>? = null
            var studyNotebooks = emptyList<BackupStudyNotebook>()
            var studyEntries = emptyList<BackupStudyEntry>()
            var studyPages = emptyList<BackupStudyPage>()
            json.readObject { field ->
                when (field) {
                    "version" -> version = json.nextLong()
                    "shelves" -> shelves = json.readList { json.nextString().also { require(it.isNotBlank() && it.length <= 80) } }
                    "books" -> books = json.readList { json.readBook() }
                    "studyNotebooks" -> studyNotebooks = json.readList { json.readStudyNotebook() }
                    "studyEntries" -> studyEntries = json.readList { json.readStudyEntry() }
                    "studyPages" -> studyPages = json.readList {
                        var notebookId = ""
                        var page = 0
                        var payload = ""
                        json.readObject { name ->
                            when (name) {
                                "notebookId" -> notebookId = json.nextString()
                                "page" -> page = json.nextInt()
                                "payload" -> payload = json.nextString()
                                else -> json.skipValue()
                            }
                        }
                        require(notebookId.isNotBlank() && page >= 0)
                        BackupStudyPage(notebookId, page, payload)
                    }
                    else -> json.skipValue()
                }
            }
            require(version in 1L..VERSION && json.peek() == JsonToken.END_DOCUMENT)
            val records = requireNotNull(books)
            require(records.distinctBy { it.id }.size == records.size)
            LibraryBackup(requireNotNull(shelves), records, studyNotebooks, studyEntries, studyPages)
        }

        private fun JsonReader.readBookKey(): BackupBookKey {
            var filename = ""
            var format: BookFormat? = null
            var size = 0L
            var title = ""
            var author = ""
            readObject { field ->
                when (field) {
                    "filename" -> filename = nextString()
                    "format" -> format = BookFormat.valueOf(nextString())
                    "size" -> size = nextLong()
                    "title" -> title = nextString()
                    "author" -> author = nextString()
                    else -> skipValue()
                }
            }
            require(filename.isNotBlank() && size >= 0)
            return BackupBookKey(filename, requireNotNull(format), size, title, author)
        }

        private fun JsonReader.readStudyNotebook(): BackupStudyNotebook {
            var id = ""
            var title = ""
            var template = "dot"
            var bookId: String? = null
            var bookKey: BackupBookKey? = null
            var updatedAt = 0L
            var cover = ""
            readObject { field ->
                when (field) {
                    "id" -> id = nextString()
                    "title" -> title = nextString()
                    "cover" -> cover = nextString()
                    "template" -> template = nextString()
                    "bookId" -> bookId = nextString()
                    "bookKey" -> bookKey = readBookKey()
                    "updatedAt" -> updatedAt = nextLong()
                    else -> skipValue()
                }
            }
            require(id.isNotBlank())
            return BackupStudyNotebook(id, title, template, bookId, bookKey, updatedAt, cover)
        }

        private fun JsonReader.readStudyEntry(): BackupStudyEntry {
            var id = ""
            var notebookId = ""
            var kind = "text"
            var body = ""
            var quote = ""
            var bookId: String? = null
            var bookKey: BackupBookKey? = null
            var bookTitle = ""
            var page: Int? = null
            var location: String? = null
            var inkPayload: String? = null
            var createdAt = 0L
            var sortOrder = 0
            readObject { field ->
                when (field) {
                    "id" -> id = nextString()
                    "notebookId" -> notebookId = nextString()
                    "kind" -> kind = nextString()
                    "body" -> body = nextString()
                    "quote" -> quote = nextString()
                    "bookId" -> bookId = nextString()
                    "bookKey" -> bookKey = readBookKey()
                    "bookTitle" -> bookTitle = nextString()
                    "page" -> page = nextInt()
                    "location" -> location = nextString()
                    "inkPayload" -> inkPayload = nextString()
                    "createdAt" -> createdAt = nextLong()
                    "sortOrder" -> sortOrder = nextInt()
                    else -> skipValue()
                }
            }
            require(id.isNotBlank() && notebookId.isNotBlank())
            return BackupStudyEntry(id, notebookId, kind, body, quote, bookId, bookKey, bookTitle, page, location, inkPayload, createdAt, sortOrder)
        }

        private fun JsonReader.readBook(): BackupBook {
            var id = ""
            var filename = ""
            var format: BookFormat? = null
            var size = 0L
            var title = ""
            var author = ""
            var shelf: String? = null
            var progress: Int? = null
            var location: String? = null
            var opened: Long? = null
            var attachments = emptyList<BackupAttachment>()
            readObject { field ->
                when (field) {
                    "id" -> id = nextString()
                    "filename" -> filename = nextString()
                    "format" -> format = BookFormat.valueOf(nextString())
                    "size" -> size = nextLong()
                    "title" -> title = nextString()
                    "author" -> author = nextString()
                    "shelf" -> shelf = nextString().also { require(it.isNotBlank() && it.length <= 80) }
                    "progress" -> progress = nextInt().also { require(it in 0..100) }
                    "location" -> location = nextString()
                    "opened" -> opened = nextLong().also { require(it >= 0) }
                    "attachments" -> attachments = readList { readAttachment() }
                    else -> skipValue()
                }
            }
            require(id.length == 64 && filename.isNotBlank() && size >= 0)
            val key = BackupBookKey(filename, requireNotNull(format), size, title, author)
            return BackupBook(id, key, shelf, progress, location, opened, attachments)
        }

        private fun JsonReader.readAttachment(): BackupAttachment {
            beginArray()
            val kind = nextString()
            val slot = nextString()
            val payload = nextString()
            endArray()
            require(when (kind) {
                "annotation" -> slot.isNotBlank()
                "ink" -> slot == "notebook" || slot.toIntOrNull()?.let { it > 0 } == true
                "notebook" -> slot == "text"
                "bookmark" -> slot.toIntOrNull()?.let { it > 0 } == true
                else -> false
            })
            return BackupAttachment(kind, slot, payload)
        }

        private inline fun JsonReader.readObject(read: (String) -> Unit) {
            beginObject()
            while (hasNext()) read(nextName())
            endObject()
        }

        private inline fun <T> JsonReader.readList(read: () -> T): List<T> {
            beginArray()
            val items = buildList { while (hasNext()) add(read()) }
            endArray()
            return items
        }
    }
}
