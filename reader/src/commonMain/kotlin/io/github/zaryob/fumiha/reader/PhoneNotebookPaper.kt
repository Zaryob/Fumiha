package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import io.github.zaryob.fumiha.core.ui.BackPlace
import io.github.zaryob.fumiha.core.ui.BackStage
import io.github.zaryob.fumiha.core.ui.openBackSwipe
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import kotlinx.coroutines.delay
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.BuiltInPaperTemplateCatalog
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.NOTEBOOK_COVER_RATIO
import io.github.zaryob.fumiha.core.ui.NotebookCoverArt
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTemplateCategory
import io.github.zaryob.fumiha.core.ui.PaperTemplateSurface
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.footLine
import io.github.zaryob.fumiha.core.ui.rememberSlidingMark
import io.github.zaryob.fumiha.core.ui.slidingMark
import io.github.zaryob.fumiha.core.ui.slidingMarkRow
import io.github.zaryob.fumiha.core.ui.topRule
import io.github.zaryob.fumiha.engine.COVER_NONE_ID
import io.github.zaryob.fumiha.engine.DatedPlanner
import io.github.zaryob.fumiha.engine.isCoverTemplateId
import io.github.zaryob.fumiha.engine.isCustomTemplateId
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.NotebookCover
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.defaultNotebookCover
import org.jetbrains.compose.resources.stringResource

/** A new notebook on a phone: its name beside its cover, the cover's patterns and cloths, and its paper on a page of its own. */
@Composable
internal fun PhoneNewNotebook(
    host: NotebookHost, state: UiState, onRequestCustomImport: ((String) -> Unit) -> Unit, onCancel: () -> Unit, onCreated: () -> Unit, modifier: Modifier,
) {
    var title by rememberSaveable { mutableStateOf("") }
    var paper by rememberSaveable { mutableStateOf(host.recentTemplates.firstOrNull { !isCoverTemplateId(it) } ?: "dot") }
    // A different cloth each time, so a shelf of notebooks made without a thought still tells them apart.
    val start = remember { defaultNotebookCover("new-${state.studyNotebooks().size}") }
    var pattern by rememberSaveable { mutableStateOf(start.pattern) }
    var color by rememberSaveable { mutableStateOf(start.color) }
    var dated by rememberSaveable { mutableStateOf<DatedPlanner?>(null) }
    var landscape by rememberSaveable { mutableStateOf(false) }
    var choosingPaper by rememberSaveable { mutableStateOf(false) }
    PlatformBackHandler(showsBeneath = true, onBack = onCancel)
    val form: @Composable () -> Unit = {
        Column(Modifier.fillMaxSize().background(Paper).consumeBackgroundTaps().imePadding().testTag("notebook-creator")) {
            PhoneNotebookHead(stringResource(Res.string.scrap_new_notebook), close = onCancel)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    NotebookCoverArt("", pattern, color, Modifier.width(69.dp).height(69.dp * NOTEBOOK_COVER_RATIO), soft = true)
                    PhoneNameField(title, { title = it }, "notebook-create-title", Modifier.weight(1f))
                }
                PhoneCoverChoices(pattern, color, 48.dp, { pattern = it }, { color = it })
                Box(Modifier.fillMaxWidth().topRule(1.dp, Hairline)) {
                    PhoneNotebookRow(stringResource(Res.string.scrap_paper), Modifier.testTag("notebook-create-paper"), value = templateName(host, paper), leads = true) {
                        choosingPaper = true
                    }
                }
                PhonePartRow(stringResource(Res.string.scrap_orientation), listOf(
                    PhonePart(stringResource(Res.string.scrap_orientation_portrait), !landscape, "notebook-orientation-portrait") { landscape = false },
                    PhonePart(stringResource(Res.string.scrap_orientation_landscape), landscape, "notebook-orientation-landscape") { landscape = true },
                ))
                PhonePartRow(stringResource(Res.string.scrap_dated_page), listOf(
                    PhonePart(stringResource(Res.string.scrap_dated_none), dated == null, "notebook-dated-none") { dated = null },
                    PhonePart(stringResource(Res.string.scrap_dated_days, PLANNER_DAYS), dated == DatedPlanner.DAY, "notebook-dated-day") { dated = DatedPlanner.DAY },
                    PhonePart(stringResource(Res.string.scrap_dated_weeks, PLANNER_WEEKS), dated == DatedPlanner.WEEK, "notebook-dated-week") { dated = DatedPlanner.WEEK },
                ))
                Spacer(Modifier.height(24.dp))
            }
            PhoneNotebookFoot {
                PhoneButtonRow {
                    PhoneNotebookButton(stringResource(Res.string.scrap_create), Modifier.weight(1f).testTag("notebook-create-confirm"), filled = true) {
                        host.createNotebook(
                            title = title,
                            paperTemplate = paper,
                            cloth = NotebookCover(pattern, color).encode(),
                            firstPages = dated?.let { plannerPages(it, currentCalendarDate(), currentFirstDayOfWeekIso()) }.orEmpty()
                                .map { ScrapPage(template = it, landscape = landscape) },
                            landscape = landscape,
                        )
                        onCreated()
                    }
                }
            }
        }
    }
    BackStage(
        place = if (choosingPaper) BackPlace("paper") else FormPlace,
        under = { FormPlace.takeIf { choosingPaper } },
        swipe = openBackSwipe(choosingPaper),
        modifier = modifier,
        beneath = form,
    ) {
        if (choosingPaper) PhonePaperPage(
            host = host, selected = paper, showCovers = false, landscape = landscape, close = { choosingPaper = false },
            onPick = { paper = it; choosingPaper = false }, onAddCustom = { onRequestCustomImport { paper = it; choosingPaper = false } },
            onDeleted = { if (paper == it) paper = "dot" }, onNotebookMade = onCreated, modifier = Modifier.fillMaxSize(),
        )
        else form()
    }
}

