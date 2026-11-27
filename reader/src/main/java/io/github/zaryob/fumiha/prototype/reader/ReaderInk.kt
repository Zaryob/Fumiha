package io.github.zaryob.fumiha.prototype.reader

import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.prototype.data.DemoBook
import io.github.zaryob.fumiha.prototype.data.InkProjection
import androidx.compose.ui.graphics.BlendMode
import io.github.zaryob.fumiha.prototype.data.inkMultipliesOntoPage
import io.github.zaryob.fumiha.prototype.data.inkStrokeOpacity
import io.github.zaryob.fumiha.prototype.data.inkPaperExit
import io.github.zaryob.fumiha.prototype.data.isOnInkPaper
import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.engine.encodeInkSamples
import io.github.zaryob.fumiha.engine.normalizeInkPressure
import io.github.zaryob.fumiha.engine.parseInkSamples
import io.github.zaryob.fumiha.engine.usesPressureWidth
import io.github.zaryob.fumiha.prototype.data.DemoStroke
import io.github.zaryob.fumiha.prototype.data.READER_INK_HEIGHT
import io.github.zaryob.fumiha.prototype.data.READER_INK_WIDTH
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.data.boundingBoxOfPoints
import io.github.zaryob.fumiha.prototype.data.buildShapeStrokePoints
import io.github.zaryob.fumiha.prototype.data.findErasedStrokeIndices
import io.github.zaryob.fumiha.prototype.data.penEraserRadius
import io.github.zaryob.fumiha.prototype.data.penMarkTools
import io.github.zaryob.fumiha.prototype.data.penToolWidth
import io.github.zaryob.fumiha.prototype.data.snapLinearMarkPoints
import io.github.zaryob.fumiha.prototype.data.touchZoneIndex
import io.github.zaryob.fumiha.prototype.ui.B
import io.github.zaryob.fumiha.prototype.ui.CardShape
import io.github.zaryob.fumiha.prototype.ui.CitationPill
import io.github.zaryob.fumiha.prototype.ui.DisabledInk
import io.github.zaryob.fumiha.prototype.ui.HairlineStrong
import io.github.zaryob.fumiha.prototype.ui.HighlightAmber
import io.github.zaryob.fumiha.prototype.ui.Icon
import io.github.zaryob.fumiha.prototype.ui.Ink
import io.github.zaryob.fumiha.prototype.ui.InkSecondary
import io.github.zaryob.fumiha.prototype.ui.InkTertiary
import io.github.zaryob.fumiha.prototype.ui.LocalDispatch
import io.github.zaryob.fumiha.prototype.ui.MirroredRow
import io.github.zaryob.fumiha.prototype.ui.NoteTemplateChoices
import io.github.zaryob.fumiha.prototype.ui.Paper
import io.github.zaryob.fumiha.prototype.ui.PaperInkPreview
import io.github.zaryob.fumiha.prototype.ui.PaperInkStroke
import io.github.zaryob.fumiha.prototype.ui.pressureOutline
import io.github.zaryob.fumiha.prototype.ui.PaperLift
import io.github.zaryob.fumiha.prototype.ui.PaperTemplateSurface
import io.github.zaryob.fumiha.prototype.ui.PaperTint
import io.github.zaryob.fumiha.prototype.ui.PillShape
import io.github.zaryob.fumiha.prototype.ui.T
import io.github.zaryob.fumiha.prototype.ui.action
import io.github.zaryob.fumiha.prototype.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.prototype.ui.registerOverlayBounds
import io.github.zaryob.fumiha.prototype.ui.tr
import kotlin.math.roundToInt

private data class StrokeData(
    val width: Float,
    val color: String,
    val points: List<InkSample>,
    val kind: String,
    val pageWidth: Float = 0f,
)

val LocalNativeStylusInput = staticCompositionLocalOf { false }

/**
 * Redraws a saved stroke with the device's own pen engine so it keeps the look of the hardware
 * preview. [samples] packs x, y and normalised pressure (-1 when absent) per point, in pixels.
 * Returning false falls back to the built-in renderer.
 */
fun interface NativeStrokeRenderer {
    fun draw(canvas: android.graphics.Canvas, kind: String, samples: FloatArray, widthPx: Float, argb: Int): Boolean
}

val LocalNativeStrokeRenderer = staticCompositionLocalOf<NativeStrokeRenderer?> { null }

/** Live hardware-stylus stroke preview rendered in Compose when native EPD overlay preview is disabled. */
data class NativeInkPreview(
    val tool: String,
    val shape: String,
    val width: Float,
    val color: String,
    val points: List<InkSample>,
)

val LocalNativeLiveInkPreview = staticCompositionLocalOf<State<NativeInkPreview?>?> { null }
val LocalMarkSnapper = staticCompositionLocalOf<((List<InkSample>, String) -> List<List<InkSample>>)? > { null }

private class PenGesture {
    var pointer = -1
    var fingerStart = Offset.Zero
    var fingerMoved = false
    var fingerDrawPending = false
    var pointerStartPoint = Offset.Zero
    var lastPaperPoint: Offset? = null
    var leftPaper = false
    var erasing = false
    var eraseArea = false
    var lasso = false
    var shapeMode: String? = null
    var shapeStart = Offset.Zero
    var capturePressure = false
    var penTool = false
    var activeColor = "#1E1D1B"
    var activeWidth = 3f
    val points = mutableStateListOf<InkSample>()
    val erased = mutableStateListOf<Int>()
}

