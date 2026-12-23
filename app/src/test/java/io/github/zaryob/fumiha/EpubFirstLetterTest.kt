package io.github.zaryob.fumiha

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EpubFirstLetterTest {
    @Test
    fun thePageNamesTheScreenALetterIsOn() {
        val place = epubLetterPlace("\"1,3,842\"")!!
        assertEquals(EpubLetterPlace(1, 3, 842), place)
        assertEquals(1.0 / 3, place.share, 1e-9)
    }

    @Test
    fun aPageThatCannotSayNamesNone() {
        for (answer in listOf(null, "", "\"\"", "null", "3,3,1", "-1,2,1", "1,2", "a,b,c", "0,0,0", "0,1,-1")) assertNull(answer, epubLetterPlace(answer))
    }

    @Test
    fun aLetterHoldsOnlyForThePageItWasSeenOn() {
        val letter = EpubFirstLetter("c2.xhtml", 842, 0.5, 1, 1860, 2370)
        assertTrue(letter.stillAt("c2.xhtml", 0.5))
        assertFalse(letter.stillAt("c2.xhtml", 0.0))
        assertFalse(letter.stillAt("c3.xhtml", 0.5))
        assertTrue(letter.shownAt(1860, 2370))
        assertFalse(letter.shownAt(930, 2370))
    }
}
