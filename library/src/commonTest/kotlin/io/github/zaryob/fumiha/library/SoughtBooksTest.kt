package io.github.zaryob.fumiha.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SoughtBooksTest {
    @Test fun aStatusAndAFormatAreSaidInAFewWords() {
        assertEquals(SoughtBooks("done", "PDF"), soughtBooks(listOf("status" to "done", "fmt" to "PDF")))
        assertEquals(SoughtBooks("done", null), soughtBooks(listOf("status" to "done")))
        assertEquals(SoughtBooks(null, "PDF"), soughtBooks(listOf("fmt" to "PDF")))
    }

    @Test fun anythingElseIsNot() {
        assertNull(soughtBooks(emptyList()))
        assertNull(soughtBooks(listOf("fmt" to "PDF", "fmt" to "EPUB")))
        assertNull(soughtBooks(listOf("status" to "done", "author" to "Zeynep Ak")))
    }
}
