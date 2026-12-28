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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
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
 * One pen beside a notebook, in every layout that shows the book and the notebook together: the
 * notebook's bar is the only pen control, and a finger on the book still turns its page.
 */
@OptIn(ExperimentalTestApi::class)
class NotebookPenComposeTest {
    private val book = DemoBook(
        id = 1, t = "Kış Bahçesi", a = "Suleyman", f = "EPUB", p = 42, series = "", sn = 0,
        tags = emptyList(), mb = 1.0, dir = "", last = 1, added = 1, pages = 300, fixed = false,
    )

    private fun readerState(split: String, style: String): UiState = initialCatalogState()
        .withCatalog(listOf(book), CatalogView())
        .update(
            "screen" to "reader",
            "r.book" to book.id,
            "r.page" to 30,
            "r.split" to split,
            "r.splitStyle" to style,
            "r.splitForm" to "stack",
            "r.pen.on" to false,
            "r.pen.palm" to false,
            "r.touch" to true,
            "r.epub" to true,
            "r.quick" to false,
        )
        .withDocument(
            DocumentTimeline(
                pages = 300,
                chapters = listOf(DocumentChapter("Bahar", 1), DocumentChapter("Kış", 20)),
                passages = emptyList(),
            ),
        )

    private val sideBySide = WindowLayout(widthDp = 1200, heightDp = 800)
    private val stacked = WindowLayout(widthDp = 500, heightDp = 900)
    private val threePanels = WindowLayout(
        widthDp = 1000,
        heightDp = 700,
        fold = FoldLine(330.dp, FoldOrientation.Vertical, separatesWindow = false),
        folds = listOf(
            FoldLine(330.dp, FoldOrientation.Vertical, separatesWindow = false),
            FoldLine(670.dp, FoldOrientation.Vertical, separatesWindow = false),
        ),
    )

    /** The notebook's bar in pen mode, as the notebook itself draws it beside the book. */
    @Composable
    private fun Notebook(state: UiState, modifier: Modifier, placement: String) {
        // "source" is the small strip over the page, not the notebook's own sheet.
        if (placement != "split") {
            Box(modifier)
            return
        }
        NotePenBar(
            state, vertical = true, canUndo = false, undoAction = sharedUndoAction("notebook"),
            hasInk = false, clearAction = "scrapClearInk", modifier = modifier,
        )
    }

    private fun ComposeUiTest.penControls(): Int =
        onAllNodesWithTag("note-pen-bar", useUnmergedTree = true).fetchSemanticsNodes().size +
            onAllNodesWithTag("reader-pen", useUnmergedTree = true).fetchSemanticsNodes().size +
            onAllNodesWithTag("reader-eraser", useUnmergedTree = true).fetchSemanticsNodes().size

    private fun composeReader(
        window: WindowLayout,
        state: UiState,
        withNotebook: Boolean = true,
        dispatch: (String) -> Unit = {},
        block: ComposeUiTest.() -> Unit,
    ) = runComposeUiTest {
        val width = window.widthDp.dp
        val height = window.heightDp.dp
        val notebookPane: (@Composable (Modifier, String) -> Unit)? = if (withNotebook) {
            { modifier, placement -> Notebook(state, modifier, placement) }
        } else {
            null
        }
        setContent {
            CompositionLocalProvider(
                LocalWindowLayout provides window,
                LocalDispatch provides dispatch,
                LocalNotebookPane provides notebookPane,
            ) {
                Box(Modifier.size(width, height)) {
                    PrototypeReader(
                        state,
                        pageContent = { modifier -> Text("page ${state.i("r.page")}", modifier.testTag("book-page")) },
                    )
                }
            }
        }
        block()
    }

    @Test
    fun onePenMenuBesideANotebookInEveryLayout() {
        listOf(sideBySide to readerState("text", "h"), stacked to readerState("text", "v"),
            threePanels to readerState("text", "h")).forEach { (window, state) ->
            composeReader(window, state) {
                assertEquals(1, penControls(), "one pen control beside a notebook")
                assertEquals(1, onAllNodesWithTag("note-pen-bar", useUnmergedTree = true).fetchSemanticsNodes().size)
                assertEquals(0, onAllNodesWithTag("reader-pen", useUnmergedTree = true).fetchSemanticsNodes().size)
            }
        }
    }

    @Test
    fun theBookKeepsItsOwnOnePenMenuWhenTheNotebookCloses() {
        // With no notebook there is no split and no notebook bar: the book's own button is back.
        val state = readerState("", "h").update("r.pen.on" to false)
        composeReader(sideBySide, state, withNotebook = false) {
            assertEquals(1, penControls(), "one pen control when the notebook is not there")
            assertEquals(0, onAllNodesWithTag("note-pen-bar", useUnmergedTree = true).fetchSemanticsNodes().size)
            assertEquals(1, onAllNodesWithTag("reader-pen", useUnmergedTree = true).fetchSemanticsNodes().size)
        }
    }

    @Test
    fun aPenTurnedOnByTheStylusButtonOrAShortcutDoesNotAddASecondMenu() {
        // The stylus button, a shortcut and the Pencil's double tap all reach the same pen state:
        // the pen out, the eraser in hand, or the palette asked for. Each leaves one menu.
        val states = listOf(
            readerState("text", "h").update("r.pen.on" to true, "r.pen.expanded" to true),
            readerState("text", "h").update("r.pen.on" to true, "r.pen.tool" to "eraser", "r.pen.expanded" to true),
            readerState("text", "h").update("r.pen.on" to true, "r.pen.paletteRequest" to 1),
        )
        states.forEach { state ->
            composeReader(sideBySide, state) {
                assertEquals(1, penControls(), "a pen turned on elsewhere still leaves one menu")
                assertEquals(1, onAllNodesWithTag("note-pen-bar", useUnmergedTree = true).fetchSemanticsNodes().size)
            }
        }
    }

    @Test
    fun aFingerOnTheBookTurnsItsPageWhileTheNotebooksPenIsPicked() = runComposeUiTest {
        // The book's own pen was out when the notebook opened: the notebook's bar is the one menu
        // now, and the page under a finger still turns instead of being taken by that old pen.
        var state by mutableStateOf(
            // A paged book, whose tap zones are the page's own, so the finger's turn is the reader's.
            readerState("text", "v").update("r.pen.on" to true, "r.pen.expanded" to false, "r.epub" to false),
        )
        setContent {
            CompositionLocalProvider(
                LocalWindowLayout provides stacked,
                LocalDispatch provides { action -> state = state.reduce(action) },
                LocalNotebookPane provides { modifier, placement -> Notebook(state, modifier, placement) },
            ) {
                Box(Modifier.size(500.dp, 900.dp)) {
                    PrototypeReader(
                        state,
                        pageContent = { modifier -> Text("page ${state.i("r.page")}", modifier.testTag("book-page")) },
                    )
                }
            }
        }
        val page = state.i("r.page")
        onNodeWithTag("book-page").performTouchInput {
            // The next-page zone: the right third of the page, away from the centre that opens the menu.
            click(Offset(width * 0.9f, height * 0.5f))
        }
        waitForIdle()
        assertEquals(page + 1, state.i("r.page"), "a finger still turns the page beside a notebook")
        assertTrue(state.ink().isEmpty(), "a finger leaves no ink")
    }
}
