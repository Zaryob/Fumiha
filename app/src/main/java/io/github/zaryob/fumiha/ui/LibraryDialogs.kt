package io.github.zaryob.fumiha.ui

import android.database.sqlite.SQLiteConstraintException
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import io.github.zaryob.fumiha.LibraryViewModel
import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.engine.BookFormat
import io.github.zaryob.fumiha.data.Bookshelf
import io.github.zaryob.fumiha.data.LibrarySnapshot
import io.github.zaryob.fumiha.data.SortOrder
import io.github.zaryob.fumiha.data.Source
import io.github.zaryob.fumiha.prototype.ui.percent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

internal sealed interface LibraryDialog {
    data object Filter : LibraryDialog
    data object Sort : LibraryDialog
    data class ShelfMenu(val shelf: Bookshelf) : LibraryDialog
    data class ShelfName(val shelf: Bookshelf? = null) : LibraryDialog
    data class DeleteShelf(val shelf: Bookshelf) : LibraryDialog
    data class BookMenu(val id: String) : LibraryDialog
    data class Info(val id: String) : LibraryDialog
    data class MoveBooks(val ids: Set<String>) : LibraryDialog
    data class SetProgress(val id: String) : LibraryDialog
    data class HideBooks(val ids: Set<String>) : LibraryDialog
    data class ClearHistory(val id: String? = null) : LibraryDialog
    data class Disconnect(val source: Source) : LibraryDialog
}

