package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PaperRemovalTest {
    private val deleted = mutableListOf<String>()
    private val removal = PaperRemoval { deleted += it }

    @Test
    fun aRemovedPaperLeavesTheListAndIsNotDeletedYet() {
        removal.remove("a")
        assertFalse(removal.shows("a"))
        assertTrue(removal.shows("b"))
        assertTrue(deleted.isEmpty())
    }

    @Test
    fun aPaperPutBackIsNeverDeleted() {
        removal.remove("a")
        removal.putBack()
        removal.settle()
        assertTrue(removal.shows("a"))
        assertTrue(deleted.isEmpty())
    }

    @Test
    fun aPaperIsDeletedOnceWhenItsNoticeGoes() {
        removal.remove("a")
        removal.settle()
        removal.settle()
        assertEquals(listOf("a"), deleted)
        assertNull(removal.pending)
    }

    @Test
    fun aSecondPaperRemovedSettlesTheFirst() {
        removal.remove("a")
        removal.remove("b")
        assertEquals(listOf("a"), deleted)
        assertEquals("b", removal.pending)
    }
}
