package io.github.zaryob.fumiha.core.ui

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The cloth a book takes from the colours of its cover. */
class BookClothTest {
    @BeforeTest
    fun onAColourScreen() = useLook(eInk = false)

    @AfterTest
    fun backToTheStart() = useLook(eInk = true)

    private fun cover(vararg parts: Pair<Int, Int>): IntArray =
        parts.flatMap { (colour, count) -> List(count) { 0xFF000000.toInt() or colour } }.toIntArray()

    @Test
    fun aCoverTakesTheClothNearestToItsStrongestColour() {
        assertEquals(ClothBrick, clothOf(cover(0xD02818 to 70, 0xFFFFFF to 30)))
        assertEquals(ClothSaffron, clothOf(cover(0xFFC830 to 60, 0x101010 to 40)))
        assertEquals(ClothPine, clothOf(cover(0x2E8B57 to 80, 0xEEEEEE to 20)))
        assertEquals(ClothSea, clothOf(cover(0x10A0B0 to 50, 0xFFFFFF to 50)))
        assertEquals(ClothPlum, clothOf(cover(0x902080 to 50, 0xFFFFFF to 50)))
    }

    @Test
    fun aBrightBlueAndADarkBlueTakeDifferentCloths() {
        assertEquals(ClothTile, clothOf(cover(0x2060D0 to 100)))
        assertEquals(ClothNight, clothOf(cover(0x1A2448 to 100)))
    }

    @Test
    fun aFewVividPixelsWinOverManyDullOnes() {
        assertEquals(ClothBrick, clothOf(cover(0xE02010 to 30, 0x6A7A70 to 40, 0xFFFFFF to 30)))
    }

    @Test
    fun aCoverWithoutColourTakesCoal() {
        assertEquals(ClothCoal, clothOf(cover(0xFFFFFF to 50, 0x202020 to 30, 0x808080 to 20)))
        assertEquals(ClothCoal, clothOf(cover(0xFFFFFF to 97, 0xE02010 to 3)))
        assertEquals(ClothCoal, clothOf(IntArray(0)))
    }

    @Test
    fun aNotebookKeepsItsColourWhereNoClothHasItsName() {
        assertEquals(ClothTile, notebookCloth("#2E5E8E"))
        assertEquals(parsePaperInkColor("#6E473B"), notebookCloth("#6E473B").color)
        assertEquals(parsePaperInkColor("#E4DFD3"), notebookCloth("#E4DFD3").color)
    }
}
