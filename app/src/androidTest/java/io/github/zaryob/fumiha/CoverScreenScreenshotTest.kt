package io.github.zaryob.fumiha

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.WindowLayout
import io.github.zaryob.fumiha.engine.DocumentChapter
import io.github.zaryob.fumiha.engine.DocumentTimeline
import io.github.zaryob.fumiha.reader.CoverScreen
import io.github.zaryob.fumiha.state.CatalogView
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.initialCatalogState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The cover screen of a flip phone, drawn in both states and kept as pictures to look at. */
@RunWith(AndroidJUnit4::class)
class CoverScreenScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val book = DemoBook(
        id = 1, t = "Kış Bahçesi", a = "Suleyman", f = "EPUB", p = 42, series = "", sn = 0,
        tags = emptyList(), mb = 1.0, dir = "", last = 1, added = 1, pages = 300, fixed = false,
    )

    private fun state(): UiState = initialCatalogState()
        .withCatalog(listOf(book), CatalogView())
        .update("screen" to "reader", "r.book" to book.id, "r.page" to 30)
        .withDocument(
            DocumentTimeline(
                pages = 300,
                chapters = listOf(DocumentChapter("Bahar", 1), DocumentChapter("Kış", 20)),
                passages = emptyList(),
            ),
        )

    private fun draw(name: String, state: UiState) {
        compose.setContent {
            CompositionLocalProvider(LocalWindowLayout provides WindowLayout(widthDp = 400, heightDp = 480)) {
                Box(Modifier.size(400.dp, 480.dp)) { CoverScreen(state, book) }
            }
        }
        // The whole cover, including its way out to the page, is what the picture has to show.
        val picture = compose.onRoot().captureToImage().asAndroidBitmap()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getExternalFilesDir(null)!!.resolve("$name.png").outputStream().use {
            picture.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun listening() = draw(
        "cover-listening",
        state().update(
            "r.tts" to true,
            "r.ttsFull" to "Kar, gece boyunca pencerenin önünde birikti.",
            "r.ttsSentence" to "Kar, gece boyunca pencerenin önünde birikti.",
            "r.ttsPrev" to "Hava akşamdan beri soğuktu.",
        ),
    )

    @Test
    fun whereLeftOff() = draw("cover-idle", state())
}
