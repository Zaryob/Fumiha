package io.github.zaryob.fumiha.data

import kotlin.random.Random

/**
 * What one device sends another through the reader's own cloud folder: the reading settings, the
 * place reached in each book, its marks and notes, the notebooks, and when each book was read. Books
 * themselves, voices and dictionaries stay on each device; a book is known by its file's name and
 * size, and is shown by its title and author where its file is not.
 */
data class SyncState(
    val library: LibraryBackup,
    val settings: Map<String, String>,
    /** When the settings were last changed, in milliseconds since 1970. */
    val settingsAt: Long,
    /**
     * Which cloud copy this state belongs to. A copy made afresh, after another device deleted the
     * old one, gets a new one, so what this device remembers of the old copy is not held against it.
     */
    val generation: String = "",
    /**
     * The reader's profile, when there is one to carry. It is optional on purpose: a device running
     * a version from before the profile was synced reads the file, ignores this key and writes the
     * file back without it. This device then keeps its own copy (see [mergeProfile]) and puts it
     * back in on the next sync, so an older app can never lose the profile for good.
     */
    val profile: SyncProfile? = null,
    /**
     * When each book was read, on every device that ever synced. Optional like the profile, and kept
     * the same way: an older version drops it from the file, and each device puts back all it knows.
     */
    val readingLog: ReadingLog? = null,
) {
    fun toJson(): String = buildString {
        append("{\"version\":").append(SYNC_VERSION)
        append(",\"generation\":")
        appendQuoted(generation)
        append(",\"settingsAt\":").append(settingsAt)
        append(",\"settings\":{")
        settings.entries.sortedBy { it.key }.forEachIndexed { index, (key, value) ->
            if (index > 0) append(',')
            appendQuoted(key)
            append(':')
            appendQuoted(value)
        }
        append('}')
        // The profile and the reading log stand before the library: the reader above finds the library by its own
        // field name and reads everything before it as small fields.
        profile?.let {
            append(",\"profile\":")
            append(it.toJson())
        }
        readingLog?.let {
            append(",\"readingLog\":")
            append(it.toJson())
        }
        append(",\"library\":")
        append(library.toJson())
        append('}')
    }

    companion object {
        const val SYNC_VERSION = 1
        private const val LIBRARY_FIELD = "\"library\":"

        /**
         * Reads a state another device wrote. Throws when it cannot: a copy that is there but cannot
         * be read, most often one written by a newer version, must never be taken for no copy at all.
         */
        @Throws(SyncUnreadableException::class)
        fun read(raw: String): SyncState {
            // The library, by far the larger part, keeps its own form and is read once, by its own
            // reader; what stands before it is small and is read here.
            val start = raw.indexOf(LIBRARY_FIELD)
            val head = if (start >= 0) raw.substring(0, start) + LIBRARY_FIELD + "null}" else raw
            val fields = parseRecord(head) as? Map<*, *> ?: throw SyncUnreadableException("Not a sync state")
            val version = (fields["version"] as? Number)?.toInt() ?: throw SyncUnreadableException("No version")
            if (version > SYNC_VERSION) throw SyncUnreadableException("Written by a newer version ($version)")
            if (version < 1) throw SyncUnreadableException("Unknown version ($version)")
            return try {
                require(start >= 0)
                val library = LibraryBackup.fromJson(raw.substring(start + LIBRARY_FIELD.length, raw.lastIndexOf('}')))
                SyncState(
                    library = library,
                    settings = (fields["settings"] as? Map<*, *>).orEmpty().entries
                        .mapNotNull { (key, value) -> (key as? String)?.let { k -> (value as? String)?.let { k to it } } }.toMap(),
                    settingsAt = (fields["settingsAt"] as? Number)?.toLong() ?: 0L,
                    generation = fields["generation"] as? String ?: "",
                    profile = (fields["profile"] as? Map<*, *>)?.let { SyncProfile.read(it) },
                    readingLog = fields["readingLog"]?.let { ReadingLog.read(it as Map<*, *>) },
                )
            } catch (error: Exception) {
                throw SyncUnreadableException("Cannot read the library", error)
            }
        }

        /** Reads a state this device kept for itself; null when it cannot. */
        fun fromJson(raw: String): SyncState? = try {
            read(raw)
        } catch (_: SyncUnreadableException) {
            null
        }
    }
}

