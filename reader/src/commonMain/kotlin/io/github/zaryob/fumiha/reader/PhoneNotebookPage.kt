package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.DisabledInk
import io.github.zaryob.fumiha.core.ui.FootSheet
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalCloth
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.notebookCloth
import io.github.zaryob.fumiha.core.ui.FootLevel
import io.github.zaryob.fumiha.core.ui.FollowsBack
import io.github.zaryob.fumiha.core.ui.LocalFootPanel
import io.github.zaryob.fumiha.core.ui.Leaving
import io.github.zaryob.fumiha.core.ui.rememberFootPanel
import io.github.zaryob.fumiha.core.ui.risesFromFoot
import io.github.zaryob.fumiha.core.ui.roundCornerRoom
import io.github.zaryob.fumiha.core.ui.stripTextSize
import io.github.zaryob.fumiha.notebook.nextTextScale
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.StudyNotebookView
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.notebookCover
import io.github.zaryob.fumiha.state.notebookTabChosen
import org.jetbrains.compose.resources.stringResource

/**
 * A notebook alone on a phone: its pages one under the other, bound in its own cloth, and one bar
 * with everything the page needs, along the foot or, with the phone on its side, down the edge.
 * The bar makes way for whatever is in hand: the pen's own bar, the keyboard's, or what can be done
 * with the piece that was picked. Beside a book on a phone that is opened out it is the same page in
 * its half of the screen: the reader draws the one pen and the notebook's menu there, across both.
 */
