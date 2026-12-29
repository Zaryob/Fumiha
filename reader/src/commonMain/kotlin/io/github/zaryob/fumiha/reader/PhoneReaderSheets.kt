package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.InkTertiary
import io.github.zaryob.fumiha.core.ui.castsShadow
import io.github.zaryob.fumiha.core.ui.softRaise
import io.github.zaryob.fumiha.core.ui.paleCloth
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Choice
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.OpenBookRow
import io.github.zaryob.fumiha.core.ui.OpenBooksHead
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.Segment
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.bookCloth
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.coverDepth
import io.github.zaryob.fumiha.core.ui.footLine
import io.github.zaryob.fumiha.core.ui.percent
import io.github.zaryob.fumiha.core.ui.registerOverlayBounds
import io.github.zaryob.fumiha.core.ui.rememberSlidingMark
import io.github.zaryob.fumiha.core.ui.risenEdge
import io.github.zaryob.fumiha.core.ui.risesFromFoot
import io.github.zaryob.fumiha.core.ui.roundCornerRoom
import io.github.zaryob.fumiha.core.ui.slidingMark
import io.github.zaryob.fumiha.core.ui.slidingMarkRow
import io.github.zaryob.fumiha.core.ui.thinWays
import io.github.zaryob.fumiha.core.ui.topRule
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.core.ui.eInkCell
import io.github.zaryob.fumiha.core.ui.eInkCells
import io.github.zaryob.fumiha.core.ui.eInkListRow
import io.github.zaryob.fumiha.core.ui.buttonWeight
import io.github.zaryob.fumiha.core.ui.eInkTouchSize
import io.github.zaryob.fumiha.core.ui.EInkSwitch
import io.github.zaryob.fumiha.core.ui.LeadsOn
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.leftInBook
import io.github.zaryob.fumiha.state.openBooks
import io.github.zaryob.fumiha.state.screenPage
import io.github.zaryob.fumiha.state.screenPages
import io.github.zaryob.fumiha.state.screenSleepMinutes
import io.github.zaryob.fumiha.state.screenStay
import io.github.zaryob.fumiha.state.screenStayMinutes
import org.jetbrains.compose.resources.stringResource

/** The pages of the menu's rest that are a sheet of their own on a phone, down to the foot of the screen. */
internal val phoneMoreSheets = setOf("", "books", "export", "settings")

/**
 * One page of the menu's rest as a phone's sheet: its name and its cross stay in place, and the
 * rows under them scroll. The rows and their rules go from one edge of the screen to the other.
 */
@Composable
internal fun PhoneMoreSheet(state: UiState, book: DemoBook, page: String, penShown: Boolean, tallest: Dp) {
    Column(Modifier.fillMaxWidth().heightIn(max = tallest).testTag("reader-menu-panel")) {
        PhoneSheetHead(
            stringResource(when (page) {
                "" -> Res.string.reader_menu_more
                "books" -> Res.string.reader_frame_open_books
                "export" -> Res.string.reader_more_share
                else -> Res.string.reader_more_settings
            }),
            "panel:more",
        )
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = roundCornerRoom())) {
            when (page) {
                "" -> PhoneMoreList(state, book, penShown)
                "books" -> OpenBooks(state, book)
                "export" -> ShareRows(state, book)
                else -> ReadingSettings(state, book)
            }
        }
    }
}

/** The menu's page of open books, opened by a touch on the name of the one being read. */
internal const val OPEN_BOOKS_PANEL = "books"

/** The open books as a sheet of their own. Its cross goes back to the page that is being read. */
@Composable
internal fun PhoneOpenBooksSheet(state: UiState, book: DemoBook, tallest: Dp) {
    if (thinWays()) return PhoneThinOpenBooks(state, book, tallest)
    Column(Modifier.fillMaxWidth().heightIn(max = tallest).testTag("reader-menu-panel")) {
        PhoneSheetHead(stringResource(Res.string.reader_frame_open_books), "set:r.menu:false")
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = roundCornerRoom())) {
            OpenBooks(state, book, low = true)
        }
    }
}

