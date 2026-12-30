package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.highlightsInGrey
import io.github.zaryob.fumiha.ink.AndroidInkSurface

import io.github.zaryob.fumiha.ink.SoftwareInk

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
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.InkProjection
import io.github.zaryob.fumiha.state.CARRIED_INK_PATH
import io.github.zaryob.fumiha.state.carriedInk
import io.github.zaryob.fumiha.state.erasedInk
import io.github.zaryob.fumiha.state.LASSO_PATH
import io.github.zaryob.fumiha.state.lassoAction
import io.github.zaryob.fumiha.state.lassoLoop
import io.github.zaryob.fumiha.state.inkPath
import androidx.compose.ui.graphics.BlendMode
import io.github.zaryob.fumiha.state.inkMultipliesOntoPage
import io.github.zaryob.fumiha.state.inkStrokeOpacity
import io.github.zaryob.fumiha.state.inkPaperExit
import io.github.zaryob.fumiha.state.isOnInkPaper
import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.ink.StrokeData
import io.github.zaryob.fumiha.ink.displayPoint
import io.github.zaryob.fumiha.ink.drawVectorStrokeEntry
import io.github.zaryob.fumiha.ink.inkPressure
import io.github.zaryob.fumiha.ink.inkTilt
import io.github.zaryob.fumiha.engine.encodeInkSamples
import io.github.zaryob.fumiha.engine.parseInkSamples
import io.github.zaryob.fumiha.engine.usesPressureWidth
import io.github.zaryob.fumiha.state.DemoStroke
import io.github.zaryob.fumiha.state.READER_INK_HEIGHT
import io.github.zaryob.fumiha.state.READER_INK_WIDTH
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.buildShapeStrokePoints
import io.github.zaryob.fumiha.state.shapeDashIntervals
import io.github.zaryob.fumiha.state.findEnclosingClosedPolygon
import io.github.zaryob.fumiha.state.findErasedStrokeIndices
import io.github.zaryob.fumiha.state.findTextBoxIndexAt
import io.github.zaryob.fumiha.state.penEraserRadius
import io.github.zaryob.fumiha.state.penMarkTools
import io.github.zaryob.fumiha.state.penToolWidth
import io.github.zaryob.fumiha.state.readerPenTips
import io.github.zaryob.fumiha.state.snapLinearMarkPoints
import io.github.zaryob.fumiha.state.touchZoneIndex
import io.github.zaryob.fumiha.core.ui.B
import io.github.zaryob.fumiha.core.ui.CardShape
import io.github.zaryob.fumiha.core.ui.CitationPill
import io.github.zaryob.fumiha.core.ui.DisabledInk
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.HighlightAmber
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.InkTertiary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.NoteTemplateChoices
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperInkPreview
import io.github.zaryob.fumiha.core.ui.PaperInkStroke
import io.github.zaryob.fumiha.ink.pressureOutline
import io.github.zaryob.fumiha.core.ui.PaperLift
import io.github.zaryob.fumiha.core.ui.PaperTemplateSurface
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.PillShape
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.registerOverlayBounds
import io.github.zaryob.fumiha.core.ui.tr
import kotlin.math.roundToInt


