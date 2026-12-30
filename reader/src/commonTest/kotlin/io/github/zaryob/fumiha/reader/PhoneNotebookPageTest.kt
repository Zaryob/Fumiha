package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PhoneNotebookPageTest {
    private val run = PhonePageRun(listOf(464f, 464f, 464f), gap = 14f)

    @Test
    fun pagesLieOneUnderTheOther() {
        assertEquals(listOf(0f, 478f, 956f), run.tops)
        assertEquals(1420f, run.length)
        assertEquals(0..1, run.shown(0f, 740f))
        assertEquals(1..2, run.shown(500f, 1240f))
    }

    @Test
    fun everyPageHasItsTurnAsTheOneLookedAt() {
        val limit = run.length - 740f
        assertEquals(0, run.looked(0f, limit, 740f))
        assertEquals(1, run.looked(limit / 2, limit, 740f))
        assertEquals(2, run.looked(limit, limit, 740f))
        // Pages that all fit in sight are not scrolled, and the first stays the open one.
        assertEquals(0, run.looked(0f, 0f, 2000f))
    }

    @Test
    fun aPageMostlyInSightNeedNotMove() {
        assertTrue(run.seen(0, 0f, 740f) == 1f)
        assertTrue(run.seen(1, 0f, 740f) < 0.6f)
        // A page higher than the screen is wholly in sight when it fills it.
        assertEquals(1f, PhonePageRun(listOf(960f), 14f).seen(0, 300f, 360f))
    }

    @Test
    fun aScrollStaysOnThePagesAndMovesNoFurtherThanNeeded() {
        val scroll = PhonePageScroll().apply { limit = 680f }
        assertEquals(680f, scroll.by(900f))
        assertEquals(-680f, scroll.by(-900f))
        scroll.show(700f, 760f, 740f)
        assertEquals(20f, scroll.offset)
        scroll.show(100f, 160f, 740f)
        assertEquals(20f, scroll.offset)
    }

    @Test
    fun typingBeginsOnABareLineInSight() {
        val box = ScrapItem("t", "text", 60f, 60f, 500f, "words", h = 58f)
        assertEquals(60f, bareLine(ScrapPage(), 0f, 1333f))
        assertEquals(134f, bareLine(ScrapPage(items = listOf(box)), 0f, 1333f))
        // The top of the page is out of sight: the box goes where the reader looks.
        assertEquals(524f, bareLine(ScrapPage(items = listOf(box)), 500f, 1333f))
    }

    @Test
    fun selectedQuoteItemIdMatchesOnlyASingleSelectedQuote() {
        val quote = ScrapItem("q1", "quote", 60f, 60f, 400f, "quoted", bookTitle = "Book")
        val text = ScrapItem("t1", "text", 60f, 200f, 400f, "note")
        val items = listOf(quote, text)
        assertEquals("q1", selectedQuoteItemId(items, setOf("q1")))
        assertEquals(null, selectedQuoteItemId(items, setOf("t1")))
        assertEquals(null, selectedQuoteItemId(items, setOf("q1", "t1")))
        assertEquals(null, selectedQuoteItemId(items, emptySet()))
    }
}
