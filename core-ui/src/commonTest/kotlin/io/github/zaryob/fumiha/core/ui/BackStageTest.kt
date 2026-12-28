package io.github.zaryob.fumiha.core.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** How a page follows a Back gesture, when it leaves, and when it stays. */
class BackStageTest {
    private val library = BackPlace("library", page = false)
    private val more = BackPlace("more", page = false)
    private val settings = BackPlace("settings/")
    private val page = BackPlace("settings/reading")
    private val notebook = BackPlace("notebook", page = false, apart = true)

    @Test fun atRestThePageIsDrawnAsItIs() {
        assertEquals(BackPose(0f, 0f, 1f, 1f, 0f), backPose(0f, 0f, 0f, 390f))
    }

    @Test fun underTheFingerItShrinksAndIsWholeToSee() {
        val pose = backPose(1f, -40f, 0f, 390f)
        assertEquals(-10f, pose.x)
        assertEquals(-2.4f, pose.y, 0.001f)
        assertEquals(0.86f, pose.scale, 0.001f)
        assertEquals(1f, pose.alpha)
        assertEquals(10f, backPose(1f, 0f, 0f, 390f, fromRight = true).x)
    }

    @Test fun goneItIsOutOfSight() {
        val pose = backPose(0.5f, 0f, 1f, 390f)
        assertEquals(190f, pose.x, 0.001f)
        assertEquals(0f, pose.alpha)
    }

    @Test fun theWayIsMeasuredByTheWindow() {
        assertEquals(1f, backProgress(400f, 390f))
        assertEquals(0f, backProgress(-20f, 390f))
        assertEquals(0.5f, backProgress(107.25f, 390f), 0.001f)
        assertEquals(0.5f, backProgress(175f, 1000f), 0.001f)
        assertEquals(0f, backProgress(50f, 0f))
    }

    @Test fun itGoesBackOnlyFromFarEnoughAndNotOnTheWayBackToTheEdge() {
        assertFalse(backFinishes(48f, 0f))
        assertTrue(backFinishes(49f, 0f))
        assertTrue(backFinishes(120f, 900f))
        assertFalse(backFinishes(120f, -600f))
    }

    @Test fun aPressTakesAPageOffTheOneItLiesOn() {
        assertTrue(backLeaves(page, settings, under = settings, shown = null))
        assertTrue(backLeaves(settings, library, under = library, shown = null))
        assertFalse(backLeaves(settings, page, under = library, shown = null))
        assertFalse(backLeaves(more, library, under = library, shown = null))
        assertFalse(backLeaves(notebook, library, under = library, shown = null))
        assertFalse(backLeaves(page, page, under = settings, shown = null))
    }

    @Test fun aFingerTakesAwayWhatItShowedTheWayFrom() {
        assertTrue(backLeaves(more, library, under = null, shown = library))
        assertFalse(backLeaves(page, library, under = null, shown = settings))
        assertFalse(backLeaves(settings, notebook, under = null, shown = library))
    }

    @Test fun aGestureIsFollowedOnlyWhileItLasts() {
        val swipe = BackSwipe()
        swipe.move(0.4f, 3f)
        assertEquals(0f, swipe.progress)
        swipe.begin()
        swipe.move(1.4f, 3f)
        assertEquals(1f, swipe.progress)
        swipe.end()
        swipe.move(0.2f, 0f)
        assertEquals(1f, swipe.progress)
        assertFalse(swipe.active)
        swipe.begin(fromRight = true)
        assertEquals(0f, swipe.progress)
        assertTrue(swipe.fromRight)
    }

    private fun BackStageState<String>.show(now: BackPlace, under: BackPlace?, swipe: BackSwipe? = null, moves: Boolean = true) =
        update(now, { under }, swipe, moves)

    @Test fun aPageOpenedFromAPageIsDrawnAgainAndLeavesByAPress() {
        val stage = BackStageState("first", "second", "below", library) { }
        stage.show(settings, library)
        val list = stage.pictureToDraw()
        val before = stage.changes
        stage.show(page, settings)
        // Nothing else tells the page's place that it has to be drawn once more.
        assertTrue(stage.changes > before)
        assertNull(stage.leaving)
        assertEquals(list, stage.pictureToDraw())
        stage.show(settings, library)
        assertEquals(list, stage.leaving?.picture)
        assertEquals(0f, stage.leaving?.progress)
        // The page that came is drawn apart from the picture of the one that goes, and can leave in its turn.
        val next = stage.pictureToDraw()
        assertNotEquals(list, next)
        stage.show(library, null)
        assertEquals(next, stage.leaving?.picture)
    }

    @Test fun aPageLeavesFromWhereTheFingerLetItGo() {
        val swipe = BackSwipe()
        val stage = BackStageState("first", "second", "below", settings) { }
        stage.show(settings, library, swipe)
        stage.pictureToDraw()
        swipe.begin()
        stage.show(settings, library, swipe)
        assertEquals(library, stage.shown)
        swipe.move(0.5f, 0f)
        swipe.end()
        stage.show(library, null, swipe)
        assertEquals(0.5f, stage.leaving?.progress)
        assertNull(stage.shown)
    }

    @Test fun whereNothingMovesThePageIsJustGone() {
        val stage = BackStageState("first", "second", "below", settings) { }
        stage.show(settings, library, moves = false)
        stage.show(library, null, moves = false)
        assertNull(stage.leaving)
    }

    @Test fun aGestureIsFollowedByWhatWasOpenedLast() {
        val screens = BackSwipe()
        val page = BackSwipe()
        val sheet = BackSwipe()
        screens.open(page)
        screens.open(sheet)
        screens.begin()
        screens.move(0.5f, 0f)
        assertTrue(screens.underWay)
        assertFalse(screens.active)
        assertFalse(page.active)
        assertEquals(0.5f, sheet.progress)
        screens.end()
        assertFalse(sheet.active)
        assertFalse(screens.underWay)
        screens.close(sheet)
        screens.begin()
        assertTrue(page.active)
        // Closed under the finger, it lets go of it.
        screens.close(page)
        assertFalse(page.active)
        assertFalse(screens.underWay)
        screens.begin()
        assertTrue(screens.active)
    }

    @Test fun aSheetIsDrawnDownWithTheFingerAndComesBackUp() {
        assertEquals(0f, drawnDown(0f, 1f))
        assertEquals(0.5f, drawnDown(1f, 1f))
        assertEquals(0.25f, drawnDown(1f, 0.5f))
        assertEquals(0f, drawnDown(1f, 0f))
    }
}