/** The form of a new notebook, which its papers are opened over. */
private val FormPlace = BackPlace("form", page = false)

/** Changes the paper of the open page, or of the whole notebook; where it goes is chosen at the foot of the papers. */
@Composable
internal fun PhoneTemplatePicker(
    host: NotebookHost, pageTemplate: String?, notebookTemplate: String, onRequestCustomImport: ((String) -> Unit) -> Unit, onClose: () -> Unit, modifier: Modifier,
) {
    var wholeNotebook by rememberSaveable { mutableStateOf(false) }
    var everyPage by rememberSaveable { mutableStateOf(false) }
    val book = host.scrapbook
    // An import can finish after the page was turned or another notebook opened.
    val target = remember { book.notebookId to book.pageIndex }
    val currentOnClose by rememberUpdatedState(onClose)
    fun apply(id: String, toNotebook: Boolean) {
        if (book.notebookId != target.first) return
        if (toNotebook) host.applyTemplateToNotebook(id, everyPage = everyPage && book.hasOwnPapers)
        else if (book.pageIndex == target.second) host.applyTemplateToCurrentPage(id)
        currentOnClose()
    }
    PlatformBackHandler(showsBeneath = true, onBack = onClose)
    val toNotebook = wholeNotebook
    PhonePaperPage(
        host = host, selected = if (wholeNotebook) notebookTemplate else pageTemplate ?: notebookTemplate,
        // A cover belongs to one page, never to every page of a notebook.
        showCovers = !wholeNotebook, landscape = !wholeNotebook && book.page.landscape, close = onClose,
        onPick = { apply(it, toNotebook) }, onAddCustom = { onRequestCustomImport { apply(it, toNotebook) } }, onDeleted = {}, onNotebookMade = onClose,
        modifier = modifier.testTag("notebook-template-picker"),
    ) {
        val blank = book.page.items.isEmpty() && book.page.strokes.isEmpty()
        // Pages given a paper of their own keep it, unless asked otherwise.
        val asksEvery = wholeNotebook && book.hasOwnPapers
        val turns = !wholeNotebook && blank
        val resets = !wholeNotebook && pageTemplate != null
        PhonePartRow(stringResource(Res.string.scrap_paper_where), listOf(
            PhonePart(stringResource(Res.string.scrap_template_this_page), !wholeNotebook, "template-scope-page") { wholeNotebook = false },
            PhonePart(stringResource(Res.string.scrap_template_whole_notebook), wholeNotebook, "template-scope-notebook") { wholeNotebook = true },
        ), last = !asksEvery && !turns && !resets)
        if (asksEvery) PhoneNotebookSwitch(stringResource(Res.string.scrap_template_every_page), everyPage, "template-scope-every-page", last = true) { everyPage = it }
        // Only a page with nothing on it turns: what is on it would fall off the other shape.
        if (turns) PhonePartRow("", listOf(
            PhonePart(stringResource(Res.string.scrap_orientation_portrait), !book.page.landscape, "template-orientation-portrait") { book.setPageLandscape(false) },
            PhonePart(stringResource(Res.string.scrap_orientation_landscape), book.page.landscape, "template-orientation-landscape") { book.setPageLandscape(true) },
        ), last = !resets)
        if (resets) PhoneNotebookRow(stringResource(Res.string.scrap_template_reset_default), Modifier.testTag("template-reset-page"), last = true) {
            host.applyTemplateToCurrentPage(null)
            onClose()
        }
    }
}

