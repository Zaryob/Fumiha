package io.github.zaryob.fumiha

/** What a move of the place means for a reading going on. */
internal enum class SpeechTurn {
    /** Nothing: the voice moved itself, or the place moved because the page was laid out anew. */
    NONE,

    /** The person turned while the voice read: the reading goes on from the page now in view. */
    FOLLOW,

    /** The person turned while the reading was paused: it waits, and the resume starts from there. */
    WAIT_FOR_RESUME,
}

/**
 * What to do with a reading when the place moved. The voice's own turn is not the person's, and a
 * new layout (type size, rotation, split) is a move of the place but not a hand turn: neither may
 * restart the reading. A hand turn is followed, unless the reading is paused, where it only says
 * where the resume must go on from. A turn smaller than a position is still a turn.
 */
internal fun speechTurnFor(personMoved: Boolean, voiceMoved: Boolean, speaking: Boolean, paused: Boolean): SpeechTurn = when {
    !speaking || voiceMoved || !personMoved -> SpeechTurn.NONE
    paused -> SpeechTurn.WAIT_FOR_RESUME
    else -> SpeechTurn.FOLLOW
}

/**
 * The marks a page turn leaves behind, as (the person's, the voice's). The turn that was asked for
 * most recently owns the move, so a person's turn takes the mark from a voice turn that moved
 * nothing and stayed marked. A turn the engine refused leaves no mark at all: the next turn, the
 * person's, must not be taken for it.
 */
internal fun turnMarks(personAsked: Boolean, taken: Boolean): Pair<Boolean, Boolean> = when {
    !taken -> false to false
    personAsked -> true to false
    else -> false to true
}
