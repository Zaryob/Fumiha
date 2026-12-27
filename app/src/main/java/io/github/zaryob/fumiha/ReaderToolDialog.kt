package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.core.ui.raisedBox
import io.github.zaryob.fumiha.core.ui.risenEdge
import androidx.compose.foundation.layout.navigationBarsPadding
import io.github.zaryob.fumiha.reader.R as ReaderR
import io.github.zaryob.fumiha.reader.SharedSpokenNameCard
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.reader.SharedReaderToolCard
import io.github.zaryob.fumiha.reader.SharedRelinkDialog
import io.github.zaryob.fumiha.core.ui.Paper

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
        io.github.zaryob.fumiha.reader.SharedSpokenNameHost(state, dispatch) {
            // A sheet lies over the page as the other sheets do: the page behind it is not darkened.
            val window = (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
            androidx.compose.runtime.SideEffect { window?.setDimAmount(0f) }
        }
    } else if (tool == "relink") {
        // On a phone the books to choose from are a page of the whole screen.
        Dialog(onDismissRequest = { dispatch("dismissTool") },
            properties = DialogProperties(usePlatformDefaultWidth = !io.github.zaryob.fumiha.reader.selectionMenuIsSheet())) {
            io.github.zaryob.fumiha.core.ui.UndimmedOnEInk()
            SharedRelinkDialog(state = state, text = text, dispatch = dispatch)
        }
    } else if (tool == "licenses" && io.github.zaryob.fumiha.reader.selectionMenuIsSheet()) {
        // On a phone a licence is a page of its own, in the app's window as the voices are.
        androidx.activity.compose.BackHandler { dispatch("dismissTool") }
        io.github.zaryob.fumiha.reader.PhoneLicencePage(state, dispatch)
    } else if (tool == "licenses") {
        Dialog(onDismissRequest = { dispatch("dismissTool") }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            io.github.zaryob.fumiha.core.ui.UndimmedOnEInk()
            Box(Modifier.padding(20.dp)) {
                SharedReaderToolCard(
                    state = state,
                    tool = tool,
                    text = text,
                    title = stringResource(title),
                    note = "",
                    onNoteChange = {},
                    dispatch = dispatch,
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().raisedBox(1.5.dp).padding(20.dp),
                )
            }
        }
    } else {
        val keyboard = LocalSoftwareKeyboardController.current
        val focus = LocalFocusManager.current
        // Where the card sits within the touch layer, so a touch on it is left to the card.
        val layout = remember { arrayOfNulls<LayoutCoordinates>(2) }
        val sheet = io.github.zaryob.fumiha.reader.selectionMenuIsSheet()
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
                // On a phone the card is a sheet across the foot of the screen, as the menu for chosen words is.
                .then(if (sheet) Modifier else Modifier.padding(horizontal = 24.dp, vertical = 20.dp)),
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
                modifier = if (sheet) Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { layout[1] = it }
                    .risenEdge()
                    .background(Paper)
                    .clickable(interactionSource = interactionSource, indication = null) {}
                    .navigationBarsPadding()
                    .padding(start = 20.dp, top = 6.dp, end = 20.dp, bottom = 16.dp)
                else Modifier
                    .widthIn(max = 580.dp)
                    .fillMaxWidth()
                    .onGloballyPositioned { layout[1] = it }
                    .raisedBox(1.5.dp)
                    .clickable(interactionSource = interactionSource, indication = null) {}
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            )
        }
    }
}

private fun inkMarkLabel(kind: String): Int = when (kind) {
    "underline" -> io.github.zaryob.fumiha.reader.R.string.reader_underline_pen
    "strike" -> io.github.zaryob.fumiha.reader.R.string.reader_strike_pen
    else -> io.github.zaryob.fumiha.reader.R.string.reader_marker_pen
}
