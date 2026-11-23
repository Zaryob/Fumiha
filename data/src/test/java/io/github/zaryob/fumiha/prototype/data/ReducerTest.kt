package io.github.zaryob.fumiha.prototype.data

import io.github.zaryob.fumiha.prototype.engine.DemoDocument
import io.github.zaryob.fumiha.prototype.engine.FakeDocumentEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReducerTest {
    @Test fun backClosesOneReaderLayerAtATime() {
        var state = reader(mapOf("sel" to "note", "pen" to mapOf("on" to true), "panel" to "toc", "menu" to true))
        state = reduce(state, "back")
        assertNull(state.value("r.sel"))
        assertTrue(state.b("r.pen.on"))
        state = reduce(state, "back")
        assertFalse(state.b("r.pen.on"))
        assertEquals("toc", state.s("r.panel"))
        state = reduce(state, "back")
        assertNull(state.value("r.panel"))
        assertTrue(state.b("r.menu"))
        state = reduce(state, "back")
        assertFalse(state.b("r.menu"))
        assertEquals("reader", state.s("screen"))
        assertEquals("library", reduce(state, "back").s("screen"))
    }

    @Test fun queriesKeepLiteralNumbersAndColons() {
        val state = reduce(reader(emptyMap()), "set:q.text:12:30")
        assertEquals("12:30", state.s("q.text"))
        assertEquals("0042", reduce(state, "set:q.text:0042").s("q.text"))
    }

    @Test fun liveReaderReturnsToItsSearch() {
        val reading = initialCatalogState().reduce("go:search").reduce("set:q.tab:notes")
            .reduce("set:q.text:Field notes").reduce("open:42")
        val search = reading.reduce("back")
        assertEquals("search", search.s("screen"))
        assertEquals("notes", search.s("q.tab"))
        assertEquals("Field notes", search.s("q.text"))
        assertEquals("library", search.reduce("back").s("screen"))
    }

    @Test fun readerQuickToolsMoveInOrderAndReset() {
        val start = initialCatalogState()
        val changed = start.reduce("qbt:next").reduce("qbm:find:-1")
        assertEquals(listOf("find", "bm", "pen", "eraser", "zoomreset", "next"), changed.strings("r.qb"))
        assertEquals(changed.strings("r.qb"), changed.reduce("qbm:find:-1").strings("r.qb"))
        assertEquals(start.strings("r.qb"), changed.reduce("qbreset").strings("r.qb"))
    }

    @Test fun inkIsScopedToBookAndPage() {
        val first = reduce(reader(mapOf("book" to 0, "page" to 8)), "ink:3:#000:1,2 3,4")
        val second = reduce(first, "turn:1")
        assertEquals(emptyList<DemoStroke>(), second.ink())
        val previous = reduce(second, "turn:-1")
        assertEquals(listOf(DemoStroke(3f, "#000", "1,2 3,4")), previous.ink())
        assertEquals(emptyList<DemoStroke>(), reduce(previous, "eraseink:0").ink())
    }

    private fun reader(fields: Map<String, Any?>): UiState {
        val data = mapOf("screen" to "reader", "r" to fields)
        return UiState(
            data,
            Fixture(data, emptyList(), emptyList(), emptyList(), FakeDocumentEngine(DemoDocument(312, emptyList(), emptyList()))),
            emptyList(),
        )
    }

    private fun reduce(state: UiState, action: String) = Reducer(state).dispatch(action)
}
