package io.github.zaryob.fumiha.reader

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.engine.DocumentTimeline
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.initialCatalogState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PageRibbonTest {
    private val flowing = initialCatalogState()
        .withDocument(DocumentTimeline(pages = 9, chapters = emptyList(), passages = emptyList()))
        .update("r.epub" to true, "r.page" to 3)

    @Test fun onePageWearsTheRibbonOfItsOwnBookmark() {
        assertEquals(RibbonPages(false), flowing.update("r.bms" to listOf(2, 4)).ribbonPages(false))
        assertEquals(RibbonPages(true), flowing.update("r.bms" to listOf(3)).ribbonPages(false))
    }

    @Test fun twoPagesOfAFlowingBookAreToldApart() {
        val two = flowing.update("r.pos.total" to 40, "r.pos.starts" to listOf(1, 6, 11), "r.pos.at" to 11)
            .update("r.bms" to listOf(12), "r.pos.here" to listOf(12))
        assertEquals(RibbonPages(first = true, second = false, across = true), two.ribbonPages(true))
        assertEquals(RibbonPages(first = false, second = true, across = true), two.update("r.pos.far" to listOf(12)).ribbonPages(true))
        // Set in one column again, the page wears it whichever half it lies in.
        assertEquals(RibbonPages(true), two.update("r.pos.far" to listOf(12)).ribbonPages(false))
    }

    @Test fun twoPagesNumberedByTheBookItselfAreToldApart() {
        val two = flowing.update("r.bms" to listOf(3, 4), "r.pos.page" to 3, "r.pos.here" to listOf(3, 4), "r.pos.far" to listOf(4))
        assertEquals(RibbonPages(first = true, second = true, across = true), two.ribbonPages(true))
        assertEquals(RibbonPages(first = false, second = true, across = true), two.update("r.bms" to listOf(4)).ribbonPages(true))
        // One kept further down the same position hangs on the second page alone.
        val late = flowing.update("r.bms" to listOf(3), "r.pos.page" to 3, "r.pos.here" to listOf(3), "r.pos.far" to listOf(3))
        assertEquals(RibbonPages(first = false, second = true, across = true), late.ribbonPages(true))
    }

    @Test fun aLoneColumnInTheMiddleWearsTheRibbonOfOnePage() {
        val last = flowing.update("r.bms" to listOf(3), "r.pos.page" to 3, "r.pos.here" to listOf(3))
        // In its own place the column is the first of two pages.
        assertEquals(RibbonPages(first = true, second = false, across = true), last.ribbonPages(true))
        val alone = last.update("r.pos.lone" to true)
        assertEquals(RibbonPages(true), alone.ribbonPages(true))
        assertEquals(RibbonPages(true), alone.update("r.pos.far" to listOf(3)).ribbonPages(true))
        assertEquals(RibbonPages(false), alone.update("r.bms" to emptyList<Int>(), "r.pos.here" to emptyList<Int>()).ribbonPages(true))
    }

    @Test fun eachOfTwoFacingPagesHasItsOwnRibbon() {
        val base = initialCatalogState()
        val pdf = DemoBook(
            id = 2, t = "Gelgit ve Fenerler", a = "", f = "PDF", p = 0, series = "", sn = 0, tags = emptyList(), mb = 1.0, dir = "",
            last = 0, added = 2, pages = 6, fixed = true,
        )
        val facing = base.withCatalog(listOf(pdf), checkNotNull(base.catalog))
            .withDocument(DocumentTimeline(pages = 6, chapters = emptyList(), passages = emptyList()))
            .update("r.book" to 2, "r.page" to 1, "r.pdf.spread" to true, "r.pdf.zoom" to "fit", "r.landscape" to true, "r.bms" to listOf(2))
        assertEquals(RibbonPages(first = false, second = true, across = true), facing.ribbonPages(false))
    }

    @Test fun theRibbonHangsFromTheRightOfItsPage() {
        assertEquals(938f, ribbonLeft(1000f, 28f, 34f, across = false, second = false, rightToLeft = false))
        assertEquals(438f, ribbonLeft(1000f, 28f, 34f, across = true, second = false, rightToLeft = false))
        assertEquals(938f, ribbonLeft(1000f, 28f, 34f, across = true, second = true, rightToLeft = false))
        // Read from the right, the first page is the right one.
        assertEquals(938f, ribbonLeft(1000f, 28f, 34f, across = true, second = false, rightToLeft = true))
        assertEquals(438f, ribbonLeft(1000f, 28f, 34f, across = true, second = true, rightToLeft = true))
    }

    @Test fun columnsStandAcrossWhereThePlatformSetsThem() {
        fun across(columns: String, width: Float, height: Float, auto: Boolean = true, upright: Int? = 960) =
            flowColumnsAcross(columns, width, height, smallest = 800, autoSetsTwo = auto, uprightMin = upright)
        assertFalse(across("1", 1280f, 800f))
        assertTrue(across("2", 1280f, 800f))
        assertTrue(across("auto", 1280f, 800f))
        assertFalse(across("auto", 1280f, 800f, auto = false))
        assertFalse(across("auto", 800f, 1280f))
        assertTrue(across("2", 992f, 1323f))
        assertFalse(across("2", 992f, 1323f, upright = null))
    }

    @Test fun theColourIsTheBooksOwnAndInkWithoutColours() {
        val cloth = Color(0xFF0E6E6E)
        assertEquals(cloth, ribbonColour(cloth, Color.Black, colours = true, darkPage = false))
        assertEquals(Color.Black, ribbonColour(cloth, Color.Black, colours = false, darkPage = false))
        assertTrue(ribbonColour(cloth, Color.White, colours = true, darkPage = true).red > cloth.red)
    }

    private fun way(put: Boolean) = if (put) TargetBasedAnimation(ribbonWay(true), Float.VectorConverter, RIBBON_AWAY, 0f)
        else TargetBasedAnimation(ribbonWay(false), Float.VectorConverter, 0f, RIBBON_AWAY)

    private fun TargetBasedAnimation<Float, *>.at(ms: Int) = getValueFromNanos(ms * 1_000_000L)

    @Test fun theRibbonComesDownPastItsPlaceAndSettles() {
        val down = way(put = true)
        assertEquals(280, down.durationNanos / 1_000_000)
        assertEquals(RIBBON_AWAY, down.at(0))
        assertEquals(6f, down.at(196), 0.1f)
        assertTrue(down.at(240) in 0f..6f)
        assertEquals(0f, down.at(280))
        // It comes in quickly: more than half the way in the first quarter of the time.
        assertTrue(down.at(70) > RIBBON_AWAY / 2)
    }

    @Test fun theRibbonIsPulledBackUp() {
        val up = way(put = false)
        assertEquals(120, up.durationNanos / 1_000_000)
        assertTrue(up.at(60) > RIBBON_AWAY / 2)
        assertEquals(RIBBON_AWAY, up.at(120))
    }

    @Test fun aBookmarkLeavesThePlaceAsItIsAndATurnDoesNot() {
        val marked = flowing.update("r.bms" to listOf(3))
        assertEquals(flowing.ribbonPlace(), marked.ribbonPlace())
        assertNotEquals(marked.ribbonPlace(), marked.update("r.page" to 4).ribbonPlace())
        assertNotEquals(marked.ribbonPlace(), marked.update("r.part" to 2).ribbonPlace())
        assertNotEquals(marked.ribbonPlace(), marked.update("r.book" to 2).ribbonPlace())
    }

    /** A book of flowing text on the screen. */
    private val novel = initialCatalogState().let { base ->
        val book = DemoBook(
            id = 3, t = "Tuz", a = "", f = "EPUB", p = 0, series = "", sn = 0, tags = emptyList(), mb = 1.0, dir = "",
            last = 0, added = 3, pages = 9, fixed = false,
        )
        base.withCatalog(listOf(book), checkNotNull(base.catalog)).update("r.book" to 3, "r.epub" to true)
    }

    @Test fun aNormalAndAWideMarginKeepTheWholeRibbon() {
        for (margin in listOf(46, 56, 66, 96, 140)) assertEquals(null, novel.update("r.f.margin" to margin).narrowMargins(3, engine = true), "$margin")
        assertEquals(RibbonSize(24.dp, 38.dp, 14.dp), phoneRibbon(null))
    }

    @Test fun aNarrowMarginHoldsTheRibbonBesideTheText() {
        for (margin in 24..44 step 4) {
            val margins = checkNotNull(novel.update("r.f.margin" to margin).narrowMargins(3, engine = true))
            val ribbon = phoneRibbon(margins)
            assertTrue(ribbon.width >= 7.dp, "$margin")
            assertTrue((ribbon.end + ribbon.width).value <= margins.side, "$margin")
            assertEquals(38f / 24f, ribbon.height / ribbon.width, 0.001f)
        }
        // At the narrow setting it ends beside the first line, whose hanging hyphen lies lower.
        assertTrue(phoneRibbon(RibbonMargins(24 * 20f / 56f, null)).height < 12.dp)
    }

    @Test fun theNarrowestMarginStillHasARibbon() {
        val ribbon = phoneRibbon(RibbonMargins(8 * 20f / 56f, null))
        assertEquals(7.dp, ribbon.width)
        assertEquals(0.dp, ribbon.end)
    }

    @Test fun aRibbonEndsAboveTheFirstLineWhereTheTopMarginIsKnown() {
        // Text set by the app itself keeps the whole setting at its side and 22 dp above it.
        val text = checkNotNull(novel.update("r.f.margin" to 24, "r.f.marginTop" to 0).narrowMargins(3, engine = false))
        assertEquals(RibbonMargins(24f, 22f), text)
        assertTrue(phoneRibbon(text).height.value <= 22.001f)
        assertTrue(phoneRibbon(RibbonMargins(15f, 16f)).height.value <= 16.001f)
        assertEquals(RibbonMargins(24f, 40f), novel.update("r.f.margin" to 24, "r.f.marginTop" to 40).narrowMargins(3, engine = false))
    }

    @Test fun aPageThatIsNoFlowingTextKeepsTheWholeRibbon() {
        val pdf = DemoBook(
            id = 2, t = "Gelgit", a = "", f = "PDF", p = 0, series = "", sn = 0, tags = emptyList(), mb = 1.0, dir = "",
            last = 0, added = 2, pages = 6, fixed = true,
        )
        val base = initialCatalogState()
        val fixed = base.withCatalog(listOf(pdf), checkNotNull(base.catalog)).update("r.book" to 2, "r.f.margin" to 24)
        assertEquals(null, fixed.narrowMargins(2, engine = false))
        assertEquals(24f, fixed.update("r.pdf.layout" to "reflow").narrowMargins(2, engine = false)?.side)
    }

    @Test fun aNarrowPageWearsTheRibbonOnItsOwnCorner() {
        assertEquals(Offset(360f, 0f), ribbonCorner(360f, null))
        assertEquals(Offset(300f, 0f), ribbonCorner(360f, Rect(60f, 0f, 300f, 700f)))
        assertEquals(Offset(360f, 120f), ribbonCorner(360f, Rect(0f, 120f, 360f, 600f)))
        // Zoomed in, the paper reaches past the view, and the ribbon stays where it can be seen.
        assertEquals(Offset(360f, 0f), ribbonCorner(360f, Rect(-200f, -300f, 700f, 900f)))
    }
}
