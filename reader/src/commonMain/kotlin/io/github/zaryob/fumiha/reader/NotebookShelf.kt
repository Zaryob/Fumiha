package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.FootSheet
import io.github.zaryob.fumiha.core.ui.risesFromFoot
import io.github.zaryob.fumiha.core.ui.TitleFont
import io.github.zaryob.fumiha.reader.resources.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.luminance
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
import io.github.zaryob.fumiha.data.NOTEBOOK_BIN_DAYS
import io.github.zaryob.fumiha.engine.isCoverTemplateId
import io.github.zaryob.fumiha.state.NOTEBOOK_COVER_PAGE
import io.github.zaryob.fumiha.state.NotebookCover
import io.github.zaryob.fumiha.state.StudyNotebookView
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.defaultNotebookCover
import io.github.zaryob.fumiha.state.notebookCover
import io.github.zaryob.fumiha.state.notebookCoverColors
import io.github.zaryob.fumiha.state.notebookCoverPatterns
import io.github.zaryob.fumiha.state.notebookSorts
import io.github.zaryob.fumiha.state.sortedAs
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.core.ui.ruleColour
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.InkTertiary
import io.github.zaryob.fumiha.core.ui.NOTEBOOK_COVER_RATIO
import io.github.zaryob.fumiha.core.ui.notebookCoverPlace
import io.github.zaryob.fumiha.core.ui.NotebookCoverArt
import io.github.zaryob.fumiha.core.ui.NotebookCoverBlank
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.localizedNameComparator
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.eInkPress
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The notebooks on their shelf, laid out as the library lays out its books: covers of one size in
 * a grid that fits the screen and turns in pages. Which of its screens is open is kept with the
 * rest of the app's state (`notes.view`), so Back steps out of them and turning the tablet keeps
 * them: "new" makes a notebook, "cover" dresses one, "bin" holds the deleted ones.
 */
