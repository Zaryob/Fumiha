package io.github.zaryob.fumiha.prototype.data

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test
import kotlin.time.TimeSource
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class SmartInkGesturesTest {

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

    private fun ellipsePoints(
        cx: Float,
        cy: Float,
        rx: Float,
        ry: Float,
        count: Int = 28,
        startDeg: Double = 0.0,
        sweepDeg: Double = 360.0,
    ): List<Pair<Float, Float>> = List(count) { i ->
        val angle = (startDeg + sweepDeg * i / (count - 1)) * PI / 180
        (cx + rx * cos(angle).toFloat()) to (cy + ry * sin(angle).toFloat())
    }

    private fun encodePairs(points: List<Pair<Float, Float>>): String =
        points.joinToString(" ") { "${it.first.toInt()},${it.second.toInt()}" }

    @Test
    fun scribbleEraseDetectsBackAndForthAndSteepZigZag() {
        val horizontal = samplePolyline(listOf(100f to 200f, 260f to 204f, 105f to 212f, 255f to 218f, 110f to 224f))
        assertTrue(isScribbleEraseGesture(horizontal))

        val diagonal = samplePolyline(listOf(120f to 120f, 240f to 240f, 128f to 132f, 248f to 252f, 134f to 140f))
        assertTrue(isScribbleEraseGesture(diagonal))

        val steepZigzag = samplePolyline(listOf(
            100f to 260f, 120f to 160f, 140f to 260f, 160f to 160f, 180f to 260f, 200f to 160f, 220f to 260f,
        ))
        assertTrue(isScribbleEraseGesture(steepZigzag))
    }

    @Test
    fun scribbleEraseRejectsCursiveMinimumNormalStrokesAndCircles() {
        val straight = samplePolyline(listOf(100f to 200f, 400f to 202f))
        assertFalse(isScribbleEraseGesture(straight))

        val circle = ellipsePoints(300f, 300f, 90f, 50f)
        assertFalse(isScribbleEraseGesture(circle))

        // Cursive "minimum": 14 up-and-down arches progressing left-to-right over a highlight.
        val cursiveMinimum = List(90) { idx ->
            val t = idx / 89f
            val x = 120f + t * 220f + 3f * sin(t * 14.0 * PI).toFloat()
            val y = 210f + 13f * sin(t * 14.0 * 2.0 * PI).toFloat()
            x to y
        }
        assertFalse(isScribbleEraseGesture(cursiveMinimum), "Cursive 'minimum' must not be classified as scribble")

        val underlyingHighlight = DemoStroke(14f, "#D4A017", "110,210 350,210", kind = "marker")
        assertEquals(emptySet<Int>(), findScribbleErasedIndices(listOf(underlyingHighlight), cursiveMinimum))
    }

    @Test
    fun findScribbleErasedIndicesOnlyErasesHitStrokesAcrossMultiplePasses() {
        val target = DemoStroke(3f, "#1E1D1B", "110,205 270,205", kind = "pen")
        val untouched = DemoStroke(3f, "#1E1D1B", "600,600 800,600", kind = "pen")
        val strokes = listOf(target, untouched)

        val scribbleOverTarget = samplePolyline(listOf(100f to 200f, 260f to 205f, 105f to 210f, 255f to 215f, 110f to 220f))
        assertEquals(setOf(0), findScribbleErasedIndices(strokes, scribbleOverTarget))

        val scribbleInMargin = samplePolyline(listOf(700f to 100f, 860f to 105f, 705f to 110f, 855f to 115f, 710f to 120f))
        assertEquals(emptySet<Int>(), findScribbleErasedIndices(strokes, scribbleInMargin))

        // Scribble that only grazes target once at the start then moves away must not erase it.
        val singleGraze = samplePolyline(listOf(
            265f to 205f, 420f to 150f, 290f to 145f, 425f to 140f, 295f to 135f,
        ))
        assertEquals(emptySet<Int>(), findScribbleErasedIndices(strokes, singleGraze))
    }

    @Test
    fun circleHighlightDetectsWordOvalsAndOvershotLoopsWhileRejectingHandwrittenOZeroAndC() {
        val wordOval = ellipsePoints(300f, 300f, 80f, 38f)
        assertNotNull(detectCircleHighlightLoop(wordOval))

        val multiLineCircle = ellipsePoints(400f, 250f, 110f, 95f, count = 36)
        assertNotNull(detectCircleHighlightLoop(multiLineCircle))

        // Overshot loop (~410 degrees): tail crosses start segment.
        val overshot = ellipsePoints(300f, 300f, 85f, 36f, count = 36, sweepDeg = 410.0)
        val trimmed = detectCircleHighlightLoop(overshot)
        assertNotNull(trimmed)
        assertTrue(trimmed!!.size < overshot.size)

        // Large handwritten "o" (round single glyph, diameter ~70) must be rejected.
        val handwrittenO = ellipsePoints(200f, 200f, 35f, 35f, count = 28)
        assertNull(detectCircleHighlightLoop(handwrittenO), "Large handwritten 'o' should not trigger highlight")

        // Large handwritten "0" (portrait tall loop, width=60, height=100) must be rejected.
        val handwrittenZero = ellipsePoints(200f, 200f, 30f, 50f, count = 28)
        assertNull(detectCircleHighlightLoop(handwrittenZero), "Handwritten '0' should not trigger highlight")

        // Large handwritten "C" (~285 degrees open arc) must be rejected.
        val handwrittenC = ellipsePoints(300f, 300f, 85f, 42f, count = 28, startDeg = 35.0, sweepDeg = 285.0)
        assertNull(detectCircleHighlightLoop(handwrittenC), "Handwritten 'C' should not trigger highlight")
    }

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

    @Test
    fun highlightMarkerColorRespectsColorAndMonochromeScreens() {
        assertEquals("#D4A017", highlightMarkerColor(colorScreen = true, highlightIndex = 0))
        assertEquals("#2E5E8E", highlightMarkerColor(colorScreen = true, highlightIndex = 1))
        assertEquals("#3D7051", highlightMarkerColor(colorScreen = true, highlightIndex = 2))
        assertEquals("#B5527A", highlightMarkerColor(colorScreen = true, highlightIndex = 3))
        assertEquals("#8C867C", highlightMarkerColor(colorScreen = false, highlightIndex = 0))
        assertEquals("#8C867C", highlightMarkerColor(colorScreen = false, highlightIndex = 1))
    }

    /** A 3184-point stroke over a marked page once kept the tablet's main thread busy past the ten-second limit. */
    @Test fun aLongScribbleOverLongStrokesIsDecidedQuickly() {
        fun rows(count: Int, turns: Int, top: Float) = (0 until count).map { i ->
            val t = i.toFloat() / (count - 1) * turns
            val f = t - t.toInt()
            (if (t.toInt() % 2 == 0) 100f + 700f * f else 800f - 700f * f) to top + t * 4f
        }
        val strokes = List(12) { index ->
            DemoStroke(3f, "#1E1D1B", rows(1300, 3, 300f + index * 6f).joinToString(" ") { "${it.first},${it.second}" })
        }
        val scribble = rows(3184, 14, 305f)
        assertTrue(isScribbleEraseGesture(scribble))
        val started = TimeSource.Monotonic.markNow()
        val erased = findScribbleErasedIndices(strokes, scribble)
        val millis = started.elapsedNow().inWholeMilliseconds
        assertTrue(millis < 2_000, "took $millis ms")
        println("long scribble: $millis ms, ${erased.size} erased")
        assertTrue(erased.isNotEmpty())
    }

    @Test fun charcoalErasesAndTheOtherShadingTipsDoNot() {
        assertTrue("charcoal" in scribbleEraseTools)
        for (tip in listOf("pencil", "brush", "marker")) assertFalse(tip in scribbleEraseTools, tip)
        for (tip in listOf("pencil", "charcoal", "brush", "marker")) assertTrue(tip in circleHighlightTools, tip)
    }
}
