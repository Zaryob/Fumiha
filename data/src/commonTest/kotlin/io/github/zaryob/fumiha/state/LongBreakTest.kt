package io.github.zaryob.fumiha.state

import io.github.zaryob.fumiha.engine.DocumentChapter
import io.github.zaryob.fumiha.engine.DocumentTimeline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The line that says where reading stopped, once, after a long time away. */
class LongBreakTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = 100 * day

    private fun reading(page: Int, chapters: List<DocumentChapter> = listOf(DocumentChapter("One", 1), DocumentChapter("Two", 10))) =
        initialCatalogState().withDocument(DocumentTimeline(pages = 40, chapters = chapters, passages = emptyList()))
            .update("screen" to "reader", "r.page" to page, "r.menuHint" to false)

    @Test
    fun threeDaysAreALongBreak() {
        assertFalse(isLongBreak(now - 3 * day + 1, now))
        assertTrue(isLongBreak(now - 3 * day, now))
        assertFalse(isLongBreak(null, now))
        assertFalse(isLongBreak(0, now))
        assertFalse(isLongBreak(now + day, now))
    }

    @Test
    fun itLeadsToTheHeadOfTheChapter() {
        assertEquals(WereHere(10), reading(14).comingBack(now - 5 * day, now).wereHere())
        assertNull(reading(14).comingBack(now - day, now).wereHere())
        assertNull(reading(14).comingBack(now - 5 * day, now, elsewhere = true).wereHere())
    }

    @Test
    fun nothingIsSaidWhereThereIsNothingBefore() {
        assertNull(reading(10).comingBack(now - 5 * day, now).wereHere())
        assertNull(reading(1, chapters = emptyList()).comingBack(now - 5 * day, now).wereHere())
    }

    @Test
    fun aBookWithoutChaptersOnlySaysIt() {
        assertEquals(WereHere(null), reading(14, chapters = emptyList()).comingBack(now - 5 * day, now).wereHere())
        assertEquals(WereHere(null), reading(4, chapters = listOf(DocumentChapter("Late", 9))).comingBack(now - 5 * day, now).wereHere())
    }

    @Test
    fun aFlowingChapterOnOnePageIsCountedByItsScreens() {
        val back = reading(10).comingBack(now - 5 * day, now)
        assertNull(back.update("r.part" to 0, "r.parts" to 0).wereHere())
        assertNull(back.update("r.part" to 1, "r.parts" to 6).wereHere())
        assertEquals(WereHere(10), back.update("r.part" to 4, "r.parts" to 6).wereHere())
    }

    @Test
    fun itIsSaidOnceForOneReturn() {
        val back = reading(14).comingBack(now - 5 * day, now)
        val turned = back.update("r.page" to 15).movedOn()
        assertNull(turned.wereHere())
        assertNull(turned.update("r.page" to 14).wereHere())
        assertNull(back.reduce("libDirect").reduce("open:1").update("r.page" to 14).wereHere())
    }

    @Test
    fun aPageThatFallsBackEndsNothing() {
        val back = reading(14).comingBack(now - 5 * day, now)
        val pulled = back.update("r.page" to 15).movedOn()
        assertEquals(WereHere(10), pulled.update("r.page" to 14).turnTakenBack(back.saysWereHere).wereHere())
        assertNull(pulled.update("r.page" to 16).movedOn().turnTakenBack(pulled.saysWereHere).wereHere())
    }

    @Test
    fun theAppLeftWithTheBookOpenSaysItToo() {
        assertEquals(WereHere(10), reading(14).backInApp(now - 4 * day, now).wereHere())
        assertNull(reading(14).backInApp(now - day, now).wereHere())
        val back = reading(14).comingBack(now - 5 * day, now)
        assertEquals(WereHere(10), back.backInApp(now - 1000, now).wereHere())
    }

    @Test
    fun theFirstHintAboutTheMenuGoesBefore() {
        assertNull(reading(14).comingBack(now - 5 * day, now).update("r.menuHint" to true).wereHere())
    }
}
