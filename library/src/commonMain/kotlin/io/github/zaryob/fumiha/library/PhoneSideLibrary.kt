package io.github.zaryob.fumiha.library

import io.github.zaryob.fumiha.core.ui.EInkHead
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.castsShadow
import io.github.zaryob.fumiha.core.ui.paleCloth
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalLeftHand
import io.github.zaryob.fumiha.core.ui.LocalScreenEdges
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.SlidingMark
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.bookCloth
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.core.ui.clearOfHomeBar
import io.github.zaryob.fumiha.core.ui.intoEdges
import io.github.zaryob.fumiha.core.ui.pressTone
import io.github.zaryob.fumiha.core.ui.rememberSlidingMark
import io.github.zaryob.fumiha.core.ui.risenEdge
import io.github.zaryob.fumiha.core.ui.slidingMark
import io.github.zaryob.fumiha.core.ui.slidingMarkRow
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.eInkCell
import io.github.zaryob.fumiha.core.ui.LeadsOn
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.library.resources.*
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.StudyNotebookView
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.notebookOfBook
import io.github.zaryob.fumiha.state.openBooks
import io.github.zaryob.fumiha.state.stripBooks
import org.jetbrains.compose.resources.stringResource

/** The width of the bar down the edge of a phone on its side, the same as the reader's there. */
internal val PhoneSideHomeBarWidth = 68.dp

/** A phone lying on its side: the library keeps its bar down one edge, and its pages have the whole height. */
@Composable
internal fun phoneLibraryOnSide(): Boolean = phoneLibrary() && LocalWindowLayout.current.usesSideBar

/** What lies beside the bar leaves its place free, on whichever edge the bar stands. */
@Composable
internal fun Modifier.besideHomeBar(): Modifier =
    if (LocalLeftHand.current) padding(start = PhoneSideHomeBarWidth) else padding(end = PhoneSideHomeBarWidth)

/** The edge the bar stands on: the one the thumb of the hand that holds the phone reaches. */
@Composable
internal fun homeBarEdge(): Alignment = if (LocalLeftHand.current) Alignment.CenterStart else Alignment.CenterEnd

/** The library's bar on a phone lying on its side: the same four ways as along an upright phone's foot. */
@Composable
internal fun PhoneSideHomeBar(chosen: String, modifier: Modifier = Modifier) {
    val onLeft = LocalLeftHand.current
    val ways = phoneHomeWays(chosen)
    val mark = rememberSlidingMark(ways.firstOrNull { it.chosen }?.icon)
    Column(
        modifier.fillMaxHeight().width(PhoneSideHomeBarWidth).drawBehind {
            val reach = 24.dp.toPx()
            val hair = 1.dp.toPx()
            if (!castsShadow) return@drawBehind drawRect(Ink, Offset(if (onLeft) size.width else -hair, 0f), Size(hair, size.height))
            val shade = listOf(Color.Transparent, Color(0x0515171C), Color(0x1215171C))
            if (onLeft) {
                drawRect(Brush.horizontalGradient(shade.reversed(), startX = size.width, endX = size.width + reach), Offset(size.width, 0f), Size(reach, size.height))
                drawRect(Color(0x1415171C), Offset(size.width, 0f), Size(hair, size.height))
            } else {
                drawRect(Brush.horizontalGradient(shade, startX = -reach, endX = 0f), Offset(-reach, 0f), Size(reach, size.height))
                drawRect(Color(0x1415171C), Offset(-hair, 0f), Size(hair, size.height))
            }
        }.intoEdges(Paper).background(Paper).slidingMarkRow(mark).testTag("phone-home-bar"),
    ) { ways.forEach { PhoneSideHomeTab(mark, it) } }
}

