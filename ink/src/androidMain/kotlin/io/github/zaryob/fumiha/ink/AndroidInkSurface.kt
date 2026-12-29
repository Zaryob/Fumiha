package io.github.zaryob.fumiha.ink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.ink.brush.Brush
import androidx.ink.brush.InputToolType
import androidx.ink.brush.StockBrushes
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.ImmutableStrokeInputBatch
import androidx.ink.strokes.InProgressStroke
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.StrokeInput
import io.github.zaryob.fumiha.ink.InkSample
import io.github.zaryob.fumiha.ink.usesPressureWidth
import io.github.zaryob.fumiha.ink.InkProjection
import io.github.zaryob.fumiha.ink.READER_INK_HEIGHT
import io.github.zaryob.fumiha.ink.READER_INK_WIDTH
import io.github.zaryob.fumiha.ink.inkPaperExit
import io.github.zaryob.fumiha.ink.isOnInkPaper

/**
 * Draw the live Jetpack Ink stroke on the sheet's own canvas. A separate front buffer can
 * outlive a page or pen switch. Commit the real samples synchronously when the pen lifts.
 */
@Composable
fun AndroidInkSurface(
    tool: String,
    color: Color,
    widthDp: Float,
    projection: InkProjection? = null,
    penOnly: Boolean = LocalPenOnlyDrawing.current,
    /** The device's pen engine reads the stylus itself: its touches are held here and draw nothing. */
    fingerOnly: Boolean = false,
    /** Only a stylus writes, and a finger's touch goes to whatever lies under this surface. */
    passFingers: Boolean = false,
    /** The paper is dark, and the line the eraser leaves while it moves is a light one. */
    dark: Boolean = false,
    onFingerTap: ((Offset) -> Unit)? = null,
    onStart: () -> Unit = {},
    onStroke: (samples: List<InkSample>, erasing: Boolean) -> Unit,
) {
    val widthPx = with(LocalDensity.current) { widthDp.dp.toPx().coerceAtLeast(0.5f) }
    val start by rememberUpdatedState(onStart)
    val commit by rememberUpdatedState(onStroke)
    val tap by rememberUpdatedState(onFingerTap)
    val repaint = LocalInkPreviewFrame.current
    val engine = LocalNativeStrokeRenderer.current
    key(tool, color, widthPx, projection, penOnly, dark, repaint) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                InkView(context, tool, color.toArgb(), widthPx, projection, penOnly, dark, repaint,
                    onStart = { start() }, onStroke = { samples, erasing -> commit(samples, erasing) })
            },
            update = {
                it.onFingerTap = tap
                it.fingerOnly = fingerOnly
                it.passFingers = passFingers
                it.engine = engine
            },
        )
    }
}

