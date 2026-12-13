package io.github.zaryob.fumiha.prototype.data

private const val PACE_MIN_READ_MILLIS = 5 * 60_000L
private const val PACE_MIN_SHARE = 0.02
private const val PACE_MAX_BOOK_MILLIS = 200 * 3_600_000L

/**
 * How long the whole book takes at the pace this reader has kept in it so far: the time spent in
 * the book over the share of it they have seen. Null until five minutes and a fiftieth of the book
 * have been read, since a guess from less swings wildly, and for a pace no one reads at.
 */
fun bookReadingMillis(readMillis: Long, visitedSlots: Int, slots: Int): Long? {
    if (slots <= 0 || visitedSlots <= 0 || readMillis < PACE_MIN_READ_MILLIS) return null
    val share = visitedSlots.coerceAtMost(slots).toDouble() / slots
    if (share < PACE_MIN_SHARE) return null
    return (readMillis / share).toLong().takeIf { it in 1..PACE_MAX_BOOK_MILLIS }
}

/**
 * How many of a book's coverage slots the visited ones stand for. A PDF marks one slot a page, but
 * a reflowed book marks one slot for each screen shown, out of a fixed thousand, so a screen that
 * spans several slots leaves gaps behind it. Each visited slot is taken to reach to the next one
 * when that is no further than twice the usual step; past a longer gap, or at the end, it counts
 * for one usual step.
 */
fun coveredSlots(visited: IntArray, slots: Int): Int {
    if (visited.size < 2) return visited.size.coerceAtMost(slots.coerceAtLeast(0))
    val steps = IntArray(visited.size - 1) { visited[it + 1] - visited[it] }
    val usual = steps.sorted()[steps.size / 2].coerceAtLeast(1)
    val covered = steps.sumOf { if (it <= usual * 2) it else usual } + usual
    return covered.coerceIn(0, slots.coerceAtLeast(0))
}

/** Minutes left in a book [progress] percent read that takes [wholeMillis] from cover to cover. */
fun minutesLeftAt(wholeMillis: Long, progress: Int): Int =
    kotlin.math.ceil(wholeMillis * (100 - progress.coerceIn(0, 100)) / 100.0 / 60_000.0).toInt()

/** Minutes left in the book on the library's continue-reading row, once its pace is known. */
fun UiState.continueMinutesLeft(book: Int): Int? =
    (value("lib.leftMin") as? Number)?.toInt()?.takeIf { it > 0 && i("lib.leftBook", -1) == book }

private fun UiState.minutesFor(pages: Double): Int? {
    val whole = (value("r.paceMs") as? Number)?.toLong()?.takeIf { it > 0 } ?: return null
    val count = document.pages.takeIf { it > 0 } ?: return null
    return kotlin.math.ceil(whole * (pages / count).coerceIn(0.0, 1.0) / 60_000.0).toInt()
}

/** Minutes of reading left in the book from [page], counting half of the page in view; null without a pace. */
fun UiState.minutesLeftInBook(page: Int = i("r.page")): Int? =
    minutesFor(document.pages - page + 0.5)

/** Minutes left in the chapter [page] is in; null without a pace or without chapters. */
fun UiState.minutesLeftInChapter(page: Int = i("r.page")): Int? {
    val chapters = document.chapters
    if (chapters.isEmpty()) return null
    val index = chapters.indexOfLast { it.page <= page }.coerceAtLeast(0)
    val end = (chapters.getOrNull(index + 1)?.page ?: (document.pages + 1)) - 1
    return minutesFor(end - page + 0.5)
}
