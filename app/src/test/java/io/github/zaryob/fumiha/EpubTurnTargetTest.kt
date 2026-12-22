package io.github.zaryob.fumiha

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Where a turn of the page brings an EPUB, told before the engine says so, so the page's ink comes with it. */
class EpubTurnTargetTest {
    private val files = listOf("c1.xhtml", "c2.xhtml", "c3.xhtml")
    private val known = mapOf("c1.xhtml" to 3)

    private fun turn(file: String, screen: Int, screens: Int, forward: Boolean) =
        epubTurnTarget(files, file, screen, screens, forward) { known[it] }

    @Test fun insideAChapterItIsTheScreenBeside() {
        assertEquals(EpubTurnTarget("c2.xhtml", 0.5, 1), turn("c2.xhtml", 0, 2, forward = true))
        assertEquals(EpubTurnTarget("c2.xhtml", 0.0, 0), turn("c2.xhtml", 1, 2, forward = false))
        assertEquals(EpubTurnTarget("c1.xhtml", 2.0 / 3, 2), turn("c1.xhtml", 1, 3, forward = true))
    }

    @Test fun pastAChaptersEndItIsTheHeadOfTheNext() {
        assertEquals(EpubTurnTarget("c3.xhtml", 0.0, 0), turn("c2.xhtml", 1, 2, forward = true))
        assertEquals(EpubTurnTarget("c2.xhtml", 0.0, 0), turn("c1.xhtml", 2, 3, forward = true))
    }

    @Test fun beforeAChaptersHeadItIsTheLastScreenOfTheOneBeforeOnceThatIsKnown() {
        assertEquals(EpubTurnTarget("c1.xhtml", 2.0 / 3, 2), turn("c2.xhtml", 0, 2, forward = false))
        // A chapter not laid out yet has not said how many screens it takes: nothing is named.
        assertNull(turn("c3.xhtml", 0, 1, forward = false))
    }

    @Test fun atEitherEndOfTheBookAndWithoutACountNothingIsNamed() {
        assertNull(turn("c3.xhtml", 0, 1, forward = true))
        assertNull(turn("c1.xhtml", 0, 3, forward = false))
        assertNull(turn("c2.xhtml", 0, 0, forward = true))
        assertNull(turn("cx.xhtml", 0, 1, forward = true))
    }
}
