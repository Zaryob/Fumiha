package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.eInkFrame
import io.github.zaryob.fumiha.core.ui.plane
import io.github.zaryob.fumiha.core.ui.registerOverlayBounds
import io.github.zaryob.fumiha.core.ui.roundCornerRoom
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.data.NOTEBOOK_BIN_DAYS
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.removedNotebook
import org.jetbrains.compose.resources.stringResource

/** Takes a notebook deleted a moment ago back out of the deleted ones. */
const val NOTEBOOK_PUT_BACK = "notePutBack"

/**
 * Whether a notebook pane at [placement] offers to put the deleted notebook back. A window of its own
 * does not, and of two notebooks side by side only the one [onTop] does, so it is never said twice.
 */
internal fun offersNotebookBack(placement: String, onTop: Boolean): Boolean = when (placement) {
    "full", "split", "overlay" -> true
    "pair" -> onTop
    else -> false
}

/** Whether nothing else stands where the offer goes: no sheet or page over the list, no [menu] over a notebook. */
internal fun notebookOfferInSight(state: UiState, placement: String, menu: Boolean): Boolean =
    if (placement == "full" && state.b("notes.browse")) state.s("notes.view").isEmpty() && state.s("notes.menu").isEmpty() else !menu

/** Says which notebook has just been deleted and where it is kept, and offers to put it back. It goes away by itself. */
@Composable
internal fun RemovedNotebookNotice(state: UiState, placement: String, modifier: Modifier, dispatch: (String) -> Unit) {
    val removed = state.removedNotebook() ?: return
    val phone = phoneReader()
    val text = stringResource(Res.string.scrap_deleted_named, removed.title, NOTEBOOK_BIN_DAYS)
    val undo = { dispatch(NOTEBOOK_PUT_BACK) }
    val listed = placement == "full" && state.b("notes.browse")
    // Clear of what runs along the foot: the pages of a tablet's list, the bar under a notebook's page.
    val foot: Dp = when {
        phone && listed -> 8.dp
        phone -> 68.dp + roundCornerRoom()
        listed -> SHELF_FOOTER + 8.dp
        else -> NotebookStatusHeight + 8.dp + roundCornerRoom()
    }
    val place = modifier.padding(bottom = foot).registerOverlayBounds("removed-notebook").testTag("removed-notebook")
    if (phone) PhoneNotice(text, place, tr("Geri al") to undo)
    else MirroredRow(
        place.padding(horizontal = 16.dp).widthIn(max = 560.dp).plane(1.5.dp).eInkFrame(1.5.dp).consumeBackgroundTaps()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text, Modifier.weight(1f, fill = false), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2,
            overflow = TextOverflow.Ellipsis)
        WordAction(tr("Geri al"), Modifier.testTag("put-notebook-back"), strong = true) { undo() }
    }
}
