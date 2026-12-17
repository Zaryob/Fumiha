package io.github.zaryob.fumiha.prototype.reader

import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import androidx.compose.runtime.DisposableEffect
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
import io.github.zaryob.fumiha.engine.parseInkSamples
import io.github.zaryob.fumiha.engine.usesPressureWidth
import io.github.zaryob.fumiha.prototype.data.DemoStroke
import io.github.zaryob.fumiha.prototype.data.READER_INK_HEIGHT
import io.github.zaryob.fumiha.prototype.data.READER_INK_WIDTH
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.data.boundingBoxOfPoints
import io.github.zaryob.fumiha.prototype.data.buildShapeStrokePoints
import io.github.zaryob.fumiha.prototype.data.shapeDashIntervals
import io.github.zaryob.fumiha.prototype.data.findEnclosingClosedPolygon
import io.github.zaryob.fumiha.prototype.data.findErasedStrokeIndices
import io.github.zaryob.fumiha.prototype.data.findTextBoxIndexAt
import io.github.zaryob.fumiha.prototype.data.penEraserRadius
import io.github.zaryob.fumiha.prototype.data.penMarkTools
import io.github.zaryob.fumiha.prototype.data.penToolWidth
import io.github.zaryob.fumiha.prototype.data.readerPenTips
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
    val dash: String = "",
    val text: String = "",
)

val LocalNativeStylusInput = staticCompositionLocalOf { false }

/**
 * Told the window area a stroke or shape being drawn by the app now covers, and null when it ends,
 * so an E Ink panel can update just that area quickly while the pen moves.
 */
fun interface InkPreviewFrame {
    fun onPreview(area: android.graphics.Rect?)
}

val LocalInkPreviewFrame = staticCompositionLocalOf<InkPreviewFrame?> { null }

/** Whether the device has a pen of its own: then only the pen draws, and a hand only taps. */
val LocalPenOnlyDrawing = staticCompositionLocalOf { false }

/**
 * The live note's writing pad: where it sits in the window, so the device's pen engine can write
 * into it, and whether the engine is doing so (then the pad leaves the pen to it).
 */
class LiveNotePad {
    var bounds by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
    var nativePen by mutableStateOf(false)
    /** Which pad it is: "live" for the live note, "note" for a highlight's note card. */
    var prefix by mutableStateOf("live")
}

val LocalLiveNotePad = staticCompositionLocalOf<LiveNotePad?> { null }

/**
 * Redraws a saved stroke with the device's own pen engine so it keeps the look of the hardware
 * preview. [samples] packs [NATIVE_SAMPLE_STRIDE] values per point: x and y in pixels, normalised
 * pressure (-1 when absent) and the pen's tilt (NaN when absent).
 * Returning false falls back to the built-in renderer.
 */
fun interface NativeStrokeRenderer {
    fun draw(canvas: android.graphics.Canvas, kind: String, samples: FloatArray, widthPx: Float, argb: Int): Boolean
}

val LocalNativeStrokeRenderer = staticCompositionLocalOf<NativeStrokeRenderer?> { null }

