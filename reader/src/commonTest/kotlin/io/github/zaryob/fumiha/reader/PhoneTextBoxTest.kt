package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertEquals

class PhoneTextBoxTest {
    @Test
    fun aNewTextBoxIsAddedAndOneOnThePageIsSaved() {
        assertEquals("Ekle", pageTextDeed(-1))
        assertEquals("Kaydet", pageTextDeed(0))
        assertEquals(listOf(12, 16, 22, 28), pageTextSizes)
    }
}
