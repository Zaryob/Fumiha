package io.github.zaryob.fumiha.state

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DayHighlightSettingTest {
    @Test
    fun shownOnAPhoneUntilChosenOtherwise() {
        val state = initialCatalogState()
        assertTrue(state.showsDayHighlight(phone = true, eInk = false))
        assertFalse(state.showsDayHighlight(phone = false, eInk = false))
        assertFalse(state.showsDayHighlight(phone = true, eInk = true))
    }

    @Test
    fun theChoiceHoldsOnEveryScreen() {
        val off = initialCatalogState().reduce("set:opt.dayHighlight:false")
        val on = initialCatalogState().reduce("set:opt.dayHighlight:true")
        assertFalse(off.showsDayHighlight(phone = true, eInk = false))
        assertTrue(on.showsDayHighlight(phone = false, eInk = false))
        assertTrue(on.showsDayHighlight(phone = true, eInk = true))
    }
}
