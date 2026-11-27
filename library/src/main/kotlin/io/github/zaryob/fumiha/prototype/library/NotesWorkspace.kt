package io.github.zaryob.fumiha.prototype.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.prototype.data.DemoStroke
import io.github.zaryob.fumiha.prototype.data.READER_INK_HEIGHT
import io.github.zaryob.fumiha.prototype.data.READER_INK_WIDTH
import io.github.zaryob.fumiha.prototype.data.StudyEntryView
import io.github.zaryob.fumiha.prototype.data.StudyNotebookView
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.data.encodeStudyInk
import io.github.zaryob.fumiha.prototype.ui.CardShape
import io.github.zaryob.fumiha.prototype.ui.CitationPill
import io.github.zaryob.fumiha.prototype.ui.ControlShape
import io.github.zaryob.fumiha.prototype.ui.Hairline
import io.github.zaryob.fumiha.prototype.ui.HairlineStrong
import io.github.zaryob.fumiha.prototype.ui.Icon
import io.github.zaryob.fumiha.prototype.ui.Ink
import io.github.zaryob.fumiha.prototype.ui.InkSecondary
import io.github.zaryob.fumiha.prototype.ui.InkTertiary
import io.github.zaryob.fumiha.prototype.ui.LocalDispatch
import io.github.zaryob.fumiha.prototype.ui.NoteTemplateChoices
import io.github.zaryob.fumiha.prototype.ui.Paper
import io.github.zaryob.fumiha.prototype.ui.PaperInkPreview
import io.github.zaryob.fumiha.prototype.ui.PaperInkStroke
import io.github.zaryob.fumiha.prototype.ui.PaperLift
import io.github.zaryob.fumiha.prototype.ui.PaperTemplateSurface
import io.github.zaryob.fumiha.prototype.ui.PaperTint
import io.github.zaryob.fumiha.prototype.ui.PillShape
import io.github.zaryob.fumiha.prototype.ui.T
import io.github.zaryob.fumiha.prototype.ui.action
import io.github.zaryob.fumiha.prototype.ui.tr
import kotlin.math.roundToInt

