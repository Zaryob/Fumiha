package io.github.zaryob.fumiha.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QrCodeTest {
    @Test
    fun theSmallestVersionThatHoldsTheTextIsChosen() {
        assertEquals(21, QrCode.encode("Fumiha")!!.size)
        val link = "fumiha://receive?h=192.168.100.200&p=48123&k=" + "A".repeat(43) + "&n=Kitap%20payla%C5%9F%C4%B1m%C4%B1"
        assertTrue(QrCode.encode(link)!!.size in 41..77)
        assertNull(QrCode.encode("x".repeat(500)))
    }
}
