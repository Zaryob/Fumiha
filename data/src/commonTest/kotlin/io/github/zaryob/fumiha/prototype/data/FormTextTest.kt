package io.github.zaryob.fumiha.prototype.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class FormTextTest {
    @Test
    fun readsWhatTheReaderWrites() {
        // As java.net.URLEncoder writes "Defter Notu: Suç ve Ceza, 100% 日本".
        val sample = "Defter Notu: Suç ve Ceza, 100% 日本"
        val encoded = "Defter+Notu%3A+Su%C3%A7+ve+Ceza%2C+100%25+%E6%97%A5%E6%9C%AC"
        assertEquals(sample, decodeFormText(encoded))
        assertEquals(encoded, encodeFormText(sample))
        assertEquals(sample, decodeFormText(encodeFormText(sample)))
        assertEquals("plain", decodeFormText("plain"))
        assertEquals("", decodeFormText(""))
        assertEquals("", encodeFormText(""))
    }

    @Test
    fun aBrokenEscapeIsAnError() {
        assertFailsWith<IllegalArgumentException> { decodeFormText("50%") }
        assertFailsWith<IllegalArgumentException> { decodeFormText("%4") }
        assertFailsWith<IllegalArgumentException> { decodeFormText("%zz") }
    }
}
