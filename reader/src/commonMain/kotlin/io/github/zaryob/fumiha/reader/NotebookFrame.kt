package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.TitleFont
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.Choice
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.Segment
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.paperTemplateName
import io.github.zaryob.fumiha.core.ui.registerOverlayBounds
import io.github.zaryob.fumiha.core.ui.roundCornerRoom
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.core.ui.eInkPress
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.UiState
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** The papers offered on the look page itself; every other one is a touch further, among the templates. */
private val quickPapers = listOf("dot", "ruled", "grid", "blank")

/**
 * The book a notebook belongs with: the one it was made for or is used from ([notebookBook], 0 for
 * none), else, for a notebook opened over a book's pages ([overBook]), the book it lies over.
 */
internal fun notebookLinkedBook(books: List<DemoBook>, notebookBook: Int, readerBook: Int, overBook: Boolean): DemoBook? =
    books.firstOrNull { it.id == notebookBook && notebookBook > 0 }
        ?: books.firstOrNull { it.id == readerBook }?.takeIf { overBook }

/** Where the way back on the notebook's top bar leads from each place the notebook can stand in. */
internal fun notebookLeaveAction(placement: String): String = when (placement) {
    "overlay" -> "scrapClose"
    "split" -> "lib"
    else -> "back"
}

/**
 * The notebook's menu, in the frame a book's menu has. With [top] it is the bar over the page: the
 * way back to where the notebook was opened from, and its name. Otherwise it is the panel at the
 * foot: where the notebook is open, and under it the four pages in the places a book has them:
 * its pages, how it looks, what stands beside it, and the rest. [placement] is where the notebook
 * stands: "full", "overlay", "window", "split" beside a book, or "pair" beside another notebook.
 */
