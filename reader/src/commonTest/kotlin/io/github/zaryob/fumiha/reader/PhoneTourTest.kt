package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.state.DemoTourTexts
import io.github.zaryob.fumiha.data.SampleMark
import io.github.zaryob.fumiha.state.demoTourState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PhoneTourTest {
    private val texts = DemoTourTexts(
        book = "Book", author = "Author", chapter = "One", chapterTwo = "Two",
        pageOne = listOf("a |b| c."), pageTwo = listOf("d |e| f."), spoken = listOf("d"),
        notebook = "Notebook", quote = "b", citation = "p. 1", steps = List(7) { "" }, showMe = "", next = "", addBook = "",
    )

    private fun at(step: PhoneTourStep): PhoneTour {
        var tour = PhoneTour(demoTourState(texts))
        while (tour.step != step) tour = tour.dispatch("tour:next")
        return tour
    }

    @Test fun turningThePageStaysOnTheFirstStep() {
        val tour = at(PhoneTourStep.Turn).dispatch("turn:1")
        assertEquals(2, tour.state.i("r.page"))
        assertEquals(PhoneTourStep.Turn, tour.step)
        // The menu is the next step's: a touch in the middle of the page does not open it yet.
        assertFalse(tour.dispatch("zact:menu").state.b("r.menu"))
    }

    @Test fun onlyAPageTurnedOnTheFirstStepSendsTheTourOn() {
        val first = at(PhoneTourStep.Turn)
        assertEquals(0, first.dispatch("turn:-1").turns)
        assertEquals(2, first.dispatch("turn:1").dispatch("turn:-1").turns)
        assertEquals(0, at(PhoneTourStep.Menu).dispatch("turn:1").turns)
    }

    @Test fun theSampleBookHasTheMarkWhereItWasMade() {
        val words = SampleTexts("en", noted = "Second", note = "N", onlyNotebook = "A", notebook = "B", place = "Page 1")
        val book = texts.copy(pageOne = listOf("|First.| Second."), pageTwo = listOf("Then |third.|"))
        assertNull(at(PhoneTourStep.Turn).dispatch("tour:close").sample(book, words))
        val plain = assertNotNull(at(PhoneTourStep.Menu).dispatch("tour:close").sample(book, words))
        assertEquals("First.", plain.marked.words)
        assertNull(plain.mark)
        val made = at(PhoneTourStep.Mark).dispatch("turn:1").dispatch("sel:bar").dispatch("set:r.hlc:3").dispatch("markSelection:underline")
        val kept = assertNotNull(made.dispatch("turn:-1").dispatch("tour:close").sample(book, words))
        assertEquals("third." to 2, kept.marked.words to kept.marked.chapter)
        assertEquals(SampleMark("underline", 3), kept.mark)
        assertEquals("Second", kept.noted.words)
    }

    @Test fun openingTheMenuIsAnswered() {
        val tour = at(PhoneTourStep.Menu).dispatch("zact:menu")
        assertTrue(tour.state.b("r.menu"))
        assertTrue(tour.done)
        // Shut again, it has still been done; the next step starts without it.
        assertTrue(tour.dispatch("zact:menu").done)
        val next = tour.dispatch("tour:next")
        assertEquals(PhoneTourStep.Mark, next.step)
        assertFalse(next.state.b("r.menu"))
        assertFalse(next.done)
    }

    @Test fun aHeldSentenceIsMarkedAndTheMarkStays() {
        val held = at(PhoneTourStep.Mark).dispatch("sel:bar")
        assertEquals("bar", held.state.s("r.sel"))
        assertFalse(held.done)
        assertEquals("", held.dispatch("dismissTool").state.s("r.sel"))
        val marked = held.dispatch("set:r.hlc:2").dispatch("markSelection:highlight")
        assertTrue(marked.done)
        assertEquals("", marked.state.s("r.sel"))
        assertEquals(2, marked.state.i("r.hlc"))
        assertEquals("highlight", marked.dispatch("tour:next").state.s("r.hl"))
    }

    @Test fun nothingIsMarkedBeforeASentenceIsHeld() {
        val tour = at(PhoneTourStep.Mark)
        assertEquals(tour, tour.dispatch("markSelection:highlight"))
        assertEquals("", at(PhoneTourStep.Turn).dispatch("sel:bar").state.s("r.sel"))
    }

    @Test fun whatBelongsToThePersonsBooksIsNotAnswered() {
        val tour = at(PhoneTourStep.Menu).dispatch("zact:menu")
        for (action in listOf("lib", "notebookOpen", "readerIndex:toc", "tts", "panel:more", "pen:on", "dictionary")) {
            assertEquals(tour, tour.dispatch(action), action)
        }
        assertEquals("look", tour.dispatch("panel:look").state.s("r.panel"))
    }

    @Test fun theLastStepEndsTheTourOrAddsABook() {
        val last = at(PhoneTourStep.Write)
        assertEquals(last, last.dispatch("tour:next"))
        assertTrue(last.dispatch("tour:close").closed)
        assertFalse(last.dispatch("tour:close").addBook)
        assertTrue(last.dispatch("tour:addbook").addBook)
    }
}