/** Each sample handed to the native renderer: x, y, pressure (-1 if none), tilt x and y (NaN if none). */
const val NATIVE_SAMPLE_STRIDE = 5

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
    var eraseMode = "stroke"
    var lasso = false
    var shapeMode: String? = null
    var shapeStart = Offset.Zero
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
    val page = state.inkSheet()
    val tool = state.s("r.pen.tool", "pen")
    val enabled = state.b("r.pen.on") || (split && state.s("r.split") == "ink")
    // A tap still folds open pen bars and panels when page taps are otherwise switched off.
    val touch = (state.b("r.touch") && !state.penPalmLock()) || state.penToolsOpen()
    val projection = if (split || state.catalog == null) null else state.value("r.inkProjection") as? InkProjection
    val nativeStylus = !split && LocalNativeStylusInput.current
    val freehand = enabled && !nativeStylus && tool in readerPenTips
    // On a device with its own pen a hand never draws, even where the app takes the pen itself.
    val penOnly = !split && (nativeStylus || LocalPenOnlyDrawing.current)
    val nativeRenderer = LocalNativeStrokeRenderer.current
    val nativePreview = if (!split) LocalNativeLiveInkPreview.current else null
    val markSnapper = if (!split) LocalMarkSnapper.current else null
    val saved = state.ink(split)
    val strokes = remember(saved) {
        saved.map { stroke -> StrokeData(stroke.w, stroke.c, parseInkSamples(stroke.pts), stroke.kind, stroke.pageWidth, stroke.dash, stroke.text) }
    }
    val density = LocalDensity.current
    // The saved ink as one picture, drawn off the main thread and only for strokes it does not hold
    // yet. Redrawing every stroke through the pen engine on each change of the page made pages with
    // much ink slow to open and froze the reader for seconds with charcoal, whose grain the engine
    // rebuilds from textures every time.
    var baked by remember { mutableStateOf<BakedInk?>(null) }
    val gesture = remember(book, if (split) 0 else page, enabled, tool, state.penShape(), projection) { PenGesture() }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    fun tapPage(at: Offset) {
        val zone = touchZoneIndex(at.x / canvasSize.width.coerceAtLeast(1), at.y / canvasSize.height.coerceAtLeast(1))
        onFingerTap?.invoke(at, zone)
    }
    fun saveStroke(points: List<InkSample>, width: Float, color: String) {
        val command = if (split) "inksplit" else "ink"
        val markWidth = if (tool in penMarkTools && projection != null) {
            with(density) { width.dp.toPx() } / projection.width * READER_INK_WIDTH
        } else 0f
        val dash = if (tool == "shapes") state.penDash() else ""
        dispatch("$command:$width:$color:${encodeInkSamples(points)}:$tool:$markWidth:$dash")
    }
    val previewFrame = if (split) null else LocalInkPreviewFrame.current
    val layerOrigin = remember { floatArrayOf(0f, 0f) }
    // The window area the stroke being drawn covers, for the panel to update just that.
    fun reportPreview() {
        val frame = previewFrame ?: return
        if (gesture.points.isEmpty() || gesture.erasing) return
        val size = canvasSize
        val width = (projection?.width ?: size.width.toFloat())
        val height = (projection?.height ?: size.height.toFloat())
        val xs = gesture.points.map { (projection?.left ?: 0f) + it.x / READER_INK_WIDTH * width }
        val ys = gesture.points.map { (projection?.top ?: 0f) + it.y / READER_INK_HEIGHT * height }
        val margin = with(density) { gesture.activeWidth.dp.toPx() } + with(density) { 12.dp.toPx() }
        frame.onPreview(android.graphics.Rect(
            (layerOrigin[0] + xs.min() - margin).toInt(), (layerOrigin[1] + ys.min() - margin).toInt(),
            (layerOrigin[0] + xs.max() + margin).toInt() + 1, (layerOrigin[1] + ys.max() + margin).toInt() + 1,
        ))
    }
    val fillNoAreaMessage = stringResource(R.string.reader_pen_fill_no_area)
    // With the device's own pen engine the pen never reaches this layer and a hand never draws, so
    // the layer leaves touches alone: a finger keeps the page's own taps, long presses and swipes
    // (selecting text, opening a mark) while the pen is out.
    val pointerInput = if (enabled && !nativeStylus && !freehand) Modifier.pointerInteropFilter { event ->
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
        fun visit(raw: Offset) {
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
                gesture.points.add(InkSample(point.x, point.y))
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
                gesture.shapeMode = if (tool == "shapes" && !gesture.erasing) state.penShape() else null
                gesture.eraseMode = state.eraseModeFor(tool)
                gesture.eraseArea = gesture.eraseMode != "stroke"
                gesture.activeColor = state.s("r.pen.color", "#1E1D1B")
                gesture.activeWidth = penToolWidth(tool, state.i("r.pen.w", 3).toFloat())
                val startPt = paperPoint(event.x, event.y)
                gesture.pointerStartPoint = startPt
                gesture.lastPaperPoint = null
                gesture.leftPaper = projection != null && !isOnInkPaper(startPt.x, startPt.y)
                val deferToTapCheck = !stylusOrEraser && onFingerTap != null && touch && tool != "fill" && tool != "textbox"
                gesture.penTool = !deferToTapCheck && !(penOnly && !stylusOrEraser)
                gesture.fingerDrawPending = deferToTapCheck
                if (gesture.penTool) {
                    gesture.shapeStart = startPt
                    visit(startPt)
                }
                true
            }
            MotionEvent.ACTION_MOVE -> {
                val idx = event.findPointerIndex(gesture.pointer)
                if (idx >= 0) {
                    val x = event.getX(idx)
                    val y = event.getY(idx)
                    // With the device's pen engine only the pen writes; a hand resting on the page
                    // while writing must not leave ink of its own.
                    if (!gesture.penTool && gesture.fingerDrawPending && !penOnly &&
                        (Offset(x, y) - gesture.fingerStart).getDistance() > 12f) {
                        gesture.penTool = true
                        gesture.fingerDrawPending = false
                        gesture.fingerMoved = true
                        gesture.shapeStart = gesture.pointerStartPoint
                        visit(gesture.pointerStartPoint)
                    }
                    if (gesture.penTool) {
                        if (gesture.shapeMode == null) {
                            repeat(event.historySize) { h ->
                                visit(paperPoint(event.getHistoricalX(idx, h), event.getHistoricalY(idx, h)))
                            }
                        }
                        visit(paperPoint(x, y))
                        reportPreview()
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
                            val r = penEraserRadius(gesture.eraseMode).roundToInt()
                            dispatch("eraseInkAt:$surface:${gesture.eraseMode}:$r:${encodeInkSamples(gesture.points)}")
                        } else if (gesture.erased.isNotEmpty()) {
                            dispatch("eraseInkBatch:$surface:${gesture.erased.joinToString(",")}")
                        }
                    } else if (tool == "fill") {
                        val surface = if (split) "split" else "page"
                        val tap = paperPoint(event.x, event.y)
                        val poly = findEnclosingClosedPolygon(saved, tap.x, tap.y)
                        if (poly != null) {
                            val pts = poly.joinToString(" ") { (px, py) -> "${px.roundToInt()},${py.roundToInt()}" }
                            dispatch("inkFill:$surface:${gesture.activeColor}:$pts")
                        } else {
                            dispatch("inkFillMiss:$fillNoAreaMessage")
                        }
                    } else if (tool == "textbox") {
                        val surface = if (split) "split" else "page"
                        val tap = paperPoint(event.x, event.y)
                        val editIdx = findTextBoxIndexAt(saved, tap.x, tap.y)
                        dispatch("inkTextOpen:$surface:${tap.x.roundToInt()}:${tap.y.roundToInt()}:$editIdx")
                    } else if (gesture.lasso && gesture.points.distinct().size > 3) {
                        val box = boundingBoxOfPoints(gesture.points.map { it.x to it.y })
                        if (box != null) {
                            dispatch("lassoRect:${box[0].roundToInt()}:${box[1].roundToInt()}:${box[2].roundToInt()}:${box[3].roundToInt()}")
                        } else {
                            dispatch("lassoNote")
                        }
                    } else if (gesture.points.distinct().size > 1) {
                        val segments = if (!split && (tool == "underline" || tool == "strike") && markSnapper != null) {
                            markSnapper(gesture.points.toList(), tool).ifEmpty { listOf(gesture.points.toList()) }
                        } else {
                            listOf(gesture.points.toList())
                        }
                        for (segment in segments) {
                            if (segment.distinct().size > 1) {
                                saveStroke(segment, gesture.activeWidth, gesture.activeColor)
                            }
                        }
                    }
                } else if (touch && !gesture.fingerMoved && onFingerTap != null) {
                    tapPage(Offset(event.x, event.y))
                }
                gesture.points.clear()
                gesture.erased.clear()
                gesture.lasso = false
                gesture.fingerDrawPending = false
                gesture.shapeMode = null
                gesture.pointer = -1
                previewFrame?.onPreview(null)
                true
            }
            MotionEvent.ACTION_CANCEL -> {
                previewFrame?.onPreview(null)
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

    val colorScreen = state.color
    val nightMode = !split && state.readingBackground() == "night"
    fun DrawScope.drawEntry(entry: StrokeData, isPreview: Boolean, isLassoPreview: Boolean) =
        drawStrokeEntry(entry, projection, colorScreen, nativeRenderer, isPreview, isLassoPreview, nightMode = nightMode)

    LaunchedEffect(saved, canvasSize, projection, colorScreen, nightMode, density) {
        val size = canvasSize
        if (size.width <= 0 || size.height <= 0) return@LaunchedEffect
        val previous = baked
        // The picture holds the ink up to the first white; see the drawing below for the rest.
        val cut = bakedInkCount(strokes, nightMode)
        val next = withContext(InkBakery) {
            bakeInk(previous, saved.subList(0, cut), strokes.subList(0, cut),
                InkBakeConfig(size, projection, colorScreen, nightMode, density.density), nativeRenderer)
        }
        if (next !== previous) {
            baked = next
            previous?.let { old -> if (old.software !== next.software) old.software.recycle() }
        }
    }
    DisposableEffect(Unit) {
        onDispose { baked?.software?.recycle() }
    }

    fun DrawScope.clipToPaper(block: DrawScope.() -> Unit) {
        val left = projection?.left ?: 0f
        val top = projection?.top ?: 0f
        clipRect(left, top, left + (projection?.width ?: size.width), top + (projection?.height ?: size.height)) { block() }
    }

    Box(
        modifier.onSizeChanged { canvasSize = it }
            .onGloballyPositioned { coords ->
                val origin = coords.positionInWindow()
                layerOrigin[0] = origin.x
                layerOrigin[1] = origin.y
            }
            .then(pointerInput).testTag(if (split) "reader-split-ink" else "reader-ink"),
    ) {
        // The saved strokes are drawn on their own layer and only again when they change. A shape or
        // stroke being dragged redraws only the layer above, so the page's other ink, which the
        // device's engine draws stroke by stroke, is not drawn again for every move of the pen.
        Canvas(Modifier.matchParentSize()) {
            val layer = baked
            val fits = layer != null && layer.config.size == canvasSize && layer.config.projection == projection &&
                layer.config.colorScreen == colorScreen && layer.config.nightMode == nightMode
            if (layer != null && fits && gesture.erased.isEmpty()) {
                // On light paper, Multiply keeps black print underneath highlighters crisp; on a dark
                // night page Multiply would darken all ink into black, so SrcOver is used instead.
                drawImage(layer.display, blendMode = if (nightMode) BlendMode.SrcOver else BlendMode.Multiply)
                // Strokes saved since the picture was made are drawn as they are until it catches up;
                // after an erase or undo the earlier picture shows for that moment. White vanishes in a
                // picture multiplied onto the page, so the picture stops at the first white, and the
                // ink from there on is drawn in the order it was written: white covering what is under
                // it, the rest multiplied as the picture is, so a colour written over white shows and
                // print under it stays black.
                val held = layer.strokes.size
                if (saved.size > held && saved.subList(0, held) == layer.strokes) {
                    clipToPaper {
                        strokes.subList(held, strokes.size).forEach {
                            if (nightMode || isWhiteInkHex(it.color)) drawEntry(it, isPreview = false, isLassoPreview = false)
                            else multiplied { drawEntry(it, isPreview = false, isLassoPreview = false) }
                        }
                    }
                }
            } else {
                val shown = strokes.filterIndexed { index, _ -> index !in gesture.erased }
                clipToPaper { shown.forEach { drawEntry(it, isPreview = false, isLassoPreview = false) } }
            }
        }
        Canvas(Modifier.matchParentSize()) {
            val hwPreview = nativePreview?.value?.takeIf { it.points.isNotEmpty() && gesture.points.isEmpty() }
            val previewStroke = when {
                gesture.points.isNotEmpty() && !gesture.erasing ->
                    StrokeData(gesture.activeWidth, gesture.activeColor, gesture.points, tool,
                        dash = if (tool == "shapes") state.penDash() else "")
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
                    StrokeData(hwPreview.width, hwPreview.color, previewPoints, hwPreview.tool,
                        dash = if (hwPreview.tool == "shapes") state.penDash() else "")
                }
                else -> null
            }
            if (previewStroke != null) {
                val lasso = gesture.lasso || hwPreview?.tool == "lasso"
                clipToPaper { drawEntry(previewStroke, isPreview = true, isLassoPreview = lasso) }
            }
        }
        if (freehand) androidx.compose.runtime.key(book, page, split) {
            val width = penToolWidth(tool, state.i("r.pen.w", 3).toFloat())
            val color = state.s("r.pen.color", "#1E1D1B")
            val display = resolveDisplayInkColor(color, colorScreen, nightMode)
            AndroidInkSurface(
                tool = tool,
                color = display.copy(alpha = if (tool == "marker") 0.4f else inkStrokeOpacity(tool, width)),
                widthDp = width,
                projection = projection,
                penOnly = penOnly || state.penPalmLock(),
                onFingerTap = if (onFingerTap != null && touch && !state.penPalmLock()) ::tapPage else null,
            ) { samples, erasing ->
                if (erasing) {
                    val surface = if (split) "split" else "page"
                    val mode = state.eraseModeFor(tool)
                    dispatch("eraseInkAt:$surface:$mode:${penEraserRadius(mode).roundToInt()}:${encodeInkSamples(samples)}")
                } else {
                    saveStroke(samples, width, color)
                }
            }
        }
    }
}

