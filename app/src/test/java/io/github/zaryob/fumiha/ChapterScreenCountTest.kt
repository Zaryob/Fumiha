package io.github.zaryob.fumiha

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * A chapter's screens are what the person turns, not what the book calls positions. The measure
 * comes from the page, and the reader knows how it is turned: across, never down, even where the
 * lines themselves run down the page and the place counts leftwards.
 */
class ChapterScreenCountTest {
    @Test
    fun aShortChapterOnAnUprightPhoneIsCountedAcross() {
        // A 1080-wide view and a chapter of two screens lying side by side. The page is taller
        // than the chapter is wide, so its length alone would have called the book vertical.
        assertEquals(1 to 2, screenCount(width = 1080, scrollWidth = 2160, scrollX = 0))
        assertEquals(2 to 2, screenCount(width = 1080, scrollWidth = 2160, scrollX = 1080))
    }

    @Test
    fun twoColumnsSideBySideAreOneScreenPerTurn() {
        // A wide view holds two columns at once; one turn is the whole width, so the chapter has
        // two screens, not four.
        assertEquals(1 to 2, screenCount(width = 1620, scrollWidth = 3240, scrollX = 0))
        assertEquals(2 to 2, screenCount(width = 1620, scrollWidth = 3240, scrollX = 1620))
    }

    @Test
    fun aBookInVerticalLinesIsCountedAcrossItsColumnsToo() {
        // Vertical writing runs its columns leftwards, so the place counts from the right edge and
        // the scroll is negative. The screen is still one view wide.
        assertEquals(1 to 3, screenCount(width = 1080, scrollWidth = 3240, scrollX = 0))
        assertEquals(2 to 3, screenCount(width = 1080, scrollWidth = 3240, scrollX = -1080))
        assertEquals(3 to 3, screenCount(width = 1080, scrollWidth = 3240, scrollX = -2160))
    }

    @Test
    fun theAnswerIsReadAsThePageWroteIt() {
        assertEquals(2 to 3, screenCountOf("\"1080,2400,3240,2400,1080,0\""))
        assertNull(screenCountOf(""))
        assertNull(screenCountOf("1080,2400"))
        // A view with no width laid out nothing to count.
        assertNull(screenCountOf("0,2400,2160,2400,0,0"))
        assertNull(screenCountOf("1080,2400,nonsense,2400,0,0"))
    }

    @Test
    fun aChapterThatFitsOneScreenSaysOneOfOne() {
        assertEquals(1 to 1, screenCount(width = 1080, scrollWidth = 1080, scrollX = 0))
    }
}
