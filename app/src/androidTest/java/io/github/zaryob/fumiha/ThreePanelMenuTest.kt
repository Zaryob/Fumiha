package io.github.zaryob.fumiha

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.zaryob.fumiha.core.ui.FoldLine
import io.github.zaryob.fumiha.core.ui.FoldOrientation
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.LocalNotebookPane
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.WindowLayout
import io.github.zaryob.fumiha.engine.DocumentChapter
import io.github.zaryob.fumiha.engine.DocumentTimeline
import io.github.zaryob.fumiha.reader.PrototypeReader
import io.github.zaryob.fumiha.state.CatalogView
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.initialCatalogState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The menu opening over a phone that folds in three: the three panels keep their place and size,
 * so the book is not laid out again, and the index already standing in the left panel is not drawn
 * a second time as a sheet over the page.
 */
@RunWith(AndroidJUnit4::class)
class ThreePanelMenuTest {
    @get:Rule val compose = createComposeRule()

    private val book = DemoBook(
        id = 1, t = "Kış Bahçesi", a = "Suleyman", f = "EPUB", p = 42, series = "", sn = 0,
        tags = emptyList(), mb = 1.0, dir = "", last = 1, added = 1, pages = 300, fixed = false,
    )

    private val folds = listOf(
        FoldLine(330.dp, FoldOrientation.Vertical, separatesWindow = false),
        FoldLine(670.dp, FoldOrientation.Vertical, separatesWindow = false),
    )
    private val window = WindowLayout(
        widthDp = 1000,
        heightDp = 700,
        fold = folds.first(),
        folds = folds,
    )

    private fun state(split: String): UiState = initialCatalogState()
        .withCatalog(listOf(book), CatalogView())
        .update(
            "screen" to "reader",
            "r.book" to book.id,
            "r.page" to 30,
            "r.split" to split,
            "r.splitStyle" to "h",
            "r.panel" to "toc",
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

    /** Beside a comparison the left panel holds the book, so the index opens over it as a sheet. */
    @Test
    fun theIndexStillOpensBesideAComparison() = menuOverPanels("doc", indexPanels = 0, indexSheets = 1)

    /** Beside a notebook the index already stands in the left panel and is not drawn twice. */
    @Test
    fun theMenuOpensOverTheThreePanelsWithoutMovingThem() = menuOverPanels("text", indexPanels = 1, indexSheets = 0)

    private fun menuOverPanels(split: String, indexPanels: Int, indexSheets: Int) {
        var uiState by mutableStateOf(state(split))
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(1f),
                LocalWindowLayout provides window,
                LocalDispatch provides {},
                LocalNotebookPane provides { modifier, placement ->
                    Box(modifier.background(Color(0xFFECE7DC))) {
                        Text("Notebook ($placement)", Modifier.padding(12.dp), fontSize = 15.sp)
                    }
                },
            ) {
                Box(Modifier.size(1000.dp, 700.dp).testTag("three-panel-root")) {
                    PrototypeReader(
                        uiState,
                        pageContent = { modifier ->
                            Box(modifier.background(Color(0xFFFFFDF8))) {
                                Text("The book's page", Modifier.padding(16.dp), fontSize = 18.sp)
                            }
                        },
                        comparisonContent = { modifier ->
                            Box(modifier.background(Color(0xFFF6EFE2))) {
                                Text("The second book", Modifier.padding(16.dp), fontSize = 17.sp)
                            }
                        },
                    )
                }
            }
        }

        fun panelsStand() {
            compose.onNodeWithTag("three-panel-left").assertExists()
            compose.onNodeWithTag("three-panel-book").assertWidthIsEqualTo(340.dp)
            compose.onNodeWithTag("three-panel-right").assertExists()
            compose.onAllNodesWithTag("reader-contents-panel").assertCountEquals(indexPanels)
        }
        panelsStand()
        compose.onAllNodesWithTag("reader-menu").assertCountEquals(0)

        compose.runOnIdle { uiState = uiState.update("r.menu" to true) }

        panelsStand()
        // The index is a page of the menu, which opens over the panels where no panel holds it already.
        compose.onAllNodesWithTag("reader-menu").assertCountEquals(indexSheets)
    }
}
