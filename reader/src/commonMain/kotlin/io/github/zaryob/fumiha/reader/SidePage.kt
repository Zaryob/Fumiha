package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.TitleFont
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.raisedBox
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.registerOverlayBounds
import io.github.zaryob.fumiha.core.ui.eInkPress
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.otherTarget
import io.github.zaryob.fumiha.state.packStates
import io.github.zaryob.fumiha.state.readerPenTips
import io.github.zaryob.fumiha.state.InkProjection
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

/** The row under a page that says what the page is and where the reader is in it. */
internal val PaneStatusHeight = 48.dp

/**
 * What stands beside the book: nothing (""), the notebook ("text"), a page of a book ("doc"), the
 * list a second book is chosen from ("other") or the translation ("translate").
 */
internal fun UiState.sideKind(): String = s("r.split").let { if (it == "ink") "text" else it }

/**
 * A second book open beside the first and read as it would be alone: its own state, where what is
 * done on it goes, and its page. The first book keeps what the two share: what stands beside what,
 * and how the pages are laid.
 */
class ReaderCompanion(
    val state: UiState,
    val dispatch: (String) -> Unit,
    val pageContent: @Composable (Modifier) -> Unit,
    /** Sets a line drawn over this book's words on them, as the book's own reader does; null leaves it as drawn. */
    val snapMark: ((List<io.github.zaryob.fumiha.engine.InkSample>, String) -> List<List<io.github.zaryob.fumiha.engine.InkSample>>)? = null,
)

/** Whether the page of [book], as it is read now, can be written on. */
internal fun UiState.pageTakesInk(book: DemoBook): Boolean {
    val live = catalog != null
    val reflowPdf = live && book.fixed && s("r.pdf.layout") == "reflow" && i("r.pdf.grid") <= 1
    return (book.fixed && !reflowPdf) || (live && b("r.epub"))
}

/** A whole second reader stands beside the book: a book with its own place, marks and menu. */
fun UiState.besideReader(): Boolean = sideKind() == "doc" && b("r.compare.reader")

/** Of the two readers side by side, this state is the one standing in the side page's place. */
fun UiState.readsBeside(): Boolean = besideReader() && b("r.compare.here")

/**
 * The state of the reader standing beside the first, as the screen is drawn from it while its book
 * is the one last touched: its own, with what the first reader keeps for both laid over it.
 * [title] and [place] name the first reader's book and where it is.
 */
fun besideFrontView(own: UiState, first: UiState, title: String, place: String): UiState = own.update(
    "r.split" to "doc",
    "r.splitStyle" to first.value("r.splitStyle"),
    "r.splitSwap" to first.value("r.splitSwap"),
    "r.splitRatio" to first.value("r.splitRatio"),
    "r.compare" to mapOf("reader" to true, "here" to true, "book" to first.i("r.book"), "title" to title, "place" to place),
)

/**
 * Whether [action] is about what stands beside the book or how the two pages are laid. The first
 * reader keeps that for both, so it is the one to be told, whichever book the menu is open on.
 */
fun isBesideFrameAction(action: String): Boolean {
    val command = action.substringBefore(':')
    val payload = action.substringAfter(':', "")
    return command == "split" || command == "compare" ||
        ((command == "set" || command == "tog") && payload.substringBefore(':').let { it == "r.split" || it == "r.splitStyle" || it == "r.splitSwap" || it == "r.splitRatio" })
}

/** Whether [action], put by the reader standing beside the first, takes that reader's place beside it away. */
fun besideFrameActionEnds(action: String): Boolean {
    val command = action.substringBefore(':')
    return command == "split" || command == "compare" || action == "set:r.split:null"
}

/**
 * Whether the book [asked] of one of two readers side by side is the one the [other] reader has
 * open. One book is never open in both: its handwriting would be kept twice and saved over itself.
 */
fun heldByOtherReader(asked: String, other: String?): Boolean = !other.isNullOrEmpty() && asked == other

/** The page beside the book is another page of this same book, so the two are one thing on screen. */
internal fun UiState.sideSameBook(): Boolean =
    sideKind() == "doc" && !b("r.compare.reader") && (catalog == null || i("r.compare.book") == i("r.book"))