/**
 * The reader's own profile as the sync carries it: the words on the profile, its accent, and the
 * photo itself as base64, with the photo's hash so a device can tell it is the same photo without
 * decoding it. [updatedAt] is wall clock milliseconds, set when the profile or its photo was last
 * saved; it is what decides which device's profile stands. Zero means this device never saved one.
 *
 * A photo is taken away only when [photoRemoved] says it was removed. No photo at all is not a
 * removal: a device that saved a name and a bio without ever having a photo leaves the other
 * device's photo where it is. A file written before removal was stated carries null, and is read
 * the old way, so nothing that was already synced changes meaning. A profile is never written
 * twice into the file: one base64 copy is the whole cost, some tens of kilobytes.
 */
data class SyncProfile(
    val name: String = "",
    val bio: String = "",
    val genres: List<String> = emptyList(),
    val current: String = "",
    val accent: String = "",
    /** The photo's SHA-256 in hex, or empty when there is no photo. */
    val photoHash: String = "",
    /** The 512x512 JPEG in base64, or empty when there is no photo. */
    val photo: String = "",
    val updatedAt: Long = 0L,
    /**
     * Whether the photo was removed on the device that saved this profile. Null means the file was
     * written before removal was stated, which reads as a removal, as it always did.
     */
    val photoRemoved: Boolean? = null,
) {
    /** Whether this device ever saved a profile. */
    val edited: Boolean get() = updatedAt > 0L

    fun toJson(): String = buildString {
        append("{\"updatedAt\":").append(updatedAt)
        append(",\"name\":")
        appendQuoted(name)
        append(",\"bio\":")
        appendQuoted(bio)
        append(",\"genres\":[")
        genres.forEachIndexed { index, genre ->
            if (index > 0) append(',')
            appendQuoted(genre)
        }
        append("],\"current\":")
        appendQuoted(current)
        append(",\"accent\":")
        appendQuoted(accent)
        // An empty photo is left out rather than written as "": a removal needs no bytes.
        if (photoHash.isNotEmpty()) {
            append(",\"photoHash\":")
            appendQuoted(photoHash)
        }
        if (photo.isNotEmpty()) {
            append(",\"photo\":")
            appendQuoted(photo)
        }
        // Stated even when false: a reader that knows this key can tell "never had a photo" from a
        // file written before removal was stated, and an older reader simply ignores it.
        photoRemoved?.let { append(",\"photoRemoved\":").append(it) }
        append('}')
    }

    companion object {
        /** Reads what a device wrote; anything that is not there reads as empty, never as an error. */
        fun read(fields: Map<*, *>): SyncProfile = SyncProfile(
            name = fields["name"] as? String ?: "",
            bio = fields["bio"] as? String ?: "",
            genres = (fields["genres"] as? List<*>).orEmpty().mapNotNull { it as? String },
            current = fields["current"] as? String ?: "",
            accent = fields["accent"] as? String ?: "",
            photoHash = fields["photoHash"] as? String ?: "",
            photo = fields["photo"] as? String ?: "",
            updatedAt = (fields["updatedAt"] as? Number)?.toLong() ?: 0L,
            photoRemoved = fields["photoRemoved"] as? Boolean,
        )
    }
}

/** A cloud copy that is there but cannot be read here; the sync stops and writes nothing. */
class SyncUnreadableException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * What one sync does: the state this device and the cloud take, whether the cloud copy is written,
 * and whether it [brought] this device anything another cloud may not have yet.
 */
class SyncPlan(val merged: SyncState, val write: Boolean, val brought: Boolean)

/**
 * One sync, decided before anything is written. [remotes] is the cloud copy's text, then any versions
 * of it the cloud kept side by side after two devices wrote at once; empty when there is no copy.
 * [base] is what this device kept from its last sync, and [held] the ids of the books it had taken
 * from it then ([SyncTaken.held]); null when that was not written down yet, by an earlier version.
 * Throws, and nothing is to be written, when any of the cloud's texts cannot be read.
 */
