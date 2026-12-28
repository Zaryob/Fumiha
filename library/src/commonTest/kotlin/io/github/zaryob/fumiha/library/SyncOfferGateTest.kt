package io.github.zaryob.fumiha.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SyncOfferGateTest {
    @Test
    fun comesWithTheLibrarysFirstFrame() {
        val gate = SyncOfferGate()
        gate.canOffer(drive = true, icloud = false)
        assertEquals(SyncChoices(drive = true, icloud = false), gate.libraryShown(withBooks = true))
        // Every later frame of the library shows the same card until it is answered.
        assertEquals(SyncChoices(drive = true, icloud = false), gate.libraryShown(withBooks = true))
    }

    @Test
    fun anEmptyLibraryIsAskedNothing() {
        val gate = SyncOfferGate()
        gate.canOffer(drive = true, icloud = true)
        assertNull(gate.libraryShown(withBooks = false))
        assertNull(gate.showing)
    }

    @Test
    fun itComesWithTheFirstBookInTheLibrary() {
        val gate = SyncOfferGate()
        gate.canOffer(drive = true, icloud = false)
        assertNull(gate.libraryShown(withBooks = false))
        // Adding that book is a touch on the empty library, which does not take the question away.
        gate.touched()
        assertEquals(SyncChoices(drive = true, icloud = false), gate.libraryShown(withBooks = true))
        assertEquals(SyncChoices(drive = true, icloud = false), gate.libraryShown(withBooks = true))
    }

    @Test
    fun learnedAfterTheLibraryIsUpWaitsForTheNextLaunch() {
        val gate = SyncOfferGate()
        assertNull(gate.libraryShown(withBooks = true))
        gate.canOffer(drive = true, icloud = true)
        assertNull(gate.libraryShown(withBooks = true))
        assertNull(gate.showing)
    }

    @Test
    fun anythingDoneBeforeTheLibraryLeavesItForTheNextLaunch() {
        val gate = SyncOfferGate()
        gate.canOffer(drive = true, icloud = false)
        gate.touched()
        assertNull(gate.libraryShown(withBooks = true))
    }

    @Test
    fun aTouchOnTheCardsOwnLibraryDoesNotTakeItAway() {
        val gate = SyncOfferGate()
        gate.canOffer(drive = false, icloud = true)
        assertEquals(SyncChoices(drive = false, icloud = true), gate.libraryShown(withBooks = true))
        gate.touched()
        assertEquals(SyncChoices(drive = false, icloud = true), gate.libraryShown(withBooks = true))
    }

    @Test
    fun notNowHoldsForTheRestOfTheRun() {
        val gate = SyncOfferGate()
        gate.canOffer(drive = true, icloud = true)
        gate.libraryShown(withBooks = true)
        gate.settle()
        assertNull(gate.showing)
        // A book opened and closed, and the platform reporting again, do not bring it back.
        gate.canOffer(drive = true, icloud = true)
        assertNull(gate.libraryShown(withBooks = true))
        assertNull(gate.libraryShown(withBooks = true))
    }

    @Test
    fun nowhereToSyncToAsksNothing() {
        val gate = SyncOfferGate()
        gate.canOffer(drive = false, icloud = false)
        assertNull(gate.libraryShown(withBooks = true))
    }

    @Test
    fun theChoicesStayAsTheyWereWhenAsked() {
        val gate = SyncOfferGate()
        gate.canOffer(drive = true, icloud = true)
        gate.libraryShown(withBooks = true)
        gate.canOffer(drive = true, icloud = false)
        assertEquals(SyncChoices(drive = true, icloud = true), gate.libraryShown(withBooks = true))
    }
}
