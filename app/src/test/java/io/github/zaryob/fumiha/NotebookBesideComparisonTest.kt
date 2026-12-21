package io.github.zaryob.fumiha

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The notebook standing in the third panel beside a comparison: asking for it there must not take
 * the second book's place, while on a flat or one-hinge window the notebook opens as it always has.
 */
class NotebookBesideComparisonTest {
    @Test
    fun aThreePanelWindowKeepsTheComparison() {
        assertTrue(notebookStaysBesideComparison(split = "doc", threePanels = true))
        assertTrue(notebookStaysBesideComparison(split = "other", threePanels = true))
    }

    @Test
    fun aFlatOrOneHingeWindowOpensTheNotebook() {
        assertFalse(notebookStaysBesideComparison(split = "doc", threePanels = false))
        assertFalse(notebookStaysBesideComparison(split = "other", threePanels = false))
    }

    @Test
    fun onlyAComparisonCounts() {
        assertFalse(notebookStaysBesideComparison(split = "text", threePanels = true))
        assertFalse(notebookStaysBesideComparison(split = "ink", threePanels = true))
        assertFalse(notebookStaysBesideComparison(split = "", threePanels = true))
    }
}
