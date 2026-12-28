package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.TitleFont
import io.github.zaryob.fumiha.reader.resources.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.zaryob.fumiha.engine.COVER_NONE_ID
import io.github.zaryob.fumiha.engine.CalendarDate
import io.github.zaryob.fumiha.engine.DatedPlanner
import io.github.zaryob.fumiha.engine.datedTemplates
import io.github.zaryob.fumiha.engine.isCoverTemplateId
import io.github.zaryob.fumiha.engine.isCustomTemplateId
import io.github.zaryob.fumiha.state.NotebookCover
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.defaultNotebookCover
import io.github.zaryob.fumiha.core.ui.BuiltInPaperTemplateCatalog
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.core.ui.ruleColour
import io.github.zaryob.fumiha.core.ui.plane
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.LocalCustomTemplateImageBitmap
import io.github.zaryob.fumiha.core.ui.NOTEBOOK_COVER_RATIO
import io.github.zaryob.fumiha.core.ui.NotebookCoverArt
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTemplateCategory
import io.github.zaryob.fumiha.core.ui.PaperTemplateSurface
import io.github.zaryob.fumiha.core.ui.UndimmedOnEInk
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.eInkFrame
import io.github.zaryob.fumiha.core.ui.paperTemplateName
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.core.ui.buttonWeight
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private val TEMPLATE_CARD_GAP = 14.dp

/**
 * A new notebook: its name, the paper its pages are made of and, optionally, a cover for its first
 * page. The two choices live on different tabs so picking one never replaces the other.
 */
@Composable
internal fun NewNotebookCreatorPane(
    host: NotebookHost,
    state: UiState,
    onRequestCustomImport: ((String) -> Unit) -> Unit,
    onCancel: () -> Unit,
    onCreated: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (phoneReader()) return PhoneNewNotebook(host, state, onRequestCustomImport, onCancel, onCreated, modifier)
    var title by rememberSaveable { mutableStateOf("") }
    var paper by rememberSaveable {
        mutableStateOf(host.recentTemplates.firstOrNull { !isCoverTemplateId(it) } ?: "dot")
    }
    // A different cloth each time, so a shelf of notebooks made without a thought still tells them apart.
    val start = remember { defaultNotebookCover("new-${state.studyNotebooks().size}") }
    var pattern by rememberSaveable { mutableStateOf(start.pattern) }
    var color by rememberSaveable { mutableStateOf(start.color) }
    var tab by rememberSaveable { mutableStateOf(PaperTemplateCategory.GENERAL) }
    // A planner: its pages carry the days or weeks from now on.
    var dated by rememberSaveable { mutableStateOf<DatedPlanner?>(null) }
    var landscape by rememberSaveable { mutableStateOf(false) }
    PlatformBackHandler(showsBeneath = true, onBack = onCancel)
    Column(modifier.background(Paper).consumeBackgroundTaps().imePadding().testTag("notebook-creator")) {
        ShelfScreenBar(stringResource(Res.string.scrap_new_notebook), onCancel) {
            WordAction(stringResource(Res.string.scrap_create), Modifier.testTag("notebook-create-confirm"), strong = true) {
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
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // The cover is dressed while its name is typed: the notebook is seen before it is made.
            val wide = maxWidth >= 560.dp
            if (wide) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    val width = drawnCover(190.dp)
                    NotebookCoverArt(title, pattern, color, Modifier.width(width).height(width * NOTEBOOK_COVER_RATIO))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        NotebookNameField(title, { title = it }, Modifier.fillMaxWidth(), "notebook-create-title")
                        CoverChoices(pattern, color, { pattern = it }, { color = it }, Modifier.fillMaxWidth(), swatch = drawnCover(58.dp))
                    }
                }
            } else {
                // On a phone the cloth is chosen from rows that scroll sideways, so the papers below keep room.
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        NotebookCoverArt(title, pattern, color, Modifier.width(56.dp).height(56.dp * NOTEBOOK_COVER_RATIO))
                        NotebookNameField(title, { title = it }, Modifier.weight(1f), "notebook-create-title")
                    }
                    CoverChoices(pattern, color, { pattern = it }, { color = it }, Modifier.fillMaxWidth(), swatch = 30.dp, rows = true)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ScopeButton(stringResource(Res.string.scrap_orientation_portrait), !landscape, "notebook-orientation-portrait") {
                landscape = false
            }
            ScopeButton(stringResource(Res.string.scrap_orientation_landscape), landscape, "notebook-orientation-landscape") {
                landscape = true
            }
            Box(Modifier.width(1.dp).height(32.dp).background(if (tabletLayout()) Accent else Ink))
            Text(stringResource(Res.string.scrap_dated_heading), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            ScopeButton(stringResource(Res.string.scrap_dated_none), dated == null, "notebook-dated-none") { dated = null }
            ScopeButton(stringResource(Res.string.scrap_dated_daily, PLANNER_DAYS), dated == DatedPlanner.DAY, "notebook-dated-day") {
                dated = DatedPlanner.DAY
            }
            ScopeButton(stringResource(Res.string.scrap_dated_weekly, PLANNER_WEEKS), dated == DatedPlanner.WEEK, "notebook-dated-week") {
                dated = DatedPlanner.WEEK
            }
        }
        Text(stringResource(Res.string.scrap_paper_heading, templateName(host, paper)),
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 4.dp),
            color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = TitleFont, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
        TemplateCatalog(
            host = host,
            tab = tab,
            onTab = { tab = it },
            showCovers = false,
            includeNoCover = false,
            isSelected = { it == paper },
            onPick = { paper = it },
            onAddCustom = { onRequestCustomImport { paper = it } },
            onDeleted = { if (paper == it) paper = "dot" },
            onNotebookMade = onCreated,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            // The papers are seen the way round the notebook will be.
            landscape = landscape,
        )
    }
}

