package io.github.zaryob.fumiha.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class BoxMarkRecordTest {
    private fun record(style: String) =
        """{"v":1,"page":3,"text":"the birds","style":"$style","underline":${markSaysUnderline(style)},"hlc":2,"boxes":[]}"""

    @Test
    fun aFrameIsReadBackWithItsColour() {
        val mark = assertNotNull(readMarkRecord(record("box")))
        assertEquals("box", mark.style)
        assertEquals(2, mark.colorIndex)
    }

    /** An app from before frames goes by "underline" where it does not know the style; an unknown one here stands for that. */
    @Test
    fun anAppThatDoesNotKnowFramesShowsAHighlightOfTheSameColour() {
        assertFalse(markSaysUnderline("box"))
        val mark = assertNotNull(readMarkRecord(record("box").replace("\"style\":\"box\"", "\"style\":\"later\"")))
        assertEquals("highlight", mark.style)
        assertEquals(2, mark.colorIndex)
    }

    @Test
    fun theOtherMarksAreWrittenAndReadAsBefore() {
        for (style in listOf("underline", "strike", "wavy")) {
            assertTrue(markSaysUnderline(style))
            assertEquals(style, readMarkRecord(record(style))?.style)
        }
        assertFalse(markSaysUnderline("highlight"))
        assertEquals("highlight", readMarkRecord(record("highlight"))?.style)
        assertEquals("underline", readMarkRecord("""{"page":3,"text":"the birds","underline":true}""")?.style)
    }
}
