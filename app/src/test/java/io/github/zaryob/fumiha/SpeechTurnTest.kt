package io.github.zaryob.fumiha

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A reading follows the person's turns and ignores everything else. The person's turn is a turn
 * even where two screens share one book position; the voice's own turn and a new layout are not
 * turns at all; and a turn made while the reading is paused only says where a resume must go on.
 */
class SpeechTurnTest {
    @Test
    fun aPersonTurningWhileTheVoiceReadsFollowsFromTheNewPage() {
        assertEquals(
            SpeechTurn.FOLLOW,
            speechTurnFor(personMoved = true, voiceMoved = false, speaking = true, paused = false),
        )
    }

    @Test
    fun aPersonTurningWhilePausedWaitsForTheResumeToFollow() {
        // Turning a paused page must not start the voice, and the resume must go on from the page
        // in view rather than being pulled back to the old one.
        assertEquals(
            SpeechTurn.WAIT_FOR_RESUME,
            speechTurnFor(personMoved = true, voiceMoved = false, speaking = true, paused = true),
        )
    }

    @Test
    fun theVoicesOwnTurnDoesNotRestartTheReading() {
        assertEquals(
            SpeechTurn.NONE,
            speechTurnFor(personMoved = false, voiceMoved = true, speaking = true, paused = false),
        )
        // Even if a person's mark were left over, the voice's move is never read as a hand turn.
        assertEquals(
            SpeechTurn.NONE,
            speechTurnFor(personMoved = true, voiceMoved = true, speaking = true, paused = false),
        )
    }

    @Test
    fun aNewLayoutIsNotAHandTurnAndDoesNotRestartTheReading() {
        // Type size, rotation or the split relaid the chapter; nothing asked for this move.
        assertEquals(
            SpeechTurn.NONE,
            speechTurnFor(personMoved = false, voiceMoved = false, speaking = true, paused = false),
        )
        assertEquals(
            SpeechTurn.NONE,
            speechTurnFor(personMoved = false, voiceMoved = false, speaking = true, paused = true),
        )
    }

    @Test
    fun aTurnWithNoReadingDoesNothing() {
        assertEquals(
            SpeechTurn.NONE,
            speechTurnFor(personMoved = true, voiceMoved = false, speaking = false, paused = false),
        )
        assertEquals(
            SpeechTurn.NONE,
            speechTurnFor(personMoved = true, voiceMoved = false, speaking = false, paused = true),
        )
    }

    @Test
    fun aPersonsTurnTakesTheMarkFromAVoiceTurnThatMovedNothing() {
        // The voice's turn at the last screen moved nothing but stayed marked. The person's next
        // turn is theirs: it owns the mark, so the reading follows it.
        assertEquals(true to false, turnMarks(personAsked = true, taken = true))
        assertEquals(false to true, turnMarks(personAsked = false, taken = true))
    }

    @Test
    fun aTurnTheEngineRefusedLeavesNoMark() {
        // Last screen, already there: no move follows, so the mark must not wait for the next turn.
        assertEquals(false to false, turnMarks(personAsked = true, taken = false))
        assertEquals(false to false, turnMarks(personAsked = false, taken = false))
    }
}
