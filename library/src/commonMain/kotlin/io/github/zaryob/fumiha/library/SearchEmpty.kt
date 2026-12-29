package io.github.zaryob.fumiha.library

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.BooksAndLensPicture
import io.github.zaryob.fumiha.core.ui.EmptyState
import io.github.zaryob.fumiha.core.ui.EmptyStateWidth
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.library.resources.*
import org.jetbrains.compose.resources.stringResource

/** The words that were searched for, as the heading of an empty result names them. */
internal fun searchedWords(query: String): String = query.trim().replace(Regex("\\s+"), " ")

/**
 * What a search's tab shows when nothing in it matches. On a tablet a search for some words gets the
 * picture and says which words; anywhere else, and with nothing typed, [otherwise] is said as before.
 */
@Composable
internal fun SearchNothing(query: String, tab: String, otherwise: String) {
    val words = searchedWords(query)
    if (!tabletLayout() || words.isEmpty()) return LibraryEmpty(otherwise)
    val (heading, line) = when (tab) {
        "books" -> Res.string.lib_search_none_books to Res.string.lib_search_none_books_line
        "notebooks" -> Res.string.lib_search_none_notebooks to Res.string.lib_search_none_notebooks_line
        else -> Res.string.lib_search_none_marks to Res.string.lib_search_none_marks_line
    }
    SearchEmpty(stringResource(heading, words), stringResource(line))
}

/**
 * A tablet's search that found nothing: a picture, a heading that names what was searched for, and
 * a line that says where it was looked for and where else to look.
 */
@Composable
internal fun SearchEmpty(heading: String, line: String) = EmptyState(
    heading,
    Modifier.fillMaxSize(),
    line = line,
    // E-ink keeps its words in ink: a grey line is the first thing lost on it.
    lineColour = if (LocalEInk.current) Ink else InkSecondary,
    headingWidth = EmptyStateWidth,
    // The room under the words is the larger one, so the picture stands above the middle.
    room = PaddingValues(start = 40.dp, top = 20.dp, end = 40.dp, bottom = 150.dp),
    picture = { NothingFoundPicture() },
)

/** The picture of a search that found nothing, as the library's own pages draw it: white bands on the books, and a shelf as thin as a rule. */
@Composable
internal fun NothingFoundPicture() = BooksAndLensPicture(shelf = if (LocalEInk.current) Ink else Hairline, bands = Color.White)
