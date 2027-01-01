package io.github.zaryob.fumiha.reader

import androidx.compose.ui.focus.focusRequester
import io.github.zaryob.fumiha.core.ui.phoneLayout
import io.github.zaryob.fumiha.core.ui.FoldHalves
import io.github.zaryob.fumiha.core.ui.FootLevel
import io.github.zaryob.fumiha.core.ui.Hairline
import androidx.compose.ui.semantics.role
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.border
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.PillShape
import io.github.zaryob.fumiha.core.ui.TitleFont
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.intoEdges
import io.github.zaryob.fumiha.core.ui.percent
import io.github.zaryob.fumiha.core.ui.registerOverlayBounds
import io.github.zaryob.fumiha.core.ui.risenEdge
import io.github.zaryob.fumiha.core.ui.roundCornerRoom
import io.github.zaryob.fumiha.core.ui.settlesInPlace
import io.github.zaryob.fumiha.core.ui.stripTextSize
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.core.ui.eInkCell
import io.github.zaryob.fumiha.core.ui.eInkCells
import io.github.zaryob.fumiha.core.ui.EInkRow
import io.github.zaryob.fumiha.core.ui.buttonWeight
import io.github.zaryob.fumiha.core.ui.eInkPress
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.ReaderResult
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.bookmarksHere
import io.github.zaryob.fumiha.state.chapterHeading
import io.github.zaryob.fumiha.state.pageAtShown
import io.github.zaryob.fumiha.state.openBooks
import io.github.zaryob.fumiha.state.screenPage
import io.github.zaryob.fumiha.state.screenPages
import io.github.zaryob.fumiha.state.shownPageOf
import io.github.zaryob.fumiha.state.shownPages
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.offset
import io.github.zaryob.fumiha.core.ui.CoverPile
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.LocalCloth
import io.github.zaryob.fumiha.core.ui.ThinRule
import io.github.zaryob.fumiha.core.ui.coverPileWidth
import io.github.zaryob.fumiha.core.ui.paleCloth
import io.github.zaryob.fumiha.core.ui.signColour
import io.github.zaryob.fumiha.core.ui.thinWays
import io.github.zaryob.fumiha.core.ui.wayColour
import io.github.zaryob.fumiha.core.ui.waysStack
import org.jetbrains.compose.resources.pluralStringResource
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

/**
 * A phone, e-ink or not. The reader gives it a menu and a foot line of its own; a tablet and a
 * window whose size is not known yet keep the ones they have.
 */
@Composable
internal fun phoneReader(): Boolean = phoneLayout()

/**
 * How far the menu's row of words is cut down to fit the width it has: 0 leaves every word, 1 shows
 * the way back to the shelf as its icon alone, 2 the bookmark too, and 3 leaves icons only.
 * [library] and [bookmark] are those two buttons with their words, [words] every other button
 * together, and [icon] the width of a button that is an icon alone. A row without the way back gives
 * [library] no width.
 */
internal fun phoneActionRowStep(available: Float, library: Float, bookmark: Float, words: Float, icon: Float): Int {
    val back = if (library == 0f) 0f else icon
    return when {
        library + bookmark + words <= available -> 0
        back + bookmark + words <= available -> 1
        back + icon + words <= available -> 2
        else -> 3
    }
}

/** Whether the chapter stands under the book's [name], the [clock] beside it, since the three do not fit one line with [gap] between the words and the clock. */
internal fun phoneChapterBelow(available: Float, name: Float, chapter: Float, clock: Float, gap: Float): Boolean =
    chapter > 0f && name + chapter + (if (clock > 0f) gap + clock else 0f) > available

/** The covers beside the count of open books: the other ones, since the one being read is on the screen. */
internal fun phoneOtherBooks(open: List<DemoBook>, reading: Int): List<DemoBook> = open.filter { it.id != reading }

/**
 * Whether the page of the menu that is open is a sheet of its own, in the menu's place and down to
 * the foot of the screen: its cross leads back to the menu and its four. Beside another page
 * ([UiState.menuOnSide]) the strip stays under every page of the menu.
 */
internal fun phoneMenuSheet(panel: String, more: String, onSide: Boolean, splitIsSheet: Boolean): Boolean = !onSide && when (panel) {
    in lookPanels, OPEN_BOOKS_PANEL -> true
    "more" -> more == PLACE_PAGE || more in phoneMoreSheets
    "split" -> splitIsSheet
    else -> false
}

/** Where the menu stands at the foot now (see [FootLevel]): at rest and over its strip it is the menu, and a page without the strip is a sheet. */
@Composable
internal fun phoneMenuLevel(state: UiState): Int {
    val panel = state.s("r.panel")
    val onSide = state.menuOnSide()
    val sheet = panel.isNotEmpty() && !onSide &&
        (panel == "toc" || phoneOnSide() || phoneMenuSheet(panel, state.s("r.more"), onSide = false, splitIsSheet = selectionMenuIsSheet()))
    return if (sheet) FootLevel.SHEET else FootLevel.MENU
}

/**
 * The reader's menu on a phone: one panel at the foot of the page. At rest it says which book and
 * chapter this is, holds what is done with one touch, the place in the book, and the four things
 * every book has; in the thin form ([thinWays]) the ways out of the book stand over all of these. One of the menu's pages opens in the place of the first three rows. Nothing is
 * drawn over the head of the page, so the page never moves.
 */
