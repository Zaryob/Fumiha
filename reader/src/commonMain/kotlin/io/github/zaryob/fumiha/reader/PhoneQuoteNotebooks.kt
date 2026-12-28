package io.github.zaryob.fumiha.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.zaryob.fumiha.notebook.NotebookHost
import io.github.zaryob.fumiha.reader.resources.Res
import io.github.zaryob.fumiha.reader.resources.reader_quote_which_notebook
import io.github.zaryob.fumiha.state.CHOOSE_QUOTE_NOTEBOOK
import io.github.zaryob.fumiha.state.MOVE_QUOTE
import io.github.zaryob.fumiha.state.QUOTE_NOTEBOOK_NEW
import io.github.zaryob.fumiha.state.UiState
import org.jetbrains.compose.resources.stringResource

/** The placement in which a notebook's pane asks, over the book's page, where the quote just added belongs. */
internal const val QUOTE_NOTEBOOKS = "quote"

/**
 * The notebooks the quote just added can be taken to, the one it is in marked, and a new one last.
 * The reader's page stays under it, and the quote stays where it is until another notebook is chosen.
 */
@Composable
internal fun PhoneQuoteNotebooks(host: NotebookHost, state: UiState, modifier: Modifier, dispatch: (String) -> Unit) {
    var making by remember { mutableStateOf(false) }
    val frame = remember { NotebookFrameState() }
    val shut = { dispatch("$CHOOSE_QUOTE_NOTEBOOK:false") }
    if (making) NewNotebookCreatorPane(
        host, state, { onImported -> host.requestCustomTemplateImport(onImported) }, onCancel = { making = false },
        onCreated = { dispatch("$MOVE_QUOTE:$QUOTE_NOTEBOOK_NEW") }, modifier = modifier,
    ) else PhoneNotebookChooser(
        host, state, frame, state.s("r.scrapToast.noteId"), dispatch, onNew = { making = true },
        title = stringResource(Res.string.reader_quote_which_notebook), onPick = { dispatch("$MOVE_QUOTE:$it") }, close = shut,
    )
}
