package io.github.zaryob.fumiha.reader

import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.ClothStripWidth
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.initialCatalogState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TabletStripTest {
    private fun library(kind: String) = initialCatalogState().let { base ->
        val book = DemoBook(
            id = 3, t = "Tuz", a = "", f = kind, p = 0, series = "", sn = 0, tags = emptyList(), mb = 1.0, dir = "",
            last = 0, added = 3, pages = 9, fixed = kind == "PDF",
        )
        base.withCatalog(listOf(book), checkNotNull(base.catalog)).update("r.book" to 3, "r.epub" to (kind == "EPUB"))
    }

    /** The pages of a tablet lying down, standing and with one page above the other, at each stop: the band has no part in them. */
    @Test fun thePagesMeetInTheMiddleOfTheBandAndGiveItNoRoom() {
        for (extent in listOf(1150.dp, 862.dp, 1280.dp, 800.dp)) for (stop in SplitStop.entries) for (bookFirst in listOf(true, false)) {
            val panes = splitGeometry(extent, null, stop.bookShare, bookFirst)
            assertEquals(extent.value * stop.bookShare, panes.book.value, 0.01f)
            assertEquals(extent.value, (panes.book + panes.notebook).value, 0.01f)
            assertEquals((if (bookFirst) panes.book else panes.notebook).value, panes.divider.value, 0.01f)
        }
    }

    /** The engine's side margin at the narrowest setting that gets the wide band, 25 of 56 parts of 20 dp. */
    @Test fun theBandStaysOffTheWordsWhereverItIsWide() {
        assertTrue((ClothStripWidth / 2).value < 25f * 20f / 56f)
        // One above the other, the lower page's first line is kept clear of the handle.
        assertTrue(ClothStripWidth / 2 < StackedHeadRoom)
    }

    @Test fun theNarrowestMarginKeepsThePlainBand() {
        val novel = library("EPUB")
        for (margin in listOf(8, 20, 24)) assertFalse(novel.update("r.f.margin" to margin).marginHoldsStrip(3), "$margin")
        for (margin in listOf(28, 56, 96)) assertTrue(novel.update("r.f.margin" to margin).marginHoldsStrip(3), "$margin")
    }

    @Test fun aPrintedPageHasNoMarginToChoose() {
        assertTrue(library("PDF").update("r.f.margin" to 8).marginHoldsStrip(3))
    }
}
