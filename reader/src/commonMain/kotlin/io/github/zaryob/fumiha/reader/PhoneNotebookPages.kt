package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.FootSheet
import io.github.zaryob.fumiha.core.ui.paleCloth
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.footLine
import io.github.zaryob.fumiha.core.ui.rememberSlidingMark
import io.github.zaryob.fumiha.core.ui.roundCornerRoom
import io.github.zaryob.fumiha.core.ui.slidingMark
import io.github.zaryob.fumiha.core.ui.slidingMarkRow
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.UiState
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Whether the notebook's menu shows its pages, or the list of the rest, by itself: nothing else of the menu stands around them on a phone. */
@Composable
internal fun NotebookFrameState.phoneAlone(): Boolean = (panel == "pages" || panel == "more") && phoneReader()

/**
 * What is used seldom, as a sheet over the notebook's page on a phone. The rows ask for the same
 * things the menu's own do. [linked] is the notebook's book, none where it is open already, and
 * [pages] the open page and how many there are, empty where the notebook's page says so itself.
 */
@Composable
internal fun PhoneNotebookMore(
    title: String, linked: DemoBook?, paper: String, renaming: Boolean, pages: String, beside: Boolean, window: Boolean, closes: Boolean, modifier: Modifier,
    rename: (String) -> Unit, close: () -> Unit,
) {
    val ask = LocalDispatch.current
    Column(modifier.fillMaxWidth().imePadding().risenEdge().background(Paper).consumeBackgroundTaps().verticalScroll(rememberScrollState())
        .padding(bottom = roundCornerRoom()).testTag("notebook-more")) {
        if (renaming) {
            var name by remember(title) { mutableStateOf(title) }
            PhoneSheetHead(stringResource(Res.string.scrap_name_change), close)
            PhoneNameField(name, { name = it }, "notebook-rename-field", Modifier.fillMaxWidth().padding(horizontal = 20.dp), focused = true, onDone = { rename(name.trim()) })
            PhoneButtonRow {
                PhoneNotebookButton(stringResource(Res.string.scrap_cancel), Modifier.weight(1f)) { ask("nb:sub:") }
                PhoneNotebookButton(stringResource(Res.string.scrap_save), Modifier.weight(1f).testTag("notebook-rename-save"), filled = true, enabled = name.isNotBlank()) {
                    rename(name.trim())
                }
            }
            return@Column
        }
        PhoneSheetHead(title, close)
        if (pages.isNotEmpty()) PhoneNotebookRow(stringResource(Res.string.scrap_menu_pages), Modifier.testTag("notebook-menu-pages"), icon = "grid", value = pages, leads = true) {
            ask("nb:panel:pages")
        }
        if (linked != null) PhoneNotebookRow(stringResource(Res.string.scrap_open_linked), Modifier.testTag("notebook-linked-book"), icon = "books", note = linked.t, leads = true) {
            ask("nb:beside:${linked.id}")
        }
        if (beside) PhoneNotebookRow(stringResource(Res.string.scrap_open_beside), Modifier.testTag("notebook-menu-split"), icon = "split", leads = true) { ask("nb:panel:split") }
        PhoneNotebookRow(stringResource(Res.string.scrap_highlights_add), icon = "highlight", leads = true) { ask("nb:highlights") }
        PhoneNotebookRow(stringResource(Res.string.scrap_paper_change), Modifier.testTag("scrapbook-template-button"), icon = "dotgrid", value = paper, leads = true) { ask("nb:template") }
        PhoneNotebookRow(stringResource(Res.string.scrap_name_change), Modifier.testTag("notebook-rename"), icon = "edit", leads = true) { ask("nb:sub:rename") }
        PhoneNotebookRow(stringResource(Res.string.scrap_export), icon = "share", leads = true) { ask("nb:export") }
        // Only where the system makes windows; a window on its own is not offered from inside one.
        if (window) PhoneNotebookRow(stringResource(Res.string.scrap_open_window), Modifier.testTag("scrapbook-open-window"), icon = "copy") { ask("nb:window") }
        if (closes) {
            PhoneNotebookRow(stringResource(Res.string.scrap_rotate), Modifier.testTag("notebook-rotate"), icon = "rotate") { ask("rotateScreen") }
            PhoneNotebookRow(stringResource(Res.string.scrap_all_settings), Modifier.testTag("notebook-all-settings"), icon = "settings", leads = true) { ask("nb:settings") }
            PhoneNotebookRow(stringResource(Res.string.scrap_close_notebook), Modifier.testTag("notebook-close"), icon = "close", last = true) { ask("nb:leave") }
        }
    }
}

/**
 * The pages of a notebook on a phone, on a page of their own: two in a row, the open one framed,
 * and at the foot what is done to the open one. A touch on a page opens it.
 */