@Composable
internal fun PhoneReaderMenu(
    state: UiState, book: DemoBook, flow: Boolean, viewportHeight: Dp, modifier: Modifier,
    /** Whether this page can be written on now: the pen then has its word in the row. */
    penShown: Boolean,
) {
    val panel = state.s("r.panel")
    val moreSub = state.s("r.more")
    val low = LocalWindowLayout.current.isShortWindow
    val lying = phoneOnSide()
    val opened = phoneOpened()
    // No bar stands over the page, so a list may take all the height the strip under it leaves.
    val bodyMax = (if (low) viewportHeight - 70.dp else viewportHeight * .55f - 64.dp).coerceAtLeast(110.dp)
    val keyboard = with(LocalDensity.current) { WindowInsets.ime.getBottom(this).toDp() }
    // Measured rather than asked for as insets: an insets node added while the tree was being attached
    // threw inside Compose, and the app went down with it.
    val safeTop = with(LocalDensity.current) { WindowInsets.safeDrawing.getTop(this).toDp() }
    val typing = keyboard > 0.dp && panel == "toc"
    val tocHeight = menuListHeight(viewportHeight, bodyMax, low).let { height ->
        if (typing) minOf(height, (viewportHeight - keyboard).coerceAtLeast(110.dp)) else height
    }
    // The contents, the notes and the search are a page of their own that takes the whole screen.
    if (panel == "toc" && !state.menuOnSide()) {
        Column(
            modifier
                .fillMaxWidth()
                // What is typed, and the rows under it, stay in sight above the keyboard.
                .imePadding()
                .fillMaxHeight()
                // Over the page beneath it, whatever was drawn there.
                .zIndex(1f)
                // A page that takes the whole screen begins under the clock, not over it.
                .padding(top = safeTop)
                .registerOverlayBounds("readingPanel")
                .intoEdges(Paper)
                .background(Paper)
                .consumeBackgroundTaps()
                .padding(bottom = roundCornerRoom())
                .testTag("reader-menu"),
        ) { PhoneIndexPage(state, book) }
        return
    }
    // On a night page the menu at rest is as dark as the page. The menu's own pages keep their paper.
    val night = state.isNightMode() && panel.isEmpty()
    val ground = if (night) state.pagePaper() else Paper
    val ink = if (night) state.pageInkColor() else Ink
    val strip = !lying && !typing && !phoneMenuSheet(panel, moreSub, state.menuOnSide(), selectionMenuIsSheet())
    Column(
        modifier
            .fillMaxWidth()
            // A page number typed into the position row stays in sight above the keyboard.
            .imePadding()
            .registerOverlayBounds("readingPanel")
            .risenEdge(1.dp)
            // What lies at the foot goes on behind an iPhone's home bar.
            .intoEdges(if (!strip) ground else if (night) NightStrip else PaperTint)
            .background(ground)
            // A sheet keeps its own head at its own edge: the room the clock takes is only for a page
            // that runs the screen's whole height, and that page says so below.
            .consumeBackgroundTaps()
            .testTag("reader-menu"),
    ) {
        val onSide = state.menuOnSide()
        if (panel.isEmpty()) {
            // Only two pages laid out together with a line under each have halves to say again; a notebook's bare sheet and two tabs have none.
            if (state.sideKind() == "doc" && !state.sideAcross() && !(state.besideReader() && selectionMenuIsSheet() && !opened)) MenuPageHalves(state, book)
            if (lying && !onSide) PhoneMenuPlace(state, book, penShown = false, ink = ink, lying = true)
            else if (!onSide) PhoneMenuPlace(state, book, penShown, ink, opened = opened, thin = thinWays())
            else {
                // On its side the phone has these in its bar and in the strip.
                if (!lying) PhoneActionRow(state, penShown = false, bookmark = false, ink = ink)
                // The page beside the book says its own name and place, and has its own slider.
                Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).testTag("reader-menu-panel")) {
                    PanelBody(state, book, flow, viewportHeight, panel, live = true)
                }
            }
        } else if (panel == "more" && moreSub in phoneMoreSheets && !onSide) {
            PhoneMoreSheet(state, book, moreSub, penShown, tallest = if (lying) PhoneSideSheetHeight else if (low) bodyMax + 64.dp else viewportHeight * .72f)
        } else if (panel == OPEN_BOOKS_PANEL && !onSide) {
            PhoneOpenBooksSheet(state, book, tallest = if (lying) PhoneSideSheetHeight else if (low) bodyMax + 64.dp else viewportHeight * .72f)
        } else if (panel == "split" && !onSide && selectionMenuIsSheet()) {
            PhoneBesideSheet(state, book)
        } else {
            // The typefaces and the spacing are lists too: their rows stand one on the other.
            val list = (panel == "more" && moreSub != PLACE_PAGE) || panel == "notebook" ||
                (panel == "look" && moreSub.substringAfterLast('/') in setOf("fonts", "spacing", "pdfTone", "typography", "themes", "pdfTurn", ENCODING_PAGE))
            // The first page of a flowing book's look is rows from edge to edge, and two halves on an opened phone.
            val frontLook = !onSide && panel == "look" && moreSub.isEmpty() && flow && !book.fixed
            val panelBox = when {
                // Whatever the keyboard leaves, the strip under the list keeps its own height.
                panel == "toc" -> Modifier.weight(1f, fill = false).fillMaxWidth().height(tocHeight)
                lying && !onSide -> Modifier.fillMaxWidth().heightIn(max = PhoneSideSheetHeight)
                    .verticalScroll(key(panel, moreSub) { rememberScrollState() })
                // A page of the look has the strip's room too, since the strip is not under it.
                else -> Modifier.fillMaxWidth().heightIn(max = if ((panel in lookPanels || panel == "more" && moreSub == PLACE_PAGE) && !onSide) bodyMax + 64.dp else bodyMax)
                    .verticalScroll(key(panel, moreSub) { rememberScrollState() })
            }
            // The encodings are rows from edge to edge; they keep the page's margin themselves.
            val wide = panel == "look" && moreSub.substringAfterLast('/') == ENCODING_PAGE
            Column(
                panelBox
                    .padding(horizontal = if (wide || frontLook) 0.dp else 20.dp, vertical = if (frontLook) 0.dp else if (list) 6.dp else 12.dp)
                    .clipToBounds()
                    .testTag("reader-menu-panel"),
                verticalArrangement = Arrangement.spacedBy(if (list || frontLook) 0.dp else 10.dp),
            ) {
                when {
                    panel == "more" && moreSub == PLACE_PAGE -> PhonePlacePage(state)
                    panel == "split" -> {
                        // What stands beside the book is reached from the list of the rest, and goes back to it.
                        SubListBackRow(stringResource(Res.string.reader_menu_split), action = "panel:more")
                        SplitControls(state, book)
                    }
                    else -> PanelBody(state, book, flow, viewportHeight, panel, live = true)
                }
            }
        }
        if (lying) {
            if (panel.isEmpty() || onSide && !typing) PhoneSideStrip(state, ink, if (night) NightStrip else null)
            else Spacer(Modifier.height(roundCornerRoom()))
            return@Column
        }
        val corner = roundCornerRoom()
        if (strip && opened && !onSide) PhoneFoldStrip(state, panel, lookOpen = false, penShown, ink, if (night) NightStrip else PaperTint, corner)
        else if (strip) MirroredRow(
            Modifier.fillMaxWidth().background(if (night) NightStrip else PaperTint)
                .eInkCells(EInkRow.Strip, ink, if (night) null else Paper)
                .padding(start = corner / 2, end = corner / 2, bottom = corner)
                .height(if (LocalDensity.current.fontScale > 1.3f) 80.dp else 64.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            val cell = Modifier.weight(1f)
            PhoneStripButton("toc", tr("İçindekiler"), "readerIndex:toc", panel == "toc", cell, "reader-menu-toc", ink)
            PhoneStripButton("aa", tr("Görünüm"), "panel:look", panel in lookPanels, cell, "reader-menu-look", ink)
            // Reading aloud is the book's; on the page beside it there is nothing it could read.
            if ((state.b("r.ttsSupported") || state.b("r.tts")) && !onSide) {
                val reading = state.b("r.tts")
                PhoneStripButton(
                    if (reading) "stop" else "speak",
                    stringResource(if (reading) Res.string.tools_speech_finish else Res.string.tools_listen),
                    "tts", false, cell, "reader-listen", ink,
                )
            }
            PhoneStripButton("notes", stringResource(Res.string.reader_menu_notebook), "notebookOpen", false, cell, "reader-notebook", ink)
        }
    }
}

