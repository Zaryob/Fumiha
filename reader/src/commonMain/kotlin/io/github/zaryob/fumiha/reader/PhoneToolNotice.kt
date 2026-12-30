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
import io.github.zaryob.fumiha.state.NEW_NOTE
import io.github.zaryob.fumiha.state.NOTE_KEPT
import io.github.zaryob.fumiha.state.NOTE_KEPT_ALONE
import io.github.zaryob.fumiha.state.ReaderResult
import io.github.zaryob.fumiha.state.UiState
import org.jetbrains.compose.resources.stringResource

/** The mark a kept note belongs to: a new one is the last that was made. */
internal fun keptNoteMark(kept: String, marks: List<ReaderResult>): String? =
    if (kept == NEW_NOTE) marks.maxByOrNull { it.createdAt }?.id else marks.firstOrNull { it.id == kept }?.id

/** Says over the foot of a phone's page that a note was kept, and whether its quote found no place, with the way back into it. It goes by itself. */
@Composable
internal fun PhoneNoteKept(state: UiState, modifier: Modifier) {
    val kept = state.s(NOTE_KEPT)
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    val mark = keptNoteMark(kept, state.list("r.annotations").filterIsInstance<ReaderResult>())
    val alone = state.b(NOTE_KEPT_ALONE)
    DisposableEffect(Unit) { onDispose { dispatch("set:$NOTE_KEPT:"); if (alone) dispatch("set:$NOTE_KEPT_ALONE:false") } }
    LaunchedEffect(kept) {
        kotlinx.coroutines.delay(NOTE_KEPT_MS)
        dispatch("set:$NOTE_KEPT:")
    }
    val open = if (mark == null) emptyArray() else arrayOf<Pair<String, () -> Unit>>(tr("Aç") to {
        dispatch("annotationInspect:$mark")
        dispatch("noteTool")
    })
    PhoneNotice(stringResource(if (alone) Res.string.reader_note_kept_alone else Res.string.reader_note_kept), modifier, *open)
}

private const val NOTE_KEPT_MS = 5_000L
