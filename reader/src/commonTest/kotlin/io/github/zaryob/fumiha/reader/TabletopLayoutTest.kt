package io.github.zaryob.fumiha.reader

import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.FoldLine
import io.github.zaryob.fumiha.core.ui.FoldOrientation
import io.github.zaryob.fumiha.core.ui.WindowPosture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Where a half-folded device laid on a table puts the page and the read-aloud controls. */
class TabletopLayoutTest {
    private fun horizontalFold(start: Int = 296, end: Int = 304) = FoldLine(
        position = ((start + end) / 2).dp,
        orientation = FoldOrientation.Horizontal,
        separatesWindow = true,
        start = start.dp,
        end = end.dp,
    )

    @Test
    fun aTabletopSplitsTheWindowIntoThreeBands() {
        val split = tabletopSplit(
            posture = WindowPosture.Tabletop,
            fold = horizontalFold(),
            readAloud = true,
            windowHeight = 600.dp,
        ) ?: error("a tabletop with a horizontal fold splits")

        assertEquals(0.dp, split.upper.top)
        assertEquals(296.dp, split.upper.height)
        assertEquals(296.dp, split.hinge.top)
        assertEquals(8.dp, split.hinge.height)
        assertEquals(304.dp, split.lower.top)
        assertEquals(296.dp, split.lower.height)
        assertEquals(600.dp, split.lower.bottom)
    }

    @Test
    fun nothingIsLaidOnTheHinge() {
        val split = tabletopSplit(
            posture = WindowPosture.Tabletop,
            fold = horizontalFold(),
            readAloud = true,
            windowHeight = 600.dp,
        ) ?: error("a tabletop with a horizontal fold splits")

        assertTrue(split.upper.bottom <= split.hinge.top)
        assertTrue(split.hinge.bottom <= split.lower.top)
    }

    @Test
    fun aFoldWithoutThicknessLeavesTheBandsMeetingOnItsLine() {
        val split = tabletopSplit(
            posture = WindowPosture.Tabletop,
            fold = horizontalFold(start = 300, end = 300),
            readAloud = true,
            windowHeight = 600.dp,
        ) ?: error("a tabletop with a horizontal fold splits")

        assertEquals(0.dp, split.hinge.height)
        assertEquals(split.upper.bottom, split.lower.top)
    }

    @Test
    fun anOpenedFlatDeviceKeepsTheUsualLayout() {
        assertNull(
            tabletopSplit(WindowPosture.Flat, horizontalFold(), readAloud = true, windowHeight = 600.dp),
        )
    }

    @Test
    fun aBookFoldIsNotATabletop() {
        val vertical = FoldLine(400.dp, FoldOrientation.Vertical, separatesWindow = true)
        assertNull(tabletopSplit(WindowPosture.Tabletop, vertical, readAloud = true, windowHeight = 600.dp))
        assertNull(tabletopSplit(WindowPosture.Book, horizontalFold(), readAloud = true, windowHeight = 600.dp))
    }

    @Test
    fun aReaderThatIsNotReadingAloudKeepsTheUsualLayout() {
        assertNull(
            tabletopSplit(WindowPosture.Tabletop, horizontalFold(), readAloud = false, windowHeight = 600.dp),
        )
    }

    @Test
    fun aFoldPastTheWindowIsClampedAndNoBandGoesNegative() {
        val split = tabletopSplit(
            posture = WindowPosture.Tabletop,
            fold = horizontalFold(start = 700, end = 780),
            readAloud = true,
            windowHeight = 600.dp,
        ) ?: error("a tabletop with a horizontal fold splits")

        assertEquals(600.dp, split.upper.height)
        assertEquals(0.dp, split.hinge.height)
        assertEquals(0.dp, split.lower.height)
    }

    @Test
    fun aTallLowerHalfCentresTheLargerControlsAndALowOneKeepsTheThinRow() {
        // A half tall enough for the larger buttons, centred in it.
        assertTrue(tabletopCentresSpeech(296.dp))
        assertTrue(tabletopCentresSpeech(200.dp))
        // Under 200 dp the row stays as it was, at the top of the half.
        assertFalse(tabletopCentresSpeech(199.dp))
        assertFalse(tabletopCentresSpeech(64.dp))
    }
}
