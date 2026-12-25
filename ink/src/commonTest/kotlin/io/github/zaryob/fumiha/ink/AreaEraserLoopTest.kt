package io.github.zaryob.fumiha.ink

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The area eraser clears what was drawn round, however the hand began and ended the round. */
class AreaEraserLoopTest {
    /** A round of [turns] about a letter at 300, 300, begun at the top. */
    private fun round(turns: Double, radius: Double = 120.0): List<Pair<Float, Float>> =
        (0..(turns * 48).toInt()).map { step ->
            val angle = step / 48.0 * 2 * PI - PI / 2
            (300 + radius * cos(angle)).toFloat() to (300 + radius * sin(angle)).toFloat()
        }

    /** A ring and its tail, as a "Q" is written, inside the round and out of reach of its line. */
    private val letter = listOf(
        DemoStroke(6f, "#D0021B", (0..24).joinToString(" ") { step ->
            val angle = step / 24.0 * 2 * PI
            "${(300 + 45 * cos(angle)).toFloat()},${(300 + 45 * sin(angle)).toFloat()}"
        }),
        DemoStroke(6f, "#D0021B", "315,315 350,350"),
    )

    private fun left(sweep: List<Pair<Float, Float>>) = eraseStrokesWithMode(letter, sweep, radius = 34f, areaMode = true)

    @Test
    fun aRoundThatStopsShortClearsItsInside() = assertEquals(emptyList(), left(round(0.92)))

    @Test
    fun aRoundThatRunsPastItsBeginningClearsItsInside() {
        val leaving = listOf(1.05, 1.15, 1.3, 1.5, 1.75, 2.0, 2.4, 3.0).filter { left(round(it)).isNotEmpty() }
        assertEquals(emptyList(), leaving)
    }

    @Test
    fun aRoundWhoseEndsCrossAndRunOnClearsItsInside() {
        val tails = listOf(480f to 60f, 420f to 120f) + round(1.0) + listOf(180f to 120f, 100f to 40f)
        assertEquals(emptyList(), left(tails))
    }

    @Test
    fun whatStandsOutsideTheRoundStays() {
        val outside = listOf(DemoStroke(6f, "#000000", "600,600 700,700"))
        for (turns in listOf(1.0, 1.5, 2.0)) {
            assertEquals(outside, eraseStrokesWithMode(outside, round(turns), radius = 34f, areaMode = true))
        }
    }

    @Test
    fun aRubBackAndForthIsNoRound() {
        val rub = (0..9).flatMap { i -> listOf(100f to 300f + i * 6, 400f to 303f + i * 6) }
        assertNull(eraserLoop(rub))
        assertNull(eraserLoop(rub + rub.reversed().map { (x, y) -> x + 4 to y + 3 }))
    }
}
