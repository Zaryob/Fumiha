package io.github.zaryob.fumiha

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.zaryob.fumiha.core.ui.FoldLine
import io.github.zaryob.fumiha.core.ui.FoldOrientation
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.LocalNotebookPane
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.WindowLayout
import io.github.zaryob.fumiha.engine.DocumentChapter
import io.github.zaryob.fumiha.engine.DocumentTimeline
import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.engine.encodeInkSamples
import io.github.zaryob.fumiha.engine.parseInkSamples
import io.github.zaryob.fumiha.ink.AndroidInkSurface
import io.github.zaryob.fumiha.reader.LocalNotebookPen
import io.github.zaryob.fumiha.reader.NotebookPenLink
import io.github.zaryob.fumiha.reader.PrototypeReader
import io.github.zaryob.fumiha.state.CatalogView
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.initialCatalogState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The same pen leaves the same line wherever it writes: on the book alone, on the book beside a
 * notebook, and in the notebook. The ink view keeps the stylus's pressure, tilt and past points;
 * a finger and the eraser carry neither.
 */
@RunWith(AndroidJUnit4::class)
class SharedPenStylusTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val book = DemoBook(
        id = 1, t = "Kış Bahçesi", a = "Suleyman", f = "EPUB", p = 42, series = "", sn = 0,
        tags = emptyList(), mb = 1.0, dir = "", last = 1, added = 1, pages = 300, fixed = false,
    )

    private val folds = listOf(
        FoldLine(330.dp, FoldOrientation.Vertical, separatesWindow = false),
        FoldLine(670.dp, FoldOrientation.Vertical, separatesWindow = false),
    )
    private val window = WindowLayout(widthDp = 1000, heightDp = 700, fold = folds.first(), folds = folds)

    private fun state(split: String, penOn: Boolean): UiState = initialCatalogState()
        .withCatalog(listOf(book), CatalogView())
        .update(
            "screen" to "reader",
            "r.book" to book.id,
            "r.page" to 30,
            "r.split" to split,
            "r.splitStyle" to "h",
            "r.pen.on" to penOn,
            "r.pen.tool" to "pencil",
            "r.pen.color" to "#1E1D1B",
        )
        .withDocument(
            DocumentTimeline(
                pages = 300,
                chapters = listOf(DocumentChapter("Bahar", 1)),
                passages = emptyList(),
            ),
        )

    @Test fun theSamePenLeavesTheSameSamplesOnTheBookAloneBesideANotebookAndInTheNotebook() {
        var ui by mutableStateOf(state("", penOn = true))
        val penLink = NotebookPenLink().apply { penPicked = true }
        val commands = mutableListOf<String>()
        var notebookStroke: List<InkSample>? = null
        var notebookBounds = Rect.Zero
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(1f),
                LocalWindowLayout provides window,
                LocalDispatch provides { commands.add(it) },
                LocalNotebookPen provides penLink,
                LocalNotebookPane provides { modifier, _ -> Box(modifier.background(Color(0xFFECE7DC))) },
            ) {
                Box(Modifier.size(1000.dp, 700.dp)) {
                    PrototypeReader(
                        ui,
                        pageContent = { modifier -> Box(modifier.background(Color(0xFFFFFDF8))) },
                    )
                    Box(
                        Modifier.align(Alignment.BottomEnd).size(120.dp).background(Color.White)
                            .testTag("notebook-surface")
                            .onGloballyPositioned { notebookBounds = it.boundsInWindow() },
                    ) {
                        AndroidInkSurface("pencil", Color.Black, 4f) { points, _ -> notebookStroke = points }
                    }
                }
            }
        }

        fun write(bounds: Rect) = stylusStroke(bounds.left, bounds.top, bounds.width, bounds.height)

        fun bookStroke(): List<InkSample> {
            commands.clear()
            write(windowBoundsOf("reader-ink"))
            compose.waitForIdle()
            val ink = commands.lastOrNull { it.startsWith("ink:") } ?: error("the pen left no stroke: $commands")
            return parseInkSamples(ink.split(":")[3])
        }

        val alone = bookStroke()
        compose.runOnIdle { ui = state("text", penOn = false) }
        compose.waitForIdle()
        val beside = bookStroke()
        write(notebookBounds)
        compose.waitForIdle()

        assertEquals(alone, beside)
        assertEquals(alone, parseInkSamples(encodeInkSamples(notebookStroke ?: emptyList())))
        assertTrue("the stroke was not drawn", alone.size >= 3)
        assertTrue("pressure was lost: $alone", alone.all { it.pressure != null })
        assertTrue("tilt was lost: $alone", alone.all { it.tiltX != null && it.tiltY != null })
    }

    @Test fun aFingerAndTheEraserCarryNoPressureOrTilt() {
        var saved: Pair<List<InkSample>, Boolean>? = null
        var bounds = Rect.Zero
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Box(
                    Modifier.size(300.dp).testTag("pad").background(Color.White)
                        .onGloballyPositioned { bounds = it.boundsInWindow() },
                ) {
                    AndroidInkSurface("pencil", Color.Black, 4f) { points, erasing -> saved = points to erasing }
                }
            }
        }

        stylusStroke(bounds.left, bounds.top, bounds.width, bounds.height, tool = MotionEvent.TOOL_TYPE_FINGER)
        compose.waitForIdle()
        var (points, erasing) = saved ?: error("the finger left no stroke")
        assertTrue(!erasing && points.size >= 2)
        assertTrue("a finger kept pressure or tilt: $points", points.all { it.pressure == null && it.tiltX == null && it.tiltY == null })

        stylusStroke(bounds.left, bounds.top, bounds.width, bounds.height, tool = MotionEvent.TOOL_TYPE_ERASER)
        compose.waitForIdle()
        val erased = saved?.first ?: error("the eraser left no stroke")
        assertTrue(saved!!.second)
        assertTrue("the eraser kept pressure or tilt: $erased", erased.all { it.pressure == null && it.tiltX == null && it.tiltY == null })
    }

    /** Where a tagged surface stands in the window, so a raw event can be aimed at it. */
    private fun windowBoundsOf(tag: String): Rect {
        val root = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        val at = IntArray(2)
        composeRoot().getLocationInWindow(at)
        return Rect(root.left + at[0], root.top + at[1], root.right + at[0], root.bottom + at[1])
    }

    private fun composeRoot(): View {
        fun find(view: View): View? {
            if (view.javaClass.simpleName.contains("AndroidComposeView")) return view
            if (view is ViewGroup) for (i in 0 until view.childCount) find(view.getChildAt(i))?.let { return it }
            return null
        }
        return find(compose.activity.window.decorView) ?: error("no compose view")
    }

    /**
     * A stroke of the given tool with changing pressure and tilt, aimed at the middle row of
     * [width] by [height] at [left], [top]. A finger or eraser still carries a force and a lean,
     * so a surface that keeps them for a pen they do not belong to shows it.
     */
    private fun stylusStroke(
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        tool: Int = MotionEvent.TOOL_TYPE_STYLUS,
    ) {
        val start = SystemClock.uptimeMillis()
        val pointer = MotionEvent.PointerProperties().apply { id = 0; toolType = tool }
        fun at(fraction: Float, force: Float) = MotionEvent.PointerCoords().apply {
            x = left + width * fraction
            y = top + height * .5f
            pressure = force
            size = 1f
            setAxisValue(MotionEvent.AXIS_TILT, .45f)
            setAxisValue(MotionEvent.AXIS_ORIENTATION, 1.1f)
        }
        val frames = listOf(
            Triple(MotionEvent.ACTION_DOWN, .25f, .2f),
            Triple(MotionEvent.ACTION_MOVE, .45f, .55f),
            Triple(MotionEvent.ACTION_MOVE, .65f, .9f),
            Triple(MotionEvent.ACTION_UP, .7f, .6f),
        )
        frames.forEachIndexed { index, (action, fraction, force) ->
            val event = MotionEvent.obtain(
                start, start + index * 10, action, 1, arrayOf(pointer), arrayOf(at(fraction, force)),
                0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_STYLUS, 0,
            )
            try {
                // A past point with its own force, as a stylus reports between frames.
                if (index == 1) event.addBatch(start + index * 10 + 5, arrayOf(at(fraction + .1f, force * .5f)), 0)
                compose.runOnUiThread { compose.activity.dispatchTouchEvent(event) }
            } finally {
                event.recycle()
            }
        }
    }
}