@Throws(Exception::class)
fun planSync(local: SyncState, remotes: List<String>, base: String?, held: Set<String>?): SyncPlan {
    if (remotes.isEmpty()) return SyncPlan(local.copy(generation = newSyncId()), write = true, brought = false)
    val states = remotes.map { SyncState.read(it) }
    val first = states.first()
    // Versions written side by side are joined keeping everything; neither is taken to have removed anything.
    val remote = states.drop(1).fold(first) { joined, other -> mergeSync(joined, other).copy(generation = first.generation) }
    val agreed = base?.let { SyncState.fromJson(it) }?.takeIf { it.generation == remote.generation }
    val merged = if (held == null) mergeSync(local, remote, agreed?.let { it.copy(library = it.library.surelyHeldBy(local.library)) })
    else mergeSync(local, remote, agreed, held)
    val brought = merged.readingLog != local.readingLog || merged.profile != local.profile ||
        !merged.library.saysTheSameAs(local.library)
    return SyncPlan(merged, write = states.size > 1 || !merged.saysTheSameAs(first), brought = brought)
}

/**
 * What an earlier version kept from its last sync, with only the books this device surely held then.
 * That version kept the books of other devices in the same list and did not say which they were. One
 * whose file came here since has none of its marks yet, and they are not to be taken for removed.
 */
private fun LibraryBackup.surelyHeldBy(local: LibraryBackup): LibraryBackup {
    val here = local.books.associateBy { it.id }
    return copy(books = books.filter { old ->
        val book = here[old.id] ?: return@filter false
        // A mark's name and a drawing are like no other; the time a place was saved is as good.
        (old.placedAt != null && old.placedAt == book.placedAt) ||
            old.attachments.any { (it.kind == "annotation" || it.kind == "ink") && it in book.attachments }
    })
}

/**
 * Whether the two say the same, whichever device wrote them: each names books by ids of its own and
 * lists things in its own order, and a file that differs only in that need not be written again.
 */
private fun SyncState.saysTheSameAs(other: SyncState): Boolean =
    settings == other.settings && settingsAt == other.settingsAt && generation == other.generation &&
        profile == other.profile && readingLog == other.readingLog && library.saysTheSameAs(other.library)

private fun LibraryBackup.saysTheSameAs(other: LibraryBackup): Boolean {
    fun LibraryBackup.said() = listOf(
        shelves.shelfKeys(),
        books.associate { book ->
            book.key.file to listOf(book.shelf != null, book.shelves?.shelfKeys(), book.place, book.attachments.toSet())
        },
        studyNotebooks.associate { it.id to (it.copy(bookId = null, bookKey = null) to it.bookKey?.file) },
        studyEntries.associate { it.id to (it.copy(bookId = null, bookKey = null) to it.bookKey?.file) },
        studyPages.toSet(),
    )
    return books.size == other.books.size && said() == other.said()
}

/**
 * Two devices' states made one, given [base], the state both agreed on at their last sync (null on
 * the first). Settings come whole from the device that changed them last. A book is the same book on
 * both when its file's name, format and size agree (see [BookFile]).
 *
 * Where only one device changed something since [base], its change stands. Where both changed it,
 * the place reached and the marks come from the device that opened the book last, and a notebook,
 * its pages and entries from the device that changed the notebook last. A notebook both devices hold
 * under one name with nothing agreed on yet, and with pages or entries that differ, is kept twice
 * rather than one written over the other.
 *
 * A book stands on every shelf either device put it on (see [mergeShelves]).
 *
 * What one device removed since [base] is removed from the result, even if the other changed it
 * meanwhile; without a base nothing is removed. Books themselves are never removed: each device keeps
 * its own, and a book only the other has is carried along for it.
 *
 * [held] are the ids of the books this device had taken when [base] was agreed on, all when null.
 * The rest of [base] was not here then, so what this device lacks of it was never removed.
 */
