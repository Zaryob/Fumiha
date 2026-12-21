package io.github.zaryob.fumiha.state

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class DemoTourTest {
    private val texts = DemoTourTexts(
        book = "The Way of the Birds",
        author = "Eleanor Hale",
        chapter = "The Ninth of March",
        chapterTwo = "The Noon Wind",
        pageOne = listOf("One.", "a |b| c.", "Three."),
        pageTwo = listOf("Four.", "d |e| f.", "Six."),
        spoken = listOf("d", "e", "f"),
        notebook = "Notebook",
        quote = "a b c",
        citation = "page 2",
        steps = (1..7).map { "Step $it" },
        showMe = "Show me",
        next = "Next",
        addBook = "Add a book",
    )

    private fun start() = DemoTour(demoTourState(texts))

    @Test
    fun theThingsTheReaderDoesByHandMoveTheCardOn() {
        var tour = start()
        tour = tour.dispatch("turn:1")
        assertEquals(0, tour.done)
        assertEquals(2, tour.state.i("r.page"))
        tour = tour.advance()
        assertEquals(1, tour.step)

        tour = tour.dispatch("step:r.f.size:2:12:36")
        assertEquals(1, tour.done)
        tour = tour.advance()

        tour = tour.dispatch("hl:fill")
        assertEquals(2, tour.done)
        tour = tour.advance()

        tour = tour.dispatch("tour:ink")
        assertEquals(3, tour.done)
        assertTrue(tour.inked)
        // The page keeps its words: the tour's writing never enters the reader's ink.
        assertTrue(tour.state.ink().isEmpty())
        tour = tour.advance()

        tour = tour.dispatch("set:r.split:text")
        assertEquals(4, tour.done)
        tour = tour.advance()

        // The listening step opens already showing itself: the second page, read without sound.
        assertEquals(5, tour.step)
        assertEquals(2, tour.state.i("r.page"))
        assertTrue(tour.state.b("r.tts"))
        assertEquals(-1, tour.done)
        tour = tour.advance()
        assertTrue(tour.finished)
    }

    @Test
    fun showMePlaysTheStepButLeavesTheCardWhereItIs() {
        var tour = start().show(demoTourShow(0))
        assertEquals(2, tour.state.i("r.page"))
        assertEquals(0, tour.step)
        assertEquals(-1, tour.done)

        tour = tour.advance().show(demoTourShow(1))
        assertEquals("look", tour.state.s("r.panel"))
        assertTrue(tour.state.b("r.menu"))
        assertNotEquals(tour.state.i("tour.size"), tour.state.i("r.f.size"))

        // The writing step's line is drawn on the tour's own glass, not into the page's ink.
        tour = start().copy(step = 3).show(demoTourShow(3))
        assertTrue(tour.state.ink().isEmpty())
    }

    @Test
    fun eachStepStartsOnACleanPage() {
        var tour = start().copy(step = 1)
        tour = tour.dispatch("set:r.menu:true").dispatch("panel:look").advance()
        assertEquals(2, tour.step)
        assertFalse(tour.state.b("r.menu"))
        assertEquals("", tour.state.s("r.panel"))

        tour = tour.dispatch("sel:bar").dispatch("hl:fill").advance()
        assertEquals(3, tour.step)
        assertEquals("", tour.state.s("r.sel"))
        // The mark the reader made stays on the page.
        assertTrue(tour.state.s("r.hl").isNotEmpty())

        tour = tour.copy(step = 4).dispatch("set:r.split:text").advance()
        assertEquals(5, tour.step)
        assertEquals("", tour.state.s("r.split"))
    }

    @Test
    fun theSampleBookIsSetWithThePersonsReadingSettingsWithoutTouchingThem() {
        val app = initialCatalogState().update(
            "r.f.size" to 24, "r.f.family" to "sans", "r.a.align" to "left", "r.a.hyph" to true,
        )
        val before = app.fields
        val tour = DemoTour(demoTourState(texts, app))
        assertEquals(24, tour.state.i("r.f.size"))
        assertEquals("sans", tour.state.s("r.f.family"))
        assertEquals("left", tour.state.s("r.a.align"))
        assertTrue(tour.state.b("r.a.hyph"))
        // A size changed in the tour stays in the tour.
        val larger = tour.dispatch("step:r.f.size:2:12:36")
        assertEquals(26, larger.state.i("r.f.size"))
        assertEquals(before, app.fields)
        assertEquals(24, app.i("r.f.size"))
    }

    @Test
    fun closingWorksOnEveryStep() {
        for (step in 0..DEMO_TOUR_END) {
            val tour = start().copy(step = step).dispatch("tour:close")
            assertTrue(tour.closed)
            assertFalse(tour.addBook)
        }
    }

    @Test
    fun everyStepCanBePassedWithNext() {
        var tour = start()
        repeat(DEMO_TOUR_END) { tour = tour.dispatch("tour:next") }
        assertTrue(tour.finished)
        // Next on the last card leaves it on the last card.
        assertEquals(DEMO_TOUR_END, tour.dispatch("tour:next").step)
    }

    @Test
    fun theTourCannotReachTheAppsStateOrItsStore() {
        val host = initialCatalogState()
        val before = host.copy()
        var hostCalls = 0
        // The tour's dispatcher takes no host state and no host dispatch: this is every action it
        // can ever answer, and the app's state is not among them.
        val hostDispatch: (String) -> Unit = { hostCalls++ }
        var tour = start()
        var guard = 0
        while (!tour.finished && guard++ < 20) {
            tour = tour.show(demoTourShow(tour.step)).advance()
        }
        tour.dispatch("turn:1")
        tour.dispatch("step:r.f.size:2:12:36")
        tour.dispatch("hl:fill")
        tour.dispatch("tour:ink")
        tour.dispatch("set:r.split:text")
        tour.dispatch("set:r.tts:true")
        tour.dispatch("tour:close")
        assertEquals(0, hostCalls)
        assertEquals(before, host)
        assertEquals(before.fields, host.fields)
        hostDispatch("nothing")
        assertEquals(1, hostCalls)
    }

    @Test
    fun theNotebookAlreadyHoldsTheSentenceForTheNotebookStep() {
        val state = demoTourState(texts)
        val notebook = state.studyNotebooks().single()
        val entry = state.studyEntries().single()
        assertEquals(notebook.id, entry.noteId)
        assertEquals(texts.quote, entry.quote)
        assertEquals(2, entry.page)
    }
}
