package io.github.zaryob.fumiha.library

import androidx.compose.ui.geometry.Size
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BookFinishingTest {
    @Test
    fun theCoverShutsBeforeTheStampFallsAndSettlesAfterIt() {
        assertEquals(600, COVER_SHUTS_MS)
        assertEquals(1120, BOOK_FINISHING_MS)
        for (wide in listOf(false, true)) {
            val first = bookFinishingAt(0f, wide)
            assertEquals(1f, first.cover.grown)
            assertEquals(1f, first.cover.turned)
            assertEquals(wide, first.cover.down)
            assertEquals(0f, first.stamp)
            val shut = bookFinishingAt(COVER_SHUTS_MS.toFloat(), wide)
            assertEquals(0f, shut.cover.grown)
            assertEquals(0f, shut.cover.turned)
            assertEquals(0f, shut.stamp)
            assertEquals(0f, shut.words)
        }
    }

    @Test
    fun atRestTheStampLiesOnTheCoverAndTheWordsStandUnderIt() {
        val rest = bookFinishingAt(BOOK_FINISHING_MS.toFloat(), wide = false)
        assertEquals(1f, rest.stamp)
        assertEquals(-8f, rest.stampTurn, 0.001f)
        assertEquals(1f, rest.stampSize, 0.001f)
        assertEquals(0f, rest.push)
        assertEquals(1f, rest.shadow)
        assertEquals(1f, rest.words)
        // It comes down large and turned further, and the cover gives under it for a moment.
        val falls = bookFinishingAt(STAMP_FROM_MS + 1f, wide = false)
        assertTrue(falls.stampSize > 1.8f && falls.stampTurn < -13.5f)
        assertTrue(abs(bookFinishingAt(SETTLES_FROM_MS + 30f, wide = false).push) > 0.5f)
    }

    @Test
    fun theCoverRestsWhereItWasDrawn() {
        val phone = finishedCover(Size(410f, 907f), phone = true, below = 214f)
        assertEquals(110f, phone.left, 0.01f)
        assertEquals(145.12f, phone.top, 0.01f)
        assertEquals(190f, phone.width, 0.01f)
        assertEquals(266f, phone.height, 0.01f)
        val tablet = finishedCover(Size(1280f, 800f), phone = false, below = 214f)
        assertEquals(420f, tablet.height, 0.01f)
        assertEquals(160f, tablet.top, 0.01f)
    }

    @Test
    fun inALowWindowTheWayOutStaysInView() {
        val low = finishedCover(Size(907f, 411f), phone = true, below = 214f)
        assertTrue(low.bottom + 214f <= 411f, "${low.bottom}")
        assertEquals(190f / 266f, low.width / low.height, 0.001f)
        assertEquals(907f / 2, low.center.x, 0.01f)
    }
}
