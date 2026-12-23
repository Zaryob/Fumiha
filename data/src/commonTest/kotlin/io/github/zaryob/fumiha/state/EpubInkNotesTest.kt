package io.github.zaryob.fumiha.state

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** How strokes just written become notes, wait for their text, and are told which letter they stand by. */
class EpubInkNotesTest {
    private val page = InkNotePage(layout = 7, file = "c2.xhtml", place = "here", screen = 2, viewWidth = 1860f, viewHeight = 2370f)

    private fun stroke(id: String, left: Float, top: Float, at: Long, width: Float = 45f, height: Float = 40f) =
        WrittenInk(id, left, top, left + width, top + height, at)

    private fun EpubInkNotes.ask(at: InkNotePage = page) = toAsk(at.layout, at.file, at.screen!!)

    /** The notes [strokes] make up, by the names of their strokes. */
    private fun notesOf(vararg strokes: WrittenInk): List<Set<String>> {
        val notes = EpubInkNotes()
        strokes.forEach { notes.add(it, page) }
        return notes.ask().map { assertNotNull(notes.answered(it, "a")).ids }
    }

    @Test fun strokesCloseInTimeAndPlaceAreOneNote() {
        assertEquals(
            listOf(setOf("a", "b", "c")),
            notesOf(stroke("a", 440f, 660f, 1_000), stroke("b", 490f, 660f, 1_600), stroke("c", 535f, 660f, 2_300)),
        )
    }

    @Test fun aPauseOrAnotherPlaceBeginsAnotherNote() {
        val first = stroke("a", 440f, 660f, 1_000)
        assertEquals(listOf(setOf("a"), setOf("b")), notesOf(first, stroke("b", 490f, 660f, 1_001 + EPUB_INK_NOTE_GAP_MS)))
        assertEquals(listOf(setOf("a"), setOf("b")), notesOf(first, stroke("b", 490f, 900f, 1_500)))
    }

    @Test fun aPageWrittenFullIsNotOneNote() {
        // Twelve lines of three words, 60 apart, without a pause.
        val strokes = (0 until 36).map { stroke("s$it", 100f + it % 3 * 60f, 100f + it / 3 * 60f, it * 400L) }
        val notes = notesOf(*strokes.toTypedArray())
        assertTrue(notes.size in 3..6, "was ${notes.size}")
        assertEquals(36, notes.sumOf { it.size })
        // No line is broken between two notes.
        for (line in 0 until 12) assertEquals(1, notes.count { note -> (0..2).any { "s${line * 3 + it}" in note } })
        // What is written inside a large loop belongs to it.
        assertEquals(1, notesOf(stroke("loop", 100f, 100f, 0, 400f, 500f), stroke("in", 200f, 300f, 900)).size)
    }

    @Test fun aStrokeWrittenWhileThePageIsAskedGetsTheSameAnchor() {
        val notes = EpubInkNotes()
        notes.add(stroke("a", 440f, 660f, 1_000), page)
        val asked = notes.ask().single()
        notes.add(stroke("b", 490f, 660f, 1_500), page)
        // The question is under way; it is not put again.
        assertTrue(notes.ask().isEmpty())
        assertEquals(InkNoteAnchor(setOf("a", "b"), "a", "anchor"), notes.answered(asked, "anchor"))
        assertFalse(notes.waiting)
        // One that follows later has nothing to ask.
        notes.add(stroke("c", 535f, 660f, 2_000), page)
        assertTrue(notes.waiting)
        assertTrue(notes.ask().isEmpty())
        assertEquals(listOf(InkNoteAnchor(setOf("c"), "a", "anchor")), notes.takeAnchored())
        assertTrue(notes.takeAnchored().isEmpty())
    }

    @Test fun anAnswerIsHandedOutAfterTheBookIsClosed() {
        val notes = EpubInkNotes()
        notes.add(stroke("a", 440f, 660f, 1_000), page)
        val asked = notes.ask().single()
        notes.clear()
        assertEquals(setOf("a"), notes.answered(asked, "anchor")?.ids)
    }