@Composable
internal fun LibraryDialogs(
    dialog: LibraryDialog?, library: LibrarySnapshot, model: LibraryViewModel,
    selectedFormat: BookFormat?, selectedSort: SortOrder,
    setDialog: (LibraryDialog?) -> Unit, onFormat: (BookFormat?) -> Unit, onSort: (SortOrder) -> Unit,
    onOpen: (Book) -> Unit, onOpenWith: (Book) -> Unit, onShare: (Book) -> Unit,
    onDeleteShelf: (Long) -> Unit, onBookActionApplied: () -> Unit,
    isRecent: Boolean, showCovers: Boolean,
) {
    val close = { setDialog(null) }
    when (dialog) {
        null -> Unit
        LibraryDialog.Filter -> Sheet("File format", close) {
            (listOf(null) + BookFormat.entries).forEach { choice ->
                MenuRow(choice?.label ?: "All formats", selected = selectedFormat == choice) { onFormat(choice); close() }
            }
        }
        LibraryDialog.Sort -> Sheet("Sort books", close) {
            SortOrder.entries.forEach { choice ->
                MenuRow(choice.label, selected = selectedSort == choice) { onSort(choice); close() }
            }
        }
        is LibraryDialog.ShelfMenu -> Sheet(dialog.shelf.name, close) {
            MenuRow("Rename bookshelf", BooxIcons.EDIT) { setDialog(LibraryDialog.ShelfName(dialog.shelf)) }
            MenuRow("Delete bookshelf", BooxIcons.REMOVE) { setDialog(LibraryDialog.DeleteShelf(dialog.shelf)) }
        }
        is LibraryDialog.ShelfName -> ShelfNameDialog(dialog.shelf, model, close)
        is LibraryDialog.DeleteShelf -> Confirm(
            "Delete bookshelf?", "Books on “${dialog.shelf.name}” will return to the unfiled library.", "Delete bookshelf", close,
        ) { model.deleteShelf(dialog.shelf.id); onDeleteShelf(dialog.shelf.id); close() }
        is LibraryDialog.BookMenu -> library.books.firstOrNull { it.id == dialog.id }?.let { book ->
            Sheet(book.title, close) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    BookCover(book, showCovers, model, Modifier.size(width = 31.dp, height = 43.dp), miniature = true)
                    BookMeta(book, showProgress = true)
                }
                MenuRow("Open file", BooxIcons.OPEN) { close(); onOpen(book) }
                MenuRow("Open with…", BooxIcons.LIBRARY) { close(); onOpenWith(book) }
                MenuRow("Share file", BooxIcons.SHARE) { close(); onShare(book) }
                MenuRow("Book information", BooxIcons.INFO) { setDialog(LibraryDialog.Info(book.id)) }
                MenuRow(if (book.favorite) "Remove from favorites" else "Add to favorites", BooxIcons.STAR) { model.favorite(book); close() }
                MenuRow("Move to bookshelf", BooxIcons.SHELVES) { setDialog(LibraryDialog.MoveBooks(setOf(book.id))) }
                MenuRow("Set reading progress", BooxIcons.EDIT) { setDialog(LibraryDialog.SetProgress(book.id)) }
                if (isRecent && book.opened != null) {
                    MenuRow("Remove from recent", BooxIcons.CLOCK) { setDialog(LibraryDialog.ClearHistory(book.id)) }
                }
                MenuRow("Remove from library", BooxIcons.REMOVE, destructive = true) {
                    setDialog(LibraryDialog.HideBooks(setOf(book.id)))
                }
            }
        }
        is LibraryDialog.Info -> library.books.firstOrNull { it.id == dialog.id }?.let { book ->
            Sheet("Book information", close) {
                Text(book.title, style = BooxTypography.Heading)
                InfoLine("File", book.filename)
                InfoLine("Format", book.format.label)
                if (book.author.isNotBlank()) InfoLine("Author", book.author)
                book.pages?.let { InfoLine("Pages", "$it") }
                if (book.size > 0) InfoLine("Size", android.text.format.Formatter.formatFileSize(androidx.compose.ui.platform.LocalContext.current, book.size))
                book.opened?.let { InfoLine("Last opened", DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it))) }
                book.progress?.let { InfoLine("Reading progress", percent(it)) }
                library.shelves.firstOrNull { it.id == book.shelfId }?.let { InfoLine("Bookshelf", it.name) }
            }
        }
        is LibraryDialog.MoveBooks -> {
            val books = library.books.filter { it.id in dialog.ids }
            Sheet("Move to bookshelf", close) {
                if (library.shelves.isEmpty()) Text("Create a bookshelf in Shelves to file this book.", style = BooxTypography.Body)
                MenuRow("Unfiled", selected = books.all { it.shelfId == null }) {
                    model.move(dialog.ids, null)
                    onBookActionApplied()
                    close()
                }
                library.shelves.forEach { shelf ->
                    MenuRow(shelf.name, BooxIcons.SHELVES, selected = books.all { it.shelfId == shelf.id }) {
                        model.move(dialog.ids, shelf.id)
                        onBookActionApplied()
                        close()
                    }
                }
            }
        }
        is LibraryDialog.SetProgress -> library.books.firstOrNull { it.id == dialog.id }?.let { ProgressDialog(it, model, close) }
        is LibraryDialog.HideBooks -> {
            val book = dialog.ids.singleOrNull()?.let { id -> library.books.firstOrNull { it.id == id } }
            val subject = book?.let { "“${it.title}”" } ?: "The selected books"
            val label = if (dialog.ids.size == 1) "Remove book" else "Remove books"
            Confirm("Remove from library?", "$subject will be hidden in Fumiha. Restore hidden books in Library settings.", label, close) {
                model.hide(dialog.ids)
                onBookActionApplied()
                close()
            }
        }
        is LibraryDialog.ClearHistory -> Confirm(
            if (dialog.id == null) "Clear recent history?" else "Remove from recent?",
            "This clears the record of opening the books in Fumiha. Saved reading percentages are kept.",
            if (dialog.id == null) "Clear history" else "Remove from recent",
            close,
        ) { model.clearHistory(dialog.id); close() }
        is LibraryDialog.Disconnect -> Confirm(
            "Disconnect folder?", "Books found only in “${dialog.source.name}” will disappear from Fumiha until you reconnect the folder.",
            "Disconnect", close,
        ) { model.removeFolder(dialog.source); close() }
    }
}

