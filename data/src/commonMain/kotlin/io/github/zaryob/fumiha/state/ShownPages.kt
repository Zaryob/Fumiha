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
 * another number, and "r.pos.far" those of them in the screen's later half. They hold for the
 * number in "r.pos.at", or for the page in "r.pos.page" where the numbers are the document's pages.
 * Two pages of a fixed book standing across are both here.
 */
val UiState.bookmarksHere: List<Int> get() {
    val shown = shownPage
    val told = if (i("r.pos.total") > 0) i("r.pos.at") else i("r.pos.page")
    val onScreen = if (told == shown) ints("r.pos.here") else emptyList()
    val facing = if (pdfSpread()) listOf(shown + 1) else emptyList()
    return ints("r.bms").filter { it == shown || it in onScreen || it in facing }
}

/** Where the first words of the bookmarks' pages stand, by the numbers in "r.bms"; one kept without them is not there. */
const val BOOKMARK_WORDS = "r.bmWords"

/** The first words of the page the bookmark [number] is on; empty where they are not known. */
fun UiState.bookmarkWords(number: Int): String = (value(BOOKMARK_WORDS) as? Map<*, *>)?.get(number.toString())?.toString().orEmpty()

/** The document's page that holds the [shown] number. */
fun UiState.pageAtShown(shown: Int): Int =
    if (i("r.pos.total") <= 0) shown else ints("r.pos.starts").indexOfLast { it <= shown }.coerceAtLeast(0) + 1

/**
 * The pages of a flowing book as the person turns them. The positions above do not change with the
 * type and are what is kept and sent; between them one turn went from page 2 to page 4. "r.scr.starts"
 * holds the position each file of the book begins at, "r.scr.counts" the screens it is laid out in here
 * (see [BookScreens]) and "r.scr.file" the one being read. Without them the numbers are the positions.
 */
private val UiState.screens: List<Int>? get() =
    ints("r.scr.counts").takeIf { b("r.epub") && it.isNotEmpty() && it.size == ints("r.scr.starts").size }

/** How many pages the book is shown to have. */
val UiState.screenPages: Int get() = screens?.sum()?.coerceAtLeast(1) ?: shownPages

/** The page shown for where the reader is. */
val UiState.screenPage: Int get() {
    val counts = screens ?: return shownPage
    val file = i("r.scr.file")
    if (file !in counts.indices || i("r.parts") <= 0) return screenPageOf(shownPage)
    return counts.take(file).sum() + i("r.part").coerceIn(1, counts[file].coerceAtLeast(1))
}

/** The page shown for the place [number], a number as [shownPage] gives it. */
fun UiState.screenPageOf(number: Int): Int {
    val counts = screens ?: return number
    if (number == shownPage && i("r.parts") > 0 && i("r.scr.file") in counts.indices) return screenPage
    val starts = ints("r.scr.starts")
    val file = starts.indexOfLast { it <= number }.coerceAtLeast(0)
    val length = ((starts.getOrNull(file + 1) ?: (shownPages + 1)) - starts[file]).coerceAtLeast(1)
    val into = (number - starts[file]).coerceIn(0, length - 1) * counts[file] / length
    return (counts.take(file).sum() + into + 1).coerceIn(1, screenPages)
}

/**
 * The page the foot line offers to go back to after a jump, by the number it had on that line when
 * it was left; 0 where that number is not known or is the one shown now, and null while nothing is
 * offered.
 */
val UiState.returnOfferPage: Int? get() {
    if (!b("r.canReturn") || i("r.returnOffer") <= 0) return null
    return i("r.returnPage").takeIf { it != screenPage } ?: 0
}

/** Where the page shown as [page] is: the file, the screen of it from 0, and how many screens that has. */
fun UiState.placeOfScreen(page: Int): Triple<Int, Int, Int>? {
    val counts = screens ?: return null
    var left = page.coerceIn(1, screenPages) - 1
    for ((file, count) in counts.withIndex()) {
        if (left < count) return Triple(file, left, count)
        left -= count
    }
    return null
}