    @Test fun aNoteWaitsForItsOwnPage() {
        val notes = EpubInkNotes()
        notes.add(stroke("a", 440f, 660f, 1_000), page)
        assertTrue(notes.toAsk(7, "c2.xhtml", 3).isEmpty())
        assertTrue(notes.toAsk(8, "c2.xhtml", 2).isEmpty())
        assertTrue(notes.toAsk(7, "c3.xhtml", 2).isEmpty())
        // The next page's stroke is a note of its own, however soon it is written.
        notes.add(stroke("b", 445f, 660f, 1_200), page.copy(place = "next", screen = 3))
        assertEquals(listOf("a"), notes.ask().map { it.group })
        assertEquals(listOf("b"), notes.toAsk(7, "c2.xhtml", 3).map { it.group })
    }

    @Test fun aNoteWrittenBeforeThePageSaidItsScreenLearnsIt() {
        val notes = EpubInkNotes()
        notes.add(stroke("a", 440f, 660f, 1_000), page.copy(screen = null))
        notes.add(stroke("b", 440f, 100f, 1_100), page.copy(place = null, screen = null))
        assertTrue(notes.ask().isEmpty())
        notes.shown("c2.xhtml", "elsewhere", 5)
        assertEquals(listOf("b"), notes.toAsk(7, "c2.xhtml", 5).map { it.group })
        notes.shown("c2.xhtml", "here", 2)
        assertEquals(listOf("a"), notes.ask().map { it.group })
        // A turn that did not come leaves its page unknown for good.
        notes.add(stroke("c", 440f, 900f, 2_000), page.copy(place = null, screen = null))
        notes.forgetUnplaced()
        notes.shown("c2.xhtml", "here", 2)
        assertTrue(notes.ask().isEmpty())
    }

    @Test fun aPageThatDoesNotAnswerIsAskedAgainButNotForEver() {
        val notes = EpubInkNotes()
        notes.add(stroke("a", 440f, 660f, 1_000), page)
        repeat(3) { notes.unanswered(notes.ask().single()) }
        assertTrue(notes.ask().isEmpty())
        assertFalse(notes.waiting)
        // A page with no text by the note has answered.
        notes.add(stroke("b", 440f, 660f, 9_000), page)
        assertNull(notes.answered(notes.ask().single(), null))
        assertFalse(notes.waiting)
    }

    @Test fun anAnchorReachesAStrokeThatIsOnlyInTheStepsToBringAgain() {
        val ink = DemoStroke(3f, "#1E1D1B", "1,1 2,2", "pen").inkFields() + (INK_ID to "a")
        val history = io.github.zaryob.fumiha.ink.InkEditHistory<Any?>()
        history.record(emptyList())
        val undone = assertNotNull(history.undo(listOf(ink)))
        val moved = assertNotNull(history.rewritten { withInkAnchors(it, listOf(InkNoteAnchor(setOf("a"), "a", "anchor"))) })
        assertEquals("anchor", inkAnchorFields(moved.redo(undone)?.single())[INK_ANCHOR])
        // A list without the stroke is the same list.
        val other = listOf<Any?>(DemoStroke(3f, "#1E1D1B", "1,1 2,2", "pen").inkFields())
        assertSame(other, withInkAnchors(other, listOf(InkNoteAnchor(setOf("a"), "a", "anchor"))))
    }

    // Two lines of a view 930 by 1185: letters 8 wide and 19 high, 26 from line to line, column from 185 to 745.
    private val upper = "Sabah limanın üstünde ince bir sis vardı ve kâğıda"
    private val lower = "baktı sonra kapıyı açtı"

    private fun line(from: Int, text: String, top: Float, more: String = " ve sonra gitti ama") = EpubInkLine(
        from, 185f, 745f,
        text.mapIndexed { index, c -> if (c == ' ') null else EpubInkLetter(185f + index * 8f, top, 8f, 19f, 16f) }, text + more,
    )