@Composable
fun ReaderSpreadInk(state: UiState, page: Int, projection: InkProjection, modifier: Modifier = Modifier) {
    val drawing = remember(state, page, projection) {
        state.update("r.page" to page, "r.inkProjection" to projection, "r.pen.on" to false)
    }
    if (drawing.ink().isNotEmpty()) InkLayer(drawing, modifier)
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun InkLayer(
    state: UiState,
    modifier: Modifier,
    split: Boolean = false,
    onFingerTap: ((Offset, Int) -> Unit)? = null,
) {
    val dispatch = LocalDispatch.current
    val book = state.i("r.book")
    val page = state.i("r.page")
    val tool = state.s("r.pen.tool")
    val enabled = state.b("r.pen.on") || (split && state.s("r.split") == "ink")
    val touch = state.b("r.touch") && !state.penPalmLock()
    val projection = if (split || state.catalog == null) null else state.value("r.inkProjection") as? InkProjection
    val nativeStylus = !split && LocalNativeStylusInput.current
    val nativeRenderer = LocalNativeStrokeRenderer.current
    val nativePreview = if (!split) LocalNativeLiveInkPreview.current else null
    val markSnapper = if (!split) LocalMarkSnapper.current else null
    val saved = state.ink(split)
    val strokes = remember(saved) {
        saved.map { stroke -> StrokeData(stroke.w, stroke.c, parseInkSamples(stroke.pts), stroke.kind, stroke.pageWidth) }
    }
    val density = LocalDensity.current
    val gesture = remember(book, if (split) 0 else page, enabled, tool, state.penShape(), projection) { PenGesture() }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val pointerInput = if (enabled) Modifier.pointerInteropFilter { event ->
        val size = canvasSize
        fun paperPoint(x: Float, y: Float): Offset {
            val inkW = READER_INK_WIDTH.toFloat()
            val inkH = READER_INK_HEIGHT.toFloat()
            val point = Offset(
                (x - (projection?.left ?: 0f)) / (projection?.width ?: size.width.coerceAtLeast(1).toFloat()) * inkW,
                (y - (projection?.top ?: 0f)) / (projection?.height ?: size.height.coerceAtLeast(1).toFloat()) * inkH,
            )
            return if (projection == null) Offset(point.x.coerceIn(0f, inkW), point.y.coerceIn(0f, inkH)) else point
        }
        fun visit(raw: Offset, rawPressure: Float = 0f) {
            val shape = gesture.shapeMode
            val point = when {
                projection == null -> raw
                gesture.leftPaper -> return
                isOnInkPaper(raw.x, raw.y) -> raw
                shape != null -> Offset(
                    raw.x.coerceIn(0f, READER_INK_WIDTH.toFloat()), raw.y.coerceIn(0f, READER_INK_HEIGHT.toFloat()),
                )
                gesture.erasing -> return
                else -> {
                    gesture.leftPaper = true
                    val previous = gesture.lastPaperPoint ?: return
                    val (x, y) = inkPaperExit(previous.x, previous.y, raw.x, raw.y)
                    Offset(x, y)
                }
            }
            val prevPaper = gesture.lastPaperPoint ?: point
            gesture.lastPaperPoint = point
            if (shape != null) {
                val shapePts = buildShapeStrokePoints(
                    shape,
                    gesture.shapeStart.x to gesture.shapeStart.y,
                    point.x to point.y,
                )
                gesture.points.clear()
                shapePts.forEach { (sx, sy) -> gesture.points.add(InkSample(sx, sy)) }
            } else if (tool == "underline" || tool == "strike") {
                val snapped = snapLinearMarkPoints(
                    listOf(gesture.shapeStart.x to gesture.shapeStart.y, point.x to point.y),
                    tool,
                )
                gesture.points.clear()
                snapped.forEach { (sx, sy) -> gesture.points.add(InkSample(sx, sy)) }
            } else if (gesture.erasing) {
                if (gesture.points.lastOrNull()?.let { (Offset(it.x, it.y) - point).getDistance() < 4f } != true) {
                    gesture.points.add(InkSample(point.x, point.y))
                }
                if (!gesture.eraseArea) {
                    val radius = penEraserRadius("stroke")
                    strokes.forEachIndexed { index, stroke ->
                        if (index !in gesture.erased && onStrokeSegment(stroke, prevPaper, point, radius)) {
                            gesture.erased.add(index)
                        }
                    }
                }
            } else if (gesture.points.lastOrNull()?.let { (Offset(it.x, it.y) - point).getDistance() < 2f } != true) {
                val pressure = if (gesture.capturePressure) {
                    normalizeInkPressure(rawPressure, 1f) ?: gesture.points.lastOrNull()?.pressure
                } else null
                gesture.points.add(InkSample(point.x, point.y, pressure))
            }
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                gesture.pointer = event.getPointerId(0)
                gesture.fingerStart = Offset(event.x, event.y)
                gesture.fingerMoved = false
                gesture.points.clear()
                gesture.erased.clear()
                val type = event.getToolType(0)
                val stylusOrEraser = type == MotionEvent.TOOL_TYPE_STYLUS || type == MotionEvent.TOOL_TYPE_ERASER
                if ((stylusOrEraser && nativeStylus) || (!stylusOrEraser && state.penPalmLock())) {
                    gesture.pointer = -1
                    gesture.penTool = false
                    gesture.fingerDrawPending = false
                    return@pointerInteropFilter false
                }
                gesture.erasing = tool == "eraser" || type == MotionEvent.TOOL_TYPE_ERASER
                gesture.lasso = tool == "lasso" && !gesture.erasing
                gesture.capturePressure = type == MotionEvent.TOOL_TYPE_STYLUS && !gesture.erasing && usesPressureWidth(tool)
                gesture.shapeMode = if (tool == "shapes" && !gesture.erasing) state.penShape() else null
                gesture.eraseArea = state.s("r.pen.erase") == "area"
                gesture.activeColor = state.s("r.pen.color", "#1E1D1B")
                gesture.activeWidth = penToolWidth(tool, state.i("r.pen.w", 3).toFloat())
                val startPt = paperPoint(event.x, event.y)
                gesture.pointerStartPoint = startPt
                gesture.lastPaperPoint = null
                gesture.leftPaper = projection != null && !isOnInkPaper(startPt.x, startPt.y)
                val deferToTapCheck = !stylusOrEraser && onFingerTap != null && touch
                gesture.penTool = !deferToTapCheck
                gesture.fingerDrawPending = deferToTapCheck
                if (gesture.penTool) {
                    gesture.shapeStart = startPt
                    visit(startPt, event.pressure)
                }
                true
            }
            MotionEvent.ACTION_MOVE -> {
                val idx = event.findPointerIndex(gesture.pointer)
                if (idx >= 0) {
                    val x = event.getX(idx)
                    val y = event.getY(idx)
                    if (!gesture.penTool && gesture.fingerDrawPending && (Offset(x, y) - gesture.fingerStart).getDistance() > 12f) {
                        gesture.penTool = true
                        gesture.fingerDrawPending = false
                        gesture.fingerMoved = true
                        gesture.shapeStart = gesture.pointerStartPoint
                        visit(gesture.pointerStartPoint)
                    }
                    if (gesture.penTool) {
                        if (gesture.shapeMode == null) {
                            repeat(event.historySize) { h ->
                                visit(paperPoint(event.getHistoricalX(idx, h), event.getHistoricalY(idx, h)),
                                    event.getHistoricalPressure(idx, h))
                            }
                        }
                        visit(paperPoint(x, y), event.getPressure(idx))
                    } else if ((Offset(x, y) - gesture.fingerStart).getDistance() > 12f) {
                        gesture.fingerMoved = true
                    }
                }
                true
            }
            MotionEvent.ACTION_UP -> {
                if (gesture.penTool) {
                    visit(paperPoint(event.x, event.y))
                    if (gesture.erasing) {
                        val surface = if (split) "split" else "page"
                        if (gesture.eraseArea && state.catalog != null && gesture.points.isNotEmpty()) {
                            val r = penEraserRadius("area").roundToInt()
                            dispatch("eraseInkAt:$surface:area:$r:${encodeInkSamples(gesture.points)}")
                        } else if (state.catalog != null) {
                            dispatch("eraseInkBatch:$surface:${gesture.erased.joinToString(",")}")
                        } else {
                            val key = if (split) "erasesplit" else "eraseink"
                            gesture.erased.sortedDescending().forEach { dispatch("$key:$it") }
                        }
                    } else if (gesture.lasso && gesture.points.distinct().size > 3) {
                        val box = boundingBoxOfPoints(gesture.points.map { it.x to it.y })
                        if (box != null) {
                            dispatch("lassoRect:${box[0].roundToInt()}:${box[1].roundToInt()}:${box[2].roundToInt()}:${box[3].roundToInt()}")
                        } else {
                            dispatch("lassoNote")
                        }
                    } else if (gesture.points.distinct().size > 1) {
                        val key = if (split) "inksplit" else "ink"
                        val markWidth = if (!split && tool in penMarkTools && projection != null) {
                            with(density) { gesture.activeWidth.dp.toPx() } / projection.width * READER_INK_WIDTH
                        } else 0f
                        val segments = if (!split && (tool == "underline" || tool == "strike") && markSnapper != null) {
                            markSnapper(gesture.points.toList(), tool).ifEmpty { listOf(gesture.points.toList()) }
                        } else {
                            listOf(gesture.points.toList())
                        }
                        for (segment in segments) {
                            if (segment.distinct().size > 1) {
                                dispatch("$key:${gesture.activeWidth}:${gesture.activeColor}:${encodeInkSamples(segment)}:$tool:$markWidth")
                            }
                        }
                    }
                } else if (touch && !gesture.fingerMoved && onFingerTap != null) {
                    val zone = touchZoneIndex(event.x / canvasSize.width.coerceAtLeast(1), event.y / canvasSize.height.coerceAtLeast(1))
                    onFingerTap(Offset(event.x, event.y), zone)
                }
                gesture.points.clear()
                gesture.erased.clear()
                gesture.lasso = false
                gesture.fingerDrawPending = false
                gesture.shapeMode = null
                gesture.pointer = -1
                true
            }
            MotionEvent.ACTION_CANCEL -> {
                gesture.points.clear()
                gesture.erased.clear()
                gesture.lasso = false
                gesture.fingerDrawPending = false
                gesture.shapeMode = null
                gesture.pointer = -1
                true
            }
            else -> true
        }
    } else Modifier

    Canvas(modifier.onSizeChanged { canvasSize = it }.then(pointerInput).testTag(if (split) "reader-split-ink" else "reader-ink")) {
        fun displayPoint(paper: InkSample) = Offset(
            (projection?.left ?: 0f) + paper.x / READER_INK_WIDTH * (projection?.width ?: size.width),
            (projection?.top ?: 0f) + paper.y / READER_INK_HEIGHT * (projection?.height ?: size.height),
        )
        val hwPreview = nativePreview?.value?.takeIf { it.points.isNotEmpty() && gesture.points.isEmpty() }
        val previewStroke = when {
            gesture.points.isNotEmpty() && !gesture.erasing ->
                listOf(StrokeData(gesture.activeWidth, gesture.activeColor, gesture.points, tool))
            hwPreview != null -> {
                val previewPoints = when (hwPreview.tool) {
                    "shapes" -> if (hwPreview.points.size >= 2) {
                        buildShapeStrokePoints(
                            hwPreview.shape,
                            hwPreview.points.first().x to hwPreview.points.first().y,
                            hwPreview.points.last().x to hwPreview.points.last().y,
                        ).map { (sx, sy) -> InkSample(sx, sy) }
                    } else hwPreview.points
                    "underline", "strike" -> if (hwPreview.points.size >= 2) {
                        snapLinearMarkPoints(hwPreview.points.map { it.x to it.y }, hwPreview.tool)
                            .map { (sx, sy) -> InkSample(sx, sy) }
                    } else hwPreview.points
                    else -> hwPreview.points
                }
                listOf(StrokeData(hwPreview.width, hwPreview.color, previewPoints, hwPreview.tool))
            }
            else -> emptyList()
        }
        val entries = strokes.filterIndexed { index, _ -> index !in gesture.erased } + previewStroke
        val left = projection?.left ?: 0f
        val top = projection?.top ?: 0f
        clipRect(left, top, left + (projection?.width ?: size.width), top + (projection?.height ?: size.height)) {
            entries.forEachIndexed { idxInList, entry ->
                if (entry.points.isEmpty()) return@forEachIndexed
                val isPreview = previewStroke.isNotEmpty() && idxInList == entries.lastIndex
                val isLassoPreview = isPreview && (gesture.lasso || hwPreview?.tool == "lasso")
                val rawColor = if (state.color || entry.color in listOf("#000", "#1E1D1B", "#777", "#8C867C")) swatch(entry.color) else Ink
                val color = if (isLassoPreview) InkSecondary else rawColor.copy(alpha = inkStrokeOpacity(entry.kind, entry.width))
                val effect = if (isLassoPreview) PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())) else null
                val displayWidth = if (entry.pageWidth > 0f && projection != null) {
                    entry.pageWidth / READER_INK_WIDTH * projection.width
                } else entry.width.dp.toPx()
                val displayed = entry.points.map { sample -> displayPoint(sample) to sample.pressure }
                // In-progress marker paths change every frame and would fill the native bitmap cache.
                if (nativeRenderer != null && !isLassoPreview && !(isPreview && entry.kind == "marker") && displayed.size > 1) {
                    val packed = FloatArray(displayed.size * 3)
                    displayed.forEachIndexed { index, (point, pressure) ->
                        packed[index * 3] = point.x
                        packed[index * 3 + 1] = point.y
                        packed[index * 3 + 2] = pressure ?: -1f
                    }
                    var drawn = false
                    drawIntoCanvas { drawn = nativeRenderer.draw(it.nativeCanvas, entry.kind, packed, displayWidth, color.toArgb()) }
                    if (drawn) return@forEachIndexed
                }
                if (usesPressureWidth(entry.kind) && displayed.any { it.second != null }) {
                    drawPath(pressureOutline(displayed, displayWidth), color)
                } else if (displayed.size == 1) {
                    drawCircle(color, displayWidth / 2f, displayed.first().first)
                } else {
                    val line = Path().apply {
                        displayed.forEachIndexed { index, (point, _) ->
                            if (index == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
                        }
                    }
                    drawPath(
                        line,
                        color,
                        style = Stroke(width = displayWidth, cap = StrokeCap.Round,
                            join = StrokeJoin.Round, pathEffect = effect),
                        blendMode = if (!isLassoPreview && inkMultipliesOntoPage(entry.kind)) BlendMode.Multiply else BlendMode.SrcOver,
                    )
                }
            }
        }
    }
}

