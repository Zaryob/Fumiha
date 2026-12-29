package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SideOrderTest {
    @Test
    fun aPhoneIgnoresASwapItSaved() {
        assertFalse(sidesSwapped(phone = true, saved = true))
        assertFalse(sidesSwapped(phone = true, saved = false))
    }

    @Test
    fun aTabletKeepsItsSavedSwap() {
        assertTrue(sidesSwapped(phone = false, saved = true))
        assertFalse(sidesSwapped(phone = false, saved = false))
    }
}