fun mergeSync(local: SyncState, remote: SyncState, base: SyncState? = null, held: Set<String>? = null): SyncState {
    val settings = if (remote.settingsAt > local.settingsAt) remote.settings else local.settings
    return SyncState(
        mergeLibraries(local.library, remote.library, base?.library, held),
        settings,
        maxOf(local.settingsAt, remote.settingsAt),
        remote.generation,
        mergeProfile(local.profile, remote.profile),
        remote.readingLog?.let { theirs -> local.readingLog?.plus(theirs) ?: theirs } ?: local.readingLog,
    )
}

/**
 * The profile both devices take: the one saved last, by wall clock. A profile never saved here
 * (no time, as a device that never edited it sends none) never writes over one that was. A tie
 * keeps what this device holds, so a file written by an older version, which carries no profile
 * at all, leaves this device's profile standing; [planSync] then writes it back to the cloud.
 *
 * The winning profile's words stand, but its silence about the photo is not a removal. When it
 * says the photo is simply not there ([SyncProfile.photoRemoved] false), the other device's photo
 * is kept, so saving a name on a new device never wipes the photo everywhere. Only an explicit
 * removal, or a file from before removal was stated, takes the photo away.
 */
fun mergeProfile(local: SyncProfile?, remote: SyncProfile?): SyncProfile? = when {
    remote == null -> local
    // Nothing worth carrying from the other side is not a profile.
    local == null -> remote.takeIf { it.edited || it.photo.isNotEmpty() }
    remote.updatedAt > local.updatedAt -> remote.withPhotoOf(local)
    else -> local.withPhotoOf(remote)
}

/** This profile's words with [other]'s photo, unless this profile removed its own. */
private fun SyncProfile.withPhotoOf(other: SyncProfile?): SyncProfile {
    if (photo.isNotEmpty() || photoHash.isNotEmpty()) return this
    // False: no photo was ever saved here, so the other device's photo stays. Null: the file was
    // written before removal was stated, and no photo then meant removed, as it still does.
    if (photoRemoved != false) return this
    if (other == null || other.photo.isEmpty()) return this
    return copy(photo = other.photo, photoHash = other.photoHash)
}

/** Joins two libraries as [mergeSync] says. */
fun mergeLibraries(
    local: LibraryBackup,
    remote: LibraryBackup,
    base: LibraryBackup? = null,
    held: Set<String>? = null,
): LibraryBackup {
    @Suppress("NAME_SHADOWING")
    val local = local.withOneRecordPerFile()
    @Suppress("NAME_SHADOWING")
    val remote = separateClashingNotebooks(local, remote.withOneRecordPerFile(), base)
    val agreedBooks = base?.withOneRecordPerFile()?.books.orEmpty()
    val agreedByFile = agreedBooks.associateBy { it.key.file }
    val agreedById = agreedBooks.associateBy { it.id }
    val theirsOf = pairBooks(local.books, remote.books)
    val shared = theirsOf.values.mapTo(HashSet()) { it.key.file }
    val books = local.books.map { mine ->
        val theirs = theirsOf[mine.id] ?: return@map mine
        val old = (agreedByFile[mine.key.file] ?: agreedById[mine.id])?.takeIf { held == null || mine.id in held }
        if (old == null) joinBooks(mine, theirs) else mergeBook(mine, theirs, old)
    } + remote.books.filter { it.key.file !in shared }

    val localNotebooks = local.studyNotebooks.associateBy { it.id }
    val remoteNotebooks = remote.studyNotebooks.associateBy { it.id }
    fun remoteChangedLater(notebookId: String) =
        (remoteNotebooks[notebookId]?.updatedAt ?: Long.MIN_VALUE) > (localNotebooks[notebookId]?.updatedAt ?: Long.MIN_VALUE)
    val notebooks = mergeKeyed(
        base = base?.studyNotebooks?.associateBy { it.id },
        local = localNotebooks,
        remote = remoteNotebooks,
        same = ::sameNotebook,
    ) { mine, theirs -> theirs.updatedAt > mine.updatedAt }.mapValues { (id, won) ->
        if (won.bookKey != null) won else localNotebooks[id]?.takeIf { it.bookKey != null }.or(remoteNotebooks[id])
            ?.let { won.copy(bookId = it.bookId, bookKey = it.bookKey) } ?: won
    }
    val localEntries = local.studyEntries.associateBy { it.id }
    val remoteEntries = remote.studyEntries.associateBy { it.id }
    val entries = mergeKeyed(
        base = base?.studyEntries?.associateBy { it.id },
        local = localEntries,
        remote = remoteEntries,
        same = ::sameEntry,
    ) { _, theirs -> remoteChangedLater(theirs.notebookId) }.values.filter { it.notebookId in notebooks }.map { won ->
        // A device without the book does not know what the entry is about; the one that has it does.
        if (won.bookKey != null) won else localEntries[won.id]?.takeIf { it.bookKey != null }.or(remoteEntries[won.id])
            ?.let { won.copy(bookId = it.bookId, bookKey = it.bookKey) } ?: won
    }
    val pages = mergeKeyed(
        base = base?.studyPages?.associateBy { it.notebookId to it.page },
        local = local.studyPages.associateBy { it.notebookId to it.page },
        remote = remote.studyPages.associateBy { it.notebookId to it.page },
    ) { _, theirs -> remoteChangedLater(theirs.notebookId) }.values.filter { it.notebookId in notebooks }
    return LibraryBackup(
        shelves = mergeShelfNames(local.shelves, remote.shelves, base?.shelves.orEmpty(), books),
        books = withIdsOfTheirOwn(books),
        studyNotebooks = notebooks.values.toList(),
        studyEntries = entries,
        studyPages = pages,
    )
}

