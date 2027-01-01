package io.github.zaryob.fumiha.reader

import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.state.readerPenTips
import kotlin.test.Test
import kotlin.test.assertEquals

class PhonePenBarTest {
    @Test
    fun everyTipHasExactlyOneChoice() {
        assertEquals(readerPenTips.sorted(), phoneTipRows.flatten().sorted())
    }

    @Test
    fun shortcutsAlwaysSelectTheirOwnSavedSlot() {
        for (count in 2..5) {
            assertEquals(listOf("penPreset:0"), phonePenPick(0, count))
            assertEquals(listOf("penPreset:1"), phonePenPick(1, count))
        }
    }

    @Test
    fun missingSecondPenCreatesAHighlighter() {
        assertEquals(listOf("penPresetAdd", "penPresetTip:marker", "set:r.pen.color:#D4A017", "penFold"), phonePenPick(1, 1))
    }

    @Test
    fun theBarStandsAtTheFootUntilItIsSentElsewhere() {
        assertEquals("bottom", phonePenDock("", "right"))
        assertEquals("top", phonePenDock("top", "right"))
        assertEquals("left", phonePenDock("side", "left"))
    }

    @Test
    fun thePenInHandStandsOverTheOthersButNotOnEInk() {
        assertEquals(4.dp, savedPenRise(chosen = true, upright = false, eInk = false))
        assertEquals(0.dp, savedPenRise(chosen = false, upright = false, eInk = false))
        assertEquals(0.dp, savedPenRise(chosen = true, upright = false, eInk = true))
        // Down the side the pens stand one under the other, and none is moved out of its place.
        assertEquals(0.dp, savedPenRise(chosen = true, upright = true, eInk = false))
    }
}
