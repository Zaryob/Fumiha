package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.LocalDispatch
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

/** The cover screen of a flip phone: the player while a book is read, and where the reader left off. */
@OptIn(ExperimentalTestApi::class)
class CoverScreenComposeTest {
    private val book = DemoBook(
        id = 1, t = "Kış Bahçesi", a = "Suleyman", f = "EPUB", p = 42, series = "", sn = 0,
        tags = emptyList(), mb = 1.0, dir = "", last = 1, added = 1, pages = 300, fixed = false,
    )
    private val cover = WindowLayout(widthDp = 400, heightDp = 480, hasCoverScreen = true)
    private val open = WindowLayout(widthDp = 800, heightDp = 600)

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

    @Test
    fun withNothingReadTheCoverSaysWhereTheReaderLeftOff() = runComposeUiTest {
        val actions = mutableListOf<String>()
        var opened = 0
        setContent {
            CompositionLocalProvider(LocalWindowLayout provides cover, LocalDispatch provides { actions += it }) {
                CoverScreen(state(), book, onOpenBook = { opened++ })
            }
        }

        onNodeWithTag("cover-idle").assertExists()
        onNodeWithTag("cover-title").assertTextEquals("Kış Bahçesi")
        onNodeWithTag("cover-chapter").assertTextEquals("Chapter 2 · Kış")
        onNodeWithTag("cover-percent").assertTextContains("%", substring = true)
        // One button, and it starts the reader's own speech from the saved place.
        onNodeWithTag("cover-read").assertExists().performClick()
        assertEquals(listOf("tts"), actions)
        onNodeWithTag("cover-play").assertDoesNotExist()
        onNodeWithTag("cover-listening").assertDoesNotExist()
        // And one way out to the page itself, for a window wrongly taken for a cover.
        onNodeWithTag("cover-open-book").assertExists().performClick()
        assertEquals(1, opened)
        // The book's title is the other way out.
        onNodeWithTag("cover-title").performClick()
        assertEquals(2, opened)
    }

    @Test
    fun whileReadingTheCoverIsTheSentenceAndItsTwoControls() = runComposeUiTest {
        val sentence = "Kar, gece boyunca pencerenin önünde birikti."
        val previous = "Hava akşamdan beri soğuktu."
        val actions = mutableListOf<String>()
        var opened = 0
        val reading = state().update(
            "r.tts" to true, "r.ttsFull" to sentence, "r.ttsSentence" to sentence, "r.ttsPrev" to previous,
        )
        setContent {
            CompositionLocalProvider(LocalWindowLayout provides cover, LocalDispatch provides { actions += it }) {
                CoverScreen(reading, book, onOpenBook = { opened++ })
            }
        }

        onNodeWithTag("cover-listening").assertExists()
        onNodeWithText(sentence).assertExists()
        onNodeWithText(previous).assertExists()
        // Play/Pause and Next, and nothing else: no title, no cover, no stop or speed.
        onNodeWithTag("cover-title").assertDoesNotExist()
        onNodeWithTag("cover-read").assertDoesNotExist()
        onNodeWithTag("cover-play").assertExists().performClick()
        onNodeWithTag("cover-next").assertExists().performClick()
        assertEquals(listOf("ttsPause", "ttsSkip:1"), actions)
        // The page stays reachable while the book is read aloud as well.
        onNodeWithTag("cover-open-book").assertExists().performClick()
        assertEquals(1, opened)
    }

    @Test
    fun theSameSentenceStaysWhenTheWindowOpensAndFoldsBack() = runComposeUiTest {
        val sentence = "Kar, gece boyunca pencerenin önünde birikti."
        val reading = state().update(
            "r.tts" to true, "r.ttsFull" to sentence, "r.ttsSentence" to sentence,
            "r.ttsPrev" to "Hava akşamdan beri soğuktu.",
        )
        var window by mutableStateOf(cover)
        setContent {
            CompositionLocalProvider(LocalWindowLayout provides window) {
                Box(Modifier.fillMaxSize()) { PrototypeReader(reading, Modifier.fillMaxSize()) }
            }
        }

        // On the cover the sentence is what the player shows.
        onNodeWithTag("cover-listening").assertExists()
        onNodeWithText(sentence).assertExists()

        // Opening the phone gives the same activity's window to the open reader.
        window = open
        waitForIdle()
        onNodeWithTag("cover-listening").assertDoesNotExist()
        onNodeWithTag("reader").assertExists()
        assertEquals(sentence, reading.s("r.ttsFull"))

        // Folded back, the same sentence is still on the cover: the model never lost it.
        window = cover
        waitForIdle()
        onNodeWithTag("cover-listening").assertExists()
        onNodeWithText(sentence).assertExists()
        assertEquals(sentence, reading.s("r.ttsFull"))

        // A wrong guess never keeps the page away: one tap opens the book from the cover.
        onNodeWithTag("cover-open-book").performClick()
        waitForIdle()
        onNodeWithTag("cover-listening").assertDoesNotExist()
        onNodeWithTag("reader").assertExists()

        // Opening the phone clears that, so folding it back shows the cover again.
        window = open
        waitForIdle()
        window = cover
        waitForIdle()
        onNodeWithTag("cover-listening").assertExists()
    }

    @Test
    fun halfAPhoneInSplitScreenKeepsThePage() = runComposeUiTest {
        // The 412x915 phone leaves a 412x452 half beside another app: as small and upright as a
        // cover, but it is where the person was reading, so the reader must stay.
        val splitHalf = WindowLayout(widthDp = 412, heightDp = 452, hasCoverScreen = true, sharesScreen = true)
        setContent {
            CompositionLocalProvider(LocalWindowLayout provides splitHalf) {
                Box(Modifier.fillMaxSize()) { PrototypeReader(state(), Modifier.fillMaxSize()) }
            }
        }

        onNodeWithTag("reader").assertExists()
        onNodeWithTag("cover-idle").assertDoesNotExist()
        onNodeWithTag("cover-listening").assertDoesNotExist()
        // The way out is not needed: the page itself is what the window shows.
        onNodeWithTag("cover-open-book").assertDoesNotExist()
    }

    @Test
    fun aCoverSizedWindowWhereCoverScreensDoNotExistKeepsThePage() = runComposeUiTest {
        // A small iPad window is a real reader window: the platform says it has no cover screens,
        // so the same size that is a cover on a flip phone draws the reader here.
        val smallWindow = WindowLayout(widthDp = 400, heightDp = 480)
        setContent {
            CompositionLocalProvider(LocalWindowLayout provides smallWindow) {
                Box(Modifier.fillMaxSize()) { PrototypeReader(state(), Modifier.fillMaxSize()) }
            }
        }

        onNodeWithTag("reader").assertExists()
        onNodeWithTag("cover-idle").assertDoesNotExist()
    }
}
