package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.notebook.shapeOnSheet
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.READER_INK_HEIGHT
import io.github.zaryob.fumiha.state.READER_INK_WIDTH
import io.github.zaryob.fumiha.state.UiState
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/**
 * Takes the shapes panel's tools on a notebook's page: a drag draws the picked shape between its two
 * ends, and with the fill in hand a touch fills the closed line round it. The app follows the drag
 * itself on every device, as on a book's page. [width] is in the sheet's units.
 */
@Composable
internal fun NotebookShapeSurface(
    state: UiState,
    book: ScrapbookController,
    scale: Float,
    width: Float,
    color: String,
    fingerWrites: Boolean,
    drawStroke: DrawScope.(String, String, Float, List<InkSample>, Boolean, Float, Float, String) -> Unit,
    onStart: () -> Unit,
) {
    var drag by remember { mutableStateOf<Pair<Offset, Offset>?>(null) }
    var missed by remember { mutableIntStateOf(0) }
    var missShown by remember { mutableStateOf(false) }
    val filling by rememberUpdatedState(state.notebookTool() == "fill")
    val shape by rememberUpdatedState(state.penShape())
    val dash by rememberUpdatedState(state.penDash())
    val inkWidth by rememberUpdatedState(width)
    val inkColor by rememberUpdatedState(color)
    val eraseMode by rememberUpdatedState(state.eraseModeFor("eraser"))
    val takesFinger by rememberUpdatedState(fingerWrites)
    val start by rememberUpdatedState(onStart)
    LaunchedEffect(missed) {
        if (missed == 0) return@LaunchedEffect
        missShown = true
        delay(MISS_SHOWN_MS)
        missShown = false
    }
    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier.fillMaxSize().testTag("notebook-shapes").pointerInput(book, scale) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val stylus = down.type == PointerType.Stylus || down.type == PointerType.Eraser
                    if (!stylus && !takesFinger) return@awaitEachGesture
                    down.consume()
                    start()
                    val erasing = down.type == PointerType.Eraser
                    val swept = mutableListOf(down.position)
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                            if (!change.pressed && change.isConsumed) return@awaitEachGesture
                            change.consume()
                            if (erasing) swept += change.position
                            else if (!filling) drag = down.position to change.position
                            if (!change.pressed) {
                                val from = down.position / scale
                                val to = change.position / scale
                                when {
                                    erasing -> book.commitPenStroke(
                                        swept.map { InkSample(it.x / size.width * READER_INK_WIDTH, it.y / size.height * READER_INK_HEIGHT) },
                                        "eraser", inkWidth, inkColor, eraseMode, scribbleErase = false,
                                    )
                                    filling -> if (!book.fillAt(to.x, to.y, inkColor)) missed++
                                    else -> book.commitShape(shape, dash, from.x to from.y, to.x to to.y, inkWidth, inkColor)
                                }
                                break
                            }
                        }
                    } finally {
                        drag = null
                    }
                }
            },
        ) {
            val (from, to) = drag ?: return@Canvas
            val page = book.page
            val points = shapeOnSheet(page, shape, from.x / scale to from.y / scale, to.x / scale to to.y / scale) ?: return@Canvas
            drawStroke("shapes", inkColor, inkWidth, points.map { (x, y) -> InkSample(x, y) }, state.color, page.width, page.height, dash)
        }
        if (missShown) Text(
            stringResource(Res.string.reader_pen_fill_no_area),
            Modifier.align(Alignment.TopCenter).padding(12.dp).background(Paper).border(1.dp, Ink).padding(horizontal = 12.dp, vertical = 8.dp),
            color = Ink, fontSize = 14.sp,
        )
    }
}

private const val MISS_SHOWN_MS = 2_500L
