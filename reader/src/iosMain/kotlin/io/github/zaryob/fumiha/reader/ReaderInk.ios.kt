package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.highlightsInGrey
import androidx.compose.ui.unit.Density
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.runtime.DisposableEffect
import io.github.zaryob.fumiha.ink.CommonSoftwareInk

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.ink.StrokeData
import io.github.zaryob.fumiha.ink.displayPoint
import io.github.zaryob.fumiha.ink.drawVectorStrokeEntry
import io.github.zaryob.fumiha.engine.encodeInkSamples
import io.github.zaryob.fumiha.engine.normalizeInkPressure
import io.github.zaryob.fumiha.engine.parseInkSamples
import io.github.zaryob.fumiha.ink.recordsInkRoll
import io.github.zaryob.fumiha.state.InkProjection
import io.github.zaryob.fumiha.state.READER_INK_HEIGHT
import io.github.zaryob.fumiha.state.READER_INK_WIDTH
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.LASSO_PATH
import io.github.zaryob.fumiha.state.lassoAction
import io.github.zaryob.fumiha.state.lassoLoop
import io.github.zaryob.fumiha.state.buildShapeStrokePoints
import io.github.zaryob.fumiha.state.CARRIED_INK_PATH
import io.github.zaryob.fumiha.state.carriedInk
import io.github.zaryob.fumiha.state.erasedInk
import io.github.zaryob.fumiha.state.inkPath
import io.github.zaryob.fumiha.state.findEnclosingClosedPolygon
import io.github.zaryob.fumiha.state.findErasedStrokeIndices
import io.github.zaryob.fumiha.state.findTextBoxIndexAt
import io.github.zaryob.fumiha.state.inkMultipliesOntoPage
import io.github.zaryob.fumiha.state.inkPaperExit
import io.github.zaryob.fumiha.state.inkStrokeOpacity
import io.github.zaryob.fumiha.state.isOnInkPaper
import io.github.zaryob.fumiha.state.penEraserRadius
import io.github.zaryob.fumiha.state.penMarkTools
import io.github.zaryob.fumiha.state.penToolWidth
import io.github.zaryob.fumiha.state.shapeDashIntervals
import io.github.zaryob.fumiha.state.snapLinearMarkPoints
import io.github.zaryob.fumiha.state.touchZoneIndex
import io.github.zaryob.fumiha.reader.resources.Res
import io.github.zaryob.fumiha.reader.resources.reader_pen_fill_no_area
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private class IosPenGesture {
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
    val predicted = mutableStateListOf<InkSample>()
    var tracking = false
}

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
    // The notebook's pen writes on the page while a finger keeps the page's own taps and swipes.
    // Beside a notebook a finger writes with the shared pen as with the book's own, unless only
    // the Pencil draws or the touch lock is on.
    // With the pen bar folded the Pencil writes on and the finger is the page's, whichever pen is out.
    val bar = penBarStateOf(penOut = enabled, barOpen = if (sharedPen) penLink?.barOpen != false else state.penExpanded())
    val barFolded = bar == PenBarState.FOLDED
    val stylusOnly = barFolded || sharedPenStylusOnly(
        sharedPen, bookPen,
        fingerMayWrite = sharedPenTakesFinger(
            deviceStylusOnly = LocalNativeStylusInput.current || LocalPenOnlyDrawing.current,
            bookPenOn = state.b("r.pen.on"), touchLock = state.penPalmLock(),
        ),
    )
    val touch = (state.b("r.touch") && !state.penPalmLock()) || state.penToolsOpen()
    val projection = if (state.catalog == null) null else state.value("r.inkProjection") as? InkProjection
    val penOnly = LocalPenOnlyDrawing.current || stylusOnly
    val markSnapper = LocalMarkSnapper.current
    val own = state.ink()
    // Notes written on other layouts of an EPUB page are drawn under the page's own ink, moved to
    // where their text is now. They are not this sheet's: the eraser names them apart.
    val carried = state.carriedInk()
    val ownList = state.list(inkPath(book, page))
    val saved = remember(own, carried) { carried + own }
    val strokes = remember(saved) {
        saved.map { stroke -> StrokeData(stroke.w, stroke.c, parseInkSamples(stroke.pts), stroke.kind, stroke.pageWidth, stroke.dash, stroke.text) }
    }
    val density = LocalDensity.current
    val phone = phoneReader()
    // The loop drawn with the lasso stays in view while the pen bar asks what to do with it. On a
    // turned page, or with another tool in hand, it is over.
    val lasso = remember(state.value(LASSO_PATH), page, tool, book, state.b("r.pen.on")) { state.lassoLoop() }
    val lassoOver = bookPen && state.value(LASSO_PATH) != null && lasso.isEmpty()
    LaunchedEffect(lassoOver) { if (lassoOver) dispatch("lassoDrop") }
    val textMeasurer = rememberTextMeasurer()
    val gesture = remember(book, page, enabled, tool, state.penShape(), projection) { IosPenGesture() }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val fillNoAreaMessage = stringResource(Res.string.reader_pen_fill_no_area)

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

    fun input(phase: InkPhase, sample: PencilPoint) {
        fun paperPoint(offset: Offset): Offset {
            val inkW = READER_INK_WIDTH.toFloat()
            val inkH = READER_INK_HEIGHT.toFloat()
            val width = projection?.width ?: canvasSize.width.coerceAtLeast(1).toFloat()
            val height = projection?.height ?: canvasSize.height.coerceAtLeast(1).toFloat()
            val point = Offset(
                (offset.x - (projection?.left ?: 0f)) / width * inkW,
                (offset.y - (projection?.top ?: 0f)) / height * inkH,
            )
            return if (projection == null) Offset(point.x.coerceIn(0f, inkW), point.y.coerceIn(0f, inkH)) else point
        }

        fun visit(raw: Offset, sample: PencilPoint?) {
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
                    raw.x.coerceIn(0f, READER_INK_WIDTH.toFloat()),
                    raw.y.coerceIn(0f, READER_INK_HEIGHT.toFloat()),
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
                    val hits = findErasedStrokeIndices(
                        saved,
                        listOf(prevPaper.x to prevPaper.y, point.x to point.y),
                        penEraserRadius("stroke"),
                    )
                    hits.forEach { idx ->
                        if (idx !in gesture.erased) gesture.erased.add(idx)
                    }
                }
            } else if (gesture.points.lastOrNull()?.let { (Offset(it.x, it.y) - point).getDistance() < 2f } != true) {
                gesture.points.add(
                    InkSample(
                        point.x, point.y, sample?.pressure, sample?.tiltX, sample?.tiltY,
                        sample?.roll?.takeIf { recordsInkRoll(tool) },
                    ),
                )
            }
        }

        if (phase != InkPhase.PREDICT) gesture.predicted.clear()
        if (phase == InkPhase.BEGIN) {
            val isStylus = sample.pencil
            gesture.tracking = isStylus || !state.penPalmLock()
            if (!gesture.tracking) return
            gesture.fingerStart = sample.position
            gesture.fingerMoved = false
            gesture.points.clear()
            gesture.erased.clear()
            gesture.erasing = tool == "eraser"
            gesture.lasso = tool == "lasso" && !gesture.erasing
            gesture.shapeMode = if (tool == "shapes" && !gesture.erasing) state.penShape() else null
            gesture.eraseMode = state.eraseModeFor(tool)
            gesture.eraseArea = gesture.eraseMode != "stroke"
            gesture.activeColor = state.s("r.pen.color", "#1E1D1B")
            gesture.activeWidth = penToolWidth(tool, state.i("r.pen.w", 3).toFloat())
            val startPt = paperPoint(sample.position)
            gesture.pointerStartPoint = startPt
            gesture.lastPaperPoint = null
            // A finger that comes down in the margin may still write: its stroke begins where it reaches the paper.
            gesture.leftPaper = false
            gesture.outsideStart = startPt.takeIf { projection != null && !isOnInkPaper(startPt.x, startPt.y) }

            val deferToTapCheck = !isStylus && onFingerTap != null && touch && tool != "fill" && tool != "textbox"
            gesture.penTool = !deferToTapCheck && !(penOnly && !isStylus)
            gesture.fingerDrawPending = deferToTapCheck
            if (gesture.penTool) {
                gesture.shapeStart = startPt
                visit(startPt, sample)
            }
            return
        }
        if (!gesture.tracking) return
        val lastOffset = sample.position
        when (phase) {
            InkPhase.CANCEL -> {
                gesture.tracking = false
                gesture.points.clear()
                gesture.erased.clear()
            }
            InkPhase.PREDICT -> {
                // Predictions draw the leading edge only. Never persist or erase with a guessed point.
                if (gesture.penTool && !gesture.leftPaper && !gesture.erasing && gesture.shapeMode == null && tool !in penMarkTools) {
                    val point = paperPoint(lastOffset)
                    gesture.predicted.add(
                        InkSample(
                            point.x, point.y, sample.pressure,
                            roll = sample.roll?.takeIf { recordsInkRoll(tool) },
                        ),
                    )
                }
            }
            InkPhase.MOVE -> {
                if ((lastOffset - gesture.fingerStart).getDistance() > 12f) {
                    gesture.fingerMoved = true
                    if (!gesture.penTool && gesture.fingerDrawPending && !penOnly) {
                        gesture.penTool = true
                        gesture.fingerDrawPending = false
                        gesture.shapeStart = gesture.pointerStartPoint
                        visit(gesture.pointerStartPoint, null)
                    }
                }
                if (gesture.penTool) visit(paperPoint(lastOffset), sample)
            }
            InkPhase.BEGIN -> Unit
            InkPhase.END -> {
                gesture.tracking = false
                if (gesture.penTool) {
                    visit(paperPoint(lastOffset), sample)
                    if (gesture.erasing) {
                        val surface = "page"
                        penLink?.wrote(PEN_ON_BOOK)
                        if (gesture.eraseArea && state.catalog != null && gesture.points.isNotEmpty()) {
                            val r = penEraserRadius(gesture.eraseMode).roundToInt()
                            dispatch("eraseInkAt:$surface:${gesture.eraseMode}:$r:${encodeInkSamples(gesture.points)}")
                        } else if (state.catalog != null) {
                            val gone = erasedInk(gesture.erased, state.list(CARRIED_INK_PATH).takeIf { carried.isNotEmpty() }.orEmpty(),
                                ownList, state.list(inkPath(book, page)))
                            if (gone.carried.isNotEmpty()) dispatch("eraseInkCarried:$surface:${gone.carried.joinToString(",")}")
                            if (gone.own.isNotEmpty()) dispatch("eraseInkBatch:$surface:${gone.own.joinToString(",")}")
                        } else {
                            gesture.erased.sortedDescending().forEach { dispatch("eraseink:$it") }
                        }
                    } else if (tool == "fill") {
                        val surface = "page"
                        val tap = paperPoint(lastOffset)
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
                        val tap = paperPoint(lastOffset)
                        val editIdx = findTextBoxIndexAt(own, tap.x, tap.y)
                        dispatch("inkTextOpen:$surface:${tap.x.roundToInt()}:${tap.y.roundToInt()}:$editIdx")
                    } else if (gesture.lasso && gesture.points.distinct().size > 3) {
                        dispatch(state.lassoAction(gesture.points.map { it.x to it.y }) ?: "lassoNote")
                    } else if (gesture.points.isNotEmpty() && !gesture.lasso) {
                        val segments = if ((tool == "underline" || tool == "strike") && markSnapper != null) {
                            markSnapper(gesture.points.toList(), tool).ifEmpty { listOf(gesture.points.toList()) }
                        } else {
                            listOf(gesture.points.toList())
                        }
                        for (segment in segments) {
                            if (segment.isNotEmpty()) {
                                saveStroke(segment, gesture.activeWidth, gesture.activeColor)
                            }
                        }
                    }
                } else if (touch && !gesture.fingerMoved && onFingerTap != null) {
                    val zone = touchZoneIndex(
                        lastOffset.x / canvasSize.width.coerceAtLeast(1),
                        lastOffset.y / canvasSize.height.coerceAtLeast(1),
                    )
                    onFingerTap(lastOffset, zone)
                }

                gesture.points.clear()
                gesture.erased.clear()
                gesture.lasso = false
                gesture.fingerDrawPending = false
                gesture.shapeMode = null
            }
        }
    }


    val colorScreen = state.color
    val nightMode = state.readingBackground() == "night"

    fun DrawScope.clipToPaper(block: DrawScope.() -> Unit) {
        val left = projection?.left ?: 0f
        val top = projection?.top ?: 0f
        clipRect(left, top, left + (projection?.width ?: size.width), top + (projection?.height ?: size.height)) {
            block()
        }
    }

    fun DrawScope.drawEntry(entry: StrokeData, isLassoPreview: Boolean, boldLasso: Boolean = phone) {
        if (entry.points.isEmpty()) return
        val rawColor = strokeInkShown(entry.kind, entry.color, colorScreen, nightMode, highlightsInGrey)
        val baseOpacity = if (nightMode && entry.kind == "marker") 0.36f else inkStrokeOpacity(entry.kind, entry.width)
        // A loop kept on the page has the colour of ink, which is light on a night page.
        val lassoInk = if (boldLasso) strokeInkShown("pen", "#1E1D1B", colorScreen, nightMode, highlightsInGrey) else InkSecondary
        val color = if (isLassoPreview) lassoInk else rawColor.copy(alpha = baseOpacity)
        val multiplyStroke = !isLassoPreview && !nightMode && !staysWhiteOnLightPaper(entry.kind, entry.color) && inkMultipliesOntoPage(entry.kind)
        val multiplyOnPage = !isLassoPreview && !nightMode && !staysWhiteOnLightPaper(entry.kind, entry.color)
        val effect = if (isLassoPreview) PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())) else null
        val displayWidth = if (entry.pageWidth > 0f && projection != null) {
            entry.pageWidth / READER_INK_WIDTH * projection.width
        } else entry.width.dp.toPx()
        val displayed = entry.points.map { sample -> displayPoint(sample, projection) to sample.pressure }
        val shapeDash = shapeDashIntervals(entry.dash, displayWidth)?.let { PathEffect.dashPathEffect(it) }

        if (entry.kind == "textbox" && entry.text.isNotBlank()) {
            val anchor = displayed.first().first
            val scale = (projection?.width ?: size.width) / READER_INK_WIDTH.toFloat()
            val pxSize = (entry.width * 1.9f * scale).coerceAtLeast(12f)
            val measured = textMeasurer.measure(
                text = entry.text,
                style = TextStyle(color = rawColor, fontSize = pxSize.toSp()),
            )
            drawText(measured, topLeft = anchor)
            return
        }

        if (!isLassoPreview && CommonSoftwareInk.draws(entry.kind) && displayed.size > 1) {
            val packed = FloatArray(displayed.size * CommonSoftwareInk.SAMPLE_STRIDE)
            displayed.forEachIndexed { index, (point, pressure) ->
                val at = index * CommonSoftwareInk.SAMPLE_STRIDE
                val sample = entry.points[index]
                packed[at] = point.x
                packed[at + 1] = point.y
                packed[at + 2] = pressure ?: -1f
                packed[at + 3] = sample.tiltX?.toFloat() ?: Float.NaN
                packed[at + 4] = sample.tiltY?.toFloat() ?: Float.NaN
            }
            val engineColor = if (entry.kind == "pencil" || entry.kind == "charcoal") rawColor else color
            val rolls = if (entry.points.any { it.roll != null }) {
                FloatArray(entry.points.size) { entry.points[it].roll?.toFloat() ?: Float.NaN }
            } else null
            if (CommonSoftwareInk.draw(this, entry.kind, packed, displayWidth, engineColor, multiply = multiplyOnPage || multiplyStroke, rolls = rolls)) return
        }

        drawVectorStrokeEntry(
            entry = entry,
            displayed = displayed,
            displayWidth = displayWidth,
            color = color,
            multiplyStroke = multiplyOnPage || multiplyStroke,
            effect = effect,
            shapeDash = shapeDash,
            isLassoPreview = isLassoPreview,
        )
    }

    val gate = remember { FingerGate() }
    // A picture of the writing goes with the page as it is turned; see PageInkPicture.
    val pictureKey = remember { Any() }
    DisposableEffect(pictureKey) { onDispose { PageInkPicture.forget(pictureKey) } }
    val heldForTurn = PageInkPicture.held
    // A page that is held and never let go would leave the writing unseen: it comes back by itself.
    LaunchedEffect(heldForTurn) {
        if (heldForTurn) {
            kotlinx.coroutines.delay(1500)
            PageInkPicture.release()
        }
    }
    Box(
        modifier
            // Only while a pen is out: a page that just shows its handwriting takes no touch at all.
            .then(if (enabled) Modifier.opensFor(gate) else Modifier)
            .onSizeChanged { canvasSize = it }
            .onGloballyPositioned { PageInkPicture.place(pictureKey, it.positionInWindow()) }
            .testTag("reader-ink"),
    ) {
        var hoverAt by remember { mutableStateOf<PencilHover?>(null) }
        if (enabled) key(gesture) {
            // Beside a notebook the pen is the notebook's, and a finger on the page stays the page's.
            PencilInput(Modifier.matchParentSize(), ::input, onHover = { hoverAt = it }, passFingers = stylusOnly, gate = gate)
        }
        // Before the Pencil touches, a mark the width and colour of the pen shows where it will write.
        hoverAt?.takeIf { enabled && gesture.points.isEmpty() && tool != "eraser" }?.let { hover ->
            Canvas(Modifier.matchParentSize()) {
                val width = penToolWidth(tool, state.i("r.pen.w", 3).toFloat()).dp.toPx().coerceAtLeast(2.dp.toPx())
                val ink = strokeInkShown(tool, state.s("r.pen.color", "#1E1D1B"), colorScreen, nightMode, highlightsInGrey)
                drawPencilHover(hover, tool, width, ink, InkSecondary)
            }
        }
        Canvas(Modifier.matchParentSize()) {
            val shown = strokes.filterIndexed { index, _ -> index !in gesture.erased }
            PageInkPicture.show(pictureKey, IntSize(size.width.toInt(), size.height.toInt()), density,
                if (shown.isEmpty()) null else ({ clipToPaper { shown.forEach { drawEntry(it, isLassoPreview = false) } } }))
            // While its page is leaving under a picture of the old writing, the new page's writing waits.
            if (heldForTurn) return@Canvas
            clipToPaper {
                shown.forEach { drawEntry(it, isLassoPreview = false) }
                if (gesture.points.isNotEmpty() && !gesture.erasing) {
                    val previewStroke = StrokeData(
                        width = if (gesture.lasso && phone) PHONE_LASSO_WIDTH else gesture.activeWidth,
                        color = gesture.activeColor,
                        points = gesture.points + gesture.predicted,
                        kind = tool,
                        dash = if (tool == "shapes") state.penDash() else "",
                    )
                    drawEntry(previewStroke, isLassoPreview = gesture.lasso)
                } else if (lasso.isNotEmpty()) {
                    val loop = (lasso + lasso.first()).map { (x, y) -> InkSample(x, y) }
                    // A loop kept on any screen waits to be acted on, so it is drawn plain to see.
                    drawEntry(StrokeData(PHONE_LASSO_WIDTH, "", loop, "lasso"), isLassoPreview = true, boldLasso = true)
                }
            }
        }
    }
}

