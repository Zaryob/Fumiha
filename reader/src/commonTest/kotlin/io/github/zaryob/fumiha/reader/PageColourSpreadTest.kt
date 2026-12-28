package io.github.zaryob.fumiha.reader

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import io.github.zaryob.fumiha.state.initialCatalogState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PageColourSpreadTest {
    private val day = initialCatalogState().update("screen" to "reader", "r.bg" to "doc", "r.night" to false)
    private val night = day.reduce("set:r.bg:night")

    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF121212.toInt()
    private fun page(dark: Int) = IntArray(100) { if (it < dark) black else white }

    @Test
    fun onlyAnotherColourWaitsForThePicture() {
        for (colour in listOf("light", "sepia", "night")) assertTrue(day.changesPageColour("set:r.bg:$colour"), colour)
        assertFalse(day.changesPageColour("set:r.bg:doc"))
        assertFalse(night.changesPageColour("set:r.bg:night"))
        assertTrue(night.changesPageColour("set:r.bg:doc"))
        assertTrue(day.changesPageColour("set:r.night:true"))
        assertFalse(day.changesPageColour("set:r.night:false"))
        assertTrue(day.changesPageColour("quick:night"))
        assertTrue(day.changesPageColour("theme:Gece"))
        assertFalse(day.changesPageColour("theme:Ferah"))
        assertFalse(day.changesPageColour("set:r.f.size:20"))
        assertFalse(day.changesPageColour("turn:1"))
    }

    @Test
    fun theOpenLookBringsTheColourInReach() {
        assertTrue(day.update("r.menu" to true, "r.panel" to "look").pageColourInReach())
        assertFalse(day.update("r.menu" to true, "r.panel" to "toc").pageColourInReach())
        assertFalse(day.update("r.menu" to false, "r.panel" to "look").pageColourInReach())
    }

    @Test
    fun aPageFoundAnewIsNotATurn() {
        val epub = day.update("r.page" to 7, "r.turned" to 0)
        assertEquals(epub.turnsMade(), epub.update("r.page" to 8).turnsMade())
        assertNotEquals(epub.turnsMade(), epub.update("r.turned" to 1).turnsMade())
        val pdf = day.update("r.page" to 7, "r.turned" to null)
        assertNotEquals(pdf.turnsMade(), pdf.update("r.page" to 8).turnsMade())
        assertNotEquals(pdf.turnsMade(), pdf.update("r.turns" to 1).turnsMade())
    }

    @Test
    fun theCircleReachesTheFarthestCorner() {
        val size = Size(300f, 400f)
        assertEquals(500f, spreadRadius(Offset(0f, 0f), size))
        assertEquals(500f, spreadRadius(Offset(300f, 400f), size))
        assertEquals(250f, spreadRadius(Offset(150f, 200f), size))
    }

    @Test
    fun thePageIsNewOnceItHasChangedAndStandsStill() {
        val before = page(dark = 0)
        // Nothing yet, then the status line alone: the words are still in the old colour.
        assertFalse(pageRepainted(before, page(0), page(0)))
        assertFalse(pageRepainted(before, page(5), page(5)))
        // Changed, but still changing.
        assertFalse(pageRepainted(before, null, page(90)))
        assertFalse(pageRepainted(before, page(5), page(90)))
        assertTrue(pageRepainted(before, page(90), page(90)))
        // Beside a notebook only the book's share of the screen changes.
        assertTrue(pageRepainted(before, page(30), page(30)))
    }

    @Test
    fun thePalestPaperIsToldFromWhite() {
        val pale = IntArray(4) { 0xFFF7F7F5.toInt() }
        assertEquals(1f, changedShare(IntArray(4) { white }, pale))
        assertEquals(0f, changedShare(pale, pale))
    }
}
