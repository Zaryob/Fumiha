package io.github.zaryob.fumiha

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zaryob.fumiha.prototype.data.CatalogView
import io.github.zaryob.fumiha.prototype.data.DemoBook
import io.github.zaryob.fumiha.prototype.data.initialCatalogState
import io.github.zaryob.fumiha.prototype.reader.PrototypeReader
import io.github.zaryob.fumiha.prototype.reader.R as ReaderR
import io.github.zaryob.fumiha.prototype.ui.PrototypeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ReaderOverlayTest {
    @get:Rule val compose = createComposeRule()
    private val book = DemoBook(1, "Reader", "", "PDF", 0, "", 0, emptyList(), 1.0, "", 1, 1, 1, true)
    private var state by mutableStateOf(
        initialCatalogState().withCatalog(listOf(book), CatalogView())
            .update("screen" to "reader", "r.book" to book.id, "r.quick" to false),
    )

    private fun showReader() {
        compose.setContent {
            PrototypeTheme(labels = false, leftHand = false, dispatch = { state = state.reduce(it) }) {
                PrototypeReader(state, Modifier.size(360.dp, 640.dp)) { Box(it.testTag("paper")) }
            }
        }
    }

    @Test fun toolCardsHideTheFooterAndPenWithoutMovingThePage() {
        showReader()
        val page = compose.onNodeWithTag("paper")
        val indicator = compose.onNodeWithTag("reader-page-indicator", useUnmergedTree = true)
        val pen = compose.onNodeWithTag("reader-pen")
        val bounds = page.fetchSemanticsNode().boundsInRoot
        for (mode in listOf("selection", "selectionNote", "annotation")) {
            indicator.assertIsDisplayed()
            pen.assertIsDisplayed()
            compose.runOnIdle { state = state.update("r.tool.mode" to mode) }
            indicator.assertDoesNotExist()
            pen.assertDoesNotExist()
            assertEquals(bounds, page.fetchSemanticsNode().boundsInRoot)
            compose.runOnIdle { state = state.update("r.tool.mode" to "") }
        }
        indicator.assertIsDisplayed()
        pen.assertIsDisplayed()
    }

    @Test fun sharedCardsDispatchPronunciationAndQuoteSourceActions() {
        val actions = mutableListOf<String>()
        val dispatch: (String) -> Unit = { actions += it }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        state = state.update("r.tool.mode" to "name", "r.tool.name" to "Michael")
        compose.setContent {
            PrototypeTheme(labels = false, leftHand = false, dispatch = dispatch) {
                ReaderToolDialog(state, selection = null, dispatch = dispatch)
            }
        }
        compose.onNodeWithTag("spoken-name-field").performTextReplacement("Maykıl")
        compose.onNodeWithText(context.getString(ReaderR.string.tools_name_try)).performClick()
        compose.onNodeWithText(context.getString(ReaderR.string.tools_name_save)).performClick()
        compose.runOnIdle {
            assertEquals(listOf("ttsNameTry:Maykıl", "ttsNameSave:Maykıl"), actions)
            state = state.update(
                "r.tool.mode" to "relink", "r.tool.text" to "Old source",
                "r.tool.relinkMatches" to listOf("42" to "New source"),
            )
        }
        compose.onNodeWithTag("relink-dialog").assertIsDisplayed()
        compose.onNodeWithText("New source").performClick()
        compose.runOnIdle { assertEquals("relinkSelect:42", actions.last()) }
    }

    @Test fun phoneStylePanelLeavesRoomForTheSidePenStrip() {
        showReader()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.onNodeWithTag("reader-pen").performClick()
        val first = compose.onNodeWithContentDescription(context.getString(ReaderR.string.reader_pen_preset, 1))
        first.assertIsDisplayed().performClick()
        val panel = compose.onNodeWithTag("reader-pen-panel-style").assertIsDisplayed()
        first.assertIsDisplayed().assertWidthIsAtLeast(48.dp)
        assertTrue(panel.fetchSemanticsNode().boundsInRoot.right <= first.fetchSemanticsNode().boundsInRoot.left)
    }
}
