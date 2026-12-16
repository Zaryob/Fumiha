package io.github.zaryob.fumiha.prototype.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotebookCoverTest {
    @Test fun aChosenCoverIsKeptAndAnythingElseFallsBackToTheNotebooksOwn() {
        val chosen = NotebookCover("leaf", "#3D7051")
        assertEquals(chosen, notebookCover(chosen.encode(), "nb-1"))
        assertNull(notebookCover(NOTEBOOK_COVER_PAGE, "nb-1"))
        for (raw in listOf("", "leaf", "leaf:#123456", "paisley:#3D7051")) assertEquals(defaultNotebookCover("nb-1"), notebookCover(raw, "nb-1"))
    }

    @Test fun notebooksMadeOneAfterAnotherGetDifferentCovers() {
        val covers = (0 until 12).map { defaultNotebookCover("nb-${1_797_000_000_000 + it * 60_000L}") }
        assertEquals(covers, (0 until 12).map { defaultNotebookCover("nb-${1_797_000_000_000 + it * 60_000L}") })
        assertTrue("only ${covers.distinct().size} of 12", covers.distinct().size >= 9)
        assertTrue(covers.map { it.color }.distinct().size >= 4)
    }
}