@Composable
private fun ShelfNameDialog(shelf: Bookshelf?, model: LibraryViewModel, close: () -> Unit) {
    var name by remember(shelf) { mutableStateOf(shelf?.name.orEmpty()) }
    var error by remember(shelf) { mutableStateOf<String?>(null) }
    var saving by remember(shelf) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Sheet(if (shelf == null) "Create bookshelf" else "Rename bookshelf", { if (!saving) close() }) {
        OutlinedTextField(
            name, { name = it.take(80); error = null }, Modifier.fillMaxWidth(),
            label = { Text("Bookshelf name") }, singleLine = true, isError = error != null,
            supportingText = error?.let { problem -> { Text(problem) } },
        )
        DialogButtons("Save", close, enabled = name.isNotBlank() && !saving, cancelEnabled = !saving) {
            saving = true
            scope.launch {
                try {
                    model.saveShelf(shelf?.id, name)
                    close()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: SQLiteConstraintException) {
                    error = "A bookshelf with this name already exists."
                } catch (_: Exception) {
                    error = "Could not save the bookshelf."
                } finally {
                    saving = false
                }
            }
        }
    }
}

@Composable
private fun ProgressDialog(book: Book, model: LibraryViewModel, close: () -> Unit) {
    var value by remember(book.id) { mutableStateOf(book.progress?.toString().orEmpty()) }
    val number = value.toIntOrNull()
    Sheet("Reading progress", close) {
        Text("Record a percentage from 0 to 100.", style = BooxTypography.Body)
        OutlinedTextField(
            value, { if (it.length <= 3 && it.all(Char::isDigit)) value = it },
            modifier = Modifier.fillMaxWidth(), label = { Text("Percent read") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (book.progress != null) BooxComponents.Button("Clear progress", { model.progress(book, null); close() })
            BooxComponents.Button("Save", { model.progress(book, number); close() }, filled = true, enabled = number != null && number in 0..100)
        }
    }
}

@Composable
private fun Sheet(title: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        val shape = RoundedCornerShape(17.dp)
        SideEffect { window?.setDimAmount(0.25f) }
        Column(
            Modifier.padding(horizontal = 20.dp, vertical = 16.dp).widthIn(max = 480.dp).fillMaxWidth()
                .background(BooxColors.Paper, shape).border(1.dp, BooxColors.Rule, shape)
                .padding(start = 18.dp, end = 14.dp, bottom = 16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title, Modifier.weight(1f).padding(vertical = 12.dp).semantics { heading() }, style = BooxTypography.Heading,
                    color = BooxColors.Ink, maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
                BooxComponents.IconButton(BooxIcons.CLOSE, "Close dialog", onClick = close)
            }
            HorizontalDivider(color = BooxColors.Rule)
            Column(
                Modifier.padding(top = 10.dp).heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(3.dp), content = content,
            )
        }
    }
}

@Composable
internal fun MenuRow(
    label: String, icon: BooxIcons? = null, selected: Boolean? = null, destructive: Boolean = false, action: () -> Unit,
) {
    val color = if (destructive) BooxColors.Error else BooxColors.Ink
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = BooxDimensions.Touch)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected == true) BooxColors.Wash else BooxColors.Paper)
            .semantics { if (selected != null) this.selected = selected }
            .clickable(role = Role.Button, onClick = action).padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (icon != null) Glyph(icon, Modifier.size(18.dp), color)
        Text(label, Modifier.weight(1f), color = color, style = BooxTypography.Body)
        if (selected != null) {
            Box(Modifier.size(19.dp), contentAlignment = Alignment.Center) {
                if (selected) Glyph(BooxIcons.CHECK, color = BooxColors.Pine)
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = BooxTypography.Label, color = BooxColors.Pine)
        Text(value, style = BooxTypography.Body, color = BooxColors.Ink)
    }
}

@Composable
private fun Confirm(title: String, description: String, label: String, close: () -> Unit, confirm: () -> Unit) {
    Sheet(title, close) {
        Text(description, modifier = Modifier.padding(vertical = 6.dp), style = BooxTypography.Body)
        DialogButtons(label, close, confirm = confirm)
    }
}

@Composable
private fun DialogButtons(
    label: String, close: () -> Unit, enabled: Boolean = true, cancelEnabled: Boolean = true, confirm: () -> Unit,
) {
    FlowRow(
        Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BooxComponents.Button("Cancel", close, enabled = cancelEnabled)
        BooxComponents.Button(label, confirm, filled = true, enabled = enabled)
    }
}