    private val lines = EpubInkLines(1, 930f, 1185f, listOf(line(100, upper, 400f, " $lower ve sonra"), line(151, lower, 426f)))

    /** A note whose box has these edges in the page's own units. */
    private fun box(left: Float, top: Float, right: Float, bottom: Float) =
        InkNoteBox(left / 930f * 1000f, top / 1185f * 1333f, right / 930f * 1000f, bottom / 1185f * 1333f, 0)

    private fun anchor(left: Float, top: Float, right: Float, bottom: Float, among: EpubInkLines = lines) =
        assertNotNull(epubInkAnchorOf(among, "c2.xhtml", box(left, top, right, bottom)))

    private val kagida = upper.indexOf("kâğıda")
    private val wordLeft = 185f + kagida * 8f

    @Test fun aNoteOverAWordStandsByThatWordNotByTheLinesHead() {
        val over = anchor(wordLeft - 2f, 395f, wordLeft + 50f, 424f)
        assertEquals(100 + kagida, over.index)
        assertEquals("kâğıda baktı son", over.snippet)
        assertEquals("", over.margin)
        assertTrue(abs(over.x - wordLeft) < 0.1f)
        // From the middle of the word on, it is the letter there.
        assertEquals(100 + kagida + 3, anchor(wordLeft + 23f, 395f, wordLeft + 50f, 424f).index)
    }

    @Test fun anUnderlineStandsByTheLineOverIt() {
        assertEquals(100 + kagida, anchor(wordLeft, 421f, wordLeft + 48f, 422f).index)
        // Drawn a little low, it already touches the line under it.
        assertEquals(100 + kagida, anchor(wordLeft, 427f, wordLeft + 48f, 429f).index)
        // Drawn through the letters it is their line's as well.
        assertEquals(100 + kagida, anchor(wordLeft, 410f, wordLeft + 48f, 411f).index)
        assertEquals(151 + 6, anchor(185f + 48f, 447f, 185f + 90f, 448f).index)
    }

    @Test fun aLoopRoundAWordIsNotTheWordsBeforeIt() {
        // It reaches over the end of the word before.
        val before = upper.indexOf("vardı")
        val left = 185f + before * 8f
        assertEquals(100 + before, anchor(left - 13f, 392f, left + 46f, 428f).index)
    }

    @Test fun aNotePastTheEndOfAShortLineStandsByItsLastLetter() {
        val only = EpubInkLines(1, 930f, 1185f, listOf(line(151, lower, 426f)))
        assertEquals(151 + lower.length - 1, anchor(500f, 425f, 560f, 450f, only).index)
    }

    @Test fun aNoteOverSeveralLinesStandsByTheFirst() {
        assertEquals(100, anchor(180f, 398f, 700f, 446f).index)
    }

    @Test fun aMarginNoteStandsByTheHeadOfTheNearestLine() {
        val left = anchor(60f, 424f, 150f, 450f)
        assertEquals("l", left.margin)
        assertEquals(151, left.index)
        assertTrue(abs(left.marginEm - (60f - 185f) / 16f) < 0.01f)
        val right = anchor(790f, 398f, 880f, 420f)
        assertEquals("r", right.margin)
        assertEquals(100, right.index)
        assertTrue(abs(right.marginEm - (790f - 745f) / 16f) < 0.01f)
    }

    @Test fun aSnippetNeverHoldsHalfALetter() {
        val text = "123456789012345\uD83D\uDE00 son"
        assertEquals("123456789012345", inkSnippet(text, 0))
        assertEquals("23456789012345\uD83D\uDE00", inkSnippet(text, 1))
        assertEquals("son", inkSnippet(text, 18))
    }

