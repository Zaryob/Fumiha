package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.data.cleanMetadataText
import io.github.zaryob.fumiha.data.decodePdfText
import io.github.zaryob.fumiha.data.resolveBookTitle
import io.github.zaryob.fumiha.data.titleNeedsRepair
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataTextTest {
    @Test fun utf8TitleWithoutMarkIsReadAsUtf8() {
        assertEquals("Yarının Kısa Tarihi", decodePdfText("Yarının Kısa Tarihi".toByteArray(Charsets.UTF_8)))
    }

    @Test fun pdfDocEncodingKeepsTheDotlessI() {
        val bytes = "Bak m Sanat ".toByteArray(Charsets.ISO_8859_1).also {
            it[3] = 0x9A.toByte()
            it[11] = 0x9A.toByte()
        }
        assertEquals("Bakım Sanatı", decodePdfText(bytes))
    }

    @Test fun utf16TitleWithMarkIsDecoded() {
        val bytes = byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + "Ütopya".toByteArray(Charsets.UTF_16BE)
        assertEquals("Ütopya", decodePdfText(bytes))
    }

    @Test fun utf8ReadAsLatin1IsRepaired() {
        val broken = String("Homo Deus: Yarının Kısa Tarihi".toByteArray(Charsets.UTF_8), Charsets.ISO_8859_1)
        assertEquals("Homo Deus: Yarının Kısa Tarihi", cleanMetadataText(broken))
        assertTrue(titleNeedsRepair(broken))
    }

    @Test fun turkishWindowsTitleReadAsLatin1IsRepaired() {
        val broken = String("Aşkın Metafiziği".toByteArray(charset("windows-1254")), Charsets.ISO_8859_1)
        assertEquals("Aþkýn Metafiziði", broken)
        assertEquals("Aşkın Metafiziği", cleanMetadataText(broken))
        assertTrue(titleNeedsRepair(broken))
        assertEquals("İstanbul Ğ Ş", cleanMetadataText(String("İstanbul Ğ Ş".toByteArray(charset("windows-1254")), Charsets.ISO_8859_1)))
    }

    @Test fun scrambledTitleFallsBackToTheFileName() {
        assertEquals("", cleanMetadataText("ŷ~\u0096ºrÓ%»S¯Í\u0081Üiq±Þ>C"))
        assertEquals("guitar aerobics", resolveBookTitle("ŷ~\u0096ºrÓ%»S¯Í\u0081Üiq±Þ>C", "guitar_aerobics.pdf"))
    }

    @Test fun ordinaryTitlesStayAsTheyAre() {
        listOf("Tan Kızıllığı - Ahlaksal Önyargılar Üzerine Düşünceler", "Wagner Olayı", "a0001", "L'Étranger (1942)")
            .forEach {
                assertEquals(it, cleanMetadataText(it))
                assertFalse(titleNeedsRepair(it))
            }
    }
}
