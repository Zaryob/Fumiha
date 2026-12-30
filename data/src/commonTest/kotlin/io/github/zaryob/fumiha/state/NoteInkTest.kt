package io.github.zaryob.fumiha.state

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NoteInkTest {
    /** A phone's card: 320 dp wide, its known pad 176 dp high and the tall one 440. */
    private val plain = 320f / 176f
    private val tall = 320f / 440f
    /** A tablet's card, 600 dp wide. */
    private val tablet = 600f / 176f

    private val open = initialCatalogState().update("screen" to "reader", "r.tool.mode" to "annotationNote", "r.pen.scribbleErase" to false)
    private val old = listOf(
        mapOf("w" to 3.0, "c" to "#1E1D1B", "pts" to "11,22,500 33,1300,612,-3,14", "paperAspect" to plain.toDouble()),
        mapOf("w" to 5.0, "c" to "#B84336", "pts" to "900,40 990,1290", "paperAspect" to plain.toDouble()),
    )
    private fun UiState.write(points: String, pad: Float = tall, card: Float = plain) = reduce("noteInk:3:#1E1D1B:$points:$pad:$card")
    private fun UiState.note() = list("r.tool.ink")
    private fun points(strokes: List<Any?>) = strokes.map { (it as Map<*, *>)["pts"] }

    /** Where a stroke's points stand, in widths of the card the note was written on. */
    private fun places(strokes: List<DemoStroke>) = strokes.map { stroke ->
        parseStrokePoints(stroke.pts).map { (x, y) -> x / READER_INK_WIDTH to y / READER_INK_HEIGHT / stroke.paperAspect }
    }
    private fun assertSamePlaces(expected: List<List<Pair<Float, Float>>>, actual: List<List<Pair<Float, Float>>>, scale: Float = 1f) {
        assertEquals(expected.map { it.size }, actual.map { it.size })
        expected.flatten().zip(actual.flatten()) { a, b ->
            assertTrue(abs(a.first * scale - b.first) < 0.002f && abs(a.second * scale - b.second) < 0.002f, "$a at $scale is not $b")
        }
    }

    @Test
    fun `a note that keeps inside the known pad is saved as it always was`() {
        assertEquals(old, openedNoteInk(old))
        assertEquals(old, keptNoteInk(old))
        val state = open.update("r.tool.ink" to old)
        assertEquals(points(old), state.noteCardInk().map { it.pts })
        // The upper 176 of the tall pad's 440 dp are the known pad.
        val written = state.write("100,200 200,400").note()
        assertEquals(old, written.take(2))
        assertEquals("100,500 200,1000", points(written).last())
        assertEquals(written, keptNoteInk(written))
        assertFalse((written.last() as Map<*, *>).containsKey(NOTE_BOX))
    }

    @Test
    fun `an old note lies at the top of the taller pad in its own proportions`() {
        val place = placeNoteInk(old, tall, plain)
        assertEquals(1f, place.share)
        assertEquals(plain, place.aspect)
        assertEquals(1f, place.ink)
        assertTrue(placeNoteInk(old, plain, plain).asPad)
        // On a tablet's card it is as large as on the phone, and does not run to the card's right edge.
        assertEquals(320f / 600f, placeNoteInk(old, tablet, tablet).share, 0.001f)
        assertEquals(1f, placeNoteInk(old, tablet, tablet).ink)
    }

    @Test
    fun `writing under an old note leaves its points alone through saving and opening`() {
        val before = places(open.update("r.tool.ink" to old).noteCardInk())
        val state = open.update("r.tool.ink" to old).write("100,900 500,1200")
        assertEquals(points(old), points(state.note()).take(2))
        assertSamePlaces(before, places(state.noteCardInk()).take(2))
        val last = places(state.noteCardInk()).last()
        assertSamePlaces(listOf(listOf(0.1f to 900f / 1333f / tall, 0.5f to 1200f / 1333f / tall)), listOf(last))

        val saved = keptNoteInk(state.note())
        val opened = openedNoteInk(saved)
        assertEquals(state.note(), opened)
        assertEquals(points(old), points(opened).take(2))
        assertEquals(1, state.noteCardInk().map { it.paperAspect }.toSet().size)
    }

    @Test
    fun `an older version reads a tall note smaller and whole`() {
        val state = open.update("r.tool.ink" to old).write("100,900 990,1330")
        val whole = state.noteCardInk()
        // What it does not know it leaves out.
        val seen = flatNoteInk(keptNoteInk(state.note()).map { (it as Map<*, *>) - NOTE_OWN })
        assertTrue(seen.all { it.paperAspect == plain })
        assertTrue(seen.flatMap { parseStrokePoints(it.pts) }.all { (x, y) -> x in 0f..1000f && y in 0f..1333f })
        val scale = whole.first().paperAspect / plain
        assertTrue(scale < 1f)
        assertSamePlaces(places(whole), places(seen), scale)
        assertEquals(whole.first().w * scale, seen.first().w, 0.001f)
    }

    @Test
    fun `what an older version changed is the note from then on`() {
        val saved = keptNoteInk(open.write("100,900 500,1200").note())
        val changed = saved.map { (it as Map<*, *>) - NOTE_OWN } + old[1]
        assertEquals<List<Any?>>(changed, openedNoteInk(changed))
        val half = saved + old[1]
        assertTrue(openedNoteInk(half).none { (it as Map<*, *>).containsKey(NOTE_OWN) })
        assertEquals(points(half), points(openedNoteInk(half)))
    }

    @Test
    fun `a phone's tall note written on at a tablet keeps every point`() {
        val phone = open.write("100,200 200,400").write("100,900 500,1200")
        val before = places(phone.noteCardInk())
        // Beside the phone's note, where only the tablet's card has room.
        val both = phone.write("900,100 950,1200", tablet, tablet)
        assertEquals(points(phone.note()), points(both.note()).take(2))
        val share = placeNoteInk(phone.note(), tablet, tablet).share
        assertSamePlaces(before, places(both.noteCardInk()).take(2), share)
        assertEquals(both.note(), openedNoteInk(keptNoteInk(both.note())))
        assertEquals(phone.note(), both.reduce("noteUndoInk").note())
    }

    @Test
    fun `the eraser takes the stroke under it in a note of several boxes`() {
        val state = open.update("r.tool.ink" to old).write("100,900 500,900")
        val under = state.reduce("noteErase:stroke:18:300,850 300,950:$tall:$plain").note()
        assertEquals(points(old), points(under))
        // The second old stroke runs down the right side of the upper 176 dp.
        val upper = state.reduce("noteErase:stroke:18:900,250 990,250:$tall:$plain").note()
        assertEquals(listOf(points(state.note())[0], points(state.note())[2]), points(upper))
        val rubbed = state.reduce("noteErase:partial:18:300,850 300,950:$tall:$plain").note()
        assertEquals(points(old), points(rubbed).take(2))
        assertEquals(4, rubbed.size)
        assertTrue(rubbed.all { (it as Map<*, *>)[NOTE_BOX] != null })
        assertEquals(state.note(), state.reduce("noteErase:partial:18:700,1300:$tall:$plain").note())
    }

    @Test
    fun `a note keeps the pen each stroke was written with`() {
        val state = open.reduce("noteInk:5:#B84336:100,200 200,400:$tall:$plain:brush")
        assertEquals("brush", (state.note().single() as Map<*, *>)["kind"])
        assertEquals("brush", state.noteCardInk().single().kind)
        // Saved and opened again, the pen is still there.
        val saved = keptNoteInk(state.note())
        assertEquals("brush", (saved.single() as Map<*, *>)["kind"])
        assertEquals("brush", flatNoteInk(openedNoteInk(saved)).single().kind)
        // A tool that is not a pen, and a note of an older version, carry none.
        assertFalse((open.reduce("noteInk:5:#B84336:100,200 200,400:$tall:$plain:eraser").note().single() as Map<*, *>).containsKey("kind"))
        assertTrue(old.none { (it as Map<*, *>).containsKey("kind") })
        assertEquals("", flatNoteInk(openedNoteInk(old)).first().kind)
    }

    @Test
    fun `strokes of an old note saved from cards of two widths stay where they were`() {
        val mixed = listOf(old[0], old[1] + ("paperAspect" to tablet.toDouble()))
        val state = open.update("r.tool.ink" to mixed)
        assertEquals(points(mixed), state.noteCardInk().map { it.pts })
        // Both were shown in one box, that of the first, and are still.
        val grown = state.write("100,900 500,1200")
        val at = places(grown.noteCardInk())[1]
        assertSamePlaces(listOf(listOf(0.9f to 40f / 1333f / plain, 0.99f to 1290f / 1333f / plain)), listOf(at))
    }
}