/**
 * The shelves of both devices. One of [agreed] that either no longer has was removed or renamed there
 * and is left out, unless a book of [books] still stands on it.
 */
private fun mergeShelfNames(local: List<String>, remote: List<String>, agreed: List<String>, books: List<BackupBook>): List<String> {
    val old = agreed.shelfKeys()
    val here = local.shelfKeys()
    val there = remote.shelfKeys()
    val used = books.flatMapTo(HashSet()) { book -> book.onShelves.map(::shelfKey) }
    return (local + remote).distinctBy(::shelfKey).filter { name ->
        val shelf = shelfKey(name)
        shelf !in old || shelf in used || (shelf in here && shelf in there)
    }
}

/** The other side's record of each of [local], by the id of the book here: of the same file, or else of the same id. */
private fun pairBooks(local: List<BackupBook>, remote: List<BackupBook>): Map<String, BackupBook> {
    val byFile = remote.associateBy { it.key.file }
    val pairs = HashMap<String, BackupBook>()
    for (mine in local) byFile[mine.key.file]?.let { pairs[mine.id] = it }
    // A file renamed or written to since the last sync keeps its id, and is the same book.
    val taken = pairs.values.mapTo(HashSet()) { it.key.file }
    val byId = remote.filter { it.key.file !in taken }.associateBy { it.id }
    for (mine in local) {
        if (mine.id in pairs) continue
        byId[mine.id]?.takeIf { it.key.format == mine.key.format }?.let { pairs[mine.id] = it }
    }
    return pairs
}

/** One book as both devices have it, given [old], what they agreed on last; see [mergeSync]. */
private fun mergeBook(mine: BackupBook, theirs: BackupBook, old: BackupBook): BackupBook {
    val remoteLater = (theirs.opened ?: 0L) > (mine.opened ?: 0L)
    val placeFromTheirs = theirsWin(old.place, mine.place, theirs.place, placedLater(mine, theirs))
    val (won, lost) = if (placeFromTheirs) theirs to mine else mine to theirs
    val agreed = old.attachments.associateBy { it.kind to it.slot }
    val here = mine.attachments.associateBy { it.kind to it.slot }
    val there = theirs.attachments.associateBy { it.kind to it.slot }
    val attachments = mergeKeyed(agreed, here, there) { _, _ -> remoteLater }.map { (slot, taken) ->
        // Both made something in a slot that was empty when they last agreed: neither replaces the other.
        val ours = here[slot]
        val other = there[slot]
        if (slot in agreed || ours == null || other == null) taken else joinAttachments(ours, other, remoteLater)
    }
    return mergeShelves(mine, theirs, old).copy(
        progress = won.progress ?: lost.progress,
        location = won.location ?: lost.location,
        opened = won.opened ?: lost.opened,
        attachments = attachments,
        placedAt = won.placedAt ?: lost.placedAt,
    )
}

