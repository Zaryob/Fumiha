package io.github.zaryob.fumiha.state

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BookWordsTest {
    private val one = BookWords(listOf("Deniz fenere\n\nvuruyordu. Gece uzundu.", "Sabah deniz duruldu. Gece uzundu."))

    @Test fun wordsAreFoundWhateverStandsBetweenThem() {
        val found = one.find("fenere vuruyordu", "", "", 0.0)
        assertEquals(0, found?.chapter)
        assertEquals(5.0 / 32, found?.at)
        assertNull(one.find("martı", "", "", 0.5))
        assertNull(one.find(" ", "a", "b", 0.5))
    }

    @Test fun repeatedWordsAreToldApartByWhatStandsAroundThemThenByTheirPlace() {
        assertEquals(1, one.find("Gece uzundu", "duruldu. ", ".", 0.0)?.chapter)
        assertEquals(0, one.find("Gece uzundu", "", "", 0.3)?.chapter)
        assertEquals(1, one.find("Gece uzundu", "", "", 0.9)?.chapter)
    }

    @Test fun theSameWordsAreFoundInABookCutOtherwise() {
        val other = BookWords(listOf("Deniz fenere", "vuruyordu. Gece uzundu. Sabah", "deniz duruldu. Gece uzundu."))
        assertEquals(2, other.find("Gece uzundu", "duruldu.", "", 0.8)?.chapter)
    }
}
