package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.LocalOverlayBounds
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.WindowLayout
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.initialCatalogState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

@OptIn(ExperimentalTestApi::class)
class PenBarMotionComposeTest {
    private fun state(pen: Boolean): UiState = initialCatalogState().update(
        "screen" to "reader", "r.pen.on" to pen, "r.pen.expanded" to true, "r.pen.tool" to "pen", "r.pen.dock" to "side", "r.quick" to false,
    )

    /** Opens and shuts the bar with the clock held, and looks at what the pen engine is told of it, frame by frame. */
    private fun opensAndShuts(window: WindowLayout, eraser: SemanticsMatcher, bar: @Composable BoxScope.(UiState, PenBarMotion) -> Unit) = runComposeUiTest {
        var shown by mutableStateOf(state(pen = false))
        val told = mutableListOf<Rect?>()
        val asked = mutableListOf<String>()
        setContent {
            CompositionLocalProvider(
                LocalWindowLayout provides window,
                LocalDispatch provides { asked += it },
                LocalOverlayBounds provides { key, rect -> if (key == "penBar") told += rect },
            ) {
                Box(Modifier.size(window.widthDp.dp, window.heightDp.dp)) {
                    val motion = rememberPenBarMotion()
                    motion.Stands(shown.b("r.pen.on"))
                    motion.Leaving()
                    bar(shown, motion)
                }
            }
        }
        waitForIdle()
        told.clear()
        mainClock.autoAdvance = false
        shown = state(pen = true)
        mainClock.advanceTimeByFrame()
        val place = assertNotNull(told.lastOrNull(), "the bar is told as it begins to open")
        val first = told.size
        onNode(eraser).performClick()
        assertEquals(1, asked.size, "a button is touched from the first frame")
        repeat(30) { mainClock.advanceTimeByFrame() }
        assertEquals(first, told.size, "nothing more is told while the bar comes")
        assertEquals(place, told.last())

        told.clear()
        shown = state(pen = false)
        mainClock.advanceTimeByFrame()
        assertEquals(listOf<Rect?>(null), told, "its place is given back as it begins to go")
        repeat(15) { mainClock.advanceTimeByFrame() }
        assertEquals(1, told.size)
    }

    @Test
    fun aPhonesBarIsToldOnceAndTouchedAtOnce() = opensAndShuts(WindowLayout(widthDp = 400, heightDp = 860), hasTestTag("phone-pen-eraser")) { state, motion ->
        if (state.b("r.pen.on")) CompositionLocalProvider(LocalPenBarMotion provides motion) {
            PhonePenBar(bookPhonePen(state), "bottom", 860.dp, Modifier.align(Alignment.BottomCenter))
        }
    }

    @Test
    fun aTabletsBarIsToldOnceAndTouchedAtOnce() = opensAndShuts(WindowLayout(widthDp = 800, heightDp = 1200), hasContentDescription("Eraser") or hasContentDescription("Silgi")) { state, motion ->
        FloatingTools(state, penAllowed = true, penSupported = true, bottomInset = 24.dp, viewportWidth = 800.dp, viewportHeight = 1200.dp, motion = motion)
    }
}
