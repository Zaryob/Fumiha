package io.github.zaryob.fumiha.library

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

/** A tablet's covers against the sizes they are drawn at, in the room kept for each. */
class TabletCoverTest {
    private fun assertDrawn(width: Float, height: Float, room: DpSize) {
        val cover = tabletCover(room)
        assertTrue(
            abs(cover.width.value - width) <= 1.5f && abs(cover.height.value - height) <= 1.5f,
            "$cover in $room, drawn $width by $height",
        )
    }

    private fun grid(height: Dp) = DpSize(height * 0.72f, height)

    @Test
    fun coversOfTheGrid() {
        assertDrawn(125.2f, 175.8f, grid(199.4.dp))
        assertDrawn(124.3f, 173.9f, grid(199.dp))
        assertDrawn(140f, 195.7f, grid(224.dp))
    }

    @Test
    fun coverOfARow() = assertDrawn(40f, 55.7f, DpSize(46.dp, 64.dp))

    @Test
    fun coverOnTheBookCard() = assertDrawn(93.9f, 131.2f, DpSize(108.dp, 150.dp))
}
