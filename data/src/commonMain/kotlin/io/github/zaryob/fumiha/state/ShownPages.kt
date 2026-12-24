package io.github.zaryob.fumiha.state

/**
 * The page numbers a reader sees. They are the pages of the document, save where a chapter of a
 * flowing book is one page of it, as on iPhone: there the numbers are the book's positions, which
 * do not change with the type and are the same on every device. "r.pos.starts" then holds the
 * position each chapter begins at and "r.pos.total" how many there are. Only what is shown and
 * typed is counted so; a page that is kept or sent stays the document's own.
 */
val UiState.shownPages: Int get() = i("r.pos.total").takeIf { it > 0 } ?: document.pages

/** The number shown for where the reader is. */
val UiState.shownPage: Int get() {
    val page = i("r.page")
    val start = shownPageOf(page)
    if (i("r.pos.total") <= 0) return start
    val next = ints("r.pos.starts").getOrNull(page) ?: (shownPages + 1)
    // Just after a jump the place inside the chapter is still the last one's.
    return i("r.pos.at").takeIf { it in start until next } ?: start
}

/** The number shown for the document's [page], the first one of it where it holds several. */
fun UiState.shownPageOf(page: Int): Int =
    if (i("r.pos.total") <= 0) page else ints("r.pos.starts").getOrNull(page - 1)?.coerceIn(1, shownPages) ?: page

/** The number shown for an [item] of the list [kind], "marks" or "hits", which may lie inside a chapter. */
fun UiState.shownPageOf(item: ReaderResult, kind: String): Int =
    ((value("r.pos.$kind") as? Map<*, *>)?.get(item.id) as? Number)?.toInt() ?: shownPageOf(item.page)

/**
 * The bookmarks of the place shown. "r.bms" holds them by the numbers shown: the document's pages,
 * or a book's positions. "r.pos.here" has the ones that lie on the screen though it begins at
 * another number.
 */
val UiState.bookmarksHere: List<Int> get() {
    val shown = shownPage
    val onScreen = if (i("r.pos.total") > 0 && i("r.pos.at") == shown) ints("r.pos.here") else emptyList()
    return ints("r.bms").filter { it == shown || it in onScreen }
}

/** The document's page that holds the [shown] number. */
fun UiState.pageAtShown(shown: Int): Int =
    if (i("r.pos.total") <= 0) shown else ints("r.pos.starts").indexOfLast { it <= shown }.coerceAtLeast(0) + 1
