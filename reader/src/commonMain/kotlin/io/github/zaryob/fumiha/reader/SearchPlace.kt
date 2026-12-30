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

/** Formats a search hit's place for display without falling back to a raw format label like "EPUB". */
internal inline fun formatSearchPlace(
    state: UiState,
    result: ReaderResult,
    marks: Boolean,
    pageText: (Int) -> String,
    positionText: (Int) -> String,
    chapterPositionText: (Int, Int) -> String,
): String {
    if (marks || !state.b("r.epub")) {
        return if (result.page > 0) pageText(state.screenPageOf(state.shownPageOf(result, "hits"))) else ""
    }
    val place = state.searchPlace(result) ?: return ""
    return if (place.chapter == null) positionText(place.position)
    else chapterPositionText(place.chapter, place.position)
}

/** What stands beside a search result: the chapter and the position in a flowing book's text, and the page of anything else. */
@Composable
internal fun searchPlaceLabel(state: UiState, result: ReaderResult, marks: Boolean): String = formatSearchPlace(
    state = state,
    result = result,
    marks = marks,
    pageText = { stringResource(Res.string.reader_page_short, it) },
    positionText = { stringResource(Res.string.reader_search_position, it) },
    chapterPositionText = { ch, pos -> stringResource(Res.string.reader_search_place, ch, pos) },
)
