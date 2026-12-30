package io.github.zaryob.fumiha.data

import io.github.zaryob.fumiha.engine.BookFormat

data class BackupBookKey(
    val filename: String,
    val format: BookFormat,
    val size: Long,
    val title: String,
    val author: String,
) {
    constructor(book: Book) : this(book.filename, book.format, book.size.coerceAtLeast(0), book.title, book.author)
}

data class BackupAttachment(val kind: String, val slot: String, val payload: String)

data class BackupBook(
    val id: String,
    val key: BackupBookKey,
    val shelf: String?,
    val progress: Int?,
    val location: String?,
    val opened: Long?,
    val attachments: List<BackupAttachment>,
    /** When the place was last saved, in milliseconds since 1970; null where it was never kept. */
    val placedAt: Long? = null,
    /**
     * Every shelf the book stands on, by name; an empty list says it stands on none. Null where the
     * record was written by a version that knows one shelf only: that says nothing about the others.
     * [shelf] stays the first of these, which is all such a version reads.
     */
    val shelves: List<String>? = null,
) {
    /** The shelves this record names, in whichever form it names them. */
    val onShelves: List<String> get() = shelves ?: listOfNotNull(shelf)
}

data class BackupStudyNotebook(
    val id: String,
    val title: String,
    val template: String,
    val bookId: String?,
    val bookKey: BackupBookKey?,
    val updatedAt: Long,
    val cover: String = "",
)