@Composable
internal fun NotebookMenu(
    host: NotebookHost,
    state: UiState,
    frame: NotebookFrameState,
    placement: String,
    top: Boolean,
    modifier: Modifier,
    dispatch: (String) -> Unit,
    canOpenWindow: Boolean,
) {
    val book = host.scrapbook
    val notebooks = state.studyNotebooks()
    val active = notebooks.firstOrNull { it.id == book.notebookId } ?: notebooks.firstOrNull { it.id == state.s("notes.active") }
    val title = active?.title ?: stringResource(Res.string.scrap_notebook)
    val leave = notebookLeaveAction(placement)
    val phoneAlone = frame.phoneAlone()
    if (top && phoneAlone) return
    if (top) {
        MirroredRow(
            modifier
                .fillMaxWidth()
                .heightIn(min = MenuTopBarHeight)
                .registerOverlayBounds("notebookTopBar")
                .background(Paper)
                .consumeBackgroundTaps()
                .bottomRule(1.5.dp)
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .testTag("notebook-top-bar"),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // A window of its own closes with the system's window control, not with a button of ours.
            if (placement != "window") {
                val backLabel = stringResource(if (placement == "overlay") Res.string.scrap_back_to_book else Res.string.scrap_back)
                Box(
                    Modifier.size(48.dp).testTag("notebook-back").semantics { contentDescription = backLabel }
                        .eInkAlone().clickable(role = Role.Button, interactionSource = null, indication = eInkPress()) {
                            frame.close()
                            dispatch(leave)
                        },
                    contentAlignment = Alignment.Center,
                ) { Icon("back", Modifier.size(20.dp), Ink) }
            }
            Text(
                title,
                Modifier.weight(1f).padding(horizontal = if (placement == "window") 12.dp else 4.dp).testTag("notebook-menu-title"),
                color = Ink, fontFamily = TitleFont, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 21.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        return
    }
    val notebookTemplate = active?.template ?: state.noteTemplate()
    val readerBook = state.books.firstOrNull { it.id == state.i("r.book") }
    val linked = notebookLinkedBook(state.books, active?.book ?: 0, state.i("r.book"), overBook = placement == "overlay")
    // What the menu's rows ask for: its own pages and what is done to the notebook are answered
    // here; everything else goes on to where a book's menu sends it.
    val ask: (String) -> Unit = { action ->
        val own = action.substringAfter("nb:", "")
        when {
            action == "set:r.more:null" -> frame.sub = ""
            action.startsWith("set:r.more:") -> frame.sub = action.substringAfterLast(':')
            // A list that opens on the page itself needs the menu out of its way.
            action == "set:r.menu:false" -> frame.close()
            action == "rotateScreen" -> {
                frame.close()
                dispatch(action)
            }
            !action.startsWith("nb:") -> dispatch(action)
            own.startsWith("panel:") -> frame.show(own.substringAfter(':'))
            own.startsWith("sub:") -> frame.sub = own.substringAfter(':')
            // The paper of the page that is open, as the templates' own first choice is.
            own.startsWith("paper:") -> if (book.loaded) host.applyTemplateToCurrentPage(own.substringAfter(':'))
            own == "template" -> if (book.loaded) {
                frame.close()
                frame.asked = "template"
            }
            own.startsWith("beside:") -> {
                frame.close()
                dispatch("noteBeside:${own.substringAfter(':')}")
            }
            own.startsWith("pair:") -> {
                frame.close()
                dispatch("$NOTEBOOK_PAIR_OPEN:${own.substringAfter(':')}")
            }
            own == "pairClose" -> {
                frame.close()
                dispatch(NOTEBOOK_PAIR_CLOSE)
            }
            own == "export" -> {
                frame.close()
                dispatch("exportStudyNote")
            }
            own == "highlights" -> {
                frame.close()
                if (placement == "split") dispatch("scrapHighlights") else frame.highlights = !frame.highlights
            }
            own == "window" -> {
                frame.close()
                dispatch("notebookOpenWindow")
            }
            own == "settings" -> {
                frame.close()
                dispatch("go:settings")
            }
            own == "leave" -> {
                frame.close()
                dispatch(when (placement) {
                    "split", NOTEBOOK_TAB -> sideCloseAction(state)
                    // Beside another notebook this one closes and the other stays.
                    "pair" -> NOTEBOOK_PAIR_LEAVE
                    else -> leave
                })
            }
        }
    }
    val window = LocalWindowLayout.current
    val viewportHeight = window.heightDp.dp
    // A low screen shows either the page or the panel: half of each was too little of both.
    val bodyMax = (if (window.isShortWindow) viewportHeight - 56.dp - 70.dp else viewportHeight * .55f - 64.dp).coerceAtLeast(110.dp)
    val panel = frame.panel
    val sub = frame.sub
    // Back leaves a page of the menu for the page it came from, and the menu for the notebook's page.
    PlatformBackHandler(showsBeneath = frame.sub.isEmpty(), overPage = phoneAlone) { if (frame.sub.isNotEmpty()) frame.sub = "" else frame.close() }
    if (phoneAlone) {
        val place = modifier.registerOverlayBounds("notebookMenu")
        if (panel == "pages") PhoneNotebookPages(host, book, notebookTemplate, state.color, place.fillMaxSize()) { frame.close() }
        else CompositionLocalProvider(LocalDispatch provides ask) {
            PhoneNotebookMore(
                title, linked.takeIf { placement == "full" }, templateName(host, book.page.template ?: notebookTemplate), renaming = sub == "rename",
                // The sheet beside a book has no line of its own to say its pages; what stands beside what is in the book's menu.
                pages = if (placement == "split" && book.loaded) "${book.pageIndex + 1} / ${book.pages.size.coerceAtLeast(1)}" else "",
                beside = placement != "window" && placement != "split" && placement != NOTEBOOK_TAB, window = canOpenWindow && placement != "window", closes = placement != "window", modifier = place,
                rename = { name ->
                    if (name.isNotEmpty() && active != null && name != title) dispatch("noteRename:${active.id}:$name")
                    frame.sub = ""
                },
            ) { frame.close() }
        }
        return
    }
    val tablet = tabletLayout()
    CompositionLocalProvider(LocalDispatch provides ask) {
        Column(
            modifier
                .fillMaxWidth()
                // A page number or a name typed here stays in sight above the keyboard.
                .imePadding()
                .registerOverlayBounds("notebookMenu")
                // On a tablet the panel casts a soft shadow on the page; elsewhere it is ruled off.
                .then(if (tablet) Modifier.risenEdge() else Modifier)
                .background(Paper)
                .then(if (tablet) Modifier else Modifier.topRule(1.dp))
                .consumeBackgroundTaps()
                .testTag("notebook-menu"),
        ) {
            // Beside a book the menu says under which of the two pages it stands, as the book's does.
            if (placement == "split" && panel.isEmpty() && readerBook != null) MenuPageHalves(state, readerBook, onNotebook = true)
            val list = panel == "more" || panel == "split"
            // The books to choose from are a list of their own length; it scrolls inside the page.
            val chooser = panel == "split" && (sub == "books" || sub == "notebooks")
            val panelBox = if (chooser) {
                Modifier.fillMaxWidth().height((viewportHeight * .44f - 64.dp).coerceIn(minOf(300.dp, bodyMax), bodyMax))
            } else {
                Modifier.fillMaxWidth().heightIn(max = bodyMax).verticalScroll(key(panel, sub) { rememberScrollState() })
            }
            Column(
                panelBox
                    .padding(horizontal = 22.dp, vertical = if (list) 6.dp else 12.dp)
                    .clipToBounds()
                    .testTag("notebook-menu-panel"),
                verticalArrangement = Arrangement.spacedBy(if (panel == "more") 0.dp else if (panel.isEmpty()) 2.dp else 10.dp),
            ) {
                when (panel) {
                    "pages" -> NotebookPagesPage(host, book, notebookTemplate, state.color) { index ->
                        book.goTo(index)
                        frame.close()
                    }
                    "look" -> NotebookLookPage(state, sub, book.page.template ?: notebookTemplate)
                    "split" -> if (placement == "split") {
                        // Beside a book, what stands beside what is the screen's, not this page's: the same rows a book shows.
                        if (readerBook != null) SplitControls(state, readerBook)
                    } else NotebookBesidePage(state, sub, linked, book.notebookId, paired = placement == "pair",
                        // Only a notebook on its own screen has room for another beside it; over a book's pages it has none.
                        canPair = (placement == "full" || placement == "pair") && state.b("notes.pairs"))
                    "more" -> NotebookMorePage(state, sub, placement, canOpenWindow, active?.id.orEmpty(), title) { frame.sub = "" }
                    else -> NotebookPlace(book, title)
                }
            }
            val corner = roundCornerRoom()
            MirroredRow(
                // The rule belongs to the strip: drawn under the panel it scrolled out of sight with a long one.
                Modifier.fillMaxWidth().topRule(1.dp).padding(start = corner / 2, end = corner / 2, bottom = corner)
                    .height(if (LocalDensity.current.fontScale > 1.3f) 84.dp else 66.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                val cell = Modifier.weight(1f)
                MenuStripButton("grid", stringResource(Res.string.scrap_menu_pages), "nb:panel:pages", panel == "pages", cell, tag = "notebook-menu-pages")
                MenuStripButton("aa", tr("Görünüm"), "nb:panel:look", panel == "look", cell, tag = "notebook-menu-look")
                // A window of its own holds one notebook and nothing beside it.
                if (placement != "window") {
                    MenuStripButton("split", stringResource(Res.string.reader_menu_split), "nb:panel:split", panel == "split", cell, tag = "notebook-menu-split")
                }
                MenuStripButton("more", stringResource(Res.string.reader_menu_more), "nb:panel:more", panel == "more", cell, tag = "notebook-menu-more")
            }
        }
    }
}

/** Where the notebook is open: its name and page on one line, and a rail that goes through its pages. */
@Composable
private fun NotebookPlace(book: ScrapbookController, title: String) {
    val count = book.pages.size.coerceAtLeast(1)
    val page = book.pageIndex + 1
    var typing by remember(book.notebookId) { mutableStateOf(false) }
    var preview by remember(page) { mutableStateOf<Double?>(null) }
    val shown = (preview?.roundToInt() ?: page).coerceIn(1, count)
    val typeHint = stringResource(Res.string.reader_frame_type_page)
    MirroredRow(Modifier.fillMaxWidth().heightIn(min = 44.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (typing) {
            InlinePageBox(page = page, maxPage = count, epub = false, label = tr("Sayfa"), go = { book.goTo(it - 1) }, onDone = { typing = false })
        } else {
            // The line is also the way to a page by its number: a touch turns it into a box to type in.
            Row(
                Modifier.weight(1f).heightIn(min = 44.dp).testTag("notebook-position")
                    .semantics(mergeDescendants = true) { contentDescription = typeHint }
                    .clickable(role = Role.Button, interactionSource = null, indication = eInkPress()) { typing = true },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("$title · ", Modifier.weight(1f, fill = false), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    fontFamily = TitleFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$shown / $count", Modifier.eInkPlace(), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = TitleFont,
                    maxLines = 1, softWrap = false)
            }
        }
    }
    if (count > 1) {
        ChapterProgressRail(
            value = preview ?: page.toDouble(),
            min = 1.0,
            max = count.toDouble(),
            // A mark for each page, until there are so many that the marks would rule the rail from end to end.
            ticks = if (count <= RAIL_MAX_PAGE_TICKS) List(count) { it + 1.0 } else listOf(1.0, count.toDouble()),
            onValueChange = { preview = it },
            onValueCommit = { next ->
                preview = null
                if (next != null) book.goTo(next.roundToInt() - 1)
            },
        )
    }
}

private const val RAIL_MAX_PAGE_TICKS = 40

/**
 * The notebook's pages in miniature, in the place a book has its contents. A touch opens a page;
 * the row above does to the open page what its menu used to: copy it, move it, delete it. The
 * last tile adds a page.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotebookPagesPage(
    host: NotebookHost, book: ScrapbookController, notebookTemplate: String, colorScreen: Boolean, onPick: (Int) -> Unit,
) {
    if (!book.loaded) {
        Text(stringResource(Res.string.scrap_loading), color = InkSecondary)
        return
    }
    val last = book.pages.lastIndex
    var confirming by remember(book.notebookId, book.pageIndex) { mutableStateOf(false) }
    if (confirming) {
        // A page with something on it asks before it is deleted.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(Res.string.scrap_delete_page_confirm), Modifier.weight(1f), color = Ink, fontSize = 15.sp,
                fontWeight = FontWeight.Medium)
            BarButton(null, stringResource(Res.string.scrap_cancel), text = true) { confirming = false }
            BarButton(null, stringResource(Res.string.scrap_delete), text = true, emphasized = true,
                modifier = Modifier.testTag("scrapbook-page-delete-confirm")) {
                confirming = false
                book.deletePage()
            }
        }
    } else {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BarButton("copy", stringResource(Res.string.scrap_duplicate_page), text = true,
                modifier = Modifier.testTag("scrapbook-page-duplicate")) { book.duplicatePage() }
            BarButton("left", stringResource(Res.string.scrap_move_page_earlier), text = true, enabled = book.pageIndex > 0,
                modifier = Modifier.testTag("scrapbook-page-earlier")) { book.movePage(book.pageIndex, book.pageIndex - 1) }
            BarButton("right", stringResource(Res.string.scrap_move_page_later), text = true, enabled = book.pageIndex < last,
                modifier = Modifier.testTag("scrapbook-page-later")) { book.movePage(book.pageIndex, book.pageIndex + 1) }
            BarButton("trash", stringResource(Res.string.scrap_delete_page), text = true, enabled = last > 0,
                modifier = Modifier.testTag("scrapbook-page-delete")) {
                if (book.page.isEmpty) book.deletePage() else confirming = true
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("scrapbook-pages-overview")) {
        val gap = 12.dp
        val columns = ((maxWidth + gap) / (PAGE_THUMB_MIN + gap)).toInt().coerceAtLeast(3)
        val cardWidth = (maxWidth - gap * (columns - 1)) / columns
        FlowRow(horizontalArrangement = Arrangement.spacedBy(gap), verticalArrangement = Arrangement.spacedBy(gap)) {
            book.pages.forEachIndexed { index, page ->
                val current = index == book.pageIndex
                PageTile(cardWidth, current, "${index + 1}", stringResource(Res.string.scrap_page_number, index + 1),
                    Modifier.testTag("scrapbook-page-thumb"), onClick = { onPick(index) }) {
                    ThumbnailTemplates(host) {
                        PagePreview(page, notebookTemplate, colorScreen, Modifier.fillMaxWidth())
                    }
                }
            }
            val dashes = frameColour()
            val addLabel = stringResource(Res.string.scrap_add_page)
            PageTile(cardWidth, false, "", addLabel, Modifier.testTag("scrapbook-add-page-tile"), onClick = { book.addPage() }) {
                // The next page has the shape of the last one, drawn as a page that is not there yet.
                val shape = book.pages.lastOrNull()?.let { it.width / it.height } ?: (SCRAP_WIDTH / SCRAP_HEIGHT)
                Box(
                    Modifier.fillMaxWidth().aspectRatio(shape).drawBehind {
                        drawRect(dashes, style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
                    },
                    contentAlignment = Alignment.Center,
                ) { Icon("plus", Modifier.size(22.dp), Ink) }
            }
        }
    }
}

/** One page among the notebook's pages: the page, its number under it, and a frame round the open one. */
@Composable
private fun PageTile(
    width: Dp, current: Boolean, number: String, spoken: String, modifier: Modifier, onClick: () -> Unit, content: @Composable () -> Unit,
) {
    Column(
        modifier.width(width)
            .border(if (current) 2.dp else 0.dp, if (current) frameColour() else androidx.compose.ui.graphics.Color.Transparent, RectangleShape)
            .semantics(mergeDescendants = true) { selected = current; contentDescription = spoken }
            .clickable(role = Role.Button, interactionSource = null, indication = eInkPress(), onClick = onClick)
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        content()
        Text(number, color = if (current) Ink else InkSecondary, fontSize = 13.sp,
            fontWeight = if (current) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
    }
}

private val PAGE_THUMB_MIN = 104.dp

/**
 * How the notebook looks: the open page's paper first, then, under the heading a book's look page
 * has, what belongs to the screen. A page of the screen's own stands alone while it is open.
 */
@Composable
private fun NotebookLookPage(state: UiState, sub: String, paper: String) {
    when (sub) {
        "light" -> {
            SubListBackRow(stringResource(Res.string.reader_menu_light))
            DisplayControls(state)
            return
        }
        "refresh" -> {
            SubListBackRow(stringResource(Res.string.reader_menu_refresh))
            RefreshControls(state)
            return
        }
    }
    LabeledChoices(stringResource(Res.string.scrap_paper)) { modifier ->
        Segment(quickPapers.map { Choice(paperTemplateName(it), "nb:paper:$it", paper == it) }, modifier.testTag("notebook-paper"))
    }
    // Every other paper, one paper for the whole notebook, and the page turned on its side.
    MenuListRow(stringResource(Res.string.scrap_paper_all), "nb:template", Modifier.testTag("scrapbook-template-button"),
        trailing = "${paperTemplateName(paper)} ›")
    ScreenSection(state)
}

/**
 * What comes to stand beside a notebook: the book it belongs with, any other book, or another
 * notebook. A book opens in the reader with this notebook beside it, where the two share the rows
 * a book's own page has; a notebook opens beside this one, each on its own page. The direction is
 * asked here too, so the pages open as they are wanted. With [paired] another notebook stands
 * beside this one already, and the rows that change places with it or close it are here as well.
 */
@Composable
private fun ColumnScope.NotebookBesidePage(
    state: UiState, sub: String, linked: DemoBook?, open: String, paired: Boolean, canPair: Boolean,
) {
    if (sub == "books") {
        SubListBackRow(stringResource(Res.string.reader_side_other))
        NotebookBookChooser(state, linked?.id ?: 0)
        return
    }
    if (sub == "notebooks" && canPair) {
        SubListBackRow(stringResource(Res.string.scrap_beside_notebook))
        NotebookPairChooser(state, open)
        return
    }
    LabeledChoices(stringResource(Res.string.reader_side_beside)) { modifier ->
        Segment(buildList {
            if (linked != null) add(Choice(stringResource(Res.string.scrap_beside_linked), "nb:beside:${linked.id}"))
            add(Choice(stringResource(Res.string.reader_side_other), "nb:sub:books"))
            // Only where two notebooks can stand side by side, each with a reader of its own.
            if (canPair) {
                add(Choice(stringResource(Res.string.scrap_beside_notebook), "nb:sub:notebooks", paired))
            }
        }, modifier.testTag("notebook-side-choices"))
    }
    if (linked != null) Caption(linked.t, Modifier.testTag("notebook-linked-book"))
    // On an upright phone the pages can only stand one above the other, so the question is not put.
    if (!pagesStackOnly()) {
        LabeledSegment(state, stringResource(Res.string.reader_side_direction), "r.splitStyle",
            "h" to stringResource(Res.string.reader_split_side_by_side), "v" to stringResource(Res.string.reader_split_stacked))
    }
    if (paired) {
        MenuListRow(label = stringResource(Res.string.reader_side_swap), action = "tog:r.splitSwap", trailing = "⇄",
            modifier = Modifier.testTag("notebook-pair-swap"))
        MenuListRow(label = stringResource(Res.string.reader_side_close), action = "nb:pairClose", trailing = "✕",
            lastRow = true, modifier = Modifier.testTag("notebook-pair-close"))
    }
}

/** The other notebooks, the one written in last first, with a line to search them by. */
@Composable
private fun ColumnScope.NotebookPairChooser(state: UiState, open: String) {
    var query by remember { mutableStateOf("") }
    val all = remember(state.studyNotebooks(), open) { notebookPairCandidates(state, open, "") }
    val candidates = remember(all, query) { if (query.isBlank()) all else notebookPairCandidates(state, open, query) }
    if (all.isEmpty()) {
        Text(stringResource(Res.string.scrap_beside_no_notebooks), color = Ink, fontSize = 15.sp, lineHeight = 21.sp)
        return
    }
    ReaderField(query, { query = it }, stringResource(Res.string.scrap_beside_notebook_search),
        Modifier.fillMaxWidth().testTag("notebook-pair-search"))
    if (candidates.isEmpty()) {
        Text(stringResource(Res.string.scrap_beside_no_notebook_match), color = Ink, fontSize = 15.sp, lineHeight = 21.sp)
    }
    val beside = state.s("notes.pair")
    LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("notebook-pair-list")) {
        items(candidates, key = { it.id }) { candidate ->
            EntryRow(candidate.title, candidate.bookTitle, "nb:pair:${candidate.id}", "note", selected = candidate.id == beside)
        }
    }
}

/** The books of the library, the one read last first, with a line to search them by. */
@Composable
private fun ColumnScope.NotebookBookChooser(state: UiState, linked: Int) {
    var query by remember { mutableStateOf("") }
    // The book the notebook belongs with has a choice of its own, so it is not listed again.
    val all = remember(state.books, linked) { besideCandidates(state.books, linked, "") }
    val candidates = remember(all, query) { if (query.isBlank()) all else besideCandidates(all, linked, query) }
    if (all.isEmpty()) {
        Text(stringResource(Res.string.reader_side_no_books), color = Ink, fontSize = 15.sp, lineHeight = 21.sp)
        return
    }
    ReaderField(query, { query = it }, stringResource(Res.string.reader_side_search),
        Modifier.fillMaxWidth().testTag("notebook-book-search"))
    if (candidates.isEmpty()) {
        Text(stringResource(Res.string.reader_side_no_match), color = Ink, fontSize = 15.sp, lineHeight = 21.sp)
    }
    LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("notebook-book-list")) {
        items(candidates, key = { it.id }) { candidate ->
            EntryRow(candidate.t, listOf(candidate.a, candidate.f).filter { it.isNotBlank() }.joinToString(" · "),
                "nb:beside:${candidate.id}", "open")
        }
    }
}

/**
 * What is used seldom: the notebook written out as a file, its name, the book's highlights to
 * place on its pages, a window of its own where the system makes them, the settings, and the way
 * out. The pen is not here; its one place is the button on the page.
 */
@Composable
private fun NotebookMorePage(
    state: UiState, sub: String, placement: String, canOpenWindow: Boolean, notebookId: String, title: String, back: () -> Unit,
) {
    if (sub == "rename") {
        SubListBackRow(stringResource(Res.string.scrap_rename))
        val dispatch by rememberUpdatedState(LocalDispatch.current)
        var name by remember(notebookId) { mutableStateOf(title) }
        val save = {
            val trimmed = name.trim()
            if (trimmed.isNotEmpty() && notebookId.isNotEmpty() && trimmed != title) dispatch("noteRename:$notebookId:$trimmed")
            back()
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NotebookNameField(name, { name = it }, Modifier.weight(1f), "notebook-rename-field", onDone = save)
            BarButton(null, stringResource(Res.string.scrap_save), text = true, emphasized = true,
                modifier = Modifier.testTag("notebook-rename-save"), onClick = save)
        }
        return
    }
    if (sub == "settings") {
        // The rows a book's settings page has, as far as they mean something on a notebook's page.
        SubListBackRow(tr("Ayarlar"))
        MenuListRow(tr("Döndür"), "rotateScreen", Modifier.testTag("notebook-rotate"))
        MenuListRow(tr("Tüm ayarlar"), "nb:settings", Modifier.testTag("notebook-all-settings"), lastRow = true)
        return
    }
    val window = placement == "window"
    val rows = buildList<@Composable (Boolean) -> Unit> {
        add { last -> MenuListRow(stringResource(Res.string.scrap_export), "nb:export", lastRow = last) }
        add { last -> MenuListRow(stringResource(Res.string.scrap_rename), "nb:sub:rename", Modifier.testTag("notebook-rename"), lastRow = last) }
        add { last ->
            val shown = if (placement == "split") state.b("r.scrap.highlights") else false
            MenuListRow(stringResource(Res.string.scrap_highlights), "nb:highlights", trailing = if (shown) "${tr("Açık")} ›" else "›", lastRow = last)
        }
        // Only where the system makes windows; a window on its own is not offered from inside one.
        if (canOpenWindow && !window) {
            add { last -> MenuListRow(stringResource(Res.string.scrap_open_window), "nb:window", Modifier.testTag("scrapbook-open-window"), lastRow = last) }
        }
        if (!window) {
            add { last -> MenuListRow(tr("Ayarlar"), "nb:sub:settings", Modifier.testTag("notebook-settings"), lastRow = last) }
            add { last ->
                MenuListRow(stringResource(Res.string.scrap_close_notebook), "nb:leave", Modifier.testTag("notebook-close"), trailing = "✕", lastRow = last)
            }
        }
    }
    rows.forEachIndexed { index, row -> row(index == rows.lastIndex) }
}
