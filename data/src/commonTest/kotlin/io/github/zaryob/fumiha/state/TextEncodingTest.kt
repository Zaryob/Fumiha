package io.github.zaryob.fumiha.state

import kotlin.test.Test
import kotlin.test.assertEquals

class TextEncodingTest {
    @Test
    fun aBooksOwnEncodingWinsOverTheOneForAll() {
        assertEquals("ISO-8859-9", textEncoding("ISO-8859-9", "Windows-1254"))
        assertEquals("UTF-8", textEncoding("UTF-8", "Windows-1254"))
    }

    @Test
    fun aBookWithoutAChoiceIsReadAsAllWere() {
        assertEquals("Windows-1254", textEncoding(null, "Windows-1254"))
        assertEquals("UTF-8", textEncoding(null, null))
        assertEquals("Windows-1254", textEncoding("no such", "Windows-1254"))
    }
}