/** The same list in its thin form, the book being read at its head. */
@Composable
private fun PhoneThinOpenBooks(state: UiState, book: DemoBook, tallest: Dp) {
    val open = state.openBooks().sortedByDescending { it.id == book.id }
    Column(Modifier.fillMaxWidth().heightIn(max = tallest).testTag("reader-menu-panel")) {
        OpenBooksHead(stringResource(Res.string.reader_frame_open_books), stringResource(Res.string.reader_books_kept), "set:r.menu:false", "sheet-close")
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = roundCornerRoom())) {
            open.forEachIndexed { index, other ->
                val here = other.id == book.id
                val place = if (!here) openBookPlace(state, other, here = false) else stringResource(
                    Res.string.reader_books_here_now,
                    if (book.fixed) stringResource(Res.string.tools_map_page, state.screenPage, state.screenPages.coerceAtLeast(1)) else percent(state.i("r.progress")),
                )
                OpenBookRow(
                    other.t, place, here, last = index == open.lastIndex,
                    touch = Modifier.testTag("open-book-${other.id}").semantics { selected = here }
                        .action(if (here) "set:r.menu:false" else "open:${other.id}", role = Role.Button),
                    shutLabel = stringResource(Res.string.reader_books_shut, other.t), shutAction = "tabclose:${other.id}", shutTag = "open-book-shut-${other.id}",
                ) { PhoneSmallCover(other.id, 34.dp, 48.dp) }
            }
        }
    }
}

/** How far an open book is: the one on the screen says that it is, another how long the rest of it takes. */
@Composable
private fun openBookPlace(state: UiState, book: DemoBook, here: Boolean): String {
    if (here) return if (book.fixed) stringResource(Res.string.reader_books_here, state.screenPage, state.screenPages.coerceAtLeast(1))
    else stringResource(Res.string.reader_books_here_share, percent(state.i("r.progress")))
    if (book.fixed && book.positionLabel.isNotBlank()) return book.positionLabel
    val left = state.leftInBook(book.id) ?: return percent(book.p)
    return stringResource(Res.string.reader_books_left, percent(book.p), readingTimeText(left.minutes, left.guess, plain = true))
}

/** The head of a phone's sheet: its name in heavy type and the cross that shuts it. */
@Composable
internal fun PhoneSheetHead(title: String, close: String) {
    val shut = tr("Kapat")
    MirroredRow(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 20.dp, end = 6.dp)) {
        Text(title, Modifier.weight(1f), color = Ink, fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.ExtraBold, fontFamily = UiFont,
            letterSpacing = (-0.2).sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Box(Modifier.size(48.dp).testTag("sheet-close").semantics { contentDescription = shut }.eInkAlone().action(close, role = Role.Button),
            contentAlignment = Alignment.Center) { Icon("close", Modifier.size(20.dp), Ink) }
    }
}

/** The head of a page that takes the phone's whole screen: larger than a sheet's, and with a way back where the page has one. */
@Composable
internal fun PhonePageTitle(title: String, back: String?, close: String, small: Boolean = false) {
    val shut = tr("Kapat")
    val backward = tr("Geri")
    MirroredRow(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = if (back == null) 20.dp else 6.dp, end = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (back != null) Box(Modifier.size(48.dp).semantics { contentDescription = backward }.eInkAlone().action(back, role = Role.Button),
            contentAlignment = Alignment.Center) { Icon("back", Modifier.size(20.dp), Ink) }
        Text(title, Modifier.weight(1f), color = Ink, fontSize = if (small) 19.sp else 24.sp, lineHeight = if (small) 25.sp else 30.sp,
            fontWeight = if (small) FontWeight.ExtraBold else FontWeight.Black, fontFamily = UiFont, letterSpacing = (-0.4).sp, maxLines = 2,
            overflow = TextOverflow.Ellipsis)
        Box(Modifier.size(48.dp).testTag("page-close").semantics { contentDescription = shut }.eInkAlone().action(close, role = Role.Button),
            contentAlignment = Alignment.Center) { Icon("close", Modifier.size(20.dp), Ink) }
    }
}