@Composable
internal fun PhoneNotebookPage(
    host: NotebookHost, state: UiState, placement: String, frame: NotebookFrameState, notebook: StudyNotebookView?, template: String,
    fingerWrites: Boolean, choosing: Boolean, onChoosing: (Boolean) -> Unit, openMenu: (String) -> Unit, modifier: Modifier,
    dispatch: (String) -> Unit, canOpenWindow: Boolean,
    /** Whether the pages are bound down their left edge; false where a band beside them holds them already. */
    spine: Boolean = true,
) {
    val book = host.scrapbook
    val beside = placement == "split"
    // Behind a tab beside its book the page is as it is alone, but the other tab may be in front of it.
    val tabRoom = LocalNotebookTabRoom.current.takeIf { placement == NOTEBOOK_TAB }
    val away = tabRoom != null && !state.notebookTabChosen()
    // The book's own menu over the two takes the pen and the touch off this page too.
    val held = frame.menu || away || (beside && state.b("r.menu"))
    val cloth = notebookCloth(notebook?.let { notebookCover(it.cover, it.id)?.color } ?: "#1E1D1B")
    val scroll = remember(book.notebookId) { PhonePageScroll() }
    val side = phoneOnSide()
    val typing = book.editing != null
    val placing = book.pending != null
    val writing = book.penBarOpen && !frame.menu && !placing
    val picked = book.selection.isNotEmpty() && !typing && !placing && !book.penBarOpen
    val tabsStand = tabRoom != null && !typing && !placing && !writing
    if (tabRoom != null) {
        NotebookBehindTab(book, frame, state, away, dispatch)
        // A sheet over the page lies over the tabs too.
        SideEffect { tabRoom.stands = tabsStand && !frame.menu && !choosing && !frame.highlights }
        DisposableEffect(tabRoom) { onDispose { tabRoom.stands = false } }
    }
    CompositionLocalProvider(LocalCloth provides cloth) {
        BoxWithConstraints(modifier.background(Paper).consumeBackgroundTaps().clipToBounds().testTag("scrapbook")) {
            val roomy = maxWidth >= 560.dp
            val highlights = frame.highlights && !beside
            if (highlights && !roomy) {
                ScrapbookHighlights(host, state, Modifier.fillMaxSize(), allowDrag = false, onClose = { frame.highlights = false },
                    onPick = { frame.highlights = false })
                return@BoxWithConstraints
            }
            var place by remember { mutableStateOf<Rect?>(null) }
            // How much of the page the bar along its foot covers, the keyboard under it included.
            var foot by remember { mutableStateOf(0) }
            val penBar = place?.let { pageFootRoom(it, LocalNotebookPen.current?.footBar) } ?: 0f
            val covered = maxOf(if (writing) penBar else 0f, if (writing && !typing) 0f else foot.toFloat())
            var view by remember { mutableStateOf(0) }
            Row(Modifier.fillMaxSize().keptAsSheet()) {
                if (highlights) ScrapbookHighlights(host, state, Modifier.weight(.42f).fillMaxHeight(), allowDrag = true,
                    onClose = { frame.highlights = false }, onPick = {})
                Box(Modifier.weight(1f).fillMaxHeight().onGloballyPositioned { place = it.boundsInRoot() }.onSizeChanged { view = it.height }) {
                    if (book.loaded) PhonePageStack(book, state, template, cloth, scroll, covered, fingerWrites, held, dispatch, Modifier.fillMaxSize(), spine) {
                        ScrapSheet(book, book.page.template ?: template, dispatch, state, frame = false, held = held, fingerWrites = fingerWrites,
                            onMenu = { if (frame.menu) frame.close() }, stacked = true)
                    } else Text(stringResource(Res.string.scrap_loading), Modifier.padding(24.dp), color = Ink, fontSize = 15.sp, fontFamily = UiFont)
                }
                if (side) PhonePageRail(host, placement, frame, picked, openMenu, { type(book, scroll, view) }, dispatch)
            }
            // One bar at a time stands at the foot.
            val tabsHigh = with(LocalDensity.current) { PhoneSplitTabsHeight.roundToPx() }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged {
                foot = it.height
                if (tabsStand) tabRoom.foot = (it.height - tabsHigh).coerceAtLeast(0)
            }) {
                if (tabsStand) tabRoom.picture()
                when {
                    typing -> PhoneTypingBar(book)
                    placing -> PhonePlacingBar(book, others = placement != "window" && state.studyNotebooks().size > 1) { onChoosing(true) }
                    writing || side -> Unit
                    picked -> PhoneNotebookFoot { Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                        pickedDeeds(book, dispatch).forEach { deed -> PhoneFootDeed(deed.icon, deed.label, deed.tag, onClick = deed.act) }
                    } }
                    else -> PhonePageFoot(host, state, placement, frame, notebook?.title ?: stringResource(Res.string.scrap_notebook), choosing, onChoosing,
                        openMenu, { type(book, scroll, view - foot) }, dispatch)
                }
            }
            if (typing) PlatformBackHandler(overPage = false) { endTyping(book) } else if (picked) PlatformBackHandler(overPage = false) { book.selection = emptySet() }
            val barMotion = rememberPenBarMotion()
            barMotion.Leaving()
            if (writing && !beside) NotebookPagePen(host, state, Modifier.fillMaxSize(), dispatch, beside = false, motion = barMotion)
            else barMotion.Stands(false)
            FootSheet(choosing) { PhoneNotebookChooser(host, state, frame, book.notebookId, dispatch, onNew = {
                book.finishEditing()
                onChoosing(false)
                frame.asked = "new"
            }) { onChoosing(false) } }
            val menuStands = frame.menu && !beside
            val rise = rememberFootPanel(if (menuStands) FootLevel.MENU else FootLevel.NONE)
            // A page inside the menu only goes back to the menu, which stays.
            rise.FollowsBack(menuStands && frame.sub.isEmpty())
            if (menuStands) CompositionLocalProvider(LocalFootPanel provides rise) {
                Box(Modifier.fillMaxSize().phoneTap { frame.close() })
                NotebookMenu(host, state, frame, placement, top = true, Modifier.align(Alignment.TopCenter), dispatch, canOpenWindow)
                NotebookMenu(host, state, frame, placement, top = false, Modifier.align(Alignment.BottomCenter).risesFromFoot(), dispatch, canOpenWindow)
            }
            rise.Leaving(under = false)
        }
    }
}

/** The placement of a notebook that has a tab beside its book's on an upright phone. */
internal const val NOTEBOOK_TAB = "tab"

/**
 * The notebook as its tab goes behind the book's and comes back: what was picked, typed in or open on
 * it is let go, and a pen in hand goes on to the page that comes, so there is one pen for the two.
 */
@Composable
private fun NotebookBehindTab(book: ScrapbookController, frame: NotebookFrameState, state: UiState, away: Boolean, dispatch: (String) -> Unit) {
    val before = remember { arrayOf<Boolean?>(null) }
    LaunchedEffect(away, book.loaded) {
        val changed = before[0] != null && before[0] != away
        if (away) {
            before[0] = true
            val inHand = book.mode == "pen" && book.penBarOpen
            book.finishEditing()
            book.selection = emptySet()
            book.putPenAway()
            frame.close()
            frame.highlights = false
            if (changed && inHand) dispatch("penStart")
        } else if (book.loaded) {
            before[0] = false
            val inHand = state.b("r.pen.on")
            if (inHand) dispatch("set:r.pen.on:false")
            if (changed && inHand && state.penExpanded()) book.takePen()
        }
    }
}

