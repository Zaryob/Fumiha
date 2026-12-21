package io.github.zaryob.fumiha.notebook

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import io.github.zaryob.fumiha.core.ui.PaperTemplateSurface
import io.github.zaryob.fumiha.core.ui.parsePaperInkColor
import io.github.zaryob.fumiha.ink.StrokeData
import io.github.zaryob.fumiha.ink.drawVectorStrokeEntry

/** The state of one notebook page being written on, with the page model from this module. */
@Stable
class NotebookEditorState(initial: ScrapPage = ScrapPage(template = "dot")) {
    var page by mutableStateOf(initial)
        private set

    internal var live by mutableStateOf<List<Pair<Float, Float>>>(emptyList())
        private set

    val strokeCount: Int get() = page.strokes.size

    internal fun start(x: Float, y: Float) {
        live = listOf(x to y)
    }

    internal fun move(x: Float, y: Float) {
        live = live + (x to y)
    }

    internal fun end() {
        if (live.isNotEmpty()) {
            page = page.copy(
                strokes = page.strokes + ScrapStroke(
                    id = "sample-stroke-${page.strokes.size + 1}",
                    width = STROKE_WIDTH,
                    color = STROKE_COLOR,
                    points = live,
                    kind = "pen",
                ),
            )
        }
        live = emptyList()
    }

    internal fun cancel() {
        live = emptyList()
    }

    private companion object {
        const val STROKE_WIDTH = 4f
        const val STROKE_COLOR = "#1E1D1B"
    }
}

/**
 * One notebook page: its paper template with the ink drawn over it. A finger or a stylus writes
 * on it; every finished stroke is added to [state]'s [ScrapPage].
 */
@Composable
fun NotebookPage(
    state: NotebookEditorState,
    modifier: Modifier = Modifier,
    template: String? = null,
) {
    val page = state.page
    val paper = template ?: page.template ?: "dot"
    Box(modifier.aspectRatio(page.width / page.height)) {
        PaperTemplateSurface(paper, Modifier.fillMaxSize()) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .testTag("notebook-page")
                    .pointerInput(state) {
                        val width = page.width
                        val height = page.height
                        fun x(px: Float) = px / size.width.toFloat() * width
                        fun y(px: Float) = px / size.height.toFloat() * height
                        detectDragGestures(
                            onDragStart = { at -> state.start(x(at.x), y(at.y)) },
                            onDrag = { change, _ ->
                                change.consume()
                                state.move(x(change.position.x), y(change.position.y))
                            },
                            onDragEnd = { state.end() },
                            onDragCancel = { state.cancel() },
                        )
                    },
            ) {
                page.strokes.forEach { stroke ->
                    val displayed = stroke.points.map { (px, py) ->
                        Offset(px / page.width * size.width, py / page.height * size.height) to null
                    }
                    val displayWidth = stroke.width / page.width * size.width
                    drawVectorStrokeEntry(
                        entry = StrokeData(stroke.width, stroke.color, emptyList(), stroke.kind),
                        displayed = displayed,
                        displayWidth = displayWidth,
                        color = parsePaperInkColor(stroke.color),
                        multiplyStroke = false,
                        effect = null,
                        shapeDash = null,
                        isLassoPreview = false,
                    )
                }
                if (state.live.isNotEmpty()) {
                    val displayed = state.live.map { (px, py) ->
                        Offset(px / page.width * size.width, py / page.height * size.height) to null
                    }
                    drawVectorStrokeEntry(
                        entry = StrokeData(4f, "#1E1D1B", emptyList(), "pen"),
                        displayed = displayed,
                        displayWidth = 4f / page.width * size.width,
                        color = Color(0xFF1E1D1B),
                        multiplyStroke = false,
                        effect = null,
                        shapeDash = null,
                        isLassoPreview = false,
                    )
                }
            }
        }
        Text(
            text = "Strokes: ${state.strokeCount}",
            modifier = Modifier.testTag("stroke-count"),
            color = Color.Transparent,
        )
    }
}
