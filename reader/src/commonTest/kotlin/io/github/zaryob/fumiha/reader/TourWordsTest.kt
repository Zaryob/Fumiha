package io.github.zaryob.fumiha.reader

import androidx.compose.ui.text.font.FontWeight
import kotlin.test.Test
import kotlin.test.assertEquals

class TourWordsTest {
    @Test
    fun aTabletSaysItsStepsInBoldALittleLarger() {
        assertEquals(TourWords(18, 25, FontWeight.Bold, FontWeight.Medium), tourWords(tablet = true, last = false))
        assertEquals(TourWords(17, 25, FontWeight.Bold, FontWeight.Medium), tourWords(tablet = true, last = true))
    }

    @Test
    fun elsewhereTheCardKeepsItsLightWords() {
        assertEquals(TourWords(16, 23, null, FontWeight.SemiBold), tourWords(tablet = false, last = false))
        assertEquals(TourWords(17, 25, null, FontWeight.SemiBold), tourWords(tablet = false, last = true))
    }
}
