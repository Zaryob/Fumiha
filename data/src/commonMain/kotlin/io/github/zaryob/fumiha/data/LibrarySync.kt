package io.github.zaryob.fumiha.data

import kotlin.random.Random

/**
 * What one device sends another through the reader's own cloud folder: the reading settings, the
 * place reached in each book, its marks and notes, and the notebooks. Books themselves, voices and
 * dictionaries stay on each device; a book is known only by its name, size and author.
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
        // The profile stands before the library: the reader above finds the library by its own
        // field name and reads everything before it as small fields.
        profile?.let {
            append(",\"profile\":")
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

/** What one sync does: the state this device and the cloud take, and whether the cloud copy is written. */
class SyncPlan(val merged: SyncState, val write: Boolean)

/**
 * One sync, decided before anything is written. [remotes] is the cloud copy's text, then any versions
 * of it the cloud kept side by side after two devices wrote at once; empty when there is no copy.
 * [base] is what this device kept from its last sync. Throws, and nothing is to be written, when any
 * of the cloud's texts cannot be read.
 */
@Throws(Exception::class)
fun planSync(local: SyncState, remotes: List<String>, base: String?): SyncPlan {
    if (remotes.isEmpty()) return SyncPlan(local.copy(generation = newSyncId()), write = true)
    val states = remotes.map { SyncState.read(it) }
    val first = states.first()
    // Versions written side by side are joined keeping everything; neither is taken to have removed anything.
    val remote = states.drop(1).fold(first) { joined, other -> mergeSync(joined, other).copy(generation = first.generation) }
    val agreed = base?.let { SyncState.fromJson(it) }?.takeIf { it.generation == remote.generation }
    val merged = mergeSync(local, remote, agreed)
    return SyncPlan(merged, write = states.size > 1 || merged != first)
}

/**
 * Two devices' states made one, given [base], the state both agreed on at their last sync (null on
 * the first). Settings come whole from the device that changed them last. A book is the same book on
 * both when its name, format, size, title and author agree.
 *
 * Where only one device changed something since [base], its change stands. Where both changed it,
 * the place reached and the marks come from the device that opened the book last, and a notebook,
 * its pages and entries from the device that changed the notebook last. A notebook both devices hold
 * under one name with nothing agreed on yet, and with pages or entries that differ, is kept twice
 * rather than one written over the other.
 *
 * What one device removed since [base] is removed from the result, even if the other changed it
 * meanwhile; without a base nothing is removed. Books themselves are never removed: each device keeps
 * its own, and a book only the other has is carried along for it.
 */