@Composable
private fun ColumnScope.PhoneSideHomeTab(mark: SlidingMark, way: PhoneHomeWay) {
    val line = Accent
    val chosen = way.chosen
    Column(
        Modifier.weight(1f).fillMaxWidth().semantics { selected = chosen }
            .slidingMark(mark, way.icon, chosen) {
                drawRect(paleCloth(line))
                drawRect(line, size = Size(4.dp.toPx(), size.height))
            }
            .eInkCell(paper = null)
            .clickable(interactionSource = null, indication = pressTone(), role = Role.Tab, onClick = way.onTouch),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Icon(way.icon, Modifier.size(22.dp), Ink)
        PhoneLibText(way.label, 12.5, 15, if (chosen) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1)
    }
}

/** The library on a phone on its side: the book being read and the last notebook stand beside the covers. */
@Composable
internal fun PhoneSideShelf(state: UiState, supportedFormats: String) {
    val shelf = phoneShelf(state)
    if (shelf.first) return PhoneSideFirstBook(supportedFormats)
    val open = state.openBooks()
    val strip = state.stripBooks()
    val place = rememberStripPlace(strip)
    val now = strip.firstOrNull()
    RememberReading(state, now?.id)
    val shown = if (now == null || !shelf.covers) shelf.books else shelf.books.filter { it.id != now.id }
    MirroredRow(Modifier.fillMaxSize()) {
        if (now != null) Column(Modifier.width(250.dp).fillMaxHeight()) {
            // The field is too narrow for the next book's cover to show beside this one: a swipe brings it, or the list of open books.
            BandSpread(state, strip, Modifier.weight(1f).fillMaxWidth(), place) { held, at, spot ->
                PhoneOpenStrip(held, at, Modifier.fillMaxSize(), peek = 0.dp) {
                    PhoneSideNow(it, state.color, if (held.size > 1) openWords(state, it) else continueWords(state, it), stringResource(Res.string.phone_lib_continue), 88, 123, 20,
                        Modifier.fillMaxSize(), menu = true, spot = spot)
                }
            }
            state.lastNotebook()?.let { PhoneSideNotebook(it) }
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            val several = open.size > 1 && !shelf.loading
            // On a short phone the words leave no room for the name, and the page says by itself what it holds.
            val unnamed = several && LocalWindowLayout.current.widthDp < 720
            if (LocalEInk.current) EInkHead(
                if (unnamed) null else stringResource(Res.string.lib_tab_books), phoneTitle(20, 26, FontWeight.Black, -0.3),
                if (shelf.loading) emptyList() else listOfNotNull(openButton(open.size).takeIf { several }, sourceButton(stringResource(Res.string.lib_tab_all)),
                    addButton(stringResource(Res.string.phone_lib_add_book))),
                height = 54.dp, start = 18.dp, end = 8.dp, Modifier.testTag("home-top-bar"),
            ) else MirroredRow(Modifier.fillMaxWidth().height(54.dp).padding(start = 18.dp, end = 8.dp).testTag("home-top-bar"),
                horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                if (unnamed) Spacer(Modifier.weight(1f))
                else PhoneLibText(stringResource(Res.string.lib_tab_books), 20, 26, FontWeight.Black, Modifier.weight(1f), maxLines = 1, spacing = -0.3)
                if (several) PhoneOpenWord(open.size, 8)
                if (!shelf.loading) {
                    PhoneSourceWord(8)
                    MirroredRow(Modifier.height(48.dp).testTag("home-add").action("sheet:add", role = Role.Button).padding(horizontal = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Icon("plus", Modifier.size(20.dp), Ink)
                        PhoneLibText(stringResource(Res.string.phone_lib_add_book), 15, 18, FontWeight.Bold, maxLines = 1)
                    }
                }
            }
            when {
                shelf.loading -> PhoneLoading(4)
                shelf.nothingLeft -> PhoneNoMatch(shelf, Modifier.fillMaxSize())
                else -> BoxWithConstraints(Modifier.fillMaxSize()) {
                    // Between an iPhone's camera and its round corners the row is a little shorter, and still has its four.
                    val across = sideCoversAcross(maxWidth.value, least = if (LocalScreenEdges.current.none) 100f else 97f)
                    Shelf(state, shown, if (shelf.covers) across else 1, { if (shelf.covers) PhoneCoverCell(it, state.color, Modifier, low = true) else PhoneBookRow(it, state.color) }) {
                        LazyColumn(Modifier.fillMaxSize(), state = shelfPlace(if (shelf.covers) "all" else "list"),
                            contentPadding = PaddingValues(top = if (shelf.covers) 4.dp else 0.dp, bottom = shelfBottomPadding(12.dp, LocalScreenEdges.current.foot, state.b("lib.select")))) {
                            // With no book begun there is no field beside the covers, so the notebook stands over them.
                            if (now == null && shelf.covers) item("notebook") { PhoneLastNotebook(state) }
                            item("notes") { PhoneShelfNotes(state, shelf.filtered) }
                            if (!shelf.covers) item("rule") { Spacer(Modifier.fillMaxWidth().height(1.dp).background(Hairline)) }
                            if (shelf.books.isEmpty()) item("none") {
                                PhoneLibText(stringResource(Res.string.lib_empty), 15, 22, FontWeight.Normal, Modifier.padding(horizontal = 18.dp, vertical = 16.dp))
                            }
                            if (shelf.covers) items(shown.chunked(across), key = { "row-${it.first().id}" }) { row ->
                                PhoneCoverRow(row, across, 14, end = 26, between = 10f) { PhoneCoverCell(it, state.color, Modifier.weight(1f).onShelf(it), low = true) }
                            } else items(shown, key = { it.id }) { Box(Modifier.onShelf(it)) { PhoneBookRow(it, state.color) } }
                        }
                    }
                }
            }
        }
    }
}

/** Bottom scroll clearance for shelf lists so covers stay above the Home Indicator and selection bar. */
internal fun shelfBottomPadding(base: Dp, homeBarFoot: Dp, selecting: Boolean = false): Dp =
    base + homeBarFoot + if (selecting) 60.dp else 0.dp

/** How many covers stand in a row of [width] on a phone on its side, each about as wide as on an upright one and no narrower than [least]. */
internal fun sideCoversAcross(width: Float, least: Float = 100f): Int = ((width - 44f + 10f) / (least + 10f)).toInt().coerceAtLeast(2)

/** The notebook last written in, under the book being read. */
@Composable
private fun PhoneSideNotebook(notebook: StudyNotebookView) {
    val what = stringResource(Res.string.lib_home_last_notebook)
    MirroredRow(
        Modifier.fillMaxWidth().height(54.dp).testTag("home-last-notebook").semantics { contentDescription = "$what: ${notebook.title}" }
            .action("noteOpen:${notebook.id}", role = Role.Button).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PhoneNotebookCover(notebook, 26, 35)
        PhoneLibText(notebook.title, 15, 18, FontWeight.Bold, Modifier.weight(1f), maxLines = 1)
        LeadsOn { PhoneLibText("›", 18, 18, FontWeight.Medium) }
    }
}

/** One book on a field of its own cloth, standing: the cover with its name beside it, and the way into it at the foot. */
@Composable
internal fun PhoneSideNow(
    book: DemoBook, color: Boolean, place: String, open: String, coverWidth: Int, coverHeight: Int, title: Int, modifier: Modifier, menu: Boolean = false, side: Int = 18,
    spot: String = "",
) {
    val cloth = bookCloth(book.id)
    val about = stringResource(Res.string.phone_lib_book_menu)
    val start = phoneOpening(book, color, spot)
    Column(
        modifier.wovenCloth(cloth.color, cloth.words).testTag("home-continue")
            .clickable(interactionSource = null, indication = pressTone(), role = Role.Button, onClick = start).padding(side.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
            BookCover(book, color, with(BookOpening) { Modifier.size(coverWidth.dp, coverHeight.dp).coverPlace(book.id, spot, cloth.color) })
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PhoneLibText(book.t, title, title + 3, FontWeight.ExtraBold, color = cloth.words, maxLines = 4, spacing = -0.3)
                if (book.a.isNotBlank()) PhoneLibText(book.a, 14, 18, FontWeight.Medium, color = cloth.words, maxLines = 2)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            MirroredRow(Modifier.fillMaxWidth()) {
                PhoneLibText(place, 14, 18, FontWeight.Bold, Modifier.weight(1f), color = cloth.words, maxLines = 1)
                // What else can be done with this book: it is not among the covers, whose dots lead there.
                if (menu) Box(Modifier.offset(x = 8.dp).size(44.dp, 24.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.requiredSize(48.dp).semantics { contentDescription = about }.action("info:${book.id}", role = Role.Button),
                        contentAlignment = Alignment.Center,
                    ) { PhoneLibText("···", 20, 18, FontWeight.Bold, color = cloth.words) }
                }
            }
            Box(
                Modifier.fillMaxWidth().height(48.dp).background(Color.White).testTag("phone-open")
                    .clickable(interactionSource = null, indication = pressTone(), role = Role.Button, onClick = start),
                contentAlignment = Alignment.Center,
            ) { PhoneLibText(open, 16, 18, FontWeight.ExtraBold, color = cloth.buttonInk(), maxLines = 1) }
        }
    }
}

/** One book on a phone on its side: the book on its own cloth, and beside it everything that can be done with it. */
@Composable
internal fun PhoneSideBookPage(state: UiState, book: DemoBook) = PhoneHandOver(book) { handOver -> MirroredRow(Modifier.fillMaxSize().background(Paper)) {
    PhoneSideNow(book, state.color, phoneBookPlace(book), phoneBookOpen(book), 112, 157, 23, Modifier.width(290.dp).fillMaxHeight())
    Column(Modifier.weight(1f).fillMaxHeight()) {
        MirroredRow(Modifier.fillMaxWidth().height(48.dp).bottomRule(1.dp, Hairline).padding(start = 20.dp, end = 6.dp)) {
            PhoneLibText(stringResource(Res.string.lib_file_row, book.filename), 13, 18, FontWeight.Normal, Modifier.weight(1f), maxLines = 1)
            PhoneLibIconButton("close", tr("Kapat"), "sheet:book", tag = "phone-close")
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            state.notebookOfBook(book.id)?.let { PhoneNotebookRow(it, stringResource(Res.string.lib_book_notebook), "book-notebook", side = 20) }
            PhoneBookDeeds(state, book, handOver, 52.dp)
            val about = phoneBookAbout(book)
            if (about.isNotEmpty()) PhoneLibText(about, 13, 18, FontWeight.Normal, Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
        }
    }
} }

/** An empty library on a phone on its side: the picture down one side, the words and the ways to begin beside it. */
@Composable
internal fun PhoneSideFirstBook(supportedFormats: String) = MirroredRow(Modifier.fillMaxSize()) {
    PhoneSunrise(Modifier.weight(0.4f).fillMaxHeight())
    Column(Modifier.weight(0.6f).fillMaxHeight()) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, top = 24.dp, end = 24.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) { PhoneFirstWords(supportedFormats) }
        PhoneFirstWays()
    }
}

/** A question on a phone on its side: what is asked on one half of a low strip, the answers on the other. */
@Composable
internal fun PhoneSideQuestion(title: String, body: String, modifier: Modifier, answers: @Composable RowScope.() -> Unit) = MirroredRow(
    modifier.fillMaxWidth().risenEdge().background(Paper).clearOfHomeBar().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 18.dp).testTag("phone-question"),
    horizontalArrangement = Arrangement.spacedBy(24.dp),
) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        PhoneLibText(title, 20, 26, FontWeight.ExtraBold)
        if (body.isNotEmpty()) PhoneLibText(body, 15, 22, FontWeight.Normal)
    }
    MirroredRow(Modifier.width(360.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), content = answers)
}
