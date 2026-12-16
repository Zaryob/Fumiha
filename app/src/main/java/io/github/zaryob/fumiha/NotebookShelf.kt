package io.github.zaryob.fumiha

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.data.NOTEBOOK_BIN_DAYS
import io.github.zaryob.fumiha.engine.isCoverTemplateId
import io.github.zaryob.fumiha.prototype.data.NOTEBOOK_COVER_PAGE
import io.github.zaryob.fumiha.prototype.data.NotebookCover
import io.github.zaryob.fumiha.prototype.data.StudyNotebookView
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.data.defaultNotebookCover
import io.github.zaryob.fumiha.prototype.data.notebookCover
import io.github.zaryob.fumiha.prototype.data.notebookCoverColors
import io.github.zaryob.fumiha.prototype.data.notebookCoverPatterns
import io.github.zaryob.fumiha.prototype.data.notebookSorts
import io.github.zaryob.fumiha.prototype.data.sortedAs
import io.github.zaryob.fumiha.prototype.ui.Icon
import io.github.zaryob.fumiha.prototype.ui.Ink
import io.github.zaryob.fumiha.prototype.ui.InkTertiary
import io.github.zaryob.fumiha.prototype.ui.InkSecondary
import io.github.zaryob.fumiha.prototype.ui.NOTEBOOK_COVER_RATIO
import io.github.zaryob.fumiha.prototype.ui.NotebookCoverArt
import io.github.zaryob.fumiha.prototype.ui.NotebookCoverBlank
import io.github.zaryob.fumiha.prototype.ui.Paper
import io.github.zaryob.fumiha.prototype.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.prototype.ui.parsePaperInkColor
import io.github.zaryob.fumiha.prototype.ui.tr

/**
 * The notebooks on their shelf, laid out as the library lays out its books: covers of one size in
 * a grid that fits the screen and turns in pages. Which of its screens is open is kept with the
 * rest of the app's state (`notes.view`), so Back steps out of them and turning the tablet keeps
 * them: "new" makes a notebook, "cover" dresses one, "bin" holds the deleted ones.
 */
