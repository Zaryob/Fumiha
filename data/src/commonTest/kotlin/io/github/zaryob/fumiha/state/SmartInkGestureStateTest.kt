package io.github.zaryob.fumiha.state

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The state glue around the ink gestures: scribble-erase on the split pane and the live note. */
class SmartInkGestureStateTest {
    private fun samplePolyline(vertices: List<Pair<Float, Float>>, stepsPerSeg: Int = 5): List<Pair<Float, Float>> {
        val out = ArrayList<Pair<Float, Float>>()
        for (i in 0 until vertices.lastIndex) {
            val (x0, y0) = vertices[i]
            val (x1, y1) = vertices[i + 1]
            for (s in 0 until stepsPerSeg) {
                val t = s.toFloat() / stepsPerSeg
                out += (x0 + (x1 - x0) * t) to (y0 + (y1 - y0) * t)
            }
        }
        out += vertices.last()
        return out
    }

    private fun encodePairs(points: List<Pair<Float, Float>>): String =
        points.joinToString(" ") { "${it.first.toInt()},${it.second.toInt()}" }

    @Test
    fun smartGestureDefaultsAndScribbleUndoRestoreErasedStrokesOnSplitAndLivePads() {
        val initial = initialCatalogState().update("r.book" to 1, "r.page" to 1, "r.pen.on" to true, "r.pen.sub" to "more")
        // As on the device's own notebooks: scribble-to-erase is OFF by default; circle-to-highlight is ON.
        assertFalse(initial.penScribbleErase())
        assertTrue(initial.penCircleHighlight())

        val enabled = initial.reduce("penScribbleErase")
        assertTrue(enabled.penScribbleErase())

        val scribblePts = encodePairs(samplePolyline(listOf(100f to 200f, 260f to 204f, 105f to 212f, 255f to 218f, 110f to 224f)))

        // Split notebook ("inksplit"): draw two strokes, scribble-erase the first, then Undo restores it!
        var splitState = enabled.update("r.split" to "ink")
            .reduce("inksplit:3:#1E1D1B:110,208 250,208:pen")
            .reduce("inksplit:3:#2E5E8E:400,500 550,500:pen")
        assertEquals(2, splitState.ink(split = true).size)

        splitState = splitState.reduce("inksplit:3:#1E1D1B:$scribblePts:pen")
        assertEquals(1, splitState.ink(split = true).size)
        assertEquals("#2E5E8E", splitState.ink(split = true).single().c)

        val undoneSplit = splitState.reduce("undo:split")
        assertEquals(2, undoneSplit.ink(split = true).size, "Undo must restore scribble-erased stroke instead of dropping remaining stroke")

        // Live note pad ("liveInk" + "liveUndoInk"): scribble-erase then undo restores erased stroke!
        var padState = enabled.reduce("liveOpen:quote")
            .reduce("liveInk:3:#1E1D1B:110,208 250,208")
            .reduce("liveInk:3:#B84336:400,500 550,500")
        assertEquals(2, padState.liveNoteInk().size)
        padState = padState.reduce("liveInk:3:#1E1D1B:$scribblePts")
        assertEquals(1, padState.liveNoteInk().size)
        assertEquals("#B84336", padState.liveNoteInk().single().c)
        val undonePad = padState.reduce("liveUndoInk")
        assertEquals(2, undonePad.liveNoteInk().size)
    }
}