data class BackupStudyEntry(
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
data class BackupStudyPage(val notebookId: String, val page: Int, val payload: String)

data class RestoreResult(val matched: Int, val unmatched: Int)

/**
 * The attachment slots a backup or sync file may hold. Released versions refuse a whole file that
 * holds any other, so this list only grows together with a reader that accepts the new slot.
 */
fun isRestorableAttachment(kind: String, slot: String): Boolean = when (kind) {
    "annotation" -> slot.isNotBlank()
    "ink" -> slot == "notebook" || slot.toIntOrNull()?.let { it > 0 } == true
    "notebook" -> slot == "text"
    "bookmark" -> slot.toIntOrNull()?.let { it > 0 } == true
    else -> false
}

data class LibraryBackup(
    val shelves: List<String>,
    val books: List<BackupBook>,
    val studyNotebooks: List<BackupStudyNotebook> = emptyList(),
    val studyEntries: List<BackupStudyEntry> = emptyList(),
    val studyPages: List<BackupStudyPage> = emptyList(),
) {
    fun toJson(): String = buildString {
        val json = JsonTextWriter(this)
        json.obj {
            json.field("version", VERSION)
            // The form of the marks and notebook pages inside, as ReadingRecords.kt describes it.
            json.field("recordFormat", READING_RECORD_FORMAT.toLong())
            json.fieldArray("shelves", shelves) { json.string(it) }
            json.fieldArray("books", books) { book ->
                json.obj {
                    json.field("id", book.id)
                    json.field("filename", book.key.filename)
                    json.field("format", book.key.format.name)
                    json.field("size", book.key.size)
                    json.field("title", book.key.title)
                    json.field("author", book.key.author)
                    book.shelf?.let { json.field("shelf", it) }
                    book.shelves?.let { names -> json.fieldArray("shelves", names) { json.string(it) } }
                    book.progress?.let { json.field("progress", it.toLong()) }
                    book.location?.let { json.field("location", it) }
                    book.opened?.let { json.field("opened", it) }
                    book.placedAt?.let { json.field("placedAt", it) }
                    // A slot the reader below would refuse makes the whole file unreadable, on
                    // this device and on every one that syncs with it; it stays out of the file.
                    val restorable = book.attachments.filter { isRestorableAttachment(it.kind, it.slot) }
                    json.fieldArray("attachments", restorable) { attachment ->
                        json.array {
                            json.string(attachment.kind)
                            json.comma(); json.string(attachment.slot)
                            json.comma(); json.string(attachment.payload)
                        }
                    }
                }
            }
            json.fieldArray("studyNotebooks", studyNotebooks) { nb ->
                json.obj {
                    json.field("id", nb.id)
                    json.field("title", nb.title)
                    json.field("template", nb.template)
                    json.field("updatedAt", nb.updatedAt)
                    if (nb.cover.isNotEmpty()) json.field("cover", nb.cover)
                    nb.bookId?.let { json.field("bookId", it) }
                    nb.bookKey?.let { key ->
                        json.fieldName("bookKey")
                        json.writeBookKey(key)
                    }
                }
            }
            json.fieldArray("studyEntries", studyEntries) { entry ->
                json.obj {
                    json.field("id", entry.id)
                    json.field("notebookId", entry.notebookId)
                    json.field("kind", entry.kind)
                    json.field("body", entry.body)
                    json.field("quote", entry.quote)
                    json.field("bookTitle", entry.bookTitle)
                    json.field("createdAt", entry.createdAt)
                    json.field("sortOrder", entry.sortOrder.toLong())
                    entry.bookId?.let { json.field("bookId", it) }
                    entry.bookKey?.let { key ->
                        json.fieldName("bookKey")
                        json.writeBookKey(key)
                    }
                    entry.page?.let { json.field("page", it.toLong()) }
                    entry.location?.let { json.field("location", it) }
                    entry.inkPayload?.let { json.field("inkPayload", it) }
                }
            }
            json.fieldArray("studyPages", studyPages) { page ->
                json.obj {
                    json.field("notebookId", page.notebookId)
                    json.field("page", page.page.toLong())
                    json.field("payload", page.payload)
                }
            }
        }
    }

    private fun JsonTextWriter.writeBookKey(key: BackupBookKey) {
        obj {
            field("filename", key.filename)
            field("format", key.format.name)
            field("size", key.size)
            field("title", key.title)
            field("author", key.author)
        }
    }

    companion object {
        private const val VERSION = 2L

        @Throws(IllegalArgumentException::class)
        fun fromJson(raw: String): LibraryBackup {
            val json = JsonTextReader(raw)
            var version = 0L
            var shelves: List<String>? = null
            var books: List<BackupBook>? = null
            var studyNotebooks = emptyList<BackupStudyNotebook>()
            var studyEntries = emptyList<BackupStudyEntry>()
            var studyPages = emptyList<BackupStudyPage>()
            json.readObject { field ->
                when (field) {
                    "version" -> version = json.nextLong()
                    "shelves" -> shelves = json.readList {
                        json.nextString().also { require(it.isNotBlank() && it.length <= 80) }
                    }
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
            json.ensureEnd()
            require(version in 1L..VERSION)
            val records = requireNotNull(books)
            require(records.distinctBy { it.id }.size == records.size)
            return LibraryBackup(requireNotNull(shelves), records, studyNotebooks, studyEntries, studyPages)
        }

        private fun JsonTextReader.readFormat(): BookFormat {
            val name = nextString()
            return BookFormat.entries.firstOrNull { it.name == name }
                ?: throw IllegalArgumentException("Unknown format: $name")
        }

        private fun JsonTextReader.readBookKey(): BackupBookKey {
            var filename = ""
            var format: BookFormat? = null
            var size = 0L
            var title = ""
            var author = ""
            readObject { field ->
                when (field) {
                    "filename" -> filename = nextString()
                    "format" -> format = readFormat()
                    "size" -> size = nextLong()
                    "title" -> title = nextString()
                    "author" -> author = nextString()
                    else -> skipValue()
                }
            }
            require(filename.isNotBlank() && size >= 0)
            return BackupBookKey(filename, requireNotNull(format), size, title, author)
        }

        private fun JsonTextReader.readStudyNotebook(): BackupStudyNotebook {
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

        private fun JsonTextReader.readStudyEntry(): BackupStudyEntry {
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
            return BackupStudyEntry(
                id, notebookId, kind, body, quote, bookId, bookKey, bookTitle, page, location, inkPayload, createdAt, sortOrder,
            )
        }

        private fun JsonTextReader.readBook(): BackupBook {
            var id = ""
            var filename = ""
            var format: BookFormat? = null
            var size = 0L
            var title = ""
            var author = ""
            var shelf: String? = null
            var shelves: List<String>? = null
            var progress: Int? = null
            var location: String? = null
            var opened: Long? = null
            var placedAt: Long? = null
            var attachments = emptyList<BackupAttachment>()
            readObject { field ->
                when (field) {
                    "id" -> id = nextString()
                    "filename" -> filename = nextString()
                    "format" -> format = readFormat()
                    "size" -> size = nextLong()
                    "title" -> title = nextString()
                    "author" -> author = nextString()
                    "shelf" -> shelf = nextString().also { require(it.isNotBlank() && it.length <= 80) }
                    "shelves" -> shelves = readList { nextString().also { require(it.isNotBlank() && it.length <= 80) } }
                    "progress" -> progress = nextInt().also { require(it in 0..100) }
                    "location" -> location = nextString()
                    "opened" -> opened = nextLong().also { require(it >= 0) }
                    "placedAt" -> placedAt = nextLong().also { require(it >= 0) }
                    "attachments" -> attachments = readList { readAttachment() }
                    else -> skipValue()
                }
            }
            require(id.length == 64 && filename.isNotBlank() && size >= 0)
            val key = BackupBookKey(filename, requireNotNull(format), size, title, author)
            return BackupBook(id, key, shelf, progress, location, opened, attachments, placedAt, shelves)
        }

        private fun JsonTextReader.readAttachment(): BackupAttachment {
            var kind = ""
            var slot = ""
            var payload = ""
            var count = 0
            readArray {
                when (count) {
                    0 -> kind = nextString()
                    1 -> slot = nextString()
                    2 -> payload = nextString()
                    else -> throw IllegalArgumentException("Expected 3 attachment elements")
                }
                count++
            }
            require(count == 3)
            require(isRestorableAttachment(kind, slot))
            return BackupAttachment(kind, slot, payload)
        }
    }
}

internal class JsonTextWriter(private val out: StringBuilder) {
    private var needsComma = false

    fun obj(block: () -> Unit) {
        out.append('{')
        val previous = needsComma
        needsComma = false
        block()
        needsComma = previous
        out.append('}')
    }

    fun array(block: () -> Unit) {
        out.append('[')
        val previous = needsComma
        needsComma = false
        block()
        needsComma = previous
        out.append(']')
    }

    fun comma() {
        out.append(',')
    }

    fun fieldName(name: String) {
        if (needsComma) out.append(',')
        string(name)
        out.append(':')
        needsComma = true
    }

    fun field(name: String, value: String) {
        fieldName(name)
        string(value)
    }

    fun field(name: String, value: Long) {
        fieldName(name)
        out.append(value)
    }

    fun <T> fieldArray(name: String, items: List<T>, writeItem: (T) -> Unit) {
        fieldName(name)
        array {
            items.forEachIndexed { index, item ->
                if (index > 0) out.append(',')
                writeItem(item)
            }
        }
    }

    fun string(value: String) {
        out.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\b' -> out.append("\\b")
                '\u000C' -> out.append("\\f")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (ch.code < 0x20) {
                    out.append("\\u")
                    out.append(ch.code.toString(16).padStart(4, '0'))
                } else {
                    out.append(ch)
                }
            }
        }
        out.append('"')
    }
}

private class JsonTextReader(private val input: String) {
    private var pos = 0

    fun ensureEnd() {
        skipWhitespace()
        require(pos == input.length) { "Unexpected trailing content at $pos" }
    }

    fun readObject(readField: (String) -> Unit) {
        expect('{')
        skipWhitespace()
        if (peek() == '}') {
            pos++
            return
        }
        while (true) {
            val name = nextString()
            expect(':')
            readField(name)
            skipWhitespace()
            when (peek()) {
                ',' -> pos++
                '}' -> {
                    pos++
                    return
                }
                else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
            }
        }
    }

    inline fun <T> readList(readItem: () -> T): List<T> {
        val items = mutableListOf<T>()
        readArray { items += readItem() }
        return items
    }

    inline fun readArray(readItem: () -> Unit) {
        expect('[')
        skipWhitespace()
        if (peek() == ']') {
            pos++
            return
        }
        while (true) {
            readItem()
            skipWhitespace()
            when (peek()) {
                ',' -> pos++
                ']' -> {
                    pos++
                    return
                }
                else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
            }
        }
    }

    fun nextString(): String {
        skipWhitespace()
        require(pos < input.length && input[pos] == '"') { "Expected string at $pos" }
        pos++
        val sb = StringBuilder()
        while (pos < input.length) {
            val ch = input[pos++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    require(pos < input.length) { "Unterminated escape at $pos" }
                    when (val esc = input[pos++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            require(pos + 4 <= input.length) { "Invalid unicode escape at $pos" }
                            val code = input.substring(pos, pos + 4).toIntOrNull(16)
                                ?: throw IllegalArgumentException("Invalid unicode hex at $pos")
                            sb.append(code.toChar())
                            pos += 4
                        }
                        else -> throw IllegalArgumentException("Invalid escape '\\$esc' at ${pos - 1}")
                    }
                }
                else -> {
                    require(ch.code >= 0x20) { "Unescaped control char at ${pos - 1}" }
                    sb.append(ch)
                }
            }
        }
        throw IllegalArgumentException("Unterminated string")
    }

    fun nextLong(): Long {
        skipWhitespace()
        val start = pos
        if (pos < input.length && input[pos] == '-') pos++
        require(pos < input.length && input[pos] in '0'..'9') { "Expected integer at $start" }
        if (input[pos] == '0') {
            pos++
            require(pos == input.length || input[pos] !in '0'..'9') { "Leading zero in number at $start" }
        } else {
            while (pos < input.length && input[pos] in '0'..'9') pos++
        }
        return input.substring(start, pos).toLongOrNull()
            ?: throw IllegalArgumentException("Invalid long at $start")
    }

    fun nextInt(): Int {
        val value = nextLong()
        require(value in Int.MIN_VALUE..Int.MAX_VALUE) { "Int out of range: $value" }
        return value.toInt()
    }

    /** How deep a value being passed over is nested; one nested without end must not exhaust the stack. */
    private var skipDepth = 0

    private inline fun skipNested(skip: () -> Unit) {
        require(++skipDepth <= RECORD_DEPTH_LIMIT) { "Nested too deep at $pos" }
        try {
            skip()
        } finally {
            skipDepth--
        }
    }

    fun skipValue() {
        skipWhitespace()
        require(pos < input.length) { "Unexpected end of JSON" }
        when (input[pos]) {
            '"' -> nextString()
            '{' -> skipNested { readObject { skipValue() } }
            '[' -> skipNested { readArray { skipValue() } }
            't' -> expectLiteral("true")
            'f' -> expectLiteral("false")
            'n' -> expectLiteral("null")
            '-', in '0'..'9' -> skipNumber()
            else -> throw IllegalArgumentException("Unexpected char '${input[pos]}' at $pos")
        }
    }

    private fun skipNumber() {
        val start = pos
        if (input[pos] == '-') pos++
        require(pos < input.length && input[pos] in '0'..'9') { "Invalid number at $start" }
        if (input[pos] == '0') {
            pos++
        } else {
            while (pos < input.length && input[pos] in '0'..'9') pos++
        }
        if (pos < input.length && input[pos] == '.') {
            pos++
            require(pos < input.length && input[pos] in '0'..'9') { "Invalid fraction at $start" }
            while (pos < input.length && input[pos] in '0'..'9') pos++
        }
        if (pos < input.length && (input[pos] == 'e' || input[pos] == 'E')) {
            pos++
            if (pos < input.length && (input[pos] == '+' || input[pos] == '-')) pos++
            require(pos < input.length && input[pos] in '0'..'9') { "Invalid exponent at $start" }
            while (pos < input.length && input[pos] in '0'..'9') pos++
        }
    }

    private fun expectLiteral(literal: String) {
        require(input.startsWith(literal, pos)) { "Expected '$literal' at $pos" }
        pos += literal.length
    }

    fun expect(ch: Char) {
        skipWhitespace()
        require(pos < input.length && input[pos] == ch) { "Expected '$ch' at $pos" }
        pos++
    }

    fun peek(): Char? = input.getOrNull(pos)

    fun skipWhitespace() {
        while (pos < input.length && input[pos] in " \t\r\n") pos++
    }
}
