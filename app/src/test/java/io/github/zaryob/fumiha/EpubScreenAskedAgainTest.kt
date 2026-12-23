package io.github.zaryob.fumiha

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EpubScreenAskedAgainTest {
    @Test
    fun aPageThatNamedItsFirstScreenBeforeItWasMovedIsAskedAgain() {
        assertTrue(epubScreenAskedAgain(answered = 0, counted = 1))
    }

    @Test
    fun aPageThatHasNotAnsweredIsAskedAgain() {
        assertTrue(epubScreenAskedAgain(answered = null, counted = null))
        assertTrue(epubScreenAskedAgain(answered = null, counted = 1))
    }

    @Test
    fun anAnswerTheEngineAgreesWithOrCannotJudgeStands() {
        assertFalse(epubScreenAskedAgain(answered = 1, counted = 1))
        assertFalse(epubScreenAskedAgain(answered = 1, counted = null))
    }
}
