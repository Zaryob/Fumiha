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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    var newNotebookTitle by remember { mutableStateOf("") }
    var sketchMode by remember { mutableStateOf(false) }
    LaunchedEffect(notebooks.size) { newNotebookTitle = "" }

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
            if (maxWidth >= 560.dp) {
                Row(Modifier.fillMaxSize()) {
                    NotebookSidebar(
                        notebooks = notebooks,
                        activeId = activeId,
                        newNotebookTitle = newNotebookTitle,
                        onTitleChange = { newNotebookTitle = it },
                        modifier = Modifier.width(256.dp).fillMaxHeight().background(Paper),
                    )
                    Box(Modifier.width(1.dp).fillMaxHeight().background(Hairline))
                    NotebookCanvasPane(
                        activeId = activeId,
                        notebookTitle = activeNotebook?.title.orEmpty(),
                        entries = entries,
                        template = template,
                        sketchMode = sketchMode,
                        dispatch = dispatch,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    NewNotebookComposer(
                        title = newNotebookTitle,
                        onTitleChange = { newNotebookTitle = it },
                        modifier = Modifier.fillMaxWidth().background(Paper).padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    NotebookStrip(
                        notebooks = notebooks,
                        activeId = activeId,
                        modifier = Modifier.fillMaxWidth().background(Paper).bottomLine(1.dp),
                    )
                    NotebookCanvasPane(
                        activeId = activeId,
                        notebookTitle = activeNotebook?.title.orEmpty(),
                        entries = entries,
                        template = template,
                        sketchMode = sketchMode,
                        dispatch = dispatch,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun NewNotebookComposer(
    title: String,
    onTitleChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hintLabel = stringResource(R.string.lib_notes_new_hint)
    Row(
        modifier
            .clip(ControlShape)
            .background(PaperLift)
            .border(1.dp, HairlineStrong, ControlShape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = title,
            onValueChange = { onTitleChange(it.take(60)) },
            modifier = Modifier.weight(1f).semantics { contentDescription = hintLabel },
            singleLine = true,
            textStyle = TextStyle(color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium),
            cursorBrush = SolidColor(Ink),
            decorationBox = { inner ->
                if (title.isEmpty()) LibraryText(hintLabel, color = InkTertiary, maxLines = 1)
                inner()
            },
        )
        T(
            stringResource(R.string.lib_notes_create),
            action = "noteCreate:$title",
            disabled = title.isBlank(),
            horizontalPadding = 10.dp,
            fontSize = 13,
        )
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
    newNotebookTitle: String,
    onTitleChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item {
            NewNotebookComposer(
                title = newNotebookTitle,
                onTitleChange = onTitleChange,
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            )
        }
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
    template: String,
    sketchMode: Boolean,
    dispatch: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var draft by remember { mutableStateOf("") }
    val sketchStrokes = remember { mutableStateListOf<DemoStroke>() }
    LaunchedEffect(entries.size) { draft = "" }
    LaunchedEffect(activeId) { sketchStrokes.clear() }
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().background(Paper).bottomLine(1.dp).padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NoteTemplateChips(template = template)
            LibraryText(stringResource(R.string.lib_notes_count, entries.size), size = 12, color = InkTertiary)
        }
        PaperTemplateSurface(template = template, modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                if (notebookTitle.isNotBlank()) {
                    item {
                        LibraryText(notebookTitle, size = 25, bold = true, serif = true, color = Ink)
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
                    items(entries, key = { it.id }) { entry ->
                        StudyEntryCard(entry, template)
                    }
                }
            }
        }
        if (sketchMode) {
            StudySketchComposer(
                template = template,
                strokes = sketchStrokes,
                onSave = {
                    val encoded = encodeStudyInk(sketchStrokes.toList())
                    if (encoded.isNotEmpty()) {
                        dispatch("noteAddSketch:$encoded")
                        sketchStrokes.clear()
                    }
                },
            )
        }
        Row(
            Modifier.fillMaxWidth().background(PaperLift).topLine(1.dp).padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val hint = stringResource(R.string.lib_notes_input_hint)
            BasicTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(ControlShape)
                    .background(Paper)
                    .border(0.75.dp, HairlineStrong, ControlShape)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .semantics { contentDescription = hint },
                textStyle = TextStyle(color = Ink, fontSize = 15.sp),
                cursorBrush = SolidColor(Ink),
                decorationBox = { inner ->
                    if (draft.isEmpty()) LibraryText(hint, size = 14, color = InkTertiary)
                    inner()
                },
            )
            T(
                stringResource(R.string.lib_notes_save),
                action = "noteAddEntry:text:$draft",
                disabled = draft.isBlank(),
                selected = draft.isNotBlank(),
                horizontalPadding = 12.dp,
                fontSize = 14,
            )
        }
    }
}

@Composable
private fun StudySketchComposer(
    template: String,
    strokes: MutableList<DemoStroke>,
    onSave: () -> Unit,
) {
    val activePoints = remember { mutableStateListOf<Offset>() }
    var padSize by remember { mutableStateOf(IntSize.Zero) }
    Column(
        Modifier
            .fillMaxWidth()
            .background(Paper)
            .topLine(1.dp)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PaperTemplateSurface(
            template = template,
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .clip(ControlShape)
                .border(1.dp, HairlineStrong, ControlShape),
        ) {
            if (strokes.isEmpty() && activePoints.isEmpty()) {
                LibraryText(
                    stringResource(R.string.lib_notes_sketch_hint),
                    Modifier.align(Alignment.Center),
                    size = 13,
                    color = InkTertiary,
                )
            }
            PaperInkPreview(
                strokes = strokes.map { PaperInkStroke(it.w, it.c, it.pts) },
                modifier = Modifier.fillMaxSize(),
            )
            Canvas(
                Modifier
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
                                    strokes.add(DemoStroke(w = 3.5f, c = "#1E1D1B", pts = pts))
                                }
                                activePoints.clear()
                            },
                            onDragCancel = { activePoints.clear() },
                        )
                    },
            ) {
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SketchActionButton(
                label = stringResource(R.string.lib_notes_sketch_undo),
                enabled = strokes.isNotEmpty(),
                emphasized = false,
                onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) },
            )
            SketchActionButton(
                label = stringResource(R.string.lib_notes_sketch_clear),
                enabled = strokes.isNotEmpty(),
                emphasized = false,
                onClick = { strokes.clear() },
            )
            Spacer(Modifier.weight(1f))
            SketchActionButton(
                label = stringResource(R.string.lib_notes_sketch_save),
                enabled = strokes.isNotEmpty(),
                emphasized = true,
                onClick = onSave,
            )
        }
    }
}

@Composable
private fun SketchActionButton(
    label: String,
    enabled: Boolean,
    emphasized: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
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
private fun StudyEntryCard(entry: StudyEntryView, template: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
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
                            action = "noteCiteJump:${entry.noteId}:$targetBook:$targetPage",
                            emphasized = false,
                        )
                    }
                    if (entry.body.isNotBlank()) {
                        LibraryText(entry.body, size = 15, color = InkSecondary)
                    }
                }
            }
        } else {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (entry.body.isNotBlank()) LibraryText(entry.body, size = 15, color = Ink)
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
                    strokes = entry.inkStrokes.map { PaperInkStroke(it.w, it.c, it.pts) },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else if (entry.hasInk) {
            LibraryText(stringResource(R.string.lib_notes_sketch_attached), size = 13, color = InkSecondary)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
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