private fun DrawScope.displayPoint(paper: InkSample, projection: InkProjection?) = Offset(
    (projection?.left ?: 0f) + paper.x / READER_INK_WIDTH * (projection?.width ?: size.width),
    (projection?.top ?: 0f) + paper.y / READER_INK_HEIGHT * (projection?.height ?: size.height),
)

private val monochromeInkWhitelist = setOf(
    "#000", "#000000", "#1E1D1B",
    "#555", "#555555",
    "#777", "#8C867C",
    "#FFF", "#FFFFFF", "#F2EFE9",
)

private fun isWhiteInkHex(hex: String): Boolean = hex.uppercase() in setOf("#FFF", "#FFFFFF", "#F2EFE9")

private fun resolveDisplayInkColor(hex: String, colorScreen: Boolean, nightMode: Boolean): Color {
    val upper = hex.trim().uppercase()
    val allowed = if (colorScreen || upper in monochromeInkWhitelist) swatch(hex) else Ink
    if (!nightMode) return allowed
    return when (upper) {
        "#000", "#000000", "#1E1D1B" -> Color(0xFFECEAE4)
        "#555", "#555555" -> Color(0xFFB8B5AE)
        else -> if (!colorScreen && upper !in monochromeInkWhitelist) Color(0xFFECEAE4) else allowed
    }
}