/** Changes the paper of the open page (undoable) or the default paper of the whole notebook. */
@Composable
internal fun NotebookTemplatePickerPane(
    host: NotebookHost,
    pageTemplate: String?,
    notebookTemplate: String,
    onRequestCustomImport: ((String) -> Unit) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (phoneReader()) return PhoneTemplatePicker(host, pageTemplate, notebookTemplate, onRequestCustomImport, onClose, modifier)
    var wholeNotebook by rememberSaveable { mutableStateOf(false) }
    var everyPage by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(PaperTemplateCategory.GENERAL) }
    val book = host.scrapbook
    // An import can finish after the user has turned the page or switched notebooks.
    val target = remember { book.notebookId to book.pageIndex }
    val currentOnClose by rememberUpdatedState(onClose)
    fun apply(id: String, toNotebook: Boolean) {
        if (book.notebookId != target.first) return
        if (toNotebook) host.applyTemplateToNotebook(id, everyPage = everyPage && book.hasOwnPapers)
        else if (book.pageIndex == target.second) host.applyTemplateToCurrentPage(id)
        currentOnClose()
    }
    PlatformBackHandler(showsBeneath = true, onBack = onClose)
    Column(modifier.background(Paper).consumeBackgroundTaps().testTag("notebook-template-picker")) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PickerButton("back", stringResource(Res.string.scrap_back), onClick = onClose)
            Text(stringResource(Res.string.scrap_paper_template), Modifier.weight(1f), color = Ink, fontSize = 20.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ScopeButton(stringResource(Res.string.scrap_template_this_page), !wholeNotebook, "template-scope-page") {
                wholeNotebook = false
            }
            ScopeButton(stringResource(Res.string.scrap_template_whole_notebook), wholeNotebook, "template-scope-notebook") {
                wholeNotebook = true
                if (tab == PaperTemplateCategory.COVER) tab = PaperTemplateCategory.GENERAL
            }
            // Pages given a paper of their own keep it, unless asked otherwise.
            if (wholeNotebook && book.hasOwnPapers) {
                ScopeButton(stringResource(Res.string.scrap_template_every_page), everyPage, "template-scope-every-page") {
                    everyPage = !everyPage
                }
            }
            // Only a page with nothing on it turns: what is on it would fall off the other shape.
            if (!wholeNotebook && book.page.items.isEmpty() && book.page.strokes.isEmpty()) {
                ScopeButton(stringResource(Res.string.scrap_orientation_portrait), !book.page.landscape, "template-orientation-portrait") {
                    book.setPageLandscape(false)
                }
                ScopeButton(stringResource(Res.string.scrap_orientation_landscape), book.page.landscape, "template-orientation-landscape") {
                    book.setPageLandscape(true)
                }
            }
            if (!wholeNotebook && pageTemplate != null) {
                PickerButton(null, stringResource(Res.string.scrap_template_reset_default),
                    modifier = Modifier.testTag("template-reset-page")) {
                    host.applyTemplateToCurrentPage(null)
                    onClose()
                }
            }
        }
        val selected = if (wholeNotebook) notebookTemplate else pageTemplate ?: notebookTemplate
        val toNotebook = wholeNotebook
        TemplateCatalog(
            host = host,
            tab = tab,
            onTab = { tab = it },
            // A cover belongs to one page, never to every page of a notebook.
            showCovers = !wholeNotebook,
            includeNoCover = false,
            isSelected = { it == selected },
            onPick = { apply(it, toNotebook) },
            onAddCustom = { onRequestCustomImport { apply(it, toNotebook) } },
            onDeleted = {},
            modifier = Modifier.weight(1f).fillMaxWidth(),
            onNotebookMade = onClose,
            landscape = !wholeNotebook && book.page.landscape,
        )
    }
}

