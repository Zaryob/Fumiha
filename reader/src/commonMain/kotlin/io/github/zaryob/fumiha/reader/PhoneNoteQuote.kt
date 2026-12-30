package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.NotebookCoverArt
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.RoundSwitch
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.state.notebookCover
import io.github.zaryob.fumiha.core.ui.paleCloth
import io.github.zaryob.fumiha.core.ui.topRule
import io.github.zaryob.fumiha.reader.resources.Res
import io.github.zaryob.fumiha.reader.resources.reader_menu_notebook
import io.github.zaryob.fumiha.reader.resources.reader_note_quote_too
import io.github.zaryob.fumiha.reader.resources.reader_quote_which_notebook
import io.github.zaryob.fumiha.reader.resources.scrap_page_count
import io.github.zaryob.fumiha.state.QUOTE_INTO
import io.github.zaryob.fumiha.state.QUOTE_INTO_ASKED
import io.github.zaryob.fumiha.state.QUOTE_TOO
import io.github.zaryob.fumiha.state.TELL_QUOTE_NOTEBOOK
import io.github.zaryob.fumiha.state.UiState
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Lets the last part of a sheet reach into the [room] the sheet keeps under its parts. */
private fun Modifier.toSheetFoot(room: Dp): Modifier = layout { measurable, constraints ->
    val placed = measurable.measure(constraints)
    layout(placed.width, (placed.height - room.roundToPx()).coerceAtLeast(0)) { placed.place(0, 0) }
}

/**
 * At the foot of a note's page: the notebook this book's quotes go to, which a touch changes, and
 * whether the words the note is to are put there too when the note is kept.
 */
@Composable
internal fun PhoneNoteQuoteRow(state: UiState) {
    val dispatch = LocalDispatch.current
    LaunchedEffect(Unit) { dispatch(TELL_QUOTE_NOTEBOOK) }
    val on = state.b(QUOTE_TOO)
    val label = stringResource(Res.string.reader_note_quote_too)
    // The first notebook of all is made with its first quote: there is none to choose before it.
    val choice = state.studyNotebooks().isNotEmpty()
    Row(
        Modifier.toSheetEdges().toSheetFoot(16.dp).fillMaxWidth().height(52.dp).topRule(1.dp, Hairline).padding(start = 20.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.weight(1f).fillMaxHeight().testTag("note-quote-notebook").phoneTap(choice) { dispatch("set:$QUOTE_INTO_ASKED:true") }, contentAlignment = Alignment.CenterStart) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(state.s("$QUOTE_INTO.title").ifEmpty { stringResource(Res.string.reader_menu_notebook) }, Modifier.weight(1f, fill = false), color = Ink,
                    fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (choice) Icon("down", Modifier.size(12.dp), Ink)
            }
        }
        Row(
            Modifier.fillMaxHeight().testTag("note-quote-too")
                .semantics(mergeDescendants = true) {
                    contentDescription = label
                    toggleableState = ToggleableState(on)
                }
                .phoneTap(role = Role.Switch) { dispatch("set:$QUOTE_TOO:${!on}") },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(label, color = Ink, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal, fontFamily = UiFont, maxLines = 1)
            RoundSwitch(on, width = 50.dp, height = 30.dp, knob = 24.dp)
        }
    }
}

/**
 * Inside a tablet's note card: lets the reader keep the quoted words in a notebook when saving
 * this note, without opening a second note editor over it.
 */
@Composable
internal fun TabletNoteQuoteRow(state: UiState, modifier: Modifier = Modifier) {
    val dispatch = LocalDispatch.current
    LaunchedEffect(Unit) { dispatch(TELL_QUOTE_NOTEBOOK) }
    val notebooks = state.studyNotebooks()
    val activeId = state.s("$QUOTE_INTO.id").ifEmpty { notebooks.firstOrNull()?.id.orEmpty() }
    val on = state.b(QUOTE_TOO)
    val label = stringResource(Res.string.reader_note_quote_too)
    Row(
        modifier.fillMaxWidth().heightIn(min = 44.dp).topRule(1.dp, Hairline).padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (notebooks.isNotEmpty()) {
                io.github.zaryob.fumiha.core.ui.NotebookPicker(
                    notebooks.map { it.id to it.title }, activeId, { dispatch("$TELL_QUOTE_NOTEBOOK:$it") }, fontSize = 13,
                )
            }
        }
        Row(
            Modifier.heightIn(min = 44.dp).testTag("note-quote-too")
                .semantics(mergeDescendants = true) {
                    contentDescription = label
                    toggleableState = ToggleableState(on)
                }
                .phoneTap(role = Role.Switch) { dispatch("set:$QUOTE_TOO:${!on}") },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(label, color = Ink, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, fontFamily = UiFont, maxLines = 1)
            RoundSwitch(on, width = 46.dp, height = 28.dp, knob = 22.dp)
        }
    }
}

/** Over a note's page: which notebook this book's quotes go to. A new one can be made once the quote is in one. */
@Composable
internal fun PhoneQuoteIntoSheet(state: UiState) {
    val dispatch = LocalDispatch.current
    val accent = Accent
    val close = { dispatch("set:$QUOTE_INTO_ASKED:false") }
    val into = state.s("$QUOTE_INTO.id")
    val notebooks = state.studyNotebooks()
    PhoneNotebookSheet("note-quote-notebooks", close) {
        PhoneSheetHead(stringResource(Res.string.reader_quote_which_notebook), close)
        notebooks.forEachIndexed { index, notebook ->
            val current = notebook.id == into
            Row(
                Modifier.fillMaxWidth().heightIn(min = 74.dp)
                    .then(if (current) Modifier.background(paleCloth(accent)).drawBehind { drawRect(accent, Offset.Zero, Size(5.dp.toPx(), size.height)) } else Modifier)
                    .then(if (index == notebooks.lastIndex) Modifier else Modifier.bottomRule(1.dp, Hairline)).semantics { selected = current }
                    .phoneTap { dispatch("$TELL_QUOTE_NOTEBOOK:${notebook.id}"); close() }.padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val cover = notebookCover(notebook.cover, notebook.id)
                val face = Modifier.width(38.dp).height(51.dp)
                if (cover != null) NotebookCoverArt("", cover.pattern, cover.color, face, soft = true) else Box(face.background(Paper))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(notebook.title, color = Ink, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = if (current) FontWeight.Bold else FontWeight.SemiBold,
                        fontFamily = UiFont, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val under = notebook.bookTitle.ifBlank {
                        if (notebook.pages > 0) pluralStringResource(Res.plurals.scrap_page_count, notebook.pages, notebook.pages) else ""
                    }
                    if (under.isNotEmpty()) Text(under, color = Ink, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal, fontFamily = UiFont,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (current) Icon("done", Modifier.size(22.dp), Ink)
            }
        }
    }
}