/** A book's cover as small as a row of a list needs it; a book without one shows its own cloth. */
@Composable
internal fun PhoneSmallCover(id: Int, width: Dp = 38.dp, height: Dp = 53.dp, /** The cover alone, without the pages and the shadow under it. */ bare: Boolean = false) {
    val loader = LocalReaderCover.current
    val cover by produceState<ImageBitmap?>(null, loader, id) { value = loader?.load(id) }
    val picture = cover
    val body = Modifier.size(width, height).let { if (bare) it else it.coverDepth() }
    if (picture == null) Box(body.background(bookCloth(id).color))
    else Image(picture, null, body, contentScale = ContentScale.Crop)
}

/** The other open books, each a touch away, and a cross to close it without going to it. [low] rows are those of the sheet the book's name opens. */
@Composable
private fun OpenBooks(state: UiState, book: DemoBook, low: Boolean = false) {
    val open = state.openBooks()
        // The book on the screen heads the list.
        .sortedByDescending { it.id == book.id }
    val eInk = LocalEInk.current
    open.forEachIndexed { index, other ->
        val here = other.id == book.id
        val shut = stringResource(Res.string.reader_books_shut, other.t)
        MirroredRow(
            Modifier.fillMaxWidth().heightIn(min = if (low) 66.dp else 72.dp)
                .then(if (index == open.lastIndex) Modifier else Modifier.bottomRule(1.dp, Hairline)).then(if (eInk) Modifier.eInkListRow(here, last = index == open.lastIndex).height(IntrinsicSize.Min) else Modifier.padding(end = 8.dp)),
        ) {
            MirroredRow(
                Modifier.weight(1f).then(if (eInk) Modifier.fillMaxHeight().eInkCell(paper = null) else Modifier)
                    .testTag("open-book-${other.id}").semantics { selected = here }
                    .action(if (here) "set:r.menu:false" else "open:${other.id}", role = Role.Button)
                    .padding(start = 20.dp, top = 8.dp, end = 4.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (low) PhoneSmallCover(other.id, 34.dp, 48.dp) else PhoneSmallCover(other.id)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(other.t, color = Ink, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = if (here) FontWeight.Bold else FontWeight.SemiBold,
                        fontFamily = UiFont, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (low) openBookPlace(state, other, here)
                        else if (here) stringResource(Res.string.reader_books_here, state.screenPage, state.screenPages.coerceAtLeast(1)) else percent(other.p),
                        color = Ink, fontSize = 13.sp, lineHeight = 18.sp, fontFamily = UiFont,
                    )
                }
            }
            // The whole end of the row shuts the book on e-ink, so that a finger meant for the book does not.
            if (eInk) Box(Modifier.width(76.dp).fillMaxHeight().eInkCell(paper = null).semantics { contentDescription = shut }.action("tabclose:${other.id}", role = Role.Button),
                contentAlignment = Alignment.Center) {
                Text(tr("Kapat"), color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont, maxLines = 1)
            } else Box(Modifier.size(width = 44.dp, height = 48.dp).semantics { contentDescription = shut }.action("tabclose:${other.id}", role = Role.Button),
                contentAlignment = Alignment.Center) { Icon("close", Modifier.size(if (low) 20.dp else 18.dp), Ink) }
        }
    }
}

