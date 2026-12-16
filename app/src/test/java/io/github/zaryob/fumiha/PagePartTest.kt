package io.github.zaryob.fumiha

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PagePartTest {
    private val sentence = "Yaşlı adam cebinden küçük bir defter çıkardı ve uzun uzun baktı."

    @Test fun aSentenceIsFoundWhereItsPageEnds() {
        val page = "Sis inmişti. Yaşlı adam cebinden küçük bir\n"
        assertEquals("Yaşlı adam cebinden küçük bir", page.substring(pagePart(page, sentence)!!))
    }

    @Test fun andWhereTheNextPageBegins() {
        val page = "defter çıkardı ve uzun uzun baktı. Sonra gitti."
        assertEquals("defter çıkardı ve uzun uzun baktı.", page.substring(pagePart(page, sentence)!!))
    }

    @Test fun aPageWithoutItHasNoPart() = assertNull(pagePart("Bambaşka bir sayfanın bambaşka sözleri.", sentence))
}
