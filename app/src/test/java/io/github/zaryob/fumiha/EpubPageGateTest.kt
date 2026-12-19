package io.github.zaryob.fumiha

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EpubPageGateTest {
    @Test fun thePagesBesideTheOneBeingOpenedWaitForItsHeadStart() {
        val gate = PageGate()
        gate.arm("chapter-3", now = 1_000)
        // A neighbour asked for first waits a little for the page itself to be asked for.
        assertTrue(gate.hold("chapter-2", since = 1_010, now = 1_010) > 0)
        assertEquals(0, gate.hold("chapter-3", since = 1_020, now = 1_020))
        assertEquals(PageGate.HEAD_START_MS - 30, gate.hold("chapter-2", since = 1_010, now = 1_050))
        assertEquals(PageGate.HEAD_START_MS - 80, gate.hold("chapter-4", since = 1_100, now = 1_100))
        assertEquals(0, gate.hold("chapter-2", since = 1_010, now = 1_020 + PageGate.HEAD_START_MS))
    }

    @Test fun nothingWaitsWhenTheReaderIsNotGoingAnywhere() {
        val gate = PageGate()
        assertEquals(0, gate.hold("chapter-1", since = 0, now = 0))
        gate.arm(null, now = 100)
        assertEquals(0, gate.hold("chapter-1", since = 100, now = 100))
        // Long after the page was opened, a search or the voice reads every page at once.
        gate.arm("chapter-3", now = 1_000)
        gate.hold("chapter-3", since = 1_000, now = 1_000)
        assertEquals(0, gate.hold("chapter-9", since = 60_000, now = 60_000))
    }

    @Test fun aPageThatIsNeverAskedForDoesNotHoldItsNeighboursForLong() {
        val gate = PageGate()
        gate.arm("chapter-3", now = 1_000)
        var now = 1_000L
        var waited = 0L
        while (true) {
            val hold = gate.hold("chapter-4", since = 1_000, now = now)
            if (hold <= 0) break
            now += hold
            waited += hold
        }
        assertTrue("waited $waited ms", waited in 1..500)
    }
}
