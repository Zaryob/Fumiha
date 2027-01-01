package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.initialCatalogState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReaderPageCurlTest {
    private val reading: UiState = initialCatalogState().update("r.touch" to true, "r.menu" to false, "r.pen.on" to false,
        "r.tts" to false, "r.sel" to null, "r.tool.mode" to null, "r.pdf.zoom" to "fit", "r.pdf.layout" to "page", "r.pdf.grid" to 1)

    @Test
    fun aFingerPullsAPageThatIsOnlyRead() {
        assertTrue(reading.fingerPullsPage(penOut = false))
    }

    @Test
    fun aPenThatIsOutKeepsTheDrag() {
        assertFalse(reading.fingerPullsPage(penOut = true))
        assertFalse(reading.update("r.pen.on" to true).fingerPullsPage(penOut = false))
    }

    @Test
    fun aSelectionAMenuAndAVoiceKeepTheDrag() {
        assertFalse(reading.update("r.sel" to "words").fingerPullsPage(penOut = false))
        assertFalse(reading.update("r.tool.mode" to "selection").fingerPullsPage(penOut = false))
        assertFalse(reading.update("r.menu" to true).fingerPullsPage(penOut = false))
        assertFalse(reading.update("r.tts" to true).fingerPullsPage(penOut = false))
        assertFalse(reading.update("r.touch" to false).fingerPullsPage(penOut = false))
    }

    @Test
    fun aPageThatIsMovedAboutIsNotTurnedByADrag() {
        assertTrue(reading.dragTurnsFixedPage())
        assertFalse(reading.update("r.pdf.zoom" to "width").dragTurnsFixedPage())
        assertFalse(reading.update("r.pdf.layout" to "columns").dragTurnsFixedPage())
        assertFalse(reading.update("r.pdf.select" to true).dragTurnsFixedPage())
        assertFalse(reading.update("r.pdf.grid" to 4).dragTurnsFixedPage())
    }

    @Test
    fun fittingANativePdfToWidthLeavesHorizontalDragsForThePage() {
        val width = reading.update("r.pdf.zoom" to "width")
        assertTrue(width.dragTurnsFixedPage(nativePdf = true))
        assertTrue(width.update("r.pdf.layout" to "crop").dragTurnsFixedPage(nativePdf = true))
        assertFalse(width.update("r.pdf.layout" to "columns").dragTurnsFixedPage(nativePdf = true))
        assertFalse(width.update("r.pdf.select" to true).dragTurnsFixedPage(nativePdf = true))
        assertFalse(width.update("r.pdf.cropSelect" to true).dragTurnsFixedPage(nativePdf = true))
        assertFalse(width.update("r.pdf.zoom" to "manual", "r.pdf.manual" to 140).dragTurnsFixedPage(nativePdf = true))
    }

    @Test
    fun theTurnsOfABookAreCountedAsItCountsThem() {
        assertEquals(12, reading.update("r.page" to 10, "r.turns" to 2, "r.turned" to null).turnKey())
        assertEquals(-1, reading.update("r.page" to 10, "r.turned" to -1).turnKey())
    }
}
