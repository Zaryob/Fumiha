package io.github.zaryob.fumiha

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.core.ui.LocalMotion
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.WindowLayout
import io.github.zaryob.fumiha.engine.DocumentChapter
import io.github.zaryob.fumiha.engine.DocumentTimeline
import io.github.zaryob.fumiha.library.PrototypeLibrary
import io.github.zaryob.fumiha.reader.PrototypeReader
import io.github.zaryob.fumiha.state.CatalogView
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.initialCatalogState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Ten screens as an e-ink tablet shows them, kept as pictures. They are taken before and after a
 * change to the app's look and compared pixel by pixel: on e-ink nothing may differ. The density is
 * fixed at 1, so the 930 by 1240 dp scene of a 10 inch tablet fits any emulator's screen whole.
 */
@RunWith(AndroidJUnit4::class)
class EInkLookScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val books = listOf("Kış Bahçesi", "Sisli Liman", "Göçmen Kuşların Yolu", "Gelgit ve Fenerler", "Bahçedeki Saat")
        .mapIndexed { index, title ->
            DemoBook(
                id = index + 1, t = title, a = "Elif Aydın", f = if (index == 3) "PDF" else "EPUB", p = index * 20,
                series = "", sn = 0, tags = emptyList(), mb = 1.0, dir = "", last = if (index == 0) 1 else 0, added = 1,
                pages = 300, fixed = index == 3,
            )
        }

    private fun library(vararg fields: Pair<String, Any?>): UiState =
        initialCatalogState().withCatalog(books, CatalogView()).update(*fields)

    private fun reader(vararg fields: Pair<String, Any?>): UiState = library(
        "screen" to "reader", "r.book" to 1, "r.page" to 30, *fields,
    ).withDocument(
        DocumentTimeline(
            pages = 300,
            chapters = listOf(DocumentChapter("Bahar", 1), DocumentChapter("Kış", 20)),
            passages = emptyList(),
        ),
    )

    private fun draw(name: String, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(1f),
                LocalWindowLayout provides WindowLayout(widthDp = 930, heightDp = 1240),
                LocalEInk provides true,
                LocalMotion provides false,
                LocalDispatch provides {},
            ) {
                Box(Modifier.size(930.dp, 1240.dp).testTag("eink-root")) { content() }
            }
        }
        val picture = compose.onNodeWithTag("eink-root").captureToImage().asAndroidBitmap()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getExternalFilesDir(null)!!.resolve("eink-$name.png").outputStream().use {
            picture.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun page(name: String, state: UiState) = draw(name) {
        PrototypeReader(state, pageContent = { modifier ->
            Box(modifier.background(Color.White)) {
                Text("Kar, gece boyunca pencerenin önünde birikti.", Modifier.padding(24.dp), fontSize = 19.sp, color = Color.Black)
            }
        })
    }

    @Test fun libraryHome() = draw("library") { PrototypeLibrary(library()) }

    @Test fun bookCard() = draw("book-card") { PrototypeLibrary(library("sheet" to "book", "lib.book" to 1)) }

    @Test fun librarySearch() = draw("search") { PrototypeLibrary(library("screen" to "search")) }

    @Test fun settings() = draw("settings") { PrototypeLibrary(library("screen" to "settings")) }

    @Test fun profile() = draw("profile") { PrototypeLibrary(library("screen" to "profile")) }

    @Test fun statistics() = draw("stats") { PrototypeLibrary(library("screen" to "stats")) }

    // The status line carries the clock, which would make two takes differ; the menu shows the foot.
    @Test fun readingPage() = page("page", reader("r.status" to false))

    @Test fun readingMenu() = page("menu", reader("r.menu" to true))

    @Test fun lookPanel() = page("look", reader("r.menu" to true, "r.panel" to "look"))

    @Test fun penBar() = page("pen", reader("r.status" to false, "r.pen.on" to true, "r.pen.expanded" to true))
}
