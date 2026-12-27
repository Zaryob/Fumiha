package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertEquals

class PhonePenBarTest {
    private val saved = listOf("pen", "marker", "brush")

    @Test
    fun aPenThatIsOutOpensItsOwnSettings() {
        assertEquals(listOf("penPreset:2"), phonePenPick(marker = false, tips = saved, slot = 2, tool = "brush"))
        assertEquals(listOf("penPreset:1"), phonePenPick(marker = true, tips = saved, slot = 1, tool = "marker"))
    }

    @Test
    fun penAndHighlighterEachTakeOneOfTheirKind() {
        assertEquals(listOf("penPreset:1"), phonePenPick(marker = true, tips = saved, slot = 2, tool = "brush"))
        assertEquals(listOf("penPreset:0"), phonePenPick(marker = false, tips = saved, slot = 1, tool = "marker"))
        // After the eraser the pen that was writing before it comes back, not the first of the row.
        assertEquals(listOf("penPreset:2"), phonePenPick(marker = false, tips = saved, slot = 2, tool = "eraser"))
    }

    @Test
    fun aHighlighterIsAddedWhereNoneIsSavedAndThereIsRoom() {
        assertEquals("penPresetAdd", phonePenPick(marker = true, tips = listOf("pen"), slot = 0, tool = "pen").first())
        assertEquals(listOf("penTool:marker"), phonePenPick(marker = true, tips = List(5) { "pen" }, slot = 0, tool = "pen"))
    }

    @Test
    fun theBarStandsAtTheFootUntilItIsSentElsewhere() {
        assertEquals("bottom", phonePenDock("", "right"))
        assertEquals("top", phonePenDock("top", "right"))
        assertEquals("left", phonePenDock("side", "left"))
    }
}
