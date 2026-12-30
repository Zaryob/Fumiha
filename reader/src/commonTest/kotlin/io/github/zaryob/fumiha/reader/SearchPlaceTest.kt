package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.engine.DocumentChapter
import io.github.zaryob.fumiha.engine.DocumentTimeline
import io.github.zaryob.fumiha.state.ReaderResult
import io.github.zaryob.fumiha.state.initialCatalogState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SearchPlaceTest {
    private val chapters = listOf(DocumentChapter("One", 1), DocumentChapter("Two", 4), DocumentChapter("Three", 7))

    private fun reading(chapters: List<DocumentChapter> = this.chapters, vararg values: Pair<String, Any?>) =
        initialCatalogState().withDocument(DocumentTimeline(12, chapters, emptyList())).update("r.epub" to true, *values)

    @Test
    fun aResultWithoutAPageIsPlacedByItsPosition() {
        val state = reading(values = arrayOf("r.search.places" to mapOf("0" to 5, "1" to 12)))
        assertEquals(SearchPlace(2, 5), state.searchPlace(ReaderResult("0", "words", 0)))
        assertEquals(SearchPlace(3, 12), state.searchPlace(ReaderResult("1", "words", 0)))
        assertNull(state.searchPlace(ReaderResult("2", "words", 0)), "an unknown place is not guessed")
    }

    @Test
    fun aResultInABookKeptByChaptersHasItsOwnPosition() {
        val byChapter = listOf(DocumentChapter("One", 1), DocumentChapter("Two", 2))
        val state = reading(byChapter, "r.pos.total" to 12, "r.pos.starts" to listOf(1, 6), "r.pos.hits" to mapOf("0" to 9))
        assertEquals(SearchPlace(2, 9), state.searchPlace(ReaderResult("0", "words", 2)))
    }

    @Test
    fun aBookWithoutChaptersHasThePositionAlone() {
        val state = reading(emptyList(), "r.search.places" to mapOf("0" to 5))
        assertEquals(SearchPlace(null, 5), state.searchPlace(ReaderResult("0", "words", 0)))
    }

    @Test
    fun formattedSearchPlaceNeverFallsBackToFormatName() {
        val state = reading(values = arrayOf("r.search.places" to mapOf("0" to 5)))
        val fmt: (ReaderResult, Boolean) -> String = { result, marks ->
            formatSearchPlace(state, result, marks, { "s. $it" }, { "Konum $it" }, { ch, pos -> "Bölüm $ch · Konum $pos" })
        }
        assertEquals("Bölüm 2 · Konum 5", fmt(ReaderResult("0", "words", 0), false))
        assertEquals("", fmt(ReaderResult("missing", "words", 0), false))
        assertEquals("s. 4", fmt(ReaderResult("m1", "mark", 4), true))
        assertEquals("", fmt(ReaderResult("m2", "mark", 0), true))
    }
}
