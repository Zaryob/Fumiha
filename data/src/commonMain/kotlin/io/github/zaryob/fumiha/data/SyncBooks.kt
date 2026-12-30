package io.github.zaryob.fumiha.data

/**
 * Two records of one file that were kept apart until now, made one with nothing lost: every mark and
 * bookmark of both, the strokes of both where each has drawn on the same page, both notes where each
 * has written one, and the place saved later. The name it goes by stays [mine]'s.
 */
fun joinBooks(mine: BackupBook, theirs: BackupBook): BackupBook {
    val theirsLater = placedLater(mine, theirs)
    val (won, lost) = if (theirsLater) theirs to mine else mine to theirs
    val openedLater = (theirs.opened ?: 0L) > (mine.opened ?: 0L)
    val others = theirs.attachments.associateBy { it.kind to it.slot }
    val slots = mine.attachments.mapTo(HashSet()) { it.kind to it.slot }
    return mine.onShelvesOf(theirs, bothShelves(mine, theirs)).copy(
        progress = won.progress ?: lost.progress,
        location = won.location ?: lost.location,
        opened = won.opened ?: lost.opened,
        attachments = mine.attachments.map { here ->
            others[here.kind to here.slot]?.let { joinAttachments(here, it, openedLater) } ?: here
        } + theirs.attachments.filter { (it.kind to it.slot) !in slots },
        placedAt = won.placedAt ?: lost.placedAt,
    )
}

/** What a shelf is known by: its name, however its letters are cased, as each library's own table has it. */
fun shelfKey(name: String): String = name.lowercase()

internal fun List<String>.shelfKeys(): Set<String> = mapTo(HashSet(), ::shelfKey)

private fun bothShelves(mine: BackupBook, theirs: BackupBook) = (mine.onShelves + theirs.onShelves).distinctBy(::shelfKey)

/**
 * The record on [names]. It is said to be on no others only where one of the two could say so; from
 * two records of the version that knew one shelf it stays unsaid.
 */
private fun BackupBook.onShelvesOf(theirs: BackupBook, names: List<String>) =
    copy(shelf = names.firstOrNull(), shelves = names.takeIf { shelves != null || theirs.shelves != null || names.size > 1 })

/** This record after the shelf [name] was called [renamed], or removed where that is null. */
fun BackupBook.withShelfChanged(name: String, renamed: String?): BackupBook {
    if (shelfKey(name) !in onShelves.shelfKeys()) return this
    val names = onShelves.mapNotNull { if (shelfKey(it) == shelfKey(name)) renamed else it }.distinctBy(::shelfKey)
    return copy(shelf = names.firstOrNull(), shelves = shelves?.let { names })
}

/**
 * [mine] on the shelves two devices come to, given [old], what they agreed on last. A shelf either
 * put the book on is kept, and one of [old]'s that either took it from is gone. Only a record that
 * lists all its shelves can take one away: a version that knows one shelf writes the file back
 * without the others, and has not taken the book from them. That version also goes on naming its
 * own shelf after a removal elsewhere was agreed on, which cannot be told from putting the book there
 * anew; the shelf is then kept, so none is ever lost.
 */
internal fun mergeShelves(mine: BackupBook, theirs: BackupBook, old: BackupBook): BackupBook {
    val agreed = old.shelves.orEmpty().shelfKeys()
    val here = mine.onShelves.shelfKeys()
    val there = theirs.onShelves.shelfKeys()
    return mine.onShelvesOf(theirs, bothShelves(mine, theirs).filter { name ->
        val shelf = shelfKey(name)
        shelf !in agreed || ((shelf in here || mine.shelves == null) && (shelf in there || theirs.shelves == null))
    })
}

/**
 * Whether the other device's place was saved after this one's. A book merely opened later does not
 * take the reader back; places kept before their time was written fall back on the opening.
 */
internal fun placedLater(mine: BackupBook, theirs: BackupBook): Boolean =
    mine.placedAt?.let { here -> theirs.placedAt?.let { there -> there > here } }
        ?: ((theirs.opened ?: 0L) > (mine.opened ?: 0L))