/** Two pages of one book that turn together: one thing on screen, with one status line under both. */
internal fun UiState.sideAcross(): Boolean = sideSameBook() && b("r.compare.linked")

/** A book laid out for the page by the reader's own engine can show two of its pages as two columns. */
internal fun UiState.flowTakesSpread(): Boolean = catalog != null && b("r.epub")

/**
 * Whether a flowing book's two columns show in [window]: where it lies wide enough for two pages,
 * and, on a platform that sets them so, where it stands upright and is still wide enough for two
 * readable columns (a large tablet held upright). A phone is never that wide.
 */
internal fun flowTwoPagesFit(window: io.github.zaryob.fumiha.core.ui.WindowLayout): Boolean =
    window.canShowTwoPages || (flowUprightTwoColumnsFit(window.exactWidthDp) && !window.usesSideBar)

/**
 * Whether an upright page [pageWidthDp] wide is set in two columns on this platform. The width is
 * the book view's own when it fills the window, unrounded: the view decides by it, and a page a fraction short of the
 * mark stays in one column.
 */
internal fun flowUprightTwoColumnsFit(pageWidthDp: Float): Boolean =
    flowUprightTwoColumnsMinDp?.let { pageWidthDp >= it.toFloat() } == true

/** [book] is showing two of its pages as the two columns of its layout, with nothing else beside it. */
internal fun UiState.flowSpread(book: DemoBook): Boolean =
    flowTakesSpread() && !book.fixed && sideKind().isEmpty() && s("r.a.cols", "auto") == "2"

/**
 * The columns setting a book laid out for the page goes back to when its second page is closed:
 * what it was [before] the two columns were asked for, unless that would still show two
 * ([autoIsTwo]: "automatic" lays two columns in the view as it is), in which case one.
 */
fun columnsAfterSpread(before: String?, autoIsTwo: Boolean): String = when (before) {
    "auto" -> if (autoIsTwo) "1" else "auto"
    else -> "1"
}

/** The page beside the book has pages of its own to turn. */
internal fun UiState.sideHasPages(): Boolean = sideKind() == "doc" && !b("r.compare.reader") && i("r.compare.total") > 0

/** The menu was opened on the page beside the book, so its title and its place are that page's. */
internal fun UiState.menuOnSide(): Boolean = b("r.menu") && s("r.focus") == "side" && sideHasPages()

/** The action that closes whatever stands beside the book; empty when nothing does. */
internal fun sideCloseAction(state: UiState): String = when (state.sideKind()) {
    "" -> ""
    "doc", "other" -> if (state.catalog != null) "compare:close" else "set:r.split:null"
    else -> "split:${state.sideKind()}"
}

/** The notebook beside the book stays on screen, alone, once the book's page has been closed over it. */
const val NOTEBOOK_STAYS = "notebookOpen:here"

/** [sideCloseAction] for the platforms that close the page beside the book themselves. */
fun sideCloseActionOf(state: UiState): String = sideCloseAction(state)

/** On an upright phone two pages have room only one above the other, so the direction is not asked. */
@Composable
internal fun pagesStackOnly(): Boolean = !io.github.zaryob.fumiha.core.ui.LocalWindowLayout.current.showsSideBySide

/** The paper a page is drawn on, as the reader chose it. */
fun UiState.pagePaper(): Color = when (readingBackground()) {
    "night" -> Color(0xFF121212)
    "sepia" -> Color(0xFFF6EFE2)
    else -> Paper
}

/** The ink a page's own small print is set in. */
internal fun UiState.pageInkColor(): Color = when (readingBackground()) {
    "night" -> Color(0xFFC2C0BA)
    "sepia" -> Color(0xFF5D5344)
    // Full ink on paper: grey type this small is dithered on E Ink and hard to read.
    else -> Ink
}

/**
 * The rule that keeps a half of the status line from its page. While the menu is open for that page
 * the rule is drawn in full ink, and that alone shows which of the two the menu belongs to: the
 * words under it keep the weight and size they have on the single status line, so the two halves
 * stay alike.
 */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.paneStatusRule(marked: Boolean, ink: Color) {
    val rule = (if (marked) PaneRuleMarked else PaneRule).toPx()
    drawRect(if (marked) ink else ink.copy(alpha = 0.35f), Offset.Zero, Size(size.width, rule))
}