/** One stroke as a book page shows it. */
private fun DrawScope.drawStrokeEntry(
    entry: StrokeData,
    projection: InkProjection?,
    colorScreen: Boolean,
    nativeRenderer: NativeStrokeRenderer?,
    isPreview: Boolean,
    isLassoPreview: Boolean,
    nightMode: Boolean = false,
) {
    if (entry.points.isEmpty()) return
    val rawColor = resolveDisplayInkColor(entry.color, colorScreen, nightMode)
    val baseOpacity = if (nightMode && entry.kind == "marker") 0.36f else inkStrokeOpacity(entry.kind, entry.width)
    val color = if (isLassoPreview) InkSecondary else rawColor.copy(alpha = baseOpacity)
    val multiplyStroke = !isLassoPreview && !nightMode && !isWhiteInkHex(entry.color) && inkMultipliesOntoPage(entry.kind)
    val effect = if (isLassoPreview) PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())) else null
    val displayWidth = if (entry.pageWidth > 0f && projection != null) {
        entry.pageWidth / READER_INK_WIDTH * projection.width
    } else entry.width.dp.toPx()
    val displayed = entry.points.map { sample -> displayPoint(sample, projection) to sample.pressure }
    // A shape drawn in a dotted or dashed style, in lengths that follow its width.
    val shapeDash = shapeDashIntervals(entry.dash, displayWidth)?.let { PathEffect.dashPathEffect(it) }
    if (entry.kind == "textbox" && entry.text.isNotBlank()) {
        val anchor = displayed.first().first
        val scale = (projection?.width ?: size.width) / READER_INK_WIDTH.toFloat()
        val pxSize = (entry.width * 1.9f * scale).coerceAtLeast(12f)
        drawIntoCanvas { canvas ->
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                this.color = rawColor.toArgb()
                this.textSize = pxSize
            }
            val lineStep = pxSize * 1.28f
            entry.text.lines().forEachIndexed { idx, line ->
                canvas.nativeCanvas.drawText(line, anchor.x, anchor.y + idx * lineStep, paint)
            }
        }
        return
    }
    if (entry.kind == "fill" && displayed.size >= 3) {
        val fillPath = Path().apply {
            displayed.forEachIndexed { index, (point, _) ->
                if (index == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
            }
            close()
        }
        drawPath(
            fillPath,
            color,
            blendMode = if (multiplyStroke) BlendMode.Multiply else BlendMode.SrcOver,
        )
        return
    }
    // Without a device pen engine, the app draws the tips itself. A BOOX keeps its engine's drawing.
    val renderer = nativeRenderer ?: SoftwareInk.takeIf { it.draws(entry.kind) }
    // In-progress marker paths change every frame and would fill the native bitmap cache.
    val cached = renderer === nativeRenderer
    if (renderer != null && !isLassoPreview && !(cached && isPreview && entry.kind == "marker") && displayed.size > 1) {
        val packed = FloatArray(displayed.size * NATIVE_SAMPLE_STRIDE)
        displayed.forEachIndexed { index, (point, pressure) ->
            val at = index * NATIVE_SAMPLE_STRIDE
            val sample = entry.points[index]
            packed[at] = point.x
            packed[at + 1] = point.y
            packed[at + 2] = pressure ?: -1f
            packed[at + 3] = sample.tiltX?.toFloat() ?: Float.NaN
            packed[at + 4] = sample.tiltY?.toFloat() ?: Float.NaN
        }
        var drawn = false
        // The device's engine gives the pencil and charcoal their grain at full ink, as the
        // firmware drew them while the pen moved; fading them as well turned a stroke paler
        // the moment the pen lifted.
        val engineColor = if (entry.kind == "pencil" || entry.kind == "charcoal") rawColor else color
        drawIntoCanvas { drawn = renderer.draw(it.nativeCanvas, entry.kind, packed, displayWidth, engineColor.toArgb()) }
        if (drawn) return
    }
    val blendMode = if (multiplyStroke) BlendMode.Multiply else BlendMode.SrcOver
    if (usesPressureWidth(entry.kind) && displayed.any { it.second != null }) {
        drawPath(pressureOutline(displayed, displayWidth), color, blendMode = blendMode)
    } else if (displayed.size == 1) {
        drawCircle(color, displayWidth / 2f, displayed.first().first, blendMode = blendMode)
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
                join = StrokeJoin.Round, pathEffect = effect ?: shapeDash),
            blendMode = blendMode,
        )
    }
}

