package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TypedPageTest {
    @Test
    fun aTypedPageOfAFlowingBookCarriesThePageItself() {
        for (pages in listOf(4, 6, 300)) {
            for (page in 1..pages) {
                val action = typedPageAction(page, flowing = true)
                assertEquals("epubPage", action.substringBefore(':'))
                assertEquals(page, action.substringAfter(':').toInt(), "page $page of $pages")
            }
        }
    }

    @Test
    fun aTypedPageOfABookOfPagesJumpsToIt() {
        assertEquals("jump:151", typedPageAction(151, flowing = false))
    }

    @Test
    fun theShareOfATypedPageStaysInTheBookAndNeverGoesBack() {
        for (pages in listOf(1, 4, 6, 300)) {
            val shares = (1..pages).map { typedPageShare(it, pages) }
            assertEquals(0, shares.first())
            assertTrue(shares.all { it in 0..100 })
            assertEquals(shares.sorted(), shares)
        }
    }
}
