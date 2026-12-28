package io.github.zaryob.fumiha.library

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.CoverPile
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalCloth
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.core.ui.LocalMotion
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.OpenBookRow
import io.github.zaryob.fumiha.core.ui.OpenBooksHead
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.bookCloth
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.core.ui.clearOfHomeBar
import io.github.zaryob.fumiha.core.ui.coverPileWidth
import io.github.zaryob.fumiha.core.ui.pressTone
import io.github.zaryob.fumiha.core.ui.risenEdge
import io.github.zaryob.fumiha.core.ui.wayColour
import io.github.zaryob.fumiha.core.ui.waysStack
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.core.ui.eInkCell
import io.github.zaryob.fumiha.core.ui.eInkListRow
import io.github.zaryob.fumiha.core.ui.tr
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import io.github.zaryob.fumiha.library.resources.*
import io.github.zaryob.fumiha.notebook.StudyNotebookView
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.openBooks
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/*
 * The books kept open, in a phone's library: the strip they stand on side by side, the word that
 * says how many there are, and the list that word opens.
 */

/** How much of the next open book shows beside the one in front. */
private val StripPeek = 44.dp

/** Which open book stands in front. The strip begins again at the book read last whenever that is another one. */
@Composable
internal fun rememberStripPlace(books: List<DemoBook>): PagerState {
    val place = rememberPagerState { books.size }
    val first = books.firstOrNull()?.id
    LaunchedEffect(first) { if (place.currentPage != 0) place.scrollToPage(0) }
    return place
}

/** The book a sideways stroke of [moved] brings to the front, where the strip does not follow the finger; the one in [front] stays when it is short. */
internal fun stripStep(front: Int, count: Int, moved: Float, least: Float, rightToLeft: Boolean): Int {
    if (moved > -least && moved < least) return front
    val onward = (moved < 0) != rightToLeft
    return (front + if (onward) 1 else -1).coerceIn(0, (count - 1).coerceAtLeast(0))
}

/**
 * The open books side by side, each on its own cloth, with the edge of the next one showing. A
 * touch on what shows of another brings it to the front; [card] draws one book. On e-ink the strip
 * goes from book to book at once, without following the finger.
 */
@Composable
internal fun PhoneOpenStrip(books: List<DemoBook>, place: PagerState, modifier: Modifier, peek: Dp = StripPeek, card: @Composable (DemoBook) -> Unit) {
    val only = books.singleOrNull()
    if (only != null) return Box(modifier) { card(only) }
    val front = place.currentPage.coerceIn(books.indices)
    val scope = rememberCoroutineScope()
    val moves = LocalMotion.current
    val still = LocalEInk.current
    val rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    val bring: (Int) -> Unit = { index -> scope.launch { if (moves) place.animateScrollToPage(index) else place.scrollToPage(index) } }
    val stroke = if (!still) Modifier else Modifier.pointerInput(books.size, rightToLeft) {
        var moved = 0f
        detectHorizontalDragGestures(
            onDragStart = { moved = 0f },
            onDragEnd = {
                val next = stripStep(place.currentPage, books.size, moved, 32.dp.toPx(), rightToLeft)
                if (next != place.currentPage) bring(next)
            },
        ) { change, by ->
            change.consume()
            moved += by
        }
    }
    // The cloth in front lies under the whole strip, so that it goes on beside an iPhone's camera.
    val cloth = bookCloth(books[front].id)
    HorizontalPager(
        place, modifier.wovenCloth(cloth.color, cloth.words).testTag("home-open-strip").then(stroke),
        pageSize = object : PageSize {
            override fun Density.calculateMainAxisPageSize(availableSpace: Int, pageSpacing: Int): Int = (availableSpace - peek.roundToPx()).coerceAtLeast(1)
        },
        userScrollEnabled = !still, key = { index -> books.getOrNull(index)?.id ?: -1 - index },
    ) { index ->
        val book = books.getOrNull(index) ?: return@HorizontalPager
        Box(Modifier.fillMaxWidth()) {
            card(book)
            // What shows of a book that is not in front is one thing to touch, whatever of it that is.
            if (index != front) {
                val forward = stringResource(Res.string.phone_lib_open_bring, book.t)
                Box(Modifier.matchParentSize().semantics { contentDescription = forward }
                    .clickable(interactionSource = null, indication = pressTone(), role = Role.Button) { bring(index) })
            }
        }
    }
}

/** How many books are open, and the way to their list. */
@Composable
internal fun PhoneOpenWord(count: Int, side: Int = 10) {
    val about = pluralStringResource(Res.plurals.phone_lib_open_about, count, count)
    Box(
        Modifier.height(48.dp).testTag("home-open").semantics { contentDescription = about }.eInkAlone().action("sheet:open", role = Role.Button).padding(horizontal = side.dp),
        contentAlignment = Alignment.Center,
    ) { PhoneOpensWord(stringResource(Res.string.phone_lib_open_count, count), FontWeight.Bold) }
}

