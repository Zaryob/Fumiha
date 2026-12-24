package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SelectionMenuPlaceTest {
    private fun place(top: Float?, bottom: Float?) = selectionMenuPlace(top, bottom, inset = 20f, height = 800f)

    @Test
    fun theMenuStandsWhereThereIsMoreRoom() {
        assertFalse(place(100f, 130f).above)
        assertTrue(place(600f, 630f).above)
        // Words at the middle that reach further down than up leave more room over them.
        assertTrue(place(380f, 520f).above)
    }

    @Test
    fun itNeverReachesTheWords() {
        for (line in 0..38) {
            val top = line * 20f
            val at = place(top, top + 20f)
            // The menu's area runs from 20 to 820 of the window.
            if (at.above) assertTrue(20f + at.room <= top, "line $line") else assertTrue(820f - at.room >= top + 20f, "line $line")
        }
    }

    @Test
    fun wordsFromHeadToFootLeaveItItsFirstRows() {
        assertEquals(120f, place(10f, 810f).room)
        assertEquals(800f, place(null, null).room)
    }
}