private fun onStrokeSegment(stroke: StrokeData, aPt: Offset, bPt: Offset, radius: Float): Boolean {
    val demo = DemoStroke(stroke.width, stroke.color, encodeInkSamples(stroke.points), stroke.kind, stroke.pageWidth)
    return findErasedStrokeIndices(listOf(demo), listOf(aPt.x to aPt.y, bPt.x to bPt.y), radius).isNotEmpty()
}

/**
 * Onyx BOOX style floating stylus sphere <-> freely draggable floating Pill capsule (`02-kayan-kalem-cubugu.png`).
 * Uses [Modifier.offset] before [registerOverlayBounds] so dragging updates hardware `TouchHelper`
 * `excludeRectList` bounds in real time.
 */
@Composable
internal fun PenBar(state: UiState, modifier: Modifier) {
    val live = state.catalog != null
    val book = state.i("r.book")
    val isSplit = live && state.s("r.split") == "ink" && state.s("r.pen.surface") != "page"
    val area = if (isSplit) "split" else "page"
    val inkPath = if (isSplit) "r.splitInk.$book" else "r.ink.$book:${state.i("r.page")}"
    val hasInk = state.ink(split = isSplit).isNotEmpty()
    val hasUndo = if (live) state.b("r.inkHistory.$inkPath.undo") else hasInk
    val hasRedo = if (live) state.b("r.inkHistory.$inkPath.redo") else state.redoInk(split = isSplit).isNotEmpty()
    val undoAction = if (live) "undo:$area" else "undo"
    val redoAction = if (live) "redo:$area" else "redo"
    val tool = state.s("r.pen.tool")
    val penOn = state.b("r.pen.on")
    val expanded = penOn && state.penExpanded()
    val dock = state.penDock()
    val sub = state.penSub()
    val strokeWidth = state.i("r.pen.w")
    val verticalDock = dock == "left" || dock == "right"

    var dragOffset by remember(dock, expanded) { mutableStateOf(Offset.Zero) }
    val overlayModifier = modifier
        .offset { IntOffset(dragOffset.x.roundToInt(), dragOffset.y.roundToInt()) }
        .registerOverlayBounds("penBar")
        .testTag(if (tool == "eraser") "reader-eraser" else "reader-pen")

    val dragHandleModifier = Modifier.pointerInput(dock, expanded) {
        detectDragGestures { change, dragAmount ->
            change.consume()
            dragOffset += dragAmount
        }
    }

    if (!expanded) {
        val sphereLabel = stringResource(R.string.reader_pen_sphere)
        Box(
            overlayModifier
                .padding(14.dp)
                .then(dragHandleModifier)
                .shadow(3.dp, CircleShape, clip = false)
                .size(48.dp)
                .clip(CircleShape)
                .background(PaperLift)
                .border(0.75.dp, HairlineStrong, CircleShape)
                .semantics { contentDescription = sphereLabel }
                .action("penSphere"),
            contentAlignment = Alignment.Center,
        ) {
            Icon("pen", Modifier.size(28.dp), Ink)
        }
        return
    }

    val colors = if (state.color) listOf(
        "#1E1D1B" to "Siyah",
        "#2E5E8E" to "Mavi",
        "#B84336" to "Kırmızı",
        "#3D7051" to "Yeşil",
        "#D4A017" to "Sarı",
    ) else listOf(
        "#1E1D1B" to "Siyah",
        "#8C867C" to "Gri",
    )

    val showSub = sub == "style" || sub == "dock" || tool == "eraser" || tool == "lasso" || tool == "shapes"

    if (verticalDock) {
        MirroredRow(
            overlayModifier.padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier
                    .widthIn(min = 48.dp)
                    .shadow(4.dp, PillShape, clip = false)
                    .clip(PillShape)
                    .background(PaperLift)
                    .border(0.75.dp, HairlineStrong, PillShape)
                    .consumeBackgroundTaps()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Box(dragHandleModifier.size(48.dp, 36.dp).clip(CircleShape), contentAlignment = Alignment.Center) {
                    Icon("drag", Modifier.size(16.dp), InkTertiary)
                }
                PenPresetButtons(state)
                PenToolButtons(tool = tool, documentMarks = !isSplit)
                PenCapsuleDivider(vertical = true)
                PenCapsuleIcon("undo", "Geri al", undoAction, disabled = !hasUndo)
                PenCapsuleIcon("redo", stringResource(R.string.reader_pen_redo), redoAction, disabled = !hasRedo)
                PenCapsuleIcon("lock", stringResource(R.string.reader_pen_palm_lock), "penPalm", selected = state.penPalmLock())
                PenCapsuleIcon("pin", stringResource(R.string.reader_pen_dock), "penSub:dock", selected = sub == "dock")
                PenCapsuleIcon("fold", stringResource(R.string.reader_pen_collapse), "penSphere")
                PenCapsuleIcon("close", stringResource(R.string.reader_pen_done), "pendone")
            }
            if (showSub) {
                PenSecondaryCapsule(
                    state = state,
                    tool = tool,
                    sub = sub,
                    strokeWidth = strokeWidth,
                    hasInk = hasInk,
                    colors = colors,
                    vertical = true,
                )
            }
        }
        return
    }

    Column(
        overlayModifier.padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (dock == "bottom" && showSub) {
            PenSecondaryCapsule(
                state = state,
                tool = tool,
                sub = sub,
                strokeWidth = strokeWidth,
                hasInk = hasInk,
                colors = colors,
                vertical = false,
            )
        }
        MirroredRow(
            Modifier
                .heightIn(min = 48.dp)
                .shadow(4.dp, PillShape, clip = false)
                .clip(PillShape)
                .background(PaperLift)
                .border(0.75.dp, HairlineStrong, PillShape)
                .consumeBackgroundTaps()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                dragHandleModifier
                    .size(width = 32.dp, height = 48.dp)
                    .clip(CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon("drag", Modifier.size(16.dp), InkTertiary)
            }
            PenPresetButtons(state)
            PenToolButtons(tool = tool, documentMarks = !isSplit)
            PenCapsuleDivider(vertical = false)
            PenCapsuleIcon("undo", "Geri al", undoAction, disabled = !hasUndo)
            PenCapsuleIcon("redo", stringResource(R.string.reader_pen_redo), redoAction, disabled = !hasRedo)
            PenCapsuleIcon("lock", stringResource(R.string.reader_pen_palm_lock), "penPalm", selected = state.penPalmLock())
            PenCapsuleIcon("pin", stringResource(R.string.reader_pen_dock), "penSub:dock", selected = sub == "dock")
            PenCapsuleIcon("fold", stringResource(R.string.reader_pen_collapse), "penSphere")
            PenCapsuleIcon("close", stringResource(R.string.reader_pen_done), "pendone")
        }
        if (dock != "bottom" && showSub) {
            PenSecondaryCapsule(
                state = state,
                tool = tool,
                sub = sub,
                strokeWidth = strokeWidth,
                hasInk = hasInk,
                colors = colors,
                vertical = false,
            )
        }
    }
}

