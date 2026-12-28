package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.graphics.Color
import io.github.zaryob.fumiha.engine.CUSTOM_TEMPLATE_PREFIX
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The paper of a notebook while a book is read on its night ground. */
class PaperOnNightGroundTest {
    @AfterTest
    fun backToTheStart() {
        useNight(false)
        useLook(eInk = true)
    }

    @Test
    fun aPageIsDarkAtNightAndAFileIsNot() {
        for ((eInk, day) in listOf(false to ClothLook, true to EInkMonoLook)) {
            useLook(eInk = eInk)
            useNight(true)
            assertTrue(paperLook("dot").dark)
            assertEquals(day, lightLook)
            useNight(false)
            assertEquals(day, paperLook("dot"))
            assertEquals(currentLook, lightLook)
        }
    }

    @Test
    fun aPictureBroughtInAsPaperStaysLight() {
        useLook(eInk = false)
        useNight(true)
        assertEquals(ClothLook, paperLook(CUSTOM_TEMPLATE_PREFIX + "1"))
    }

    @Test
    fun theRulesAreLightOnADarkPaperOnly() {
        assertTrue(isDarkPaper(NightLook.lift) && isDarkPaper(EInkNightLook.lift))
        assertFalse(isDarkPaper(ClothLook.lift) || isDarkPaper(EInkClothLook.lift) || isDarkPaper(EInkMonoLook.lift))
        val rule = Color(0x4D1E1D1B)
        assertEquals(rule, paperRule(rule, dark = false))
        assertEquals(NightLook.ink.copy(alpha = rule.alpha), paperRule(rule, dark = true))
        val margin = Color(0xA69E4740)
        assertEquals(margin, paperRule(margin, dark = true))
    }
}