@Composable
internal fun NotebookShelf(model: ReadingModel, state: UiState, modifier: Modifier, dispatch: (String) -> Unit) {
    val pickCustomFile = LocalPickCustomTemplateFile.current
    val close = { dispatch("set:notes.view:null") }
    val target = state.studyNotebooks().firstOrNull { it.id == state.s("notes.menu") }
    when {
        state.s("notes.view") == "new" ->
            NewNotebookCreatorPane(model, state, { onImported -> pickCustomFile?.invoke(onImported) }, onCancel = close, onCreated = close, modifier = modifier)
        state.s("notes.view") == "bin" -> NotebookBin(state, modifier, dispatch, close)
        state.s("notes.view") == "cover" && target != null -> NotebookCoverPane(target, modifier, dispatch, close)
        else -> NotebookGrid(model, state, modifier, dispatch)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NotebookGrid(model: ReadingModel, state: UiState, modifier: Modifier, dispatch: (String) -> Unit) {
    val sort = state.s("notes.sort").takeIf { it in notebookSorts } ?: notebookSorts.first()
    val locale = LocalConfiguration.current.locales[0]
    val listed = state.studyNotebooks()
    val notebooks = remember(listed, sort, locale) { listed.sortedAs(sort, java.text.Collator.getInstance(locale)) }
    val sortLabels = mapOf(
        "recent" to stringResource(R.string.scrap_sort_recent),
        "title" to stringResource(R.string.scrap_sort_title),
        "book" to stringResource(R.string.scrap_sort_book),
    )
    val previews = model.notebookPreviews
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
                Text(stringResource(R.string.scrap_notebooks), color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Serif, maxLines = 1)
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
                                        val label = stringResource(R.string.scrap_new_notebook)
                                        Box(
                                            Modifier.weight(1f).testTag("notebook-index-new").semantics { contentDescription = label }
                                                .clickable(interactionSource = null, indication = null, role = Role.Button) { dispatch("set:notes.view:new") },
                                            contentAlignment = Alignment.TopStart,
                                        ) { NotebookCoverBlank(label, Modifier.width(coverWidth).height(cover)) }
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
                                                onLongClickLabel = stringResource(R.string.scrap_notebook_actions),
                                                onLongClick = { dispatch("set:notes.menu:${notebook.id}") },
                                            ) { dispatch("noteOpen:${notebook.id}") },
                                    ) {
                                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopStart) {
                                            Box(Modifier.width(coverWidth).height(cover).then(if (chosen) Modifier.border(4.dp, Ink) else Modifier)) {
                                                NotebookFace(model, state, notebook, preview, Modifier.fillMaxSize())
                                            }
                                        }
                                        Box(Modifier.fillMaxWidth().height(caption)) {
                                            Column(Modifier.fillMaxWidth().padding(top = 7.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text(notebook.title, Modifier.padding(end = 30.dp), color = Ink, fontSize = 14.sp, lineHeight = (14 * 1.3f).sp,
                                                    fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                // The book it belongs with when it has one, else how many pages; then when it was written in.
                                                val meta = listOfNotNull(
                                                    notebook.bookTitle.takeIf { it.isNotBlank() }
                                                        ?: preview?.let { pluralStringResource(R.plurals.scrap_page_count, it.pageCount, it.pageCount) },
                                                    notebook.updatedAt.takeIf { it > 0 }?.let { writtenAgo(it) },
                                                ).joinToString(" · ")
                                                Text(meta, color = InkSecondary, fontSize = 13.sp, lineHeight = (13 * 1.3f).sp, maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis)
                                            }
                                            val actionsLabel = stringResource(R.string.scrap_notebook_actions)
                                            Box(
                                                Modifier.align(Alignment.TopEnd).size(48.dp).testTag("notebook-index-more")
                                                    .semantics { contentDescription = actionsLabel }
                                                    .clickable(interactionSource = null, indication = null, role = Role.Button) {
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
                        Text(pluralStringResource(R.plurals.scrap_notebook_count, notebooks.size, notebooks.size),
                            color = InkSecondary, fontSize = 13.sp, maxLines = 1)
                        if (binned > 0) {
                            Spacer(Modifier.width(12.dp))
                            WordAction(stringResource(R.string.scrap_bin_open, binned), Modifier.testTag("notebook-index-bin")) {
                                dispatch("set:notes.view:bin")
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        if (pages > 1) ShelfPager(page, pages) { dispatch("set:notes.page:$it") }
                    }
                }
            }
        }
        if (state.s("notes.view") == "sort") ShelfSheet(stringResource(R.string.scrap_sort), "notebook-sort-sheet", { dispatch("set:notes.view:null") }) {
            notebookSorts.forEachIndexed { index, key ->
                SheetRow(sortLabels.getValue(key), last = index == notebookSorts.lastIndex, chosen = key == sort) {
                    dispatch("set:notes.sort:$key")
                    dispatch("set:notes.page:0")
                    dispatch("set:notes.view:null")
                }
            }
        }
        if (menuFor != null) NotebookActions(menuFor, dispatch) { dispatch("set:notes.menu:null") }
    }
}

/** What stands for a notebook on the shelf: its cover, or its page when it was set to show that. */
@Composable
internal fun NotebookFace(model: ReadingModel, state: UiState, notebook: StudyNotebookView, preview: NotebookPreview?, modifier: Modifier) {
    val cover = notebookCover(notebook.cover, notebook.id)
    // Notebooks made before covers were cloth may open with a printed cover page, which stays their face.
    val printed = notebook.cover.isEmpty() && preview != null && isCoverTemplateId(preview.page.template)
    if (cover != null && !printed) NotebookCoverArt(notebook.title, cover.pattern, cover.color, modifier)
    else Box(modifier) {
        ThumbnailTemplates(model) { PagePreview(preview?.page ?: ScrapPage(), notebook.template, state.color, Modifier.fillMaxWidth()) }
    }
}

@Composable
private fun ShelfPager(page: Int, pages: Int, go: (Int) -> Unit) {
    BarButton("left", stringResource(R.string.scrap_previous_page), enabled = page > 0) { go(page - 1) }
    Text("${page + 1} / $pages", Modifier.padding(horizontal = 8.dp), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    BarButton("right", stringResource(R.string.scrap_next_page), enabled = page < pages - 1) { go(page + 1) }
}

/** "3 days ago", "yesterday": how long ago, in the device's own words, down to the day. */
internal fun writtenAgo(time: Long): String = android.text.format.DateUtils.getRelativeTimeSpanString(
    time, System.currentTimeMillis(), android.text.format.DateUtils.DAY_IN_MILLIS,
    android.text.format.DateUtils.FORMAT_ABBREV_RELATIVE,
).toString()

private val SHELF_PAD = 24.dp
private val SHELF_FOOTER = 48.dp

/** A word that is a button, as the library's bar and headings have them. */
@Composable
internal fun WordAction(label: String, modifier: Modifier = Modifier, strong: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val tint = if (enabled) Ink else io.github.zaryob.fumiha.prototype.ui.InkTertiary
    Box(
        modifier.widthIn(min = 48.dp).heightIn(min = 48.dp)
            .then(if (strong) Modifier.border(1.5.dp, tint) else Modifier)
            .clickable(interactionSource = null, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (strong) 14.dp else 6.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = tint, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
}

/** A sheet along the bottom edge, as the library's are; a touch anywhere else puts it away. */
@Composable
private fun ShelfSheet(title: String, tag: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClick = close))
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Paper).consumeBackgroundTaps().imePadding()
                .drawBehind { drawRect(Ink, Offset.Zero, Size(size.width, 1.5.dp.toPx())) }
                .padding(horizontal = 20.dp, vertical = 16.dp).testTag(tag),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, Modifier.weight(1f), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                WordAction(stringResource(R.string.scrap_close), strong = true, onClick = close)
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
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            fun save() {
                val trimmed = name.trim()
                if (trimmed.isNotEmpty() && trimmed != notebook.title) dispatch("noteRename:${notebook.id}:$trimmed")
                close()
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NotebookNameField(name, { name = it }, Modifier.weight(1f), Modifier.focusRequester(focus).testTag("notebook-rename-field"), ::save)
                WordAction(stringResource(R.string.scrap_cancel)) { renaming = false }
                WordAction(stringResource(R.string.scrap_save), strong = true) { save() }
            }
        } else Column {
            SheetRow(stringResource(R.string.scrap_open_short)) { close(); dispatch("noteOpen:${notebook.id}") }
            SheetRow(stringResource(R.string.scrap_cover)) { dispatch("set:notes.view:cover") }
            SheetRow(stringResource(R.string.scrap_rename)) { renaming = true }
            SheetRow(stringResource(R.string.scrap_delete), last = true, tag = "notebook-delete") { close(); dispatch("noteDelete:${notebook.id}") }
        }
    }
}