/** A row of one of the menu's lists: its sign, its name, what it is set to or counts, and a mark where it leads on. */
@Composable
internal fun PhoneMenuRow(label: String, action: String, icon: String, modifier: Modifier = Modifier, value: String = "", leadsOn: Boolean = true,
    /** The first row of a list that begins right under its name has no rule over it. */
    first: Boolean = false,
) = MirroredRow(
    modifier.fillMaxWidth().heightIn(min = 54.dp).then(if (first) Modifier else Modifier.topRule(1.dp, Hairline)).semantics(mergeDescendants = true) { }.action(action, role = Role.Button)
        .padding(horizontal = 20.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    Icon(icon, Modifier.size(24.dp), Ink)
    Text(label, Modifier.weight(1f).padding(vertical = 6.dp), color = Ink, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold,
        fontFamily = UiFont)
    if (value.isNotEmpty()) Text(value, color = Ink, fontSize = 14.sp, lineHeight = 18.sp, fontFamily = UiFont, maxLines = 1)
    if (leadsOn) RowMark()
}

/** What can be sent out of the book, each with the kind of file it becomes. */
@Composable
private fun ShareRows(state: UiState, book: DemoBook) {
    // Once a file has gone out the page comes back, with the strip that says where it went lying over its foot.
    val dispatch = LocalDispatch.current
    val saved = state.s("exportedFileUri")
    val savedBefore = remember { saved }
    LaunchedEffect(saved) { if (saved.isNotEmpty() && saved != savedBefore) dispatch("set:r.menu:false") }
    // The notes go out as the kind of file the settings ask for.
    PhoneMenuRow(stringResource(Res.string.reader_notes_and_highlights), "exportNotes", "note", value = state.s("opt.exp", "pdf").uppercase())
    PhoneMenuRow(stringResource(Res.string.reader_share_notebook), "exportStudyNote", "notes", value = "PDF")
    if (book.fixed) PhoneMenuRow(stringResource(Res.string.reader_share_written), "exportInkPdf", "pen", value = "PDF")
    if (sharesBookFile) PhoneMenuRow(stringResource(Res.string.reader_share_file), "catalog:share:${book.id}", "share", value = book.f)
    Spacer(Modifier.height(12.dp))
}

/** The mark at the end of a row that leads on. */
@Composable
private fun RowMark() = LeadsOn { Text("›", color = Ink, fontSize = 18.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, fontFamily = UiFont) }

/** How the book is read, without what it looks like: how the screen is held, the line at the foot, when the screen goes dark, and the touches. */
@Composable
private fun ColumnScope.ReadingSettings(state: UiState, book: DemoBook) {
    // A book of fixed pages keeps the way it is held for itself; flowing books share one way of being held.
    if (book.fixed || holdsFlowingScreen) PhoneSheetPart(stringResource(Res.string.reader_settings_turn)) {
        val path = if (book.fixed) "r.pdf.direction" else FLOW_SCREEN_DIRECTION
        val held = state.s(path).takeIf { it == "portrait" || it == "landscape" } ?: "system"
        Segment(
            listOf("system" to Res.string.tools_device_default, "portrait" to Res.string.tools_pdf_portrait, "landscape" to Res.string.tools_pdf_landscape)
                .map { (key, name) -> Choice(stringResource(name), "set:$path:$key", held == key) },
            Modifier.fillMaxWidth().testTag("reader-screen-direction"),
        )
    } else PhoneSheetRow(tr("Döndür"), "rotateScreen")
    PhoneSheetSwitch(stringResource(Res.string.reader_settings_foot), stringResource(Res.string.reader_settings_foot_note), state.b("r.status"), "tog:r.status")
    if (!LocalWindowLayout.current.usesSideBar && state.b("r.status")) {
        PhoneSheetSwitch(stringResource(Res.string.reader_settings_foot_clock), "", state.b("r.statusClock"), "tog:r.statusClock",
            Modifier.testTag("reader-status-clock"))
    }
    if (readerSleepTimer) PhoneSheetPart(stringResource(Res.string.reader_settings_sleep)) {
        val stay = state.screenStay()
        val minutes = state.screenStayMinutes()
        PhoneWordSegment(
            listOf(
                Choice(tr("Telefonun süresi"), "screenStay:device", stay == "device"),
                Choice(tr("Hep açık"), "screenStay:always", stay == "always"),
                Choice(tr("$minutes dk"), "screenStay:$minutes", stay == "$minutes"),
            ),
            Modifier.testTag("reader-screen-stay"),
        )
        if (stay != "device" && stay != "always") Segment(
            screenSleepMinutes.filter { it > 0 }.map { Choice("$it", "screenStay:$it", it == minutes) },
            Modifier.fillMaxWidth().testTag("reader-screen-minutes"),
        )
    }
    if (book.fixed && state.b("r.searchSupported")) PhoneSheetRow(stringResource(Res.string.tools_select_text), "pdfSelect")
    if (book.fixed) PhoneSheetRow(stringResource(Res.string.reader_pen_marks), "inkMarks")
    PhoneSheetRow(tr("Dokunma bölgeleri"), "go:zones")
    PhoneSheetRow(stringResource(Res.string.reader_quick_title), "go:qbset", value = tr(if (state.b("r.quick")) "Açık" else "Kapalı"))
    PhoneSheetRow(stringResource(Res.string.reader_settings_all), "go:settings", lastRow = true)
}

/** One part of a phone's sheet or page: a name over its choices, ruled off from what follows. */
@Composable
internal fun PhoneSheetPart(name: String, content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 13.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    Text(name, color = Ink, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
    content()
}

/** A row of choices on their grey plane, each as wide as its words ask, so that a long one beside short ones stays on one line. */
@Composable
private fun PhoneWordSegment(choices: List<Choice>, modifier: Modifier) {
    val line = Accent
    val mark = rememberSlidingMark(choices.indexOfFirst { it.selected }.takeIf { it >= 0 }, of = choices.map { it.label })
    Row(modifier.fillMaxWidth().background(PaperTint).slidingMarkRow(mark).eInkCells().height(IntrinsicSize.Min)) {
        choices.forEachIndexed { index, choice ->
            Box(
                Modifier.weight(choice.label.length + 5f).fillMaxHeight().heightIn(min = eInkTouchSize(46.dp))
                    .slidingMark(mark, index, choice.selected) {
                        drawRect(paleCloth(line))
                        footLine(line, 4.dp)
                    }
                    .eInkCell(choice.selected)
                    .semantics { selected = choice.selected }.action(choice.action, role = Role.RadioButton).padding(horizontal = 2.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(choice.label, color = Ink, fontSize = 14.sp, lineHeight = 18.sp, fontFamily = UiFont, textAlign = TextAlign.Center, maxLines = 2,
                    fontWeight = if (choice.selected) FontWeight.ExtraBold else buttonWeight(FontWeight.Medium))
            }
        }
    }
}

/** A row of a phone's sheet that leads on, with what is set there now before its mark. */
@Composable
internal fun PhoneSheetRow(label: String, action: String, value: String = "", lastRow: Boolean = false) = MirroredRow(
    Modifier.fillMaxWidth().heightIn(min = 58.dp).then(if (lastRow) Modifier else Modifier.bottomRule(1.dp, Hairline))
        .semantics(mergeDescendants = true) { }.action(action, role = Role.Button).padding(horizontal = 20.dp, vertical = 7.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    Text(label, Modifier.weight(1f), color = Ink, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
    if (value.isNotEmpty()) Text(value, color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontFamily = UiFont)
    RowMark()
}

/** A row of a phone's sheet that is on or off, with a line under its name where the name does not say enough. */
@Composable
internal fun PhoneSheetSwitch(label: String, note: String, on: Boolean, action: String, modifier: Modifier = Modifier, enabled: Boolean = true) {
    // An empty switch is a darker grey than a rule: it has to be seen on white.
    val fill = if (on) Accent else if (castsShadow) Color(0xFF8B909B) else InkTertiary
    MirroredRow(
        modifier.fillMaxWidth().heightIn(min = if (note.isEmpty()) 54.dp else 58.dp).bottomRule(1.dp, Hairline)
            .semantics(mergeDescendants = true) { stateDescription = if (on) "on" else "off" }
            .action(action, enabled = enabled, role = Role.Switch).padding(horizontal = 20.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, color = Ink, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
            if (note.isNotEmpty()) Text(note, color = Ink, fontSize = 13.sp, lineHeight = 18.sp, fontFamily = UiFont)
        }
        if (LocalEInk.current) EInkSwitch(on) else Canvas(Modifier.size(width = 50.dp, height = 30.dp)) {
            drawRoundRect(fill, cornerRadius = CornerRadius(size.height / 2))
            drawCircle(Color.White, size.height / 2 - 3.dp.toPx(), Offset(if (on) size.width - size.height / 2 else size.height / 2, size.height / 2))
        }
    }
}

/** One of the wide buttons at the foot of a phone's sheet or page; the one that is meant is filled with ink. */
@Composable
internal fun RowScope.PhoneFootButton(label: String, main: Boolean, tag: String, enabled: Boolean = true, onTouch: () -> Unit) = Box(
    Modifier.weight(1f).heightIn(min = 52.dp).background(if (main && enabled) Ink else PaperTint).eInkAlone(disabled = !enabled, main = main).testTag(tag).semantics { role = Role.Button }
        .clickable(enabled = enabled, onClick = onTouch).padding(horizontal = 8.dp, vertical = 6.dp),
    contentAlignment = Alignment.Center,
) {
    Text(label, color = if (!enabled) (if (LocalEInk.current) InkSecondary else HairlineStrong) else if (main) Paper else Ink, fontSize = 16.sp, lineHeight = 18.sp,
        fontWeight = if (main) FontWeight.ExtraBold else FontWeight.Bold, fontFamily = UiFont, maxLines = 2, textAlign = TextAlign.Center,
        overflow = TextOverflow.Ellipsis)
}

/** The row those buttons stand in. */
@Composable
internal fun PhoneFootRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = MirroredRow(
    modifier.fillMaxWidth().padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp), content = content,
)

/** Asks before the book is left, on a sheet at the foot of its page; a touch on the page stays in the book. */
@Composable
internal fun PhoneLeaveSheet(modifier: Modifier = Modifier) {
    val dispatch = LocalDispatch.current
    Box(
        modifier.fillMaxSize().registerOverlayBounds("exitConfirm")
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { dispatch("exitDocumentCancel") },
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (phoneOnSide()) PhoneSideQuestion(stringResource(Res.string.reader_leave_title), stringResource(Res.string.reader_leave_body), Modifier.risesFromFoot().testTag("leave-sheet")) {
            PhoneFootButton(stringResource(Res.string.reader_leave_stay), main = false, tag = "leave-stay") { dispatch("exitDocumentCancel") }
            PhoneFootButton(stringResource(Res.string.reader_leave_go), main = true, tag = "leave-go") { dispatch("exitDocumentConfirm") }
        } else Column(Modifier.risesFromFoot().fillMaxWidth().risenEdge().background(Paper).consumeBackgroundTaps().padding(bottom = roundCornerRoom()).testTag("leave-sheet")) {
            Column(Modifier.padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(Res.string.reader_leave_title), color = Ink, fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.ExtraBold,
                    fontFamily = UiFont, letterSpacing = (-0.2).sp)
                Text(stringResource(Res.string.reader_leave_body), color = Ink, fontSize = 15.sp, lineHeight = 22.sp, fontFamily = UiFont)
            }
            PhoneFootRow {
                PhoneFootButton(stringResource(Res.string.reader_leave_stay), main = false, tag = "leave-stay") { dispatch("exitDocumentCancel") }
                PhoneFootButton(stringResource(Res.string.reader_leave_go), main = true, tag = "leave-go") { dispatch("exitDocumentConfirm") }
            }
        }
    }
}

/**
 * What has just been done, over the foot of the page: a white strip on the book's colour, with what
 * can still be done about it as underlined words. It goes away by itself.
 */
@Composable
internal fun PhoneNotice(text: String, modifier: Modifier = Modifier, vararg ways: Pair<String, () -> Unit>) {
    val line = Accent
    Row(
        modifier.fillMaxWidth().padding(horizontal = 10.dp).heightIn(min = 56.dp)
            .then(if (castsShadow) Modifier.softRaise().background(Paper) else Modifier.background(Paper).softRaise())
            .drawBehind { drawRect(line, size = Size(6.dp.toPx(), size.height)) }
            .consumeBackgroundTaps().padding(start = 16.dp, end = 4.dp).testTag("phone-notice"),
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f).padding(vertical = 8.dp), color = Ink, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium,
            fontFamily = UiFont, maxLines = 4, overflow = TextOverflow.Ellipsis)
        ways.forEach { (label, onTouch) ->
            Box(Modifier.heightIn(min = 48.dp).semantics { role = Role.Button }.clickable(onClick = onTouch).padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center) {
                Text(label, color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont,
                    textDecoration = TextDecoration.Underline, maxLines = 1)
            }
        }
    }
}

/** A book that would not open: which one, why, and the two ways on, at the foot of the screen where the thumb is. */
@Composable
internal fun PhoneReaderError(filename: String, reason: String, id: Int, modifier: Modifier = Modifier) {
    val dispatch = LocalDispatch.current
    Column(
        modifier.fillMaxSize().background(Paper).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical)).testTag("reader-error"),
    ) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 32.dp, end = 32.dp, bottom = 90.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
            Text(if (filename.isBlank()) stringResource(Res.string.reader_open_failed_any) else stringResource(Res.string.reader_open_failed, filename),
                color = Ink, fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont)
            Text(reason.ifEmpty { stringResource(Res.string.reader_open_failed_body) }, color = Ink, fontSize = 15.sp, lineHeight = 22.sp, fontFamily = UiFont)
        }
        PhoneFootRow {
            PhoneFootButton(tr("Birlikte aç"), main = false, tag = "error-elsewhere") { dispatch("catalog:external:$id") }
            PhoneFootButton(tr("Kitaplığa dön"), main = true, tag = "error-back") { dispatch("back") }
        }
    }
}