@Composable
fun NotebookShelf(host: NotebookHost, state: UiState, modifier: Modifier, dispatch: (String) -> Unit) {
    val close = { dispatch("set:notes.view:null") }
    val target = state.studyNotebooks().firstOrNull { it.id == state.s("notes.menu") }
    val phone = phoneReader()
    when {
        state.s("notes.view") == "new" ->
            NewNotebookCreatorPane(host, state, { onImported -> host.requestCustomTemplateImport(onImported) }, onCancel = close, onCreated = close, modifier = modifier)
        phone && state.s("notes.view") == "bin" -> PhoneNotebookBin(host, state, modifier, dispatch, close)
        phone && state.s("notes.view") == "cover" && target != null -> PhoneNotebookCover(host, state, target, modifier, dispatch, close)
        phone -> PhoneNotebookGrid(host, state, modifier, dispatch)
        state.s("notes.view") == "bin" -> NotebookBin(state, modifier, dispatch, close)
        state.s("notes.view") == "cover" && target != null -> NotebookCoverPane(target, modifier, dispatch, close)
        else -> NotebookGrid(host, state, modifier, dispatch)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NotebookGrid(host: NotebookHost, state: UiState, modifier: Modifier, dispatch: (String) -> Unit) {
    val sort = state.s("notes.sort").takeIf { it in notebookSorts } ?: notebookSorts.first()
    val listed = state.studyNotebooks()
    val comparator = remember { localizedNameComparator() }
    val notebooks = remember(listed, sort) { listed.sortedAs(sort, comparator) }
    val sortLabels = mapOf(
        "recent" to stringResource(Res.string.scrap_sort_recent),
        "title" to stringResource(Res.string.scrap_sort_title),
        "book" to stringResource(Res.string.scrap_sort_book),
    )
    val previews = host.notebookPreviews
    val menuId = state.s("notes.menu")
    val menuFor = notebooks.firstOrNull { it.id == menuId }
    val binned = state.deletedNotebooks().size
    val fontScale = LocalDensity.current.fontScale
    Box(modifier.background(Paper).consumeBackgroundTaps().testTag("notebook-index")) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = SHELF_PAD, end = SHELF_PAD, top = 14.dp, bottom = 6.dp).heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(Res.string.scrap_notebooks), color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    fontFamily = TitleFont, maxLines = 1)
                Spacer(Modifier.weight(1f))
                if (notebooks.size > 1) {
                    WordAction(sortLabels.getValue(sort) + " ⌄", Modifier.testTag("notebook-index-sort")
                        .semantics { contentDescription = sortLabels.getValue(sort) }) { dispatch("set:notes.view:sort") }
                }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = SHELF_PAD)) {
                val columns = when {
                    maxWidth < 472.dp -> 3
                    maxWidth < 912.dp -> 4
                    else -> 5
                }
                val gap = 18.dp
                // Under each cover: 7 dp, a two-line 14 sp title, 3 dp and one 13 sp line, at 1.3 line height.
                val caption = (10f + (2 * 14 * 1.3f + 13 * 1.3f) * fontScale + 2f).dp.coerceAtLeast(56.dp)
                val cell = (maxWidth - gap * (columns - 1)) / columns
                val body = maxHeight - SHELF_FOOTER - 8.dp
                // No taller than a book cover in the library, so the two shelves hold things of one size.
                var cover = (cell * NOTEBOOK_COVER_RATIO).coerceAtMost(224.dp)
                var rows = ((body + gap) / (cover + caption + gap)).toInt()
                // A leftover strip nearly a row tall is better spent on one more row of slightly smaller covers.
                val tighter = (body + gap) / (rows + 1) - gap - caption
                if (rows < 1 || (tighter >= cover * 0.75f && tighter < cover)) {
                    rows += 1
                    cover = tighter.coerceAtLeast(96.dp)
                }
                val coverWidth = cover / NOTEBOOK_COVER_RATIO
                // The first place on the shelf is for a notebook not made yet.
                val places: List<StudyNotebookView?> = listOf(null) + notebooks
                val perPage = (rows * columns).coerceAtLeast(1)
                val pages = ((places.size + perPage - 1) / perPage).coerceAtLeast(1)
                val page = state.i("notes.page").coerceIn(0, pages - 1)
                Column(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
                        places.drop(page * perPage).take(perPage).chunked(columns).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                                row.forEach { notebook ->
                                    if (notebook == null) {
                                        val label = stringResource(Res.string.scrap_new_notebook)
                                        Box(
                                            Modifier.weight(1f).testTag("notebook-index-new").semantics { contentDescription = label }
                                                .clickable(interactionSource = null, indication = eInkPress(), role = Role.Button) { dispatch("set:notes.view:new") },
                                            contentAlignment = Alignment.TopStart,
                                        ) { NotebookCoverBlank(label, Modifier.width(coverWidth).height(cover), frameColour(), if (tabletLayout()) Accent else Ink) }
                                        return@forEach
                                    }
                                    val preview = previews[notebook.id]
                                    val chosen = notebook.id == menuId
                                    Column(
                                        Modifier.weight(1f).testTag("notebook-index-item")
                                            .semantics { if (chosen) selected = true }
                                            .combinedClickable(
                                                interactionSource = null,
                                                indication = null,
                                                role = Role.Button,
                                                onLongClickLabel = stringResource(Res.string.scrap_notebook_actions),
                                                onLongClick = { dispatch("set:notes.menu:${notebook.id}") },
                                            ) { dispatch("noteOpen:${notebook.id}") },
                                    ) {
                                        // The place keeps its full height, so the words under it stand level with the frame of a new notebook.
                                        Box(Modifier.fillMaxWidth().height(cover), contentAlignment = Alignment.TopStart) {
                                            Box(Modifier.width(drawnCover(coverWidth)).height(drawnCover(cover)).chosenFrame(chosen, 4.dp)) {
                                                NotebookFace(host, state, notebook, preview, Modifier.fillMaxSize().notebookCoverPlace(notebook.id))
                                            }
                                        }
                                        Box(Modifier.fillMaxWidth().height(caption)) {
                                            Column(Modifier.fillMaxWidth().padding(top = 7.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text(notebook.title, Modifier.padding(end = 30.dp), color = Ink, fontSize = 14.sp, lineHeight = (14 * 1.3f).sp,
                                                    fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                // The book it belongs with when it has one, else how many pages; then when it was written in.
                                                val meta = listOfNotNull(
                                                    notebook.bookTitle.takeIf { it.isNotBlank() }
                                                        ?: preview?.let { pluralStringResource(Res.plurals.scrap_page_count, it.pageCount, it.pageCount) },
                                                    notebook.updatedAt.takeIf { it > 0 }?.let { formatRelativeDayTime(it) },
                                                ).joinToString(" · ")
                                                Text(meta, color = InkSecondary, fontSize = 13.sp, lineHeight = (13 * 1.3f).sp, maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis)
                                            }
                                            val actionsLabel = stringResource(Res.string.scrap_notebook_actions)
                                            Box(
                                                Modifier.align(Alignment.TopEnd).size(48.dp).testTag("notebook-index-more")
                                                    .semantics { contentDescription = actionsLabel }
                                                    .clickable(interactionSource = null, indication = eInkPress(), role = Role.Button) {
                                                        dispatch("set:notes.menu:${notebook.id}")
                                                    },
                                                contentAlignment = Alignment.TopEnd,
                                            ) {
                                                Text("···", Modifier.padding(top = 7.dp), color = Ink, fontSize = 15.sp, lineHeight = (14 * 1.3f).sp,
                                                    fontWeight = FontWeight.Bold, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().height(SHELF_FOOTER), verticalAlignment = Alignment.CenterVertically) {
                        Text(pluralStringResource(Res.plurals.scrap_notebook_count, notebooks.size, notebooks.size),
                            color = InkSecondary, fontSize = 13.sp, maxLines = 1)
                        if (binned > 0) {
                            Spacer(Modifier.width(12.dp))
                            WordAction(stringResource(Res.string.scrap_bin_open, binned), Modifier.testTag("notebook-index-bin")) {
                                dispatch("set:notes.view:bin")
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        if (pages > 1) ShelfPager(page, pages) { dispatch("set:notes.page:$it") }
                    }
                }
            }
            DayHighlightCard(host, state, side = SHELF_PAD, dispatch)
        }
        FootSheet(state.s("notes.view") == "sort") { ShelfSheet(stringResource(Res.string.scrap_sort), "notebook-sort-sheet", { dispatch("set:notes.view:null") }) {
            notebookSorts.forEachIndexed { index, key ->
                SheetRow(sortLabels.getValue(key), last = index == notebookSorts.lastIndex, chosen = key == sort) {
                    dispatch("set:notes.sort:$key")
                    dispatch("set:notes.page:0")
                    dispatch("set:notes.view:null")
                }
            }
        } }
        FootSheet(menuFor) { NotebookActions(it, dispatch) { dispatch("set:notes.menu:null") } }
    }
}

/** How much smaller than its place a cover is drawn on a tablet: the room left over is for its shadow. */
private const val TABLET_COVER_PLACE = 1.15f

/** The size to draw a notebook's cover at where the layout gives it [place], a width or a height: smaller on a [tablet], the whole place elsewhere. */
internal fun drawnCover(place: Dp, tablet: Boolean): Dp = if (tablet) place / TABLET_COVER_PLACE else place

@Composable
internal fun drawnCover(place: Dp): Dp = drawnCover(place, tabletLayout())

/**
 * What stands for a notebook on the shelf: its cover, or its page when it was set to show that. A
 * phone's own shelf draws the cover [soft], and a small one there has no name on it unless [titled].
 */
@Composable
internal fun NotebookFace(host: NotebookHost, state: UiState, notebook: StudyNotebookView, preview: NotebookPreview?, modifier: Modifier,
    soft: Boolean = false, titled: Boolean = true) {
    val cover = notebookCover(notebook.cover, notebook.id)
    // Notebooks made before covers were cloth may open with a printed cover page, which stays their face.
    val printed = notebook.cover.isEmpty() && preview != null && isCoverTemplateId(preview.page.template)
    if (cover != null && !printed) NotebookCoverArt(if (titled) notebook.title else "", cover.pattern, cover.color, modifier, soft)
    else Box(modifier) {
        ThumbnailTemplates(host) { PagePreview(preview?.page ?: ScrapPage(), notebook.template, state.color, Modifier.fillMaxWidth()) }
    }
}

@Composable
private fun ShelfPager(page: Int, pages: Int, go: (Int) -> Unit) {
    BarButton("left", stringResource(Res.string.scrap_previous_page), enabled = page > 0) { go(page - 1) }
    Text("${page + 1} / $pages", Modifier.padding(horizontal = 8.dp), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    BarButton("right", stringResource(Res.string.scrap_next_page), enabled = page < pages - 1) { go(page + 1) }
}

private val SHELF_PAD = 24.dp
internal val SHELF_FOOTER = 48.dp

/** A word that is a button, as the library's bar and headings have them. */
@Composable
internal fun WordAction(label: String, modifier: Modifier = Modifier, strong: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val tint = if (enabled) Ink else InkTertiary
    Box(
        modifier.widthIn(min = 48.dp).heightIn(min = 48.dp)
            .then(if (strong) Modifier.strongWord(tint) else Modifier)
            .clickable(interactionSource = null, indication = eInkPress(), enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (strong) 14.dp else 6.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = tint, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
}

/** A sheet along the bottom edge, as the library's are; a touch anywhere else puts it away. */
@Composable
private fun ShelfSheet(title: String, tag: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val tablet = tabletLayout()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClick = close))
        Column(
            Modifier.align(Alignment.BottomCenter).risesFromFoot().fillMaxWidth().then(if (tablet) Modifier.risenEdge() else Modifier)
                .background(Paper).consumeBackgroundTaps().imePadding()
                .drawBehind { if (!tablet) drawRect(Ink, Offset.Zero, Size(size.width, 1.5.dp.toPx())) }
                .padding(horizontal = 20.dp, vertical = 16.dp).testTag(tag),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, Modifier.weight(1f), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = TitleFont,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                WordAction(stringResource(Res.string.scrap_close), strong = true, onClick = close)
            }
            content()
        }
    }
}

/**
 * What can be done with one notebook. Renaming takes the sheet's place rather than opening a
 * window over it. Deleting asks nothing: the notebook waits among the deleted ones for a month.
 */
@Composable
private fun NotebookActions(notebook: StudyNotebookView, dispatch: (String) -> Unit, close: () -> Unit) {
    var renaming by rememberSaveable(notebook.id) { mutableStateOf(false) }
    var name by rememberSaveable(notebook.id) { mutableStateOf(notebook.title) }
    ShelfSheet(notebook.title, "notebook-actions", close) {
        if (renaming) {
            fun save() {
                val trimmed = name.trim()
                if (trimmed.isNotEmpty() && trimmed != notebook.title) dispatch("noteRename:${notebook.id}:$trimmed")
                close()
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NotebookNameField(name, { name = it }, Modifier.weight(1f), "notebook-rename-field", focused = true, onDone = ::save)
                WordAction(stringResource(Res.string.scrap_cancel)) { renaming = false }
                WordAction(stringResource(Res.string.scrap_save), strong = true) { save() }
            }
        } else Column {
            SheetRow(stringResource(Res.string.scrap_open_short)) { close(); dispatch("noteOpen:${notebook.id}") }
            SheetRow(stringResource(Res.string.scrap_cover)) { dispatch("set:notes.view:cover") }
            SheetRow(stringResource(Res.string.scrap_rename)) { renaming = true }
            SheetRow(stringResource(Res.string.scrap_delete), last = true, tag = "notebook-delete") { close(); dispatch("noteDelete:${notebook.id}") }
        }
    }
}

@Composable
internal fun NotebookNameField(
    name: String, onName: (String) -> Unit, modifier: Modifier, tag: String, focused: Boolean = false, onDone: () -> Unit = {},
) {
    val label = stringResource(Res.string.scrap_notebook_name)
    Box(Modifier.heightIn(min = 48.dp).then(modifier).then(if (tabletLayout()) Modifier.background(PaperTint) else Modifier.border(1.5.dp, Ink)).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
        NameInput(name, { onName(it.take(NOTEBOOK_NAME_LENGTH)) }, label, tag, focused, onDone, Modifier.fillMaxWidth())
    }
}

internal const val NOTEBOOK_NAME_LENGTH = 60

/**
 * One line to type a name into, without a frame of its own; [label] stands in it while it is empty. On an iPad it is the system's own text
 * field, which also takes what an Apple Pencil writes on it.
 */
@Composable
internal expect fun NameInput(
    name: String, onName: (String) -> Unit, label: String, tag: String, focused: Boolean, onDone: () -> Unit, modifier: Modifier,
)

/** The bar a screen of the shelf opens with: the way back, what the screen is, and what finishes it. */
@Composable
fun ShelfScreenBar(title: String, close: () -> Unit, content: @Composable () -> Unit = {}) {
    val rule = ruleColour()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp)
            .drawBehind { drawRect(rule, Offset(0f, size.height - 1.5.dp.toPx()), Size(size.width, 1.5.dp.toPx())) }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BarButton("back", stringResource(Res.string.scrap_back), onClick = close)
        Text(title, Modifier.weight(1f), color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = TitleFont,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        content()
        Spacer(Modifier.width(8.dp))
    }
}

/** Dresses a notebook: the cover as it will stand on the shelf, with its patterns and cloths below. */
@Composable
private fun NotebookCoverPane(notebook: StudyNotebookView, modifier: Modifier, dispatch: (String) -> Unit, close: () -> Unit) {
    val start = notebookCover(notebook.cover, notebook.id)
    var pattern by rememberSaveable(notebook.id) { mutableStateOf((start ?: defaultNotebookCover(notebook.id)).pattern) }
    var color by rememberSaveable(notebook.id) { mutableStateOf((start ?: defaultNotebookCover(notebook.id)).color) }
    fun save(cover: String) {
        dispatch("noteCover:${notebook.id}:$cover")
        dispatch("set:notes.menu:null")
        close()
    }
    Column(modifier.background(Paper).consumeBackgroundTaps().testTag("notebook-cover-pane")) {
        ShelfScreenBar(stringResource(Res.string.scrap_cover), close) {
            WordAction(stringResource(Res.string.scrap_save), Modifier.testTag("notebook-cover-save"), strong = true) {
                save(NotebookCover(pattern, color).encode())
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
            val width = drawnCover(280.dp)
            NotebookCoverArt(notebook.title, pattern, color, Modifier.width(width).height(width * NOTEBOOK_COVER_RATIO))
            CoverChoices(pattern, color, { pattern = it }, { color = it }, Modifier.fillMaxWidth(), swatch = drawnCover(72.dp), align = Alignment.CenterHorizontally)
            WordAction(stringResource(Res.string.scrap_cover_page), Modifier.testTag("notebook-cover-page")) { save(NOTEBOOK_COVER_PAGE) }
        }
    }
}

/** The patterns, each shown on the cloth chosen, and the cloths; the choice in force is framed and ticked. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CoverChoices(
    pattern: String, color: String, onPattern: (String) -> Unit, onColor: (String) -> Unit, modifier: Modifier,
    swatch: Dp, align: Alignment.Horizontal = Alignment.Start, rows: Boolean = false,
) {
    // [rows] keeps the patterns and the colours each on one line that scrolls sideways.
    @Composable
    fun Line(gap: Dp, content: @Composable () -> Unit) = if (rows) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(gap)) { content() }
    } else {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(gap), verticalArrangement = Arrangement.spacedBy(if (gap > 8.dp) 10.dp else 8.dp)) { content() }
    }
    Column(modifier, horizontalAlignment = align, verticalArrangement = Arrangement.spacedBy(if (rows) 10.dp else 18.dp)) {
        Line(14.dp) {
            notebookCoverPatterns.forEach { (id, name) ->
                val chosen = id == pattern
                val label = tr(name)
                Column(
                    Modifier.widthIn(min = 48.dp).testTag("cover-pattern-$id").semantics { selected = chosen; contentDescription = label }
                        .clickable(interactionSource = null, indication = eInkPress(), role = Role.Button) { onPattern(id) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.chosenFrame(chosen, 2.dp).padding(5.dp)) {
                        NotebookCoverArt("", id, color, Modifier.width(swatch).height(swatch * NOTEBOOK_COVER_RATIO))
                    }
                    Text(label, color = Ink, fontSize = 13.sp, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                }
            }
        }
        Line(8.dp) {
            notebookCoverColors.forEach { (hex, name) ->
                val chosen = hex == color
                val label = tr(name)
                // The cloth shown is the one the cover will be drawn in.
                val cloth = io.github.zaryob.fumiha.core.ui.notebookCloth(hex).color
                Box(
                    Modifier.size(52.dp).testTag("cover-color-${hex.drop(1)}").semantics { selected = chosen; contentDescription = label }
                        .clickable(interactionSource = null, indication = eInkPress(), role = Role.Button) { onColor(hex) }
                        .chosenFrame(chosen, 2.dp).padding(5.dp)
                        // On a tablet the cloths stand bare; only one as light as the paper keeps a line.
                        .background(cloth).then(if (!tabletLayout()) Modifier.border(1.dp, Ink) else if (cloth.luminance() > 0.7f) Modifier.border(1.dp, ruleColour()) else Modifier),
                    contentAlignment = Alignment.Center,
                ) { if (chosen) Icon("done", Modifier.size(20.dp), if (cloth.luminance() > 0.4f) Ink else Paper) }
            }
        }
    }
}

/** Deleted notebooks, the last deleted first, each with the way to bring it back and how long that lasts. */
@Composable
private fun NotebookBin(state: UiState, modifier: Modifier, dispatch: (String) -> Unit, close: () -> Unit) {
    val binned = state.deletedNotebooks()
    val rule = ruleColour()
    var purging by rememberSaveable { mutableStateOf("") }
    Column(modifier.background(Paper).consumeBackgroundTaps().testTag("notebook-bin")) {
        ShelfScreenBar(stringResource(Res.string.scrap_bin), close)
        Text(
            if (binned.isEmpty()) stringResource(Res.string.scrap_bin_empty) else stringResource(Res.string.scrap_bin_hint, NOTEBOOK_BIN_DAYS),
            Modifier.padding(horizontal = SHELF_PAD, vertical = 14.dp), color = Ink, fontSize = 15.sp,
        )
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = SHELF_PAD)) {
            val perPage = ((maxHeight - SHELF_FOOTER) / BIN_ROW).toInt().coerceAtLeast(1)
            val pages = ((binned.size + perPage - 1) / perPage).coerceAtLeast(1)
            val page = state.i("notes.binPage").coerceIn(0, pages - 1)
            Column(Modifier.fillMaxSize()) {
                binned.drop(page * perPage).take(perPage).forEach { notebook ->
                    Row(
                        Modifier.fillMaxWidth().height(BIN_ROW)
                            .drawBehind { drawRect(rule, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        val cover = notebookCover(notebook.cover, notebook.id) ?: defaultNotebookCover(notebook.id)
                        NotebookCoverArt("", cover.pattern, cover.color, Modifier.width(drawnCover(48.dp)).height(drawnCover(64.dp)))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(notebook.title, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val left = (NOTEBOOK_BIN_DAYS - ((currentEpochMillis() - notebook.deletedAt) / 86_400_000L).toInt()).coerceAtLeast(1)
                            Text(if (purging == notebook.id) stringResource(Res.string.scrap_bin_purge_confirm) else pluralStringResource(Res.plurals.scrap_bin_left, left, left),
                                color = if (purging == notebook.id) Ink else InkSecondary, fontSize = 13.sp, maxLines = if (purging == notebook.id) 3 else 1)
                        }
                        if (purging == notebook.id) {
                            WordAction(stringResource(Res.string.scrap_cancel)) { purging = "" }
                            WordAction(stringResource(Res.string.scrap_delete), strong = true) { purging = ""; dispatch("notePurge:${notebook.id}") }
                        } else {
                            WordAction(stringResource(Res.string.scrap_delete)) { purging = notebook.id }
                            WordAction(stringResource(Res.string.scrap_bin_restore), Modifier.testTag("notebook-restore"), strong = true) { dispatch("noteRestore:${notebook.id}") }
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth().height(SHELF_FOOTER), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.weight(1f))
                    if (pages > 1) ShelfPager(page, pages) { dispatch("set:notes.binPage:$it") }
                }
            }
        }
    }
}

private val BIN_ROW = 84.dp
