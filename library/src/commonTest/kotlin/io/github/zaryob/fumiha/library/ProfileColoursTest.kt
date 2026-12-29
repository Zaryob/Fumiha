package io.github.zaryob.fumiha.library

import androidx.compose.ui.graphics.Color
import io.github.zaryob.fumiha.core.ui.HighlightAmber
import io.github.zaryob.fumiha.core.ui.HighlightRose
import io.github.zaryob.fumiha.core.ui.HighlightSage
import io.github.zaryob.fumiha.core.ui.HighlightSlate
import io.github.zaryob.fumiha.state.profileAccents
import kotlin.test.Test
import kotlin.test.assertEquals

class ProfileColoursTest {
    private val tint = Color(0xFFF1F2F4)
    private val lift = Color.White
    private val ink = Color(0xFF15171C)

    private fun colours(tablet: Boolean, greys: Boolean = false) =
        profileAccents.map { profileColour(it, tablet, greys, tint, lift) }

    @Test
    fun aTabletShowsItsOwnTonesInTheOrderOfTheChoices() {
        assertEquals(listOf(ProfileAmber, ProfileSage, ProfileSlate, ProfileRose, tint), colours(tablet = true))
    }

    @Test
    fun aPhoneKeepsThePaleTones() {
        assertEquals(listOf(HighlightAmber, HighlightSage, HighlightSlate, HighlightRose, tint), colours(tablet = false))
    }

    @Test
    fun aChoiceKeptBeforeIsTheSameChoiceInItsNewTone() {
        // The name is what is kept, so a profile saved as "sage" is the second colour on every screen.
        assertEquals(ProfileSage, profileColour("sage", tablet = true, greys = false, tint, lift))
        assertEquals(ProfileAmber, profileColour("no such colour", tablet = true, greys = false, tint, lift))
    }

    @Test
    fun withoutColoursTheFiveAreGreysApartOnEveryScreen() {
        val greys = colours(tablet = true, greys = true)
        assertEquals(5, greys.toSet().size)
        assertEquals(greys, colours(tablet = false, greys = true))
    }

    @Test
    fun wordsTurnWhiteOnADeepGroundAndStayDarkOnALightOne() {
        listOf(ProfileSage, ProfileSlate, ProfileRose).forEach { assertEquals(Color.White, wordsOnProfileColour(it, ink)) }
        listOf(ProfileAmber, tint).forEach { assertEquals(ink, wordsOnProfileColour(it, ink)) }
        // On the night look the ink is light; a light ground still takes dark words.
        assertEquals(Color(0xFF15171C), wordsOnProfileColour(ProfileAmber, Color(0xFFECECEC)))
    }
}
