package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertEquals

/** What stands in the place of a notebook's sheet, and so goes back to it. */
class NotebookSheetStageTest {
    @Test fun thePapersANewNotebookAndTheHighlightsOfAPhoneTakeTheSheetsPlace() {
        assertEquals("template", inSheetsPlace("template", highlights = false, widthDp = 390))
        assertEquals("new", inSheetsPlace("new", highlights = true, widthDp = 390))
        assertEquals("highlights", inSheetsPlace("", highlights = true, widthDp = 390))
    }

    @Test fun besideTheSheetTheHighlightsLeaveItWhereItIs() {
        assertEquals("", inSheetsPlace("", highlights = true, widthDp = 800))
        assertEquals("", inSheetsPlace("choose", highlights = false, widthDp = 390))
        assertEquals("", inSheetsPlace("", highlights = false, widthDp = 390))
    }
}