/** The ways a plain text file's letters may have been written, tried one by one until the page reads right. */
@Composable
internal fun PhoneEncodingRows(state: UiState) {
    val line = Accent
    val current = state.s("r.a.enc", "UTF-8")
    Text(stringResource(Res.string.reader_enc_hint), Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
        color = Ink, fontSize = 14.sp, lineHeight = 20.sp, fontFamily = UiFont)
    val kinds = listOf("UTF-8" to Res.string.reader_enc_utf8, "Windows-1254" to Res.string.reader_enc_1254, "ISO-8859-9" to Res.string.reader_enc_8859)
    kinds.forEachIndexed { index, (name, about) ->
        val chosen = current == name
        MirroredRow(
            Modifier.fillMaxWidth().heightIn(min = 58.dp)
                .then(if (chosen) Modifier.background(paleCloth(line)).drawBehind { drawRect(line, size = Size(5.dp.toPx(), size.height)) } else Modifier)
                .then(if (index == kinds.lastIndex) Modifier else Modifier.bottomRule(1.dp, Hairline))
                .testTag("encoding-$name").semantics(mergeDescendants = true) { selected = chosen }.action("set:r.a.enc:$name", role = Role.RadioButton)
                .padding(horizontal = 20.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(name, color = Ink, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = if (chosen) FontWeight.Bold else FontWeight.SemiBold, fontFamily = UiFont)
                Text(stringResource(about), color = Ink, fontSize = 13.sp, lineHeight = 18.sp, fontFamily = UiFont)
            }
            if (chosen) Icon("done", Modifier.size(22.dp), Ink)
        }
    }
}
