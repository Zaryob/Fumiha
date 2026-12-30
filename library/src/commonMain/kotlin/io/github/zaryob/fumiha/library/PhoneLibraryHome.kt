package io.github.zaryob.fumiha.library

import io.github.zaryob.fumiha.core.ui.drawsColour
import androidx.compose.ui.draw.clipToBounds
import io.github.zaryob.fumiha.core.ui.EInkHead
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.FootSheet
import io.github.zaryob.fumiha.core.ui.drawsColour
import io.github.zaryob.fumiha.core.ui.paleCloth
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Cloth
import io.github.zaryob.fumiha.core.ui.ClothSea
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkTertiary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.NotebookCoverArt
import io.github.zaryob.fumiha.core.ui.notebookCoverPlace
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.bookCloth
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.core.ui.clearOfHomeBar
import io.github.zaryob.fumiha.core.ui.pressTone
import io.github.zaryob.fumiha.core.ui.risenEdge
import io.github.zaryob.fumiha.core.ui.thinWays
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.core.ui.eInkTouchSize
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.core.ui.LocalScreenEdges
import io.github.zaryob.fumiha.library.resources.*
import io.github.zaryob.fumiha.state.CatalogFolder
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.StudyNotebookView
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.BookLeft
import io.github.zaryob.fumiha.state.leftInBook
import io.github.zaryob.fumiha.state.openBooks
import io.github.zaryob.fumiha.state.stripBooks
import io.github.zaryob.fumiha.state.defaultNotebookCover
import io.github.zaryob.fumiha.state.notebookCover
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The sheets of the library that a phone shows as pages of their own. */
private val phonePages = setOf("book", "home", "sort", "filter", "authors")

/** What stands open in the library: a shelf, a folder, or one of the lists it makes itself. */
internal fun UiState.inPart(): Boolean = s("lib.source", "all").let { source ->
    source == "favorites" || source == "recent" || (source == "shelves" && shelves.getOrNull(i("lib.shelf", -1)) != null) ||
        (source == "folders" && s("lib.dir").isNotEmpty())
}

/** The tab of the phone's bar that is lit now, or nothing where the page has no bar or a sheet lies over it. On an [opened] phone a shelf is only half of the page. */
internal fun UiState.phoneTab(opened: Boolean = false): String? = when (s("screen")) {
    "search" -> "search".takeUnless { librarySheetOpen() }
    "library" -> when {
        s("sheet") == "home" -> "more"
        librarySheetOpen() || b("lib.select") || inPart() && !opened -> null
        else -> "library"
    }
    else -> null
}

/** Where each list of the library was left, so that a book closed leads back to the same row. */
private object ShelfPlaces {
    private val places = mutableMapOf<String, LazyListState>()
    fun of(list: String): LazyListState = places.getOrPut(list) { LazyListState() }
    fun toTop() = listOf("all", "only", "list").forEach { places[it]?.requestScrollToItem(0) }

    /** The book being read when the library last had it on the screen. */
    var reading: Int? = null
}

/**
 * Whether the list goes to its head, where the book being read stands. It does when that book is
 * [now] another than it [was] when the library was last on the screen: the book just closed would be
 * out of sight above. Otherwise the list stays at row [index], [offset] into it, unless it lies at
 * its head as good as anyway.
 */
internal fun toHead(was: Int?, now: Int?, index: Int, offset: Int): Boolean =
    now != null && (now != was || index <= 1 && offset == 0)

/**
 * The book whose place is the head of the list: the one on the [band] over it, or without a band the
 * one [reading] where it is the [first] row, as it is in a list that begins with the book read last.
 */
internal fun headBook(band: Int?, reading: Int?, first: Int?): Int? = band ?: reading?.takeIf { it == first }

private fun LazyListState.toHead(was: Int?, now: Int?) = toHead(was, now, firstVisibleItemIndex, firstVisibleItemScrollOffset)

/** Remembers [now] as the book being read that the library shows, for when it is next on the screen. */
@Composable
internal fun RememberReading(state: UiState, now: Int?) {
    // A book being opened is the one read last at once, while the library may still lie under its cover.
    val here = state.s("screen") == "library"
    SideEffect { if (here && now != null) ShelfPlaces.reading = now }
}

/** Takes the library's own list back to the book being read. */
internal fun shelfToTop() = ShelfPlaces.toTop()

/** Where [list] was left. A phone turned over finds its place again, as both ways of holding it share it. */
internal fun shelfPlace(list: String): LazyListState = ShelfPlaces.of(list)