private class PenGesture {
    var pointer = -1
    var fingerStart = Offset.Zero
    var fingerMoved = false
    var fingerDrawPending = false
    var pointerStartPoint = Offset.Zero
    var lastPaperPoint: Offset? = null
    var leftPaper = false
    /** Where a stroke that was begun beside the paper is now, until it comes onto it; null once it has, or when it began on it. */
    var outsideStart: Offset? = null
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
    // The strokes as they were when the pen came down: what [erased] counts in. The page's lists
    // can change under the eraser, as when notes of another layout arrive or a sync ends.
    var strokes: List<StrokeData> = emptyList()
    var carriedInk: List<Any?> = emptyList()
    var ownInk: List<Any?> = emptyList()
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
internal actual fun InkLayer(
    state: UiState,
    modifier: Modifier,
    onFingerTap: ((Offset, Int) -> Unit)?,
    sharedPen: Boolean,
    bookPen: Boolean,
) {
    val dispatch = LocalDispatch.current
    // Read once here: the stroke callbacks below are not composable, and undo in the notebook's bar
    // has to know which surface the pen wrote on last.
    val penLink = LocalNotebookPen.current
    val book = state.i("r.book")
    val page = state.inkSheet()
    val tool = state.s("r.pen.tool", "pen")
    val enabled = bookPen || sharedPen
    val fingerBesidePen = LocalFingerBesidePen.current && !state.penPalmLock()
    // Beside a notebook a finger writes with the shared pen as it does with the book's own. Only
    // where a finger never writes (a device with its own pen, a pen-only setting, the touch lock)
    // is the shared pen the stylus's alone, and the finger keeps the page's taps, swipes and selections.
    // With the pen bar folded the pen writes on and the finger is the page's, whichever pen is out.
    val bar = penBarStateOf(penOut = enabled, barOpen = if (sharedPen) penLink?.barOpen != false else state.penExpanded())
    val barFolded = bar == PenBarState.FOLDED
    val stylusOnly = barFolded || sharedPenStylusOnly(
        sharedPen, bookPen,
        fingerMayWrite = fingerBesidePen || sharedPenTakesFinger(
            deviceStylusOnly = LocalNativeStylusInput.current || LocalPenOnlyDrawing.current,
            bookPenOn = state.b("r.pen.on"), touchLock = state.penPalmLock(),
        ),
    )
    // A tap still folds open pen bars and panels when page taps are otherwise switched off.
    val touch = (state.b("r.touch") && !state.penPalmLock()) || state.penToolsOpen()
    val projection = if (state.catalog == null) null else state.value("r.inkProjection") as? InkProjection
    val nativeStylus = LocalNativeStylusInput.current
    // Compose's own filter, not the Android ink view, carries the shared pen: it passes a finger
    // straight to the page under it, while the ink view would keep the touch and turn nothing.
    // The filter samples the stylus exactly as the ink view does, so the stroke is the same.
    val freehand = enabled && (!nativeStylus || fingerBesidePen) && !stylusOnly && tool in readerPenTips
    // On a device with its own pen a hand draws only while the pen bar is open, even where the app
    // takes the pen itself.
    val penOnly = !fingerBesidePen && (nativeStylus || LocalPenOnlyDrawing.current || stylusOnly)
    val nativeRenderer = LocalNativeStrokeRenderer.current
    val nativePreview = LocalNativeLiveInkPreview.current
    val markSnapper = LocalMarkSnapper.current
    val own = state.ink()
    // Notes written on other layouts of an EPUB page are drawn under the page's own ink, moved to
    // where their text is now. They are not this sheet's: the eraser names them apart.
    val carried = state.carriedInk()
    val saved = remember(own, carried) { carried + own }
    val strokes = remember(saved) {
        saved.map { stroke -> StrokeData(stroke.w, stroke.c, parseInkSamples(stroke.pts), stroke.kind, stroke.pageWidth, stroke.dash, stroke.text) }
    }
    // The picture is of the strokes alone: the mark between two sheets shown together draws nothing,
    // so the same handwriting joined another way is the same picture and is not drawn again.
    val inked = remember(saved) { saved.filter { it.kind != io.github.zaryob.fumiha.ink.INK_SHEET_BREAK } }
    val inkedStrokes = remember(strokes) { strokes.filter { it.kind != io.github.zaryob.fumiha.ink.INK_SHEET_BREAK } }
    val density = LocalDensity.current
    val phone = phoneReader()
    // The loop drawn with the lasso stays in view while the pen bar asks what to do with it. On a
    // turned page, or with another tool in hand, it is over.
    val lasso = remember(state.value(LASSO_PATH), page, tool, book, state.b("r.pen.on")) { state.lassoLoop() }
    val lassoOver = bookPen && state.value(LASSO_PATH) != null && lasso.isEmpty()
    LaunchedEffect(lassoOver) { if (lassoOver) dispatch("lassoDrop") }
    // The saved ink as one picture, drawn off the main thread and only for strokes it does not hold
    // yet. Redrawing every stroke through the pen engine on each change of the page made pages with
    // much ink slow to open and froze the reader for seconds with charcoal, whose grain the engine
    // rebuilds from textures every time.
    var baked by remember { mutableStateOf<BakedInk?>(null) }
    // The page the picture was drawn for. On another page it is that page's handwriting, not this one's.
    val inkPage = book to io.github.zaryob.fumiha.state.inkSheetPage(page)
    var bakedFor by remember { mutableStateOf(inkPage) }
    val gesture = remember(book, page, enabled, tool, state.penShape(), projection) { PenGesture() }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    fun tapPage(at: Offset) {
        val zone = touchZoneIndex(at.x / canvasSize.width.coerceAtLeast(1), at.y / canvasSize.height.coerceAtLeast(1))
        onFingerTap?.invoke(at, zone)
    }
    fun saveStroke(points: List<InkSample>, width: Float, color: String) {
        val command = "ink"
        val markWidth = if (tool in penMarkTools && projection != null) {
            with(density) { width.dp.toPx() } / projection.width * READER_INK_WIDTH
        } else 0f
        val dash = if (tool == "shapes") state.penDash() else ""
        // Undo and redo in the notebook's bar take the page back when this is where the pen wrote last.
        penLink?.wrote(PEN_ON_BOOK)
        dispatch("$command:$width:$color:${encodeInkSamples(points)}:$tool:$markWidth:$dash")
    }
    val previewFrame = LocalInkPreviewFrame.current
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
    // With the device's own pen engine the pen never reaches this layer. While a hand does not draw
    // either, the layer leaves touches alone: a finger keeps the page's own taps, long presses and
    // swipes (selecting text, opening a mark) while the pen is out.
    val pointerInput = if (enabled && (!nativeStylus || fingerBesidePen) && !freehand) Modifier.pointerInteropFilter { event ->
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
        fun visit(raw: Offset, pressure: Float? = null, tilt: Pair<Int, Int>? = null) {
            val shape = gesture.shapeMode
            val point = when {
                projection == null -> raw
                gesture.leftPaper -> return
                isOnInkPaper(raw.x, raw.y) -> {
                    // A stroke begun in the margin starts where it comes onto the paper.
                    if (gesture.outsideStart != null) {
                        gesture.outsideStart = null
                        gesture.shapeStart = raw
                    }
                    raw
                }
                shape != null -> Offset(
                    raw.x.coerceIn(0f, READER_INK_WIDTH.toFloat()), raw.y.coerceIn(0f, READER_INK_HEIGHT.toFloat()),
                )
                gesture.erasing -> return
                else -> {
                    // Still on its way in from the margin: nothing is drawn yet, and nothing is given up.
                    if (gesture.outsideStart != null) {
                        gesture.outsideStart = raw
                        return
                    }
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
                    gesture.strokes.forEachIndexed { index, stroke ->
                        if (index !in gesture.erased && onStrokeSegment(stroke, prevPaper, point, radius)) {
                            gesture.erased.add(index)
                        }
                    }
                }
            } else if (gesture.points.lastOrNull()?.let { (Offset(it.x, it.y) - point).getDistance() < 2f } != true) {
                gesture.points.add(InkSample(point.x, point.y, pressure, tilt?.first, tilt?.second))
            }
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                gesture.pointer = event.getPointerId(0)
                gesture.fingerStart = Offset(event.x, event.y)
                gesture.fingerMoved = false
                gesture.points.clear()
                gesture.erased.clear()
                gesture.strokes = strokes
                gesture.carriedInk = state.list(CARRIED_INK_PATH).takeIf { carried.isNotEmpty() }.orEmpty()
                gesture.ownInk = state.list(inkPath(book, page))
                val type = event.getToolType(0)
                val stylusOrEraser = type == MotionEvent.TOOL_TYPE_STYLUS || type == MotionEvent.TOOL_TYPE_ERASER
                if ((stylusOrEraser && nativeStylus) || (!stylusOrEraser && (state.penPalmLock() || stylusOnly))) {
                    gesture.pointer = -1
                    gesture.penTool = false
                    gesture.fingerDrawPending = false
                    // A pen the engine takes is still held here, away from the page under this layer.
                    return@pointerInteropFilter stylusOrEraser && fingerBesidePen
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
                // A finger that comes down in the margin may still write: its stroke begins where it reaches the paper.
                gesture.leftPaper = false
                gesture.outsideStart = startPt.takeIf { projection != null && !isOnInkPaper(startPt.x, startPt.y) }
                val deferToTapCheck = !stylusOrEraser && onFingerTap != null && touch && tool != "fill" && tool != "textbox"
                gesture.penTool = !deferToTapCheck && !(penOnly && !stylusOrEraser)
                gesture.fingerDrawPending = deferToTapCheck
                if (gesture.penTool) {
                    gesture.shapeStart = startPt
                    visit(
                        startPt,
                        inkPressure(tool, event.getPressure(0), stylusOrEraser, gesture.erasing, null),
                        inkTilt(tool, event, 0),
                    )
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
                        // The same pressure, lean and past points the ink view keeps when the pen
                        // is the book's own, so the stroke is the same on either side of a notebook.
                        val stylus = event.getToolType(idx) == MotionEvent.TOOL_TYPE_STYLUS ||
                            event.getToolType(idx) == MotionEvent.TOOL_TYPE_ERASER
                        fun pressure(raw: Float) =
                            inkPressure(tool, raw, stylus, gesture.erasing, gesture.points.lastOrNull()?.pressure)
                        if (gesture.shapeMode == null) {
                            repeat(event.historySize) { h ->
                                visit(
                                    paperPoint(event.getHistoricalX(idx, h), event.getHistoricalY(idx, h)),
                                    pressure(event.getHistoricalPressure(idx, h)),
                                    inkTilt(tool, event, idx, h),
                                )
                            }
                        }
                        visit(paperPoint(x, y), pressure(event.getPressure(idx)), inkTilt(tool, event, idx))
                        reportPreview()
                    } else if ((Offset(x, y) - gesture.fingerStart).getDistance() > 12f) {
                        gesture.fingerMoved = true
                    }
                }
                true
            }
            MotionEvent.ACTION_UP -> {
                if (gesture.penTool) {
                    val idx = event.actionIndex
                    val stylus = event.getToolType(idx) == MotionEvent.TOOL_TYPE_STYLUS ||
                        event.getToolType(idx) == MotionEvent.TOOL_TYPE_ERASER
                    visit(
                        paperPoint(event.x, event.y),
                        inkPressure(tool, event.getPressure(idx), stylus, gesture.erasing, gesture.points.lastOrNull()?.pressure),
                        inkTilt(tool, event, idx),
                    )
                    if (gesture.erasing) {
                        val surface = "page"
                        penLink?.wrote(PEN_ON_BOOK)
                        if (gesture.eraseArea && state.catalog != null && gesture.points.isNotEmpty()) {
                            val r = penEraserRadius(gesture.eraseMode).roundToInt()
                            dispatch("eraseInkAt:$surface:${gesture.eraseMode}:$r:${encodeInkSamples(gesture.points)}")
                        } else if (gesture.erased.isNotEmpty()) {
                            val gone = erasedInk(gesture.erased, gesture.carriedInk, gesture.ownInk, state.list(inkPath(book, page)))
                            if (gone.carried.isNotEmpty()) dispatch("eraseInkCarried:$surface:${gone.carried.joinToString(",")}")
                            if (gone.own.isNotEmpty()) dispatch("eraseInkBatch:$surface:${gone.own.joinToString(",")}")
                        }
                    } else if (tool == "fill") {
                        val surface = "page"
                        val tap = paperPoint(event.x, event.y)
                        val poly = findEnclosingClosedPolygon(own, tap.x, tap.y)
                        if (poly != null) {
                            val pts = poly.joinToString(" ") { (px, py) -> "${px.roundToInt()},${py.roundToInt()}" }
                            dispatch("inkFill:$surface:${gesture.activeColor}:$pts")
                            // Its colours have done their part.
                            if (state.penPanel() == "fill") dispatch("penFold")
                        } else {
                            dispatch("inkFillMiss:$fillNoAreaMessage")
                        }
                    } else if (tool == "textbox") {
                        val surface = "page"
                        val tap = paperPoint(event.x, event.y)
                        val editIdx = findTextBoxIndexAt(own, tap.x, tap.y)
                        dispatch("inkTextOpen:$surface:${tap.x.roundToInt()}:${tap.y.roundToInt()}:$editIdx")
                    } else if (gesture.lasso) {
                        // Too short a movement holds nothing, and a lasso never writes on the page.
                        if (gesture.points.distinct().size > 3) dispatch(state.lassoAction(gesture.points.map { it.x to it.y }) ?: "lassoNote")
                    } else if (gesture.points.distinct().size > 1) {
                        val segments = if ((tool == "underline" || tool == "strike") && markSnapper != null) {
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
    val nightMode = state.readingBackground() == "night"
    val mono = highlightsInGrey
    fun DrawScope.drawEntry(entry: StrokeData, isPreview: Boolean, isLassoPreview: Boolean) =
        drawStrokeEntry(entry, projection, colorScreen, nativeRenderer, isPreview, isLassoPreview, nightMode = nightMode, mono = mono, boldLasso = phone)

    LaunchedEffect(inked, canvasSize, projection, colorScreen, nightMode, mono, density) {
        val size = canvasSize
        if (size.width <= 0 || size.height <= 0) return@LaunchedEffect
        val previous = baked
        val drawnFor = inkPage
        // The picture holds the ink up to the first white highlighter; see the drawing below for the rest.
        val cut = bakedInkCount(inkedStrokes, nightMode)
        val next = withContext(InkBakery) {
            bakeInk(previous, inked.subList(0, cut), inkedStrokes.subList(0, cut),
                InkBakeConfig(size, projection, colorScreen, nightMode, mono, density.density), nativeRenderer)
        }
        bakedFor = drawnFor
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
            .then(pointerInput).testTag("reader-ink"),
    ) {
        // The saved strokes are drawn on their own layer and only again when they change. A shape or
        // stroke being dragged redraws only the layer above, so the page's other ink, which the
        // device's engine draws stroke by stroke, is not drawn again for every move of the pen.
        Canvas(Modifier.matchParentSize()) {
            val layer = baked
            val fits = layer != null && layer.config.size == canvasSize && layer.config.projection == projection &&
                layer.config.colorScreen == colorScreen && layer.config.nightMode == nightMode && layer.config.mono == mono
            val held = layer?.strokes?.size ?: 0
            val grown = layer != null && inked.size >= held && inked.subList(0, held) == layer.strokes
            // A page just turned to is still under the picture of the one before until its own is
            // made. Its strokes are drawn as they are for that moment, so its handwriting comes with
            // it; a page with so much ink, or ink so costly, that drawing it here would hold the
            // turn up waits for its picture as before.
            val turned = !grown && bakedFor != inkPage && inkedStrokes.size <= DIRECT_INK_STROKES &&
                inkedStrokes.none { it.kind in costlyInk }
            if (layer != null && fits && gesture.erased.isEmpty() && !turned) {
                // On light paper, Multiply keeps black print underneath highlighters crisp; on a dark
                // night page Multiply would darken all ink into black, so SrcOver is used instead.
                drawImage(layer.display, blendMode = if (nightMode) BlendMode.SrcOver else BlendMode.Multiply)
                // Strokes saved since the picture was made are drawn as they are until it catches up;
                // after an erase or undo the earlier picture shows for that moment. A white highlighter vanishes
                // in a picture multiplied onto the page, so the picture stops at the first one, and the
                // ink from there on is drawn in the order it was written: white covering what is under
                // it, the rest multiplied as the picture is, so a colour written over white shows and
                // print under it stays black.
                if (inked.size > held && grown) {
                    clipToPaper {
                        inkedStrokes.subList(held, inkedStrokes.size).forEach {
                            if (nightMode || staysWhiteOnLightPaper(it.kind, it.color)) drawEntry(it, isPreview = false, isLassoPreview = false)
                            else multiplied { drawEntry(it, isPreview = false, isLassoPreview = false) }
                        }
                    }
                }
            } else {
                val shown = if (gesture.erased.isEmpty()) strokes else gesture.strokes.filterIndexed { index, _ -> index !in gesture.erased }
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
                val lassoing = gesture.lasso || hwPreview?.tool == "lasso"
                clipToPaper { drawEntry(previewStroke, isPreview = true, isLassoPreview = lassoing) }
            } else if (lasso.isNotEmpty()) {
                val loop = StrokeData(penToolWidth("lasso", 0f), "", (lasso + lasso.first()).map { (x, y) -> InkSample(x, y) }, "lasso")
                // A loop kept on any screen waits to be acted on, so it is drawn plain to see.
                clipToPaper {
                    drawStrokeEntry(loop, projection, colorScreen, nativeRenderer, isPreview = true, isLassoPreview = true,
                        nightMode = nightMode, mono = mono, boldLasso = true)
                }
            }
        }
        if (freehand) androidx.compose.runtime.key(book, page) {
            val width = penToolWidth(tool, state.i("r.pen.w", 3).toFloat())
            val color = state.s("r.pen.color", "#1E1D1B")
            val display = strokeInkShown(tool, color, colorScreen, nightMode, mono)
            AndroidInkSurface(
                tool = tool,
                color = display.copy(alpha = if (tool == "marker") 0.4f else inkStrokeOpacity(tool, width)),
                widthDp = width,
                projection = projection,
                penOnly = penOnly || state.penPalmLock(),
                fingerOnly = nativeStylus,
                onFingerTap = if (onFingerTap != null && touch && !state.penPalmLock() && !stylusOnly) ::tapPage else null,
            ) { samples, erasing ->
                if (erasing) {
                    val surface = "page"
                    val mode = state.eraseModeFor(tool)
                    penLink?.wrote(PEN_ON_BOOK)
                    dispatch("eraseInkAt:$surface:$mode:${penEraserRadius(mode).roundToInt()}:${encodeInkSamples(samples)}")
                } else {
                    saveStroke(samples, width, color)
                }
            }
        }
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
    /** Black-and-white e-ink shows it: the highlighters are greys. */
    mono: Boolean = false,
    /** A phone keeps the loop on the page to be acted on, so it is drawn plain to see. */
    boldLasso: Boolean = false,
) {
    if (entry.points.isEmpty()) return
    val rawColor = strokeInkShown(entry.kind, entry.color, colorScreen, nightMode, mono)
    val baseOpacity = if (nightMode && entry.kind == "marker") 0.36f else inkStrokeOpacity(entry.kind, entry.width)
    val color = if (isLassoPreview) (if (boldLasso) Ink else InkSecondary) else rawColor.copy(alpha = baseOpacity)
    val multiplyStroke = !isLassoPreview && !nightMode && !staysWhiteOnLightPaper(entry.kind, entry.color) && inkMultipliesOntoPage(entry.kind)
    val effect = if (isLassoPreview) PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())) else null
    val displayWidth = if (isLassoPreview && boldLasso) 2.dp.toPx() else if (entry.pageWidth > 0f && projection != null) {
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
    dash: String = "",
    /** The sheet is a dark page: ink that would be lost on it is light. */
    dark: Boolean = false,
    /** Black-and-white e-ink shows it: the highlighters are greys. */
    mono: Boolean = false,
) {
    val sheet = InkProjection(0f, 0f, size.width, size.height)
    // A book page's drawing measures every sheet as an upright one; a sheet on its side is fitted to that.
    val toWidth = READER_INK_WIDTH / sheetWidth
    val toHeight = READER_INK_HEIGHT / sheetHeight
    val fitted = if (toWidth == 1f && toHeight == 1f) samples else samples.map { it.copy(x = it.x * toWidth, y = it.y * toHeight) }
    val pageWidth = width * toWidth
    val widthDp = pageWidth / READER_INK_WIDTH * size.width / density
    // The device's marker darkens what it is laid on, which leaves nothing of it on a dark page.
    val renderer = nativeRenderer.takeUnless { dark && kind == "marker" }
    val shown = if (dark) inkForDarkPaper(color) else color
    drawStrokeEntry(StrokeData(widthDp, shown, fitted, kind, pageWidth = pageWidth, dash = dash), sheet, colorScreen, renderer,
        isPreview = false, isLassoPreview = false, nightMode = dark, mono = mono)
}

internal actual val pageTextHangs: Boolean = false

@Composable
internal actual fun LiveNoteInkSurface(
    tool: String,
    color: Color,
    widthDp: Float,
    dark: Boolean,
    onCommit: (samples: List<InkSample>, erasing: Boolean) -> Unit,
) {
    AndroidInkSurface(tool = tool, color = color, widthDp = widthDp, dark = dark, onStroke = onCommit)
}

@Composable
internal actual fun NotebookInkSurface(
    tool: String,
    color: Color,
    widthDp: Float,
    dark: Boolean,
    fingerOnly: Boolean,
    passFingers: Boolean,
    onStart: () -> Unit,
    onStroke: (samples: List<InkSample>, erasing: Boolean) -> Unit,
) {
    AndroidInkSurface(tool = tool, color = color, widthDp = widthDp, dark = dark,
        penOnly = LocalPenOnlyDrawing.current && !LocalFingerBesidePen.current, fingerOnly = fingerOnly, passFingers = passFingers,
        onStart = onStart, onStroke = onStroke)
}

@Composable
internal actual fun rememberNotebookStrokeDrawer(dark: Boolean): DrawScope.(
    kind: String,
    color: String,
    width: Float,
    samples: List<InkSample>,
    colorScreen: Boolean,
    sheetWidth: Float,
    sheetHeight: Float,
    dash: String,
) -> Unit {
    val renderer = LocalNativeStrokeRenderer.current
    return remember(renderer, dark) {
        { kind, color, width, samples, colorScreen, sheetWidth, sheetHeight, dash ->
            drawNotebookInk(kind, color, width, samples, colorScreen, renderer, sheetWidth, sheetHeight, dash, dark, mono = highlightsInGrey)
        }
    }
}

private fun onStrokeSegment(stroke: StrokeData, aPt: Offset, bPt: Offset, radius: Float): Boolean {
    val demo = DemoStroke(stroke.width, stroke.color, encodeInkSamples(stroke.points), stroke.kind, stroke.pageWidth)
    return findErasedStrokeIndices(listOf(demo), listOf(aPt.x to aPt.y, bPt.x to bPt.y), radius).isNotEmpty()
}

/** How many strokes a page just turned to may have and still be drawn stroke by stroke for a moment. */
private const val DIRECT_INK_STROKES = 80

/** The tips whose strokes are costly to draw: grain and width worked out along the whole line. */
private val costlyInk = setOf("charcoal", "pencil", "brush", "calligraphy", "calligraphyLeft")

/** What a baked ink picture was drawn for: if any of it changes, it is drawn again from the start. */
private data class InkBakeConfig(
    val size: IntSize,
    val projection: InkProjection?,
    val colorScreen: Boolean,
    val nightMode: Boolean,
    val mono: Boolean,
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
                    drawStrokeEntry(strokes[index], projection, config.colorScreen, nativeRenderer, isPreview = false, isLassoPreview = false, nightMode = config.nightMode, mono = config.mono)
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

/** Draws [block] as one group multiplied onto what is already there. */
private fun DrawScope.multiplied(block: DrawScope.() -> Unit) {
    drawIntoCanvas { canvas ->
        canvas.saveLayer(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height),
            androidx.compose.ui.graphics.Paint().apply { blendMode = BlendMode.Multiply })
        block()
        canvas.restore()
    }
}
