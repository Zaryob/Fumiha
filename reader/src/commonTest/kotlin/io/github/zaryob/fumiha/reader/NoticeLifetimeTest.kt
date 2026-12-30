package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** How long the notices at the foot of a page stand. */
class NoticeLifetimeTest {
    @Test
    fun aWordAboutWhatHappenedGoesInFourSeconds() {
        assertEquals(4_000L, noticeLifetimeMs(undoOrChange = false))
    }

    @Test
    fun anOfferToTakeItBackOrChangeItStaysSix() {
        assertEquals(6_000L, noticeLifetimeMs(undoOrChange = true))
        assertTrue(noticeLifetimeMs(undoOrChange = true) > noticeLifetimeMs(undoOrChange = false))
    }
}
