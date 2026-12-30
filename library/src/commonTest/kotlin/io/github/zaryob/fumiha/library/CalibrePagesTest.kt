package io.github.zaryob.fumiha.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CalibrePagesTest {
    private fun page(url: String, next: String? = null) =
        CalibreUiFeed(url, "List $url", listOf(CalibreUiEntry("Book $url", "", null, emptyList())), next, null, null)

    private val root = page("root")
    private val one = page("a1", next = "a2")
    private val two = page("a2", next = "a3")

    @Test fun theNextPageGoesUnderTheOneBefore() {
        val pages = CalibrePages()
        pages.with(one, canGoBack = false)
        pages.ask("a2")
        assertEquals(listOf(one, two), pages.with(two, canGoBack = true))
        // Drawn again, nothing is added, and it is still the list the library opened with.
        assertEquals(listOf(one, two), pages.with(two, canGoBack = true))
        assertTrue(pages.first)
        val shown = shownTogether(listOf(one, two))!!
        assertEquals(listOf("Book a1", "Book a2"), shown.entries.map { it.title })
        assertEquals("a1" to "a3", shown.url to shown.nextUrl)
    }

    @Test fun anotherListStandsAloneAndLeadsBackToTheWholeOne() {
        val pages = CalibrePages()
        pages.with(root, canGoBack = false)
        pages.ask("a1")
        assertEquals(listOf(one), pages.with(one, canGoBack = true))
        assertFalse(pages.first)
        pages.ask("a2")
        pages.with(two, canGoBack = true)
        pages.ask("b")
        assertEquals(listOf(page("b")), pages.with(page("b"), canGoBack = true))
        pages.leave()
        assertEquals(listOf(one, two), pages.with(two, canGoBack = true))
        // Out of the grown list the app goes back a page at a time, and only the last of them is seen.
        pages.leave()
        assertEquals(listOf(root), pages.with(root, canGoBack = false))
        assertTrue(pages.first)
    }

    @Test fun aPageThatDidNotComeIsNotWaitedFor() {
        val pages = CalibrePages()
        pages.with(one, canGoBack = false)
        pages.ask("a2")
        pages.rest()
        assertEquals(listOf(page("found")), pages.with(page("found"), canGoBack = true))
    }

    @Test fun dialogHeadingAndConnectLabelMatchPhoneFlow() {
        assertEquals("Calibre’den indir", calibreDialogHeading(null, "Calibre’den indir"))
        assertEquals("Calibre’den indir", calibreDialogHeading("   ", "Calibre’den indir"))
        assertEquals("Recently Added", calibreDialogHeading("Recently Added", "Calibre’den indir"))
        assertEquals("Bağlan", calibreConnectLabel(busy = false, connecting = "Bağlanıyor…", connect = "Bağlan"))
        assertEquals("Bağlanıyor…", calibreConnectLabel(busy = true, connecting = "Bağlanıyor…", connect = "Bağlan"))
    }
}
