package io.github.zaryob.fumiha.core.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MessageTimeoutTest {
    @Test
    fun aMessageStaysAsLongAsItTakesToRead() {
        assertEquals(MESSAGE_MS, messageStays("Yazı tipi eklendi"))
        assertEquals(LONG_MESSAGE_MS, messageStays("The notes could not be exported: there is no room left"))
    }

    @Test
    fun workUnderWayKeepsItsMessage() {
        assertNull(messageStays("Google Drive ile eşitleniyor…"))
        assertNull(messageStays("Receiving the book..."))
    }
}
