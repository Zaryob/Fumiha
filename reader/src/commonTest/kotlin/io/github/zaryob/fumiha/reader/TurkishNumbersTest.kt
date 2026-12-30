package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertEquals

class TurkishNumbersTest {
    @Test fun theEndingFollowsTheLastWordOfTheNumber() {
        val said = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 20, 30, 40, 50, 60, 70, 80, 90, 100, 126, 340, 1000)
            .joinToString(" ") { "$it’${turkishTowards(it)}" }
        assertEquals("1’e 2’ye 3’e 4’e 5’e 6’ya 7’ye 8’e 9’a 10’a 20’ye 30’a 40’a 50’ye 60’a 70’e 80’e 90’a 100’e 126’ya 340’a 1000’e", said)
    }
}