@Composable
internal fun NotebookNameField(name: String, onName: (String) -> Unit, modifier: Modifier, field: Modifier, onDone: () -> Unit = {}) {
    val label = stringResource(R.string.scrap_notebook_name)
    Box(Modifier.heightIn(min = 48.dp).then(modifier).border(1.5.dp, Ink).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
        if (name.isEmpty()) Text(label, color = InkSecondary, fontSize = 16.sp, maxLines = 1)
        BasicTextField(
            name, { onName(it.take(60)) }, field.fillMaxWidth().semantics { contentDescription = label }, singleLine = true,
            textStyle = TextStyle(color = Ink, fontSize = 16.sp), cursorBrush = SolidColor(Ink),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
        )
    }
}

@Composable
internal fun SheetRow(label: String, last: Boolean = false, chosen: Boolean = false, tag: String = "", enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .then(if (last) Modifier else Modifier.drawBehind {
                val line = 1.dp.toPx()
                drawRect(Ink, Offset(0f, size.height - line), Size(size.width, line))
            })
            .then(if (tag.isEmpty()) Modifier else Modifier.testTag(tag))
            .semantics { if (chosen) selected = true }
            .clickable(interactionSource = null, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), color = if (enabled) Ink else InkTertiary, fontSize = 16.sp, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
        // The choice in force is marked by a tick as well as by weight.
        if (chosen) Text("✓", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

/** The bar a screen of the shelf opens with: the way back, what the screen is, and what finishes it. */
@Composable
internal fun ShelfScreenBar(title: String, close: () -> Unit, content: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp)
            .drawBehind { drawRect(Ink, Offset(0f, size.height - 1.5.dp.toPx()), Size(size.width, 1.5.dp.toPx())) }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BarButton("back", stringResource(R.string.scrap_back), onClick = close)
        Text(title, Modifier.weight(1f), color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif,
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
        ShelfScreenBar(stringResource(R.string.scrap_cover), close) {
            WordAction(stringResource(R.string.scrap_save), Modifier.testTag("notebook-cover-save"), strong = true) {
                save(NotebookCover(pattern, color).encode())
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
            NotebookCoverArt(notebook.title, pattern, color, Modifier.width(280.dp).height(280.dp * NOTEBOOK_COVER_RATIO))
            CoverChoices(pattern, color, { pattern = it }, { color = it }, Modifier.fillMaxWidth(), align = Alignment.CenterHorizontally)
            WordAction(stringResource(R.string.scrap_cover_page), Modifier.testTag("notebook-cover-page")) { save(NOTEBOOK_COVER_PAGE) }
        }
    }
}

/** The patterns, each shown on the cloth chosen, and the cloths; the choice in force is framed and ticked. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CoverChoices(
    pattern: String, color: String, onPattern: (String) -> Unit, onColor: (String) -> Unit, modifier: Modifier,
    swatch: Dp = 72.dp, align: Alignment.Horizontal = Alignment.Start, rows: Boolean = false,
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
                        .clickable(interactionSource = null, indication = null, role = Role.Button) { onPattern(id) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.then(if (chosen) Modifier.border(2.dp, Ink) else Modifier).padding(5.dp)) {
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
                val cloth = parsePaperInkColor(hex)
                Box(
                    Modifier.size(52.dp).testTag("cover-color-${hex.drop(1)}").semantics { selected = chosen; contentDescription = label }
                        .clickable(interactionSource = null, indication = null, role = Role.Button) { onColor(hex) }
                        .then(if (chosen) Modifier.border(2.dp, Ink) else Modifier).padding(5.dp)
                        .background(cloth).border(1.dp, Ink),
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
    var purging by rememberSaveable { mutableStateOf("") }
    Column(modifier.background(Paper).consumeBackgroundTaps().testTag("notebook-bin")) {
        ShelfScreenBar(stringResource(R.string.scrap_bin), close)
        Text(
            if (binned.isEmpty()) stringResource(R.string.scrap_bin_empty) else stringResource(R.string.scrap_bin_hint, NOTEBOOK_BIN_DAYS),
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
                            .drawBehind { drawRect(Ink, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        val cover = notebookCover(notebook.cover, notebook.id) ?: defaultNotebookCover(notebook.id)
                        NotebookCoverArt("", cover.pattern, cover.color, Modifier.width(48.dp).height(64.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(notebook.title, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val left = (NOTEBOOK_BIN_DAYS - ((System.currentTimeMillis() - notebook.deletedAt) / 86_400_000L).toInt()).coerceAtLeast(1)
                            Text(if (purging == notebook.id) stringResource(R.string.scrap_bin_purge_confirm) else pluralStringResource(R.plurals.scrap_bin_left, left, left),
                                color = if (purging == notebook.id) Ink else InkSecondary, fontSize = 13.sp, maxLines = 1)
                        }
                        if (purging == notebook.id) {
                            WordAction(stringResource(R.string.scrap_cancel)) { purging = "" }
                            WordAction(stringResource(R.string.scrap_delete), strong = true) { purging = ""; dispatch("notePurge:${notebook.id}") }
                        } else {
                            WordAction(stringResource(R.string.scrap_delete)) { purging = notebook.id }
                            WordAction(stringResource(R.string.scrap_bin_restore), Modifier.testTag("notebook-restore"), strong = true) { dispatch("noteRestore:${notebook.id}") }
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
