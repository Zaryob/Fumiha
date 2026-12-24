package io.github.zaryob.fumiha.notebook

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotebookShapesTest {
    private fun square(dash: String = "dash"): ScrapPage {
        val points = assertNotNull(shapeOnSheet(ScrapPage(), "rect", 100f to 100f, 500f to 400f))
        return ScrapPage(strokes = listOf(ScrapStroke("s", 3f, "#1E1D1B", points, "shapes", dash = dash)))
    }

    @Test fun aShapeKeepsItsLineStyleWhenThePageIsSaved() {
        val page = square()
        assertEquals(page.strokes, decodeScrapPage(page.encode()).strokes)
        assertTrue("dash" !in square("").encode().substringAfter("strokes"))
    }

    @Test fun aTouchThatNeverMovedIsNoShapeAndADragStaysOnTheSheet() {
        val page = ScrapPage()
        assertNull(shapeOnSheet(page, "circle", 50f to 50f, 52f to 51f))
        val held = assertNotNull(shapeOnSheet(page, "rect", 100f to 100f, page.width + 900f to -40f))
        assertTrue(held.all { (x, y) -> x in 0f..page.width && y in 0f..page.height })
    }

    @Test fun aShapeIsFoundByItsSidesAndAFillByItsInside() {
        val page = square()
        assertEquals("s", page.strokeAt(300f, 100f)?.id)
        assertNull(page.strokeAt(300f, 250f))
        val filled = page.copy(strokes = page.strokes + ScrapStroke("f", 2f, "#D4A017", page.strokes[0].points, "fill"))
        assertEquals("f", filled.strokeAt(300f, 250f)?.id)
    }

    @Test fun whatTheEraserLeavesOfAShapeKeepsItsLineStyle() {
        var next = 0
        val left = square().erased("partial", 20f, listOf(300f to 80f, 300f to 130f)) { "n${next++}" }
        assertTrue(left.strokes.isNotEmpty() && left.strokes.none { it.id == "s" })
        assertTrue(left.strokes.all { it.dash == "dash" && it.kind == "shapes" })
    }
}
