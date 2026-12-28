package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.notebook.ScrapItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DayHighlightTest {
    private fun mark(id: String, text: String = "The birds came back in March", title: String = "Birds") =
        ScrapItem(id, "quote", 0f, 0f, 460f, text, bookKey = "b", bookTitle = title, page = 3)

    private val marks = (1..20).map { mark("a-$it") }

    @Test
    fun oneDayHasOneMarkWhateverTheOrderTheyAreReadIn() {
        val day = "2026-12-29"
        val chosen = assertNotNull(dayHighlight(day, marks))
        assertEquals(chosen, dayHighlight(day, marks))
        assertEquals(chosen, dayHighlight(day, marks.reversed()))
    }

    @Test
    fun theDaysGoRoundTheMarks() {
        val shown = (1..28).mapNotNull { dayHighlight("2026-02-${it.toString().padStart(2, '0')}", marks)?.id }
        assertTrue(shown.toSet().size > 8, "only ${shown.toSet()}")
    }

    @Test
    fun todaysMarkStaysThroughWhatIsMarkedMeanwhile() {
        val day = "2026-12-29"
        val first = mark("a-first")
        val kept = dayHighlightKey(day, first)
        (1..50).forEach { assertEquals(first, dayHighlight(day, listOf(mark("b-$it"), first), kept)) }
    }

    @Test
    fun aRemovedMarkGivesWayAndYesterdaysChoiceIsNotKept() {
        val left = marks.drop(1)
        assertNotNull(dayHighlight("2026-12-29", left, dayHighlightKey("2026-12-29", marks.first())))
        val days = (1..28).map { "2026-02-${it.toString().padStart(2, '0')}" }
        val stale = dayHighlightKey("2026-01-31", marks.first())
        days.forEach { assertEquals(dayHighlight(it, marks), dayHighlight(it, marks, stale)) }
    }

    @Test
    fun nothingWithoutAMarkThatSaysSomething() {
        assertNull(dayHighlight("2026-12-29", emptyList()))
        assertNull(dayHighlight("2026-12-29", listOf(mark("word", "ephemeral"), mark("two", "sea salt"))))
        assertNull(dayHighlight("2026-12-29", listOf(mark("long", "a long word ".repeat(80)))))
        assertNull(dayHighlight("2026-12-29", listOf(mark("lost", title = ""))))
        assertNotNull(dayHighlight("2026-12-29", listOf(mark("ja", "鳥は三月に帰ってきた"))))
    }

    @Test
    fun aPagesLineBreaksAreNotShown() {
        assertEquals("The birds came back", dayHighlightText(" The birds\ncame  back\n"))
    }
}