/**
 * What two devices keep in the same slot of a book, having never agreed on it. Drawings on one page
 * and the note of a book are put together; a mark or a bookmark in the same slot is the same one,
 * and [theirsLater] tells whose is newer.
 */
internal fun joinAttachments(mine: BackupAttachment, theirs: BackupAttachment, theirsLater: Boolean): BackupAttachment {
    if (mine.payload == theirs.payload) return mine
    val (older, newer) = if (theirsLater) mine to theirs else theirs to mine
    val joined = when (mine.kind) {
        "ink" -> joinStrokes(older.payload, newer.payload)
        "notebook" -> joinNotes(older.payload, newer.payload)
        else -> null
    }
    return joined?.let { mine.copy(payload = it) } ?: newer
}

private fun joinNotes(older: String, newer: String): String = when {
    older.isBlank() || older in newer -> newer
    newer.isBlank() || newer in older -> older
    else -> "$older\n\n$newer"
}

/** The strokes of both drawings, each once; null when either is not a list of strokes. */
private fun joinStrokes(older: String, newer: String): String? {
    val below = strokesOf(older) ?: return null
    val above = strokesOf(newer) ?: return null
    val seen = below.mapTo(HashSet()) { it.first }
    return (below + above.filter { it.first !in seen }).joinToString(",", "[", "]") { it.second }
}

/** Each stroke as it reads and as it is written: two devices write the same stroke's fields in different orders. */
private fun strokesOf(payload: String): List<Pair<Any?, String>>? {
    val texts = listItems(payload) ?: return null
    return texts.map { text -> alike(parseRecord(text) ?: return null) to text }
}

/** 2 and 2.0 are one number; which of them is written depends on the device. */
private fun alike(value: Any?): Any? = when (value) {
    is Number -> value.toDouble()
    is List<*> -> value.map(::alike)
    is Map<*, *> -> value.mapValues { alike(it.value) }
    else -> value
}

/** The items of a JSON list as they are written, so a field this version does not know stays in them. */
private fun listItems(raw: String): List<String>? {
    val text = raw.trim()
    if (parseRecord(text) !is List<*>) return null
    val items = ArrayList<String>()
    var depth = 0
    var quoted = false
    var start = 1
    var at = 1
    while (at < text.length) {
        val ch = text[at]
        when {
            quoted -> if (ch == '\\') at++ else if (ch == '"') quoted = false
            ch == '"' -> quoted = true
            ch == '[' || ch == '{' -> depth++
            (ch == ',' && depth == 0) || at == text.lastIndex -> {
                text.substring(start, at).trim().takeIf { it.isNotEmpty() }?.let { items += it }
                start = at + 1
            }
            ch == ']' || ch == '}' -> depth--
        }
        at++
    }
    return items
}

/** The library with one record for each file, those of the same file joined (see [joinBooks]). */
internal fun LibraryBackup.withOneRecordPerFile(): LibraryBackup {
    val byFile = books.groupBy { it.key.file }
    if (byFile.size == books.size) return this
    return copy(books = byFile.values.map { records -> records.reduce(::joinBooks) })
}

/** A book as this device has it, for finding the records that are about it. */
class SyncCopy(
    /** The digest of its id, by which a record names it. */
    val id: String,
    val key: BackupBookKey,
    /** Whether its file can be reached; a book whose folder was let go of stays known without it. */
    val here: Boolean,
    val opened: Long?,
)

/**
 * The one copy of each file that takes part in a sync. The same file may stand in two folders, each
 * with marks of its own; taking now one and now the other would make the marks of the first look
 * removed. A copy that can be opened comes first, then the one synced before ([held]).
 */
fun syncedCopies(copies: List<SyncCopy>, held: Set<String>): List<SyncCopy> =
    copies.groupBy { it.key.file }.values.map { same ->
        same.minWith(
            compareBy<SyncCopy> { !it.here }.thenBy { it.id !in held }.thenByDescending { it.opened ?: 0L }.thenBy { it.id },
        )
    }

