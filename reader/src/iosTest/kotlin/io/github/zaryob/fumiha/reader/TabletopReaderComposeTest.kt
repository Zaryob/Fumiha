package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.FoldLine
import io.github.zaryob.fumiha.core.ui.FoldOrientation
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.WindowLayout
import io.github.zaryob.fumiha.core.ui.WindowPosture
import io.github.zaryob.fumiha.state.initialCatalogState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The reader lying half-folded on a table, with the book being read aloud. */
@OptIn(ExperimentalTestApi::class)
class TabletopReaderComposeTest {
    /** A horizontal fold eight dp thick, the window 600 dp tall, the hinge at 296..304. */
    private fun tabletop() = WindowLayout(
        widthDp = 800,
        heightDp = 600,
        fold = FoldLine(
            position = 300.dp,
            orientation = FoldOrientation.Horizontal,
            separatesWindow = true,
            start = 296.dp,
            end = 304.dp,
        ),
        posture = WindowPosture.Tabletop,
    )

    @Test
    fun aTabletopReaderKeepsItsPageAboveTheHingeAndItsSpeechControlsBelow() = runComposeUiTest {
        val state = initialCatalogState().update("r.tts" to true, "r.ttsSentence" to "Bir cümle.")
        setContent {
            CompositionLocalProvider(LocalWindowLayout provides tabletop()) {
                Box(Modifier.size(800.dp, 600.dp)) {
                    TabletopReader(state, Modifier.fillMaxSize()) { bounds ->
                        Box(bounds.testTag("reader-page"))
                    }
                }
            }
        }

        val upper = onNodeWithTag("tabletop-upper").getBoundsInRoot()
        val lower = onNodeWithTag("tabletop-lower").getBoundsInRoot()
        val page = onNodeWithTag("reader-page").getBoundsInRoot()
        val bar = onNodeWithTag("tts-bar").getBoundsInRoot()

        // The page fills the band above the hinge, the speech controls the one below it.
        assertEquals(296f, upper.bottom.value, 0.5f)
        assertTrue(page.top >= upper.top && page.bottom <= upper.bottom)
        assertEquals(304f, lower.top.value, 0.5f)
        assertTrue(bar.top >= lower.top && bar.top < lower.bottom)
        // The hinge strip itself stays empty.
        assertTrue(upper.bottom <= lower.top)
    }

    @Test
    fun theSentenceBeingReadStaysWhenTheDeviceIsOpenedFlatAndFoldedBack() = runComposeUiTest {
        var window by mutableStateOf(tabletop())
        val sentence = "春の朝、窓の外で小さな鳥が鳴いた。"
        val state = initialCatalogState().update(
            "r.tts" to true,
            "r.ttsSingle" to true,
            "r.ttsSentence" to sentence,
            "r.ttsFull" to sentence,
        )
        setContent {
            CompositionLocalProvider(LocalWindowLayout provides window) {
                Box(Modifier.size(800.dp, 600.dp)) {
                    val split = tabletopSplit(
                        posture = window.posture,
                        fold = window.fold,
                        readAloud = state.b("r.tts") || state.b("r.ttsSingle"),
                        windowHeight = 600.dp,
                    )
                    if (split != null) {
                        TabletopReader(state, Modifier.fillMaxSize()) { bounds ->
                            Box(bounds.testTag("reader-page"))
                        }
                    } else {
                        Box(Modifier.fillMaxSize().testTag("reader-page"))
                    }
                }
            }
        }

        // On the table the sentence sits in the upper half and the controls in the lower one.
        onNodeWithTag("single-sentence").assertExists()
        onNodeWithText(sentence).assertExists()
        val upper = onNodeWithTag("tabletop-upper").getBoundsInRoot()
        val lower = onNodeWithTag("tabletop-lower").getBoundsInRoot()
        val bar = onNodeWithTag("tts-bar").getBoundsInRoot()
        assertTrue(bar.top >= lower.top && bar.top < lower.bottom)
        assertTrue(upper.bottom <= lower.top)

        // Opened flat, the reader takes the whole window again.
        window = WindowLayout(widthDp = 800, heightDp = 600)
        waitForIdle()
        onNodeWithTag("tabletop-upper").assertDoesNotExist()
        onNodeWithTag("reader-page").assertExists()
        // and the same sentence is still the one being read.
        assertEquals(sentence, state.s("r.ttsSentence"))

        // Folded back on the table, the sentence is still the one on screen.
        window = tabletop()
        waitForIdle()
        onNodeWithTag("single-sentence").assertExists()
        onNodeWithText(sentence).assertExists()
    }

    @Test
    fun theSpeechControlsStandLargerInTheMiddleOfTheLowerHalf() = runComposeUiTest {
        val state = initialCatalogState().update("r.tts" to true, "r.ttsSentence" to "Bir cümle.")
        setContent {
            CompositionLocalProvider(LocalWindowLayout provides tabletop()) {
                Box(Modifier.size(800.dp, 600.dp)) {
                    TabletopReader(state, Modifier.fillMaxSize()) { bounds ->
                        Box(bounds.testTag("reader-page"))
                    }
                }
            }
        }

        val lower = onNodeWithTag("tabletop-lower").getBoundsInRoot()
        val bar = onNodeWithTag("tts-bar").getBoundsInRoot()
        val playPause = onNodeWithTag("tts-play-pause").getBoundsInRoot()

        // Centred in the lower half, not a thin row under the hinge.
        assertEquals((lower.top.value + lower.bottom.value) / 2f, (bar.top.value + bar.bottom.value) / 2f, 2f)
        assertTrue(bar.top > lower.top, "the bar is clear of the hinge")
        // The larger Play/Pause: a target at least 72 dp tall, and wider than that.
        val playHeight = playPause.bottom.value - playPause.top.value
        val playWidth = playPause.right.value - playPause.left.value
        assertTrue(playHeight >= 72f, "Play/Pause is $playHeight dp tall")
        assertTrue(playWidth >= 72f, "Play/Pause is $playWidth dp wide")
    }

    @Test
    fun aLowLowerHalfKeepsTheThinRowUnderTheHinge() = runComposeUiTest {
        // The hinge at 198..202 dp leaves a lower half of 198 dp, too low for the larger controls.
        val low = WindowLayout(
            widthDp = 800,
            heightDp = 400,
            fold = FoldLine(
                position = 200.dp,
                orientation = FoldOrientation.Horizontal,
                separatesWindow = true,
                start = 198.dp,
                end = 202.dp,
            ),
            posture = WindowPosture.Tabletop,
        )
        val state = initialCatalogState().update("r.tts" to true, "r.ttsSentence" to "Bir cümle.")
        setContent {
            CompositionLocalProvider(LocalWindowLayout provides low) {
                Box(Modifier.size(800.dp, 400.dp)) {
                    TabletopReader(state, Modifier.fillMaxSize()) { bounds ->
                        Box(bounds.testTag("reader-page"))
                    }
                }
            }
        }

        val lower = onNodeWithTag("tabletop-lower").getBoundsInRoot()
        val bar = onNodeWithTag("tts-bar").getBoundsInRoot()
        // The row keeps its place at the top of the lower half, as it always had.
        assertEquals(lower.top.value, bar.top.value, 1f)
    }
}
