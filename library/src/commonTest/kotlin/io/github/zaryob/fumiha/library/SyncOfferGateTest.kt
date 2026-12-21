package io.github.zaryob.fumiha.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SyncOfferGateTest {
    @Test
    fun comesWithTheLibrarysFirstFrame() {
        val gate = SyncOfferGate()
        gate.canOffer(drive = true, icloud = false)
        assertEquals(SyncChoices(drive = true, icloud = false), gate.libraryShown())
        // Every later frame of the library shows the same card until it is answered.
        assertEquals(SyncChoices(drive = true, icloud = false), gate.libraryShown())
    }

    @Test
    fun learnedAfterTheLibraryIsUpWaitsForTheNextLaunch() {
        val gate = SyncOfferGate()
        assertNull(gate.libraryShown())
        gate.canOffer(drive = true, icloud = true)
        assertNull(gate.libraryShown())
        assertNull(gate.showing)
    }

    @Test
    fun anythingDoneBeforeTheLibraryLeavesItForTheNextLaunch() {
        val gate = SyncOfferGate()
        gate.canOffer(drive = true, icloud = false)
        gate.touched()
        assertNull(gate.libraryShown())
    }

    @Test
    fun aTouchOnTheCardsOwnLibraryDoesNotTakeItAway() {
        val gate = SyncOfferGate()
        gate.canOffer(drive = false, icloud = true)
        assertEquals(SyncChoices(drive = false, icloud = true), gate.libraryShown())
        gate.touched()
        assertEquals(SyncChoices(drive = false, icloud = true), gate.libraryShown())
    }

    @Test
    fun notNowHoldsForTheRestOfTheRun() {
        val gate = SyncOfferGate()
        gate.canOffer(drive = true, icloud = true)
        gate.libraryShown()
        gate.settle()
        assertNull(gate.showing)
        // A book opened and closed, and the platform reporting again, do not bring it back.
        gate.canOffer(drive = true, icloud = true)
        assertNull(gate.libraryShown())
        assertNull(gate.libraryShown())
    }

    @Test
    fun nowhereToSyncToAsksNothing() {
        val gate = SyncOfferGate()
        gate.canOffer(drive = false, icloud = false)
        assertNull(gate.libraryShown())
    }

    @Test
    fun theChoicesStayAsTheyWereWhenAsked() {
        val gate = SyncOfferGate()
        gate.canOffer(drive = true, icloud = true)
        gate.libraryShown()
        gate.canOffer(drive = true, icloud = false)
        assertEquals(SyncChoices(drive = true, icloud = true), gate.libraryShown())
    }
}