fun mergeSync(local: SyncState, remote: SyncState, base: SyncState? = null): SyncState {
    val settings = if (remote.settingsAt > local.settingsAt) remote.settings else local.settings
    return SyncState(
        mergeLibraries(local.library, remote.library, base?.library),
        settings,
        maxOf(local.settingsAt, remote.settingsAt),
        remote.generation,
        mergeProfile(local.profile, remote.profile),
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

fun mergeLibraries(local: LibraryBackup, remote: LibraryBackup, base: LibraryBackup? = null): LibraryBackup {
    @Suppress("NAME_SHADOWING")
    val remote = separateClashingNotebooks(local, remote, base)
    val baseBooks = base?.books?.associateBy { it.key }
    val localBooks = local.books.associateBy { it.key }
    val remoteBooks = remote.books.associateBy { it.key }
    val books = (localBooks.keys + remoteBooks.keys).map { key ->
        val mine = localBooks[key]
        val theirs = remoteBooks[key]
        if (mine == null || theirs == null) return@map (mine ?: theirs)!!
        val old = baseBooks?.get(key)
        val remoteLater = (theirs.opened ?: 0L) > (mine.opened ?: 0L)
        // Where both moved on, the place saved last stands; a book merely opened later does not take
        // the reader back. Places kept before their time was written fall back on the opening.
        val placedLater = mine.placedAt?.let { here -> theirs.placedAt?.let { there -> there > here } } ?: remoteLater
        val placeFromTheirs = theirsWin(old?.place, mine.place, theirs.place, placedLater)
        val (won, lost) = if (placeFromTheirs) theirs to mine else mine to theirs
        val attachments = mergeKeyed(
            base = baseBooks?.let { old?.attachments.orEmpty().associateBy { it.kind to it.slot } },
            local = mine.attachments.associateBy { it.kind to it.slot },
            remote = theirs.attachments.associateBy { it.kind to it.slot },
        ) { _, _ -> remoteLater }
        mine.copy(
            shelf = mine.shelf ?: theirs.shelf,
            progress = won.progress ?: lost.progress,
            location = won.location ?: lost.location,
            opened = won.opened ?: lost.opened,
            attachments = attachments.values.toList(),
            placedAt = won.placedAt ?: lost.placedAt,
        )
    }

    val localNotebooks = local.studyNotebooks.associateBy { it.id }
    val remoteNotebooks = remote.studyNotebooks.associateBy { it.id }
    fun remoteChangedLater(notebookId: String) =
        (remoteNotebooks[notebookId]?.updatedAt ?: Long.MIN_VALUE) > (localNotebooks[notebookId]?.updatedAt ?: Long.MIN_VALUE)
    val notebooks = mergeKeyed(
        base = base?.studyNotebooks?.associateBy { it.id },
        local = localNotebooks,
        remote = remoteNotebooks,
        same = { a, b -> a.copy(bookId = null) == b.copy(bookId = null) },
    ) { mine, theirs -> theirs.updatedAt > mine.updatedAt }
    val entries = mergeKeyed(
        base = base?.studyEntries?.associateBy { it.id },
        local = local.studyEntries.associateBy { it.id },
        remote = remote.studyEntries.associateBy { it.id },
        same = ::sameEntry,
    ) { _, theirs -> remoteChangedLater(theirs.notebookId) }.values.filter { it.notebookId in notebooks }
    val pages = mergeKeyed(
        base = base?.studyPages?.associateBy { it.notebookId to it.page },
        local = local.studyPages.associateBy { it.notebookId to it.page },
        remote = remote.studyPages.associateBy { it.notebookId to it.page },
    ) { _, theirs -> remoteChangedLater(theirs.notebookId) }.values.filter { it.notebookId in notebooks }
    return LibraryBackup(
        shelves = (local.shelves + remote.shelves).distinct(),
        books = books,
        studyNotebooks = notebooks.values.toList(),
        studyEntries = entries,
        studyPages = pages,
    )
}

private data class Place(val progress: Int?, val location: String?, val opened: Long?, val placedAt: Long?)

private val BackupBook.place get() = Place(progress, location, opened, placedAt)

/** An entry's own content; which book it points to is written differently on each device. */
private fun sameEntry(a: BackupStudyEntry, b: BackupStudyEntry) = a.copy(bookId = null) == b.copy(bookId = null)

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
) {
    /** The books whose marks, notes or ink change. */
    val touchedBooks: Set<BackupBookKey> get() = (putAttachments + removeAttachments).mapTo(HashSet()) { it.book.key }
    val touchesNotebooks: Boolean
        get() = putNotebooks.isNotEmpty() || binNotebooks.isNotEmpty() || putEntries.isNotEmpty() ||
            removeEntries.isNotEmpty() || putPages.isNotEmpty() || removePages.isNotEmpty()
}

/** A mark, note or page of ink in [book], as the sync state names them. */
class SyncAttachment(val book: BackupBook, val attachment: BackupAttachment)

/**
 * What taking [merged] changes in a library that held [local] when the sync began and holds [current]
 * now. Whatever changed here while the sync was away is left as it is now; the next sync carries it.
 * Only what differs is written.
 */
fun syncChanges(local: LibraryBackup, current: LibraryBackup, merged: LibraryBackup): SyncChanges {
    val localBooks = local.books.associateBy { it.key }
    val currentBooks = current.books.associateBy { it.key }
    val places = ArrayList<BackupBook>()
    val putAttachments = ArrayList<SyncAttachment>()
    val removeAttachments = ArrayList<SyncAttachment>()
    for (record in merged.books) {
        val before = localBooks[record.key]
        val present = currentBooks[record.key]
        // A book removed here while the sync was away is left alone.
        if (before != null && present == null) continue
        if (before?.place == present?.place && record.place != present?.place) places += record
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

    val keptNotebooks = merged.studyNotebooks.mapTo(HashSet()) { it.id }
    val notebooks = diff(
        local.studyNotebooks.associateBy { it.id },
        current.studyNotebooks.associateBy { it.id },
        merged.studyNotebooks.associateBy { it.id },
    )
    val entries = diff(
        local.studyEntries.associateBy { it.id },
        current.studyEntries.associateBy { it.id },
        merged.studyEntries.associateBy { it.id },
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
    )
}

private class Diff<V>(val put: List<V>, val remove: List<V>)

private fun <K, V> diff(local: Map<K, V>, current: Map<K, V>, merged: Map<K, V>): Diff<V> {
    val put = ArrayList<V>()
    val remove = ArrayList<V>()
    for (key in current.keys + merged.keys) {
        val now = current[key]
        if (local[key] != now) continue
        val wanted = merged[key]
        when {
            wanted == now -> Unit
            wanted == null -> remove += now!!
            else -> put += wanted
        }
    }
    return Diff(put, remove)
}

private fun StringBuilder.appendQuoted(text: String) {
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
