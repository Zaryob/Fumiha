package io.github.zaryob.fumiha.state

/**
 * What one touch on a shelf in "Rafa ekle" does: [books] go on [shelf], or come off it. Their other
 * shelves are not touched by it.
 */
data class ShelfTick(val shelf: Long, val books: List<Int>, val on: Boolean) {
    val action: String get() = "catalog:${if (on) "onShelf" else "offShelf"}:$shelf:${books.joinToString(",")}"
}

/** The touch an action of the catalogue, without its "catalog:", stands for; null when it is none. */
fun shelfTickOf(action: String): ShelfTick? {
    val parts = action.split(':')
    if (parts.size != 3 || parts[0] !in setOf("onShelf", "offShelf")) return null
    val books = parts[2].split(',').mapNotNull(String::toIntOrNull)
    return ShelfTick(parts[1].toLongOrNull() ?: return null, books.ifEmpty { return null }, parts[0] == "onShelf")
}

/** Whether every one of the [chosen] books stands on this shelf, which is when it is ticked. */
fun DemoShelf.holds(chosen: List<Int>): Boolean = chosen.isNotEmpty() && chosen.all { it in ids }

/**
 * The books just taken off a shelf by hand, while they can still be put back: the shelf by its
 * catalogue id, what it is called, and the books as the library numbers them. The books themselves
 * are not removed from the library, and stay on their other shelves.
 */
data class ShelfUndo(val shelf: Long, val name: String, val books: List<Int>)

/** What the shelf offers to put back; null when nothing was taken off it a moment ago. */
fun UiState.shelfUndo(): ShelfUndo? = value("lib.shelfUndo") as? ShelfUndo

/**
 * A touch on this shelf with [chosen] books picked. Not ticked, it takes those that are not on it yet.
 * Ticked, it lets go of those put on it since the list was opened, so that a touch taken back leaves the
 * shelf as it was; where there are none, of all. [before] are the books it held when the list was opened.
 */
fun DemoShelf.touched(chosen: List<Int>, before: Collection<Int>): ShelfTick? {
    val shelf = catalogId ?: return null
    if (chosen.isEmpty()) return null
    if (!holds(chosen)) return ShelfTick(shelf, chosen.filter { it !in ids }, on = true)
    return ShelfTick(shelf, chosen.filter { it !in before }.ifEmpty { chosen }, on = false)
}

/** The library as it is after [tick], shown at once while it is still being written down. */
fun UiState.ticked(tick: ShelfTick): UiState {
    val catalog = catalog ?: return this
    return copy(catalog = catalog.copy(shelves = catalog.shelves.map { shelf ->
        if (shelf.catalogId != tick.shelf) shelf
        else shelf.copy(ids = if (tick.on) (shelf.ids + tick.books).distinct() else shelf.ids - tick.books.toSet())
    }))
}

/**
 * The shelf that was open in [before] stays the open one where its place among the shelves changed: a
 * new name moves it, and a sync brings shelves and takes them away. One that is gone is left, with
 * the question about it.
 */
internal fun UiState.keepingShelfOf(before: UiState): UiState {
    val index = (before.value("lib.shelf") as? Number)?.toInt() ?: return this
    val open = before.catalog?.shelves?.getOrNull(index)?.catalogId ?: return this
    val now = shelves.indexOfFirst { it.catalogId == open }
    return when {
        now == index -> this
        now >= 0 -> update("lib.shelf" to now)
        s("sheet") in setOf("renameShelf", "deleteShelf") -> update("lib.shelf" to null, "lib.page" to 0, "sheet" to null)
        else -> update("lib.shelf" to null, "lib.page" to 0)
    }
}
