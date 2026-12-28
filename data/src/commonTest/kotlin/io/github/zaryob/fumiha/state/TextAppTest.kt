package io.github.zaryob.fumiha.state

import kotlin.test.Test
import kotlin.test.assertEquals

class TextAppTest {
    @Test
    fun dictionariesComeFirstAndTheWebLast() {
        val web = TextApp(WEB_SEARCH_APP, "")
        val translator = TextApp("org.example.translator/.Look", "Quick look")
        val second = TextApp("org.example.words/.Look", "Words")
        val first = TextApp("org.example.lexicon/.Look", "a lexicon")
        assertEquals(listOf(first, second, translator, web), orderedTextApps(listOf(web, second, translator, first, second)))
        assertEquals(listOf("dict", "translate", "search"), listOf(first, translator, web).map(::textAppIcon))
    }
}
