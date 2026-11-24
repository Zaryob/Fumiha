package io.github.zaryob.fumiha.data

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

internal data class RestoreResult(val matched: Int, val unmatched: Int)

internal data class LibraryBackup(val shelves: List<String>, val books: List<BackupBook>) {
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
        json.endArray().endObject()
    }

    companion object {
        private const val VERSION = 1L

        fun readFrom(input: Reader): LibraryBackup = JsonReader(input).use { json ->
            var version = 0L
            var shelves: List<String>? = null
            var books: List<BackupBook>? = null
            json.readObject { field ->
                when (field) {
                    "version" -> version = json.nextLong()
                    "shelves" -> shelves = json.readList { json.nextString().also { require(it.isNotBlank() && it.length <= 80) } }
                    "books" -> books = json.readList { json.readBook() }
                    else -> json.skipValue()
                }
            }
            require(version == VERSION && json.peek() == JsonToken.END_DOCUMENT)
            val records = requireNotNull(books)
            require(records.distinctBy { it.id }.size == records.size)
            LibraryBackup(requireNotNull(shelves), records)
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