/** How far the lower of two stacked pages stands clear of the divider's handle. */
internal val StackedHeadRoom = 8.dp

private val PaneRule = 1.dp
private val PaneRuleMarked = 2.dp

/**
 * One half of the status line, under its own page, kept from the page by [paneStatusRule].
 * [corner] is the room a rounded screen corner takes under it.
 */
@Composable
internal fun PaneStatus(
    state: UiState,
    modifier: Modifier = Modifier,
    marked: Boolean = false,
    corner: Dp = 0.dp,
    sidePadding: Dp = 16.dp,
    /** The paper under the row; a page that has paper of its own keeps it. */
    ground: Color = state.pagePaper(),
    /**
     * Where the reader's own pen bar is drawn, in the root's pixels, when it is. A row the bar
     * really lies over keeps what it says clear of it; any other row is as it always was.
     */
    clearOf: androidx.compose.ui.geometry.Rect? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val ink = state.pageInkColor()
    var own by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val row = own
    // Lying over the row means covering most of its height: a bar that ends at the row's edge does not.
    val over = clearOf?.takeIf {
        row != null && minOf(it.bottom, row.bottom) - maxOf(it.top, row.top) > row.height / 2 && it.left < row.right && it.right > row.left
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val clearLeft = if (over != null && row != null && over.center.x < row.center.x) with(density) { (over.right - row.left).coerceAtLeast(0f).toDp() } else 0.dp
    val clearRight = if (over != null && row != null && over.center.x >= row.center.x) with(density) { (row.right - over.left).coerceAtLeast(0f).toDp() } else 0.dp
    MirroredRow(
        modifier
            .then(if (clearOf != null) Modifier.onGloballyPositioned { own = it.boundsInRoot() } else Modifier)
            .fillMaxWidth()
            .height(PaneStatusHeight + corner)
            .background(ground)
            .paneStatusHead(marked, ink)
            .absolutePadding(left = clearLeft, right = clearRight)
            .padding(start = sidePadding, end = sidePadding, bottom = corner)
            .semantics { if (marked) selected = true },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

/** A line of the status row: the page's name on one side, its place on the other. */
@Composable
internal fun RowScope.PaneStatusText(state: UiState, text: String, fill: Boolean, tag: String? = null) {
    Text(
        text,
        (if (fill) Modifier.weight(1f) else Modifier).then(if (tag != null) Modifier.testTag(tag) else Modifier),
        color = state.pageInkColor(),
        fontSize = 13.sp,
        fontWeight = FontWeight.Normal,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        textAlign = if (fill) TextAlign.Start else TextAlign.End,
    )
}

/**
 * The page that stands beside the book when it is not the notebook: a page of a book, the list a
 * second book is chosen from, or the translation. It is the book page's twin: the same paper and
 * margins, no heading, no tools and no frame of its own, and its half of the status line under it.
 * [ownStatus] is false where one line across serves both pages.
 */
@Composable
internal fun SidePage(
    state: UiState,
    book: DemoBook,
    modifier: Modifier,
    ownStatus: Boolean,
    /** False while a mark's tools take the row's place; its room is kept, see [ownStatus]. */
    statusShown: Boolean = true,
    corner: Dp,
    comparisonContent: (@Composable (Modifier) -> Unit)?,
    /** Room kept at the head of the page for the divider's handle, where the page is the lower of two. */
    headRoom: Dp = 0.dp,
    /** Where the reader's own pen bar is drawn, for the status row it may lie over (see [PaneStatus]). */
    clearOf: androidx.compose.ui.geometry.Rect? = null,
) {
    val kind = state.sideKind()
    val dispatch = sideDispatch()
    val menuOpen = state.b("r.menu")
    Box(
        modifier
            .registerOverlayBounds("splitPane")
            .background(state.pagePaper())
            // A touch no row or button of the page takes is on its ground, and shuts an open menu.
            .pointerInput(menuOpen) { detectTapGestures { if (menuOpen) dispatch("zact:menu") } }
            .clipToBounds()
            .testTag("reader-split-$kind"),
    ) {
        val statusRoom = if (ownStatus) PaneStatusHeight + corner else 0.dp
        val page = Modifier.fillMaxSize().padding(top = headRoom, bottom = statusRoom)
        // Whether the languages of the translation are being chosen: from its status line or from what the page says.
        var choosing by remember(kind) { mutableStateOf(false) }
        when (kind) {
            "doc" -> SideBookPage(state, page, comparisonContent)
            // On a phone the books are chosen on a page of the whole screen, over the two.
            "other" -> if (selectionMenuIsSheet()) PhoneBesideBooks(state, book) else SideBookChooser(state, book, page)
            "translate" -> if (selectionMenuIsSheet()) PhoneBesideTranslation(state, page) { SideTranslation(state, it) } else SideTranslation(state, page) { choosing = true }
        }
        if (ownStatus && statusShown) {
            val place = Modifier.align(Alignment.BottomCenter)
            when (kind) {
                "doc" -> PaneStatus(state, place.action("sideMenu").testTag("side-status"), marked = state.menuOnSide(), corner = corner, clearOf = clearOf) {
                    PaneStatusText(state, state.s("r.compare.title"), fill = true)
                    if (state.sideHasPages()) {
                        PaneStatusText(state, stringResource(Res.string.reader_side_page_of, state.i("r.compare.page", 1),
                            state.i("r.compare.total")), fill = false, tag = "side-page-indicator")
                    }
                }
                "other" -> PaneStatus(state, place, corner = corner, clearOf = clearOf) {
                    PaneStatusText(state, stringResource(Res.string.reader_side_other), fill = true)
                }
                "translate" -> TranslationStatus(state, place, corner, choosing) { choosing = it }
            }
        }
        if (kind == "translate" && choosing && statusShown && !selectionMenuIsSheet()) TranslationLanguages(
            state, Modifier.align(Alignment.BottomCenter).padding(bottom = if (ownStatus) statusRoom else corner)) { choosing = false }
    }
}

@Composable
private fun sideDispatch(): (String) -> Unit {
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    return { dispatch(it) }
}

/**
 * A page of the second book, or another page of this one. A touch at an edge, or a swipe, turns
 * this page alone; a touch in the middle opens the menu for it.
 */
@Composable
private fun SideBookPage(
    state: UiState,
    modifier: Modifier,
    comparisonContent: (@Composable (Modifier) -> Unit)?,
) {
    val dispatch = sideDispatch()
    val total = state.i("r.compare.total")
    Box(modifier) {
        when {
            total > 0 -> {
                val backward = if (state.rightToLeft) 1 else -1
                // The page is drawn first and touched last: its own view would keep a finger for
                // itself. With the pen out the page's handwriting comes to the front instead and
                // takes the pen, handing a finger's tap back as an edge or the middle.
                val penOut = state.b("r.pen.on") && !state.b("r.menu")
                Box(Modifier.fillMaxSize().zIndex(1f)) { comparisonContent?.invoke(Modifier.fillMaxSize().sidePageRibbon(state)) }
                Box(
                    Modifier.fillMaxSize().zIndex(if (penOut) 0f else 2f).testTag("side-page")
                        .pointerInput(backward) {
                            detectTapGestures { at ->
                                val across = at.x / size.width.coerceAtLeast(1)
                                when {
                                    state.b("r.menu") -> dispatch("sideMenu")
                                    across < 1f / 3f -> dispatch("compareTurn:$backward")
                                    across > 2f / 3f -> dispatch("compareTurn:${-backward}")
                                    else -> dispatch("sideMenu")
                                }
                            }
                        }
                        .pointerInput(backward) {
                            var moved = 0f
                            detectDragGestures(
                                onDragStart = { moved = 0f },
                                onDragEnd = {
                                    if (abs(moved) > size.width * .12f) {
                                        dispatch("compareTurn:${if (moved < 0) -backward else backward}")
                                    }
                                },
                            ) { change, amount ->
                                change.consume()
                                moved += amount.x
                            }
                        },
                )
            }
            state.b("r.compare.error") -> SideNotice(state, stringResource(Res.string.reader_compare_error))
            state.b("r.compare.loading") -> SideNotice(state, stringResource(Res.string.reader_opening))
        }
    }
}

/** A few words in the middle of the page, where the page itself has nothing to show yet. */
@Composable
private fun SideNotice(state: UiState, text: String) {
    Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
        Text(text, color = state.pageInkColor(), fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center)
    }
}

/** The books of the library in the order they stand beside this one: the one read last first. */
internal fun besideCandidates(books: List<DemoBook>, own: Int, query: String): List<DemoBook> {
    val wanted = query.trim().lowercase()
    return books.asSequence()
        .filter { it.id != own }
        .filter { wanted.isEmpty() || wanted in it.t.lowercase() || wanted in it.a.lowercase() }
        .sortedWith(compareByDescending<DemoBook> { it.openedAt }.thenByDescending { it.addedAt }.thenBy { it.t })
        .toList()
}

/** Every other book of the library, listed on the page it will open on, with a line to search them by. */
@Composable
private fun SideBookChooser(state: UiState, book: DemoBook, modifier: Modifier) {
    var query by remember { mutableStateOf("") }
    val all = remember(state.books, book.id) { besideCandidates(state.books, book.id, "") }
    val candidates = remember(all, query) { if (query.isBlank()) all else besideCandidates(all, book.id, query) }
    Column(modifier.padding(start = 22.dp, end = 22.dp, top = 20.dp)) {
        Text(
            stringResource(Res.string.reader_side_choose_book),
            Modifier.padding(bottom = 10.dp),
            color = state.pageInkColor(), fontFamily = TitleFont, fontWeight = FontWeight.Bold, fontSize = 19.sp,
        )
        if (all.isEmpty()) {
            Text(stringResource(Res.string.reader_side_no_books), color = state.pageInkColor(), fontSize = 15.sp, lineHeight = 21.sp)
            return@Column
        }
        ReaderField(query, { query = it }, stringResource(Res.string.reader_side_search),
            Modifier.fillMaxWidth().padding(bottom = 6.dp).testTag("side-book-search"))
        if (candidates.isEmpty()) {
            Text(stringResource(Res.string.reader_side_no_match), Modifier.padding(top = 8.dp), color = state.pageInkColor(),
                fontSize = 15.sp, lineHeight = 21.sp)
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("comparison-catalog")) {
            items(candidates, key = { it.id }) { candidate ->
                EntryRow(candidate.t, listOf(candidate.a, candidate.f).filter { it.isNotBlank() }.joinToString(" · "),
                    "compare:${candidate.id}", "open")
            }
        }
    }
}

internal val translationLanguages = listOf("en", "tr", "de", "fr", "es", "it", "ja", "ru", "ar", "zh")

/** A language's name in the reader's own language; a code that has no name here is shown as it is. */
@Composable
internal fun languageName(code: String): String = when (code.lowercase()) {
    "en" -> stringResource(Res.string.reader_lang_en)
    "tr" -> stringResource(Res.string.reader_lang_tr)
    "de" -> stringResource(Res.string.reader_lang_de)
    "fr" -> stringResource(Res.string.reader_lang_fr)
    "es" -> stringResource(Res.string.reader_lang_es)
    "it" -> stringResource(Res.string.reader_lang_it)
    "ja" -> stringResource(Res.string.reader_lang_ja)
    "ru" -> stringResource(Res.string.reader_lang_ru)
    "ar" -> stringResource(Res.string.reader_lang_ar)
    "zh" -> stringResource(Res.string.reader_lang_zh)
    // A language the translator does not know comes with its name from the platform.
    else -> if (code.length > 3) code else code.uppercase()
}

/** The codes named in a list such as "en + tr", in the order they stand. */
internal fun languageCodesIn(text: String): List<String> =
    text.split(Regex("[^A-Za-z]+")).map { it.lowercase() }.filter { it.length in 2..3 }.distinct()

/**
 * The translation of the page being read, paragraph for paragraph, set as the book's own text is.
 * What the translation still needs, a language pack or a language it knows, is said in its place.
 * A touch on it opens the menu for the book.
 */
@Composable
private fun SideTranslation(state: UiState, modifier: Modifier, onChooseLanguage: () -> Unit = {}) {
    val dispatch = sideDispatch()
    val src = state.s("r.translate.src", "en").ifBlank { "en" }
    val dst = state.s("r.translate.dst", "tr").ifBlank { "tr" }
    val status = state.s("r.translate.status")
    val result = state.s("r.translate.text")
    val unsupported = state.s("r.translate.unsupportedLang")
    val ink = state.pageInkColor()
    // A touch opens the book's menu; a drag across the page is not a touch, and with the pen out a
    // stroke that strays here from the book opens nothing.
    val menu = if (state.b("r.pen.on") && !state.b("r.menu")) Modifier else Modifier
        .pointerInput(Unit) { detectTapGestures { dispatch("zact:menu") } }
        .pointerInput(Unit) { detectDragGestures { change, _ -> change.consume() } }
    val phone = selectionMenuIsSheet()
    if (phone && unsupported.isBlank() && packStateShown(status)) {
        val watch = rememberPackWatch(status, state.s("r.translate.missing"), src, dst)
        val other = otherTarget(src, dst, state.packStates())
        Box(modifier.then(menu).verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 20.dp), contentAlignment = Alignment.Center) {
            PhonePackState(status, watch, page = true, ink, onDownload = { dispatch("translateDownload:$it") },
                onAgain = { dispatch("translatePage") }, onBack = {}, onGiveUp = { dispatch("translatePackStop:") },
                other = other, onOther = { dispatch("translateLang:dst:$other") })
        }
        return
    }
    if (tabletLayout()) {
        val watch = rememberPackWatch(status, state.s("r.translate.missing"), src, dst)
        val notice = translationNotice(status, unsupported.isNotBlank(), result.isNotBlank(), watch.slow, watch.coming)
        if (notice != null) {
            TabletTranslationNotice(state, notice, watch, src, dst, modifier.then(menu), onChooseLanguage)
            return
        }
    }
    @Composable fun said(title: String, body: String, buttons: @Composable () -> Unit = {}) {
        Column(
            modifier.then(menu).padding(horizontal = 26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        ) {
            if (title.isNotEmpty()) Text(title, color = ink, fontFamily = TitleFont, fontWeight = FontWeight.Bold,
                fontSize = 19.sp, lineHeight = 25.sp, modifier = Modifier.testTag("side-translate-title"))
            if (body.isNotEmpty()) Text(body, color = ink, fontSize = 15.sp, lineHeight = 21.sp)
            buttons()
        }
    }
    when {
        unsupported.isNotBlank() -> said(
            stringResource(Res.string.reader_side_unsupported_title, languageName(unsupported)),
            stringResource(if (phone) Res.string.reader_beside_unsupported_body else Res.string.reader_side_unsupported_body),
        )
        status == "need_model" -> {
            val missing = languageCodesIn(state.s("r.translate.missing")).ifEmpty { listOf(dst) }
            val names = missing.map { languageName(it) }.joinToString(" + ")
            said(stringResource(Res.string.reader_side_pack_title, names), stringResource(Res.string.reader_side_pack_body)) {
                Column(Modifier.widthIn(max = 360.dp).fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    T(stringResource(Res.string.reader_translate_download_wifi), "translateDownload:wifi", Modifier.fillMaxWidth(),
                        primary = true, wrapLabel = true)
                    T(stringResource(Res.string.reader_side_pack_mobile), "translateDownload:any", Modifier.fillMaxWidth(), wrapLabel = true)
                }
            }
        }
        status == "same_lang" -> said(
            stringResource(Res.string.reader_side_same_lang_title, languageName(src)),
            stringResource(Res.string.reader_translate_same_lang, languageName(src)),
        )
        status == "downloading" -> said("", stringResource(Res.string.reader_translate_downloading))
        status == "waiting_wifi" -> said(stringResource(Res.string.reader_pack_wifi), stringResource(Res.string.reader_pack_wifi_body, 30)) {
            T(stringResource(Res.string.reader_side_pack_mobile), "translateDownload:any", wrapLabel = true)
        }
        status == "offline" -> said(stringResource(Res.string.reader_pack_offline), stringResource(Res.string.reader_pack_offline_body)) {
            T(stringResource(Res.string.tools_translate_retry), "translatePage", wrapLabel = true)
        }
        status == "translating" && result.isBlank() -> said("", stringResource(Res.string.reader_translate_working))
        status == "empty" -> said("", stringResource(Res.string.reader_translate_empty))
        status == "error" -> said("", state.s("r.translate.error").ifBlank { stringResource(Res.string.reader_translate_error) }) {
            T(stringResource(Res.string.tools_translate_retry), "translatePage", wrapLabel = true)
        }
        phone -> PhoneTranslationText(result.split('\n').map { it.trim() }.filter { it.isNotEmpty() }, ink, modifier.then(menu))
        else -> Column(
            modifier.then(menu).verticalScroll(rememberScrollState()).padding(start = 26.dp, end = 26.dp, top = 28.dp, bottom = 12.dp)
                .testTag("side-translate-text"),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            result.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.forEach { paragraph ->
                Text(paragraph, style = TextStyle(
                    color = ink, fontFamily = FontFamily.Serif, fontSize = 16.sp, lineHeight = 25.sp,
                    textAlign = TextAlign.Justify, textIndent = TextIndent(19.sp),
                ))
            }
        }
    }
}

/** The translation's half of the status line: what it is, and the two languages, which a touch changes. */
@Composable
private fun TranslationStatus(
    state: UiState, modifier: Modifier, corner: Dp,
    /** Whether the languages stand open over the page, and what opens and shuts them. */
    choosing: Boolean, onChoosing: (Boolean) -> Unit,
) {
    val dispatch = sideDispatch()
    val src = state.s("r.translate.src", "en").ifBlank { "en" }
    val dst = state.s("r.translate.dst", "tr").ifBlank { "tr" }
    // A phone has the languages at the head of the page; here is only the way to translate it anew.
    if (selectionMenuIsSheet()) {
        PaneStatus(state, modifier, corner = corner) {
            PaneStatusText(state, stringResource(Res.string.reader_side_translation), fill = true)
            Box(Modifier.heightIn(min = PaneStatusHeight).testTag("side-translate-again").clickable(role = Role.Button) { dispatch("translatePage") },
                contentAlignment = Alignment.Center) { Text(stringResource(Res.string.reader_translate_refresh), color = state.pageInkColor(), fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
        }
        return
    }
    val pair = stringResource(
        Res.string.reader_side_language_pair,
        languageName(state.s("r.translate.unsupportedLang").ifBlank { src }),
        languageName(dst),
    )
    PaneStatus(state, modifier, corner = corner) {
        PaneStatusText(state, stringResource(Res.string.reader_side_translation), fill = true)
        Row(
            Modifier.heightIn(min = PaneStatusHeight).testTag("side-translate-pair")
                .semantics { contentDescription = pair }
                .clickable(role = Role.Button, interactionSource = null, indication = eInkPress()) { onChoosing(!choosing) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("$pair ${if (choosing) "⌃" else "⌄"}", color = state.pageInkColor(), fontSize = 13.sp, maxLines = 1,
                softWrap = false, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The two languages of the translation, open over the foot of the page, so that the page keeps its size and place. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TranslationLanguages(state: UiState, modifier: Modifier, onDone: () -> Unit) {
    val dispatch = sideDispatch()
    val src = state.s("r.translate.src", "en").ifBlank { "en" }
    val dst = state.s("r.translate.dst", "tr").ifBlank { "tr" }
    // A language once chosen, the list has done its work and goes.
    val chosen: (String) -> Unit = { action ->
        if (action.isNotEmpty()) {
            dispatch(action)
            onDone()
        }
    }
    Column(
        modifier.fillMaxWidth()
            .heightIn(max = 560.dp).raisedBox(1.5.dp).consumeBackgroundTaps()
            .verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 10.dp).testTag("side-translate-languages"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        androidx.compose.runtime.CompositionLocalProvider(LocalDispatch provides chosen) {
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                T("⇄", "translateSwap", horizontalPadding = 12.dp)
                T(stringResource(Res.string.reader_translate_refresh), "translatePage", Modifier.weight(1f), wrapLabel = true)
                T("✕", "", Modifier.clickable(role = Role.Button) { onDone() }, horizontalPadding = 12.dp)
            }
            listOf("src" to stringResource(Res.string.reader_side_translate_from), "dst" to stringResource(Res.string.reader_side_translate_to))
                .forEach { (side, label) ->
                    val active = if (side == "src") src else dst
                    Text(label, color = InkSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        translationLanguages.forEach { code ->
                            T(languageName(code), if (code == active) "" else "translateLang:$side:$code", selected = code == active,
                                horizontalPadding = 10.dp, fontSize = 13)
                        }
                    }
                }
        }
    }
}

/** The tools that write on the page beside the book: the pens, the eraser and what is drawn with them. */
private val sidePenTools = setOf("eraser", "shapes", "underline", "strike")

/** The action a pen stroke, an erasure or an undone step is sent as when it belongs to the page beside the book. */
fun sideInkAction(action: String): String = when (action.substringBefore(':')) {
    "ink", "eraseInkAt", "eraseInkBatch", "undo", "redo" -> "side:$action"
    else -> action
}

/** Where the handwriting of the page beside the book is kept: that book's own key and that page's own number. */
fun UiState.sideInkPath(): String = "r.ink.${i("r.compare.book")}:${i("r.compare.page", 1)}"

/**
 * The handwriting on the page beside the book, and the pen on it. The platform lays this over the
 * page it draws, with [projection] saying where the paper lies inside it. The strokes are kept
 * with the book that page belongs to, under that page's own number, exactly as they are when that
 * book is the one being read; so what is written here is there when the book is opened, and what
 * was written there shows here. A finger still turns the page at its edges and opens its menu in
 * the middle.
 */
@Composable
fun SidePageInk(state: UiState, projection: InkProjection, modifier: Modifier = Modifier) {
    if (state.catalog == null || !state.sideHasPages()) return
    val book = state.i("r.compare.book")
    val page = state.i("r.compare.page", 1)
    val tool = state.s("r.pen.tool", "pen")
    val writes = state.b("r.pen.on") && !state.b("r.menu") && !state.liveNoteOpen() && (tool in readerPenTips || tool in sidePenTools)
    // The layer that draws and takes ink reads the book and page it belongs to from the state it is
    // given, so it is handed this page's.
    val view = remember(state, projection, book, page) {
        state.update("r.book" to book, "r.page" to page, "r.epub" to false, "r.inkProjection" to projection, "r.inkPage" to page)
    }
    if (!writes && view.ink().isEmpty()) return
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    val backward = if (state.rightToLeft) 1 else -1
    // The page beside the book follows the one finger rule too: where a finger writes, its tap is
    // the tool's own, and reaches the reader only to fold an open pen panel.
    val fingerWrites = fingerWritesWithPen(
        penOut = writes, nativeStylus = LocalNativeStylusInput.current,
        penOnly = LocalPenOnlyDrawing.current, touchLock = state.penPalmLock(),
        besidePen = LocalFingerBesidePen.current, barOpen = state.penExpanded(),
    )
    val pageTap: (androidx.compose.ui.geometry.Offset, Int) -> Unit = { _, zone ->
        when {
            state.penToolsOpen() -> dispatch("penFold")
            zone % 3 == 0 -> dispatch("compareTurn:$backward")
            zone % 3 == 2 -> dispatch("compareTurn:${-backward}")
            else -> dispatch("sideMenu")
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalDispatch provides { action: String -> dispatch(sideInkAction(action)) },
        LocalNotebookPen provides null,
        LocalMarkSnapper provides null,
    ) {
        InkLayer(
            view,
            modifier.registerOverlayBounds("sideInkViewport").clipToBounds(),
            onFingerTap = fingerTapWithPen(fingerWrites, state.penToolsOpen(), pageTap),
            sharedPen = false,
            bookPen = writes,
        )
    }
}