/** What a box started from the keyboard button keeps free of the page's edges, in sheet units. */
private const val BOX_MARGIN = 60f

/** Starts a box to type in, on the first bare line of the part of the open page that is in sight. */
private fun type(book: ScrapbookController, scroll: PhonePageScroll, view: Int) {
    if (!book.loaded) return
    book.selection = emptySet()
    book.mode = "text"
    val scale = (scroll.width / book.page.width).takeIf { it > 0f } ?: return
    val from = ((scroll.offset.coerceIn(0f, scroll.limit) - scroll.openTop) / scale).coerceAtLeast(0f)
    val spot = bareLine(book.page, from, from + view / scale)
    book.addText(BOX_MARGIN, spot)
}

/** The height at which a line of typing crosses nothing on [page], between [from] and [to]; where all of it is full, [from]. */
internal fun bareLine(page: ScrapPage, from: Float, to: Float): Float {
    val high = 58f
    val end = minOf(to, page.height - BOX_MARGIN) - high
    var y = maxOf(from + 24f, BOX_MARGIN)
    while (y <= end) {
        val under = page.items.filter { it.y < y + high && it.bottom > y }.map { it.bottom } +
            page.strokes.filter { it.top < y + high && it.bottom > y }.map { it.bottom }
        y = (under.maxOrNull() ?: return y) + 16f
    }
    return maxOf(from + 24f, BOX_MARGIN).coerceAtMost(page.height - BOX_MARGIN - high)
}

/** Lays the keyboard down; the page is only looked at again. */
private fun endTyping(book: ScrapbookController) {
    book.finishEditing()
    if (!book.penBarOpen) book.mode = "select"
}

/** What can be done with what is picked on the page. */
private class PickedDeed(val icon: String, val label: String, val tag: String, val act: () -> Unit)

@Composable
private fun pickedDeeds(book: ScrapbookController, dispatch: (String) -> Unit): List<PickedDeed> {
    val one = book.selection.singleOrNull()?.let { id -> book.page.items.firstOrNull { it.id == id } }
    return listOfNotNull(
        // Ink alone is not copied: only where a box is among what is picked.
        PickedDeed("copy", stringResource(Res.string.scrap_page_copy), "notebook-picked-copy") { book.duplicateSelection() }
            .takeIf { book.page.items.any { it.id in book.selection } },
        when {
            one == null -> null
            one.isQuote -> PickedDeed("open", stringResource(Res.string.scrap_open_in_book), "notebook-picked-source") { dispatch("scrapSource:${one.id}") }
            else -> PickedDeed("keyboard", stringResource(Res.string.scrap_edit_box), "notebook-picked-edit") {
                book.selection = emptySet()
                book.checkpoint()
                book.mode = "text"
                book.editing = one.id
            }
        },
        PickedDeed("trash", stringResource(Res.string.scrap_delete), "scrapbook-delete-selection") { book.deleteSelection() },
        PickedDeed("done", stringResource(Res.string.scrap_done), "notebook-picked-done") { book.selection = emptySet() },
    )
}