@Composable
internal fun PhoneNotebookPages(host: NotebookHost, book: ScrapbookController, notebookTemplate: String, colorScreen: Boolean, modifier: Modifier, close: () -> Unit) {
    val last = book.pages.lastIndex
    var typing by remember(book.notebookId) { mutableStateOf(false) }
    var confirming by remember(book.notebookId, book.pageIndex) { mutableStateOf(false) }
    val accent = Accent
    Box(modifier.background(Paper).consumeBackgroundTaps().imePadding().testTag("notebook-pages")) {
        Column(Modifier.fillMaxSize()) {
            PhoneNotebookHead(stringResource(Res.string.scrap_menu_pages), close = close) {
                if (book.loaded && last > 0) Box(Modifier.heightIn(min = 48.dp).testTag("notebook-pages-number").phoneTap { typing = !typing }.padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center) {
                    Text(stringResource(Res.string.scrap_pages_number), color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont, maxLines = 1)
                }
            }
            if (!book.loaded) {
                Text(stringResource(Res.string.scrap_loading), Modifier.padding(20.dp), color = Ink, fontSize = 15.sp, fontFamily = UiFont)
                return@Column
            }
            if (typing) Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                InlinePageBox(page = book.pageIndex + 1, maxPage = last + 1, epub = false, label = tr("Sayfa"),
                    go = { book.goTo(it - 1); close() }, onDone = { typing = false })
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val gap = 14.dp
                val columns = ((maxWidth - 40.dp + gap) / (140.dp + gap)).toInt().coerceAtLeast(2)
                val list = rememberLazyListState()
                LaunchedEffect(columns, book.notebookId) { list.scrollToItem(book.pageIndex / columns) }
                LazyColumn(Modifier.fillMaxSize().testTag("scrapbook-pages-overview"), list, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(gap)) {
                    // The place after the last page is for one not there yet.
                    items((0..last + 1).chunked(columns)) { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                            row.forEach { index ->
                                val page = book.pages.getOrNull(index)
                                if (page == null) PhoneAddPage(book, Modifier.weight(1f))
                                else {
                                    val current = index == book.pageIndex
                                    val label = stringResource(Res.string.scrap_page_number, index + 1)
                                    Column(
                                        Modifier.weight(1f).testTag("scrapbook-page-thumb").semantics(mergeDescendants = true) { selected = current; contentDescription = label }
                                            .phoneTap { book.goTo(index); close() },
                                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp),
                                    ) {
                                        Box {
                                            ThumbnailTemplates(host) { PagePreview(page, notebookTemplate, colorScreen, Modifier.fillMaxWidth()) }
                                            Box(Modifier.matchParentSize().border(if (current) 3.dp else 1.dp, if (current) accent else HairlineStrong))
                                        }
                                        Text(label, color = Ink, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                                            fontFamily = UiFont, maxLines = 1)
                                    }
                                }
                            }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            PhoneNotebookFoot {
                Row(Modifier.fillMaxWidth()) {
                    PhoneFootDeed("copy", stringResource(Res.string.scrap_page_copy), "scrapbook-page-duplicate") { book.duplicatePage() }
                    PhoneFootDeed("left", stringResource(Res.string.scrap_page_earlier), "scrapbook-page-earlier", book.pageIndex > 0) { book.movePage(book.pageIndex, book.pageIndex - 1) }
                    PhoneFootDeed("right", stringResource(Res.string.scrap_page_later), "scrapbook-page-later", book.pageIndex < last) { book.movePage(book.pageIndex, book.pageIndex + 1) }
                    PhoneFootDeed("trash", stringResource(Res.string.scrap_delete), "scrapbook-page-delete", last > 0) {
                        if (book.page.isEmpty) book.deletePage() else confirming = true
                    }
                }
            }
        }
        // A page with something on it asks before it is deleted.
        FootSheet(confirming) { PhoneNotebookQuestion(stringResource(Res.string.scrap_delete_page_confirm), "", stringResource(Res.string.scrap_delete),
            "scrapbook-page-delete", { confirming = false }) {
            confirming = false
            book.deletePage()
        } }
    }
}

@Composable
private fun PhoneAddPage(book: ScrapbookController, modifier: Modifier) {
    // The next page has the shape of the last one.
    val shape = book.pages.lastOrNull()?.let { it.width / it.height } ?: (SCRAP_WIDTH / SCRAP_HEIGHT)
    Column(
        modifier.aspectRatio(shape).border(1.5.dp, Ink).testTag("scrapbook-add-page-tile").phoneTap { book.addPage() },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Icon("plus", Modifier.size(24.dp), Ink)
        Text(stringResource(Res.string.scrap_page_new), color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
    }
}

/** One of the deeds along the foot: its sign over its word. */
@Composable
internal fun RowScope.PhoneFootDeed(icon: String, label: String, tag: String, enabled: Boolean = true, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).heightIn(min = 60.dp).alpha(if (enabled) 1f else .35f).testTag(tag).phoneTap(enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, Modifier.size(20.dp), Ink)
        Text(label, color = Ink, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The other notebooks, risen over the page that is open: the open one marked, and the way to a new one last. */
@Composable
internal fun PhoneNotebookChooser(
    host: NotebookHost, state: UiState, frame: NotebookFrameState, activeId: String, dispatch: (String) -> Unit, onNew: () -> Unit,
    /** What is asked, where it is not simply which notebook to open. */
    title: String = stringResource(Res.string.scrap_your_notebooks),
    onPick: (String) -> Unit = { dispatch("noteSelect:$it") },
    close: () -> Unit,
) {
    val accent = Accent
    // Said to whatever is drawn above both pages beside a book, so it leaves the sheet alone.
    DisposableEffect(frame) {
        frame.asked = "choose"
        onDispose { if (frame.asked == "choose") frame.asked = "" }
    }
    PhoneNotebookSheet("scrapbook-name-menu", close) {
        PhoneSheetHead(title, close)
        state.studyNotebooks().forEach { notebook ->
            val current = notebook.id == activeId
            val preview = host.notebookPreviews[notebook.id]
            // The open one may have gained pages since its small picture was made.
            val pages = if (notebook.id == host.scrapbook.notebookId && host.scrapbook.loaded) host.scrapbook.pages.size else preview?.pageCount
            Row(
                Modifier.fillMaxWidth().heightIn(min = 74.dp)
                    .then(if (current) Modifier.background(paleCloth(accent)).drawBehind { drawRect(accent, Offset.Zero, Size(5.dp.toPx(), size.height)) } else Modifier)
                    .bottomRule(1.dp, Hairline).semantics { selected = current }
                    .phoneTap { onPick(notebook.id); close() }.padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                NotebookFace(host, state, notebook, preview, Modifier.width(38.dp).height(51.dp), soft = true, titled = false)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(notebook.title, color = Ink, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = if (current) FontWeight.Bold else FontWeight.SemiBold,
                        fontFamily = UiFont, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val under = notebook.bookTitle.ifBlank { pages?.let { pluralStringResource(Res.plurals.scrap_page_count, it, it) }.orEmpty() }
                    if (under.isNotEmpty()) Text(under, color = Ink, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal, fontFamily = UiFont,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (current) Icon("done", Modifier.size(22.dp), Ink)
            }
        }
        PhoneNotebookRow(stringResource(Res.string.scrap_new_notebook), Modifier.testTag("scrapbook-new-notebook"), icon = "plus", leads = true, last = true, onClick = onNew)
    }
}

/** The highlights to be placed on the page, on a phone: this book's or every book's, each added with one touch. */
@Composable
internal fun PhoneNotebookHighlights(
    items: List<ScrapItem>?, inReader: Boolean, allBooks: Boolean, onAllBooks: (Boolean) -> Unit, modifier: Modifier,
    /** The grip a highlight is carried to the page by, where the page is in sight beside the list. */
    grip: (@Composable (ScrapItem) -> Unit)?, onPick: (ScrapItem) -> Unit, close: () -> Unit,
) {
    val accent = Accent
    PlatformBackHandler(showsBeneath = true, onBack = close)
    Column(modifier.background(Paper).consumeBackgroundTaps().pointerInput(Unit) { detectDragGestures { change, _ -> change.consume() } }) {
        PhoneNotebookHead(stringResource(Res.string.scrap_highlights_add), close = close)
        val mark = rememberSlidingMark(allBooks)
        if (inReader) Row(Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).padding(horizontal = 20.dp).slidingMarkRow(mark), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            listOf(false to Res.string.scrap_this_book, true to Res.string.scrap_every_book).forEach { (all, name) ->
                val chosen = all == allBooks
                Box(
                    Modifier.height(48.dp).semantics { selected = chosen }.slidingMark(mark, all, chosen) { footLine(accent, 4.dp) }.phoneTap { onAllBooks(all) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(name), color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium,
                        fontFamily = UiFont, maxLines = 1)
                }
            }
        }
        if (items.isNullOrEmpty()) Text(stringResource(if (items == null) Res.string.scrap_loading else Res.string.scrap_no_highlights),
            Modifier.padding(horizontal = 20.dp, vertical = 18.dp), color = Ink, fontSize = 15.sp, lineHeight = 22.sp, fontFamily = UiFont)
        else LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(items, key = { "${it.bookKey}/${it.id}" }) { item ->
                Row(Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).phoneTap { onPick(item) }.padding(start = 20.dp, top = 14.dp, end = if (grip == null) 20.dp else 6.dp, bottom = 13.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(item.text, color = Ink, fontFamily = FontFamily.Serif, fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.Normal,
                            maxLines = 4, overflow = TextOverflow.Ellipsis)
                        Text("${item.bookTitle} · ${stringResource(Res.string.scrap_page_short, item.page)}", color = Ink, fontSize = 13.sp, lineHeight = 18.sp,
                            fontWeight = FontWeight.Normal, fontFamily = UiFont, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (grip != null) grip(item) else Icon("plus", Modifier.size(20.dp), Ink)
                }
            }
        }
    }
}
