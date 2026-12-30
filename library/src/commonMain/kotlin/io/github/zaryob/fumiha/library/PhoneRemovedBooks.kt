package io.github.zaryob.fumiha.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.castsShadow
import io.github.zaryob.fumiha.core.ui.comesUpFromFoot
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.softRaise
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.library.resources.*
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.removedBooks
import io.github.zaryob.fumiha.state.shelfUndo
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What takes a book out of the library: at once on a phone, with a way back; after a question on a tablet and on e-ink. */
@Composable
internal fun removeAction(state: UiState): String = removeAction(live = state.catalog != null, phone = phoneLibrary(), eInk = !castsShadow)

internal fun removeAction(live: Boolean, phone: Boolean, eInk: Boolean): String =
    if (live && phone && !eInk) "catalog:remove" else "sheet:del"

/** Says which books have just left the library and offers to put them back. It goes away by itself. */
@Composable
internal fun PhoneRemovedNotice(state: UiState, modifier: Modifier = Modifier) {
    // Books taken off a shelf stay in the library and on their other shelves; only the shelf is asked back.
    val shelf = state.shelfUndo()
    if (shelf != null) {
        val text = if (shelf.books.size == 1) tr("\"${shelf.name}\" rafından çıkarıldı")
        else tr("\"${shelf.name}\" rafından ${shelf.books.size} kitap çıkarıldı")
        val line = Accent
        val dispatch = LocalDispatch.current
        MirroredRow(
            modifier.comesUpFromFoot().fillMaxWidth().padding(horizontal = 10.dp).heightIn(min = 56.dp).softRaise().background(Paper)
                .drawBehind { drawRect(line, size = Size(6.dp.toPx(), size.height)) }
                .consumeBackgroundTaps().padding(start = 16.dp, end = 4.dp).testTag("shelf-removed"),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PhoneLibText(text, 15, 20, FontWeight.Medium, Modifier.weight(1f).padding(vertical = 8.dp), maxLines = 4)
            Box(
                Modifier.heightIn(min = 48.dp).testTag("shelf-put-back").clickable(role = Role.Button) { dispatch("catalog:shelfUndo") }.padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(tr("Geri al"), color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont,
                    textDecoration = TextDecoration.Underline, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        return
    }
    val removed = state.removedBooks() ?: return
    val count = removed.ids.size
    // Where removing deletes the app's own copy, it must not say that the file stays.
    val deletes = state.catalog?.removeDeletesBook == true
    val text = when {
        removed.sample -> stringResource(Res.string.phone_lib_sample_removed)
        deletes && count > 1 -> pluralStringResource(Res.plurals.phone_lib_deleted_books, count, count)
        deletes -> stringResource(Res.string.phone_lib_deleted_one, removed.title)
        count > 1 -> pluralStringResource(Res.plurals.phone_lib_removed_books, count, count)
        else -> stringResource(Res.string.phone_lib_removed_one, removed.title)
    }
    val dispatch = LocalDispatch.current
    val line = Accent
    MirroredRow(
        // It comes up from the foot once the book is off the shelf.
        modifier.comesUpFromFoot().fillMaxWidth().padding(horizontal = 10.dp).heightIn(min = 56.dp).softRaise().background(Paper)
            .drawBehind { drawRect(line, size = Size(6.dp.toPx(), size.height)) }
            .consumeBackgroundTaps().padding(start = 16.dp, end = 4.dp).testTag("removed-books"),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PhoneLibText(text, 15, 20, FontWeight.Medium, Modifier.weight(1f).padding(vertical = 8.dp), maxLines = 4)
        Box(
            Modifier.heightIn(min = 48.dp).testTag("put-books-back").clickable(role = Role.Button) { dispatch("catalog:putBack") }.padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(tr("Geri al"), color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont,
                textDecoration = TextDecoration.Underline, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
