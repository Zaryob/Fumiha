package io.github.zaryob.fumiha.reader

import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.state.initialCatalogState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** How high the notices at the foot of a tablet's page stand. */
class TabletNoticesTest {
    @Test
    fun aNoticeStandsJustOverTheStatusLine() {
        assertEquals(PaneStatusHeight + 12.dp, tabletNoticeFoot(PaneStatusHeight, 0.dp, 1150.dp))
        assertEquals(12.dp, tabletNoticeFoot(0.dp, 0.dp, 1150.dp))
    }

    @Test
    fun itGoesOverWhatLiesAlongTheFootAndStaysInTheWindow() {
        assertEquals(152.dp, tabletNoticeFoot(48.dp, 140.dp, 1150.dp))
        assertTrue(tabletNoticeFoot(48.dp, 900.dp, 600.dp) < 540.dp)
        assertEquals(0.dp, tabletNoticeFoot(48.dp, 0.dp, 40.dp))
    }

    @Test
    fun aSavedFilesNoticeIsLeftInSightUnderIt() {
        assertTrue(tabletNoticeFoot(48.dp, 0.dp, 1150.dp, saved = true) > ExportedNoticeFoot + 54.dp)
    }

    @Test
    fun aSavedFilesNoticeClearsAPenBarAlongTheFoot() {
        val reading = initialCatalogState().update("r.menu" to false, "r.pen.on" to false)
        assertEquals(76.dp, exportedNoticeFoot(reading))
        val writing = reading.update("r.pen.on" to true, "r.pen.expanded" to true, "r.pen.dock" to "bottom")
        assertTrue(exportedNoticeFoot(writing) >= PaneStatusHeight + 12.dp + PenBarRoom)
        assertEquals(76.dp, exportedNoticeFoot(writing.update("r.menu" to true)))
        assertEquals(76.dp, exportedNoticeFoot(writing.update("r.pen.dock" to "top")))
    }
}