/** The library on a phone: one long page of books, and the pages its sheets have become. */
@Composable
internal fun PhoneLibrary(state: UiState, modifier: Modifier, supportedFormats: String) {
    val source = state.s("lib.source", "all")
    val dispatch = LocalDispatch.current
    val part = state.inPart()
    // A phone goes to a shelf or a folder straight from the choice of what to show, so the way back leads to all the books.
    val list = source in setOf("shelves", "folders") && !part
    if (list) LaunchedEffect(source) { dispatch("set:lib.source:all") }
    val sheet = state.s("sheet")
    val onSide = phoneLibraryOnSide()
    // Under a sheet the page on a phone on its side stays as wide as it was, with its bar beside it.
    val covered = onSide && state.librarySheetOpen()
    Box(modifier.fillMaxSize().background(Paper)) {
        when {
            sheet == "home" -> PhoneMorePage(state)
            sheet == "book" -> state.books.firstOrNull { it.id == state.i("lib.book") }?.let { PhoneBookPage(state, it) }
            sheet == "filter" -> PhoneFilterPage(state)
            sheet == "sort" -> PhoneSortPage(state)
            sheet == "authors" -> PhoneAuthorsPage(state)
            state.b("lib.select") -> PhoneChoosing(state)
            phoneLibraryOpened() -> PhoneFoldLibrary(state, supportedFormats) { PhonePart(state) }
            // Each shelf and folder is a page of its own, also where one is opened from another.
            part -> key(state.backPlace(BackLayout(phone = true))) { PhonePart(state) }
            onSide -> {
                Box(Modifier.fillMaxSize().then(if (covered) Modifier.besideHomeBar() else Modifier)) { PhoneSideShelf(state, supportedFormats) }
                if (covered) PhoneSideHomeBar("library", Modifier.align(homeBarEdge()))
            }
            else -> PhoneShelf(state, supportedFormats)
        }
        val said: @Composable () -> Unit = { PhoneMessage(state.s("msg")) }
        FootSheet(sheet !in phonePages && state.librarySheetOpen()) {
            LibrarySheet(state, itemCount = 0, modifier = Modifier.align(Alignment.BottomCenter), above = said)
        }
        if (sheet !in phonePages) {
            if (!state.librarySheetOpen()) Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                said()
                // While more books are being chosen, the deeds along the foot stay free.
                PhoneRemovedNotice(state, if (state.b("lib.select")) Modifier.clearOfHomeBar().padding(bottom = 60.dp) else Modifier)
            }
        } else if (sheet == "home") PhoneRemovedNotice(state, Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp))
    }
}

/** What has just happened, on a card over the foot of the page. */
@Composable
internal fun PhoneMessage(message: String) {
    if (message.isEmpty()) return
    val line = Accent
    MirroredRow(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp).risenEdge().background(Paper).border(1.dp, Hairline)
            .drawBehind { drawRect(line, size = Size(6.dp.toPx(), size.height)) }
            .padding(start = 16.dp, end = 16.dp, top = 17.dp, bottom = 17.dp).testTag("library-message"),
    ) { PhoneLibText(tr(message), 15, 20, FontWeight.Medium, Modifier.weight(1f)) }
}

/** What the library's first page has to show. */
internal class PhoneShelfContents(
    val books: List<DemoBook>, val covers: Boolean, val loading: Boolean,
    /** Nothing has ever been added: the page says how to begin. */
    val first: Boolean,
    /** What the filter leaves, in words; empty while none is set. */
    val filtered: String,
    /** The same without the names of the groups, as it is said on the strip over the books that are left. */
    val only: String,
    /** Every value that is set, by its group: what a filter that leaves no book is told by. */
    val set: List<Pair<String, String>> = emptyList(),
    /** Those with the names of their groups, as [filtered] has them. */
    val named: List<String> = emptyList(),
) {
    val nothingLeft: Boolean get() = books.isEmpty() && filtered.isNotEmpty()
}

@Composable
internal fun phoneShelf(state: UiState): PhoneShelfContents {
    val catalog = state.catalog
    val filters = filterGroups.flatMap { (group, label) -> state.strings("lib.f.$group").map { Triple(group, label, it) } }
    val named = filters.map { (group, label, value) -> tr(label) to if (group == "status") tr(statuses.getValue(value)) else value }
    val filtered = named.joinToString(" · ") { (label, value) -> "$label: $value" }
    val held = state.books.isNotEmpty() || state.elsewhereShown.isNotEmpty()
    val loading = catalog?.loading == true && !held
    val first = catalog != null && !catalog.hasSources && !held && !loading
    val covers = state.s("lib.view", "cover") == "cover"
    val books = remember(state) { state.filteredBooks() }
    return PhoneShelfContents(books, covers, loading, first, filtered, named.joinToString(", ") { it.second },
        filters.map { (group, _, value) -> group to value }, named.map { (label, value) -> "$label: $value" })
}

/** What a filter looks for, where that can be said in a few words: books at one [status], of one [format], or both. */
internal data class SoughtBooks(val status: String?, val format: String?)

/** The few words for a filter with these values [set]; null where it holds more than one of either, or anything else. */
internal fun soughtBooks(set: List<Pair<String, String>>): SoughtBooks? {
    val status = set.filter { it.first == "status" }
    val format = set.filter { it.first == "fmt" }
    if (set.isEmpty() || status.size > 1 || format.size > 1 || status.size + format.size != set.size) return null
    return SoughtBooks(status.singleOrNull()?.second, format.singleOrNull()?.second)
}

/** That there are no such books, in the words of the filter where it is a simple one. */
@Composable
private fun nothingFound(sought: SoughtBooks?): String {
    val format = sought?.format
    val (all, some) = when (sought?.status) {
        "new" -> Res.string.phone_lib_none_new to Res.string.phone_lib_none_new_of
        "reading" -> Res.string.phone_lib_none_reading to Res.string.phone_lib_none_reading_of
        "done" -> Res.string.phone_lib_none_done to Res.string.phone_lib_none_done_of
        else -> Res.string.phone_lib_no_match to Res.string.phone_lib_none_of
    }
    return if (format == null) stringResource(all) else stringResource(some, format)
}

/** [parts] in one sentence: commas between them, and a word before the last. */
@Composable
private fun inOneSentence(parts: List<String>): String =
    if (parts.size < 2) parts.joinToString() else stringResource(Res.string.phone_lib_and, parts.dropLast(1).joinToString(", "), parts.last())

