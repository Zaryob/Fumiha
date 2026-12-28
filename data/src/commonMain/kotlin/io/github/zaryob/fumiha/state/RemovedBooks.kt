package io.github.zaryob.fumiha.state

/** How long the offer to put removed books back stays, as long as the reader's own for a deleted mark. */
const val REMOVED_BOOKS_MS = 10_000L

/** The books taken out of the library last, while they can still be put back, and the tabs that were open then. */
data class RemovedBooks(val ids: List<Int>, val title: String, val tabs: List<Int>, val tabsUsed: List<Int>,
    /** The only book is the tour's sample book. */
    val sample: Boolean = false,
)

/** What the library offers to put back; null when nothing was removed a moment ago. */
fun UiState.removedBooks(): RemovedBooks? = value("lib.removed") as? RemovedBooks

/** The books [ids], as they are to be remembered while they are being removed. */
fun UiState.removing(ids: List<Int>): RemovedBooks =
    RemovedBooks(ids, books.firstOrNull { it.id == ids.firstOrNull() }?.t.orEmpty(), readerTabs(), ints("r.tabsUsed"),
        sample = books.singleOrNull { it.id in ids }?.sample == true)

/** The offer is taken: it goes, and the books that were open have their tabs again, beside any opened since. */
fun UiState.puttingBack(removed: RemovedBooks): UiState {
    val open = readerTabs()
    val used = ints("r.tabsUsed")
    val untouched = used == removed.tabsUsed.filter { it !in removed.ids }
    val (tabs, tabsUsed) = restoreReaderTabs(
        saved = removed.tabs.filter { it in removed.ids || it in open }, savedUsed = emptyList(), current = open,
        currentUsed = if (untouched) removed.tabsUsed else (removed.tabsUsed.filter { it in removed.ids } + used).distinct(),
        known = (removed.tabs + open).toSet(),
    )
    return update("lib.removed" to null, "r.tabs" to tabs, "r.tabsUsed" to tabsUsed)
}
