package io.github.zaryob.fumiha.ink

import kotlin.test.Test
import kotlin.test.assertEquals

class InkLassoLoopTest {
    private val loop = listOf(100f to 100f, 300f to 100f, 300f to 200f, 100f to 200f)
    private fun line(pts: String, kind: String = "pen", text: String = "") = DemoStroke(16f, "#1E1D1B", pts, kind, text = text)

    @Test
    fun holdsAStrokeByMostOfItsLine() {
        val strokes = listOf(line("120,150 280,150"), line("120,150 480,150"), line("250,150 320,150"), line("0,150 900,150"), line("400,400 500,500"))
        assertEquals(setOf(0, 2), inkStrokesInLoop(strokes, loop))
    }

    @Test
    fun aStrokeInTheBoxButOutsideTheLoopStays() {
        val corner = listOf(100f to 100f, 300f to 100f, 100f to 300f)
        assertEquals(setOf(0), inkStrokesInLoop(listOf(line("110,110 130,130"), line("270,270 290,290")), corner))
    }

    @Test
    fun aLoopGoneRoundTwiceHoldsTheSame() {
        assertEquals(setOf(0), inkStrokesInLoop(listOf(line("120,150 280,150")), loop + loop))
    }

    @Test
    fun typedTextAndDotsAreToldByTheirPlace() {
        val strokes = listOf(line("120,170", "textbox", "Mara"), line("120,400", "textbox", "Mara"), line("150,150"), line("", "sheetbreak"))
        assertEquals(setOf(0, 2), inkStrokesInLoop(strokes, loop))
    }

    @Test
    fun textThatHangsBelowItsPointIsToldThere() {
        // On the loop's upper edge it hangs into the loop, and on its lower edge out of it.
        val strokes = listOf(line("120,98", "textbox", "Mara"), line("120,199", "textbox", "Mara"))
        assertEquals(setOf(0), inkStrokesInLoop(strokes, loop, textHangs = true))
        assertEquals(setOf(1), inkStrokesInLoop(strokes, loop))
    }

    @Test
    fun noLoopHoldsNothing() {
        assertEquals(emptySet(), inkStrokesInLoop(listOf(line("120,150 280,150")), emptyList()))
    }
}