/** The bar under the pages of an upright phone. */
@Composable
private fun PhonePageFoot(
    host: NotebookHost, state: UiState, placement: String, frame: NotebookFrameState, title: String, choosing: Boolean, onChoosing: (Boolean) -> Unit,
    openMenu: (String) -> Unit, onType: () -> Unit, dispatch: (String) -> Unit,
) {
    val book = host.scrapbook
    PhoneNotebookFoot {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 4.dp, end = 6.dp).testTag("scrapbook-status"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            // A tab is shut by the cross on it, and the way to the book is the tab beside it.
            if (placement != "window" && placement != NOTEBOOK_TAB) {
                val beside = placement == "split"
                val back = stringResource(when {
                    beside -> Res.string.reader_split_close_notebook
                    placement == "overlay" -> Res.string.scrap_back_to_book
                    else -> Res.string.scrap_back_to_notebooks
                })
                Box(Modifier.size(44.dp, 48.dp).testTag("notebook-back").semantics { contentDescription = back }.phoneTap {
                    book.finishEditing()
                    // Beside a book the way back leaves the book alone on the screen.
                    dispatch(if (beside) sideCloseAction(state) else notebookLeaveAction(placement))
                }, contentAlignment = Alignment.Center) { Icon("back", Modifier.size(21.dp), Ink) }
            }
            val chooses = placement != "window"
            val said = if (chooses) stringResource(Res.string.scrap_choose_from, title) else title
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).testTag("scrapbook-title").semantics(mergeDescendants = true) { contentDescription = said }
                    .phoneTap(chooses) { onChoosing(!choosing) }.padding(start = if (chooses && placement != NOTEBOOK_TAB) 0.dp else 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                // The mark of a list goes with the name's last word, on whichever line that falls.
                Text(if (chooses) "$title\u00A0⌄" else title, color = Ink, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold,
                    fontFamily = UiFont, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            val pages = book.pages.size.coerceAtLeast(1)
            val at = stringResource(Res.string.scrap_pages_at, book.pageIndex + 1, pages)
            Box(Modifier.heightIn(min = 48.dp).widthIn(min = 44.dp).testTag("scrapbook-page").semantics { contentDescription = at }
                .phoneTap(book.loaded) { openMenu("pages") }.padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                Text("${book.pageIndex + 1} / $pages", color = Ink, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium,
                    fontFamily = UiFont, maxLines = 1, softWrap = false)
            }
            val menu = stringResource(Res.string.scrap_notebook_menu)
            Box(Modifier.size(44.dp, 48.dp).testTag("scrapbook-status-menu").semantics { contentDescription = menu }.phoneTap { openMenu("more") },
                contentAlignment = Alignment.Center) { Dots() }
            PhonePageTool("keyboard", stringResource(Res.string.scrap_keyboard), "notebook-keyboard", false, book.loaded, onType)
            PhonePageTool("pen", stringResource(Res.string.scrap_write), "notebook-write", true, book.loaded) { book.takePen() }
        }
    }
}

@Composable
private fun Dots() = Text("···", color = Ink, fontSize = 20.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont, maxLines = 1)

@Composable
private fun PhonePageTool(icon: String, label: String, tag: String, filled: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val ink = if (filled) Paper else Ink
    Column(
        Modifier.widthIn(min = 60.dp).heightIn(min = 48.dp).then(if (filled) Modifier.background(Ink) else Modifier).testTag(tag).phoneTap(enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, Modifier.size(22.dp), ink)
        Text(label, Modifier.padding(horizontal = 4.dp), color = ink, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont, maxLines = 1, softWrap = false)
    }
}

/** The same down the edge of a phone on its side; with a piece picked it holds what can be done with that. */
@Composable
private fun PhonePageRail(
    host: NotebookHost, placement: String, frame: NotebookFrameState, picked: Boolean, openMenu: (String) -> Unit, onType: () -> Unit, dispatch: (String) -> Unit,
) {
    val book = host.scrapbook
    Column(Modifier.fillMaxHeight().width(PhoneSideBarWidth).sideEdge(false).background(Paper).consumeBackgroundTaps().testTag("scrapbook-status")) {
        if (picked) {
            pickedDeeds(book, dispatch).forEach { deed -> RailCell(deed.label, deed.tag, onClick = deed.act) { Icon(deed.icon, Modifier.size(20.dp), Ink) } }
            return@Column
        }
        if (placement != "window") {
            val overBook = placement == "overlay"
            RailCell(stringResource(if (overBook) Res.string.scrap_book else Res.string.scrap_notebooks), "notebook-back",
                said = stringResource(if (overBook) Res.string.scrap_back_to_book else Res.string.scrap_back_to_notebooks), onClick = {
                    book.finishEditing()
                    dispatch(notebookLeaveAction(placement))
                }) { Icon("back", Modifier.size(20.dp), Ink) }
        }
        val pages = book.pages.size.coerceAtLeast(1)
        RailCell("${book.pageIndex + 1} / $pages", "scrapbook-page", said = stringResource(Res.string.scrap_pages_at, book.pageIndex + 1, pages),
            onClick = { if (book.loaded) openMenu("pages") }) { Icon("grid", Modifier.size(20.dp), Ink) }
        RailCell(stringResource(Res.string.reader_menu_more), "scrapbook-status-menu", said = stringResource(Res.string.scrap_notebook_menu), onClick = { openMenu("more") }) { Dots() }
        RailCell(stringResource(Res.string.scrap_keyboard), "notebook-keyboard", onClick = onType) { Icon("keyboard", Modifier.size(22.dp), Ink) }
        RailCell(stringResource(Res.string.scrap_write), "notebook-write", onClick = { if (book.loaded) book.takePen() }) {
            Box(Modifier.size(50.dp, 38.dp).background(Ink), contentAlignment = Alignment.Center) { Icon("pen", Modifier.size(22.dp), Paper) }
        }
    }
}