/** One writing pointer per sheet. Other fingers may rest on it without changing the stroke. */
@SuppressLint("ViewConstructor") // Created exclusively by AndroidView in Compose.
private class InkView(
    context: Context,
    private val tool: String,
    color: Int,
    private val widthPx: Float,
    private val projection: InkProjection?,
    private val penOnly: Boolean,
    dark: Boolean,
    private val repaint: InkPreviewFrame?,
    private val onStart: () -> Unit,
    private val onStroke: (List<InkSample>, Boolean) -> Unit,
) : View(context) {
    var onFingerTap: ((Offset) -> Unit)? = null
    var fingerOnly = false
    var passFingers = false
    /** The device's own pens, which draw the stroke once it is kept: drawn while written too, it does not change. */
    var engine: NativeStrokeRenderer? = null
    private val pressurePen = usesPressureWidth(tool)
    private val inkColor = color
    // The tips the app draws itself, drawn while written exactly as they will be kept.
    private val software = SoftwareInk.draws(tool)
    private val brush = Brush.createWithColorIntArgb(
        if (pressurePen) StockBrushes.pressurePen() else StockBrushes.marker(), color, widthPx, 0.1f,
    )
    private val eraser = Brush.createWithColorIntArgb(
        StockBrushes.marker(), (if (dark) 0x80F2EFE9 else 0x801E1D1B).toInt(), 2f * resources.displayMetrics.density, 0.1f,
    )
    private val renderer = CanvasStrokeRenderer.create()
    private val identity = Matrix()
    private val stroke = InProgressStroke()
    private val batch = MutableStrokeInputBatch()
    private val samples = ArrayList<InkSample>()
    private val location = IntArray(2)
    private val dirty = Rect()
    private var paper = InkProjection(0f, 0f, 0f, 0f)
    private var pointer = -1
    private var type = InputToolType.UNKNOWN
    private var origin = Offset.Zero
    private var downTime = 0L
    private var elapsed = 0L
    private var moved = false
    private var drawing = false
    private var erasing = false
    private var leftPaper = false
    /** Another finger joined the one that draws: a pinch, or a hand set down. */
    private var joined = false
    /** The widest the touch has been, in pixels; 0 where the screen does not tell. */
    private var contact = 0f

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        cancel()
        paper = projection ?: InkProjection(0f, 0f, w.toFloat(), h.toFloat())
    }

    override fun onDetachedFromWindow() {
        cancel()
        super.onDetachedFromWindow()
    }

    private fun cancel() {
        pointer = -1
        samples.clear()
        batch.clear()
        dirty.setEmpty()
        if (drawing) {
            drawing = false
            stroke.finishInput()
            repaint?.onPreview(null)
            invalidate()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val index = event.actionIndex
        if (action == MotionEvent.ACTION_CANCEL || paper.width <= 0 || paper.height <= 0) {
            endTakenAway()
            return true
        }
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            val source = event.getToolType(index)
            val stylus = source == MotionEvent.TOOL_TYPE_STYLUS || source == MotionEvent.TOOL_TYPE_ERASER
            if (action == MotionEvent.ACTION_POINTER_DOWN && !stylus) joined = true
            if (stylus && fingerOnly) return true
            if (!stylus && passFingers && action == MotionEvent.ACTION_DOWN) return false
            if (action == MotionEvent.ACTION_POINTER_DOWN && (!stylus || (drawing && type == InputToolType.STYLUS))) return true
            cancel()
            if (!stylus && penOnly && onFingerTap == null) return true
            parent.requestDisallowInterceptTouchEvent(true)
            requestUnbufferedDispatch(event)
            pointer = event.getPointerId(index)
            type = when {
                stylus -> InputToolType.STYLUS
                source == MotionEvent.TOOL_TYPE_MOUSE -> InputToolType.MOUSE
                else -> InputToolType.TOUCH
            }
            erasing = tool == "eraser" || source == MotionEvent.TOOL_TYPE_ERASER
            origin = Offset(event.getX(index), event.getY(index))
            downTime = event.eventTime
            elapsed = 0L
            moved = false
            leftPaper = false
            joined = false
            contact = event.getTouchMajor(index)
            record(origin.x, origin.y, event.getPressure(index), downTime, inkTilt(tool, event, index))
            if (samples.isNotEmpty() && (stylus || onFingerTap == null)) begin()
            return true
        }
        val i = event.findPointerIndex(pointer)
        if (i < 0) return true
        val up = action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP
        if (up && index != i) return true
        contact = maxOf(contact, event.getTouchMajor(i))
        if (up && event.flags and MotionEvent.FLAG_CANCELED != 0) {
            endTakenAway()
            return true
        }
        val at = Offset(event.getX(i), event.getY(i))
        if (!moved && (at - origin).getDistance() > 12f) {
            moved = true
            if (!drawing && !penOnly && samples.isNotEmpty()) begin()
        }
        if (drawing) {
            for (h in 0 until event.historySize) {
                record(event.getHistoricalX(i, h), event.getHistoricalY(i, h),
                    event.getHistoricalPressure(i, h), event.getHistoricalEventTime(h), inkTilt(tool, event, i, h))
            }
            record(at.x, at.y, event.getPressure(i), event.eventTime, inkTilt(tool, event, i))
            invalidate()
        }
        if (up) {
            if (drawing) {
                onStroke(samples.toList(), erasing)
            } else if (!moved && type != InputToolType.STYLUS && onFingerTap != null) {
                origin = at
                performClick()
            }
            cancel()
        }
        return true
    }

    /**
     * The system took the touch away. It does so to a finger the moment the pen comes near, so a
     * line drawn just before the pen is kept; a hand that was only resting leaves nothing.
     */
    private fun endTakenAway() {
        val density = resources.displayMetrics.density
        if (drawing && type == InputToolType.TOUCH && !joined && paper.width > 0 && paper.height > 0 &&
            isDrawnLine(samples, paper.width / density, paper.height / density, contact / density)
        ) onStroke(samples.toList(), erasing)
        cancel()
    }

    override fun performClick(): Boolean {
        val handled = super.performClick()
        val tap = onFingerTap ?: return handled
        tap(if (pointer < 0) Offset(width / 2f, height / 2f) else origin)
        return true
    }

    private fun begin() {
        drawing = true
        stroke.start(if (erasing) eraser else brush)
        onStart()
        invalidate()
    }

    private fun record(x: Float, y: Float, rawPressure: Float, time: Long, tilt: Pair<Int, Int>? = null) {
        if (leftPaper || !x.isFinite() || !y.isFinite()) return
        var px = (x - paper.left) / paper.width * READER_INK_WIDTH
        var py = (y - paper.top) / paper.height * READER_INK_HEIGHT
        val last = samples.lastOrNull()
        if (!isOnInkPaper(px, py)) {
            leftPaper = true
            if (last == null) return
            val edge = inkPaperExit(last.x, last.y, px, py)
            px = edge.first
            py = edge.second
        }
        if (last != null && last.x == px && last.y == py) return
        val stylus = type == InputToolType.STYLUS
        val usePressure = inkKeepsPressure(tool, stylus, erasing)
        val pressure = inkPressure(tool, rawPressure, stylus, erasing, last?.pressure)
        samples.add(InkSample(px, py, pressure, tilt?.first, tilt?.second))
        val sx = if (leftPaper) paper.left + px / READER_INK_WIDTH * paper.width else x
        val sy = if (leftPaper) paper.top + py / READER_INK_HEIGHT * paper.height else y
        elapsed = maxOf(elapsed, time - downTime)
        // Ink requires a consistent pressure channel even when the first stylus event reports zero.
        batch.add(type, sx, sy, elapsed, pressure = if (usePressure) pressure ?: 0.5f else StrokeInput.NO_PRESSURE)
        if (repaint != null) dirty.union(sx.toInt(), sy.toInt(), sx.toInt() + 1, sy.toInt() + 1)
    }

    private fun drawKept(canvas: Canvas): Boolean {
        val packed = FloatArray(samples.size * NATIVE_SAMPLE_STRIDE)
        samples.forEachIndexed { index, sample ->
            val at = index * NATIVE_SAMPLE_STRIDE
            packed[at] = paper.left + sample.x / READER_INK_WIDTH * paper.width
            packed[at + 1] = paper.top + sample.y / READER_INK_HEIGHT * paper.height
            packed[at + 2] = sample.pressure ?: -1f
            packed[at + 3] = sample.tiltX?.toFloat() ?: Float.NaN
            packed[at + 4] = sample.tiltY?.toFloat() ?: Float.NaN
        }
        // The marker's engine makes a picture of every stroke it is given, too much for each frame.
        val color = if (recordsInkTilt(tool)) inkColor or 0xFF000000.toInt() else inkColor
        if (tool != "marker" && engine?.draw(canvas, tool, packed, widthPx, color) == true) return true
        if (!software) return false
        SoftwareInk.draw(canvas, tool, packed, widthPx, inkColor)
        return true
    }

    override fun onDraw(canvas: Canvas) {
        if (!drawing) return
        if (!batch.isEmpty()) {
            stroke.enqueueInputs(batch, ImmutableStrokeInputBatch.EMPTY)
            batch.clear()
            stroke.updateShape(elapsed)
        }
        canvas.save()
        canvas.clipRect(paper.left, paper.top, paper.left + paper.width, paper.top + paper.height)
        if (erasing || samples.size < 2 || !drawKept(canvas)) renderer.draw(canvas, stroke, identity)
        canvas.restore()
        if (repaint != null && !dirty.isEmpty) {
            getLocationInWindow(location)
            // A slanted nib reaches out to twice the pen's width.
            val margin = (if (software || engine != null) widthPx * 2f else widthPx).toInt() + 2
            dirty.inset(-margin, -margin)
            dirty.offset(location[0], location[1])
            repaint.onPreview(dirty)
            dirty.setEmpty()
        }
    }
}