/** The papers of one kind, and what stands over them in the list. */
private class PaperShelf(val category: PaperTemplateCategory, val ids: List<String>)

private val PAPER_GAP = 10.5.dp

/**
 * The papers by kind: the built-in kinds follow one another in one list, and a tab goes to where
 * its kind begins. The papers used last and the reader's own have a list each. [foot] stays under
 * the list; on the reader's own papers the way to add one takes its place.
 */
@Composable
private fun PhonePaperPage(
    host: NotebookHost, selected: String, showCovers: Boolean, landscape: Boolean, close: () -> Unit, onPick: (String) -> Unit, onAddCustom: () -> Unit,
    onDeleted: (String) -> Unit, onNotebookMade: () -> Unit, modifier: Modifier, foot: (@Composable ColumnScope.() -> Unit)? = null,
) {
    PlatformBackHandler(showsBeneath = true, onBack = close)
    var tapped by rememberSaveable { mutableStateOf<PaperTemplateCategory?>(PaperTemplateCategory.GENERAL) }
    var alone by rememberSaveable { mutableStateOf<PaperTemplateCategory?>(null) }
    // A paper of one's own goes off the list at once and for good only when the notice of it has gone, or the page has.
    val deleted by rememberUpdatedState(onDeleted)
    val removal = remember(host) { PaperRemoval { id -> host.deleteCustomTemplate(id); deleted(id) } }
    val gone = removal.pending
    LaunchedEffect(gone) {
        if (gone != null) {
            delay(PAPER_REMOVAL_MS)
            removal.settle()
        }
    }
    DisposableEffect(removal) { onDispose { removal.settle() } }
    val shelves = remember(showCovers) {
        BuiltInPaperTemplateCatalog.filter { it.id != COVER_NONE_ID && (showCovers || it.category != PaperTemplateCategory.COVER) }
            .groupBy { it.category }.toList().sortedBy { it.first.ordinal }.map { (kind, papers) -> PaperShelf(kind, papers.map { it.id }) }
    }
    val waiting = host.pendingPdfTemplate
    var lastWaiting by remember { mutableStateOf<PendingPdfTemplate?>(null) }
    if (waiting != null && lastWaiting != waiting) lastWaiting = waiting
    val shownPdf = waiting ?: lastWaiting?.takeIf { host.pdfNotebookProgress != null }
    if (shownPdf != null) {
        PhonePdfPages(host, shownPdf, onNotebookMade, modifier)
        return
    }
    Box(modifier.background(Paper).consumeBackgroundTaps()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val columns = ((maxWidth - 36.dp + PAPER_GAP) / (101.dp + PAPER_GAP)).toInt().coerceAtLeast(3)
            // Where each kind begins in the list: its name, then its rows.
            val starts = remember(shelves, columns) {
                var at = 0
                shelves.map { shelf -> at.also { at += 1 + (shelf.ids.size + columns - 1) / columns } }
            }
            val list = rememberLazyListState(initialFirstVisibleItemIndex = 1)
            val dragged by list.interactionSource.collectIsDraggedAsState()
            LaunchedEffect(dragged) { if (dragged) tapped = null }
            val passing by remember(starts, shelves) {
                derivedStateOf { shelves[starts.indexOfLast { it <= list.firstVisibleItemIndex }.coerceAtLeast(0)].category }
            }
            val shown = alone ?: tapped?.takeIf { kind -> shelves.any { it.category == kind } } ?: passing
            LaunchedEffect(tapped, starts) {
                // The kind's own name stays above the edge: the tab says it already.
                val index = shelves.indexOfFirst { it.category == tapped }
                if (index >= 0) list.scrollToItem(starts[index] + 1)
            }
            Column(Modifier.fillMaxSize()) {
                PhoneNotebookHead(stringResource(Res.string.scrap_paper), close = close)
                PhonePaperTabs(showCovers, shown) { kind ->
                    if (kind == PaperTemplateCategory.RECENT || kind == PaperTemplateCategory.CUSTOM) alone = kind
                    else { alone = null; tapped = kind }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (alone != null) {
                        val ids = (if (alone == PaperTemplateCategory.CUSTOM) host.customTemplates.map { it.id }
                        // Covers are not paper, so they never show up among the recently used ones.
                        else host.recentTemplates.filter { id -> !isCoverTemplateId(id) && (!isCustomTemplateId(id) || host.customTemplates.any { it.id == id }) })
                            .filter(removal::shows)
                        if (ids.isEmpty()) Text(
                            stringResource(if (alone == PaperTemplateCategory.CUSTOM) Res.string.scrap_custom_hint else Res.string.scrap_no_recent_templates),
                            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp), color = Ink, fontSize = 15.sp, lineHeight = 22.sp,
                            fontWeight = FontWeight.Normal, fontFamily = UiFont,
                        ) else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, top = 14.dp, end = 18.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            items(ids.chunked(columns)) { row ->
                                PhonePaperRow(host, row, columns, selected, landscape, onPick, onDelete = if (alone == PaperTemplateCategory.CUSTOM) ({ removal.remove(it) }) else null)
                            }
                        }
                    } else LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(start = 18.dp, top = 14.dp, end = 18.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        shelves.forEach { shelf ->
                            item(key = shelf.category.id) {
                                Text(stringResource(categoryLabel(shelf.category)), Modifier.padding(start = 2.dp, top = 10.dp), color = Accent, fontSize = 15.sp,
                                    lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont)
                            }
                            items(shelf.ids.chunked(columns)) { row -> PhonePaperRow(host, row, columns, selected, landscape, onPick, onDelete = null) }
                        }
                    }
                    // Until it is deleted the paper still has its name.
                    if (gone != null) PhoneNotice(stringResource(Res.string.scrap_custom_deleted, templateName(host, gone)),
                        Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp).testTag("template-custom-deleted"),
                        stringResource(Res.string.scrap_undo) to { removal.putBack() })
                }
                if (alone == PaperTemplateCategory.CUSTOM) PhoneNotebookFoot {
                    PhoneButtonRow {
                        PhoneNotebookButton(stringResource(Res.string.scrap_custom_add_file), Modifier.weight(1f).testTag("template-custom-add"), icon = "plus",
                            filled = true, onClick = onAddCustom)
                    }
                } else if (foot != null) PhoneNotebookFoot(foot)
            }
        }
    }
}

