package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Which windows are a folding phone opened out, and where its two halves meet. */
class PhoneFoldTest {
    private fun upright(at: Int, start: Int = at, end: Int = at, occludes: Boolean = false) =
        FoldLine(at.dp, FoldOrientation.Vertical, separatesWindow = occludes, start = start.dp, end = end.dp, occludes = occludes)

    private fun window(width: Int, height: Int, vararg folds: FoldLine) =
        WindowLayout(widthDp = width, heightDp = height, fold = folds.firstOrNull(), folds = folds.toList())

    @Test
    fun aFoldingPhoneOpenedOutIsAPhoneHeldEitherWay() {
        val across = FoldLine(337.dp, FoldOrientation.Horizontal, separatesWindow = false)
        for (opened in listOf(window(674, 841, upright(337)), window(841, 674, across), window(1014, 790, upright(338), upright(676)))) {
            assertTrue(opened.isOpenedPhone)
            assertTrue(opened.isSmallScreen)
            assertFalse(opened.isNarrowScreen)
        }
    }

    @Test
    fun aTabletAndAnOrdinaryPhoneAreNotOpenedPhones() {
        for (tablet in listOf(window(674, 841), window(800, 1280), window(1280, 800))) {
            assertFalse(tablet.isOpenedPhone)
            assertFalse(tablet.isSmallScreen)
        }
        // A phone that is shut or folds the short way is as narrow as any other, whatever fold it has.
        assertFalse(window(411, 914).isOpenedPhone)
        assertFalse(window(411, 914, FoldLine(457.dp, FoldOrientation.Horizontal, separatesWindow = false)).isOpenedPhone)
        // A screen as large as a large tablet's is one, though it folds.
        assertFalse(window(1100, 900, upright(550)).isSmallScreen)
        assertFalse(WindowLayout().isOpenedPhone)
    }

    @Test
    fun theHalvesMeetOnTheFoldAndKeepClearOfAHingeThatHides() {
        assertEquals(337.dp to 0.dp, window(674, 841, upright(337)).foldHalves())
        assertEquals(330.dp to 14.dp, window(680, 841, upright(337, 330, 344, occludes = true)).foldHalves())
        assertEquals(336.dp to 14.dp, window(680, 841, upright(337, 330, 344, occludes = true)).foldHalves(rtl = true))
        assertEquals(420.5.dp to 0.dp, window(841, 674, FoldLine(337.dp, FoldOrientation.Horizontal, separatesWindow = false)).foldHalves())
    }
}