/** What a sync changes on this device; see [takeSync]. */
class SyncTaken(
    /** What changes in the books of this device and in the notebooks. */
    val changes: SyncChanges,
    /** Which book of this device each record is about: the record's id, and the book's own digest. */
    val own: Map<String, String>,
    /** Books whose file is elsewhere, to be kept as they are here. */
    val putElsewhere: List<BackupBook>,
    /** Records kept for books elsewhere that another record now stands for, by id. */
    val dropElsewhere: List<String>,
    /** The books this device and the cloud copy now agree on, by the ids they have here. */
    val held: Set<String>,
)

/**
 * How [merged] is taken by a device that held [local] when the sync began and holds [current] now,
 * both with the books kept for other devices among their own. [copies] are the books that take part
 * here ([syncedCopies]). Like [syncChanges], it leaves alone what changed here meanwhile.
 */
fun takeSync(local: LibraryBackup, current: LibraryBackup, merged: LibraryBackup, copies: List<SyncCopy>): SyncTaken {
    val byFile = copies.associateBy { it.key.file }
    val own = HashMap<String, String>()
    for (record in merged.books) byFile[record.key.file]?.let { own[record.id] = it.id }
    // A file renamed or changed since is still found by its id, unless another record is about it already.
    val claimed = own.values.toHashSet()
    val byId = copies.associateBy { it.id }
    for (record in merged.books) {
        if (record.id in own) continue
        val copy = byId[record.id]?.takeIf { it.key.format == record.key.format } ?: continue
        if (claimed.add(copy.id)) own[record.id] = copy.id
    }

    val ids = copies.mapTo(HashSet()) { it.id }
    val before = local.books.filter { it.id !in ids }.associateBy { it.key.file }
    val now = current.books.filter { it.id !in ids }.associateBy { it.key.file }
    val localByFile = local.books.associateBy { it.key.file }
    val currentByFile = current.books.associateBy { it.key.file }
    /** Whether the book here still is the one the sync began with, or has all it had. */
    fun followed(file: BookFile): Boolean {
        val was = localByFile[file] ?: return true
        val present = currentByFile[file] ?: return false
        return was.id == present.id ||
            (present.attachments.containsAll(was.attachments) && present.onShelves.shelfKeys().containsAll(was.onShelves.shelfKeys()))
    }
    val put = ArrayList<BackupBook>()
    val drop = ArrayList<String>()
    val held = HashSet<String>()
    for (record in merged.books) {
        val file = record.key.file
        val kept = now[file]
        val mine = own[record.id]
        if (mine != null) {
            // Another copy of the file took its place meanwhile: what that one lacks was not removed.
            if (followed(file)) held += mine
            continue
        }
        // One that changed here meanwhile is not agreed on; the next sync joins the two again.
        if (before[file] != kept) continue
        if (kept != record) put += record
        if (kept != null && kept.id != record.id) drop += kept.id
        held += record.id
    }
    val changes = syncChanges(local, current, merged.copy(books = merged.books.filter { it.id in own }))
    return SyncTaken(changes, own, put, drop, held)
}

/**
 * What each app's library database keeps for syncing, the same on both. They are tables of their
 * own, made where they are missing, so that the library's own tables stay as every version knows them.
 *
 * - sync_device: the name this device reads under, made up when it is first needed;
 * - reading_log: when books were read, on every device; this one's own reading is in reading_sessions
 *   and moves here when its book is removed. The stretches are as [writeSpans] writes them;
 * - sync_held: for each cloud, the books taken from it at the last sync, and an empty name that
 *   says this was written down at all;
 * - elsewhere_books, elsewhere_attachments: what is known of books whose file is not here. One
 *   removed here by the reader has removed_at set, and is not shown until it is read elsewhere;
 * - elsewhere_shelves: every shelf such a book stands on, as [writeShelves] writes them. A book has no
 *   row where only the one shelf in elsewhere_books is known of it.
 */