/**
 * The books with no id given twice, which would make the file unreadable on every device. Two may
 * come to share one when a file was renamed and another took its name; the first keeps the id.
 */
private fun withIdsOfTheirOwn(books: List<BackupBook>): List<BackupBook> {
    val taken = HashSet<String>()
    if (books.all { taken.add(it.id) }) return books
    taken.clear()
    val all = books.mapTo(HashSet()) { it.id }
    return books.map { book ->
        if (taken.add(book.id)) return@map book
        var id = book.id
        while (id in all) id = nextId(id, book.key)
        all += id
        taken += id
        book.copy(id = id)
    }
}

/** An id of the same form, always the same for the same book, so that two devices come to the same one. */
private fun nextId(id: String, key: BackupBookKey): String {
    val text = "$id|${key.filename}|${key.format.name}|${key.size}|${key.title}|${key.author}"
    return (0 until 4).joinToString("") { part ->
        var hash = -0x340d631b7bdddcdbL + part
        for (ch in text) hash = (hash xor ch.code.toLong()) * 0x100000001b3L
        hash.toULong().toString(16).padStart(16, '0')
    }
}

private fun <V : Any> V?.or(other: V?): V? = this ?: other

private data class Place(val progress: Int?, val location: String?, val opened: Long?, val placedAt: Long?)

private val BackupBook.place get() = Place(progress, location, opened, placedAt)

private fun sameNotebook(a: BackupStudyNotebook, b: BackupStudyNotebook) =
    a.copy(bookId = null, bookKey = null) == b.copy(bookId = null, bookKey = null)

/** An entry's own content; which book it points to is written differently on each device. */
private fun sameEntry(a: BackupStudyEntry, b: BackupStudyEntry) =
    a.copy(bookId = null, bookKey = null) == b.copy(bookId = null, bookKey = null)

/**
 * Whether the other device's copy is taken where the two differ: the one that kept what both last
 * agreed on ([old]) gives way to the one that changed it; when both changed it, [otherwise] decides.
 */
private fun <V> theirsWin(old: V?, mine: V, theirs: V, otherwise: Boolean, same: (V, V) -> Boolean = { a, b -> a == b }): Boolean = when {
    same(mine, theirs) -> false
    old != null && same(old, mine) -> true
    old != null && same(old, theirs) -> false
    else -> otherwise
}

/**
 * Items kept on either side, keyed alike. Where both have one and they differ, the side that changed
 * it since [base] wins, and where both did, [remoteWins] picks. Where only one side has it, it stays
 * unless [base] had it, which means the other removed it.
 */
private fun <K, V> mergeKeyed(
    base: Map<K, V>?,
    local: Map<K, V>,
    remote: Map<K, V>,
    same: (V, V) -> Boolean = { a, b -> a == b },
    remoteWins: (mine: V, theirs: V) -> Boolean,
): Map<K, V> {
    val out = LinkedHashMap<K, V>()
    for (key in local.keys + remote.keys) {
        val mine = local[key]
        val theirs = remote[key]
        when {
            mine != null && theirs != null ->
                out[key] = if (theirsWin(base?.get(key), mine, theirs, remoteWins(mine, theirs), same)) theirs else mine
            base?.containsKey(key) == true -> Unit
            else -> out[key] = (mine ?: theirs)!!
        }
    }
    return out
}

/**
 * The other device's copy of a notebook moved to a name of its own where both devices hold a notebook
 * under one name that they never agreed on, and its pages or entries differ: the first notebook of a
 * new install has the same name on every device, and one must not be written over the other.
 */
