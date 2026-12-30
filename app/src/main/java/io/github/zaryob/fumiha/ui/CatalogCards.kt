package io.github.zaryob.fumiha.ui

import android.graphics.Bitmap
import android.text.format.Formatter
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.zaryob.fumiha.LibraryViewModel
import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.data.BookLayout
import io.github.zaryob.fumiha.data.Bookshelf
import io.github.zaryob.fumiha.data.Folder
import io.github.zaryob.fumiha.data.LibraryPreferences
import io.github.zaryob.fumiha.core.ui.percent

@Composable
internal fun BookCard(
    book: Book,
    preferences: LibraryPreferences,
    model: LibraryViewModel,
    selected: Boolean?,
    onOpen: () -> Unit,
    onMenu: () -> Unit,
) {
    val selectionLabel = if (selected == true) "Unselect book" else "Select book"
    val interaction = Modifier.fillMaxWidth()
        .background(if (selected == true) BooxColors.Wash else BooxColors.Paper)
        .semantics { if (selected != null) this.selected = selected }
        .combinedClickable(
            role = Role.Button,
            onClickLabel = if (selected == null) "Open book" else selectionLabel,
            onLongClickLabel = if (selected == null) "Book options" else selectionLabel,
            onClick = onOpen, onLongClick = onMenu,
        )
    if (preferences.layout != BookLayout.COVERS) {
        Column(interaction) {
            Row(
                Modifier.fillMaxWidth().defaultMinSize(minHeight = 70.dp).padding(vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BookCover(book, preferences.showCovers, model, Modifier.width(39.dp).height(54.dp), miniature = true)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    BookTitle(book, maxLines = if (preferences.layout == BookLayout.DETAILS) 2 else 1)
                    BookMeta(book)
                    if (preferences.layout == BookLayout.DETAILS) BookDetails(book)
                }
                book.progress?.let { Text(percent(it), style = BooxTypography.Label) }
                if (selected == null) {
                    BooxComponents.IconButton(BooxIcons.MORE, "Options for ${book.title}", onClick = onMenu)
                } else {
                    SelectionMark(selected)
                }
            }
            HorizontalDivider(color = BooxColors.Rule)
        }
    } else {
        Column(interaction.clip(RoundedCornerShape(6.dp)), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(BooxDimensions.CoverRatio)) {
                BookCover(book, preferences.showCovers, model, Modifier.fillMaxSize())
                book.progress?.let { progress ->
                    Box(
                        Modifier.align(Alignment.BottomStart).fillMaxWidth(progress / 100f)
                            .height(3.dp).background(BooxColors.Pine),
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    BookTitle(book, maxLines = 2, minLines = 2)
                    BookMeta(book, showFavorite = false, showProgress = true)
                }
                if (selected == null) {
                    val action = if (book.favorite) "Remove from favorites" else "Add to favorites"
                    BooxComponents.IconButton(BooxIcons.STAR, "$action: ${book.title}", active = book.favorite) {
                        model.favorite(book)
                    }
                } else {
                    SelectionMark(selected)
                }
            }
        }
    }
}