val SYNC_TABLES: List<String> = listOf(
    "CREATE TABLE IF NOT EXISTS sync_device (id TEXT PRIMARY KEY NOT NULL)",
    """
    CREATE TABLE IF NOT EXISTS reading_log (
        device TEXT NOT NULL, filename TEXT NOT NULL, format TEXT NOT NULL, size INTEGER NOT NULL,
        title TEXT NOT NULL, author TEXT NOT NULL, spans TEXT NOT NULL,
        PRIMARY KEY (device, filename, format, size, title, author)
    )
    """.trimIndent(),
    "CREATE TABLE IF NOT EXISTS sync_held (place TEXT NOT NULL, book TEXT NOT NULL, PRIMARY KEY (place, book))",
    """
    CREATE TABLE IF NOT EXISTS elsewhere_books (
        id TEXT PRIMARY KEY NOT NULL, filename TEXT NOT NULL, format TEXT NOT NULL, size INTEGER NOT NULL,
        title TEXT NOT NULL, author TEXT NOT NULL, shelf TEXT, progress INTEGER, location TEXT,
        opened INTEGER, placed_at INTEGER, removed_at INTEGER
    )
    """.trimIndent(),
    """
    CREATE TABLE IF NOT EXISTS elsewhere_attachments (
        book TEXT NOT NULL REFERENCES elsewhere_books(id) ON DELETE CASCADE,
        kind TEXT NOT NULL, slot TEXT NOT NULL, payload TEXT NOT NULL,
        PRIMARY KEY (book, kind, slot)
    )
    """.trimIndent(),
    "CREATE TABLE IF NOT EXISTS elsewhere_shelves (book TEXT PRIMARY KEY NOT NULL REFERENCES elsewhere_books(id) ON DELETE CASCADE, names TEXT NOT NULL)",
)

/** Names of shelves as one text, for the elsewhere_shelves table. */
fun writeShelves(names: List<String>): String = buildString {
    append('[')
    names.forEachIndexed { index, name ->
        if (index > 0) append(',')
        appendQuoted(name)
    }
    append(']')
}

/** What [writeShelves] wrote. */
fun readShelves(text: String): List<String> = (parseRecord(text) as? List<*>).orEmpty().mapNotNull { it as? String }

/**
 * Which books stand on which shelves, in each app's library database from its version 11 on: made
 * where it is missing, then given the one shelf every book had until then. The old column books.shelf_id
 * stays as it was and is not read again.
 */
val BOOK_SHELVES: List<String> = listOf(
    """
    CREATE TABLE IF NOT EXISTS book_shelves (
        book TEXT NOT NULL REFERENCES books(id) ON DELETE CASCADE,
        shelf INTEGER NOT NULL REFERENCES shelves(id) ON DELETE CASCADE,
        PRIMARY KEY (book, shelf)
    )
    """.trimIndent(),
    "CREATE INDEX IF NOT EXISTS book_shelves_by_shelf ON book_shelves(shelf)",
    "INSERT OR IGNORE INTO book_shelves (book, shelf) SELECT id, shelf_id FROM books WHERE shelf_id IN (SELECT id FROM shelves)",
)

/** The name in sync_held that says a cloud's books were written down, though there may be none. */
const val SYNC_HELD_KNOWN = ""

/** What a device brings to a sync with one cloud. */
class SyncLibrary(
    val library: LibraryBackup,
    val log: ReadingLog,
    /** The books taken from that cloud at the last sync; null when it was not written down yet. */
    val held: Set<String>?,
)

/** A book whose file is on another device, as the library shows it. */
data class ElsewhereBook(
    val id: String,
    val key: BackupBookKey,
    val progress: Int?,
    val opened: Long?,
    val removedAt: Long? = null,
) {
    /** One the reader removed here stays away until it is opened on another device after that. */
    val shown: Boolean get() = removedAt == null || (opened ?: 0L) > removedAt
}
