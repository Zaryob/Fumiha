package io.github.zaryob.fumiha.state

import kotlin.test.Test
import kotlin.test.assertEquals

class EdgeSwipeTest {
    @Test fun aPageInsideAScreenClosesBeforeTheScreen() {
        for (layer in listOf(BackLayer.Screen, BackLayer.Sheet, BackLayer.SidePage, BackLayer.Book, BackLayer.Leave)) {
            assertEquals(EdgeSwipe.InnerPage, layer.edgeSwipe(innerOver = true), "$layer")
            assertEquals(EdgeSwipe.InnerPage, layer.edgeSwipe(innerOver = false), "$layer")
        }
        assertEquals(EdgeSwipe.Layer, BackLayer.Screen.edgeSwipe(innerOver = null))
    }

    @Test fun whatLiesOverEveryScreenClosesBeforeThePageInsideIt() {
        for (layer in listOf(BackLayer.NearbyReceive, BackLayer.SyncOffer, BackLayer.ToolCard, BackLayer.ExitQuestion)) {
            assertEquals(EdgeSwipe.Layer, layer.edgeSwipe(innerOver = true), "$layer")
        }
    }

    @Test fun aSwipeDoesNotLeaveTheApp() = assertEquals(EdgeSwipe.Nothing, BackLayer.Leave.edgeSwipe(innerOver = null))

    @Test fun aSwipeIsThePensWhileItWrites() {
        for (pen in listOf(BackLayer.PenPanel, BackLayer.Pen, BackLayer.NotebookPen)) {
            assertEquals(EdgeSwipe.Nothing, pen.edgeSwipe(innerOver = null))
            assertEquals(EdgeSwipe.Nothing, pen.edgeSwipe(innerOver = false))
            assertEquals(EdgeSwipe.InnerPage, pen.edgeSwipe(innerOver = true))
        }
    }
}