/** How long a deleted paper can still be put back. */
private const val PAPER_REMOVAL_MS = 10_000L

/**
 * A paper of one's own on its way out. It is off the list at once and deleted only when [settle] is
 * called; [putBack] before that leaves it as it was. A second paper removed settles the first.
 */
internal class PaperRemoval(private val delete: (String) -> Unit) {
    /** The paper that is waiting to be deleted, or null. */
    var pending by mutableStateOf<String?>(null)
        private set

    fun remove(id: String) {
        settle()
        pending = id
    }

    fun putBack() { pending = null }

    fun settle() {
        val id = pending ?: return
        pending = null
        delete(id)
    }

    fun shows(id: String): Boolean = id != pending
}

@Composable
private fun PhonePaperTabs(showCovers: Boolean, shown: PaperTemplateCategory, onTab: (PaperTemplateCategory) -> Unit) {
    val accent = Accent
    val mark = rememberSlidingMark(shown)
    Row(
        Modifier.fillMaxWidth().bottomRule(1.dp, Hairline).horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp).slidingMarkRow(mark).height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(19.dp),
    ) {
        PaperTemplateCategory.entries.filter { showCovers || it != PaperTemplateCategory.COVER }.forEach { kind ->
            val chosen = kind == shown
            Box(
                Modifier.height(48.dp).testTag("template-tab-${kind.id}").semantics { selected = chosen }
                    .slidingMark(mark, kind, chosen) { footLine(accent, 4.dp) }.phoneTap { onTab(kind) },
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(if (kind == PaperTemplateCategory.RECENT) Res.string.scrap_paper_recent else categoryLabel(kind)), color = Ink, fontSize = 15.sp,
                    lineHeight = 18.sp, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium, fontFamily = UiFont, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun PhonePaperRow(
    host: NotebookHost, ids: List<String>, columns: Int, selected: String, landscape: Boolean, onPick: (String) -> Unit, onDelete: ((String) -> Unit)?,
) {
    ThumbnailTemplates(host) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PAPER_GAP)) {
            ids.forEach { id ->
                PhonePaperCard(templateName(host, id), id == selected, landscape, "scrapbook-template-$id", Modifier.weight(1f), { onPick(id) },
                    onDelete = onDelete?.let { delete -> { delete(id) } }, deleteTag = "template-custom-delete-$id") { width ->
                    // A repeating paper keeps the spacing it has on the page it stands for.
                    val unit = with(LocalDensity.current) { width.toPx() } / (if (landscape) SCRAP_HEIGHT else SCRAP_WIDTH)
                    PaperTemplateSurface(id, Modifier.fillMaxSize(), tileUnitPx = unit) {}
                }
            }
            repeat(columns - ids.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** A sheet of paper in small with its name under it; the chosen one is framed and ticked in the book's colour. */
@Composable
private fun PhonePaperCard(
    label: String, chosen: Boolean, landscape: Boolean, tag: String, modifier: Modifier, onClick: () -> Unit,
    onDelete: (() -> Unit)? = null, deleteTag: String = "", face: @Composable (Dp) -> Unit,
) {
    val accent = Accent
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(sheetAspect(landscape)).background(Paper).testTag(tag)
            .semantics { selected = chosen; contentDescription = label }.phoneTap(onClick = onClick)) {
            face(maxWidth)
            Box(Modifier.fillMaxSize().border(if (chosen) 3.dp else 1.dp, if (chosen) accent else HairlineStrong))
            if (chosen) Box(Modifier.align(Alignment.BottomEnd).size(28.dp).background(accent), contentAlignment = Alignment.Center) {
                Icon("done", Modifier.size(20.dp), Paper)
            }
            // The sign stands on a patch of its own, so the lines of the paper do not run through it.
            if (onDelete != null) PhoneSignButton("trash", stringResource(Res.string.scrap_delete), Modifier.align(Alignment.TopEnd).testTag(deleteTag)
                .drawBehind {
                    val side = 30.dp.toPx()
                    drawRect(Paper, Offset((size.width - side) / 2, (size.height - side) / 2), Size(side, side))
                }, onClick = onDelete)
        }
        Text(label, color = Ink, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium, fontFamily = UiFont,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Which page of a PDF becomes the paper; or all of them the pages of a new notebook. Pages are drawn only as they come into view. */
@Composable
private fun PhonePdfPages(host: NotebookHost, pdf: PendingPdfTemplate, onNotebookMade: () -> Unit, modifier: Modifier) {
    val progress = host.pdfNotebookProgress
    val back = { if (progress == null) host.dismissPdfTemplateChoice() }
    PlatformBackHandler(onBack = back)
    // Nothing is drawn aside here, and the papers under it do not follow in its place.
    openBackSwipe(open = true)
    var page by rememberSaveable(pdf.handle) { mutableStateOf(0) }
    Column(modifier.background(Paper).consumeBackgroundTaps().testTag("template-pdf-pages")) {
        PhoneNotebookHead(stringResource(Res.string.scrap_pdf_which_page), back = back)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val columns = ((maxWidth - 36.dp + PAPER_GAP) / (101.dp + PAPER_GAP)).toInt().coerceAtLeast(3)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, top = 14.dp, end = 18.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                items((0 until pdf.pageCount).chunked(columns)) { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PAPER_GAP)) {
                        row.forEach { index ->
                            val thumb by produceState<ImageBitmap?>(null, pdf.handle, index) { value = host.renderPdfTemplateThumb(pdf.handle, index) }
                            PhonePaperCard(stringResource(Res.string.scrap_page_short, index + 1), index == page, false, "template-pdf-page-$index", Modifier.weight(1f),
                                { if (progress == null) page = index }) {
                                thumb?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                            }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        PhoneNotebookFoot {
            if (progress != null) Text(
                stringResource(Res.string.scrap_pdf_notebook_progress, (progress.first + 1).coerceAtMost(progress.second), progress.second),
                Modifier.fillMaxWidth().padding(start = 20.dp, top = 14.dp, end = 20.dp).testTag("template-pdf-notebook-progress"), color = Ink, fontSize = 14.sp,
                lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont,
            )
            PhoneButtonRow {
                PhoneNotebookButton(stringResource(Res.string.scrap_pdf_all_pages), Modifier.weight(1f).testTag("template-pdf-as-notebook"), enabled = progress == null) {
                    host.makeNotebookFromPdf(onNotebookMade)
                }
                PhoneNotebookButton(stringResource(Res.string.scrap_template_this_page), Modifier.weight(1f).testTag("template-pdf-this-page"), filled = true,
                    enabled = progress == null) { host.confirmPdfTemplatePage(page) }
            }
        }
    }
}
