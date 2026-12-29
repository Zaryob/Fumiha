package io.github.zaryob.fumiha

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** On which of two pages standing across a bookmark of an EPUB lies. */
class EpubBookmarkPagesTest {
    private val two = EpubColumns(columns = 2, screens = 10)

    private fun on(vararg shares: Double, start: Double = 0.3, layout: EpubColumns? = two, file: String = "a.xhtml") =
        epubScreenBookmarks(shares.withIndex().associate { (index, share) -> index + 1 to EpubBookmarkSpot("a.xhtml", share) }, file, start, layout)

    @Test fun aBookmarkIsOnTheHalfItsPlaceFallsIn() {
        assertEquals(EpubScreenBookmarks(here = listOf(1, 2), far = listOf(2)), on(0.32, 0.37))
        // The screens before and after have their own.
        assertEquals(EpubScreenBookmarks(), on(0.29, 0.41))
    }

    @Test fun aBookmarkAtAColumnsEdgeIsInTheColumnThatBeginsThere() {
        assertEquals(EpubScreenBookmarks(listOf(1), emptyList()), on(0.3))
        assertEquals(EpubScreenBookmarks(listOf(1), listOf(1)), on(0.35))
        // The next screen's first line is not on this one.
        assertEquals(EpubScreenBookmarks(), on(0.4))
        // A share written down a hair short of the edge it was taken at.
        assertEquals(EpubScreenBookmarks(listOf(1), emptyList()), on(0.29999))
        assertEquals(EpubScreenBookmarks(listOf(1), listOf(1)), on(0.34999))
        assertEquals(EpubScreenBookmarks(), on(0.39999))
        // One put where any screen begins is on that screen's first page.
        for (screens in listOf(3, 7, 41, 113)) for (screen in 0 until screens) {
            val start = screen.toDouble() / screens
            assertEquals(EpubScreenBookmarks(listOf(1), emptyList()), on(start, start = start, layout = EpubColumns(2, screens)))
        }
    }

    @Test fun oneColumnSaysNothingOfItsBookmarks() {
        assertEquals(EpubScreenBookmarks(), on(0.3, 0.37, layout = EpubColumns(1, 10)))
        assertEquals(EpubScreenBookmarks(), on(0.3, 0.37, layout = null))
    }

    @Test fun aChapterShownWholeBeginsOnItsFirstPage() {
        val whole = EpubColumns(2, 1)
        assertEquals(EpubScreenBookmarks(listOf(1, 2), listOf(2)), on(1.0, 0.6, start = 1.0, layout = whole))
    }

    @Test fun anotherChaptersBookmarksAreNotHere() = assertEquals(EpubScreenBookmarks(), on(0.32, file = "b.xhtml"))

    @Test fun theChapterSaysHowItIsLaidOut() {
        assertEquals(EpubColumns(2, 14), parseEpubColumns("/book/OPS/ch%201.xhtml\n2\n14", "OPS/ch%201.xhtml"))
        assertNull(parseEpubColumns("/book/OPS/ch2.xhtml\n2\n14", "OPS/ch1.xhtml"))
        assertNull(parseEpubColumns("", "OPS/ch1.xhtml"))
        assertNull(parseEpubColumns(null, "OPS/ch1.xhtml"))
        assertNull(parseEpubColumns("/OPS/ch1.xhtml\n2\n0", "OPS/ch1.xhtml"))
    }
}
