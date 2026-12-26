package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RailMarksTest {
    private fun mark(at: Double, kind: RailMarkKind = RailMarkKind.Highlight, action: String = "go:$at") = RailMark(at, kind, action)

    @Test fun aFixedBookCountsItsPagesAndAFlowingOneItsShare() {
        assertEquals(7.0, railMarkValue(7, 12, epub = false))
        assertEquals(0.0, railMarkValue(1, 200, epub = true))
        assertEquals(50.0, railMarkValue(101, 200, epub = true))
    }

    @Test fun marksStandInTheOrderOfTheBook() {
        val merged = mergeRailMarks(listOf(mark(80.0), mark(10.0), mark(40.0)), span = 100.0)
        assertEquals(listOf(10.0, 40.0, 80.0), merged.map { it.at })
    }

    @Test fun marksThatWouldStandOnOneAnotherAreOne() {
        val merged = mergeRailMarks(
            listOf(mark(10.0, action = "first"), mark(11.0, RailMarkKind.Bookmark, "second"), mark(11.5, RailMarkKind.Note, "third"), mark(40.0)),
            span = 100.0,
        )
        assertEquals(2, merged.size)
        // The group goes to where it begins and is drawn as the heaviest kind in it.
        assertEquals(RailMark(10.0, RailMarkKind.Bookmark, "first"), merged[0])
        assertEquals(40.0, merged[1].at)
    }

    @Test fun inAShortBookEveryPageKeepsItsMark() {
        val merged = mergeRailMarks(listOf(mark(1.0), mark(2.0), mark(3.0)), span = 11.0)
        assertEquals(3, merged.size)
    }

    @Test fun aTouchMeansTheNearestMarkWithinReach() {
        val marks = listOf(mark(10.0), mark(40.0))
        assertEquals(40.0, nearestRailMark(marks, 38.0, reach = 4.0)?.at)
        assertEquals(10.0, nearestRailMark(marks, 12.0, reach = 4.0)?.at)
        assertNull(nearestRailMark(marks, 25.0, reach = 4.0))
        assertNull(nearestRailMark(emptyList(), 25.0, reach = 4.0))
    }

    @Test fun chaptersWithNotesAreCountedInTheOrderOfTheBook() {
        assertEquals(listOf(0 to 2, 2 to 1, 5 to 3), notesByChapter(listOf(5, 0, 2, 5, -1, 0, 5)))
        assertEquals(emptyList(), notesByChapter(listOf(-1, -1)))
    }
}
