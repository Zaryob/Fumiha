package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.prototype.reader.R as ReaderR
import io.github.zaryob.fumiha.prototype.reader.SharedSpokenNameCard
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.reader.SharedReaderToolCard
import io.github.zaryob.fumiha.prototype.reader.SharedRelinkDialog
import io.github.zaryob.fumiha.prototype.ui.Ink
import io.github.zaryob.fumiha.prototype.ui.InkSecondary
import io.github.zaryob.fumiha.prototype.ui.Paper
import io.github.zaryob.fumiha.prototype.ui.T

@Composable
internal fun ReaderToolDialog(
    state: UiState, selection: SelectionGeometry?, dragHandle: @Composable (() -> Unit)? = null, dispatch: (String) -> Unit,
) {
    val mode = state.s("r.tool.mode")
    // Writing a note for a selection or a saved mark opens the card the menu's note action leads to.
    val tool = when (mode) {
        "selectionNote" -> "selection"
        "annotationNote" -> "annotation"
        else -> mode
    }
    val text = state.s("r.tool.text")
    val title = when (tool) {
        "selection" -> R.string.tools_mark_selection
        "annotation" -> R.string.tools_saved_annotation
        "inkMarks" -> R.string.tools_ink_marks
        "inkMark" -> inkMarkLabel(state.s("r.tool.inkKind"))
        "dictionary" -> R.string.tools_dictionary
        "translate" -> R.string.tools_translate
        "footnote" -> R.string.tools_footnote
        "voices" -> R.string.tools_offline_voices
        "name" -> ReaderR.string.tools_name_fix
        "licenses" -> if (state.s("r.tool.licenseKind") == "fumiha") R.string.tools_license_title else R.string.tools_licenses_title
        "relink" -> ReaderR.string.tools_relink_title
        else -> return
    }
    var note by remember(tool, text, state.s("r.tool.id")) {
        mutableStateOf(if (tool == "annotation") state.s("r.tool.note") else "")
    }
    if (mode == "selection" || mode == "annotation") {
        SelectionLayer(state, selection, existing = mode == "annotation", dragHandle = dragHandle, dispatch = dispatch)
    } else if (tool == "voices") {
        // In the app's own window: over a dialog's the system draws its bar, which takes the touches meant for Back.
        androidx.activity.compose.BackHandler { dispatch("dismissTool") }
        VoicesPage(state, dispatch)
    } else if (tool == "name") {
        Dialog(onDismissRequest = { dispatch("dismissTool") }) { SharedSpokenNameCard(state, dispatch) }
    } else if (tool == "relink") {
        Dialog(onDismissRequest = { dispatch("dismissTool") }) {
            SharedRelinkDialog(state = state, text = text, dispatch = dispatch)
        }
    } else if (tool == "licenses") {
        Dialog(onDismissRequest = { dispatch("dismissTool") }) {
            AndroidDocumentDialogContent(
                state = state,
                tool = tool,
                text = text,
                title = title,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Paper)
                    .border(1.5.dp, Ink)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
            )
        }
    } else {
        val keyboard = LocalSoftwareKeyboardController.current
        val focus = LocalFocusManager.current
        // Where the card sits within the touch layer, so a touch on it is left to the card.
        val layout = remember { arrayOfNulls<LayoutCoordinates>(2) }
        Box(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { layout[0] = it }
                // A touch on the page around the card, by hand or by pen, puts the card and the
                // keyboard away instead of reaching the page.
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val layer = layout[0]
                        val card = layout[1]
                        val onCard = layer != null && card != null && layer.isAttached && card.isAttached &&
                            layer.localBoundingBoxOf(card).contains(down.position)
                        if (onCard) return@awaitEachGesture
                        down.consume()
                        focus.clearFocus(force = true)
                        keyboard?.hide()
                        dispatch("dismissTool")
                    }
                }
                // The reader draws under the keyboard, so the card lifts itself above it to keep
                // the note being typed in sight.
                .imePadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val interactionSource = remember { MutableInteractionSource() }
            SharedReaderToolCard(
                state = state,
                tool = tool,
                text = text,
                title = stringResource(title),
                note = note,
                onNoteChange = { note = it },
                dispatch = dispatch,
                modifier = Modifier
                    .widthIn(max = 580.dp)
                    .fillMaxWidth()
                    .onGloballyPositioned { layout[1] = it }
                    .background(Paper)
                    .border(1.5.dp, Ink)
                    .clickable(interactionSource = interactionSource, indication = null) {}
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AndroidDocumentDialogContent(
    state: UiState,
    tool: String,
    text: String,
    title: Int,
    modifier: Modifier,
) {
    Column(
        modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(title),
                Modifier.weight(1f),
                color = Ink,
                fontFamily = FontFamily.Serif,
                fontSize = 18.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        if (tool == "relink") {
            val missingLabel = text.ifBlank { stringResource(ReaderR.string.scrap_source) }
            Text(stringResource(ReaderR.string.tools_relink_missing, missingLabel), color = Ink, fontSize = 14.sp, lineHeight = 20.sp)
            val matches = (state.value("r.tool.relinkMatches") as? List<*>).orEmpty()
                .filterIsInstance<Pair<*, *>>()
            if (matches.isNotEmpty()) {
                Text(stringResource(ReaderR.string.tools_relink_matches), color = InkSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                LazyColumn(Modifier.heightIn(max = 180.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(matches) { (bookId, bookTitle) ->
                        val id = bookId?.toString().orEmpty()
                        val label = bookTitle?.toString().orEmpty()
                        if (id.isNotEmpty() && label.isNotEmpty()) {
                            T(label, "relinkSelect:$id", Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        } else if (tool == "licenses") {
            val intro = if (state.s("r.tool.licenseKind") == "fumiha") R.string.tools_license_fumiha else R.string.tools_license_third_party
            Text(stringResource(intro), color = Ink, fontSize = 14.sp, lineHeight = 20.sp)
            if (text.isNotBlank()) {
                Text(
                    text,
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 560.dp)
                        .background(Paper)
                        .border(1.dp, Ink)
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    color = InkSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (tool == "relink") T(stringResource(ReaderR.string.tools_relink_choose_file), "relinkPickFile", selected = true)
            Spacer(Modifier.weight(1f))
            T(stringResource(ReaderR.string.tools_close), "dismissTool")
        }
    }
}

private fun inkMarkLabel(kind: String): Int = when (kind) {
    "underline" -> io.github.zaryob.fumiha.prototype.reader.R.string.reader_underline_pen
    "strike" -> io.github.zaryob.fumiha.prototype.reader.R.string.reader_strike_pen
    else -> io.github.zaryob.fumiha.prototype.reader.R.string.reader_marker_pen
}
