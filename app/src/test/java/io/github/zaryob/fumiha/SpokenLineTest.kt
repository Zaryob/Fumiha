package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.pdf.TextTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpokenLineTest {
    private val first = TextTarget(1, "One.")
    private val second = TextTarget(1, "Two.")

    @Test
    fun `the line jumps where nothing may move`() {
        assertNull(spokenLineBetween(first, second, moves = false))
    }

    @Test
    fun `the first sentence has its line at once and so does one read on`() {
        assertNull(spokenLineBetween(null, first, moves = true))
        assertNull(spokenLineBetween(first, null, moves = true))
        assertNull(spokenLineBetween(first, first.copy(), moves = true))
    }

    @Test
    fun `on one page the line leaves the sentence before`() {
        val line = spokenLineBetween(first, second, moves = true)
        assertEquals(first, line?.before)
        assertEquals(0f, line?.at)
    }

    @Test
    fun `on a page turned to the line only comes`() {
        val line = spokenLineBetween(first, second.copy(page = 2), moves = true)
        assertNotNull(line)
        assertNull(line?.before)
    }

    @Test
    fun `the next sentence stands further on or in the next column`() {
        assertTrue(comesAfter(50f, 100f, 112f, 250f, 160f, 100f, 112f))
        assertTrue(comesAfter(50f, 100f, 112f, 250f, 40f, 130f, 142f))
        assertTrue(comesAfter(50f, 700f, 712f, 250f, 300f, 60f, 72f))
        assertFalse(comesAfter(160f, 100f, 112f, 250f, 50f, 100f, 112f))
        assertFalse(comesAfter(50f, 130f, 142f, 250f, 120f, 100f, 112f))
    }
}
