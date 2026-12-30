package io.github.zaryob.fumiha.notebook

import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.coroutines.Continuation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** Where a quote goes that is put into a notebook by itself, and that it is stored, once, before anyone is told. */
class QuotePlacementTest {
    private val quote = ScrapItem("q-1", "quote", 0f, 0f, 460f, "Gökyüzünü okumayı kitap okumaktan çok önce öğrenmişti")
    private fun text(id: String, y: Float, high: Float) = ScrapItem(id, "text", 60f, y, 400f, "not", h = high)

    @Test fun itGoesUnderTheLastThingOfTheLastWrittenPage() {
        val pen = ScrapStroke("s", 3f, "#1E1D1B", listOf(80f to 500f, 90f to 700f))
        val pages = listOf(ScrapPage(items = listOf(text("a", 60f, 100f))), ScrapPage(items = listOf(text("b", 200f, 100f)), strokes = listOf(pen)), ScrapPage())
        val (after, place) = pages.withQuoteAtEnd(quote)
        assertEquals(QuotePlace(1, madePage = false), place)
        assertEquals(700f + SCRAP_GAP, after[1].items.last().y)
        assertEquals(pages[0], after[0])
        assertEquals(3, after.size)
    }

    @Test fun aFullPageSendsItToTheNextOneAndAddsOneOnlyAtTheEnd() {
        val full = ScrapPage(items = listOf(text("a", SCRAP_HEIGHT - 200f, 150f)), template = "grid")
        val (added, made) = listOf(full).withQuoteAtEnd(quote)
        assertEquals(QuotePlace(1, madePage = true), made)
        assertEquals("grid", added[1].template)
        assertEquals(SCRAP_MARGIN, added[1].items.single().y)
        val (used, there) = listOf(full, ScrapPage()).withQuoteAtEnd(quote)
        assertEquals(QuotePlace(1, madePage = false), there)
        assertEquals(2, used.size)
    }

    @Test fun anEmptyNotebookTakesItAtItsHead() {
        val (pages, place) = emptyList<ScrapPage>().withQuoteAtEnd(quote)
        assertEquals(QuotePlace(0, madePage = false), place)
        assertEquals(quote.id, pages.single().items.single().id)
    }

    @Test fun theSameQuoteIsNotPutThereTwice() {
        val (once, _) = listOf(ScrapPage()).withQuoteAtEnd(quote)
        val (twice, place) = once.withQuoteAtEnd(quote)
        assertEquals(once, twice)
        assertEquals(0, place.page)
    }

    @Test fun takenAwayAgainItLeavesNoPageMadeForIt() {
        val full = ScrapPage(items = listOf(text("a", SCRAP_HEIGHT - 200f, 150f)))
        val (pages, _) = listOf(full).withQuoteAtEnd(quote)
        assertEquals(listOf(full), pages.withoutQuote(quote.id, madePage = true))
        assertEquals(2, pages.withoutQuote(quote.id, madePage = false).size)
    }

    private class Store(vararg notebooks: Pair<String, List<ScrapPage>>) {
        val rows = notebooks.associate { (id, pages) -> id to pages.mapIndexed { at, page -> at to page.encode() }.toMap().toMutableMap() }.toMutableMap()
        var broken = false
        val controller = ScrapbookController(
            CoroutineScope(Dispatchers.Unconfined), loadPages = { id -> rows[id].orEmpty().toList() }, loadLegacy = { emptyList() },
            savePages = { id, pages ->
                check(!broken) { "full" }
                pages.forEach { (at, page) -> rows.getOrPut(id) { mutableMapOf() }.let { if (page.isEmpty()) it.remove(at) else it[at] = page } }
            },
            loadPosition = { 0 }, savePosition = { _, _ -> }, onStorageError = { },
        )
        fun quotes(id: String) = decodeScrapPages(rows[id].orEmpty().toList()).sumOf { page -> page.items.count { it.isQuote } }
    }

    private fun <T> now(work: suspend () -> T): T {
        var result: Result<T>? = null
        work.startCoroutine(Continuation(EmptyCoroutineContext) { result = it })
        return checkNotNull(result) { "did not finish" }.getOrThrow()
    }

    @Test fun itIsStoredInAnOpenNotebookAndInAClosedOne() {
        val store = Store("open" to listOf(ScrapPage()), "closed" to listOf(ScrapPage()))
        store.controller.open("open")
        now { store.controller.storeQuote("open", quote) }
        now { store.controller.storeQuote("closed", quote.copy(id = "q-2")) }
        assertEquals(1, store.quotes("open"))
        assertEquals(1, store.quotes("closed"))
        assertTrue(store.controller.canUndo)
    }