/**
 * Draws a stroke written on a notebook sheet that fills this canvas, with the very drawing a book
 * page uses, so a pen looks the same in both. [width] is in sheet units, like the points.
 */
fun DrawScope.drawNotebookInk(
    kind: String,
    color: String,
    width: Float,
    samples: List<InkSample>,
    colorScreen: Boolean,
    nativeRenderer: NativeStrokeRenderer?,
    sheetWidth: Float = READER_INK_WIDTH.toFloat(),
    sheetHeight: Float = READER_INK_HEIGHT.toFloat(),
) {
    val sheet = InkProjection(0f, 0f, size.width, size.height)
    // A book page's drawing measures every sheet as an upright one; a sheet on its side is fitted to that.
    val toWidth = READER_INK_WIDTH / sheetWidth
    val toHeight = READER_INK_HEIGHT / sheetHeight
    val fitted = if (toWidth == 1f && toHeight == 1f) samples else samples.map { it.copy(x = it.x * toWidth, y = it.y * toHeight) }
    val pageWidth = width * toWidth
    val widthDp = pageWidth / READER_INK_WIDTH * size.width / density
    drawStrokeEntry(StrokeData(widthDp, color, fitted, kind, pageWidth = pageWidth), sheet, colorScreen, nativeRenderer,
        isPreview = false, isLassoPreview = false)
}

