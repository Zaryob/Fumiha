package io.github.zaryob.fumiha.data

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
) {
    fun toJson(): String = buildString {
        append("{\"version\":").append(SYNC_VERSION)
        append(",\"settingsAt\":").append(settingsAt)
        append(",\"settings\":{")
        settings.entries.sortedBy { it.key }.forEachIndexed { index, (key, value) ->
            if (index > 0) append(',')
            appendQuoted(key)
            append(':')
            appendQuoted(value)
        }
        append("},\"library\":")
        append(library.toJson())
        append('}')
    }

    companion object {
        const val SYNC_VERSION = 1

        /** Reads a state another device wrote; null when it is not one, or is from a form not yet known. */
        fun fromJson(raw: String): SyncState? = runCatching {
            val fields = parseRecord(raw) as Map<*, *>
            val version = (fields["version"] as? Number)?.toInt() ?: return null
            if (version !in 1..SYNC_VERSION) return null
            val start = raw.indexOf("\"library\":")
            require(start >= 0)
            // The library keeps its own form; it is read by its own reader from where it begins.
            val library = LibraryBackup.fromJson(raw.substring(start + "\"library\":".length, raw.lastIndexOf('}')))
            SyncState(
                library = library,
                settings = (fields["settings"] as? Map<*, *>).orEmpty().entries
                    .mapNotNull { (key, value) -> (key as? String)?.let { k -> (value as? String)?.let { k to it } } }.toMap(),
                settingsAt = (fields["settingsAt"] as? Number)?.toLong() ?: 0L,
            )
        }.getOrNull()
    }
}

/**
 * Two devices' states made one, given [base], the state both agreed on at their last sync (null on
 * the first). Settings come whole from the device that changed them last. A book is the same book on
 * both when its name, format, size, title and author agree: the place reached comes from the device
 * that opened it last, and its marks and notes from both, the last opener's where both changed one.
 * A notebook comes from the device that changed it last, with its pages and entries.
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
    )
}

fun mergeLibraries(local: LibraryBackup, remote: LibraryBackup, base: LibraryBackup? = null): LibraryBackup {
    val baseBooks = base?.books?.associateBy { it.key }
    val localBooks = local.books.associateBy { it.key }
    val remoteBooks = remote.books.associateBy { it.key }
    val books = (localBooks.keys + remoteBooks.keys).map { key ->
        val mine = localBooks[key]
        val theirs = remoteBooks[key]
        if (mine == null || theirs == null) return@map (mine ?: theirs)!!
        val remoteLater = (theirs.opened ?: 0L) > (mine.opened ?: 0L)
        val (later, earlier) = if (remoteLater) theirs to mine else mine to theirs
        val attachments = mergeKeyed(
            base = baseBooks?.let { books -> books[key]?.attachments.orEmpty().associateBy { it.kind to it.slot } },
            local = mine.attachments.associateBy { it.kind to it.slot },
            remote = theirs.attachments.associateBy { it.kind to it.slot },
        ) { _, _ -> remoteLater }
        mine.copy(
            shelf = mine.shelf ?: theirs.shelf,
            progress = later.progress ?: earlier.progress,
            location = later.location ?: earlier.location,
            opened = later.opened ?: earlier.opened,
            attachments = attachments.values.toList(),
        )
    }

    val notebooks = mergeKeyed(
        base = base?.studyNotebooks?.associateBy { it.id },
        local = local.studyNotebooks.associateBy { it.id },
        remote = remote.studyNotebooks.associateBy { it.id },
    ) { mine, theirs -> theirs.updatedAt > mine.updatedAt }
    // A notebook's pages and entries follow the copy of the notebook that stands.
    val remoteNotebook = notebooks.filter { (id, nb) -> remote.studyNotebooks.any { it.id == id && it == nb } && local.studyNotebooks.none { it.id == id && it == nb } }.keys
    val entries = mergeKeyed(
        base = base?.studyEntries?.associateBy { it.id },
        local = local.studyEntries.associateBy { it.id },
        remote = remote.studyEntries.associateBy { it.id },
    ) { _, theirs -> theirs.notebookId in remoteNotebook }.values.filter { it.notebookId in notebooks }
    val pages = mergeKeyed(
        base = base?.studyPages?.associateBy { it.notebookId to it.page },
        local = local.studyPages.associateBy { it.notebookId to it.page },
        remote = remote.studyPages.associateBy { it.notebookId to it.page },
    ) { _, theirs -> theirs.notebookId in remoteNotebook }.values.filter { it.notebookId in notebooks }
    return LibraryBackup(
        shelves = (local.shelves + remote.shelves).distinct(),
        books = books,
        studyNotebooks = notebooks.values.toList(),
        studyEntries = entries,
        studyPages = pages,
    )
}

/**
 * Items kept on either side, keyed alike. Where both have one and they differ, [remoteWins] picks.
 * Where only one side has it, it stays unless [base] had it, which means the other removed it.
 */
private fun <K, V> mergeKeyed(
    base: Map<K, V>?,
    local: Map<K, V>,
    remote: Map<K, V>,
    remoteWins: (mine: V, theirs: V) -> Boolean,
): Map<K, V> {
    val out = LinkedHashMap<K, V>()
    for (key in local.keys + remote.keys) {
        val mine = local[key]
        val theirs = remote[key]
        when {
            mine != null && theirs != null -> out[key] = if (mine != theirs && remoteWins(mine, theirs)) theirs else mine
            base?.containsKey(key) == true -> Unit
            else -> out[key] = (mine ?: theirs)!!
        }
    }
    return out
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