/** The library's first page: the book being read, the last notebook, and all the other books. */
@Composable
private fun PhoneShelf(state: UiState, supportedFormats: String) {
    val shelf = phoneShelf(state)
    val books = shelf.books
    val covers = shelf.covers
    val filtered = shelf.filtered
    // The book being read stands over the covers and is not shown a second time among them.
    // While a filter is set the page is the books it leaves and nothing else, that one among them.
    val narrowed = filtered.isNotEmpty() && !shelf.nothingLeft && !shelf.loading && !shelf.first
    val sample = state.onlySample().takeIf { !narrowed }
    val open = state.openBooks()
    val strip = state.stripBooks()
    val place = rememberStripPlace(strip)
    val waysRow = libraryWays(thinWays() || LocalEInk.current, open.size, state.lastNotebook() != null, covers)
    val now = strip.firstOrNull().takeIf { covers && !narrowed }
    val shown = if (now == null) books else books.filter { it.id != now.id }
    // A list, or what a filter leaves, has no band: there the book being read is a row like the others.
    val reading = strip.firstOrNull()?.id
    val head = headBook(now?.id, reading, books.firstOrNull()?.id)
    Column(Modifier.fillMaxSize()) {
        val eInk = LocalEInk.current
        // On e-ink the open books stand in the row under the book being read, so the head is the name and one button.
        if (eInk) EInkHead(
            tr("Kitaplık"), phoneTitle(26, 32, FontWeight.ExtraBold), listOfNotNull(addButton(stringResource(Res.string.phone_lib_add_book)).takeIf { !shelf.first && !shelf.loading && !narrowed }),
            height = 60.dp, start = 18.dp, end = 16.dp, Modifier.testTag("home-top-bar"),
        ) else MirroredRow(Modifier.fillMaxWidth().height(60.dp).padding(start = 18.dp, end = 16.dp).testTag("home-top-bar")) {
            PhoneLibText(tr("Kitaplık"), 26, 32, FontWeight.ExtraBold, Modifier.weight(1f), maxLines = 1)
            if (open.size > 1 && !shelf.first && !shelf.loading && !narrowed && !thinWays()) PhoneOpenWord(open.size)
            if (!shelf.first && !shelf.loading && !narrowed) MirroredRow(
                Modifier.height(48.dp).testTag("home-add").action("sheet:add", role = Role.Button).padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon("plus", Modifier.size(20.dp), Ink)
                PhoneLibText(stringResource(Res.string.phone_lib_add_book), 15, 18, FontWeight.Bold, maxLines = 1)
            }
        }
        if (narrowed) PhoneOnlyStrip(shelf.only, books.size)
        when {
            shelf.loading -> PhoneLoading()
            shelf.first -> PhoneFirstBook(supportedFormats)
            shelf.nothingLeft -> PhoneNoMatch(shelf, Modifier.fillMaxSize())
            sample != null -> PhoneSampleShelf(state, sample)
            else -> BoxWithConstraints(Modifier.fillMaxSize()) {
                val across = coversAcross(maxWidth.value)
                val shelfList = ShelfPlaces.of(if (narrowed) "only" else if (covers) "all" else "list")
                // Settled before the list is laid out, so that its first frame is already in its place.
                val back = head != null && state.s("screen") == "library"
                remember(back, shelfList) {
                    if (back && Snapshot.withoutReadObservation { shelfList.toHead(ShelfPlaces.reading, head) }) shelfList.requestScrollToItem(0)
                }
                RememberReading(state, reading)
                // The book being read comes in above the row that was first, and a list holds on to the
                // row it shows: at its head the list goes up to the book, or it would stay out of sight.
                LaunchedEffect(head) {
                    if (head == null) return@LaunchedEffect
                    withFrameNanos { }
                    // On a page that stays on the screen nobody is moved from the row being looked at.
                    if (shelfList.toHead(was = head, now = head)) shelfList.scrollToItem(0)
                }
                Shelf(state, shown, if (covers) across else 1, { if (covers) PhoneCoverCell(it, state.color, Modifier) else PhoneBookRow(it, state.color) }) {
                    LazyColumn(Modifier.fillMaxSize(), state = shelfList, contentPadding = PaddingValues(bottom = 16.dp)) {
                        if (now != null) item("now") {
                            BandSpread(state, strip, place = place) { held, at, spot ->
                                if (held.size > 1) PhoneOpenStrip(held, at, Modifier.fillMaxWidth().height(186.dp)) {
                                    PhoneNow(it, state.color, openWords(state, it), stringResource(Res.string.phone_lib_continue), menu = true, title = 20, spot = spot)
                                } else held.first().let { PhoneNow(it, state.color, continueWords(state, it), stringResource(Res.string.phone_lib_continue), menu = true, spot = spot) }
                            }
                        }
                        if (narrowed) item("heading") {
                            Column(Modifier.padding(top = 14.dp)) { PhoneShelfNotes(state, "") }
                        } else {
                            when (waysRow) {
                                LibraryWays.None -> Unit
                                LibraryWays.Notebook -> item("notebook") { PhoneLastNotebook(state) }
                                LibraryWays.Books -> item("notebook") { if (eInk) PhoneEInkWays(open.size, null) else PhoneWaysRow(state, open, null) }
                                LibraryWays.Both -> item("notebook") { if (eInk) PhoneEInkWays(open.size, state.lastNotebook()) else PhoneWaysRow(state, open, state.lastNotebook()) }
                            }
                            item("heading") { PhoneShelfHeading(state, filtered, if (covers) 50 else 52) }
                        }
                        if (!covers) item("rule") { Spacer(Modifier.fillMaxWidth().height(1.dp).background(Hairline)) }
                        if (books.isEmpty()) item("none") {
                            PhoneLibText(stringResource(Res.string.lib_empty), 15, 22, FontWeight.Normal, Modifier.padding(horizontal = 18.dp, vertical = 16.dp))
                        }
                        if (covers) items(shown.chunked(across), key = { "row-${it.first().id}" }) { row ->
                            PhoneCoverRow(row, across, 16) { PhoneCoverCell(it, state.color, Modifier.weight(1f).onShelf(it)) }
                        } else items(shown, key = { it.id }) { Box(Modifier.onShelf(it)) { PhoneBookRow(it, state.color) } }
                    }
                }
            }
        }
    }
}