private fun onStrokeSegment(stroke: StrokeData, aPt: Offset, bPt: Offset, radius: Float): Boolean {
    val demo = DemoStroke(stroke.width, stroke.color, encodeInkSamples(stroke.points), stroke.kind, stroke.pageWidth)
    return findErasedStrokeIndices(listOf(demo), listOf(aPt.x to aPt.y, bPt.x to bPt.y), radius).isNotEmpty()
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
        "translate" -> stringResource(R.string.reader_split_translate)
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
                val stroke = 1.5.dp.toPx()
                if (horizontal) drawLine(Ink, Offset(stroke / 2, 0f), Offset(stroke / 2, size.height), stroke)
                else drawLine(Ink, Offset(0f, stroke / 2), Offset(size.width, stroke / 2), stroke)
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
                    horizontalPadding = 10.dp,
                    fontSize = 14,
                )
                // Two plain buttons; the chosen one carries the frame. A rounded grey case around them
                // drew over the inner frame and left half a curve beside "Metin".
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    T("Metin", "set:r.split:text", selected = mode == "text", horizontalPadding = 10.dp, fontSize = 14)
                    T("Çizim", "set:r.split:ink", selected = mode == "ink", horizontalPadding = 10.dp, fontSize = 14)
                }
                T("Tam Not", "go:notes", horizontalPadding = 10.dp, fontSize = 14)
            }
            val close = if (state.catalog != null && mode in listOf("doc", "other")) "compare:close" else "set:r.split:null"
            T("Kapat", close, horizontalPadding = 10.dp, fontSize = 14)
        }
        if (mode == "text" || mode == "ink") {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (notebooks.isNotEmpty()) {
                    io.github.zaryob.fumiha.prototype.ui.NotebookPicker(
                        notebooks.map { it.id to it.title }, activeNbId, { dispatch("noteSelect:$it") }, fontSize = 13,
                    )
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
            "translate" -> {
                val langs = listOf("en", "tr", "de", "fr", "es", "it", "ja", "ru", "ar", "zh")
                val src = state.s("r.translate.src", "en").ifBlank { "en" }
                val dst = state.s("r.translate.dst", "tr").ifBlank { "tr" }
                val status = state.s("r.translate.status")
                val result = state.s("r.translate.text")
                val missingModels = state.s("r.translate.missing")
                val unsupportedLang = state.s("r.translate.unsupportedLang")
                var pickingSide by remember { mutableStateOf<String?>(null) }
                MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    T(
                        "${src.uppercase()} ▾",
                        action = "",
                        selected = pickingSide == "src",
                        horizontalPadding = 12.dp,
                        fontSize = 13,
                        modifier = Modifier.clickable(role = Role.Button) {
                            pickingSide = if (pickingSide == "src") null else "src"
                        },
                    )
                    T("⇄", "translateSwap", horizontalPadding = 10.dp, fontSize = 13)
                    T(
                        "${dst.uppercase()} ▾",
                        action = "",
                        selected = pickingSide == "dst",
                        horizontalPadding = 12.dp,
                        fontSize = 13,
                        modifier = Modifier.clickable(role = Role.Button) {
                            pickingSide = if (pickingSide == "dst") null else "dst"
                        },
                    )
                    Spacer(Modifier.weight(1f))
                    B("refresh", stringResource(R.string.reader_translate_refresh), "translatePage", io = true)
                }
                if (pickingSide != null) {
                    val side = pickingSide!!
                    val activeCode = if (side == "src") src else dst
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        langs.forEach { code ->
                            Box(
                                Modifier
                                    .border(if (activeCode == code) 1.5.dp else 1.dp, if (activeCode == code) Ink else HairlineStrong, CardShape)
                                    .background(if (activeCode == code) Ink else Paper, CardShape)
                                    .clickable(role = Role.Button) {
                                        pickingSide = null
                                        dispatch("translateLang:$side:$code")
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    code.uppercase(),
                                    color = if (activeCode == code) Paper else Ink,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
                if (unsupportedLang.isNotBlank()) {
                    Caption(stringResource(R.string.reader_translate_unsupported_lang, unsupportedLang.uppercase()))
                }
                val statusMessage = when (status) {
                    "need_model" -> stringResource(R.string.reader_translate_need_model, missingModels.ifBlank { "${src.uppercase()} / ${dst.uppercase()}" })
                    "same_lang" -> stringResource(R.string.reader_translate_same_lang, src.uppercase())
                    "downloading" -> stringResource(R.string.reader_translate_downloading)
                    "translating" -> stringResource(R.string.reader_translate_working)
                    "empty" -> stringResource(R.string.reader_translate_empty)
                    "error" -> state.s("r.translate.error").ifBlank { stringResource(R.string.reader_translate_error) }
                    else -> ""
                }
                if (statusMessage.isNotEmpty()) {
                    Caption(statusMessage)
                }
                if (status == "need_model") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        T(stringResource(R.string.reader_translate_download_wifi), "translateDownload:wifi", selected = true, horizontalPadding = 12.dp, fontSize = 13)
                        T(stringResource(R.string.reader_translate_download_any), "translateDownload:any", horizontalPadding = 12.dp, fontSize = 13)
                    }
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                    if (result.isNotBlank()) {
                        Text(
                            result,
                            color = Ink,
                            fontFamily = FontFamily.Serif,
                            fontSize = 16.sp,
                            lineHeight = 25.sp,
                        )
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


/** What a baked ink picture was drawn for: if any of it changes, it is drawn again from the start. */
private data class InkBakeConfig(
    val size: IntSize,
    val projection: InkProjection?,
    val colorScreen: Boolean,
    val nightMode: Boolean,
    val density: Float,
)

/** The saved strokes [strokes] drawn into [software], with [display] the copy the screen shows. */
private class BakedInk(
    val config: InkBakeConfig,
    val strokes: List<DemoStroke>,
    val software: android.graphics.Bitmap,
    val display: androidx.compose.ui.graphics.ImageBitmap,
)

/** One thread draws the ink pictures, so the pen engine is never driven from two at once. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
private val InkBakery = kotlinx.coroutines.Dispatchers.Default.limitedParallelism(1)

/**
 * Draws [saved] into a picture. When [previous] was drawn the same way and [saved] only adds
 * strokes to what it holds, only the added strokes are drawn, onto a copy of it.
 */
private suspend fun bakeInk(
    previous: BakedInk?,
    saved: List<DemoStroke>,
    strokes: List<StrokeData>,
    config: InkBakeConfig,
    nativeRenderer: NativeStrokeRenderer?,
): BakedInk {
    val reuse = previous?.takeIf {
        it.config == config && !it.software.isRecycled && saved.size >= it.strokes.size && saved.subList(0, it.strokes.size) == it.strokes
    }
    if (reuse != null && reuse.strokes.size == saved.size) return reuse
    val context = kotlin.coroutines.coroutineContext
    val from = reuse?.strokes?.size ?: 0
    val software = reuse?.software?.copy(android.graphics.Bitmap.Config.ARGB_8888, true)
        ?: android.graphics.Bitmap.createBitmap(config.size.width, config.size.height, android.graphics.Bitmap.Config.ARGB_8888)
    try {
        val canvas = androidx.compose.ui.graphics.Canvas(software.asImageBitmap())
        val size = androidx.compose.ui.geometry.Size(config.size.width.toFloat(), config.size.height.toFloat())
        androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(
            androidx.compose.ui.unit.Density(config.density), androidx.compose.ui.unit.LayoutDirection.Ltr, canvas, size,
        ) {
            val projection = config.projection
            val left = projection?.left ?: 0f
            val top = projection?.top ?: 0f
            clipRect(left, top, left + (projection?.width ?: size.width), top + (projection?.height ?: size.height)) {
                for (index in from until strokes.size) {
                    context.ensureActive()
                    drawStrokeEntry(strokes[index], projection, config.colorScreen, nativeRenderer, isPreview = false, isLassoPreview = false, nightMode = config.nightMode)
                }
            }
        }
    } catch (error: Throwable) {
        software.recycle()
        throw error
    }
    // The screen draws from graphics memory; the software picture is kept to add the next strokes to.
    val display = runCatching { software.copy(android.graphics.Bitmap.Config.HARDWARE, false) }.getOrNull()
        ?: software.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
    return BakedInk(config, saved, software, display.asImageBitmap())
}

/** How many of [strokes] the baked picture holds: on light paper, those before the first white. */
private fun bakedInkCount(strokes: List<StrokeData>, nightMode: Boolean): Int =
    if (nightMode) strokes.size else strokes.indexOfFirst { isWhiteInkHex(it.color) }.takeIf { it >= 0 } ?: strokes.size

/** Draws [block] as one group multiplied onto what is already there. */
private fun DrawScope.multiplied(block: DrawScope.() -> Unit) {
    drawIntoCanvas { canvas ->
        canvas.saveLayer(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height),
            androidx.compose.ui.graphics.Paint().apply { blendMode = BlendMode.Multiply })
        block()
        canvas.restore()
    }
}
