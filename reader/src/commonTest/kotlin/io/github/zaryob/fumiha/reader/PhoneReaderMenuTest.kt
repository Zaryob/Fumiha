package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertEquals

class PhoneReaderMenuTest {
    // The library's button is 90 wide with its word and the bookmark's 80; the other words take 150; an icon alone is 48.
    private fun step(available: Float) = phoneActionRowStep(available, library = 90f, bookmark = 80f, words = 150f, icon = 48f)

    @Test fun everyWordStaysWhereTheRowHoldsThem() {
        assertEquals(0, step(320f))
        assertEquals(0, step(400f))
    }

    @Test fun theWayBackLosesItsWordFirst() {
        assertEquals(1, step(319f))
        assertEquals(1, step(278f))
    }

    @Test fun theBookmarkLosesItsWordNext() {
        assertEquals(2, step(277f))
        assertEquals(2, step(246f))
    }

    @Test fun onlyIconsAreLeftWhereNoWordFits() {
        assertEquals(3, step(245f))
    }

    @Test fun aPageWithoutTheStripIsASheetOverTheMenu() {
        fun sheet(panel: String, more: String = "", onSide: Boolean = false, split: Boolean = false) = phoneMenuSheet(panel, more, onSide, split)
        assertEquals(true, sheet("look"))
        assertEquals(true, sheet(OPEN_BOOKS_PANEL))
        assertEquals(true, sheet("more"))
        assertEquals(true, sheet("more", PLACE_PAGE))
        assertEquals(true, sheet("split", split = true))
        // The menu at rest, a page over the strip, and any page opened for the book beside this one stay the menu.
        assertEquals(false, sheet(""))
        assertEquals(false, sheet("more", "share"))
        assertEquals(false, sheet("split"))
        assertEquals(false, sheet("look", onSide = true))
    }

    @Test fun aStepRowShowsAsManyDecimalsAsItsStepHas() {
        assertEquals("19", stepValueText(19.0, 1.0))
        assertEquals("24", stepValueText(24.0, 4.0))
        assertEquals("1.55", stepValueText(1.55, .05))
        assertEquals("1,30", stepValueText(1.3, .05, ','))
        assertEquals("0.3", stepValueText(0.30000000000000004, .1))
        assertEquals("0.07", stepValueText(0.07, .01))
        assertEquals("0.0", stepValueText(-0.0, .1))
    }

    @Test fun aLineSpacingNearANamedOneIsThatOne() {
        assertEquals(1.3, lineSpacingPreset(1.3))
        assertEquals(1.55, lineSpacingPreset(1.5))
        assertEquals(1.8, lineSpacingPreset(1.85))
        assertEquals(null, lineSpacingPreset(1.4))
        assertEquals(null, lineSpacingPreset(2.2))
    }

    @Test fun withoutTheWayBackItsRoomIsTheOthers() {
        fun step(available: Float) = phoneActionRowStep(available, library = 0f, bookmark = 80f, words = 150f, icon = 48f)
        assertEquals(0, step(230f))
        assertEquals(2, step(229f))
        assertEquals(2, step(198f))
        assertEquals(3, step(197f))
    }

    @Test fun theChapterGoesUnderTheNameWhereOneLineDoesNotHoldBoth() {
        fun below(available: Float, chapter: Float = 90f, clock: Float = 70f) = phoneChapterBelow(available, name = 140f, chapter, clock, gap = 12f)
        assertEquals(false, below(312f))
        assertEquals(true, below(311f))
        assertEquals(false, below(230f, clock = 0f))
        // Without a chapter there is nothing to put under the name.
        assertEquals(false, below(100f, chapter = 0f))
    }

    @Test fun writeActionIsNotDuplicatedInMoreListWhenShownInMainBar() {
        assertEquals(false, showsWriteInMoreList(canWrite = true, penInMainBar = true))
        assertEquals(true, showsWriteInMoreList(canWrite = true, penInMainBar = false))
        assertEquals(false, showsWriteInMoreList(canWrite = false, penInMainBar = false))
    }
}
