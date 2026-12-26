package io.github.zaryob.fumiha.state

import io.github.zaryob.fumiha.engine.DocumentChapter
import io.github.zaryob.fumiha.engine.DocumentTimeline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteFilterTest {
    private val book = DocumentTimeline(
        pages = 12,
        chapters = listOf(DocumentChapter("The Ninth of March", 1), DocumentChapter("The Letter", 4), DocumentChapter("South of the Flats", 7)),
        passages = emptyList(),
    )
    private val marks = listOf(
        ReaderResult(id = "a", text = "the sky", page = 1, style = "highlight", colorIndex = 0),
        ReaderResult(id = "b", text = "a letter", page = 4, style = "highlight", colorIndex = 1, note = "from far away"),
        ReaderResult(id = "c", text = "two lines", page = 5, style = "underline"),
        ReaderResult(id = "d", text = "the map", page = 7, style = "highlight", colorIndex = 0),
    )
    private fun reading(vararg values: Pair<String, Any?>) = initialCatalogState().withDocument(book)
        .update("screen" to "reader", "r.book" to 1, "r.toc" to "notes", "r.page" to 5, "r.annotations" to marks,
            "r.notes.selected" to marks.map(ReaderResult::id), *values)

    @Test fun aFilterThatAsksNothingIsNotActiveAndPassesEveryNote() {
        val filter = reading().noteFilter()
        assertFalse(filter.active)
        assertEquals(setOf("a", "b", "c", "d"), reading().visibleSelectedNoteIds())
    }

    @Test fun aChosenChapterKeepsOnlyItsOwnNotes() {
        val letter = reading("r.notes.chapter" to "ch:1")
        assertEquals(1, letter.noteFilter().chapter)
        assertTrue(letter.noteFilter().active)
        assertEquals(setOf("b", "c"), letter.visibleSelectedNoteIds())
        assertEquals(setOf("d"), reading("r.notes.chapter" to "ch:2").visibleSelectedNoteIds())
    }

    @Test fun theChapterBeingReadIsStillAChoice() {
        // Page 5 lies in the second chapter.
        assertEquals(1, reading("r.notes.chapter" to "current").noteFilter().chapter)
        assertEquals(setOf("b", "c"), reading("r.notes.chapter" to "current").visibleSelectedNoteIds())
    }

    @Test fun aChapterTheBookDoesNotHavePassesNothing() {
        assertEquals(emptySet(), reading("r.notes.chapter" to "ch:9").visibleSelectedNoteIds())
        assertEquals(emptySet(), reading("r.notes.chapter" to "nowhere").visibleSelectedNoteIds())
        assertNull(reading("r.notes.chapter" to "all").noteFilter().chapter)
    }

    @Test fun chapterAndColourNarrowTogether() {
        assertEquals(setOf("a", "d"), reading("r.notes.color" to 0).visibleSelectedNoteIds())
        assertEquals(setOf("d"), reading("r.notes.color" to 0, "r.notes.chapter" to "ch:2").visibleSelectedNoteIds())
        assertEquals(emptySet(), reading("r.notes.color" to 1, "r.notes.chapter" to "ch:2").visibleSelectedNoteIds())
    }

    @Test fun aMarkWithWordsWrittenToItIsAKindOfItsOwn() {
        assertEquals(setOf("b"), reading("r.notes.type" to "note").visibleSelectedNoteIds())
        assertEquals(setOf("c"), reading("r.notes.type" to "underline").visibleSelectedNoteIds())
    }

    @Test fun choosingAChapterThroughTheReducerForgetsWhatWasChosenToDelete() {
        val narrowed = reading().reduce("set:r.notes.chapter:ch:1")
        assertEquals("ch:1", narrowed.s("r.notes.chapter"))
        assertTrue(narrowed.strings("r.notes.selected").isEmpty())
        assertFalse(narrowed.reduce("notesFilterReset").noteFilter().active)
    }

    @Test fun aBookWithoutChaptersHasNoChapterToNarrowTo() {
        val plain = initialCatalogState().update("r.notes.chapter" to "current")
        assertEquals(NoteFilter.NO_CHAPTER, plain.noteFilter().chapter)
        assertEquals(NoteFilter.NO_CHAPTER, plain.noteChapter(3))
    }

    @Test fun smallTypeIsJudgedByTheLineInTheMiddle() {
        val body = List(20) { 12f }
        // A page 600 wide shown 360 dp wide: a line 12 high stands 7.2 dp, which is small.
        assertTrue(pdfTypeIsSmall(body, dpPerUnit = 0.6f))
        // Shown one to one the same line stands 12 dp, still small; a quarter larger it is not.
        assertTrue(pdfTypeIsSmall(body, dpPerUnit = 1f))
        assertFalse(pdfTypeIsSmall(body, dpPerUnit = 1.25f))
        // A heading or two does not decide for the page, and a page of a few lines says nothing.
        assertTrue(pdfTypeIsSmall(body + listOf(40f, 40f), dpPerUnit = 0.6f))
        assertFalse(pdfTypeIsSmall(List(5) { 12f }, dpPerUnit = 0.6f))
        assertFalse(pdfTypeIsSmall(body, dpPerUnit = 0f))
    }

    @Test fun theOfferToReadAsTextIsWhatBackClosesBeforeThePageBeside() {
        val offered = initialCatalogState().update("screen" to "reader", "r.pdf.textOffer" to true, "r.split" to "translate")
        assertEquals(BackLayer.TextOffer, offered.backLayer())
        val closed = offered.reduce("back")
        assertFalse(closed.b("r.pdf.textOffer"))
        assertEquals(BackLayer.SidePage, closed.backLayer())
        assertFalse(offered.reduce("pdfTextOffer:close").b("r.pdf.textOffer"))
        // An open menu or a pen in hand goes first.
        assertEquals(BackLayer.Menu, offered.update("r.menu" to true).backLayer())
    }
}