/** The filter lets no book through: what it is, and the way to be rid of it. */
@Composable
internal fun PhoneNoMatch(shelf: PhoneShelfContents, modifier: Modifier) = PhoneSaying(
    nothingFound(soughtBooks(shelf.set)), stringResource(Res.string.phone_lib_filter_on, inOneSentence(shelf.named)), modifier,
) { PhoneButton(stringResource(Res.string.phone_lib_filter_off), "clearf", Modifier.fillMaxWidth().padding(top = 10.dp), filled = true) }

/** Three covers across a phone; one a little wider, such as an unfolded cover screen, takes four. */
internal fun coversAcross(width: Float): Int = if (width < 520f) 3 else 4

/** How far the book being read is, and how long the rest of it takes. */
@Composable
internal fun continueWords(state: UiState, now: DemoBook): String =
    placeWords(now.positionLabel.ifBlank { bookProgress(now) }, state.leftInBook(now.id))

/** How far one of several open books is. A book of fixed pages says its page and nothing more. */
@Composable
internal fun openWords(state: UiState, book: DemoBook): String =
    placeWords(book.positionLabel.ifBlank { bookProgress(book) }, if (book.fixed) null else state.leftInBook(book.id))

@Composable
private fun placeWords(position: String, left: BookLeft?): String {
    if (left == null) return position
    val minutes = left.minutes
    return stringResource(
        Res.string.lib_continue_left, position,
        if (minutes < 60) stringResource(Res.string.lib_time_minutes, minutes)
        // A guess is told in round hours; the reader's own pace to the minute.
        else if (left.guess) stringResource(Res.string.lib_time_whole_hours, (minutes + 30) / 60)
        else stringResource(Res.string.lib_time_hours, minutes / 60, minutes % 60),
    )
}

/** What a button on a field of cloth is written in: the cloth's darker shade, or ink on the one cloth that is light. */
internal fun Cloth.buttonInk(): Color = if (words == Color.White) deep else words

/** What a touch on the book being read does: it opens, its cover growing from where it stands. */
@Composable
internal fun phoneOpening(book: DemoBook, color: Boolean, spot: String = ""): () -> Unit {
    val dispatch = LocalDispatch.current
    val images = LocalCatalogCovers.current
    return {
        BookOpening.start(book, color, images, spot)
        dispatch("open:${book.id}")
    }
}

/** One book on the cloth of its own cover: the cover, its name, how far it is read, and the way into it. */
@Composable
internal fun PhoneNow(book: DemoBook, color: Boolean, place: String, open: String, menu: Boolean = false, title: Int = 22, spot: String = "") {
    val cloth = bookCloth(book.id)
    val about = stringResource(Res.string.phone_lib_book_menu)
    val start = phoneOpening(book, color, spot)
    MirroredRow(
        Modifier.fillMaxWidth().height(186.dp).wovenCloth(cloth.color, cloth.words).testTag("home-continue")
            .clickable(interactionSource = null, indication = pressTone(), role = Role.Button, onClick = start)
            .padding(start = 20.dp, top = 20.dp, end = 8.dp, bottom = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        BookCover(book, color, with(BookOpening) { Modifier.size(104.dp, 146.dp).coverPlace(book.id, spot, cloth.color) })
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
            MirroredRow(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    // Three lines of a long name and the author under them just stand over the button.
                    PhoneLibText(book.t, title, title + 3, FontWeight.ExtraBold, color = cloth.words, maxLines = if (book.a.isBlank()) 3 else 2, spacing = -0.3)
                    if (book.a.isNotBlank()) PhoneLibText(book.a, 14, 18, FontWeight.Medium, color = cloth.words, maxLines = 1)
                }
                if (menu) Box(
                    Modifier.offset(y = (-10).dp).size(eInkTouchSize(44.dp)).semantics { contentDescription = about }.eInkAlone(ink = cloth.words, paper = null).action("info:${book.id}", role = Role.Button),
                    contentAlignment = Alignment.Center,
                ) { PhoneLibText("···", 20, 22, FontWeight.Bold, color = cloth.words) }
            }
            Column(Modifier.fillMaxWidth().padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                PhoneLibText(place, 14, 18, FontWeight.Bold, color = cloth.words, maxLines = 1)
                Box(
                    Modifier.fillMaxWidth().height(48.dp).background(Color.White).testTag("phone-open")
                        .clickable(interactionSource = null, indication = pressTone(), role = Role.Button, onClick = start),
                    contentAlignment = Alignment.Center,
                ) { PhoneLibText(open, if (menu) 17 else 16, 18, FontWeight.ExtraBold, color = cloth.buttonInk(), maxLines = 1) }
            }
        }
    }
}

internal fun UiState.lastNotebook(): StudyNotebookView? = studyNotebooks().let { all -> all.firstOrNull { it.id == s("notes.active") } ?: all.firstOrNull() }

/** The notebook last written in, in its own small cover. */
@Composable
internal fun PhoneLastNotebook(state: UiState) {
    val last = state.lastNotebook() ?: return
    PhoneNotebookRow(last, stringResource(Res.string.lib_home_last_notebook), "home-last-notebook")
}

