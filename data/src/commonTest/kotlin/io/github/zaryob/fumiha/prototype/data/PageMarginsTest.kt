package io.github.zaryob.fumiha.prototype.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PageMarginsTest {
    @Test
    fun defaultsKeepTheOldLayout() {
        // Until a margin is set the page keeps its old padding, so existing ink stays in place.
        assertEquals(0.0, PAGE_MARGIN_TOP_DEFAULT)
        assertEquals(0.0, PAGE_MARGIN_BOTTOM_DEFAULT)
        assertEquals(28.0, PAGE_MARGIN_LEGACY_EDGE)
        assertTrue(PAGE_MARGIN_VERTICAL_MAX >= PAGE_MARGIN_LEGACY_EDGE)
    }

    @Test
    fun lineSnapTrimsToWholeLines() {
        assertEquals(4.0, lineSnapPadding(available = 100.0, lineHeight = 24.0), 0.0001)
        assertEquals(0.0, lineSnapPadding(available = 96.0, lineHeight = 24.0), 0.0001)
        // Less than one line fits: leave the page as it is rather than trim it to nothing.
        assertEquals(0.0, lineSnapPadding(available = 10.0, lineHeight = 24.0), 0.0001)
        assertEquals(0.0, lineSnapPadding(available = 0.0, lineHeight = 24.0), 0.0001)
        assertEquals(0.0, lineSnapPadding(available = 100.0, lineHeight = 0.0), 0.0001)
    }
}