/** The width of the dashed line a phone draws round what the lasso holds, in points. */
private const val PHONE_LASSO_WIDTH = 2f

internal actual val pageTextHangs: Boolean = true

@Composable
internal actual fun LiveNoteInkSurface(
    tool: String,
    color: Color,
    widthDp: Float,
    dark: Boolean,
    onCommit: (samples: List<InkSample>, erasing: Boolean) -> Unit,
) {
    IosSimpleInkSurface(tool = tool, color = color, widthDp = widthDp, dark = dark, passFingers = false, onStart = {}, onCommit = onCommit)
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
    IosSimpleInkSurface(tool = tool, color = color, widthDp = widthDp, dark = dark, passFingers = passFingers, onStart = onStart, onCommit = onStroke)
}

/**
 * The light mark a hovering Pencil leaves on the page: the tip's footprint in the tool's width and
 * colour, a nib line for the calligraphy tips, and a short tick in the direction the Pencil leans.
 * Nothing animates; it is drawn only while the hover lasts.
 */
private fun DrawScope.drawPencilHover(hover: PencilHover, tool: String, widthPx: Float, color: Color, outline: Color = color) {
    val at = hover.position
    val radius = (widthPx / 2f).coerceAtLeast(1f)
    if (tool == "calligraphy" || tool == "calligraphyLeft") {
        val angle = CommonSoftwareInk.calligraphyNibAngleRadians(tool, null)
        val half = radius * 1.7f
        drawLine(
            color.copy(alpha = 0.55f),
            Offset(at.x - cos(angle).toFloat() * half, at.y - sin(angle).toFloat() * half),
            Offset(at.x + cos(angle).toFloat() * half, at.y + sin(angle).toFloat() * half),
            strokeWidth = radius.coerceAtLeast(1f),
            cap = StrokeCap.Round,
        )
    } else {
        drawCircle(color.copy(alpha = 0.20f), radius = radius + 1.dp.toPx(), center = at)
        drawCircle(outline.copy(alpha = 0.55f), radius = radius + 3.dp.toPx(), center = at, style = Stroke(1.dp.toPx()))
    }
    // The lean: longer the flatter the Pencil is held, pointing the way the nib leans.
    val lean = ((PI / 2 - hover.altitude) / (PI / 2)).coerceIn(0.0, 1.0).toFloat()
    if (lean > 0.05f && hover.azimuth.isFinite()) {
        val length = radius * (1f + lean * 1.5f)
        drawLine(
            color.copy(alpha = 0.35f),
            at,
            Offset(at.x + cos(hover.azimuth).toFloat() * length, at.y + sin(hover.azimuth).toFloat() * length),
            strokeWidth = 1.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun IosSimpleInkSurface(
    tool: String,
    color: Color,
    widthDp: Float,
    dark: Boolean,
    passFingers: Boolean,
    onStart: () -> Unit,
    onCommit: (samples: List<InkSample>, erasing: Boolean) -> Unit,
) {
    val livePoints = remember { mutableStateListOf<InkSample>() }
    var liveErasing by remember { mutableStateOf(false) }
    var surfaceSize by remember { mutableStateOf(IntSize.Zero) }
    var surfaceOrigin by remember { mutableStateOf(Offset.Zero) }
    val currentTool by rememberUpdatedState(tool)
    val currentOnStart by rememberUpdatedState(onStart)
    val currentOnCommit by rememberUpdatedState(onCommit)
    val penOnly by rememberUpdatedState(LocalPenOnlyDrawing.current || passFingers)
    // This window's own hover, read outside the draw lambda: two windows do not share one.
    val pencilHover = LocalPencilHover.current

    LaunchedEffect(tool) {
        livePoints.clear()
        liveErasing = false
    }

    fun norm(pos: Offset, stylus: Boolean, rawPressure: Float): InkSample {
        val w = surfaceSize.width.coerceAtLeast(1).toFloat()
        val h = surfaceSize.height.coerceAtLeast(1).toFloat()
        val pressure = if (stylus && rawPressure > 0f) normalizeInkPressure(rawPressure, 1f) else null
        // UIKit gives a touch's lean and barrel roll only to the view that takes the touch, and a
        // view over this page would hide it; the notebook's strokes keep the fixed nib instead.
        return InkSample(
            (pos.x / w * READER_INK_WIDTH).coerceIn(0f, READER_INK_WIDTH.toFloat()),
            (pos.y / h * READER_INK_HEIGHT).coerceIn(0f, READER_INK_HEIGHT.toFloat()),
            pressure, null, null, null,
        )
    }

    // Pure Compose pointer input avoids UIKitView's BlendMode.Clear cutout, keeping the
    // Compose paper template and committed strokes underneath visible while drawing.
    Canvas(
        Modifier
            .fillMaxSize()
            .onSizeChanged { surfaceSize = it }
            .onGloballyPositioned { surfaceOrigin = it.positionInRoot() }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val stylus = down.type == PointerType.Stylus || down.type == PointerType.Eraser
                    if (stylus) PencilUse.seen = true
                    if (!stylus && penOnly) return@awaitEachGesture
                    down.consume()
                    val activeId = down.id
                    val erasing = currentTool == "eraser" || down.type == PointerType.Eraser
                    liveErasing = erasing
                    currentOnStart()
                    livePoints.clear()
                    livePoints.add(norm(down.position, stylus, down.pressure))
                    var cancelled = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == activeId }
                            if (change == null) {
                                cancelled = true
                                break
                            }
                            if (!change.pressed) {
                                if (change.isConsumed) {
                                    cancelled = true
                                } else {
                                    change.historical.forEach { sample ->
                                        livePoints.add(norm(sample.position, stylus, change.pressure))
                                    }
                                    livePoints.add(norm(change.position, stylus, change.pressure))
                                    change.consume()
                                }
                                break
                            }
                            if (change.positionChanged()) {
                                change.historical.forEach { sample ->
                                    livePoints.add(norm(sample.position, stylus, change.pressure))
                                }
                                livePoints.add(norm(change.position, stylus, change.pressure))
                            }
                            change.consume()
                        }
                        if (!cancelled && livePoints.isNotEmpty()) {
                            currentOnCommit(livePoints.toList(), erasing)
                        }
                    } finally {
                        livePoints.clear()
                        liveErasing = false
                    }
                }
            },
    ) {
        // A mark the width and colour of the pen shows where a hovering Pencil will write.
        val hover = pencilHover?.hover
        if (hover != null && livePoints.isEmpty() && currentTool != "eraser") {
            val at = hover.position - surfaceOrigin
            if (at.x >= 0f && at.y >= 0f && at.x <= size.width && at.y <= size.height) {
                drawPencilHover(hover.copy(position = at), tool, widthDp.dp.toPx().coerceAtLeast(2.dp.toPx()), color)
            }
        }
        if (livePoints.isEmpty()) return@Canvas
        val erasing = liveErasing || tool == "eraser"
        if (erasing) {
            if (livePoints.size > 1) {
                val pts = livePoints.map {
                    Offset(it.x / READER_INK_WIDTH * size.width, it.y / READER_INK_HEIGHT * size.height)
                }
                val path = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    for (idx in 1 until pts.size) {
                        val prev = pts[idx - 1]
                        val cur = pts[idx]
                        quadraticTo(prev.x, prev.y, (prev.x + cur.x) / 2f, (prev.y + cur.y) / 2f)
                    }
                    lineTo(pts.last().x, pts.last().y)
                }
                drawPath(
                    path,
                    if (dark) Color(0x80F2EFE9) else Color(0x801E1D1B),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
            return@Canvas
        }
        // A marker asked for in less ink lies on a dark page: it is laid over the page and does not darken it.
        val overDark = tool == "marker" && color.alpha < CommonSoftwareInk.MARKER_NIGHT_ALPHA
        val drawColor = color.copy(alpha = if (overDark) color.alpha else inkStrokeOpacity(tool, widthDp))
        val multiplyStroke = !overDark && !isWhiteInkColor(color) && inkMultipliesOntoPage(tool)
        val strokeWidthPx = widthDp.dp.toPx().coerceAtLeast(1f)
        if (livePoints.size == 1) {
            val pt = livePoints[0]
            drawCircle(
                drawColor,
                strokeWidthPx / 2f,
                Offset(pt.x / READER_INK_WIDTH * size.width, pt.y / READER_INK_HEIGHT * size.height),
                blendMode = if (multiplyStroke) BlendMode.Multiply else BlendMode.SrcOver,
            )
            return@Canvas
        }
        if (CommonSoftwareInk.draws(tool)) {
            val packed = FloatArray(livePoints.size * CommonSoftwareInk.SAMPLE_STRIDE)
            livePoints.forEachIndexed { index, sample ->
                val at = index * CommonSoftwareInk.SAMPLE_STRIDE
                packed[at] = sample.x / READER_INK_WIDTH * size.width
                packed[at + 1] = sample.y / READER_INK_HEIGHT * size.height
                packed[at + 2] = sample.pressure ?: -1f
                packed[at + 3] = sample.tiltX?.toFloat() ?: Float.NaN
                packed[at + 4] = sample.tiltY?.toFloat() ?: Float.NaN
            }
            val rolls = FloatArray(livePoints.size) { livePoints[it].roll?.toFloat() ?: Float.NaN }
            val engineColor = if (tool == "pencil" || tool == "charcoal") color else drawColor
            if (CommonSoftwareInk.draw(this, tool, packed, strokeWidthPx, engineColor, multiply = multiplyStroke, rolls = rolls)) return@Canvas
        }
        val pts = livePoints.map {
            Offset(it.x / READER_INK_WIDTH * size.width, it.y / READER_INK_HEIGHT * size.height)
        }
        val path = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            for (idx in 1 until pts.size) {
                val prev = pts[idx - 1]
                val cur = pts[idx]
                quadraticTo(prev.x, prev.y, (prev.x + cur.x) / 2f, (prev.y + cur.y) / 2f)
            }
            lineTo(pts.last().x, pts.last().y)
        }
        drawPath(
            path,
            drawColor,
            style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
            blendMode = if (multiplyStroke) BlendMode.Multiply else BlendMode.SrcOver,
        )
    }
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
) -> Unit = remember(dark) {
    { kind, color, width, samples, colorScreen, sheetWidth, sheetHeight, dash ->
        drawNotebookStroke(kind, color, width, samples, colorScreen, sheetWidth, sheetHeight, dash, dark = dark, mono = highlightsInGrey)
    }
}