/** A notebook as one row: its small cover, its name, and what it is at the end. */
@Composable
internal fun PhoneNotebookRow(notebook: StudyNotebookView, what: String, tag: String, side: Int = 18) {
    MirroredRow(
        Modifier.fillMaxWidth().height(54.dp).bottomRule(1.dp, Hairline).testTag(tag).action("noteOpen:${notebook.id}", role = Role.Button)
            .padding(horizontal = side.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PhoneNotebookCover(notebook, 26, 35)
        PhoneLibText(notebook.title, 15, 18, FontWeight.Bold, Modifier.weight(1f), maxLines = 1)
        if (LocalEInk.current) {
            PhoneLibText(what, 14, 18, FontWeight.Normal, maxLines = 1)
            Icon("right", Modifier.size(22.dp), Ink)
        } else PhoneLibText("$what ›", 14, 18, FontWeight.Normal, maxLines = 1)
    }
}

@Composable
internal fun PhoneNotebookCover(notebook: StudyNotebookView, width: Int, height: Int) {
    val cover = notebookCover(notebook.cover, notebook.id) ?: defaultNotebookCover(notebook.id)
    NotebookCoverArt("", cover.pattern, cover.color, Modifier.size(width.dp, height.dp).notebookCoverPlace(notebook.id))
}

/** What the filter leaves and how many books that is, with the way back to all of them. */
@Composable
private fun PhoneOnlyStrip(only: String, count: Int) = MirroredRow(
    Modifier.fillMaxWidth().height(52.dp).background(paleCloth(Accent)).padding(start = 18.dp, end = 6.dp).testTag("home-filtered"),
) {
    PhoneLibText(pluralStringResource(Res.plurals.phone_lib_only, count, only, count), 15, 18, FontWeight.Bold, Modifier.weight(1f), maxLines = 1)
    val line = Accent
    MirroredRow(Modifier.height(48.dp).action("clearf", role = Role.Button).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PhoneLibText(stringResource(Res.string.phone_lib_show_all), 15, 18, FontWeight.Bold, maxLines = 1, color = line)
        Icon("close", Modifier.size(18.dp), Ink)
    }
}

/** Over the books: what they are, the choice of what is shown, and what the filter leaves while it is set. */
@Composable
private fun PhoneShelfHeading(state: UiState, filtered: String, height: Int) {
    MirroredRow(Modifier.fillMaxWidth().height(height.dp).padding(start = 18.dp, end = 8.dp)) {
        PhoneLibText(stringResource(Res.string.lib_tab_books), 16, 18, FontWeight.Bold, Modifier.weight(1f), maxLines = 1)
        PhoneSourceWord(10)
    }
    PhoneShelfNotes(state, filtered)
}

/** The choice of what the library shows. */
@Composable
internal fun PhoneSourceWord(side: Int) {
    val all = stringResource(Res.string.lib_tab_all)
    Box(
        Modifier.height(48.dp).testTag("home-source").semantics { contentDescription = all }.eInkAlone().action("sheet:source", role = Role.Button)
            .padding(horizontal = if (LocalEInk.current) 14.dp else side.dp),
        contentAlignment = Alignment.Center,
    ) { PhoneOpensWord(all, FontWeight.SemiBold) }
}

/** What is being done to the library now, and what the filter leaves while it is set. */
@Composable
internal fun PhoneShelfNotes(state: UiState, filtered: String) = Column(Modifier.fillMaxWidth()) {
    // A library being read again and a voice being fetched are told of here, where they are seen without opening anything.
    val doing = listOf(
        if (state.catalog?.loading == true) stringResource(Res.string.phone_lib_loading) else "", state.s("lib.voiceStatus"),
    ).filter { it.isNotEmpty() }.joinToString(" · ")
    if (doing.isNotEmpty()) PhoneLibText(doing, 13, 18, FontWeight.Normal, Modifier.padding(start = 18.dp, end = 18.dp, bottom = 10.dp))
    if (filtered.isNotEmpty()) MirroredRow(Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp)) {
        PhoneLibText(filtered, 14, 18, FontWeight.Medium, Modifier.weight(1f), maxLines = 2)
        PhoneLibHeadWord(stringResource(Res.string.phone_lib_filter_off), "clearf")
    }
}

/** One row of covers, the last one filled up with empty places so that every cover keeps its width. */
@Composable
internal fun PhoneCoverRow(
    row: List<DemoBook>, across: Int, gap: Int, end: Int = 18, between: Float = 10.5f,
    cell: @Composable androidx.compose.foundation.layout.RowScope.(DemoBook) -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = end.dp, bottom = gap.dp), horizontalArrangement = Arrangement.spacedBy(between.dp)) {
        row.forEach { cell(it) }
        repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
    }
}

/** The filled part of a book's shelf progress bar: its cloth in colour, or full ink on black-and-white e-ink. */
internal fun shelfProgressColor(cloth: Color, ink: Color, drawsColour: Boolean): Color =
    if (drawsColour) cloth else ink

/**
 * A book on the shelf: its cover, how far it is read as a line in its own colour, its name and
 * author, and what can be done with it. On a [plain] page, a shelf or a folder, the line and the
 * author are left out. On a [low] screen the author gives way, so that a whole row with what is
 * under it stays in sight.
 */
