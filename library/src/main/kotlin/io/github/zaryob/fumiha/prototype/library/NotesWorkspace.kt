package io.github.zaryob.fumiha.prototype.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.prototype.data.StudyEntryView
import io.github.zaryob.fumiha.prototype.data.StudyNotebookView
import io.github.zaryob.fumiha.prototype.data.UiState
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
import io.github.zaryob.fumiha.prototype.ui.PaperLift
import io.github.zaryob.fumiha.prototype.ui.PaperTemplateSurface
import io.github.zaryob.fumiha.prototype.ui.PaperTint
import io.github.zaryob.fumiha.prototype.ui.PillShape
import io.github.zaryob.fumiha.prototype.ui.T
import io.github.zaryob.fumiha.prototype.ui.action

@Composable
internal fun NotesWorkspace(state: UiState, modifier: Modifier = Modifier) {
    val dispatch = LocalDispatch.current
    val notebooks = state.studyNotebooks()
    val activeId = state.s("notes.active").ifEmpty { notebooks.firstOrNull()?.id.orEmpty() }
    val activeNotebook = notebooks.firstOrNull { it.id == activeId }
    val entries = state.studyEntries().filter { it.noteId == activeId }
    val template = activeNotebook?.template ?: state.noteTemplate()
    var newNotebookTitle by remember { mutableStateOf("") }
    LaunchedEffect(notebooks.size) { newNotebookTitle = "" }

    Column(modifier.fillMaxSize().background(Paper).imePadding()) {
        LibraryHeader(
            title = stringResource(R.string.lib_notes_workspace),
            backAction = "back",
            meta = activeNotebook?.title.orEmpty(),
        ) {
            NoteTemplateChips(template = template)
            Spacer(Modifier.weight(1f))
            val hintLabel = stringResource(R.string.lib_notes_new_hint)
            Row(
                Modifier
                    .clip(ControlShape)
                    .background(PaperLift)
                    .border(1.dp, HairlineStrong, ControlShape)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = newNotebookTitle,
                    onValueChange = { newNotebookTitle = it.take(60) },
                    modifier = Modifier.width(120.dp).semantics { contentDescription = hintLabel },
                    singleLine = true,
                    textStyle = TextStyle(color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium),
                    cursorBrush = SolidColor(Ink),
                    decorationBox = { inner ->
                        if (newNotebookTitle.isEmpty()) LibraryText(hintLabel, color = InkTertiary)
                        inner()
                    },
                )
                T(
                    stringResource(R.string.lib_notes_create),
                    action = "noteCreate:$newNotebookTitle",
                    disabled = newNotebookTitle.isBlank(),
                )
            }
        }

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            if (maxWidth >= 560.dp) {
                Row(Modifier.fillMaxSize()) {
                    NotebookSidebar(
                        notebooks = notebooks,
                        activeId = activeId,
                        modifier = Modifier.width(220.dp).fillMaxHeight().background(PaperTint),
                    )
                    Box(Modifier.width(1.dp).fillMaxHeight().background(HairlineStrong))
                    NotebookCanvasPane(
                        entries = entries,
                        template = template,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    NotebookStrip(
                        notebooks = notebooks,
                        activeId = activeId,
                        modifier = Modifier.fillMaxWidth().background(PaperTint).bottomLine(1.dp),
                    )
                    NotebookCanvasPane(
                        entries = entries,
                        template = template,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            }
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
                    .clip(PillShape)
                    .background(if (selected) Ink else Paper)
                    .border(1.dp, if (selected) Ink else HairlineStrong, PillShape)
                    .action("noteTemplate:$id")
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                LibraryText(label, size = 14, bold = selected, color = if (selected) Paper else InkSecondary)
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
        modifier = modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(notebooks, key = { it.id }) { nb ->
            val selected = nb.id == activeId
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(CardShape)
                    .background(if (selected) PaperLift else Paper)
                    .border(if (selected) 1.5.dp else 1.dp, if (selected) Ink else Hairline, CardShape)
                    .action("noteSelect:${nb.id}")
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                LibraryText(nb.title, size = 15, bold = true, color = Ink, maxLines = 2)
                LibraryText(
                    "${templateLabel(nb.template)} · ${stringResource(R.string.lib_notes_count, nb.count)}",
                    size = 14,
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
                    .background(if (selected) Ink else PaperLift)
                    .border(1.dp, if (selected) Ink else HairlineStrong, ControlShape)
                    .action("noteSelect:${nb.id}")
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                LibraryText(nb.title, size = 14, bold = true, color = if (selected) Paper else Ink, maxLines = 1)
            }
        }
    }
}

@Composable
private fun NotebookCanvasPane(
    entries: List<StudyEntryView>,
    template: String,
    modifier: Modifier = Modifier,
) {
    var draft by remember { mutableStateOf("") }
    LaunchedEffect(entries.size) { draft = "" }
    Column(modifier) {
        PaperTemplateSurface(template = template, modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (entries.isEmpty()) {
                LibraryEmpty(stringResource(R.string.lib_notes_empty))
            } else {
                LazyColumn(
                    Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(entries, key = { it.id }) { entry ->
                        StudyEntryCard(entry)
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().background(PaperLift).topLine(1.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val hint = stringResource(R.string.lib_notes_input_hint)
            BasicTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(ControlShape)
                    .background(Paper)
                    .border(1.dp, HairlineStrong, ControlShape)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .semantics { contentDescription = hint },
                textStyle = TextStyle(color = Ink, fontSize = 15.sp),
                cursorBrush = SolidColor(Ink),
                decorationBox = { inner ->
                    if (draft.isEmpty()) LibraryText(hint, size = 15, color = InkTertiary)
                    inner()
                },
            )
            T(
                stringResource(R.string.lib_notes_save),
                action = "noteAddEntry:text:$draft",
                disabled = draft.isBlank(),
            )
        }
    }
}

@Composable
private fun StudyEntryCard(entry: StudyEntryView) {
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
                    .clip(CardShape)
                    .background(PaperLift)
                    .border(1.dp, HairlineStrong, CardShape)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (entry.body.isNotBlank()) LibraryText(entry.body, size = 15, color = Ink)
                if (entry.hasInk) LibraryText(stringResource(R.string.lib_notes_sketch_attached), size = 14, color = InkSecondary)
            }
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