private fun separateClashingNotebooks(local: LibraryBackup, remote: LibraryBackup, base: LibraryBackup?): LibraryBackup {
    val agreed = base?.studyNotebooks?.mapTo(HashSet()) { it.id }.orEmpty()
    val localIds = local.studyNotebooks.mapTo(HashSet()) { it.id }
    val localPages = local.studyPages.associateBy { it.notebookId to it.page }
    val localEntries = local.studyEntries.associateBy { it.id }
    val clashing = remote.studyNotebooks.map { it.id }.filter { id ->
        id in localIds && id !in agreed && (
            remote.studyPages.any { page -> page.notebookId == id && localPages[id to page.page]?.let { it != page } == true } ||
                remote.studyEntries.any { entry ->
                    entry.notebookId == id && localEntries[entry.id]?.let { !sameEntry(it, entry) } == true
                }
            )
    }
    if (clashing.isEmpty()) return remote
    val renamed = clashing.associateWith { "nb-${newSyncId()}" }
    return remote.copy(
        studyNotebooks = remote.studyNotebooks.map { nb -> renamed[nb.id]?.let { nb.copy(id = it) } ?: nb },
        studyEntries = remote.studyEntries.map { entry ->
            renamed[entry.notebookId]?.let { entry.copy(id = "entry-${newSyncId()}", notebookId = it) } ?: entry
        },
        studyPages = remote.studyPages.map { page -> renamed[page.notebookId]?.let { page.copy(notebookId = it) } ?: page },
    )
}

/** A name no other device will have made. */
fun newSyncId(): String = Random.nextBytes(12).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

/** What a library gains and loses when a sync is taken; see [syncChanges]. */
class SyncChanges(
    /** Books whose place reached is written: progress, location and when opened, where given. */
    val places: List<BackupBook>,
    val putAttachments: List<SyncAttachment>,
    val removeAttachments: List<SyncAttachment>,
    val putNotebooks: List<BackupStudyNotebook>,
    /** Notebooks that go to the bin, from which they can still be brought back. */
    val binNotebooks: List<String>,
    val putEntries: List<BackupStudyEntry>,
    val removeEntries: List<String>,
    val putPages: List<BackupStudyPage>,
    val removePages: List<BackupStudyPage>,
    /** Notebooks and entries that are as they were, but whose book the other device knows and this one did not. */
    val linkNotebooks: List<BackupStudyNotebook> = emptyList(),
    val linkEntries: List<BackupStudyEntry> = emptyList(),
    /** Shelves books are put on and taken from, by name; every other shelf of theirs stays. */
    val putOnShelves: List<SyncShelf> = emptyList(),
    val takeOffShelves: List<SyncShelf> = emptyList(),
    /** Shelves removed on another device. One that has a book on it when it is to go stays. */
    val removeShelves: List<String> = emptyList(),
) {
    /** The books whose marks, notes or ink change. */
    val touchedBooks: Set<BackupBookKey> get() = (putAttachments + removeAttachments).mapTo(HashSet()) { it.book.key }
    val touchesNotebooks: Boolean
        get() = putNotebooks.isNotEmpty() || binNotebooks.isNotEmpty() || putEntries.isNotEmpty() ||
            removeEntries.isNotEmpty() || putPages.isNotEmpty() || removePages.isNotEmpty()
}

/** A mark, note or page of ink in [book], as the sync state names them. */
class SyncAttachment(val book: BackupBook, val attachment: BackupAttachment)

/** The shelf named [shelf], for [book] as the sync state names it. */
class SyncShelf(val book: BackupBook, val shelf: String)

/**
 * What taking [merged] changes in a library that held [local] when the sync began and holds [current]
 * now. Whatever changed here while the sync was away is left as it is now; the next sync carries it.
 * Only what differs is written.
 */