@Composable
internal fun PhoneCoverCell(book: DemoBook, color: Boolean, modifier: Modifier, plain: Boolean = false, low: Boolean = false) {
    val dispatch = LocalDispatch.current
    val images = LocalCatalogCovers.current
    val about = stringResource(Res.string.phone_lib_book_menu)
    val more = if (book.elsewhere) "elsewhere:${book.id}" else "info:${book.id}"
    Column(modifier) {
        Column(
            Modifier.fillMaxWidth().combinedClickable(
                interactionSource = null, indication = pressTone(), role = Role.Button,
                onLongClick = { dispatch(more) },
                onClick = {
                    if (book.elsewhere) return@combinedClickable dispatch(more)
                    BookOpening.start(book, color, images)
                    dispatch("book:${book.id}")
                },
            ),
        ) {
            Box(Modifier.fillMaxWidth().aspectRatio(101f / 141f)) {
                BookCover(book, color, with(BookOpening) { Modifier.fillMaxSize().coverPlace(book.id).fadedIf(book.elsewhere) })
                if (book.elsewhere) ReadingStateTag(book, Modifier.align(Alignment.BottomStart).fillMaxWidth())
            }
            if (plain) Spacer(Modifier.height(7.dp)) else {
                val read = if (book.elsewhere) 0 else book.p.coerceIn(0, 100)
                val fill = shelfProgressColor(bookCloth(book.id).color, Ink, drawsColour)
                val track = Hairline
                Box(Modifier.padding(top = if (low) 8.dp else 9.dp, bottom = if (low) 6.dp else 7.dp).fillMaxWidth().height(4.dp).then(if (read > 0) Modifier.drawBehind {
                    drawRect(track)
                    // The first pages of a long book are less than a dot wide.
                    drawRect(fill, size = Size((size.width * read / 100f).coerceAtLeast(3.dp.toPx()), size.height))
                } else Modifier))
            }
            PhoneLibText(book.t, 14, if (low) 17 else 18, if (plain) FontWeight.SemiBold else FontWeight.Bold, Modifier.fillMaxWidth(), maxLines = 2, minLines = 2)
            if (!plain && !low) PhoneLibText(book.a.ifBlank { book.f }, 13, 16, FontWeight.Normal, Modifier.fillMaxWidth().padding(top = 3.dp), maxLines = 1)
        }
        MirroredRow(Modifier.fillMaxWidth().height(if (plain) 34.dp else if (low) 28.dp else 31.dp)) {
            val new = book.p == 0 && book.positionLabel.isBlank()
            PhoneLibText(book.positionLabel.ifBlank { bookProgress(book) }, 13, 16, FontWeight.SemiBold,
                Modifier.weight(1f).then(if (new) Modifier.putOnLast(book.id, TransformOrigin(0f, 0.5f)) else Modifier), maxLines = 1)
            Box(
                Modifier.offset(x = 8.dp).requiredSize(44.dp).semantics { contentDescription = about }.action(more, role = Role.Button),
                contentAlignment = Alignment.Center,
            ) { PhoneLibText("···", 20, 22, FontWeight.Bold) }
        }
    }
}

/** A book as one row of a list: its small cover, its name and author, and how far it is read. */
@Composable
internal fun PhoneBookRow(book: DemoBook, color: Boolean, found: Boolean = false) {
    val dispatch = LocalDispatch.current
    val images = LocalCatalogCovers.current
    val more = if (book.elsewhere) "elsewhere:${book.id}" else "info:${book.id}"
    MirroredRow(
        Modifier.fillMaxWidth().height(if (found) 66.dp else 72.dp).bottomRule(1.dp, Hairline)
            .combinedClickable(
                interactionSource = null, indication = pressTone(), role = Role.Button,
                onLongClick = if (found) null else { { dispatch(more) } },
                onClick = {
                    if (book.elsewhere) return@combinedClickable dispatch(more)
                    BookOpening.start(book, color, images)
                    dispatch(if (found) "open:${book.id}" else "book:${book.id}")
                },
            )
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val size = if (found) Modifier.size(36.dp, 50.dp) else Modifier.size(38.dp, 53.dp)
        BookCover(book, color, with(BookOpening) { size.coverPlace(book.id).fadedIf(book.elsewhere) }, tiny = true, padding = 3.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            PhoneLibText(book.t, 16, 21, FontWeight.ExtraBold, maxLines = 1, spacing = -0.19)
            PhoneLibText(if (book.elsewhere) stringResource(Res.string.lib_elsewhere_tag) else book.a.ifBlank { book.f }, 13, 18, FontWeight.Normal, maxLines = 1)
        }
        PhoneLibText(book.positionLabel.ifBlank { stringResource(Res.string.lib_percent, book.p) }, 15, 18, FontWeight.Normal, maxLines = 1)
    }
}

