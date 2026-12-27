package io.github.zaryob.fumiha

import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.FoldLine
import io.github.zaryob.fumiha.core.ui.FoldOrientation
import io.github.zaryob.fumiha.core.ui.WindowLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** When the only column of a chapter's last page stands in the middle, and how far it is moved for that. */
class EpubLoneColumnTest {
    private val tablet = WindowLayout(widthDp = 1240, heightDp = 930)

    private fun moves(
        colourTablet: Boolean = true, landscape: Boolean = true, twoColumns: Boolean = true, window: WindowLayout = tablet,
    ) = loneColumnMoves(colourTablet, landscape, twoColumns, window)

    @Test fun aColourTabletOnItsSideMovesTheColumn() = assertTrue(moves())

    @Test fun eInkAndPhonesKeepTheirPage() = assertFalse(moves(colourTablet = false))

    @Test fun anUprightPageAndAPageOfOneColumnStayAsTheyAre() {
        assertFalse(moves(landscape = false))
        assertFalse(moves(twoColumns = false))
    }

    @Test fun aScreenThatFoldsKeepsTheTextAtItsSide() {
        for (separates in listOf(true, false)) {
            val fold = FoldLine(620.dp, FoldOrientation.Vertical, separatesWindow = separates)
            assertFalse(moves(window = tablet.copy(fold = fold)))
            assertFalse(moves(window = tablet.copy(folds = listOf(fold, fold.copy(position = 900.dp)))))
        }
    }

    @Test fun theColumnMovesAQuarterOfThePageToAWholePixel() {
        // The drawing: a page 1323 wide, the column from 60.6 to 391.5.
        assertEquals(331, loneColumnShift(1323))
        assertEquals(620, loneColumnShift(2480))
    }

    @Test fun thePageSaysWhatItsLastScreenHolds() {
        assertEquals(LoneColumnAnswer("/publication/OPS/a.xhtml", 3, true), parseLoneColumn("/publication/OPS/a.xhtml\n3\nlone"))
        assertEquals(LoneColumnAnswer("/a.xhtml", 0, false), parseLoneColumn("/a.xhtml\n0\nboth"))
        for (answer in listOf(null, "", "wait", "/a\n-1\nlone", "/a\nx\nlone")) assertNull(parseLoneColumn(answer))
    }

    @Test fun theAnswerIsForTheChapterItNames() {
        val answer = LoneColumnAnswer("/publication/OPS/b%C3%B6l%C3%BCm%201.xhtml", 0, true)
        assertTrue(answer.speaksFor("OPS/bölüm%201.xhtml"))
        assertTrue(answer.speaksFor("OPS/b%C3%B6l%C3%BCm%201.xhtml"))
        assertFalse(answer.speaksFor("OPS/1.xhtml"))
        assertFalse(LoneColumnAnswer("/OPS/xa.xhtml", 0, true).speaksFor("a.xhtml"))
    }

    @Test fun handwritingInTheHalfThatWouldLeaveThePageHoldsIt() {
        fun stroke(points: String) = mapOf("pts" to points)
        assertFalse(loneColumnHidesInk(emptyList()))
        assertFalse(loneColumnHidesInk(listOf(stroke("100,200 740,300"))))
        assertTrue(loneColumnHidesInk(listOf(stroke("100,200 740,300"), stroke("760,300 800,300"))))
    }
}