/** The strip under a night page's menu: a shade lighter than the page, as the grey strip is under a white one. */
private val NightStrip = Color(0xFF1E1E1E)

/**
 * The three rows the menu has at rest: the book and the chapter, what is done with one touch, and
 * the place in the book. The chapter named follows the thumb while it is dragged, so the first row
 * says where the reader is heading.
 */
@Composable
private fun PhoneMenuPlace(
    state: UiState, book: DemoBook, penShown: Boolean, ink: Color,
    /** On a phone on its side the name, the line through the book and the page stand in one row. */
    lying: Boolean = false,
    /** On an opened phone the way back and the chapter stand before the fold, the line through the book after it. */
    opened: Boolean = false,
    /** The two ways out of the book stand at the top, and its name just over the line through it. */
    thin: Boolean = false,
) {
    val epub = state.b("r.epub")
    val page = state.screenPage
    val count = state.screenPages.coerceAtLeast(1)
    val progress = if (epub) state.i("r.progress") else (page * 100f / count).roundToInt()
    val dispatch = LocalDispatch.current
    val position = if (epub) progress.toDouble() else page.toDouble()
    var preview by remember(position) { mutableStateOf<Double?>(null) }
    val chapters = state.document.chapters
    val shownValue = (preview ?: position).roundToInt()
    val shownPage = if (epub) page else shownValue.coerceIn(1, count)
    val shownProgress = if (epub) shownValue.coerceIn(0, 100) else (shownPage * 100f / count).roundToInt()
    val ticks = buildList {
        add(if (epub) 0.0 else 1.0)
        // A book of very many short chapters would rule the rail from end to end; its marks then say nothing.
        if (chapters.size <= PHONE_RAIL_MAX_TICKS) chapters.forEach { ch ->
            add(if (epub) (state.shownPageOf(ch.page) - 1) * 100.0 / state.shownPages.coerceAtLeast(1) else ch.page.toDouble())
        }
        add(if (epub) 100.0 else count.toDouble())
    }.distinct()
    val heading = if (epub && preview != null) (shownProgress * count / 100f).roundToInt().coerceIn(1, count) else shownPage
    val chapter = chapterHeading(chapters, if (epub && preview == null) state.i("r.page") else if (epub) state.pageAtShown(
        (shownProgress * state.shownPages / 100f).roundToInt().coerceIn(1, state.shownPages.coerceAtLeast(1))) else heading)
    // The chapter by its own name; one that has none, by its number.
    val chapterText = when {
        chapter == null -> ""
        chapter.title.isEmpty() -> stringResource(Res.string.reader_chapter_number, chapter.number)
        else -> chapter.title
    }
    // The reader's own marks stand on the line where they are in the book; a touch on one goes to it.
    val marked = state.list("r.annotations")
    val kept = state.ints("r.bms")
    val places = state.value("r.pos.marks")
    val railMarks = remember(marked, kept, places, state.shownPages, epub) {
        val pages = state.shownPages
        mergeRailMarks(
            marked.filterIsInstance<ReaderResult>().map { item ->
                RailMark(railMarkValue(state.shownPageOf(item, "marks"), pages, epub),
                    if (item.note.isBlank()) RailMarkKind.Highlight else RailMarkKind.Note, "annotationGo:${item.id}")
            } + kept.map { number -> RailMark(railMarkValue(number, pages, epub), RailMarkKind.Bookmark, "bookmarkGo:$number") },
            span = if (epub) 100.0 else (count - 1).toDouble(),
        )
    }
    val several = state.openBooks().size > 1
    // The book's name and the chapter's share the line; neither pushes the other out of it.
    val named: @Composable (Modifier) -> Unit = { place ->
        if (several) BoxWithConstraints(place, contentAlignment = Alignment.CenterStart) {
            // The name leads to the other open books, so it is read whole where it can be, and the chapter has what is left.
            val widest = if (lying) 168.dp else maxWidth * 2 / 3
            Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                PhoneBookName(book, ink, Modifier.fillMaxHeight().widthIn(max = widest))
                if (chapterText.isNotEmpty()) Text(" · $chapterText", Modifier.weight(1f, fill = false), color = ink, fontSize = 13.sp,
                    lineHeight = 18.sp, fontFamily = UiFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else Row(place.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
            // In the narrower place on a phone's side the book's name takes what it needs, up to two thirds.
            Text(book.t, if (lying) Modifier.widthIn(max = 168.dp) else Modifier.weight(1f, fill = false), color = ink, fontSize = 13.sp, lineHeight = 18.sp,
                fontWeight = FontWeight.Bold, fontFamily = UiFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (chapterText.isNotEmpty()) Text(" · $chapterText", Modifier.weight(1f, fill = false), color = ink, fontSize = 13.sp,
                lineHeight = 18.sp, fontFamily = UiFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    // The time and the battery are always on the menu; the setting is only for the line under the page.
    val clock: @Composable () -> Unit = {
        Text(deviceStatusText(), color = ink, fontSize = 13.sp, lineHeight = 18.sp,
            fontFamily = UiFont, maxLines = 1, softWrap = false)
    }
    if (thin) PhoneMenuWays(state, book, ink)
    if (!lying && !opened && !thin) MirroredRow(
        Modifier.fillMaxWidth().height(36.dp).padding(start = 18.dp, end = 18.dp, top = 4.dp).testTag("reader-menu-title"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        named(Modifier.weight(1f).then(if (several) Modifier.fillMaxHeight() else Modifier))
        clock()
    }
    if (!lying && !opened) PhoneActionRow(state, penShown, bookmark = true, ink = ink, thin = thin)
    // The page follows the thumb once it rests for a moment, so the reader sees where they are
    // heading without the page being redrawn for every step of the drag.
    LaunchedEffect(preview) {
        val target = preview ?: return@LaunchedEffect
        delay(PHONE_RAIL_FOLLOW_MS)
        dispatch(if (epub) "epubSeek:${target.roundToInt()}" else "set:r.page:${target.roundToInt()}")
    }
    var typing by remember(state.i("r.book")) { mutableStateOf(false) }
    val typeHint = stringResource(Res.string.reader_frame_type_page)
    // In the thin form the row reaches up under the book's name, and what is seen of it stands that much lower.
    val lowered = if (thin) 3.dp else 0.dp
    val placeRow: @Composable () -> Unit = { MirroredRow(
        // The box a number is typed in is drawn in ink on paper, whatever the page's colours are.
        Modifier.fillMaxWidth().background(if (typing) Paper else Color.Transparent).heightIn(min = if (lying) 46.dp else 48.dp)
            .padding(start = if (lying) 18.dp else 10.dp, end = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(if (lying) 14.dp else 10.dp),
    ) {
        if (lying) named(Modifier.width(if (LocalWindowLayout.current.widthDp < 740) 190.dp else 252.dp).then(if (several) Modifier.height(46.dp) else Modifier).testTag("reader-menu-title"))
        if (typing) {
            Spacer(Modifier.width(8.dp))
            InlinePageBox(page = shownPage, maxPage = count, epub = epub,
                label = if (epub) stringResource(Res.string.reader_epub_position) else tr("Sayfa"), onDone = { typing = false })
        } else {
            Box(Modifier.weight(1f).offset(y = lowered)) {
                ChapterProgressRail(
                    value = preview ?: position,
                    min = if (epub) 0.0 else 1.0,
                    max = if (epub) 100.0 else count.toDouble(),
                    ticks = ticks,
                    // A right-to-left book begins at the right end of the rail.
                    reversed = state.rightToLeft,
                    onValueChange = { preview = it },
                    onValueCommit = { next ->
                        preview = null
                        if (next != null) dispatch(if (epub) "epubSeek:${next.roundToInt()}" else "set:r.page:${next.roundToInt()}")
                    },
                    ink = ink,
                    marks = railMarks,
                    onMark = { dispatch(it.action) },
                    plain = true,
                )
            }
            val night = state.isNightMode()
            val trailGround = if (night) state.pagePaper() else Paper
            // The way back from a jump, and forward again, stands beside the rail only once there is
            // one, level with the rail and the page number and clearly marked as a button.
            if (state.b("r.canReturn")) PhoneTrailButton(
                label = stringResource(Res.string.reader_trail_back),
                icon = "undo",
                action = "backpos",
                tag = "reader-trail-back",
                ink = ink,
                ground = trailGround,
                night = night,
                lying = lying,
                lowered = lowered,
            )
            if (state.b("r.canForward")) PhoneTrailButton(
                label = stringResource(Res.string.reader_trail_forward),
                icon = "redo",
                action = "forwardpos",
                tag = "reader-trail-forward",
                ink = ink,
                ground = trailGround,
                night = night,
                lying = lying,
                lowered = lowered,
            )
            // The place is also the way to a page by its number: a touch turns the row into a box to type in.
            Box(
                Modifier
                    .heightIn(min = if (lying) 46.dp else 48.dp)
                    .testTag("reader-position")
                    .semantics(mergeDescendants = true) { stateDescription = typeHint }
                    .clickable(role = Role.Button, interactionSource = null, indication = eInkPress()) { typing = true }
                    .padding(top = lowered * 2),
                contentAlignment = Alignment.Center,
            ) {
                Text("$heading / $count", color = ink, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium,
                    fontFamily = UiFont, maxLines = 1, softWrap = false)
            }
            if (lying) clock()
        }
    } }
    if (thin) return Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (typing) 0.dp else (-12).dp)) {
        PhoneMenuName(book.t, chapterText, moving = preview != null, clock = deviceStatusText(), ink)
        placeRow()
    }
    if (!opened) return placeRow()
    FoldHalves(
        align = Alignment.CenterVertically,
        first = {
            MirroredRow(Modifier.fillMaxWidth().height(50.dp).padding(start = 10.dp, end = 16.dp).testTag("reader-menu-title"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PhoneAction(tr("Kitaplık"), "lib", ink, stripTextSize(15), icon = "back", word = true)
                // With other books open their list is reached from this one's name, which then stands over the chapter's.
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    if (several) PhoneBookName(book, ink, Modifier.height(if (chapterText.isEmpty()) 48.dp else 26.dp))
                    if (!several || chapterText.isNotEmpty()) Text(chapterText, Modifier.fillMaxWidth(), color = ink, fontSize = 13.sp, lineHeight = 18.sp, fontFamily = UiFont,
                        textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                clock()
            }
        },
        second = { placeRow() },
    )
}

/**
 * The way back from a jump (or forward again) beside the phone's progress rail: a compact pill
 * with a return arrow in the book's readable cloth colour, centred on the same baseline as the
 * rail and the page number inside a full touch target.
 */
@Composable
private fun PhoneTrailButton(
    label: String, icon: String, action: String, tag: String,
    ink: Color, ground: Color, night: Boolean, lying: Boolean, lowered: Dp,
) {
    val eInk = LocalEInk.current
    val foreground = if (eInk) ink else signColour(LocalCloth.current, ground, ink)
    val shape = if (eInk) RectangleShape else PillShape
    val fill = if (eInk) Color.Transparent else if (night) foreground.copy(alpha = 0.18f) else paleCloth(Accent)
    val borderColor = if (eInk) ink else foreground.copy(alpha = if (night) 0.48f else 0.36f)
    Box(
        Modifier
            .heightIn(min = if (lying) 46.dp else 48.dp)
            .testTag(tag)
            .semantics(mergeDescendants = true) { contentDescription = label }
            .action(action, role = Role.Button)
            .padding(top = lowered * 2),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .testTag("$tag-chip")
                .heightIn(min = 28.dp)
                .background(fill, shape)
                .border(if (eInk) 1.5.dp else 1.dp, borderColor, shape)
                .padding(horizontal = 9.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, Modifier.size(14.dp), foreground)
            Text(
                label,
                color = foreground,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = UiFont,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** The second shade of words on the menu's ground: the look's own on paper, a paler [ink] on a night page. */
private fun quietInk(ink: Color): Color = if (ink == Ink) InkSecondary else ink.copy(alpha = 0.72f)

/**
 * The two ways out of the book, over all the rest of the menu: back to the library, and to the
 * other open books once there are any. They are words in the book's dark colour over a thin line,
 * and stand one under the other where large type leaves no room for both.
 */
@Composable
private fun PhoneMenuWays(state: UiState, book: DemoBook, ink: Color) {
    val night = state.isNightMode()
    val ground = if (night) state.pagePaper() else Paper
    val color = wayColour(LocalCloth.current, ground, ink)
    val open = state.openBooks()
    val others = phoneOtherBooks(open, book.id)
    val library = tr("Kitaplık")
    val words = pluralStringResource(Res.plurals.reader_books_open, open.size, open.size)
    val about = pluralStringResource(Res.plurals.reader_books_open_about, open.size, open.size)
    val style = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
    val measurer = rememberTextMeasurer()
    val arrow = with(LocalDensity.current) { 19.sp.toDp() }
    val back: @Composable () -> Unit = {
        MirroredRow(
            Modifier.heightIn(min = 48.dp).testTag("reader-menu-library").semantics { contentDescription = library }.action("lib", role = Role.Button)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon("back", Modifier.size(arrow), color)
            Text(library, color = color, style = style, maxLines = 1, softWrap = false)
        }
    }
    val books: @Composable () -> Unit = {
        MirroredRow(
            Modifier.heightIn(min = 48.dp).testTag("reader-menu-books").semantics { contentDescription = about }
                .action("panel:$OPEN_BOOKS_PANEL", role = Role.Button).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CoverPile(others, 17.dp, 24.dp, 5.dp, ground) { PhoneSmallCover(it.id, 17.dp, 24.dp, bare = true) }
            Text(words, color = color, style = style, maxLines = 1, softWrap = false)
        }
    }
    val several = open.size > 1
    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 10.dp, top = 2.dp, end = 10.dp)) {
        val stacked = several && with(LocalDensity.current) {
            fun wide(text: String) = measurer.measure(text, style, softWrap = false).size.width + 1.dp.toPx()
            waysStack(maxWidth.toPx(), (arrow + 24.dp).toPx() + wide(library), (coverPileWidth(others.size, 17.dp, 5.dp) + 26.dp).toPx() + wide(words))
        }
        if (stacked) Column { back(); books() }
        else MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            back()
            if (several) books()
        }
    }
    Spacer(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(if (night) ink.copy(alpha = 0.2f) else ThinRule))
}

/**
 * The book's name and the chapter's just over the line through the book. The chapter goes under the
 * name where the two do not fit one line; while the thumb is [moving] through the chapters it stays
 * on the line it is on, so that the menu keeps its height under the finger.
 */
@Composable
private fun PhoneMenuName(name: String, chapter: String, moving: Boolean, clock: String, ink: Color) {
    val quiet = quietInk(ink)
    val style = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontFamily = UiFont)
    val nameStyle = style.copy(fontWeight = FontWeight.SemiBold)
    val measurer = rememberTextMeasurer()
    val resting = remember { arrayOf(chapter) }
    if (!moving) resting[0] = chapter
    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 18.dp, top = 2.dp, end = 18.dp).testTag("reader-menu-title")) {
        val below = with(LocalDensity.current) {
            fun wide(text: String, of: TextStyle) = if (text.isEmpty()) 0f else measurer.measure(text, of, softWrap = false).size.width + 1f
            phoneChapterBelow(maxWidth.toPx(), wide(name, nameStyle), if (resting[0].isEmpty()) 0f else wide(" · ${resting[0]}", style), wide(clock, style), 12.dp.toPx())
        }
        @Composable
        fun line(words: @Composable RowScope.() -> Unit) = MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.weight(1f).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, content = words)
            if (clock.isNotEmpty()) Text(clock, color = quiet, style = style, maxLines = 1, softWrap = false)
        }
        if (below) Column {
            Text(name, color = ink, style = nameStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            line { Text(chapter, color = quiet, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        } else line {
            // The name is whole wherever there is a chapter beside it; one passed under the thumb is cut short instead.
            Text(name, if (chapter.isEmpty()) Modifier.weight(1f, fill = false) else Modifier, color = ink, style = nameStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (chapter.isNotEmpty()) Text(" · $chapter", Modifier.weight(1f, fill = false), color = quiet, style = style, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The name of the book being read while others are open too: a touch on it lists them. */
@Composable
private fun PhoneBookName(book: DemoBook, ink: Color, modifier: Modifier) {
    val about = stringResource(Res.string.reader_books_list, book.t)
    Row(
        modifier.testTag("reader-menu-books").semantics { contentDescription = about }.action("panel:$OPEN_BOOKS_PANEL", role = Role.Button),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(book.t, Modifier.weight(1f, fill = false), color = ink, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold,
            fontFamily = UiFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (LocalEInk.current) Icon("down", Modifier.size(18.dp), ink)
        else Text(" ⌄", color = ink, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont, maxLines = 1, softWrap = false)
    }
}

private const val PHONE_RAIL_FOLLOW_MS = 350L
private const val PHONE_RAIL_MAX_TICKS = 40

/**
 * What is done with one touch: back to the shelf at one end, and at the other the search, the pen,
 * the bookmark and the rest. They are words; where the words do not fit the row, the two that have
 * an icon lose their word first, and in the last resort every one is its icon.
 */
@Composable
private fun PhoneActionRow(
    state: UiState, penShown: Boolean, bookmark: Boolean, ink: Color,
    /** The way back stands in a row of its own above this one, and the words here are lighter and spread over the whole row. */
    thin: Boolean = false,
) {
    val marked = state.bookmarksHere.isNotEmpty()
    val library = tr("Kitaplık")
    val search = tr("Ara")
    val pen = tr("Kalem")
    val mark = tr("Yer imi")
    val more = stringResource(Res.string.reader_menu_more)
    val size = if (thin) 15.sp else stripTextSize(15)
    val measurer = rememberTextMeasurer()
    val wordStyle = TextStyle(fontSize = size, fontWeight = buttonWeight(FontWeight.SemiBold), fontFamily = UiFont)
    // On e-ink they are cells from edge to edge: the way back takes what the others leave, as the gap after it did.
    val eInk = LocalEInk.current
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = 48.dp).then(
        if (eInk) Modifier.eInkCells(EInkRow.Ruled, ink, null) else Modifier.padding(start = if (thin) 10.dp else 7.dp, end = if (thin) 10.dp else 6.dp)
    )) {
        val step = with(density) {
            fun wide(word: String, style: TextStyle = wordStyle) = measurer.measure(word, style).size.width.toFloat()
            val pad = 16.dp.toPx()
            val words = listOfNotNull(search, pen.takeIf { penShown }, more).sumOf { (wide(it) + pad).toDouble() }.toFloat()
            phoneActionRowStep(
                available = maxWidth.toPx(),
                library = if (thin) 0f else wide(library) + pad + 28.dp.toPx(),
                // The bookmark's word is heavier on a page that has one: measured so, it fits either way.
                bookmark = if (bookmark) wide(mark, wordStyle.copy(fontWeight = FontWeight.Bold)) + pad + 23.dp.toPx() else 0f,
                words = words,
                icon = 48.dp.toPx(),
            )
        }
        MirroredRow(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = if (thin) Arrangement.SpaceBetween else Arrangement.Start) {
            if (!thin) {
                PhoneAction(library, "lib", ink, size, icon = "back", word = step < 1, gap = 8.dp, modifier = if (eInk) Modifier.weight(1f) else Modifier)
                if (!eInk) Spacer(Modifier.weight(1f))
            }
            PhoneAction(search, "find", ink, size, icon = "search".takeIf { step == 3 }, word = step < 3, light = thin, tag = "reader-menu-find")
            if (penShown) PhoneAction(pen, "penStart", ink, size, icon = "pen".takeIf { step == 3 }, word = step < 3, light = thin, tag = "reader-menu-pen")
            if (bookmark) PhoneAction(mark, "bm", ink, size, icon = "bookmark", word = step < 2, gap = 5.dp, chosen = marked, light = thin, tag = "reader-menu-bookmark")
            PhoneAction(more, "panel:more", ink, size, icon = "more".takeIf { step == 3 }, word = step < 3, light = thin, tag = "reader-menu-more")
        }
    }
}

@Composable
private fun PhoneAction(
    label: String, action: String, ink: Color, type: androidx.compose.ui.unit.TextUnit,
    icon: String?, word: Boolean, gap: Dp = 8.dp,
    /** The page has what this button sets: it stands on a line in the book's colour, in heavier type. */
    chosen: Boolean = false,
    tag: String = "",
    /** In plain type, where the ways out of the book are the heavier words of the menu. */
    light: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val line = Accent
    Row(
        modifier
            .heightIn(min = 48.dp)
            .then(if (word) Modifier else Modifier.width(48.dp))
            .then(if (tag.isEmpty()) Modifier else Modifier.testTag(tag))
            .semantics { contentDescription = label; if (chosen) selected = true }
            .eInkCell(chosen, ink = ink, paper = null)
            .action(action, role = Role.Button)
            .then(if (chosen) Modifier.drawBehind {
                val thick = 4.dp.toPx()
                drawRect(line, Offset(0f, size.height - thick), Size(size.width, thick))
            } else Modifier)
            .padding(horizontal = if (word) 8.dp else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, Modifier.size(if (action != "bm") 20.dp else if (light) 19.dp else 18.dp), ink)
        if (word) Text(label, color = ink, fontSize = type, lineHeight = (type.value * 1.25f).sp, fontFamily = UiFont,
            fontWeight = if (chosen || action == "lib") FontWeight.Bold else if (light) FontWeight.Medium else buttonWeight(FontWeight.SemiBold), maxLines = 1, softWrap = false)
    }
}

/** One of the four in the strip under the menu: an icon over its word, framed while its page is open. */
@Composable
internal fun PhoneStripButton(
    icon: String, label: String, action: String, active: Boolean, modifier: Modifier, tag: String, ink: Color,
    /** The page has what this button sets, as a bookmark: it stands on a line in the book's colour. */
    marked: Boolean = false,
) {
    val line = Accent
    Column(
        modifier
            .fillMaxHeight()
            .testTag(tag)
            .semantics { selected = active || marked; contentDescription = label }
            .eInkCell(active || marked, ink = ink, paper = null)
            .action(action)
            .then(if (active && !LocalEInk.current) Modifier.drawBehind {
                val stroke = 2.dp.toPx()
                val inset = 3.dp.toPx() + stroke / 2
                drawRect(ink, Offset(inset, inset), Size(size.width - inset * 2, size.height - inset * 2), style = Stroke(stroke))
            } else Modifier)
            .then(if (marked) Modifier.drawBehind {
                val thick = 4.dp.toPx()
                drawRect(line, Offset(0f, size.height - thick), Size(size.width, thick))
            } else Modifier)
            .padding(horizontal = 6.dp)
            .settlesInPlace(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        // The look's own sign is two letters in the menu's heavy type, not a drawn picture of them.
        if (icon == "aa") Box(Modifier.size(23.dp), contentAlignment = Alignment.Center) {
            Text("Aa", color = ink, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = UiFont, letterSpacing = (-0.2).sp,
                maxLines = 1, softWrap = false)
        } else Icon(icon, Modifier.size(23.dp), ink)
        Text(
            label, color = ink,
            fontSize = stripTextSize(if (LocalWindowLayout.current.widthDp < 400) 12 else 13, maxScale = 1.35f),
            lineHeight = stripTextSize(16, maxScale = 1.35f),
            fontFamily = UiFont, fontWeight = if (active || marked) FontWeight.Bold else buttonWeight(FontWeight.SemiBold), maxLines = 1, softWrap = false,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * The rest, as a list under its own name: what stands beside the book, the other open books,
 * exports, the book's own tools, settings and the way out of the book. The top bar's tabs and the
 * strip's "side by side" are here on a phone, since the menu has neither.
 */
/** Avoids duplicating "Write on book" inside More when the main bar already shows the pen button. */
internal fun showsWriteInMoreList(canWrite: Boolean, penInMainBar: Boolean): Boolean = canWrite && !penInMainBar

@Composable
internal fun PhoneMoreList(state: UiState, book: DemoBook, penShown: Boolean) {
    val open = state.openBooks()
    val beside = state.sideKind().isNotEmpty()
    val showWrite = showsWriteInMoreList(canWrite = penShown, penInMainBar = penShown && !state.menuOnSide())
    if (showWrite) PhoneMenuRow(label = stringResource(Res.string.reader_more_write), action = "penStart", leadsOn = false, icon = "pen", first = true,
        modifier = Modifier.testTag("reader-menu-write"))
    // The contents are a plain page on a phone; the map of the book's chapters and marks is reached from here.
    PhoneMenuRow(label = stringResource(Res.string.reader_more_place), action = "set:r.more:$PLACE_PAGE", icon = "goto", first = !showWrite,
        value = "${state.screenPage} / ${state.screenPages.coerceAtLeast(1)}", modifier = Modifier.testTag("reader-menu-map"))
    PhoneMenuRow(
        label = stringResource(Res.string.reader_more_side), action = "panel:split", icon = "split",
        value = if (beside) tr("Açık") else "", modifier = Modifier.testTag("reader-menu-split"),
    )
    if (open.size > 1) {
        PhoneMenuRow(label = stringResource(Res.string.reader_frame_open_books), action = "set:r.more:books", value = "${open.size}", icon = "books")
    }
    PhoneMenuRow(label = stringResource(Res.string.reader_more_share), action = "set:r.more:export", icon = "share")
    if (state.b("r.ttsSupported") && state.b("r.prep.offered")) {
        val making = state.b("r.prep.running")
        val minutes = state.i("r.prep.minutes")
        PhoneMenuRow(
            label = stringResource(if (making) Res.string.tools_prepare_stop else Res.string.tools_prepare_chapter), action = "ttsPrepare", icon = "speak",
            leadsOn = !making,
            value = when {
                !making -> ""
                minutes > 0 -> "${percent(state.i("r.prep.percent"))} · ${stringResource(Res.string.tools_prepare_left, minutes)}"
                else -> percent(state.i("r.prep.percent"))
            },
        )
    }
    // What is done with the page of a book of fixed pages itself: its words chosen, read as text or looked for, and what the pen left on it.
    if (book.fixed && state.b("r.searchSupported")) PhoneMenuRow(label = stringResource(Res.string.tools_select_text), action = "pdfSelect", icon = "select",
        leadsOn = false, modifier = Modifier.testTag("reader-menu-select-text"))
    if (book.f == "PDF") {
        PhoneMenuRow(label = stringResource(Res.string.tools_pdf_text_view), action = "pdfText", icon = "reflow")
        PhoneMenuRow(label = stringResource(Res.string.reader_scan_title), action = "pdfOcr", icon = "search")
    }
    if (book.fixed) PhoneMenuRow(label = stringResource(Res.string.reader_pen_marks_yours), action = "inkMarks", icon = "edit",
        modifier = Modifier.testTag("reader-menu-pen-marks"))
    PhoneMenuRow(label = stringResource(Res.string.reader_more_settings), action = "set:r.more:settings", icon = "settings")
    PhoneMenuRow(label = stringResource(Res.string.reader_frame_close_book), action = "tabclose:${book.id}", leadsOn = false, icon = "close")
}

/** The page of the menu's rest on which the place in the book is seen and changed. */
internal const val PLACE_PAGE = "place"

/**
 * The place in the book, on a page of its own: the way back after a jump, a box to type a page
 * number in with the chapter that page lies in, the book's line with its chapters and the reader's
 * own marks, and the way to the larger map of them.
 */
@Composable
private fun PhonePlacePage(state: UiState) {
    val dispatch = LocalDispatch.current
    val focus = LocalFocusManager.current
    val epub = state.b("r.epub")
    val page = state.screenPage
    val count = state.screenPages.coerceAtLeast(1)
    val chapters = state.document.chapters
    val shut = tr("Kapat")
    var typed by remember(page) { mutableStateOf(TextFieldValue(page.toString(), TextRange(0, page.toString().length))) }
    val target = typed.text.toIntOrNull()?.coerceIn(1, count)
    val go = {
        focus.clearFocus()
        if (target != null && target != page) dispatch(typedPageAction(target, flowing = epub))
        dispatch("panel:more")
    }
    // The number is ready to be typed over as the page opens.
    val numberBox = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { numberBox.requestFocus() } }
    MirroredRow(Modifier.fillMaxWidth().height(52.dp).testTag("place-head")) {
        Text(stringResource(Res.string.reader_more_place), Modifier.weight(1f), color = Ink, fontSize = 20.sp, lineHeight = 25.sp,
            fontWeight = FontWeight.ExtraBold, fontFamily = UiFont, letterSpacing = (-0.2).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.size(48.dp).semantics { contentDescription = shut }.eInkAlone().action("panel:more", role = Role.Button), contentAlignment = Alignment.Center) {
            Icon("close", Modifier.size(20.dp), Ink)
        }
    }
    // After a jump the place that was left is one touch away, with its number where it is known.
    if (state.b("r.canReturn")) MirroredRow(
        Modifier.fillMaxWidth().heightIn(min = 50.dp).bottomRule(1.dp, Hairline).testTag("place-return").action("backpos", role = Role.Button),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon("back", Modifier.size(20.dp), Ink)
        Text(stringResource(Res.string.reader_place_return), Modifier.weight(1f), color = Ink, fontSize = 16.sp, lineHeight = 21.sp,
            fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
        val left = state.i("r.returnPage")
        if (left > 0 && left != page) Text(stringResource(Res.string.reader_page_short, left), color = Ink, fontSize = 15.sp, fontFamily = UiFont)
    }
    MirroredRow(Modifier.fillMaxWidth().height(66.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val label = if (epub) stringResource(Res.string.reader_epub_position) else tr("Sayfa")
        BasicTextField(
            typed,
            { next -> typed = next.copy(text = next.text.filter(Char::isDigit).take(count.toString().length)) },
            Modifier.size(width = 96.dp, height = 50.dp).border(2.dp, Accent).focusRequester(numberBox).testTag("place-number").semantics { contentDescription = label },
            textStyle = TextStyle(color = Ink, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont, textAlign = TextAlign.Center),
            cursorBrush = SolidColor(Ink), singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { go() }),
            decorationBox = { inner -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { inner() } },
        )
        Text("/ $count", color = Ink, fontSize = 17.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, fontFamily = UiFont, maxLines = 1, softWrap = false)
        // The chapter the typed page lies in, so the number says where it leads before it is gone to.
        val heading = chapterHeading(chapters, if (epub) state.pageAtShown((target ?: page).coerceIn(1, state.shownPages.coerceAtLeast(1))) else target ?: page)
        Text(heading?.title.orEmpty(), Modifier.weight(1f), color = Ink, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium,
            fontFamily = UiFont, textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    val position = if (epub) state.i("r.progress").toDouble() else page.toDouble()
    var preview by remember(position) { mutableStateOf<Double?>(null) }
    val ticks = buildList {
        add(if (epub) 0.0 else 1.0)
        if (chapters.size <= PHONE_RAIL_MAX_TICKS) chapters.forEach { ch ->
            add(if (epub) (state.shownPageOf(ch.page) - 1) * 100.0 / state.shownPages.coerceAtLeast(1) else ch.page.toDouble())
        }
        add(if (epub) 100.0 else count.toDouble())
    }.distinct()
    val marked = state.list("r.annotations")
    val kept = state.ints("r.bms")
    val places = state.value("r.pos.marks")
    val railMarks = remember(marked, kept, places, state.shownPages, epub) {
        val pages = state.shownPages
        mergeRailMarks(
            marked.filterIsInstance<ReaderResult>().map { item ->
                RailMark(railMarkValue(state.shownPageOf(item, "marks"), pages, epub),
                    if (item.note.isBlank()) RailMarkKind.Highlight else RailMarkKind.Note, "annotationGo:${item.id}")
            } + kept.map { number -> RailMark(railMarkValue(number, pages, epub), RailMarkKind.Bookmark, "bookmarkGo:$number") },
            span = if (epub) 100.0 else (count - 1).toDouble(),
        )
    }
    Box(Modifier.fillMaxWidth().height(54.dp), contentAlignment = Alignment.Center) {
        ChapterProgressRail(
            value = preview ?: position, min = if (epub) 0.0 else 1.0, max = if (epub) 100.0 else count.toDouble(), ticks = ticks,
            reversed = state.rightToLeft,
            onValueChange = { preview = it },
            onValueCommit = { next ->
                preview = null
                if (next != null) dispatch(if (epub) "epubSeek:${next.roundToInt()}" else "set:r.page:${next.roundToInt()}")
            },
            marks = railMarks, onMark = { dispatch(it.action) },
        )
    }
    MirroredRow(Modifier.fillMaxWidth().height(40.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        @Composable
        fun key(name: String, draw: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) =
            MirroredRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                androidx.compose.foundation.Canvas(Modifier.size(10.dp)) { draw() }
                Text(name, color = Ink, fontSize = 13.sp, lineHeight = 18.sp, fontFamily = UiFont, maxLines = 1)
            }
        key(stringResource(Res.string.reader_notes_filter_highlight)) {
            drawCircle(RailHighlight, 4.dp.toPx())
            drawCircle(Ink, 4.dp.toPx(), style = Stroke(1.dp.toPx()))
        }
        key(stringResource(Res.string.reader_index_note_one)) { drawRect(Ink, Offset(1.dp.toPx(), 1.dp.toPx()), Size(8.dp.toPx(), 8.dp.toPx()), style = Stroke(1.5.dp.toPx())) }
        key(tr("Yer imi")) {
            val c = 5.dp.toPx()
            drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(c, 0f); lineTo(c * 2, c); lineTo(c, c * 2); lineTo(0f, c); close() }, Ink)
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.height(40.dp).testTag("place-map").action("bookMap", role = Role.Button), contentAlignment = Alignment.Center) {
            Text(stringResource(Res.string.reader_place_larger) + " ›", color = Ink, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold,
                fontFamily = UiFont, maxLines = 1)
        }
    }
    Box(
        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp).height(52.dp).background(Ink).testTag("place-go").semantics { role = Role.Button }
            .clickable(onClick = go),
        contentAlignment = Alignment.Center,
    ) { Text(stringResource(Res.string.reader_goto_go), color = Paper, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = UiFont) }
}