/** A shelf, a folder or the favourites, on a page of its own with the way back at its head. */
@Composable
private fun PhonePart(state: UiState) {
    val source = state.s("lib.source")
    val folder = state.catalog?.folders?.firstOrNull { it.id == state.s("lib.dir") }
    val shelf = state.shelves.getOrNull(state.i("lib.shelf", -1)).takeIf { source == "shelves" }
    val inFolder = source == "folders"
    val (inside, books) = remember(state) {
        if (inFolder) state.folderBooks(state.s("lib.dir")) else emptyList<CatalogFolder>() to state.filteredBooks()
    }
    val covers = state.s("lib.view", "cover") == "cover"
    val title = when {
        inFolder -> folder?.name ?: state.s("lib.dir")
        shelf != null -> shelf.n
        source == "favorites" -> stringResource(Res.string.lib_source_favorites)
        else -> tr("Son okunanlar")
    }
    val parent = folder?.parent
    val filtered = filterGroups.keys.any { state.strings("lib.f.$it").isNotEmpty() }
    val onSide = phoneLibraryOnSide()
    val opened = phoneLibraryOpened()
    Column(Modifier.fillMaxSize()) {
        PhoneBackHead(title, if (parent != null) "dir:$parent" else "set:lib.source:all", ruled = inside.isNotEmpty(),
            note = if (inFolder || books.isEmpty()) "" else bookCount(books.size))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (books.isEmpty() && inside.isEmpty()) {
                val (none, hint) = when {
                    filtered -> Res.string.phone_lib_no_match to null
                    source == "favorites" -> Res.string.phone_lib_no_favorites to Res.string.phone_lib_no_favorites_hint
                    shelf != null -> Res.string.phone_lib_shelf_empty to Res.string.phone_lib_shelf_empty_hint
                    else -> Res.string.lib_empty to null
                }
                PhoneSaying(stringResource(none), hint?.let { stringResource(it) }.orEmpty(), Modifier.fillMaxSize(),
                    lift = if (onSide) 0.dp else if (shelf?.catalogId != null || source == "favorites" && !filtered) 10.dp else 90.dp) {
                    if (filtered) PhoneButton(stringResource(Res.string.phone_lib_filter_off), "clearf", Modifier.fillMaxWidth().padding(top = 10.dp), filled = true)
                }
            } else BoxWithConstraints(Modifier.fillMaxSize()) {
                val across = if (opened) foldCoversAcross(maxWidth.value) else if (onSide) sideCoversAcross(maxWidth.value) else coversAcross(maxWidth.value)
                Shelf(state, books, if (covers) across else 1, { if (covers) PhoneCoverCell(it, state.color, Modifier, plain = true) else PhoneBookRow(it, state.color) }) {
                    LazyColumn(Modifier.fillMaxSize(), state = ShelfPlaces.of("$source/${state.s("lib.dir")}/${shelf?.catalogId}"),
                        contentPadding = PaddingValues(bottom = shelfBottomPadding(8.dp, if (onSide) LocalScreenEdges.current.foot else 0.dp, state.b("lib.select")))) {
                        items(inside, key = { "folder-${it.id}" }) { PhoneLibRow(it.name, "dir:${it.id}", icon = "folder", value = "${it.bookCount}") }
                        if (covers) {
                            item("air") { Spacer(Modifier.height(if (inside.isEmpty()) 8.dp else 16.dp)) }
                            items(books.chunked(across), key = { "row-${it.first().id}" }) { row ->
                                PhoneCoverRow(row, across, 20) { PhoneCoverCell(it, state.color, Modifier.weight(1f).onShelf(it), plain = true) }
                            }
                        } else items(books, key = { it.id }) { Box(Modifier.onShelf(it)) { PhoneBookRow(it, state.color) } }
                    }
                }
            }
        }
        when {
            shelf?.catalogId != null -> PhoneFoot {
                PhoneButton(stringResource(Res.string.phone_lib_rename_shelf), "sheet:renameShelf", Modifier.weight(1f))
                PhoneButton(stringResource(Res.string.phone_lib_delete_shelf), "sheet:deleteShelf", Modifier.weight(1f), icon = "trash")
            }
            source == "favorites" && books.isEmpty() && !filtered -> PhoneFoot {
                PhoneButton(stringResource(Res.string.phone_lib_back_home), "set:lib.source:all", Modifier.weight(1f), filled = true)
            }
        }
    }
}

/** Books being chosen: a box on every cover, and what is done with the chosen ones along the foot. */
@Composable
private fun PhoneChoosing(state: UiState) {
    val dispatch = LocalDispatch.current
    val chosen = state.ints("lib.sel")
    val books = remember(state) {
        if (state.s("lib.source") == "folders" && state.s("lib.dir").isNotEmpty()) state.folderBooks(state.s("lib.dir")).second else state.filteredBooks()
    }
    val picked = state.books.filter { it.id in chosen }
    val onSide = phoneLibraryOnSide()
    Column(Modifier.fillMaxSize()) {
        MirroredRow(Modifier.fillMaxWidth().height(60.dp).padding(start = 18.dp, end = 6.dp)) {
            PhoneHeadTitle(
                if (chosen.isEmpty()) stringResource(Res.string.lib_select_first) else pluralStringResource(Res.plurals.phone_lib_chosen_count, chosen.size, chosen.size),
                if (chosen.isEmpty()) 18 else 24, 30, FontWeight.ExtraBold, Modifier.weight(1f),
            )
            PhoneLibHeadWord(tr("Tümünü seç"), "selall")
            PhoneLibIconButton("close", stringResource(Res.string.phone_lib_stop_choosing), "select")
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val across = if (onSide) sideCoversAcross(maxWidth.value) else coversAcross(maxWidth.value)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 10.dp, bottom = 10.dp)) {
                items(books.chunked(across), key = { "row-${it.first().id}" }) { row ->
                    PhoneCoverRow(row, across, 20) { book ->
                        val on = book.id in chosen
                        val line = Accent
                        Column(
                            Modifier.weight(1f).semantics { selected = on }.action("book:${book.id}", role = Role.Checkbox),
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Box(Modifier.fillMaxWidth().aspectRatio(101f / 141f)) {
                                BookCover(book, state.color, Modifier.fillMaxSize())
                                if (on) Canvas(Modifier.fillMaxSize()) {
                                    val thick = 3.dp.toPx()
                                    drawRect(line, Offset(-thick / 2, -thick / 2), Size(size.width + thick, size.height + thick), style = Stroke(thick))
                                }
                                PhoneChosenBox(on, Modifier.align(Alignment.BottomEnd).padding(end = 5.dp, bottom = 5.dp))
                            }
                            PhoneLibText(book.t, 14, 18, FontWeight.SemiBold, maxLines = 2, minLines = 2)
                        }
                    }
                }
            }
        }
        MirroredRow(Modifier.fillMaxWidth().risenEdge().background(Paper).clearOfHomeBar().height(60.dp)) {
            val any = picked.isNotEmpty()
            // On a shelf, chosen books come off it by one action; they stay in the library and on other shelves.
            val openShelf = state.shelves.getOrNull(state.i("lib.shelf", -1))?.takeIf { it.catalogId != null }
            if (openShelf != null) PhoneDeed("close", tr("Raftan çıkar"), any) {
                dispatch("catalog:offShelf:${openShelf.catalogId}:${picked.map { it.id }.joinToString(",")}")
                dispatch("select")
            }
            PhoneDeed("shelf", tr("Rafa ekle"), any) { dispatch("sheet:shelfpick") }
            PhoneDeed("bookmark", stringResource(Res.string.phone_lib_favorite), any) {
                // Those that are favourites already stay so, unless every one of them is.
                val all = picked.all { it.favorite }
                picked.filter { all || !it.favorite }.forEach { dispatch("catalog:favorite:${it.id}") }
                dispatch("select")
            }
            PhoneDeed("done", stringResource(Res.string.phone_lib_finished), any) {
                picked.filter { it.p != 100 }.forEach { dispatch("finish:${it.id}") }
                dispatch("select")
            }
            val remove = removeAction(state)
            PhoneDeed("trash", tr("Kaldır"), any) { dispatch(remove) }
        }
    }
}