@Composable
private fun TemplateCatalog(
    host: NotebookHost,
    tab: PaperTemplateCategory,
    onTab: (PaperTemplateCategory) -> Unit,
    showCovers: Boolean,
    includeNoCover: Boolean,
    isSelected: (String) -> Boolean,
    onPick: (String) -> Unit,
    onAddCustom: () -> Unit,
    onDeleted: (String) -> Unit,
    modifier: Modifier,
    onNotebookMade: () -> Unit = {},
    /** The papers are shown on a page lying on its side. */
    landscape: Boolean = false,
) {
    var deleting by remember { mutableStateOf<String?>(null) }
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PaperTemplateCategory.entries.filter { showCovers || it != PaperTemplateCategory.COVER }.forEach { category ->
                ScopeButton(stringResource(categoryLabel(category)), category == tab, "template-tab-${category.id}") {
                    onTab(category)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(ruleColour()))
        val ids = when (tab) {
            // Covers are not paper, so they never show up among the recently used ones.
            PaperTemplateCategory.RECENT -> host.recentTemplates.filter { id ->
                !isCoverTemplateId(id) && (!isCustomTemplateId(id) || host.customTemplates.any { it.id == id })
            }
            PaperTemplateCategory.CUSTOM -> host.customTemplates.map { it.id }
            else -> BuiltInPaperTemplateCatalog.filter { it.category == tab && (includeNoCover || it.id != COVER_NONE_ID) }
                .map { it.id }
        }
        // Each tab starts from its top.
        val scroll = remember(tab) { androidx.compose.foundation.ScrollState(0) }
        BoxWithConstraints(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 24.dp, vertical = 16.dp)) {
            if (tab == PaperTemplateCategory.RECENT && ids.isEmpty()) {
                Text(stringResource(Res.string.scrap_no_recent_templates), color = InkSecondary, fontSize = 15.sp)
                return@BoxWithConstraints
            }
            val columns = when {
                maxWidth >= 600.dp -> 4
                maxWidth >= 380.dp -> 3
                else -> 2
            }
            // Fixed rows of equal shares: wrapping by measured width drops a column at some densities.
            val cells: List<String?> = if (tab == PaperTemplateCategory.CUSTOM) listOf(null) + ids else ids
            Column(verticalArrangement = Arrangement.spacedBy(TEMPLATE_CARD_GAP)) {
                cells.chunked(columns).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(TEMPLATE_CARD_GAP)) {
                        row.forEach { id ->
                            if (id == null) {
                                AddCustomCard(Modifier.weight(1f), landscape, onAddCustom)
                            } else {
                                ThumbnailTemplates(host) {
                                    TemplateCard(
                                        id = id,
                                        label = templateName(host, id),
                                        selected = isSelected(id),
                                        onDelete = if (tab == PaperTemplateCategory.CUSTOM) ({ deleting = id }) else null,
                                        landscape = landscape,
                                        modifier = Modifier.weight(1f),
                                    ) { onPick(id) }
                                }
                            }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
    deleting?.let { id ->
        PickerDialog(stringResource(Res.string.scrap_custom_delete_confirm, templateName(host, id)), { deleting = null }) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PickerButton(null, stringResource(Res.string.scrap_cancel)) { deleting = null }
                PickerButton(null, stringResource(Res.string.scrap_delete), emphasized = true,
                    modifier = Modifier.testTag("template-custom-delete-confirm")) {
                    host.deleteCustomTemplate(id)
                    onDeleted(id)
                    deleting = null
                }
            }
        }
    }
    host.pendingPdfTemplate?.let { PdfPageDialog(host, it, onNotebookMade) }
    host.pdfNotebookProgress?.let { (done, total) ->
        Dialog(onDismissRequest = {}) {
            UndimmedOnEInk()
            Text(stringResource(Res.string.scrap_pdf_notebook_progress, (done + 1).coerceAtMost(total), total),
                Modifier.plane(1.5.dp).eInkFrame(1.5.dp).padding(20.dp).testTag("template-pdf-notebook-progress"),
                color = Ink, fontSize = 16.sp)
        }
    }
}

/** Custom papers inside are drawn from their small copies. */
@Composable
internal fun ThumbnailTemplates(host: NotebookHost, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalCustomTemplateImageBitmap provides { id ->
            host.templateBitmapRevision
            host.customTemplateThumbnail(id)
        },
        content = content,
    )
}

