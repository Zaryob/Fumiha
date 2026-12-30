package io.github.zaryob.fumiha.reader

import androidx.compose.ui.graphics.Color
import io.github.zaryob.fumiha.core.ui.greyFor
import io.github.zaryob.fumiha.core.ui.parsePaperInkColor
import io.github.zaryob.fumiha.ink.StrokeData
import io.github.zaryob.fumiha.ink.notebookInkColor
import io.github.zaryob.fumiha.ink.penPalette16
import kotlin.test.Test
import kotlin.test.assertEquals

/** What is written in white can be seen on a light page, and is white again on a dark one. */
class WhiteInkOnLightPageTest {
    private val darkInk = Color(0xFF1E1D1B)
    private val whites = listOf("#FFF", "#FFFFFF", "#F2EFE9", "#f2efe9", "#ECEAE4", "#FAFAFA")
    private val writing = listOf("", "pen", "brush", "ballpoint", "pencil", "charcoal", "calligraphy", "shapes", "underline", "strike", "textbox", "fill")

    @Test fun whiteAndNearlyWhiteWritingIsDarkOnALightPage() {
        for (hex in whites) for (colorScreen in listOf(true, false)) for (mono in listOf(true, false)) {
            // A black-and-white panel shows that black as its own grey.
            val shown = if (colorScreen) darkInk else greyFor(darkInk)
            for (tool in writing) assertEquals(shown, strokeInkShown(tool, hex, colorScreen, nightMode = false, mono = mono), "$tool $hex")
            assertEquals(darkInk, notebookInkShown(hex, colorScreen, dark = false, mono = mono), hex)
            // The line under the pen has the colour it keeps when the pen lifts.
            assertEquals(darkInk, notebookLiveInk("pen", hex, colorScreen, dark = false, mono = mono), hex)
        }
    }

    @Test fun aNightPageShowsItWhite() {
        for (hex in listOf("#FFF", "#FFFFFF", "#F2EFE9")) for (tool in writing) {
            assertEquals(parsePaperInkColor(hex), strokeInkShown(tool, hex, colorScreen = true, nightMode = true, mono = false), "$tool $hex")
            assertEquals(parsePaperInkColor(hex), notebookInkShown(hex, colorScreen = true, dark = true), hex)
        }
    }

    @Test fun everyOtherColourStaysAsItIs() {
        for ((hex, name) in penPalette16.dropLast(1) + ("#FFFF00" to "yellow") + ("#8C867C" to "grey")) for (night in listOf(true, false)) {
            assertEquals(hex, inkForLightPaper("pen", hex), name)
            assertEquals(resolveDisplayInkColor(hex, true, night), strokeInkShown("pen", hex, colorScreen = true, nightMode = night, mono = false), name)
        }
    }

    @Test fun aHighlighterKeepsItsColour() {
        for (hex in whites) {
            assertEquals(resolveDisplayInkColor(hex, true, false), strokeInkShown("marker", hex, colorScreen = true, nightMode = false, mono = false), hex)
            assertEquals(highlighterGrey("marker", hex), strokeInkShown("marker", hex, colorScreen = false, nightMode = false, mono = true), hex)
            val kept = notebookInkColor("marker", hex)
            assertEquals(parsePaperInkColor(kept), notebookInkShown(kept, colorScreen = true, dark = false), hex)
        }
    }

    @Test fun aFileIsDrawnInTheColourTheInkIsKeptIn() {
        assertEquals(Color(0xFFF2EFE9), notebookInkShown("#F2EFE9", colorScreen = true, dark = false, asKept = true))
        assertEquals(Color(0xFFF2EFE9), strokeInkShown("pen", "#F2EFE9", colorScreen = true, nightMode = false, mono = false, asKept = true))
    }

    @Test fun onlyAWhiteHighlighterEndsThePictureOfThePagesInk() {
        fun stroke(kind: String, hex: String) = StrokeData(3f, hex, emptyList(), kind)
        val ink = listOf(stroke("pen", "#1E1D1B"), stroke("pen", "#F2EFE9"), stroke("marker", "#F2EFE9"), stroke("pen", "#1E1D1B"))
        assertEquals(2, bakedInkCount(ink, nightMode = false))
        assertEquals(4, bakedInkCount(ink, nightMode = true))
    }
}
