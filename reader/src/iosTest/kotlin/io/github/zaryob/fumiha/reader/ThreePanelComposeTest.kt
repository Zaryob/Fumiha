package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.FoldLine
import io.github.zaryob.fumiha.core.ui.FoldOrientation
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.LocalNotebookPane
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.WindowLayout
import io.github.zaryob.fumiha.engine.DocumentChapter
import io.github.zaryob.fumiha.engine.DocumentTimeline
import io.github.zaryob.fumiha.state.CatalogView
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.initialCatalogState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The reader on a phone that folds in three, fully open: the two hinges divide the window into
 * three panels, and each split puts the right three things between them.
 */
@OptIn(ExperimentalTestApi::class)
class ThreePanelComposeTest {
    private val book = DemoBook(
        id = 1, t = "Kış Bahçesi", a = "Suleyman", f = "EPUB", p = 42, series = "", sn = 0,
        tags = emptyList(), mb = 1.0, dir = "", last = 1, added = 1, pages = 300, fixed = false,
    )

    private fun fold(position: Int): FoldLine = FoldLine(
        position = position.dp,
        orientation = FoldOrientation.Vertical,
        separatesWindow = false,
    )

    // The compose test surface is a little over 1000 dp wide; the panels and both folds stay inside it.
    private val first = fold(330)
    private val second = fold(670)
    private val threeFolds = WindowLayout(
        widthDp = 1000,
        heightDp = 700,
        fold = first,
        folds = listOf(first, second),
    )
    private val flat = WindowLayout(widthDp = 1000, heightDp = 700)

    private fun state(split: String): UiState = initialCatalogState()
        .withCatalog(listOf(book), CatalogView())
        .update(
            "screen" to "reader",
            "r.book" to book.id,
            "r.page" to 30,
            "r.split" to split,
            "r.splitStyle" to "h",
            "r.compare.total" to 10,
            "r.compare.page" to 1,
        )
        .withDocument(
            DocumentTimeline(
                pages = 300,
                chapters = listOf(DocumentChapter("Bahar", 1), DocumentChapter("Kış", 20)),
                passages = emptyList(),
            ),
        )

    @Composable
    private fun Reader(state: UiState, window: WindowLayout) {
        CompositionLocalProvider(
            LocalWindowLayout provides window,
            LocalDispatch provides {},
            LocalNotebookPane provides { modifier, placement ->
                Box(modifier.testTag("notebook-$placement")) { Text("notebook") }
            },
        ) {
            Box(Modifier.size(1000.dp, 700.dp)) {
                PrototypeReader(
                    state,
                    pageContent = { modifier -> Text("page ${state.i("r.page")}", modifier.testTag("book-page")) },
                    comparisonContent = { modifier -> Text("second book", modifier.testTag("compare-page")) },
                )
            }
        }
    }

    @Test
    fun aNotebookSplitShowsTheIndexTheBookAndTheNotebookBetweenTheFolds() = runComposeUiTest {
        setContent { Reader(state("text"), threeFolds) }

        val contents = onNodeWithTag("three-panel-left").getBoundsInRoot()
        val page = onNodeWithTag("three-panel-book").getBoundsInRoot()
        val notebook = onNodeWithTag("three-panel-right").getBoundsInRoot()

        assertEquals(0f, contents.left.value, 0.5f)
        assertEquals(330f, contents.right.value, 0.5f)
        assertEquals(330f, page.left.value, 0.5f)
        assertEquals(670f, page.right.value, 0.5f)
        assertEquals(670f, notebook.left.value, 0.5f)
        assertEquals(1000f, notebook.right.value, 0.5f)
        // Each panel has its content, not an empty page.
        onNodeWithTag("book-page").assertTextEquals("page 30")
        onNodeWithTag("notebook-split").assertExists()
        // The status row stays in the book's panel, clear of both hinges.
        val status = onNodeWithTag("three-panel-status").getBoundsInRoot()
        assertEquals(330f, status.left.value, 1f)
        assertEquals(670f, status.right.value, 1f)
    }