@Composable
private fun TemplateCard(
    id: String,
    label: String,
    selected: Boolean,
    onDelete: (() -> Unit)?,
    modifier: Modifier,
    landscape: Boolean = false,
    onClick: () -> Unit,
) {
    val tablet = tabletLayout()
    val mark = if (tablet) Accent else Ink
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box {
            val face = Modifier.fillMaxWidth().aspectRatio(sheetAspect(landscape))
                .border(if (selected) 2.5.dp else 1.dp, if (selected) mark else frameColour())
                .testTag("scrapbook-template-$id")
                .semantics { this.selected = selected; contentDescription = label }
                .clickable(role = Role.Button, onClick = onClick)
            if (id == COVER_NONE_ID) {
                Box(face.background(Paper), contentAlignment = Alignment.Center) {
                    Text(label, color = InkSecondary, fontSize = 14.sp, textAlign = TextAlign.Center)
                }
            } else {
                // A repeating paper keeps the spacing it has on the page it stands for.
                BoxWithConstraints {
                    val unit = with(LocalDensity.current) { maxWidth.toPx() } / (if (landscape) SCRAP_HEIGHT else SCRAP_WIDTH)
                    PaperTemplateSurface(id, face, tileUnitPx = unit) {}
                }
            }
            if (selected) {
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(6.dp).size(26.dp).background(mark, FlatShape),
                    contentAlignment = Alignment.Center,
                ) { Icon("done", Modifier.size(16.dp), if (tablet) onAccent(mark) else Paper) }
            }
            if (onDelete != null) {
                val delete = stringResource(Res.string.scrap_delete)
                Box(
                    Modifier.align(Alignment.TopEnd).size(48.dp).testTag("template-custom-delete-$id")
                        .semantics { contentDescription = delete }
                        .clickable(role = Role.Button, onClick = onDelete),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(32.dp).plane(),
                        contentAlignment = Alignment.Center) { Icon("trash", Modifier.size(16.dp), Ink) }
                }
            }
        }
        Text(label, Modifier.fillMaxWidth(), color = Ink, fontSize = 13.sp, textAlign = TextAlign.Center,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AddCustomCard(modifier: Modifier, landscape: Boolean, onClick: () -> Unit) {
    Column(
        modifier.aspectRatio(sheetAspect(landscape))
            .drawBehind {
                drawRoundRect(
                    InkSecondary,
                    cornerRadius = CornerRadius(6.dp.toPx()),
                    style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))),
                )
            }
            .testTag("template-custom-add").clickable(role = Role.Button, onClick = onClick).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon("plus", Modifier.size(24.dp), Ink)
        Text(stringResource(Res.string.scrap_custom_add), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center)
        Text(stringResource(Res.string.scrap_custom_hint), color = InkSecondary, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

/** Which page of a PDF becomes the paper. Pages are drawn only as they scroll into view. */
@Composable
private fun PdfPageDialog(host: NotebookHost, pending: PendingPdfTemplate, onNotebookMade: () -> Unit) {
    PickerDialog(stringResource(Res.string.scrap_pdf_pick_page), host::dismissPdfTemplateChoice) {
        // A planner or a workbook: each of its pages becomes a page of a new notebook.
        PickerButton(null, stringResource(Res.string.scrap_pdf_as_notebook, minOf(pending.pageCount, PDF_NOTEBOOK_MAX_PAGES)),
            modifier = Modifier.fillMaxWidth().testTag("template-pdf-as-notebook"), emphasized = true) {
            host.makeNotebookFromPdf(onNotebookMade)
        }
        LazyVerticalGrid(
            GridCells.Adaptive(110.dp),
            Modifier.fillMaxWidth().heightIn(max = 420.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items((0 until pending.pageCount).toList(), key = { it }) { index ->
                val thumb by produceState<ImageBitmap?>(null, pending.handle, index) {
                    value = host.renderPdfTemplateThumb(pending.handle, index)
                }
                val label = stringResource(Res.string.scrap_page_short, index + 1)
                Column(
                    Modifier.testTag("template-pdf-page-$index").semantics { contentDescription = label }
                        .clickable(role = Role.Button) { host.confirmPdfTemplatePage(index) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(Modifier.fillMaxWidth().aspectRatio(SCRAP_WIDTH / SCRAP_HEIGHT).background(Paper)
                        .border(1.dp, frameColour())) {
                        thumb?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                    }
                    Text(label, color = Ink, fontSize = 13.sp)
                }
            }
        }
        PickerButton(null, stringResource(Res.string.scrap_cancel), onClick = host::dismissPdfTemplateChoice)
    }
}

@Composable
private fun PickerDialog(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        UndimmedOnEInk()
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().raisedWindow(1.5.dp).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun ScopeButton(label: String, active: Boolean, tag: String, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 48.dp).clip(FlatShape)
            .choiceGround(active)
            .eInkAlone(active)
            .testTag(tag).semantics { selected = active }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Ink, fontSize = 14.sp, fontWeight = if (active) FontWeight.Bold else buttonWeight(FontWeight.Medium), maxLines = 1)
    }
}

@Composable
private fun PickerButton(
    icon: String?,
    label: String,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clip(FlatShape)
            .then(if (emphasized) Modifier.strongWord() else Modifier)
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) Icon(icon, Modifier.size(20.dp), Ink)
        else Text(label, color = Ink, fontSize = 14.sp, fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
    }
}

