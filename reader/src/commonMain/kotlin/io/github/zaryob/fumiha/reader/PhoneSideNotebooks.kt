package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.EInkHead
import io.github.zaryob.fumiha.core.ui.HeadButton
import io.github.zaryob.fumiha.core.ui.LocalEInk
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.NOTEBOOK_COVER_RATIO
import io.github.zaryob.fumiha.core.ui.notebookCoverPlace
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.TitleFont
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.risenEdge
import io.github.zaryob.fumiha.core.ui.topRule
import io.github.zaryob.fumiha.core.ui.eInkPress
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.StudyNotebookView
import io.github.zaryob.fumiha.state.UiState
import org.jetbrains.compose.resources.stringResource

/** A notebook's cover on a phone on its side, and the room between two of them. */
private val SIDE_COVER = 128.dp
private val SIDE_COVER_GAP = 34.dp

/**
 * The notebooks on a phone on its side: their number of covers a row takes, under a head that also
 * holds their order and the way to a new one, and the deleted ones along the foot.
 */
@Composable
internal fun PhoneSideNotebooks(
    host: NotebookHost, state: UiState, notebooks: List<StudyNotebookView>, order: String, byBook: Boolean, binned: Int, dispatch: (String) -> Unit,
) = Column(Modifier.fillMaxSize()) {
    val newLabel = stringResource(Res.string.scrap_new_notebook)
    if (LocalEInk.current) EInkHead(
        stringResource(Res.string.scrap_notebooks),
        TextStyle(fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.3).sp, fontWeight = FontWeight.Black, fontFamily = TitleFont),
        listOfNotNull(
            HeadButton(order, order, "notebook-index-sort", plus = false, Modifier.phoneTap { dispatch("set:notes.view:sort") }).takeIf { notebooks.size > 1 },
            HeadButton(newLabel, newLabel, "notebook-index-new", plus = true, Modifier.phoneTap { dispatch("set:notes.view:new") }),
        ),
        height = 56.dp, start = 20.dp, end = 10.dp,
    ) else MirroredRow(Modifier.fillMaxWidth().height(56.dp).padding(start = 20.dp, end = 10.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(Res.string.scrap_notebooks), Modifier.weight(1f), color = Ink, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.3).sp,
            fontWeight = FontWeight.Black, fontFamily = TitleFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (notebooks.size > 1) Row(
            Modifier.height(48.dp).testTag("notebook-index-sort").semantics { contentDescription = order }
                .phoneTap { dispatch("set:notes.view:sort") }.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(order, color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont, maxLines = 1)
            Icon("down", Modifier.size(12.dp), Ink)
        }
        Row(
            Modifier.height(48.dp).testTag("notebook-index-new").phoneTap { dispatch("set:notes.view:new") }.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Icon("plus", Modifier.size(20.dp), Ink)
            Text(stringResource(Res.string.scrap_new_notebook), color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold,
                fontFamily = UiFont, maxLines = 1)
        }
    }
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val columns = ((maxWidth - 40.dp + SIDE_COVER_GAP) / (SIDE_COVER + SIDE_COVER_GAP)).toInt().coerceAtLeast(2)
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, top = 6.dp, end = 20.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            notebooks.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SIDE_COVER_GAP)) {
                    row.forEach { PhoneSideNotebook(host, state, it, byBook, dispatch) }
                }
            }
            DayHighlightCard(host, state, side = 0.dp, dispatch)
        }
    }
    if (binned > 0) MirroredRow(
        Modifier.fillMaxWidth().height(52.dp).topRule(1.dp, Hairline).testTag("notebook-index-bin").phoneTap { dispatch("set:notes.view:bin") }.padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon("trash", Modifier.size(22.dp), Ink)
        Text(stringResource(Res.string.scrap_bin), Modifier.weight(1f), color = Ink, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold,
            fontFamily = UiFont, maxLines = 1)
        Text("$binned ›", color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal, fontFamily = UiFont, maxLines = 1)
    }
}

@Composable
private fun PhoneSideNotebook(host: NotebookHost, state: UiState, notebook: StudyNotebookView, byBook: Boolean, dispatch: (String) -> Unit) {
    val preview = host.notebookPreviews[notebook.id]
    val actionsLabel = stringResource(Res.string.scrap_notebook_actions)
    val chosen = notebook.id == state.s("notes.menu")
    val openMenu = { dispatch("set:notes.menu:${notebook.id}") }
    Column(
        Modifier.width(SIDE_COVER).testTag("notebook-index-item").semantics { if (chosen) selected = true }.combinedClickable(
            interactionSource = null, indication = eInkPress(), role = Role.Button, onLongClickLabel = actionsLabel, onLongClick = openMenu,
        ) { dispatch("noteOpen:${notebook.id}") },
    ) {
        NotebookFace(host, state, notebook, preview, Modifier.size(SIDE_COVER, SIDE_COVER * NOTEBOOK_COVER_RATIO).notebookCoverPlace(notebook.id), soft = true)
        Text(notebook.title, Modifier.padding(top = 8.dp), color = Ink, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold,
            fontFamily = UiFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(notebookFacts(notebook, preview?.pageCount, byBook).joinToString(" · "), Modifier.weight(1f), color = Ink, fontSize = 13.sp, lineHeight = 16.sp,
                fontWeight = FontWeight.Normal, fontFamily = UiFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(
                // The dots take little of the line, and a finger more of it than they do.
                Modifier.width(28.dp).requiredSize(44.dp, 34.dp).testTag("notebook-index-more").semantics { contentDescription = actionsLabel }.phoneTap(onClick = openMenu),
                contentAlignment = Alignment.Center,
            ) { Text("···", color = Ink, fontSize = 20.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
        }
    }
}

/** A question on a phone on its side: what is asked on one half of a low strip, the answers on the other. */
@Composable
internal fun PhoneSideQuestion(
    title: String, body: String, modifier: Modifier = Modifier,
    /** False inside a sheet, which has an edge already. */
    edge: Boolean = true,
    answers: @Composable RowScope.() -> Unit,
) = MirroredRow(
    modifier.fillMaxWidth().then(if (edge) Modifier.risenEdge() else Modifier).background(Paper).consumeBackgroundTaps().padding(horizontal = 20.dp, vertical = 18.dp),
    horizontalArrangement = Arrangement.spacedBy(24.dp),
) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, color = Ink, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.ExtraBold, fontFamily = TitleFont)
        if (body.isNotEmpty()) Text(body, color = Ink, fontSize = 15.sp, lineHeight = 22.sp, fontFamily = UiFont)
    }
    MirroredRow(Modifier.width(360.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), content = answers)
}