@Composable
private fun ColumnScope.RailCell(label: String, tag: String, said: String = label, onClick: () -> Unit, sign: @Composable () -> Unit) = Column(
    Modifier.weight(1f).fillMaxWidth().testTag(tag).semantics(mergeDescendants = true) { contentDescription = said }.phoneTap(onClick = onClick),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
) {
    sign()
    Text(label, color = Ink, fontSize = stripTextSize(25) * 0.5f, lineHeight = stripTextSize(15), fontWeight = FontWeight.SemiBold, fontFamily = UiFont,
        textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
}

/** What stands on the keyboard while a box is typed in: its letters smaller or larger, the box taken away, or the typing done. */
@Composable
private fun PhoneTypingBar(book: ScrapbookController) {
    // Over the keyboard the bar keeps no room for the screen's round corners.
    val corner = if (WindowInsets.ime.getBottom(LocalDensity.current) > 0) 0.dp else roundCornerRoom()
    Row(
        Modifier.imePadding().fillMaxWidth().risenEdge().background(Paper).consumeBackgroundTaps().padding(bottom = corner).height(56.dp).testTag("notebook-typing"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val scale = book.editing?.let { id -> book.page.items.firstOrNull { it.id == id } }?.textScale ?: 1f
        TypingSize("A−", 17, stringResource(Res.string.scrap_text_smaller), "notebook-typing-smaller", nextTextScale(scale, false) != scale) { book.resizeTyping(false) }
        TypingSize("A+", 20, stringResource(Res.string.scrap_text_larger), "notebook-typing-larger", nextTextScale(scale, true) != scale) { book.resizeTyping(true) }
        val delete = stringResource(Res.string.scrap_delete_box)
        Box(Modifier.width(56.dp).fillMaxHeight().testTag("notebook-typing-delete").semantics { contentDescription = delete }.phoneTap {
            val id = book.editing ?: return@phoneTap
            book.editing = null
            book.selection = setOf(id)
            book.deleteSelection()
            endTyping(book)
        }, contentAlignment = Alignment.Center) { Icon("trash", Modifier.size(22.dp), Ink) }
        Spacer(Modifier.weight(1f))
        Box(Modifier.fillMaxHeight().background(Ink).testTag("notebook-typing-done").phoneTap { endTyping(book) }.padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center) {
            Text(stringResource(Res.string.scrap_done), color = Paper, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont, maxLines = 1)
        }
    }
}

@Composable
private fun TypingSize(sign: String, size: Int, said: String, tag: String, enabled: Boolean, onClick: () -> Unit) = Box(
    Modifier.width(60.dp).fillMaxHeight().testTag(tag).semantics { contentDescription = said }.phoneTap(enabled, onClick = onClick), contentAlignment = Alignment.Center,
) {
    Text(sign, color = if (enabled) Ink else DisabledInk, fontSize = size.sp, lineHeight = 24.sp, fontWeight = FontWeight.ExtraBold, fontFamily = UiFont, maxLines = 1, softWrap = false)
}

/** A quote waits for its place: where it goes is asked at the foot, and nothing else is done until it has one. */
@Composable
private fun PhonePlacingBar(book: ScrapbookController, others: Boolean, onOther: () -> Unit) = PhoneNotebookFoot {
    Text(stringResource(Res.string.scrap_place_hint), Modifier.padding(start = 20.dp, top = 14.dp, end = 20.dp).testTag("scrapbook-placing"), color = Ink,
        fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium, fontFamily = UiFont)
    PhoneButtonRow {
        PhoneNotebookButton(stringResource(Res.string.scrap_cancel), Modifier.weight(1f)) { book.pending = null }
        // The quote stays waiting while another notebook is chosen; it goes where it is placed.
        if (others) PhoneNotebookButton(stringResource(Res.string.scrap_other_notebook), Modifier.weight(1f).testTag("scrapbook-placing-switch"), onClick = onOther)
        PhoneNotebookButton(stringResource(Res.string.scrap_place_here), Modifier.weight(1f).testTag("scrapbook-place-here"), filled = true, enabled = book.loaded) { book.placeAuto() }
    }
}