@Composable
private fun PenCapsuleDivider(vertical: Boolean = false) {
    if (vertical) {
        Box(Modifier.padding(vertical = 3.dp).width(18.dp).height(1.dp).background(HairlineStrong))
    } else {
        Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(18.dp).background(HairlineStrong))
    }
}

@Composable
private fun PenCapsuleIcon(
    icon: String,
    label: String,
    action: String,
    selected: Boolean = false,
    disabled: Boolean = false,
) {
    val display = tr(label)
    val frequent = action == "pendone" || action == "penTool:eraser"
    val fg = when {
        disabled -> DisabledInk
        selected -> Paper
        else -> Ink
    }
    Box(
        Modifier
            .size(if (frequent) 56.dp else 48.dp)
            .clip(CircleShape)
            .background(if (selected && !disabled) Ink else Color.Transparent)
            .semantics {
                contentDescription = display
                if (selected) this.selected = true
            }
            .action(action, enabled = !disabled, role = Role.Button),
        contentAlignment = Alignment.Center,
    ) {
        if (action == "pendone") {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(icon, Modifier.size(30.dp), fg)
                Text(display, color = fg, fontSize = 14.sp, maxLines = 1)
            }
        } else {
            Icon(icon, Modifier.size(if (frequent) 28.dp else 26.dp), fg)
        }
    }
}

