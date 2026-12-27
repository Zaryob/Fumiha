package io.github.zaryob.fumiha.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.ReaderResult
import io.github.zaryob.fumiha.state.UiState
import org.jetbrains.compose.resources.stringResource

/** Where the note page leaves word of the note it has just kept: the mark's id, or [NEW_NOTE] for words marked with it. */
internal const val NOTE_KEPT = "r.noteKept"
internal const val NEW_NOTE = "new"

/** The mark a kept note belongs to: a new one is the last that was made. */
internal fun keptNoteMark(kept: String, marks: List<ReaderResult>): String? =
    if (kept == NEW_NOTE) marks.maxByOrNull { it.createdAt }?.id else marks.firstOrNull { it.id == kept }?.id

/** Says over the foot of a phone's page that a note was kept, with the way back into it. It goes by itself. */
@Composable
internal fun PhoneNoteKept(state: UiState, modifier: Modifier) {
    val kept = state.s(NOTE_KEPT)
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    val mark = keptNoteMark(kept, state.list("r.annotations").filterIsInstance<ReaderResult>())
    DisposableEffect(Unit) { onDispose { dispatch("set:$NOTE_KEPT:") } }
    LaunchedEffect(kept) {
        kotlinx.coroutines.delay(NOTE_KEPT_MS)
        dispatch("set:$NOTE_KEPT:")
    }
    val open = if (mark == null) emptyArray() else arrayOf<Pair<String, () -> Unit>>(tr("Aç") to {
        dispatch("annotationInspect:$mark")
        dispatch("noteTool")
    })
    PhoneNotice(stringResource(Res.string.reader_note_kept), modifier, *open)
}

private const val NOTE_KEPT_MS = 5_000L