    @Test fun thePagesAnswerIsReadLineByLine() {
        val one = "ok\n1\n930\n1185\n100,185,745\n185,400,8,19,16;-;201,400,8,19,16\na b ve"
        val both = parseEpubInkLines("$one\u000cnone")
        assertEquals(2, both.size)
        assertNull(both[1])
        val read = assertNotNull(both[0])
        assertEquals(1, read.screen)
        assertEquals(EpubInkLetter(201f, 400f, 8f, 19f, 16f), read.lines.single().letters[2])
        assertNull(read.lines.single().letters[1])
        assertEquals("a b ve", read.lines.single().text)
        assertTrue(parseEpubInkLines(null).isEmpty())
        assertNull(parseEpubInkLines(one.replace("ok\n1", "ok\n-1")).single())
        assertNull(parseEpubInkLines("$one\nx").single())
    }

    private fun plain(pts: String): Map<String, Any> = DemoStroke(3f, "#1E1D1B", pts, "pen").inkFields()

    @Test fun theEraserTakesTheStrokesItTouchedThoughTheListsChanged() {
        val carried = listOf(plain("1,1 2,2") + (INK_ID to "x"))
        val own = listOf(plain("3,3 4,4"), plain("5,5 6,6") + (INK_ID to "b"))
        assertEquals(ErasedInk(listOf("x"), listOf("0", "#b")), erasedInk(listOf(0, 1, 2), carried, own, own))
        // Told their text meanwhile, they are the same strokes.
        val told = withInkAnchor(own, setOf("b"), "b", "anchor")
        assertEquals(listOf("0", "#b"), erasedInk(listOf(1, 2), carried, own, told).own)
        // A sync put a stroke before them: the one without a name can no longer be told.
        val synced = listOf(plain("9,9 8,8")) + own
        assertEquals(ErasedInk(emptyList(), listOf("#b")), erasedInk(listOf(1, 2), carried, own, synced))
    }

    @Test fun strokesAreErasedByNameWhereverTheyAreInTheList() {
        val sheet = 5
        val ink = listOf(plain("1,1 2,2"), plain("3,3 4,4"), plain("5,5 6,6") + (INK_ID to "b"))
        val state = initialCatalogState().update("r.book" to 3, "r.page" to sheet, inkPath(3, sheet) to ink)
        assertEquals(listOf<Any?>(ink[1]), state.reduce("eraseInkBatch:page:0,#b").list(inkPath(3, sheet)))
        assertEquals<List<Any?>>(ink, state.reduce("eraseInkBatch:page:#nobody").list(inkPath(3, sheet)))
    }

    @Test fun aFillTakesTheNoteOfItsOutlineAndTypedTextKeepsItsOwn() {
        var count = 0
        val newId = { "n${count++}" }
        val outline = DemoStroke(3f, "#1E1D1B", "10,10 90,10 90,90 10,90 10,10", "shapes").inkFields() +
            mapOf(INK_ID to "o", INK_GROUP to "o", INK_ANCHOR to "anchor")
        val fill = DemoStroke(2f, "#1E1D1B", "10,10 90,10 90,90 10,90 10,10", "fill").inkFields()
        val filled = nameNewInk(listOf(outline), listOf(outline, fill), newId)
        assertSame<Any?>(outline, filled[0])
        assertEquals(mapOf(INK_ID to "n0", INK_GROUP to "o", INK_ANCHOR to "anchor"), inkAnchorFields(filled[1]))

        val typed = DemoStroke(16f, "#1E1D1B", "200,200", "textbox", text = "bir").inkFields()
        val named = nameNewInk(listOf(outline), listOf(outline, typed), newId)
        assertEquals(mapOf(INK_ID to "n1"), inkAnchorFields(named[1]))
        val told = withInkAnchor(named, setOf("n1"), "n1", "text")
        val edited = nameNewInk(told, listOf(outline, typed + ("text" to "iki")), newId)
        assertEquals(mapOf(INK_ID to "n1", INK_GROUP to "n1", INK_ANCHOR to "text"), inkAnchorFields(edited[1]))
        assertEquals("iki", (edited[1] as Map<*, *>)["text"])
    }
}
