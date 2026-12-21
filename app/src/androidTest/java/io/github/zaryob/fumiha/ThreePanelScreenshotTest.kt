package io.github.zaryob.fumiha

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
 * The reader on a phone that folds in three, drawn as pictures to look at: the two hinges and the
 * three panels each carrying content. The density is fixed at 1 so a 1000 dp wide scene fits the
 * emulator's pixels; this changes nothing on the device, it only lets the picture be taken whole.
 */
@RunWith(AndroidJUnit4::class)
class ThreePanelScreenshotTest {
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
    private fun Notebook(modifier: Modifier, placement: String) {
        if (placement == "source") {
            // The real source pane is only a strip at the book's foot; the page stays visible above it.
            Box(modifier) {
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(52.dp).background(Color(0xFFECE7DC)),
                ) {
                    Text("Book / Highlights", Modifier.padding(12.dp), fontSize = 15.sp, color = Color(0xFF1E1D1B))
                }
            }
            return
        }
        Box(modifier.background(Color(0xFFECE7DC))) {
            Text("Notebook ($placement)\ntyped text and ink", Modifier.padding(12.dp), fontSize = 15.sp, color = Color(0xFF1E1D1B))
        }
    }

    private fun draw(name: String, split: String) {
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(1f),
                LocalWindowLayout provides window,
                LocalDispatch provides {},
                LocalNotebookPane provides { modifier, placement -> Notebook(modifier, placement) },
            ) {
                Box(Modifier.size(1000.dp, 700.dp).testTag("three-panel-root")) {
                    PrototypeReader(
                        state(split),
                        pageContent = { modifier ->
                            Box(modifier.background(Color(0xFFFFFDF8))) {
                                Text(
                                    "The book's page 30\n\nthe sentence being read stays here",
                                    Modifier.padding(16.dp),
                                    fontSize = 18.sp,
                                    color = Color(0xFF1E1D1B),
                                )
                            }
                        },
                        comparisonContent = { modifier ->
                            Box(modifier.background(Color(0xFFF6EFE2))) {
                                Text("The second book, page 3", Modifier.padding(16.dp), fontSize = 17.sp, color = Color(0xFF1E1D1B))
                            }
                        },
                    )
                }
            }
        }
        val picture = compose.onNodeWithTag("three-panel-root").captureToImage().asAndroidBitmap()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getExternalFilesDir(null)!!.resolve("$name.png").outputStream().use {
            picture.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun notebookSplit() = draw("three-panel-notebook", "text")

    @Test
    fun compareSplit() = draw("three-panel-compare", "doc")
}
