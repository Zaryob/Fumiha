package io.github.zaryob.fumiha.core.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class InnerBacksTest {
    @Test
    fun whatWasOpenedLastClosesFirst() {
        val backs = InnerBacks()
        val closed = mutableListOf<String>()
        assertNull(backs.top)
        backs.close()
        val creatorGone = backs.add(InnerPage(showsBeneath = true)) { closed += "creator" }
        val papersGone = backs.add(InnerPage()) { closed += "papers" }
        assertEquals(InnerPage(), backs.top)
        backs.close()
        papersGone()
        assertEquals(InnerPage(showsBeneath = true), backs.top)
        backs.close()
        creatorGone()
        assertEquals(listOf("papers", "creator"), closed)
        assertNull(backs.top)
    }

    @Test
    fun twoAlikeAreTakenOffApart() {
        val backs = InnerBacks()
        val closed = mutableListOf<Int>()
        val firstGone = backs.add(InnerPage()) { closed += 1 }
        backs.add(InnerPage()) { closed += 2 }
        firstGone()
        backs.close()
        assertEquals(listOf(2), closed)
    }
}