/** The open books as a list: a touch opens one where it was left, its cross closes it and leaves it in the library. */
@Composable
internal fun PhoneOpenRows(state: UiState) {
    val books = state.openBooks()
    val eInk = LocalEInk.current
    books.forEachIndexed { index, book ->
        val shut = stringResource(Res.string.phone_lib_open_shut, book.t)
        MirroredRow(Modifier.fillMaxWidth().heightIn(min = 66.dp).then(if (index == books.lastIndex) Modifier else Modifier.bottomRule(1.dp, Hairline))
            .then(if (eInk) Modifier.eInkListRow(chosen = false, last = index == books.lastIndex).height(IntrinsicSize.Min) else Modifier.padding(end = 8.dp))) {
            MirroredRow(
                Modifier.weight(1f).then(if (eInk) Modifier.fillMaxHeight().eInkCell(paper = null) else Modifier).testTag("open-book-${book.id}")
                    .clickable(interactionSource = null, indication = pressTone(), role = Role.Button, onClick = phoneOpening(book, state.color, "list"))
                    .padding(start = 20.dp, top = 8.dp, end = 4.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                BookCover(book, state.color, with(BookOpening) { Modifier.size(34.dp, 48.dp).coverPlace(book.id, "list") }, tiny = true, padding = 3.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    PhoneLibText(book.t, 16, 21, FontWeight.SemiBold, maxLines = 2)
                    PhoneLibText(openWords(state, book), 13, 18, FontWeight.Normal, maxLines = 1)
                }
            }
            // The whole end of the row shuts the book on e-ink, so that a finger meant for the book does not.
            if (eInk) Box(
                Modifier.width(76.dp).fillMaxHeight().eInkCell(paper = null).testTag("open-book-shut-${book.id}").semantics { contentDescription = shut }
                    .action("tabclose:${book.id}", role = Role.Button),
                contentAlignment = Alignment.Center,
            ) { PhoneLibText(tr("Kapat"), 15, 18, FontWeight.Bold, maxLines = 1) } else Box(
                Modifier.size(44.dp, 48.dp).testTag("open-book-shut-${book.id}").semantics { contentDescription = shut }.action("tabclose:${book.id}", role = Role.Button),
                contentAlignment = Alignment.Center,
            ) { Icon("close", Modifier.size(20.dp), Ink) }
        }
    }
}

/** What stands in the row under the book being read. */
internal enum class LibraryWays { None, Notebook, Books, Both }

/**
 * That row's contents: the last notebook, where the library shows covers, and in the [thin] form
 * the open books once there are several. A list of books has no notebook, so the open books stand alone there.
 */
internal fun libraryWays(thin: Boolean, open: Int, notebook: Boolean, covers: Boolean): LibraryWays {
    val books = thin && open > 1
    val written = covers && notebook
    return when {
        books && written -> LibraryWays.Both
        books -> LibraryWays.Books
        written -> LibraryWays.Notebook
        else -> LibraryWays.None
    }
}

private val PileCover = 20.4.dp
private val PileLap = 6.dp

/** The narrowest the notebook's half of the row may be: its cover and a short word of its name. */
private val NotebookLeast = 126.dp

/** The open books, and beside them the notebook last written in; one under the other where the words do not fit side by side. */
@Composable
internal fun PhoneWaysRow(state: UiState, open: List<DemoBook>, notebook: StudyNotebookView?) {
    val words = pluralStringResource(Res.plurals.phone_lib_open_books_count, open.size, open.size)
    val about = pluralStringResource(Res.plurals.phone_lib_open_about, open.size, open.size)
    val color = wayColour(LocalCloth.current, Paper, Ink)
    val style = TextStyle(fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
    val measurer = rememberTextMeasurer()
    val books: @Composable () -> Unit = {
        MirroredRow(
            Modifier.heightIn(min = 54.dp).testTag("home-open").semantics { contentDescription = about }.action("sheet:open", role = Role.Button)
                .padding(start = 18.dp, end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            CoverPile(open, PileCover, 28.8.dp, PileLap, Paper) { BookCover(it, state.color, Modifier.size(PileCover, 28.8.dp), tiny = true, padding = 2.dp, bare = true) }
            Text(words, color = color, style = style, maxLines = 1, softWrap = false)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stacked = notebook != null && with(LocalDensity.current) {
            val pile = coverPileWidth(open.size, PileCover, PileLap) + 41.dp
            waysStack(maxWidth.toPx(), pile.toPx() + measurer.measure(words, style, softWrap = false).size.width + 1.dp.toPx(), NotebookLeast.toPx())
        }
        if (notebook == null || stacked) Column {
            Box(Modifier.fillMaxWidth().bottomRule(1.dp, Hairline)) { books() }
            if (notebook != null) Box(Modifier.fillMaxWidth().bottomRule(1.dp, Hairline)) { NotebookWay(notebook, Modifier.fillMaxWidth(), start = 18) }
        } else MirroredRow(Modifier.fillMaxWidth().bottomRule(1.dp, Hairline)) {
            books()
            Box(Modifier.size(1.dp, 26.dp).background(Hairline))
            NotebookWay(notebook, Modifier.weight(1f), start = 14)
        }
    }
}

/** The same row on e-ink: two cells, the open books' one half of the row or as wide as its words, and one over the other where the notebook has no room beside it. */
@Composable
internal fun PhoneEInkWays(count: Int, notebook: StudyNotebookView?) {
    val words = pluralStringResource(Res.plurals.phone_lib_open_books_count, count, count)
    val about = pluralStringResource(Res.plurals.phone_lib_open_about, count, count)
    val style = TextStyle(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont)
    val measurer = rememberTextMeasurer()
    val books: @Composable (Modifier) -> Unit = { modifier ->
        MirroredRow(
            modifier.height(56.dp).testTag("home-open").semantics { contentDescription = about }.eInkCell().action("sheet:open", role = Role.Button)
                .padding(start = 18.dp, end = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Text(words, Modifier.weight(1f), color = Ink, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon("down", Modifier.size(22.dp), Ink)
        }
    }
    val written: @Composable (StudyNotebookView, Modifier) -> Unit = { last, modifier ->
        val spoken = stringResource(Res.string.lib_home_last_notebook) + ": " + last.title
        MirroredRow(
            modifier.height(56.dp).testTag("home-last-notebook").semantics { contentDescription = spoken }.eInkCell().action("noteOpen:${last.id}", role = Role.Button)
                .padding(start = 14.dp, end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PhoneNotebookCover(last, 26, 35)
            PhoneLibText(last.title, 15, 18, FontWeight.Bold, Modifier.weight(1f), maxLines = 1)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().bottomRule(1.dp, Ink)) {
        val room = maxWidth
        val needed = with(LocalDensity.current) { measurer.measure(words, style, softWrap = false).size.width.toDp() } + 60.dp
        when {
            notebook == null -> books(Modifier.fillMaxWidth())
            waysStack(room.value, needed.value, NotebookLeast.value) -> Column {
                books(Modifier.fillMaxWidth())
                written(notebook, Modifier.fillMaxWidth())
            }
            else -> MirroredRow(Modifier.fillMaxWidth()) {
                books(Modifier.width(maxOf(room / 2, needed)))
                written(notebook, Modifier.weight(1f))
            }
        }
    }
}

/** The notebook last written in: its cover and its name. That it is the last one is said to those who hear the screen. */
@Composable
private fun NotebookWay(notebook: StudyNotebookView, modifier: Modifier, start: Int) {
    val about = stringResource(Res.string.lib_home_last_notebook) + ": " + notebook.title
    MirroredRow(
        modifier.heightIn(min = 54.dp).testTag("home-last-notebook").semantics { contentDescription = about }
            .action("noteOpen:${notebook.id}", role = Role.Button).padding(start = start.dp, end = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PhoneNotebookCover(notebook, 26, 35)
        PhoneLibText(notebook.title, 15, 18, FontWeight.SemiBold, Modifier.weight(1f), maxLines = 2)
    }
}

/** The list of the open books in its thin form: the same as the one inside a book. */
@Composable
internal fun PhoneThinOpenSheet(state: UiState, close: String, modifier: Modifier) =
    Column(modifier.fillMaxWidth().risenEdge().background(Paper).clearOfHomeBar().testTag("phone-sheet")) {
        OpenBooksHead(stringResource(Res.string.phone_lib_open_books), stringResource(Res.string.phone_lib_open_kept), close, "phone-close")
        Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())) {
            val books = state.openBooks()
            books.forEachIndexed { index, book ->
                OpenBookRow(
                    book.t, openWords(state, book), here = false, last = index == books.lastIndex,
                    touch = Modifier.testTag("open-book-${book.id}")
                        .clickable(interactionSource = null, indication = pressTone(), role = Role.Button, onClick = phoneOpening(book, state.color, "list")),
                    shutLabel = stringResource(Res.string.phone_lib_open_shut, book.t), shutAction = "tabclose:${book.id}", shutTag = "open-book-shut-${book.id}",
                ) { BookCover(book, state.color, with(BookOpening) { Modifier.size(34.dp, 48.dp).coverPlace(book.id, "list") }, tiny = true, padding = 3.dp) }
            }
        }
    }