@Composable
internal fun NotesWorkspace(state: UiState, modifier: Modifier = Modifier) {
    val dispatch = LocalDispatch.current
    val notebooks = state.studyNotebooks()
    val activeId = state.s("notes.active").ifEmpty { notebooks.firstOrNull()?.id.orEmpty() }
    val activeNotebook = notebooks.firstOrNull { it.id == activeId }
    val entries = state.studyEntries().filter { it.noteId == activeId }
    val template = activeNotebook?.template ?: state.noteTemplate()
    var newNotebookTitle by rememberSaveable { mutableStateOf("") }
    var showNewNotebook by rememberSaveable { mutableStateOf(false) }
    var sketchMode by remember { mutableStateOf(false) }
    val notebookState = rememberSaveableStateHolder()
    LaunchedEffect(notebooks.size) {
        if (notebooks.any { it.title == newNotebookTitle.trim() }) {
            newNotebookTitle = ""
            showNewNotebook = false
        }
    }

    Column(modifier.fillMaxSize().background(Paper).imePadding()) {
        LibraryHeader(
            title = stringResource(R.string.lib_notes_workspace),
            backAction = "back",
            meta = "",
        ) {
            Spacer(Modifier.weight(1f))
            Row(
                Modifier
                    .widthIn(min = 48.dp)
                    .heightIn(min = 48.dp)
                    .clip(PillShape)
                    .background(if (sketchMode) Ink else PaperLift)
                    .border(0.75.dp, if (sketchMode) Ink else HairlineStrong, PillShape)
                    .clickable(role = Role.Button) { sketchMode = !sketchMode }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LibraryText(
                    stringResource(R.string.lib_notes_pen),
                    size = 13,
                    bold = sketchMode,
                    color = if (sketchMode) Paper else Ink,
                )
            }
            T(
                stringResource(R.string.lib_notes_export),
                action = "exportStudyNote",
                disabled = entries.isEmpty(),
                horizontalPadding = 14.dp,
                fontSize = 13,
            )
        }

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val wide = maxWidth >= 720.dp
            val notebookPicker: @Composable (Modifier) -> Unit = { pickerModifier ->
                Column(pickerModifier.background(Paper)) {
                    if (showNewNotebook) {
                        NewNotebookComposer(
                            title = newNotebookTitle,
                            onTitleChange = { newNotebookTitle = it },
                            onCancel = { showNewNotebook = false },
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                        )
                    } else {
                        SketchActionButton(
                            label = stringResource(R.string.lib_notes_new),
                            enabled = true,
                            emphasized = false,
                            onClick = { showNewNotebook = true },
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                    if (wide) {
                        NotebookSidebar(notebooks, activeId, Modifier.weight(1f).fillMaxWidth())
                    } else {
                        NotebookStrip(notebooks, activeId, Modifier.fillMaxWidth().bottomLine(1.dp))
                    }
                }
            }
            val notebookContent: @Composable (Modifier) -> Unit = { paneModifier ->
                notebookState.SaveableStateProvider(activeId) {
                    NotebookCanvasPane(
                        activeId = activeId,
                        notebookTitle = activeNotebook?.title.orEmpty(),
                        entries = entries,
                        focusEntry = state.s("notes.focusEntry"),
                        template = template,
                        sketchMode = sketchMode,
                        savingDraft = state.b("notes.saving.$activeId"),
                        dispatch = dispatch,
                        modifier = paneModifier,
                    )
                }
            }
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    notebookPicker(Modifier.width(208.dp).fillMaxHeight())
                    Box(Modifier.width(1.dp).fillMaxHeight().background(Hairline))
                    notebookContent(Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    notebookPicker(Modifier.fillMaxWidth())
                    notebookContent(Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun NewNotebookComposer(
    title: String,
    onTitleChange: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hint = stringResource(R.string.lib_notes_new_hint)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(
        modifier.clip(ControlShape).background(PaperLift)
            .border(1.dp, HairlineStrong, ControlShape).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicTextField(
            value = title,
            onValueChange = { onTitleChange(it.take(60)) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(8.dp).focusRequester(focus)
                .semantics { contentDescription = hint },
            singleLine = true,
            textStyle = TextStyle(color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Medium),
            cursorBrush = SolidColor(Ink),
            decorationBox = { inner ->
                if (title.isEmpty()) LibraryText(hint, color = InkSecondary, maxLines = 1)
                inner()
            },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            T(stringResource(R.string.lib_notes_create), "noteCreate:$title",
                disabled = title.isBlank(), horizontalPadding = 8.dp, fontSize = 13)
            SketchActionButton(stringResource(R.string.lib_notes_cancel), true, false, onCancel)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteTemplateChips(template: String) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        NoteTemplateChoices.forEach { (id, label) ->
            val selected = id == template
            Row(
                Modifier
                    .widthIn(min = 48.dp)
                    .heightIn(min = 48.dp)
                    .clip(PillShape)
                    .background(if (selected) PaperTint else Color.Transparent)
                    .border(0.75.dp, if (selected) HairlineStrong else Hairline, PillShape)
                    .action("noteTemplate:$id")
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LibraryText(tr(label), size = 13, bold = selected, color = if (selected) Ink else InkSecondary)
            }
        }
    }
}

@Composable
private fun NotebookSidebar(
    notebooks: List<StudyNotebookView>,
    activeId: String,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(notebooks, key = { it.id }) { nb ->
            val selected = nb.id == activeId
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(CardShape)
                    .background(if (selected) PaperTint else Color.Transparent)
                    .action("noteSelect:${nb.id}")
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                LibraryText(nb.title, size = 15, bold = selected, color = Ink, maxLines = 2)
                LibraryText(
                    "${templateLabel(nb.template)} · ${stringResource(R.string.lib_notes_count, nb.count)}",
                    size = 12,
                    color = InkSecondary,
                )
            }
        }
    }
}

@Composable
private fun NotebookStrip(
    notebooks: List<StudyNotebookView>,
    activeId: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        notebooks.forEach { nb ->
            val selected = nb.id == activeId
            Column(
                Modifier
                    .clip(ControlShape)
                    .background(if (selected) PaperTint else PaperLift)
                    .border(0.75.dp, if (selected) Ink else HairlineStrong, ControlShape)
                    .action("noteSelect:${nb.id}")
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                LibraryText(nb.title, size = 14, bold = selected, color = Ink, maxLines = 1)
            }
        }
    }
}

@Composable
private fun NotebookCanvasPane(
    activeId: String,
    notebookTitle: String,
    entries: List<StudyEntryView>,
    focusEntry: String,
    template: String,
    sketchMode: Boolean,
    savingDraft: Boolean,
    dispatch: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var draft by rememberSaveable { mutableStateOf("") }
    var submittedDraft by rememberSaveable { mutableStateOf<String?>(null) }
    var previousEntryId by rememberSaveable { mutableStateOf<String?>(null) }
    val showsNotebookTitle = notebookTitle.isNotBlank() && activeId.isNotEmpty()
    var paperOptionsOpen by rememberSaveable { mutableStateOf(false) }
    var renamingNotebook by remember(activeId, notebookTitle) { mutableStateOf(false) }
    var editedTitle by remember(activeId, notebookTitle) { mutableStateOf(notebookTitle) }
    var confirmDeleteNotebook by remember(activeId) { mutableStateOf(false) }
    val sketchStrokes = remember { mutableStateListOf<DemoStroke>() }
    val activePoints = remember { mutableStateListOf<Offset>() }
    var padSize by remember { mutableStateOf(IntSize.Zero) }
    val entryScroll = rememberLazyListState()
    LaunchedEffect(focusEntry, entries) {
        val index = entries.indexOfFirst { it.id == focusEntry }
        if (focusEntry.isNotEmpty() && index >= 0) {
            entryScroll.scrollToItem(index + if (showsNotebookTitle) 1 else 0)
            dispatch("noteClearFocus")
        }
    }
    LaunchedEffect(entries) {
        val submitted = submittedDraft ?: return@LaunchedEffect
        val latest = entries.firstOrNull() ?: return@LaunchedEffect
        if (latest.id != previousEntryId && latest.body == submitted.trim()) {
            if (draft == submitted) draft = ""
            submittedDraft = null
            previousEntryId = null
            entryScroll.scrollToItem(0)
        }
    }
    LaunchedEffect(activeId) {
        sketchStrokes.clear()
        activePoints.clear()
    }
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().background(Paper).bottomLine(1.dp).padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LibraryText(stringResource(R.string.lib_notes_count, entries.size), size = 14, color = InkSecondary)
            SketchActionButton(
                label = stringResource(R.string.lib_notes_paper, templateLabel(template)),
                enabled = true,
                emphasized = paperOptionsOpen,
                onClick = { paperOptionsOpen = !paperOptionsOpen },
            )
        }
        if (paperOptionsOpen) {
            Box(Modifier.fillMaxWidth().background(Paper).padding(horizontal = 16.dp, vertical = 8.dp)) {
                NoteTemplateChips(template = template)
            }
        }
        PaperTemplateSurface(template = template, modifier = Modifier.weight(1f).fillMaxWidth()) {
            Box(Modifier.fillMaxSize()) {
                LazyColumn(
                    Modifier.align(Alignment.TopCenter).fillMaxHeight().widthIn(max = 720.dp)
                        .fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                    state = entryScroll,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (showsNotebookTitle) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (renamingNotebook) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        BasicTextField(
                                            value = editedTitle,
                                            onValueChange = { editedTitle = it.take(60) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .clip(ControlShape)
                                                .background(PaperLift)
                                                .border(1.dp, Ink, ControlShape)
                                                .padding(horizontal = 12.dp, vertical = 12.dp),
                                            singleLine = true,
                                            textStyle = TextStyle(color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold),
                                            cursorBrush = SolidColor(Ink),
                                        )
                                        SketchActionButton(
                                            label = stringResource(R.string.lib_notes_save_changes),
                                            enabled = editedTitle.isNotBlank(),
                                            emphasized = true,
                                            onClick = {
                                                dispatch("noteRename:$activeId:${editedTitle.trim()}")
                                                renamingNotebook = false
                                            },
                                        )
                                        SketchActionButton(
                                            label = stringResource(R.string.lib_notes_cancel),
                                            enabled = true,
                                            emphasized = false,
                                            onClick = {
                                                editedTitle = notebookTitle
                                                renamingNotebook = false
                                            },
                                        )
                                    }
                                } else {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        LibraryText(notebookTitle, Modifier.weight(1f), size = 25, bold = true, serif = true, color = Ink)
                                        Row(
                                            Modifier
                                                .widthIn(min = 48.dp)
                                                .heightIn(min = 48.dp)
                                                .clip(PillShape)
                                                .clickable(role = Role.Button) {
                                                    editedTitle = notebookTitle
                                                    renamingNotebook = true
                                                    confirmDeleteNotebook = false
                                                }
                                                .padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            io.github.zaryob.fumiha.prototype.ui.Icon("edit", Modifier.size(18.dp), InkSecondary)
                                        }
                                        Row(
                                            Modifier
                                                .widthIn(min = 48.dp)
                                                .heightIn(min = 48.dp)
                                                .clip(PillShape)
                                                .clickable(role = Role.Button) { confirmDeleteNotebook = !confirmDeleteNotebook }
                                                .padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            io.github.zaryob.fumiha.prototype.ui.Icon("trash", Modifier.size(18.dp), InkSecondary)
                                        }
                                    }
                                }
                                if (confirmDeleteNotebook) {
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(ControlShape)
                                            .background(PaperLift)
                                            .border(1.dp, Ink, ControlShape)
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        LibraryText(stringResource(R.string.lib_notes_delete_confirm, notebookTitle), Modifier.weight(1f), color = Ink)
                                        SketchActionButton(
                                            label = stringResource(R.string.lib_notes_delete),
                                            enabled = true,
                                            emphasized = true,
                                            onClick = {
                                                confirmDeleteNotebook = false
                                                dispatch("noteDelete:$activeId")
                                            },
                                        )
                                        SketchActionButton(
                                            label = stringResource(R.string.lib_notes_cancel),
                                            enabled = true,
                                            emphasized = false,
                                            onClick = { confirmDeleteNotebook = false },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (entries.isEmpty()) {
                        item {
                            LibraryText(
                                stringResource(R.string.lib_notes_empty),
                                Modifier.padding(top = 12.dp),
                                size = 15,
                                color = InkSecondary,
                            )
                        }
                    } else {
                        itemsIndexed(entries, key = { _, e -> e.id }) { index, entry ->
                            StudyEntryCard(
                                entry = entry,
                                template = template,
                                canMoveUp = index > 0,
                                canMoveDown = index < entries.lastIndex,
                                dispatch = dispatch,
                            )
                        }
                    }
                }
                if (sketchMode) {
                    PaperTemplateSurface(
                        template = template,
                        surfaceColor = Paper,
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged { padSize = it }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        val w = padSize.width.coerceAtLeast(1).toFloat()
                                        val h = padSize.height.coerceAtLeast(1).toFloat()
                                        activePoints.clear()
                                        activePoints.add(
                                            Offset(
                                                (start.x / w * READER_INK_WIDTH).coerceIn(0f, READER_INK_WIDTH.toFloat()),
                                                (start.y / h * READER_INK_HEIGHT).coerceIn(0f, READER_INK_HEIGHT.toFloat()),
                                            ),
                                        )
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val w = padSize.width.coerceAtLeast(1).toFloat()
                                        val h = padSize.height.coerceAtLeast(1).toFloat()
                                        activePoints.add(
                                            Offset(
                                                (change.position.x / w * READER_INK_WIDTH).coerceIn(0f, READER_INK_WIDTH.toFloat()),
                                                (change.position.y / h * READER_INK_HEIGHT).coerceIn(0f, READER_INK_HEIGHT.toFloat()),
                                            ),
                                        )
                                    },
                                    onDragEnd = {
                                        if (activePoints.size > 1) {
                                            val pts = activePoints.joinToString(" ") { "${it.x.roundToInt()},${it.y.roundToInt()}" }
                                            sketchStrokes.add(DemoStroke(
                                                w = 3.5f, c = "#1E1D1B", pts = pts,
                                                paperAspect = padSize.width.toFloat() / padSize.height.coerceAtLeast(1),
                                            ))
                                        }
                                        activePoints.clear()
                                    },
                                    onDragCancel = { activePoints.clear() },
                                )
                            },
                    ) {
                        if (sketchStrokes.isEmpty() && activePoints.isEmpty()) {
                            LibraryText(
                                stringResource(R.string.lib_notes_sketch_hint),
                                Modifier.align(Alignment.Center),
                                size = 15,
                                color = InkSecondary,
                            )
                        }
                        PaperInkPreview(
                            strokes = sketchStrokes.map { PaperInkStroke(it.w, it.c, it.pts, it.paperAspect) },
                            modifier = Modifier.fillMaxSize(),
                        )
                        Canvas(Modifier.fillMaxSize()) {
                            if (activePoints.size > 1) {
                                val sx = size.width / READER_INK_WIDTH.toFloat()
                                val sy = size.height / READER_INK_HEIGHT.toFloat()
                                val path = Path().apply {
                                    moveTo(activePoints[0].x * sx, activePoints[0].y * sy)
                                    for (i in 1 until activePoints.size) {
                                        lineTo(activePoints[i].x * sx, activePoints[i].y * sy)
                                    }
                                }
                                drawPath(
                                    path = path,
                                    color = Ink,
                                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                                )
                            }
                        }
                    }
                }
            }
        }
        if (sketchMode) {
            Row(
                Modifier.fillMaxWidth().background(PaperLift).topLine(1.dp).padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SketchActionButton(
                    label = stringResource(R.string.lib_notes_sketch_undo),
                    enabled = sketchStrokes.isNotEmpty(),
                    emphasized = false,
                    onClick = { if (sketchStrokes.isNotEmpty()) sketchStrokes.removeAt(sketchStrokes.lastIndex) },
                )
                SketchActionButton(
                    label = stringResource(R.string.lib_notes_sketch_clear),
                    enabled = sketchStrokes.isNotEmpty(),
                    emphasized = false,
                    onClick = { sketchStrokes.clear() },
                )
                Spacer(Modifier.weight(1f))
                SketchActionButton(
                    label = stringResource(R.string.lib_notes_sketch_save),
                    enabled = sketchStrokes.isNotEmpty(),
                    emphasized = true,
                    onClick = {
                        val encoded = encodeStudyInk(sketchStrokes.toList())
                        if (encoded.isNotEmpty()) {
                            dispatch("noteAddSketch:$encoded")
                            sketchStrokes.clear()
                        }
                    },
                )
            }
        } else {
            Column(
                Modifier.fillMaxWidth().background(PaperLift).topLine(1.dp).padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LibraryText(stringResource(R.string.lib_notes_new_entry), size = 15, bold = true, color = Ink)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    val hint = stringResource(R.string.lib_notes_input_hint)
                    BasicTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 64.dp, max = 112.dp)
                            .clip(ControlShape)
                            .background(Paper)
                            .border(1.dp, InkSecondary, ControlShape)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .semantics { contentDescription = hint },
                        textStyle = TextStyle(color = Ink, fontSize = 17.sp, lineHeight = 23.sp),
                        cursorBrush = SolidColor(Ink),
                        decorationBox = { inner ->
                            if (draft.isEmpty()) LibraryText(hint, size = 16, color = InkSecondary)
                            inner()
                        },
                    )
                    SketchActionButton(
                        label = stringResource(R.string.lib_notes_save),
                        enabled = draft.isNotBlank() && !savingDraft,
                        emphasized = true,
                        onClick = {
                            submittedDraft = draft
                            previousEntryId = entries.firstOrNull()?.id
                            dispatch("noteAddEntry:text:$draft")
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SketchActionButton(
    label: String,
    enabled: Boolean,
    emphasized: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .widthIn(min = 48.dp)
            .heightIn(min = 48.dp)
            .clip(PillShape)
            .background(if (emphasized && enabled) Ink else PaperLift)
            .border(0.75.dp, if (emphasized && enabled) Ink else HairlineStrong, PillShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LibraryText(
            label,
            size = 13,
            bold = emphasized && enabled,
            color = when {
                !enabled -> InkTertiary
                emphasized -> Paper
                else -> Ink
            },
        )
    }
}

@Composable
private fun StudyEntryCard(
    entry: StudyEntryView,
    template: String,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    dispatch: (String) -> Unit,
) {
    var editing by rememberSaveable(entry.id) { mutableStateOf(false) }
    var editedBody by rememberSaveable(entry.id, entry.body) { mutableStateOf(entry.body) }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val editFocus = remember { FocusRequester() }
    LaunchedEffect(editing) { if (editing) editFocus.requestFocus() }
    Row(
        Modifier.fillMaxWidth().clip(CardShape).background(Paper)
            .border(1.dp, HairlineStrong, CardShape).padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Column(Modifier.weight(1f).padding(vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (entry.quote.isNotBlank()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.width(2.5.dp).heightIn(min = 32.dp).background(Ink))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LibraryText("“${entry.quote}”", size = 16, serif = true, bold = true, color = Ink)
                        if (entry.bookTitle.isNotBlank() || entry.page > 0) {
                            val targetBook = entry.bookKey ?: entry.bookId?.toString() ?: "0"
                            val targetPage = entry.page.coerceAtLeast(1)
                            CitationPill(
                                label = "↳ ${stringResource(R.string.lib_notes_jump_source, entry.bookTitle.ifBlank { "Kaynak" }, targetPage)}",
                                action = "noteCiteJump:${entry.noteId}:$targetBook:$targetPage:${entry.id}",
                                emphasized = false,
                            )
                        }
                        if (!editing && entry.body.isNotBlank()) {
                            LibraryText(entry.body, Modifier.fillMaxWidth()
                                .clickable(role = Role.Button) { editing = true }, size = 17, color = Ink)
                        }
                    }
                }
            } else if (!editing) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (entry.body.isNotBlank()) {
                        LibraryText(entry.body, Modifier.fillMaxWidth()
                            .clickable(role = Role.Button) { editing = true }, size = 17, color = Ink)
                    }
                }
            }
            if (editing) {
                val editHint = stringResource(R.string.lib_notes_edit_hint)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BasicTextField(
                        value = editedBody,
                        onValueChange = { editedBody = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clip(ControlShape)
                            .background(PaperLift)
                            .border(1.dp, Ink, ControlShape)
                            .padding(12.dp)
                            .focusRequester(editFocus)
                            .semantics { contentDescription = editHint },
                        textStyle = TextStyle(color = Ink, fontSize = 17.sp),
                        cursorBrush = SolidColor(Ink),
                        decorationBox = { inner ->
                            if (editedBody.isEmpty()) LibraryText(editHint, color = InkTertiary)
                            inner()
                        },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SketchActionButton(
                            label = stringResource(R.string.lib_notes_save_changes),
                            enabled = editedBody.isNotBlank(),
                            emphasized = true,
                            onClick = {
                                dispatch("noteEntryEdit:${entry.id}:${editedBody.trim()}")
                                editing = false
                            },
                        )
                        SketchActionButton(
                            label = stringResource(R.string.lib_notes_cancel),
                            enabled = true,
                            emphasized = false,
                            onClick = {
                                editedBody = entry.body
                                editing = false
                            },
                        )
                    }
                }
            }
            if (entry.inkStrokes.isNotEmpty()) {
                PaperTemplateSurface(
                    template = template,
                    surfaceColor = Paper,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(ControlShape)
                        .border(0.75.dp, HairlineStrong, ControlShape),
                ) {
                    PaperInkPreview(
                        strokes = entry.inkStrokes.map { PaperInkStroke(it.w, it.c, it.pts, it.paperAspect) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else if (entry.hasInk) {
                LibraryText(stringResource(R.string.lib_notes_sketch_attached), size = 13, color = InkSecondary)
            }
            if (confirmDelete) {
                LibraryText(stringResource(R.string.lib_notes_delete_entry_confirm), size = 14, color = Ink)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SketchActionButton(stringResource(R.string.lib_notes_delete), true, true, {
                        confirmDelete = false
                        dispatch("noteEntryDelete:${entry.id}")
                    })
                    SketchActionButton(stringResource(R.string.lib_notes_cancel), true, false, { confirmDelete = false })
                }
            }
        }
        if (!editing && !confirmDelete) {
            Box {
                val label = stringResource(R.string.lib_notes_entry_actions)
                Box(
                    Modifier.size(48.dp).clip(PillShape).semantics { contentDescription = label }
                        .clickable(role = Role.Button) { menuOpen = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon("more", Modifier.size(22.dp), Ink)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, containerColor = PaperLift) {
                    DropdownMenuItem(
                        text = { LibraryText(stringResource(R.string.lib_notes_edit), color = Ink) },
                        onClick = {
                            menuOpen = false
                            editing = true
                        },
                    )
                    if (canMoveUp) DropdownMenuItem(
                        text = { LibraryText(stringResource(R.string.lib_notes_move_up), color = Ink) },
                        onClick = {
                            menuOpen = false
                            dispatch("noteEntryMove:${entry.id}:-1")
                        },
                    )
                    if (canMoveDown) DropdownMenuItem(
                        text = { LibraryText(stringResource(R.string.lib_notes_move_down), color = Ink) },
                        onClick = {
                            menuOpen = false
                            dispatch("noteEntryMove:${entry.id}:1")
                        },
                    )
                    DropdownMenuItem(
                        text = { LibraryText(stringResource(R.string.lib_notes_delete), color = Ink) },
                        onClick = {
                            menuOpen = false
                            confirmDelete = true
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun templateLabel(id: String): String = when (id) {
    "dot" -> stringResource(R.string.lib_notes_template_dot)
    "ruled" -> stringResource(R.string.lib_notes_template_ruled)
    "grid" -> stringResource(R.string.lib_notes_template_grid)
    "blank" -> stringResource(R.string.lib_notes_template_blank)
    else -> stringResource(R.string.lib_notes_template_dot)
}