@Composable
private fun SelectionMark(selected: Boolean) {
    val shape = RoundedCornerShape(5.dp)
    Box(
        Modifier.padding(10.dp).size(23.dp).border(1.dp, BooxColors.Ink, shape)
            .background(if (selected) BooxColors.Pine else BooxColors.Paper, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Glyph(BooxIcons.CHECK, Modifier.size(16.dp), BooxColors.White)
    }
}

@Composable
private fun BookDetails(book: Book) {
    val context = LocalContext.current
    val details = listOfNotNull(
        book.pages?.let { "$it ${if (it == 1) "page" else "pages"}" },
        book.size.takeIf { it > 0 }?.let { Formatter.formatFileSize(context, it) },
    )
    if (details.isNotEmpty()) {
        Text(details.joinToString(" · "), style = BooxTypography.Small, color = BooxColors.SoftInk)
    }
    Text(book.filename, style = BooxTypography.Small, color = BooxColors.SoftInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun BookCover(
    book: Book, enabled: Boolean, model: LibraryViewModel, modifier: Modifier, miniature: Boolean = false,
) {
    val bitmap: Bitmap? = if (enabled) {
        key(book.id, book.modified, book.size, book.filename, book.locations) {
            val revision by model.coverUpdates.collectAsStateWithLifecycle()
            val result by produceState<Bitmap?>(null, revision) { value = model.cover(book) }
            result
        }
    } else null
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier.clip(shape).background(BooxColors.CoverPaper)
            .border(1.dp, BooxColors.Rule, shape).padding(1.dp).clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(bitmap.asImageBitmap(), null, contentScale = ContentScale.Fit, colorFilter = io.github.zaryob.fumiha.core.ui.pictureFilter, modifier = Modifier.fillMaxSize().background(BooxColors.White))
        } else {
            Box(Modifier.fillMaxSize().padding(start = if (miniature) 4.dp else 9.dp)) {
                Box(Modifier.padding(vertical = 4.dp).width(1.dp).height(if (miniature) 44.dp else 64.dp).background(BooxColors.Rule))
            }
            if (miniature) Glyph(BooxIcons.BOOK, color = BooxColors.Pine)
            else Column(
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Glyph(BooxIcons.BOOK, Modifier.size(26.dp), BooxColors.Pine)
                Text(book.title, style = BooxTypography.Heading, color = BooxColors.Ink, maxLines = 4, overflow = TextOverflow.Ellipsis)
                if (book.author.isNotBlank()) {
                    Text(book.author, style = BooxTypography.Small, color = BooxColors.SoftInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun BookTitle(book: Book, maxLines: Int, minLines: Int = 1) {
    Text(
        book.title, style = BooxTypography.Title, color = BooxColors.Ink,
        minLines = minLines, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
    )
}

@Composable
internal fun BookMeta(book: Book, showFavorite: Boolean = true, showProgress: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            book.format.label, color = BooxColors.SoftInk, style = BooxTypography.Small.copy(fontWeight = FontWeight.SemiBold),
        )
        if (showFavorite && book.favorite) {
            Glyph(BooxIcons.STAR, Modifier.size(16.dp).semantics { contentDescription = "Favorite" }, BooxColors.Pine)
        }
        if (book.author.isNotBlank()) {
            Text("·", color = BooxColors.SoftInk, style = BooxTypography.Small)
            Text(
                book.author, Modifier.weight(1f, fill = false), color = BooxColors.SoftInk, style = BooxTypography.Small,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (showProgress) book.progress?.let { progress ->
            Text(
                percent(progress), Modifier.semantics { contentDescription = "$progress percent read" },
                style = BooxTypography.Small, color = BooxColors.SoftInk,
            )
        }
    }
}

@Composable
internal fun RecentBand(book: Book, showCovers: Boolean, model: LibraryViewModel, onOpen: () -> Unit, onRecent: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(BooxColors.Wash, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).clickable(role = Role.Button, onClickLabel = "Open most recent book", onClick = onOpen),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            BookCover(book, showCovers, model, Modifier.width(32.dp).height(44.dp), miniature = true)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Recently opened", style = BooxTypography.Label, color = BooxColors.Pine)
                BookTitle(book, maxLines = 1)
                book.progress?.let { Text("${percent(it)} read", style = BooxTypography.Small, color = BooxColors.SoftInk) }
            }
        }
        BooxComponents.IconButton(BooxIcons.RIGHT, "View recently opened books", onClick = onRecent)
    }
}

@Composable
internal fun FolderTile(folder: Folder, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp).clip(RoundedCornerShape(8.dp))
            .background(BooxColors.Wash).clickable(role = Role.Button, onClick = onOpen).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Glyph(BooxIcons.FOLDER, color = BooxColors.Pine)
        Text(folder.name, Modifier.weight(1f), style = BooxTypography.Title, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Glyph(BooxIcons.RIGHT, Modifier.size(18.dp), BooxColors.SoftInk)
    }
}

@Composable
internal fun ShelfTile(shelf: Bookshelf, count: Int, onOpen: () -> Unit, onMenu: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(BooxColors.Wash)
            .combinedClickable(role = Role.Button, onClickLabel = "Open bookshelf", onLongClickLabel = "Bookshelf options",
                onClick = onOpen, onLongClick = onMenu)
            .padding(start = 12.dp, end = 6.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Glyph(BooxIcons.SHELVES, Modifier.size(25.dp), BooxColors.Pine)
            BooxComponents.IconButton(BooxIcons.MORE, "Options for ${shelf.name}", onClick = onMenu)
        }
        Text(shelf.name, style = BooxTypography.Title, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(bookCount(count), style = BooxTypography.Small, color = BooxColors.SoftInk)
    }
}