fun syncChanges(local: LibraryBackup, current: LibraryBackup, merged: LibraryBackup): SyncChanges {
    val localBooks = local.books.associateBy { it.key.file }
    val currentBooks = current.books.associateBy { it.key.file }
    val places = ArrayList<BackupBook>()
    val putAttachments = ArrayList<SyncAttachment>()
    val removeAttachments = ArrayList<SyncAttachment>()
    val putOnShelves = ArrayList<SyncShelf>()
    val takeOffShelves = ArrayList<SyncShelf>()
    for (record in merged.books) {
        val before = localBooks[record.key.file]
        val present = currentBooks[record.key.file]
        // A book removed here while the sync was away is left alone.
        if (before != null && present == null) continue
        if (before?.place == present?.place && record.place != present?.place) places += record
        val stood = before?.onShelves.orEmpty().shelfKeys()
        val stands = present?.onShelves.orEmpty()
        val shelvesNow = stands.shelfKeys()
        val wantedShelves = record.onShelves.shelfKeys()
        record.onShelves.filter { shelfKey(it).let { shelf -> shelf !in shelvesNow && shelf !in stood } }
            .mapTo(putOnShelves) { SyncShelf(record, it) }
        if (record.shelves != null) stands.filter { shelfKey(it).let { shelf -> shelf !in wantedShelves && shelf in stood } }
            .mapTo(takeOffShelves) { SyncShelf(record, it) }
        val was = before?.attachments.orEmpty().associateBy { it.kind to it.slot }
        val has = present?.attachments.orEmpty().associateBy { it.kind to it.slot }
        val will = record.attachments.associateBy { it.kind to it.slot }
        for (slot in has.keys + will.keys) {
            val held = has[slot]
            if (was[slot] != held) continue
            val wanted = will[slot]
            when {
                wanted == held -> Unit
                wanted == null -> removeAttachments += SyncAttachment(record, held!!)
                else -> putAttachments += SyncAttachment(record, wanted)
            }
        }
    }

    val shelvesBefore = local.shelves.shelfKeys()
    val shelvesWanted = merged.shelves.shelfKeys()
    val keptNotebooks = merged.studyNotebooks.mapTo(HashSet()) { it.id }
    val notebooks = diff(
        local.studyNotebooks.associateBy { it.id },
        current.studyNotebooks.associateBy { it.id },
        merged.studyNotebooks.associateBy { it.id },
        ::sameNotebook,
    )
    val entries = diff(
        local.studyEntries.associateBy { it.id },
        current.studyEntries.associateBy { it.id },
        merged.studyEntries.associateBy { it.id },
        ::sameEntry,
    )
    val pages = diff(
        local.studyPages.associateBy { it.notebookId to it.page },
        current.studyPages.associateBy { it.notebookId to it.page },
        merged.studyPages.associateBy { it.notebookId to it.page },
    )
    return SyncChanges(
        places = places,
        putAttachments = putAttachments,
        removeAttachments = removeAttachments,
        putNotebooks = notebooks.put,
        binNotebooks = notebooks.remove.map { it.id },
        putEntries = entries.put,
        // The entries and pages of a notebook that went to the bin go with it.
        removeEntries = entries.remove.filter { it.notebookId in keptNotebooks }.map { it.id },
        putPages = pages.put,
        removePages = pages.remove.filter { it.notebookId in keptNotebooks },
        linkNotebooks = notebooks.alike.filter { (now, wanted) -> now.bookKey == null && wanted.bookKey != null }.map { it.second },
        linkEntries = entries.alike.filter { (now, wanted) -> now.bookKey == null && wanted.bookKey != null }.map { it.second },
        putOnShelves = putOnShelves,
        takeOffShelves = takeOffShelves,
        removeShelves = current.shelves.filter { shelfKey(it).let { shelf -> shelf in shelvesBefore && shelf !in shelvesWanted } },
    )
}

private class Diff<V>(val put: List<V>, val remove: List<V>, val alike: List<Pair<V, V>>)

private fun <K, V> diff(
    local: Map<K, V>,
    current: Map<K, V>,
    merged: Map<K, V>,
    same: (V, V) -> Boolean = { a, b -> a == b },
): Diff<V> {
    val put = ArrayList<V>()
    val remove = ArrayList<V>()
    val alike = ArrayList<Pair<V, V>>()
    for (key in current.keys + merged.keys) {
        val now = current[key]
        if (local[key] != now) continue
        val wanted = merged[key]
        when {
            wanted == null -> now?.let { remove += it }
            now != null && same(now, wanted) -> alike += now to wanted
            else -> put += wanted
        }
    }
    return Diff(put, remove, alike)
}

internal fun StringBuilder.appendQuoted(text: String) {
    append('"')
    for (ch in text) when {
        ch == '"' -> append("\\\"")
        ch == '\\' -> append("\\\\")
        ch == '\n' -> append("\\n")
        ch == '\r' -> append("\\r")
        ch == '\t' -> append("\\t")
        ch < ' ' -> append("\\u").append(ch.code.toString(16).padStart(4, '0'))
        else -> append(ch)
    }
    append('"')
}