/** One of the deeds along the foot: a picture over its word, faint while no book is chosen. */
@Composable
private fun androidx.compose.foundation.layout.RowScope.PhoneDeed(icon: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    val ink = if (enabled) Ink else InkTertiary
    Column(
        Modifier.weight(1f).fillMaxHeight()
            .clickable(interactionSource = null, indication = pressTone(), enabled = enabled, role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, Modifier.size(22.dp), ink)
        PhoneLibText(label, 13, 16, FontWeight.SemiBold, color = ink, maxLines = 1)
    }
}

/** While the books are looked for: their places, empty. */
@Composable
internal fun PhoneLoading(across: Int = 3) {
    val line = Hairline
    MirroredRow(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 18.dp)) {
        PhoneLibText(stringResource(Res.string.phone_lib_loading), 16, 18, FontWeight.SemiBold)
    }
    LazyColumn(Modifier.fillMaxSize(), userScrollEnabled = false) {
        items(4) {
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.5.dp)) {
                repeat(across) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Box(Modifier.fillMaxWidth().aspectRatio(101f / 140f).border(1.dp, line))
                        Box(Modifier.size(80.dp, 10.dp).background(PaperTint))
                        Box(Modifier.size(52.dp, 10.dp).background(PaperTint))
                    }
                }
            }
        }
    }
}

/** A library with nothing in it yet: a picture, what can be opened here, and the two ways to begin. */
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.PhoneFirstBook(supportedFormats: String) {
    PhoneSunrise(Modifier.fillMaxWidth().aspectRatio(360f / 250f))
    Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
        PhoneFirstWords(supportedFormats)
    }
    PhoneFirstWays()
}

/** What the app is for and what it opens. */
@Composable
internal fun PhoneFirstWords(supportedFormats: String) {
    PhoneLibText(stringResource(Res.string.phone_lib_first_title), 21, 27, FontWeight.Bold)
    PhoneLibText(stringResource(Res.string.phone_lib_first_body, supportedFormats), 15, 22, FontWeight.Normal)
}

/** The two ways to begin, and the tour. */
@Composable
internal fun PhoneFirstWays() {
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PhoneButton(stringResource(Res.string.catalog_add_folder), "catalog:import", Modifier.weight(1f), icon = "folder")
            PhoneButton(stringResource(Res.string.phone_lib_pick_book), "catalog:openFile", Modifier.weight(1f), filled = true)
        }
        if (!libraryOnIos) PhoneLibText(stringResource(Res.string.phone_lib_first_downloads), 13, 18, FontWeight.Normal, Modifier.padding(top = 4.dp, bottom = 6.dp))
        // A quiet way in for a new reader; it starts nothing by itself.
        PhoneButton(stringResource(Res.string.phone_lib_first_tour), "tour", Modifier.fillMaxWidth())
    }
}

/** Where a bird flies in the picture of the empty library, and how wide its wings are. */
private val birds = listOf(
    Bird(96f, 84f, 15f), Bird(126f, 70f, 12f), Bird(70f, 102f, 12f), Bird(158f, 60f, 9f), Bird(46f, 120f, 9f),
    Bird(186f, 54f, 7f), Bird(250f, 110f, 8f), Bird(270f, 102f, 7f), Bird(232f, 120f, 7f),
)

private val phoneBird = BirdShape(tip = 0.35f, bendAt = 0.35f, bend = 0.55f)

/** Birds flying to a low sun over the sea, on woven cloth; on black-and-white e-ink only black lines on white. */
@Composable
internal fun PhoneSunrise(modifier: Modifier) {
    val arrival = birdsArrival()
    val colours = drawsColour
    // A layer of its own, so that the cloth is not woven anew for every step of the birds.
    val ground = if (colours) modifier.wovenCloth(ClothSea.color, Color.White) else modifier.clipToBounds().background(Color.White)
    Canvas(ground.graphicsLayer()) {
        val at = arrival()
        val unit = size.width / 360f
        // In a place taller than the picture it stands at the foot, with more sky over it.
        val sky = (size.height - 250f * unit).let { if (it > 2f) it else 0f }
        translate(top = sky) { scale(unit, unit, Offset.Zero) {
            val outline = Stroke(2f)
            val sun = Offset(262f, 155f + 75f * sunBelow(at))
            drawCircle(if (colours) Color(0xFFF4B928) else Color.White, 60f, sun)
            if (!colours) drawCircle(Color.Black, 60f, sun, style = outline)
            fun wave(left: Float, crest: Float, middle: Float, right: Float, color: Color) {
                val water = Path().apply {
                    moveTo(0f, left)
                    quadraticTo(90f, crest, 180f, middle)
                    quadraticTo(270f, middle * 2 - crest, 360f, right)
                    lineTo(360f, 251f)
                    lineTo(0f, 251f)
                    close()
                }
                drawPath(water, if (colours) color else Color.White)
                if (!colours) drawPath(water, Color.Black, style = outline)
            }
            wave(195f, 170f, 195f, 190f, ClothSea.deep)
            wave(225f, 207.5f, 225f, 220f, Color(0xFF063D44))
            drawBirds(birds, at, 85f, phoneBird, if (colours) Color.White else Color.Black) { 2.4f }
        } }
    }
}