    @Test
    fun aCompareSplitShowsTheBookTheSecondBookAndTheNotebook() = runComposeUiTest {
        setContent { Reader(state("doc"), threeFolds) }

        val page = onNodeWithTag("three-panel-left").getBoundsInRoot()
        val compare = onNodeWithTag("three-panel-book").getBoundsInRoot()
        val notebook = onNodeWithTag("three-panel-right").getBoundsInRoot()

        assertEquals(0f, page.left.value, 0.5f)
        assertEquals(330f, page.right.value, 0.5f)
        assertEquals(330f, compare.left.value, 0.5f)
        assertEquals(670f, compare.right.value, 0.5f)
        assertEquals(670f, notebook.left.value, 0.5f)
        assertEquals(1000f, notebook.right.value, 0.5f)
        onNodeWithTag("book-page").assertTextEquals("page 30")
        onNodeWithTag("compare-page").assertTextEquals("second book")
    }

    @Test
    fun foldedToTwoPartsAndOpenAgainThePageAndTheNotebookStay() = runComposeUiTest {
        var window by mutableStateOf(threeFolds)
        setContent { Reader(state("text"), window) }

        val contents = onNodeWithTag("three-panel-left").getBoundsInRoot()
        onNodeWithTag("book-page").assertTextEquals("page 30")

        window = flat
        waitForIdle()
        // Two parts: today's side-by-side split, with the same page and the same notebook.
        onNodeWithTag("three-panel-left").assertDoesNotExist()
        onNodeWithTag("book-page").assertTextEquals("page 30")
        onNodeWithTag("notebook-split").assertExists()

        window = threeFolds
        waitForIdle()
        onNodeWithTag("three-panel-left").assertExists()
        onNodeWithTag("book-page").assertTextEquals("page 30")
        onNodeWithTag("notebook-split").assertExists()
        // And the index is back where it was, not a blank column.
        assertEquals(contents, onNodeWithTag("three-panel-left").getBoundsInRoot())
    }

    @Test
    fun aNoFoldSplitKeepsTodaysTwoPanelBounds() = runComposeUiTest {
        setContent { Reader(state("text"), flat) }

        val page = onNodeWithTag("book-page").getBoundsInRoot()
        val notebook = onNodeWithTag("notebook-split").getBoundsInRoot()
        // The divider follows the stored 50/50 stop, exactly as before this card.
        assertEquals(0f, page.left.value, 0.5f)
        assertEquals(500f, page.right.value, 0.5f)
        assertEquals(500f, notebook.left.value, 0.5f)
        assertEquals(1000f, notebook.right.value, 0.5f)
    }

    @Test
    fun aOneFoldSplitKeepsTodaysPinnedBounds() = runComposeUiTest {
        val fold = FoldLine(330.dp, FoldOrientation.Vertical, separatesWindow = true)
        val one = WindowLayout(widthDp = 1000, heightDp = 700, fold = fold, folds = listOf(fold))
        setContent { Reader(state("text"), one) }

        val page = onNodeWithTag("book-page").getBoundsInRoot()
        val notebook = onNodeWithTag("notebook-split").getBoundsInRoot()
        // The divider is pinned on the fold's line: 330 / 670, as today.
        assertEquals(0f, page.left.value, 0.5f)
        assertEquals(330f, page.right.value, 0.5f)
        assertEquals(330f, notebook.left.value, 0.5f)
        assertEquals(1000f, notebook.right.value, 0.5f)
    }

    @Test
    fun thePanelsNeverCrossAHinge() = runComposeUiTest {
        val thick = WindowLayout(
            widthDp = 1000,
            heightDp = 700,
            fold = FoldLine(330.dp, FoldOrientation.Vertical, separatesWindow = false, start = 326.dp, end = 334.dp),
            folds = listOf(
                FoldLine(330.dp, FoldOrientation.Vertical, separatesWindow = false, start = 326.dp, end = 334.dp),
                FoldLine(670.dp, FoldOrientation.Vertical, separatesWindow = false, start = 666.dp, end = 674.dp),
            ),
        )
        setContent { Reader(state("text"), thick) }

        val contents = onNodeWithTag("three-panel-left").getBoundsInRoot()
        val page = onNodeWithTag("three-panel-book").getBoundsInRoot()
        val notebook = onNodeWithTag("three-panel-right").getBoundsInRoot()

        assertTrue(contents.right.value <= 326f)
        assertTrue(page.left.value >= 334f && page.right.value <= 666f)
        assertTrue(notebook.left.value >= 674f)
    }
}
