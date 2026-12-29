package io.github.zaryob.fumiha.reader

import androidx.compose.runtime.Composable
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.ReaderResult
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.chapterHeading
import io.github.zaryob.fumiha.state.pageAtShown
import io.github.zaryob.fumiha.state.screenPageOf
import io.github.zaryob.fumiha.state.shownPageOf
import org.jetbrains.compose.resources.stringResource

/** Where in a flowing book words were found: the number of the chapter, null in a book without chapters, and the position. */
internal data class SearchPlace(val chapter: Int?, val position: Int)

/**
 * The place of [result] in a flowing book; null when it is not known. A search on Android names no
 * page, and "r.search.places" holds the positions worked out for its results.
 */
internal fun UiState.searchPlace(result: ReaderResult): SearchPlace? {
    val position = if (result.page > 0) shownPageOf(result, "hits")
        else ((value("r.search.places") as? Map<*, *>)?.get(result.id) as? Number)?.toInt() ?: return null
    val page = if (result.page > 0) result.page else pageAtShown(position)
    return SearchPlace(chapterHeading(document.chapters, page)?.number, position)
}

/** What stands beside a search result on a tablet: the chapter and the position in a flowing book's text, and the page of anything else. */
@Composable
internal fun searchPlaceLabel(state: UiState, result: ReaderResult, marks: Boolean): String {
    if (marks || !state.b("r.epub")) {
        return if (result.page > 0) stringResource(Res.string.reader_page_short, state.screenPageOf(state.shownPageOf(result, "hits"))) else ""
    }
    val place = state.searchPlace(result) ?: return ""
    return if (place.chapter == null) stringResource(Res.string.reader_search_position, place.position)
    else stringResource(Res.string.reader_search_place, place.chapter, place.position)
}
