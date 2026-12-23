package io.github.zaryob.fumiha.boox

import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.state.InkProjection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Two notebooks side by side under the device's pen engine: each sheet is a target of its own,
 * with the bounds its sheet has on screen, and a stroke is handed to the notebook whose sheet the
 * pen came down on, never to the other. Each test fails if the rule it names is taken away.
 */
class NotebookPairPenTargetsTest {
    // Each sheet keeps its 3:4 format, fitted and centred in its half of a 1404 x 1872 screen.
    private val firstSheet = BooxRect(0, 448, 700, 1381)
    private val secondSheet = BooxRect(704, 448, 1404, 1381)
    private val penButton = BooxRect(1300, 1500, 1404, 1604)

    private fun sheetTarget(number: Int, page: Int, sheet: BooxRect) =
        notebookSheetTarget(number, page, sheet, "pen", "line", "#1E1D1B", 0xFF1E1D1B.toInt(), 3f, 7f)

    private val first = sheetTarget(NOTEBOOK_PEN_TARGET, 2, firstSheet)
    private val second = sheetTarget(NOTEBOOK_BESIDE_PEN_TARGET, 0, secondSheet)

    @Test
    fun eachSheetIsATargetOfItsOwnMeasuredWhereItLiesOnScreen() {
        assertTrue(first.book != second.book)
        assertEquals(firstSheet, first.bounds)
        assertEquals(secondSheet, second.bounds)
        assertEquals(InkProjection(0f, 448f, 700f, 933f), first.projection)
        assertEquals(InkProjection(704f, 448f, 700f, 933f), second.projection)
    }

    @Test
    fun bothSheetsAreGivenToTheEngineWithTheirOwnBounds() {
        val rig = Rig()
        rig.configure(listOf(first, second), notebookAloneExcludedAreas(mapOf("penButton" to penButton)))
        val limits = rig.fake.ops.filter { it.startsWith("setLimitRect") }
        assertTrue(limits.toString(), limits.any { firstSheet.toString() in it && secondSheet.toString() in it })
    }

    @Test
    fun aStrokeIsSavedToTheNotebookWhoseSheetThePenCameDownOn() {
        val rig = Rig()
        rig.configure(listOf(first, second), notebookAloneExcludedAreas(mapOf("penButton" to penButton)))
        deliver(rig, first, InkSample(100f, 600f), InkSample(300f, 700f))
        deliver(rig, second, InkSample(900f, 600f), InkSample(1100f, 700f))
        assertEquals(
            listOf(NOTEBOOK_PEN_TARGET to 2, NOTEBOOK_BESIDE_PEN_TARGET to 0),
            rig.delivered.map { it.first.book to it.first.page },
        )
        // What each notebook is handed lies on its own sheet.
        assertTrue(rig.delivered[0].second.all { it.x < firstSheet.right })
        assertTrue(rig.delivered[1].second.all { it.x >= secondSheet.left })
    }

    @Test
    fun theSecondNotebookAloneIsWrittenOnWhenTheFirstCannotBe() {
        val rig = Rig()
        rig.configure(listOf(second), notebookAloneExcludedAreas(mapOf("penButton" to penButton)))
        deliver(rig, second, InkSample(900f, 600f), InkSample(1100f, 700f))
        assertEquals(listOf(NOTEBOOK_BESIDE_PEN_TARGET), rig.delivered.map { it.first.book })
    }

    private fun deliver(rig: Rig, page: OnyxPenTarget, vararg raw: InkSample) {
        rig.controller.beginStrokeFor(page, raw.first(), allowLivePreview = true)
        rig.controller.callbacks.onRawDrawingTouchPointListReceived(raw.toList(), isErasing = false)
    }

    private class Rig {
        val fake = RecordingPenOps()
        val delivered = mutableListOf<Triple<OnyxPenTarget, List<InkSample>, Boolean>>()
        val controller = OnyxPenController(
            ops = fake,
            onStroke = { target, points, erasing -> delivered += Triple(target, points, erasing) },
            onAvailabilityChanged = {},
            onLivePreview = {},
            onPenDown = null,
        )

        init {
            controller.attach()
            controller.setForeground(true)
        }

        fun configure(pages: List<OnyxPenTarget>, overlays: List<BooxRect> = emptyList(), ui: Any? = "pen") {
            fake.ops.clear()
            controller.configure(pages, overlays, ui, 0)
            fake.advanceBy(OnyxPenController.HARDWARE_UI_SETTLE_MS + 1L)
        }
    }
}
