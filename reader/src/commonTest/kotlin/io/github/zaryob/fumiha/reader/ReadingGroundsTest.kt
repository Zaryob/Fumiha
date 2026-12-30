package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReadingGroundsTest {
    @Test fun sepiaIsHiddenOnMonochromeEInk() {
        assertTrue("sepia" in availableReadingGrounds(drawsColour = true))
        val mono = availableReadingGrounds(drawsColour = false)
        assertFalse("sepia" in mono)
        assertTrue("light" in mono && "night" in mono)
    }
}
