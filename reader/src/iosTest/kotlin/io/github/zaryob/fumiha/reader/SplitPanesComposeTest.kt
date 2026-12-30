package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.FoldLine
import io.github.zaryob.fumiha.core.ui.FoldOrientation
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.WindowLayout
import io.github.zaryob.fumiha.core.ui.WindowPosture
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SplitPanesComposeTest {
    @Test
    fun aHalfOpenedBookIsFiftyFiftyOnItsFold() = runComposeUiTest {
        setContent {
            CompositionLocalProvider(
                LocalWindowLayout provides WindowLayout(
                    widthDp = 800,
                    heightDp = 600,
                    fold = FoldLine(400.dp, FoldOrientation.Vertical, separatesWindow = true),
                    posture = WindowPosture.Book,
                ),
            ) {
                Box(Modifier.size(800.dp, 600.dp)) {
                    SplitPanes(
                        bookFirst = true,
                        bookShare = SplitStop.Even.bookShare,
                        draggedShare = null,
                        onDragShare = {},
                        onStop = {},
                    ) { _, book, notebook ->
                        Box(book.testTag("split-book"))
                        Box(notebook.testTag("split-notebook"))
                    }
                }
            }
        }

        assertEquals(400f, onNodeWithTag("split-book").widthDp(), 0.5f)
        // The cloth band the two are bound in lies along the fold and takes its width from the second page.
        assertEquals(400f - PhoneBindingUpright.value, onNodeWithTag("split-notebook").widthDp(), 0.5f)
        // A fold that pins the divider leaves no draggable handle on the hinge.
        onNodeWithTag("split-divider").assertDoesNotExist()
    }

    @Test
    fun anOffCentreFoldPinsTheDividerToItsLine() = runComposeUiTest {
        setContent {
            CompositionLocalProvider(
                LocalWindowLayout provides WindowLayout(
                    widthDp = 800,
                    heightDp = 600,
                    fold = FoldLine(500.dp, FoldOrientation.Vertical, separatesWindow = true),
                ),
            ) {
                Box(Modifier.size(800.dp, 600.dp)) {
                    SplitPanes(
                        bookFirst = true,
                        bookShare = SplitStop.Even.bookShare,
                        draggedShare = null,
                        onDragShare = {},
                        onStop = {},
                    ) { _, book, notebook ->
                        Box(book.testTag("split-book"))
                        Box(notebook.testTag("split-notebook"))
                    }
                }
            }
        }

        assertEquals(500f, onNodeWithTag("split-book").widthDp(), 0.5f)
        assertEquals(300f - PhoneBindingUpright.value, onNodeWithTag("split-notebook").widthDp(), 0.5f)
        onNodeWithTag("split-divider").assertDoesNotExist()
    }

    @Test
    fun draggingTheDividerSnapsToSixtyForty() = runComposeUiTest {
        var dragged by mutableStateOf<Float?>(null)
        var committed by mutableStateOf<SplitStop?>(null)
        setContent {
            CompositionLocalProvider(LocalWindowLayout provides WindowLayout(widthDp = 800, heightDp = 600)) {
                Box(Modifier.size(800.dp, 600.dp)) {
                    SplitPanes(
                        bookFirst = true,
                        bookShare = committed?.bookShare ?: SplitStop.Even.bookShare,
                        draggedShare = dragged,
                        onDragShare = { dragged = it },
                        onStop = { stop -> dragged = null; committed = stop },
                    ) { _, book, notebook ->
                        Box(book.testTag("split-book"))
                        Box(notebook.testTag("split-notebook"))
                    }
                }
            }
        }

        assertEquals(400f, onNodeWithTag("split-book").widthDp(), 0.5f)

        onNodeWithTag("split-divider").performTouchInput {
            swipe(start = center, end = center + Offset(80.dp.toPx(), 0f), durationMillis = 300)
        }
        waitForIdle()

        assertEquals(SplitStop.BookSixty, committed)
        assertEquals(480f, onNodeWithTag("split-book").widthDp(), 1f)
        assertEquals(320f, onNodeWithTag("split-notebook").widthDp(), 1f)
    }

    @Test
    fun theDividerClosesAsTheScreenStandsWhenItIsLetGo() = runComposeUiTest {
        var dragged by mutableStateOf<Float?>(null)
        var touchedLast by mutableStateOf("first")
        val asked = mutableListOf<String>()
        setContent {
            CompositionLocalProvider(LocalWindowLayout provides WindowLayout(widthDp = 800, heightDp = 600)) {
                Box(Modifier.size(800.dp, 600.dp)) {
                    val touched = touchedLast
                    SplitPanes(
                        bookFirst = true,
                        bookShare = SplitStop.Even.bookShare,
                        draggedShare = dragged,
                        onDragShare = { dragged = it },
                        onStop = { asked += "stop" },
                        onClose = { asked += "$it after $touched" },
                    ) { _, book, notebook ->
                        Box(book.testTag("split-book"))
                        Box(notebook.testTag("split-notebook"))
                    }
                }
            }
        }
        // The other book is touched after the divider was drawn, and the divider dragged only then.
        touchedLast = "second"
        waitForIdle()

        onNodeWithTag("split-divider").performTouchInput {
            down(center)
            moveBy(Offset(150.dp.toPx(), 0f))
            moveBy(Offset(190.dp.toPx(), 0f))
        }
        waitForIdle()
        // The pages keep their size under the finger, and the one about to close says so.
        assertEquals(400f, onNodeWithTag("split-book").widthDp(), 0.5f)
        assertEquals(400f, onNodeWithTag("split-closes").widthDp(), 0.5f)

        onNodeWithTag("split-divider").performTouchInput { up() }
        waitForIdle()
        assertEquals(listOf("Side after second"), asked)
        onNodeWithTag("split-closes").assertDoesNotExist()
    }

    private fun SemanticsNodeInteraction.widthDp(): Float =
        getBoundsInRoot().let { (it.right - it.left).value }
}
