package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TabletPenPanelTest {
    private fun PaddingValues.across(): Dp = calculateStartPadding(LayoutDirection.Ltr) + calculateEndPadding(LayoutDirection.Ltr)

    @Test
    fun onlyAColourTabletRaisesThePanels() {
        assertEquals(PenPanelLook.Raised, penPanelLook(tablet = true, eInk = false))
        assertEquals(PenPanelLook.Framed, penPanelLook(tablet = false, eInk = false))
        assertEquals(PenPanelLook.Framed, penPanelLook(tablet = false, eInk = true))
    }

    @Test
    fun onlyAnEInkTabletTakesTheCells() {
        assertEquals(PenPanelLook.Cells, penPanelLook(tablet = true, eInk = true))
        assertEquals(
            listOf(PenPanelLook.Framed, PenPanelLook.Raised, PenPanelLook.Cells),
            PenPanelLook.values().toList(),
        )
    }

    @Test
    fun aPhoneKeepsItsInset() {
        for (kind in listOf("style", "eraser", "shapes", "fill", "lasso", "dock", "more")) {
            assertEquals(PaddingValues(14.dp), penPanelInset(kind, tablet = false))
        }
    }

    @Test
    fun aTabletsPanelHoldsThreeTipsOfEightySevenAndFourColoursAsDrawn() {
        // A book's panel is 304 wide and a notebook's 300; the tips are parted by 6 and the colours by 2.
        val book = 304.dp - penPanelInset("style", tablet = true).across()
        assertTrue(abs(((book - 6.dp * 2) / 3 - 87.dp).value) < 0.2f)
        assertTrue(abs(((book - 2.dp * 3) / 4 - 66.8.dp).value) < 0.2f)
        val notebook = 300.dp - penPanelInset("eraser", tablet = true).across()
        assertTrue(abs((notebook - 268.5.dp).value) < 0.5f)
    }

    @Test
    fun aPensOwnPanelBeginsHigherThanTheOthers() {
        assertTrue(penPanelInset("style", tablet = true).calculateTopPadding() < penPanelInset("eraser", tablet = true).calculateTopPadding())
    }
}
