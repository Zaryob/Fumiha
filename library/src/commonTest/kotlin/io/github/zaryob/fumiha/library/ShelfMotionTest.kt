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

    private fun book(id: Int, elsewhere: Boolean = false, file: String = "$id.epub") = DemoBook(
        id = id, t = "Book $id", a = "Author", f = "EPUB", p = 10, series = "", sn = 0, tags = emptyList(), mb = 1.0, dir = "",
        last = 0, added = 1, pages = 10, fixed = false, openedAt = 5, filename = file, elsewhere = elsewhere,
    )

    private fun shown(vararg order: Int, page: String = "all", asked: String = "recent", library: Set<Int> = (1..9).toSet(), across: Int = 3) =
        ShelfShown(page, order.toList(), asked, library.associateWith { book(it) }, across)

    /** The place of the cover that is [index]th in rows of three. */
    private fun place(index: Int) = Offset(index % 3 * 100f, 100f + index / 3 * 200f)

    private fun flight(before: ShelfShown, after: ShelfShown, inView: Int = 6) = ShelfFlight(
        assertNotNull(shelfChange(before, after)),
        before.order.take(inView).withIndex().associate { (index, id) -> id to ShelfStart(book(id), Rect(place(index), size), ShelfPose.Rest) },
        before.order, after.order, after.across,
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
        assertEquals(ShelfPose(0f, 200f), flight.poseOf(4, place(0), size, frame, 1f))
        for (id in 1..4) assertEquals(ShelfPose.Rest, flight.poseOf(id, place(4 - id), size, frame, 1f, 1f).let { it.copy(x = it.x + 0f, y = it.y + 0f) })
    }

    @Test fun aCoverOutOfSightComesToBeSeenInItsPlaceAndOneThatLeavesGoesOverTheEdge() {
        val flight = flight(shown(1, 2, 3, 4, 5, 6, 7, 8, 9), shown(9, 8, 7, 6, 5, 4, 3, 2, 1, asked = "title"))
        val ghosts = flight.ghosts(setOf(9, 8, 7, 6, 5, 4))
        // It had no place on the screen to come from: it does not move, and is not there until the others are on their way.
        assertEquals(ShelfPose(alpha = 0f), flight.poseOf(9, place(0), size, frame, 1f, 0f))
        assertEquals(ShelfPose.Rest, flight.poseOf(9, place(0), size, frame, 1f, 1f))
        assertEquals(listOf(1, 2, 3), ghosts.map { it.start.book.id }.sorted())
        ghosts.forEach {
            assertEquals(0f, it.pose(0f, frame, 1f).y)
            assertEquals(frame.bottom, it.start.from.y + it.pose(1f, frame, 1f).y)
        }
    }

    @Test fun aCoverScrolledToWhileTheOthersMoveIsSimplyThere() {
        val flight = flight(shown(1, 2, 3, 4), shown(4, 3, 2, 1, asked = "title"))
        flight.ghosts(setOf(4, 3, 2))
        assertEquals(ShelfPose.Rest, flight.poseOf(1, place(3), size, frame, 1f))
    }

    @Test fun whatTheFilterLeavesOutFadesAndWhatItLetsInComesToBeSeen() {
        val flight = flight(shown(1, 2, 3), shown(1, 4, asked = "recent/new"))
        val ghosts = flight.ghosts(setOf(1, 4))
        assertEquals(listOf(2, 3), ghosts.map { it.start.book.id })
        assertEquals(ShelfPose.Rest, ghosts.first().pose(0f, frame, 1f))
        assertEquals(0f, ghosts.first().pose(1f, frame, 1f).alpha)
        assertEquals(0f, flight.poseOf(4, place(1), size, frame, 1f).alpha)
        assertEquals(ShelfPose.Rest, flight.poseOf(4, place(1), size, frame, 1f, 1f))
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
        val flight = ShelfFlight(assertNotNull(shelfChange(shown(1, 2), shown(2, 1, asked = "title"))), mapOf(1 to start), listOf(1, 2), listOf(2, 1), 3)
        val pose = flight.poseOf(1, place(1), size, frame, 1f)
        assertEquals(place(0) + Offset(30f, 40f), place(1) + Offset(pose.x, pose.y))
        assertEquals(0.5f, pose.alpha)
    }

    @Test fun aNewBookComesDownAndTheOthersMakeRoom() {
        val flight = flight(shown(1, 2, 3, 4), shown(10, 1, 2, 3, 4, library = (1..10).toSet()))
        assertEquals(setOf(10), flight.change.arrived)
        assertEquals(emptyList(), flight.ghosts(setOf(10, 1, 2, 3, 4)))
        val above = flight.poseOf(10, place(0), size, frame, 1f, 0f)
        assertTrue(above.y < 0f && above.scale > 1f && above.alpha == 0f)
        assertEquals(ShelfPose(x = -100f), flight.poseOf(1, place(1), size, frame, 1f, 0f))
        // The last of a row goes to the next one, coming in at the side it was on.
        assertEquals(ShelfPose(x = 26f, alpha = 0f), flight.poseOf(3, place(3), size, frame, 1f, 0f))
        for ((index, id) in listOf(10, 1, 2, 3, 4).withIndex()) {
            val end = flight.poseOf(id, place(index), size, frame, 1f, 1f)
            assertEquals(listOf(0f, 0f, 1f, 1f), listOf(end.x + 0f, end.y + 0f, end.scale, end.alpha))
        }
    }

    @Test fun theLabelOfANewBookIsPutOnLast() {
        assertEquals(0f, labelSize(0.8f))
        assertEquals(1f, labelSize(1f))
        assertEquals(1f, arrivePose(0.9f, 1f).alpha)
        assertEquals(0f, arrivePose(0.9f, 1f).y + 0f)
        val flight = flight(shown(1, 2), shown(10, 1, 2, library = (1..10).toSet()))
        assertEquals(0f, flight.labelOf(10))
        assertEquals(1f, flight.labelOf(1))
    }

    @Test fun inAListTheRowsMakeRoomStraightDown() {
        val flight = flight(shown(1, 2, across = 1), shown(10, 1, 2, library = (1..10).toSet(), across = 1))
        assertEquals(ShelfPose(y = -200f), flight.poseOf(1, Offset(0f, 300f), size, frame, 1f, 0f))
    }

    @Test fun theFirstBooksOfALibraryAreSimplyThere() {
        assertNull(shelfChange(shown(library = emptySet()), shown(1, 2, 3)))
    }

    @Test fun aBookFetchedFromAnotherDeviceIsNoNewOne() {
        val before = ShelfShown("all", listOf(1, 2), "recent", mapOf(1 to book(1), 2 to book(2, elsewhere = true, file = "two.epub")), 3)
        val after = ShelfShown("all", listOf(3, 1), "recent", mapOf(1 to book(1), 3 to book(3, file = "two.epub")), 3)
        val flight = flight(before, after)
        assertEquals(emptySet(), flight.change.arrived)
        assertEquals(emptyList(), flight.ghosts(setOf(3, 1)))
        assertEquals(ShelfPose(x = 100f), flight.poseOf(3, place(0), size, frame, 1f, 0f))
    }

    @Test fun aRemovedBookIsLiftedOffAndTheOthersCloseTheGap() {
        val flight = flight(shown(1, 2, 3, 4), shown(1, 3, 4, library = (1..9).toSet() - 2))
        assertEquals(setOf(2), flight.change.removed)
        assertEquals(REMOVE_MS, flight.change.length)
        val ghost = flight.ghosts(setOf(1, 3, 4)).single()
        assertEquals(2, ghost.start.book.id)
        assertEquals(1f, ghost.pose(0f, frame, 1f).alpha)
        val gone = ghost.pose(0.42f, frame, 1f)
        assertTrue(gone.y < 0f && gone.scale < 1f && gone.alpha == 0f)
        // The others stay until it is on its way out, and are in their places at the end.
        assertEquals(ShelfPose(x = 100f), flight.poseOf(3, place(1), size, frame, 1f, 0.2f))
        assertEquals(ShelfPose(x = -26f, alpha = 0f), flight.poseOf(4, place(2), size, frame, 1f, 0.2f))
        for (id in listOf(3, 4)) {
            val end = flight.poseOf(id, place(8), size, frame, 1f, 1f)
            assertEquals(listOf(0f, 0f, 1f), listOf(end.x + 0f, end.y + 0f, end.alpha))
        }
    }

    @Test fun severalBooksGoAndComeBackTogether() {
        val all = shown(1, 2, 3, 4)
        val left = shown(1, 4, library = (1..9).toSet() - setOf(2, 3))
        val out = flight(all, left)
        assertEquals(setOf(2, 3), out.ghosts(setOf(1, 4)).map { it.start.book.id }.toSet())
        val back = assertNotNull(shelfChange(left, all, taken = setOf(2, 3)))
        assertEquals(setOf(2, 3), back.arrived)
        assertEquals(setOf(2, 3), back.returned)
        assertEquals(SHELF_MS, back.length)
    }

    @Test fun aBookPutBackKeepsItsLabelOnTheWay() {
        val change = assertNotNull(shelfChange(shown(1, library = setOf(1)), shown(2, 1, library = setOf(1, 2)), taken = setOf(2)))
        val flight = ShelfFlight(change, emptyMap(), listOf(1), listOf(2, 1), 3)
        assertEquals(1f, flight.labelOf(2))
        assertEquals(0f, flight.poseOf(2, place(0), size, frame, 1f, 0f).alpha)
    }

    @Test fun theCoversStayInSightWhenALineOverThemGoesAsTheNewBookComes() {
        val flight = flight(shown(1, 2, 3, 4), shown(10, 1, 2, 3, 4, library = (1..10).toSet()))
        flight.ghosts(setOf(10, 1, 2, 3, 4))
        // The rows stand 28 higher than before, and those that stay in theirs slide there without fading.
        val up = Offset(0f, -28f)
        assertEquals(ShelfPose(x = -100f, y = 28f), flight.poseOf(1, place(1) + up, size, frame, 1f, 0f))
        assertEquals(ShelfPose(x = -100f, y = 28f), flight.poseOf(2, place(2) + up, size, frame, 1f, 0f))
        assertEquals(0f, flight.poseOf(3, place(3) + up, size, frame, 1f, 0f).alpha)
    }

    @Test fun onlyABookNewToTheShelfOnTheScreenHasItsLabelPutOnLast() {
        val change = assertNotNull(shelfChange(shown(1, 2, library = setOf(1, 2)), shown(3, 4, 1, 2, library = setOf(1, 2, 3, 4)), taken = setOf(4)))
        assertTrue(change.labelledLast(3))
        assertEquals(listOf(false, false, false), listOf(1, 2, 4).map(change::labelledLast))
        // A library that has just come on the screen has no change to show, so all its labels are there.
        assertNull(shelfChange(null, shown(1, 2, 3)))
    }
}