@Composable
private fun PenPresetButtons(state: UiState) {
    for (index in 0..2) {
        val preset = state.penPreset(index)
        val selected = index == state.i("r.pen.slot") && state.s("r.pen.tool") == preset.tool
        val label = stringResource(R.string.reader_pen_preset, index + 1)
        PenPresetButton(index, preset.tool, preset.color, label, selected)
    }
}

@Composable
private fun PenPresetButton(index: Int, tip: String, colorHex: String, label: String, selected: Boolean) {
    Box(
        Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(if (selected) PaperTint else Color.Transparent)
            .border(1.dp, if (selected) Ink else Color.Transparent, CircleShape)
            .semantics {
                contentDescription = label
                if (selected) this.selected = true
            }
            .action("penPreset:$index", role = Role.Button),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // The slot shows its own tip and colour, so switching a slot's pen is visible on the bar.
            Icon(penTipIcon(tip), Modifier.size(28.dp), Ink)
            Box(Modifier.padding(top = 2.dp).size(width = 26.dp, height = 7.dp).clip(PillShape)
                .background(swatch(colorHex)).border(1.dp, Ink, PillShape))
        }
    }
}

@Composable
private fun PenSecondaryCapsule(
    state: UiState,
    tool: String,
    sub: String,
    strokeWidth: Int,
    hasInk: Boolean,
    colors: List<Pair<String, String>>,
    vertical: Boolean,
) {
    val modifier = Modifier
        .shadow(3.dp, PillShape, clip = false)
        .clip(PillShape)
        .background(PaperLift)
        .border(0.75.dp, HairlineStrong, PillShape)
        .consumeBackgroundTaps()
        .padding(horizontal = 12.dp, vertical = 6.dp)
    if (vertical) {
        Column(
            modifier.widthIn(min = 160.dp, max = 216.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PenSecondaryContent(state, tool, sub, strokeWidth, hasInk, colors)
        }
    } else {
        MirroredRow(
            modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PenSecondaryContent(state, tool, sub, strokeWidth, hasInk, colors)
        }
    }
}

@Composable
private fun PenSecondaryContent(
    state: UiState,
    tool: String,
    sub: String,
    strokeWidth: Int,
    hasInk: Boolean,
    colors: List<Pair<String, String>>,
) {
    if (sub == "dock") {
        listOf(
            "bottom" to stringResource(R.string.reader_pen_dock_bottom_short),
            "top" to stringResource(R.string.reader_pen_dock_top_short),
            "left" to stringResource(R.string.reader_pen_dock_left_short),
            "right" to stringResource(R.string.reader_pen_dock_right_short),
        ).forEach { (key, dockLabel) ->
            val active = state.penDock() == key
            Box(
                Modifier
                    .widthIn(min = 48.dp)
                    .heightIn(min = 48.dp)
                    .clip(PillShape)
                    .background(if (active) Ink else PaperTint)
                    .border(1.dp, if (active) Ink else HairlineStrong, PillShape)
                    .semantics {
                        contentDescription = dockLabel
                        if (active) this.selected = true
                    }
                    .action("penDock:$key")
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    dockLabel,
                    color = if (active) Paper else Ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        return
    }
    when (tool) {
        "eraser" -> {
            StateSegment(state, "r.pen.erase", "stroke" to "Çizgiyi sil", "area" to "Alanı sil")
            val area = if (state.s("r.split") == "ink" && state.s("r.pen.surface") != "page") "split" else "page"
            val clear = if (state.catalog != null) "clearink:$area" else "clearink"
            T("Sayfayı temizle", clear, disabled = !hasInk, horizontalPadding = 10.dp, fontSize = 15)
        }
        "lasso" -> {
            Text(
                tr("Kement") + ":",
                color = InkSecondary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
            T(stringResource(R.string.reader_pen_lasso_capture), "lassoNote", selected = true, horizontalPadding = 10.dp, fontSize = 15)
            T("İptal", "lassoCancel", horizontalPadding = 8.dp, fontSize = 15)
        }
        "shapes" -> {
            val activeShape = state.penShape()
            listOf(
                "line" to stringResource(R.string.reader_pen_shape_line),
                "rect" to stringResource(R.string.reader_pen_shape_rect),
                "circle" to stringResource(R.string.reader_pen_shape_circle),
            ).forEach { (key, shapeLabel) ->
                val active = activeShape == key
                Box(
                    Modifier
                        .widthIn(min = 48.dp)
                        .heightIn(min = 48.dp)
                        .clip(PillShape)
                        .background(if (active) PaperTint else Color.Transparent)
                        .semantics {
                            contentDescription = shapeLabel
                            if (active) this.selected = true
                        }
                        .action("penShape:$key")
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        shapeLabel,
                        color = Ink,
                        fontSize = 15.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
            PenCapsuleDivider(vertical = false)
            colors.take(if (state.color) colors.size else 2).forEach { (color, label) ->
                val activeColor = state.s("r.pen.color")
                val selected = activeColor == color || (color == "#1E1D1B" && activeColor == "#000") || (color == "#8C867C" && activeColor == "#777")
                val colorLabel = tr(label)
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .semantics {
                            contentDescription = colorLabel
                            if (selected) this.selected = true
                        }
                        .action("set:r.pen.color:$color"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(if (selected) Ink else Color.Transparent)
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(swatch(color))
                            .border(1.dp, if (selected) Paper else HairlineStrong, CircleShape),
                    )
                }
            }
        }
        else -> {
            PenTipButtons(tool)
            colors.take(if (state.color) colors.size else 2).forEach { (color, label) ->
                val activeColor = state.s("r.pen.color")
                val selected = activeColor == color || (color == "#1E1D1B" && activeColor == "#000") || (color == "#8C867C" && activeColor == "#777")
                val colorLabel = tr(label)
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .semantics {
                            contentDescription = colorLabel
                            if (selected) this.selected = true
                        }
                        .action("set:r.pen.color:$color"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(if (selected) Ink else Color.Transparent)
                            .padding(2.5.dp)
                            .clip(CircleShape)
                            .background(swatch(color))
                            .border(1.dp, if (selected) Paper else HairlineStrong, CircleShape),
                    )
                }
            }
            PenCapsuleDivider(vertical = false)
            listOf("İnce" to 2, "Orta" to 4, "Kalın" to 7).forEach { (presetLabel, w) ->
                val active = when (w) {
                    2 -> strokeWidth <= 2
                    4 -> strokeWidth in 3..5
                    else -> strokeWidth >= 6
                }
                val display = tr(presetLabel)
                Box(
                    Modifier
                        .widthIn(min = 48.dp)
                        .heightIn(min = 48.dp)
                        .clip(PillShape)
                        .background(if (active) PaperTint else Color.Transparent)
                        .semantics {
                            contentDescription = display
                            if (active) this.selected = true
                        }
                        .action("set:r.pen.w:$w")
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        display,
                        color = Ink,
                        fontSize = 15.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}

private fun penTipIcon(tip: String): String = when (tip) {
    "brush" -> "brush"
    "ballpoint" -> "ballpoint"
    "pencil" -> "pencil"
    "marker" -> "highlighter"
    "charcoal" -> "charcoal"
    else -> "pen"
}

@Composable
private fun PenTipButtons(tool: String) {
    val tips = listOf(
        Triple("pen", "pen", stringResource(R.string.reader_pen_fountain)),
        Triple("brush", "brush", "Fırça"),
        Triple("ballpoint", "ballpoint", stringResource(R.string.reader_pen_ballpoint)),
        Triple("pencil", "pencil", stringResource(R.string.reader_pen_pencil)),
        Triple("marker", "highlighter", stringResource(R.string.reader_marker_pen)),
        Triple("charcoal", "charcoal", stringResource(R.string.reader_charcoal_pen)),
    )
    tips.forEach { (key, icon, label) ->
        PenCapsuleIcon(icon, label, "penPresetTip:$key", selected = tool == key)
    }
}

@Composable
private fun PenToolButtons(tool: String, documentMarks: Boolean) {
    val underline = stringResource(R.string.reader_underline_pen)
    val strike = stringResource(R.string.reader_strike_pen)
    val shapes = stringResource(R.string.reader_pen_shapes)
    val lasso = stringResource(R.string.reader_pen_lasso)
    val specs = buildList {
        if (documentMarks) {
            add(Triple("underline", "underline", underline))
            add(Triple("strike", "strikethrough", strike))
        }
        add(Triple("shapes", "shapes", shapes))
        add(Triple("lasso", "lasso", lasso))
        add(Triple("eraser", "eraser", "Silgi"))
    }
    specs.forEach { (key, icon, label) ->
        PenCapsuleIcon(icon = icon, label = label, action = "penTool:$key", selected = tool == key)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SplitPane(
    state: UiState, book: DemoBook, modifier: Modifier, horizontal: Boolean,
    comparisonContent: (@Composable (Modifier) -> Unit)? = null,
) {
    val mode = state.s("r.split")
    val template = state.noteTemplate()
    val notebooks = state.studyNotebooks()
    val activeNb = notebooks.firstOrNull { it.id == state.s("notes.active") } ?: notebooks.firstOrNull()
    val activeNbId = activeNb?.id.orEmpty()
    val title = when (mode) {
        "doc" -> if (state.catalog != null) state.s("r.compare.title")
            else "${book.t} · " + stringResource(R.string.reader_page_short, state.i("r.page"))
        "other" -> tr("Başka belge seç")
        "text" -> activeNb?.title ?: stringResource(R.string.reader_split_text, book.t)
        else -> activeNb?.title ?: stringResource(R.string.reader_split_handwriting, book.t)
    }
    val dispatch = LocalDispatch.current
    val activeEntries = state.studyEntries().filter { it.noteId == activeNbId }
    val splitRatio = if (state.s("r.splitRatio") == "40") "40" else "50"
    val nextRatio = if (splitRatio == "40") "50" else "40"
    val draft = state.s("r.splitText.${book.id}")
    var addingNotebook by remember { mutableStateOf(false) }
    var newNotebookTitle by remember { mutableStateOf("") }
    LaunchedEffect(notebooks.size) {
        addingNotebook = false
        newNotebookTitle = ""
    }
    Column(
        modifier
            .registerOverlayBounds("splitPane")
            .background(PaperLift)
            .consumeBackgroundTaps()
            .drawBehind {
                val stroke = 1.dp.toPx()
                if (horizontal) drawLine(HairlineStrong, Offset(stroke / 2, 0f), Offset(stroke / 2, size.height), stroke)
                else drawLine(HairlineStrong, Offset(0f, stroke / 2), Offset(size.width, stroke / 2), stroke)
            }
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .clipToBounds()
            .testTag("reader-split-$mode"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    color = Ink,
                    fontFamily = if (mode == "text" || mode == "ink") FontFamily.Serif else FontFamily.SansSerif,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                )
                if (mode == "text" || mode == "ink") {
                    Text(
                        "${book.t} · " + stringResource(R.string.reader_page_short, state.i("r.page")),
                        color = InkSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (mode == "text" || mode == "ink") {
                T(
                    stringResource(if (splitRatio == "40") R.string.reader_split_ratio_60_40 else R.string.reader_split_ratio_50_50),
                    "set:r.splitRatio:$nextRatio",
                    horizontalPadding = 8.dp,
                    fontSize = 12,
                )
                Row(
                    Modifier
                        .clip(PillShape)
                        .background(Paper)
                        .border(1.dp, HairlineStrong, PillShape)
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    T("Metin", "set:r.split:text", selected = mode == "text", horizontalPadding = 8.dp, fontSize = 12)
                    T("Çizim", "set:r.split:ink", selected = mode == "ink", horizontalPadding = 8.dp, fontSize = 12)
                }
                T("Tam Not", "go:notes", horizontalPadding = 8.dp, fontSize = 12)
            }
            val close = if (state.catalog != null && mode in listOf("doc", "other")) "compare:close" else "set:r.split:null"
            T("Kapat", close, horizontalPadding = 10.dp, fontSize = 12)
        }
        if (mode == "text" || mode == "ink") {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                notebooks.forEach { nb ->
                    val selected = nb.id == activeNbId
                    Row(
                        Modifier
                            .clip(PillShape)
                            .background(if (selected) PaperTint else Paper)
                            .border(1.dp, if (selected) Ink else HairlineStrong, PillShape)
                            .action("noteSelect:${nb.id}")
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            nb.title,
                            color = Ink,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(
                    Modifier
                        .clip(PillShape)
                        .background(if (addingNotebook) Ink else Paper)
                        .border(1.dp, if (addingNotebook) Ink else HairlineStrong, PillShape)
                        .clickable(role = Role.Button) { addingNotebook = !addingNotebook }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        stringResource(R.string.reader_split_new_notebook),
                        color = if (addingNotebook) Paper else InkSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Box(Modifier.width(1.dp).height(18.dp).background(HairlineStrong))
                NoteTemplateChoices.forEach { (id, label) ->
                    val selected = id == template
                    Row(
                        Modifier
                            .clip(PillShape)
                            .background(if (selected) Ink else Paper)
                            .border(1.dp, if (selected) Ink else HairlineStrong, PillShape)
                            .action("noteTemplate:$id")
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                    ) {
                        Text(tr(label), color = if (selected) Paper else InkSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (addingNotebook) {
                MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReaderField(
                        value = newNotebookTitle,
                        onChange = { newNotebookTitle = it.take(60) },
                        label = stringResource(R.string.reader_split_notebook_hint),
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                    T(
                        stringResource(R.string.reader_split_notebook_add),
                        action = "noteCreate:$newNotebookTitle",
                        disabled = newNotebookTitle.isBlank(),
                        selected = newNotebookTitle.isNotBlank(),
                        horizontalPadding = 10.dp,
                        fontSize = 12,
                    )
                }
            }
        }
        when (mode) {
            "text" -> {
                PaperTemplateSurface(
                    template = template,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                ) {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (activeEntries.isNotEmpty()) {
                            activeEntries.forEach { entry ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(Modifier.width(2.5.dp).heightIn(min = 34.dp).background(Ink))
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (entry.quote.isNotBlank()) {
                                            Text(
                                                "“${entry.quote}”",
                                                color = Ink,
                                                fontFamily = FontFamily.Serif,
                                                fontSize = 14.sp,
                                                lineHeight = 20.sp,
                                            )
                                        }
                                        if (entry.bookTitle.isNotBlank() || entry.page > 0) {
                                            val targetBook = entry.bookKey ?: entry.bookId?.toString() ?: book.id.toString()
                                            val citeBook = entry.bookTitle.takeIf { it.isNotBlank() }?.let { "$it · " }.orEmpty()
                                            CitationPill(
                                                label = "↳ $citeBook${entry.citation.ifEmpty { "S. ${entry.page.coerceAtLeast(1)}" }}",
                                                action = "noteCiteJump:${entry.noteId}:$targetBook:${entry.page.coerceAtLeast(1)}:${entry.id}",
                                                emphasized = false,
                                            )
                                        }
                                        if (entry.body.isNotBlank()) {
                                            Text(entry.body, color = InkSecondary, fontSize = 14.sp, lineHeight = 20.sp)
                                        }
                                        if (entry.inkStrokes.isNotEmpty()) {
                                            PaperTemplateSurface(
                                                template = template,
                                                surfaceColor = Paper,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(110.dp)
                                                    .clip(CardShape)
                                                    .border(0.75.dp, HairlineStrong, CardShape),
                                            ) {
                                                PaperInkPreview(
                                                    strokes = entry.inkStrokes.map { PaperInkStroke(it.w, it.c, it.pts, it.paperAspect) },
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Column(
                            Modifier.fillMaxWidth().padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ReaderField(
                                value = draft,
                                onChange = { dispatch("splittext:$it") },
                                label = stringResource(R.string.reader_split_note_hint, state.i("r.page")),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                                singleLine = false,
                            )
                            if (draft.isNotBlank() && activeNbId.isNotEmpty()) {
                                MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    T(
                                        "Deftere ekle", "noteAddEntry:$activeNbId:$draft", selected = true,
                                        disabled = state.b("r.splitSaving.${book.id}"), horizontalPadding = 12.dp, fontSize = 13,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            "doc" -> if (state.catalog != null) {
                val page = state.i("r.compare.page", 1)
                val total = state.i("r.compare.total")
                if (total > 0) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        B("left", stringResource(R.string.reader_compare_previous), "compareTurn:-1", disabled = page == 1, io = true)
                        PageNumber(page, total, stringResource(R.string.reader_compare_page), "compareJump")
                        Caption("/ $total")
                        B("right", stringResource(R.string.reader_compare_next), "compareTurn:1", disabled = page == total, io = true)
                        B("bookmark", stringResource(R.string.reader_compare_bookmark), "compareBookmark",
                            selected = page in state.ints("r.compare.bookmarks"), io = true)
                        T(stringResource(R.string.reader_previous_position), "compareReturn", disabled = state.i("r.compare.previous") <= 0)
                    }
                    comparisonContent?.invoke(Modifier.weight(1f).fillMaxWidth())
                } else if (state.b("r.compare.error")) {
                    Caption(stringResource(R.string.reader_compare_error))
                } else if (state.b("r.compare.loading")) {
                    Caption(stringResource(R.string.reader_opening))
                }
            } else {
                val paragraphs = stringArrayResource(R.array.reader_body)
                Text(paragraphs.drop(3).joinToString("\n"), Modifier.weight(1f), style = TextStyle(
                    color = Ink, fontFamily = FontFamily.Serif, fontSize = 16.sp, lineHeight = 24.sp,
                    textAlign = TextAlign.Justify, textIndent = TextIndent(19.sp),
                ))
            }
            "other" -> if (state.catalog != null) {
                val candidates = state.books.filter { it.f == "PDF" && it.id != book.id }
                if (candidates.isEmpty()) Caption(stringResource(R.string.reader_compare_no_pdf))
                LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("comparison-catalog")) {
                    items(candidates, key = { it.id }) { candidate ->
                        EntryRow(candidate.t, candidate.a, "compare:${candidate.id}", "open")
                    }
                }
            } else state.recent.filter { it.id != book.id }.take(6).forEach {
                EntryRow(
                    it.t,
                    "%${it.p}",
                    if (state.catalog != null) "open:${it.id}" else "stub:“${it.t}” yan bölmede açılır",
                    "open",
                )
            }
            else -> {
                PaperTemplateSurface(
                    template = template,
                    modifier = Modifier.weight(1f).fillMaxWidth().clip(CardShape).border(1.dp, HairlineStrong, CardShape).clipToBounds(),
                ) {
                    InkLayer(state, Modifier.fillMaxSize(), split = true)
                }
                Caption(tr("Kalemle yaz. Kalem çubuğundaki araçlar bu bölmede de geçerli."))
            }
        }
    }
}
