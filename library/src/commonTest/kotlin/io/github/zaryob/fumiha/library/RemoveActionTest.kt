package io.github.zaryob.fumiha.library

import kotlin.test.Test
import kotlin.test.assertEquals

class RemoveActionTest {
    @Test
    fun aPhoneRemovesWithoutAQuestion() = assertEquals("catalog:remove", removeAction(live = true, phone = true, eInk = false))

    @Test
    fun aTabletAndEInkStillAsk() {
        assertEquals("sheet:del", removeAction(live = true, phone = false, eInk = false))
        assertEquals("sheet:del", removeAction(live = true, phone = true, eInk = true))
        assertEquals("sheet:del", removeAction(live = true, phone = false, eInk = true))
    }
}