    @Test fun aNoteGoesInWholeAndIsStored() {
        val store = Store("open" to listOf(ScrapPage()), "closed" to listOf(ScrapPage()))
        store.controller.open("open")
        val entry = StudyNoteEntry(
            id = "entry-1", notebookId = "closed", kind = "quote", body = "düşünce",
            quote = "sözler", bookId = "b", bookTitle = "Kitap", page = 3, location = "yer", createdAt = 0L,
        )
        assertEquals(QuotePlace(0, madePage = false), now { store.controller.storeEntry("closed", entry) })
        val page = decodeScrapPages(store.rows["closed"].orEmpty().toList()).single()
        assertEquals(listOf("q-entry-1", "t-entry-1"), page.items.map { it.id })
        assertEquals(1, store.quotes("closed"))
        assertEquals(0, store.quotes("open"))
    }

    @Test fun aNotebookThatCannotBeStoredSaysSo() {
        val store = Store("open" to listOf(ScrapPage()), "closed" to listOf(ScrapPage()))
        store.controller.open("open")
        store.broken = true
        assertFailsWith<IllegalStateException> { now { store.controller.storeQuote("closed", quote) } }
        assertFailsWith<IllegalStateException> { now { store.controller.storeQuote("open", quote) } }
    }

    @Test fun movedItIsInTheOtherNotebookAloneHoweverOftenItIsAsked() {
        val store = Store("a" to listOf(ScrapPage()), "b" to listOf(ScrapPage()))
        store.controller.open("a")
        now { store.controller.storeQuote("a", quote) }
        assertEquals(0, now { store.controller.moveQuote("a", "b", quote.id, madePage = false) }?.page)
        assertNull(now { store.controller.moveQuote("a", "b", quote.id, madePage = false) })
        assertEquals(0, store.quotes("a"))
        assertEquals(1, store.quotes("b"))
    }

    @Test fun aMoveThatCannotBeStoredKeepsItWhereItWas() {
        val store = Store("a" to listOf(ScrapPage()), "b" to listOf(ScrapPage()))
        now { store.controller.storeQuote("a", quote) }
        store.broken = true
        assertFailsWith<IllegalStateException> { now { store.controller.moveQuote("a", "b", quote.id, madePage = false) } }
        assertEquals(1, store.quotes("a"))
        assertFalse(store.quotes("b") > 0)
    }

    @Test fun aQuoteIsTakenOffItsPageAloneAndPutBackAsItWas() {
        val pen = ScrapStroke("s", 3f, "#1E1D1B", listOf(80f to 500f, 90f to 700f))
        val pages = listOf(
            ScrapPage(items = listOf(text("a", 60f, 100f), quote.copy(y = 300f), text("b", 600f, 100f)), strokes = listOf(pen)),
            ScrapPage(items = listOf(quote.copy(id = "q-2")), template = "grid"),
        )
        val (left, taken) = pages.takingQuotes(setOf(quote.id, "q-2", "a"))
        // The words written by hand and in a box stay, and so does the page left bare.
        assertEquals(listOf("a", "b"), left[0].items.map { it.id })
        assertEquals(listOf(pen), left[0].strokes)
        assertEquals(2, left.size)
        assertEquals(2, taken.size)
        assertEquals(pages, left.withQuotesBack(taken))
        assertEquals(pages, pages.withQuotesBack(taken))
        assertEquals(pages, left.dropLast(1).withQuotesBack(taken))
        assertEquals(left, left.takingQuotes(setOf(quote.id)).first)
    }

    @Test fun quotesAreTakenFromAnOpenNotebookAndAClosedOneAndPutBack() {
        val with = listOf(ScrapPage(items = listOf(quote)))
        val store = Store("open" to with, "closed" to with)
        store.controller.open("open")
        for (id in listOf("open", "closed")) {
            var taken = emptyList<TakenQuote>()
            now { store.controller.takeQuotes(id, setOf(quote.id)) { taken = it } }
            assertEquals(0, store.quotes(id))
            now { store.controller.putQuotesBack(id, taken) }
            assertEquals(1, store.quotes(id))
        }
    }

    @Test fun aQuoteThatCouldNotBeTakenOutIsStillThere() {
        val store = Store("closed" to listOf(ScrapPage(items = listOf(quote))))
        store.broken = true
        var taken = emptyList<TakenQuote>()
        assertFailsWith<IllegalStateException> { now { store.controller.takeQuotes("closed", setOf(quote.id)) { taken = it } } }
        store.broken = false
        assertEquals(1, store.quotes("closed"))
        now { store.controller.putQuotesBack("closed", taken) }
        assertEquals(1, store.quotes("closed"))
    }
}
