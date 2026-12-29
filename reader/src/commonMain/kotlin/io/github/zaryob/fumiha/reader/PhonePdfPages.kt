package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.UiState
import org.jetbrains.compose.resources.stringResource

/**
 * Small pictures of the pages of a book of fixed pages. [load] draws one page of one book, and
 * gives null for a page that cannot be drawn.
 */
class ReaderPagePictures(val load: suspend (book: Int, page: Int) -> ImageBitmap?)

/** The small pictures of the open book's pages; null where there are none to ask for. */
val LocalReaderPagePictures = staticCompositionLocalOf<ReaderPagePictures?> { null }

/** The list of a book's contents on which its pages are shown small. */
internal const val PAGES_TAB = "pages"

/**
 * Which list of the contents is the open one, from what was [kept]. Only a book of [fixed] pages
 * has its pages to show small: in a flowing book that list is the chapters'.
 */
internal fun indexTab(kept: String, fixed: Boolean): String = when {
    kept == "ink" -> "notes"
    kept == PAGES_TAB && !fixed -> "toc"
    else -> kept
}

/** The first page of the row [page] stands in, where [columns] pages stand beside each other: the list opens there. */
internal fun pageRowStart(page: Int, columns: Int): Int = (page.coerceAtLeast(1) - 1) / columns.coerceAtLeast(1) * columns.coerceAtLeast(1) + 1

/**
 * Every page of a book of fixed pages as a small picture, [columns] beside each other, each under
 * its number. The list opens on the page being read, which is framed in ink; a touch on a page is told to [go].
 */
@Composable
internal fun PhonePagesGrid(state: UiState, book: Int, columns: Int, modifier: Modifier = Modifier, go: (Int) -> Unit) {
    val pictures = LocalReaderPagePictures.current
    val count = state.document.pages.coerceAtLeast(1)
    val here = state.i("r.page").coerceIn(1, count)
    val grid = rememberLazyGridState(initialFirstVisibleItemIndex = pageRowStart(here, columns) - 1)
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = modifier.testTag("index-pages"),
        state = grid,
        contentPadding = PaddingValues(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(count, key = { it + 1 }) { index -> PhonePageCell(book, index + 1, index + 1 == here, pictures, go) }
    }
}

/** One page: its picture in a thin frame, and its number under it. The page being read says so. */
@Composable
private fun PhonePageCell(book: Int, page: Int, here: Boolean, pictures: ReaderPagePictures?, go: (Int) -> Unit) {
    val picture by produceState<ImageBitmap?>(null, pictures, book, page) { value = pictures?.load?.invoke(book, page) }
    val number = stringResource(Res.string.reader_page_short, page)
    val name = if (here) stringResource(Res.string.reader_pages_here, number) else number
    val frame = if (here) 3.dp else 1.dp
    Column(
        Modifier.testTag("index-page-$page").semantics(mergeDescendants = true) { selected = here; role = Role.Button }.clickable { go(page) },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // A page is its own paper, whatever the colours around it are.
        Box(Modifier.fillMaxWidth().aspectRatio(0.77f).background(Color.White).border(frame, if (here) Ink else HairlineStrong),
            contentAlignment = Alignment.Center) {
            val shown = picture
            if (shown != null) Image(shown, null, Modifier.fillMaxSize().padding(frame), contentScale = ContentScale.Fit)
            else Text("$page", color = Color.Gray, fontSize = 14.sp, fontFamily = UiFont)
        }
        Text(name, color = Ink, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = if (here) FontWeight.ExtraBold else FontWeight.Medium,
            fontFamily = UiFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
