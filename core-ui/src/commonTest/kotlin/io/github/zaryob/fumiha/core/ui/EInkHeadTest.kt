package io.github.zaryob.fumiha.core.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The widths are those of the library's head on a phone 360 dp wide, whose margins leave 326. */
class EInkHeadTest {
    private fun form(room: Float, title: Float, word: Float) = headForm(room, title) { it.gap + headButton(it, word, plus = true) }

    @Test
    fun withRoomTheButtonIsAsDrawn() {
        assertEquals(headForms.first(), form(326f, 120f, 94f))
    }

    @Test
    fun theSidesGiveWayFirstThenTheGapThenTheWord() {
        val whole = 120f + 8f + 24f + 28f + 94f
        assertEquals(headForms[0], form(whole, 120f, 94f))
        assertEquals(headForms[1], form(whole - 1f, 120f, 94f))
        assertEquals(headForms[2], form(whole - 9f, 120f, 94f))
        assertEquals(headForms[3], form(whole - 13f, 120f, 94f))
    }

    @Test
    fun aNameInTypeTwiceAsLargeStandsBesideThePlusAlone() {
        for (title in listOf(240f, 180f, 260f)) {
            val form = form(326f, title, 188f)
            assertEquals(false, form.words)
            assertTrue(title + form.gap + headButton(form, 188f, plus = true) <= 326f)
        }
    }

    @Test
    fun aWordThatOpensAListIsNeverDropped() {
        assertEquals(headButton(headForms[2], 50f, plus = false), headButton(headForms[3], 50f, plus = false))
    }

    @Test
    fun typeGoesDownOnlyAsFarAsItMust() {
        assertEquals(24f, fittedType(24f, 14f) { true })
        assertEquals(20.5f, fittedType(24f, 14f) { it <= 20.7f })
        assertEquals(14f, fittedType(24f, 14f) { false })
        assertEquals(12f, fittedType(12f, 14f) { false })
    }
}
