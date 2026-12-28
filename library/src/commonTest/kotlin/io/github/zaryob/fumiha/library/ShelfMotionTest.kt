package io.github.zaryob.fumiha.library

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import io.github.zaryob.fumiha.state.DemoBook
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** When the covers of the library move, from where, and that they end in their places. */
class ShelfMotionTest {
    private val frame = Rect(0f, 100f, 300f, 700f)
    private val size = Size(100f, 200f)

    private fun book(id: Int) = DemoBook(
        id = id, t = "Book $id", a = "Author", f = "EPUB", p = 10, series = "", sn = 0, tags = emptyList(), mb = 1.0, dir = "",
        last = 0, added = 1, pages = 10, fixed = false, openedAt = 5,
    )

    private fun shown(vararg order: Int, page: String = "all", asked: String = "recent", library: Set<Int> = (1..9).toSet()) =
        ShelfShown(page, order.toList(), asked, library)

    /** The place of the cover that is [index]th in rows of three. */
    private fun place(index: Int) = Offset(index % 3 * 100f, 100f + index / 3 * 200f)

    private fun flight(before: ShelfShown, after: ShelfShown, inView: Int = 6) = ShelfFlight(
        assertNotNull(shelfChange(before, after)),
        before.order.take(inView).withIndex().associate { (index, id) -> id to ShelfStart(book(id), Rect(place(index), size), ShelfPose.Rest) },
        before.order, after.order,
    )

    @Test fun anotherOrderOrFilterMovesTheCovers() {
        assertNotNull(shelfChange(shown(1, 2, 3), shown(3, 2, 1, asked = "title")))
        assertNotNull(shelfChange(shown(1, 2, 3), shown(1, 3, asked = "recent/new")))
    }

    @Test fun theFirstShelfAndAnotherListAreSimplyThere() {
        assertNull(shelfChange(null, shown(1, 2, 3)))
        assertNull(shelfChange(shown(1, 2, 3), shown(3, 2, 1, page = "favorites", asked = "title")))
        assertNull(shelfChange(shown(library = emptySet()), shown(1, 2, 3, asked = "title")))
        assertNull(shelfChange(shown(1, 2, 3), shown(1, 2, 3, asked = "title")))
    }

    @Test fun anOrderThatOnlyFollowsFromReadingMovesNothing() {
        assertNull(shelfChange(shown(1, 2, 3), shown(3, 1, 2)))
    }

    @Test fun aCoverSetsOutFromWhereItStoodAndEndsInItsPlace() {
        val flight = flight(shown(1, 2, 3, 4), shown(4, 3, 2, 1, asked = "title"))
        flight.ghosts(setOf(1, 2, 3, 4))
        assertEquals(ShelfPose(0f, 200f), flight.poseOf(4, place(0), size, frame))
        for (id in 1..4) assertEquals(ShelfPose.Rest, flight.poseOf(id, place(4 - id), size, frame, 1f).let { it.copy(x = it.x + 0f, y = it.y + 0f) })
    }

    @Test fun aCoverOutOfSightComesInOverItsEdgeAndOneThatLeavesGoesOverIt() {
        val flight = flight(shown(1, 2, 3, 4, 5, 6, 7, 8, 9), shown(9, 8, 7, 6, 5, 4, 3, 2, 1, asked = "title"))
        val ghosts = flight.ghosts(setOf(9, 8, 7, 6, 5, 4))
        assertEquals(frame.bottom - place(0).y, flight.poseOf(9, place(0), size, frame).y)
        assertEquals(listOf(1, 2, 3), ghosts.map { it.start.book.id }.sorted())
        ghosts.forEach {
            assertEquals(0f, it.pose(0f, frame).y)
            assertEquals(frame.bottom, it.start.from.y + it.pose(1f, frame).y)
        }
    }

    @Test fun aCoverScrolledToWhileTheOthersMoveIsSimplyThere() {
        val flight = flight(shown(1, 2, 3, 4), shown(4, 3, 2, 1, asked = "title"))
        flight.ghosts(setOf(4, 3, 2))
        assertEquals(ShelfPose.Rest, flight.poseOf(1, place(3), size, frame))
    }

    @Test fun whatTheFilterLeavesOutFadesAndWhatItLetsInComesToBeSeen() {
        val flight = flight(shown(1, 2, 3), shown(1, 4, asked = "recent/new"))
        val ghosts = flight.ghosts(setOf(1, 4))
        assertEquals(listOf(2, 3), ghosts.map { it.start.book.id })
        assertEquals(ShelfPose.Rest, ghosts.first().pose(0f, frame))
        assertEquals(0f, ghosts.first().pose(1f, frame).alpha)
        assertEquals(0f, flight.poseOf(4, place(1), size, frame).alpha)
        assertEquals(ShelfPose.Rest, flight.poseOf(4, place(1), size, frame, 1f))
    }

    @Test fun theCoversSetOutOneAfterAnotherAndTheLastIsInTimeToo() {
        val lags = (0..8).map { shelfLag(place(it), size.height, frame) }
        assertEquals(0f, lags.first())
        assertEquals(lags.sorted(), lags)
        assertTrue(lags.last() * SHELF_MS in 40f..60f)
        val start = ShelfPose(50f, 50f, 0.8f, 0.5f)
        assertEquals(start, slidePose(0f, start, 0f))
        assertEquals(ShelfPose.Rest, slidePose(1f, start, shelfLag(Offset(300f, 9000f), 200f, frame)))
    }

    @Test fun aCoverCaughtOnItsWayGoesOnFromThere() {
        val start = ShelfStart(book(1), Rect(place(0), size), ShelfPose(30f, 40f, 0.9f, 0.5f))
        val flight = ShelfFlight(assertNotNull(shelfChange(shown(1, 2), shown(2, 1, asked = "title"))), mapOf(1 to start), listOf(1, 2), listOf(2, 1))
        val pose = flight.poseOf(1, place(1), size, frame)
        assertEquals(place(0) + Offset(30f, 40f), place(1) + Offset(pose.x, pose.y))
        assertEquals(0.5f, pose.alpha)
    }
}