/** Width over height of a page, upright or on its side. */
internal fun sheetAspect(landscape: Boolean): Float = if (landscape) SCRAP_HEIGHT / SCRAP_WIDTH else SCRAP_WIDTH / SCRAP_HEIGHT

internal const val PLANNER_DAYS = 31
internal const val PLANNER_WEEKS = 52

/** The pages of a planner begun on [today]: a month of days, or a year of weeks from the start of this one. */
fun plannerPages(kind: DatedPlanner, today: CalendarDate, firstDayOfWeekIso: Int): List<String> = when (kind) {
    DatedPlanner.DAY -> datedTemplates(kind, today, PLANNER_DAYS)
    DatedPlanner.WEEK -> {
        val daysBack = (today.dayOfWeekIso() - firstDayOfWeekIso + 7) % 7
        val weekStart = today.plusDays(-daysBack.toLong())
        datedTemplates(kind, weekStart, PLANNER_WEEKS)
    }
}

@Composable
internal fun templateName(host: NotebookHost, id: String): String =
    paperTemplateName(id) { wanted -> host.customTemplates.firstOrNull { it.id == wanted }?.name }

internal fun categoryLabel(category: PaperTemplateCategory): StringResource = when (category) {
    PaperTemplateCategory.RECENT -> Res.string.scrap_cat_recent
    PaperTemplateCategory.GENERAL -> Res.string.scrap_cat_general
    PaperTemplateCategory.WORK -> Res.string.scrap_cat_work
    PaperTemplateCategory.STUDY -> Res.string.scrap_cat_study
    PaperTemplateCategory.OTHER -> Res.string.scrap_cat_other
    PaperTemplateCategory.COVER -> Res.string.scrap_cat_cover
    PaperTemplateCategory.CUSTOM -> Res.string.scrap_cat_custom
}

/** Square corners, as on the notebook's bars and the library. */
private val FlatShape = RectangleShape
