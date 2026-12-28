package io.github.zaryob.fumiha.boox

import android.view.SurfaceHolder
import android.view.SurfaceView
import com.onyx.android.sdk.data.note.TouchPoint
import com.onyx.android.sdk.pen.RawInputCallback
import com.onyx.android.sdk.pen.TouchHelper
import com.onyx.android.sdk.pen.data.TouchPointList
import io.github.zaryob.fumiha.state.InkProjection
import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.state.READER_INK_HEIGHT
import io.github.zaryob.fumiha.state.READER_INK_WIDTH
import io.github.zaryob.fumiha.engine.normalizeInkPressure
import io.github.zaryob.fumiha.engine.recordsInkPressure
import io.github.zaryob.fumiha.engine.recordsInkTilt
import io.github.zaryob.fumiha.reader.NativeInkPreview
import kotlin.math.roundToInt

/** Pen tools supported by the BOOX floating stylus bar and TouchHelper raw drawing engine. */
enum class OnyxPenTool(val toolId: String) {
    FOUNTAIN("fountain"),
    BALLPOINT("ballpoint"),
    PENCIL("pencil"),
    BRUSH("brush"),
    MARKER("marker"),
    CHARCOAL("charcoal"),
    CALLIGRAPHY("calligraphy"),
    CALLIGRAPHY_LEFT("calligraphyLeft"),
    UNDERLINE("underline"),
    STRIKE("strike"),
    SHAPES("shapes"),
    LASSO("lasso"),
    ERASER("eraser");

    val usesRawPreview: Boolean
        get() = when (this) {
            // The firmware paints the eraser's track too; the ink goes when the pen lifts. The
            // lasso's loop is its dashed line as well: drawn by the app it stuttered, a refresh at a time.
            FOUNTAIN, BALLPOINT, PENCIL, BRUSH, MARKER, CHARCOAL, CALLIGRAPHY, CALLIGRAPHY_LEFT, ERASER, LASSO -> true
            UNDERLINE, STRIKE, SHAPES -> false
        }

    companion object {
        fun fromToolId(id: String): OnyxPenTool = when (id) {
            "pen", "fountain" -> FOUNTAIN
            else -> entries.firstOrNull { it.toolId == id } ?: FOUNTAIN
        }
    }
}

/**
 * The firmware only paints a stroke live for the styles its pen engine knows. The plain pencil
 * style is not one of them: with it the stroke stayed invisible until the page was repainted. The
 * ballpoint therefore uses the engine's fast pen, the pencil its fine charcoal, held narrow by
 * [penStrokeParams], and the charcoal the coarse grained one.
 */
internal fun OnyxPenTool.toTouchHelperStyle(): Int = when (this) {
    OnyxPenTool.FOUNTAIN,
    OnyxPenTool.BALLPOINT -> TouchHelper.STROKE_STYLE_FOUNTAIN
    OnyxPenTool.PENCIL -> TouchHelper.STROKE_STYLE_CHARCOAL
    OnyxPenTool.BRUSH -> TouchHelper.STROKE_STYLE_NEO_BRUSH
    OnyxPenTool.MARKER -> TouchHelper.STROKE_STYLE_MARKER
    OnyxPenTool.CHARCOAL -> TouchHelper.STROKE_STYLE_CHARCOAL_V2
    OnyxPenTool.CALLIGRAPHY,
    OnyxPenTool.CALLIGRAPHY_LEFT -> TouchHelper.STROKE_STYLE_SQUARE_PEN
    OnyxPenTool.UNDERLINE,
    OnyxPenTool.STRIKE,
    OnyxPenTool.SHAPES,
    OnyxPenTool.LASSO -> TouchHelper.STROKE_STYLE_DASH
    OnyxPenTool.ERASER -> ERASER_TRACK_STYLE
}

/**
 * The square calligraphy nib, as the device's own reader sets it up: a flat nib whose width over
 * its thickness grows with the pen's width up to 10. The engine turns the angle it is given a
 * quarter turn further. Held for the right hand the nib lies at -135 degrees, so a stroke down and
 * to the right comes out thick and one up and to the right thin; the left hand's nib, at -45, the
 * other way round.
 */
internal fun calligraphyNibRatio(widthPx: Float): Float = (widthPx / CALLIGRAPHY_PX_PER_RATIO).coerceIn(1f, 10f)

internal fun calligraphyParamAngle(tool: String): Float = if (tool == "calligraphyLeft") 45f else -45f

/** The nib angle the device's pen engine draws with while the pen moves. */
internal fun calligraphyNibAngle(tool: String): Float = calligraphyParamAngle(tool) - 90f

/**
 * The nib angle for redrawing a saved stroke in the app. The engine measures its angle on the
 * panel, which lies mirrored against the app's canvas, so the same number turned the nib the other
 * way: the thick parts of a stroke came out thin and the thin ones thick once the pen lifted.
 */
internal fun calligraphyRedrawAngle(tool: String): Float = -calligraphyNibAngle(tool)

/**
 * The square nib's width for a redraw. The device's pen engine builds the square pen twice as wide
 * as the width it is given (it logs 64.7 px for 32.3), so a stroke redrawn at the given width came
 * out half as thick once the pen lifted.
 */
internal fun calligraphyRedrawWidth(widthPx: Float): Float = widthPx * 2f

internal fun isCalligraphyTool(tool: String): Boolean = tool == "calligraphy" || tool == "calligraphyLeft"

/** How much the firmware's fountain pen follows the hand, and how much it smooths, as it comes. */
internal val FOUNTAIN_PARAMS = 0.3f to 0.2f

/** How much the firmware's charcoals follow the pressure, and how far they widen as the pen leans. */
internal val CHARCOAL_PARAMS = 1f to 3f

/** The pencil widens a little as the pen leans, where the charcoal spreads into a broad band. */
internal const val PENCIL_TILT_SCALE = 1f

/** The settings the firmware's pen of [style] comes with, for the styles this app changes. */
internal fun firmwarePenParams(style: Int): Pair<Float, Float>? = when (style) {
    TouchHelper.STROKE_STYLE_FOUNTAIN -> FOUNTAIN_PARAMS
    TouchHelper.STROKE_STYLE_CHARCOAL -> CHARCOAL_PARAMS
    else -> null
}

/**
 * What the firmware's pen for [tool] is told beyond its style and width; null leaves it as it
 * comes. The ballpoint is written with the fountain pen's engine, which would thin and swell it
 * with the hand like a fountain pen: told not to follow the pressure, it draws one even line.
 */
internal fun penStrokeParams(tool: String, widthPx: Float): Pair<Float, Float>? = when {
    isCalligraphyTool(tool) -> calligraphyNibRatio(widthPx) to calligraphyParamAngle(tool)
    tool == "ballpoint" -> 0f to FOUNTAIN_PARAMS.second
    tool == "pencil" -> CHARCOAL_PARAMS.first to PENCIL_TILT_SCALE
    else -> null
}

// The device's reader gives a 0.5 mm nib a width of 31.8 px and a ratio of 5.9.
private const val CALLIGRAPHY_PX_PER_RATIO = 5.383f

/**
 * The eraser's track as the firmware's own reader asks for it: a wide soft band over what the
 * stroke eraser will take, and a dashed line round the area the area eraser will clear.
 */
internal const val ERASER_TRACK_STYLE = 8
internal fun eraserTrackStyle(mode: String): Int =
    if (mode == "area") TouchHelper.STROKE_STYLE_DASH else ERASER_TRACK_STYLE

internal fun eraserTrackParams(style: Int, widthPx: Float): FloatArray =
    if (style == TouchHelper.STROKE_STYLE_DASH) floatArrayOf(5f) else floatArrayOf(widthPx, 0.5f, 0.1f)

fun computeOnyxStrokeWidthPx(tool: String, widthDp: Float, density: Float): Float =
    (widthDp * density).coerceIn(1f, 96f)

internal fun computeStylusLimitAndExcludes(
    surfaceBounds: BooxRect,
    floatingOverlays: List<BooxRect>,
    documentBounds: BooxRect = surfaceBounds,
): Pair<BooxRect, List<BooxRect>> {
    val limit = documentBounds.clipTo(surfaceBounds) ?: return BooxRect(0, 0, 0, 0) to emptyList()
    val excludes = floatingOverlays.mapNotNull { it.clipTo(limit) }.distinct()
    return limit to excludes
}

/**
 * The pen engine's areas for a book and a notebook in view together: every page it may write on,
 * and the bars, menus and panels it must leave for the app, each taken from the page it lies on.
 * With one page this is exactly [computeStylusLimitAndExcludes] as it always was.
 */
internal fun computeStylusLimitsAndExcludes(
    surfaceBounds: BooxRect,
    floatingOverlays: List<BooxRect>,
    documentBounds: List<BooxRect>,
): Pair<List<BooxRect>, List<BooxRect>> {
    val parts = documentBounds.map { computeStylusLimitAndExcludes(surfaceBounds, floatingOverlays, it) }
    val limits = parts.map { it.first }.filter { it.isValid }.distinct()
    if (limits.isEmpty()) return emptyList<BooxRect>() to emptyList()
    return limits to parts.flatMap { it.second }.distinct()
}

/** The smallest rectangle holding all of [rects], for one area the firmware takes at a time. */
internal fun unionOf(rects: List<BooxRect>): BooxRect? = rects.reduceOrNull { a, b ->
    BooxRect(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom))
}

internal fun BooxRect.holds(x: Float, y: Float): Boolean = x >= left && x <= right && y >= top && y <= bottom

/**
 * The surface a stroke belongs to, from its first point. One surface in view takes every stroke,
 * exactly as it did alone; with more, the first point decides, and a point on neither belongs to
 * none. A stroke is then clipped to its surface and never reaches into the other.
 */
internal fun targetForFirstPoint(targets: List<OnyxPenTarget>, x: Float, y: Float): OnyxPenTarget? {
    if (targets.size == 1) return targets[0]
    if (!x.isFinite() || !y.isFinite()) return null
    return targets.firstOrNull { it.bounds.holds(x, y) }
}

/** Whether a raw point may still be part of a stroke begun on this surface. */
internal fun OnyxPenTarget.takesRawPoint(x: Float, y: Float, clip: Boolean): Boolean = !clip || bounds.holds(x, y)

internal fun projectOnyxSample(
    x: Float, y: Float, pressure: Float?, page: InkProjection, tilt: Pair<Int, Int>? = null,
): InkSample =
    InkSample(
        ((x - page.left) / page.width).coerceIn(0f, 1f) * READER_INK_WIDTH,
        ((y - page.top) / page.height).coerceIn(0f, 1f) * READER_INK_HEIGHT,
        pressure,
        tilt?.first,
        tilt?.second,
    )

data class OnyxPenTarget(
    val book: Int,
    val page: Int,
    val projection: InkProjection,
    val bounds: BooxRect,
    val tool: String,
    val shape: String,
    val color: String,
    val colorArgb: Int,
    val widthDp: Float,
    val widthPx: Float,
    val palmLock: Boolean,
    /**
     * The page stands beside the book being read: another page of that book, or a page of a second
     * book. Its strokes are saved with [book] under [page] like any page's, but through the side
     * page's own way in, since it is not the page the reader's position is on.
     */
    val side: Boolean = false,
)

/** The area the book's own page is drawn in, as the reader registers it. */
const val BOOK_PAGE_AREA = "inkViewport"

/** The pane of whatever stands beside the book: the notebook, a page of a book or the translation. */
const val SIDE_PANE_AREA = "splitPane"

/** The area a page of a book beside the book is drawn in, inside that pane. */
const val SIDE_PAGE_AREA = "sideInkViewport"

/**
 * The areas the pen engine must leave to the app, out of everything the reader has registered:
 * all of them except the pages the pen writes on. The book's own page is never one of them. The
 * pane beside the book is left to the app, and so cannot be written on, unless what stands in it
 * takes ink: the notebook ([notebookWritable]) or a page of a book ([sidePageWritable]). A
 * translation beside the book takes none, so its pane stays with the app.
 */
fun penExcludedAreas(
    overlays: Map<String, BooxRect>,
    sidePageWritable: Boolean = false,
    notebookWritable: Boolean = false,
): List<BooxRect> = overlays.filterKeys { name ->
    when (name) {
        BOOK_PAGE_AREA -> false
        SIDE_PANE_AREA -> !(sidePageWritable || notebookWritable)
        SIDE_PAGE_AREA -> !sidePageWritable
        else -> true
    }
}.values.toList()

/** The number the pen engine knows a notebook's sheet by: the notebook on screen. */
const val NOTEBOOK_PEN_TARGET = -1

/** The same for the second of two notebooks side by side; a stroke on it is that notebook's alone. */
const val NOTEBOOK_BESIDE_PEN_TARGET = -3

/**
 * A notebook's sheet as the pen engine's target: [sheet] is where the sheet lies on screen, which
 * is both the area written on and the measure its strokes are kept in. Two notebooks side by side
 * are two targets, [NOTEBOOK_PEN_TARGET] and [NOTEBOOK_BESIDE_PEN_TARGET], each with its own sheet.
 */
fun notebookSheetTarget(
    number: Int, page: Int, sheet: BooxRect, tool: String, shape: String, color: String, colorArgb: Int, widthDp: Float, widthPx: Float,
): OnyxPenTarget = OnyxPenTarget(
    number, page,
    InkProjection(sheet.left.toFloat(), sheet.top.toFloat(), (sheet.right - sheet.left).toFloat(), (sheet.bottom - sheet.top).toFloat()),
    sheet, tool, shape, color, colorArgb, widthDp, widthPx, false,
)

/**
 * The areas the pen engine leaves to the app while a notebook is alone on screen and its sheet is
 * written on: the round pen button, the bar it opens and that bar's panel. Nothing else lies over
 * the sheet then: the status line stands under it, and while the notebook's menu is open the sheet
 * is not written on at all. What the reader registered for a book's page under the notebook is
 * not on screen and is left out.
 */
fun notebookAloneExcludedAreas(overlays: Map<String, BooxRect>): List<BooxRect> =
    overlays.filterKeys { it in NOTEBOOK_ALONE_AREAS }.values.toList()

private val NOTEBOOK_ALONE_AREAS = setOf("notePenBar", "penPanel", "penButton", "notebookMenu", "notebookTopBar", "splitTabs")

/**
 * A page's paper as the screen sees it. [paper] is measured inside the page's own [area], which
 * is where the reader draws and writes it; the pen engine works in the screen's measures. For a
 * page whose area begins at the screen's corner the two are the same.
 */
fun paperOnScreen(paper: InkProjection, area: BooxRect): InkProjection =
    InkProjection(paper.left + area.left, paper.top + area.top, paper.width, paper.height)

/** The part of a page's paper, given in the screen's measures, that lies inside the page's own [area]. */
fun paperBounds(paper: InkProjection, area: BooxRect): BooxRect? = BooxRect(
    paper.left.roundToInt(), paper.top.roundToInt(),
    (paper.left + paper.width).roundToInt(), (paper.top + paper.height).roundToInt(),
).clipTo(area)

internal interface PenCallbacks {
    fun onBeginRawDrawing(shortcutDrawing: Boolean, point: InkSample? = null)
    fun onRawDrawingTouchPointMove(point: InkSample) = Unit
    fun onEndRawDrawing(outLimitRegion: Boolean)
    fun onRawDrawingTouchPointListReceived(points: List<InkSample>, isErasing: Boolean)
    fun onBeginRawErasing(shortcutErasing: Boolean)
    fun onEndRawErasing(outLimitRegion: Boolean)
    fun onRawErasingTouchPointListReceived(points: List<InkSample>)
}

internal interface PenSessionOps {
    fun uptimeMillis(): Long
    fun isSurfaceReady(): Boolean
    fun surfaceSize(): Pair<Int, Int>
    fun surfaceScreenOrigin(): Pair<Int, Int>
    fun isRawDrawingCreated(): Boolean
    fun isRawDrawingInputEnabled(): Boolean
    fun openRawDrawing()
    fun closeRawDrawing()
    fun setLimitRect(limit: BooxRect, excludes: List<BooxRect>)
    /**
     * The areas the engine may write on, all at once. The SDK takes a list of limit rectangles,
     * so a book and a notebook beside it are two areas of one input. One area still goes through
     * [setLimitRect], with the same call as before.
     */
    fun setLimitRects(limits: List<BooxRect>, excludes: List<BooxRect>) {
        setLimitRect(limits.first(), excludes)
    }
    fun setRawDrawingEnabled(enabled: Boolean)
    fun setRawDrawingRenderEnabled(enabled: Boolean)
    fun enableFingerTouch(enabled: Boolean)
    fun setPenUpRefreshEnabled(enabled: Boolean)
    fun enableSideBtnErase(enabled: Boolean)
    fun setStrokeStyle(style: Int)
    fun setStrokeWidth(widthPx: Float)
    fun setStrokeColor(colorArgb: Int)
    /** Extra settings for the brush, such as the calligraphy nib; null for a pen that has none. */
    fun setStrokeParams(style: Int, params: Pair<Float, Float>?) = Unit
    fun enableUiPost()
    fun disableUiPost()
    fun hardwareInkDebugSummary(): String = ""
    fun invalidatePanel()
    fun refreshPanel()
    fun applyPalmLock(canvasScreenBounds: BooxRect, excludes: List<BooxRect>): Boolean
    fun releasePalmLock()
    fun postDelayed(token: Any, delayMs: Long, block: () -> Unit)
    fun cancelPosted(token: Any)
    fun logInfo(message: String)
    /** One line per stroke for the owner's hand on a device; the session logs it only in a debug build. */
    fun logPenStroke(message: String) = Unit
}

internal class OnyxPenController(
    private val ops: PenSessionOps,
    private val onStroke: (OnyxPenTarget, List<InkSample>, Boolean) -> Unit,
    private val onAvailabilityChanged: (Boolean) -> Unit,
    private val onLivePreview: (NativeInkPreview?) -> Unit = {},
    private val useHardwareInkPreview: Boolean = true,
    /**
     * Told when the pen touches down. A change to the screen made then is held back from the engine
     * until the pen lifts, since taking the engine off mid-stroke would cut the line.
     */
    private val onPenDown: (() -> Unit)? = null,
    /** The same touch, with the surface it fell on: a book and a notebook beside it share one pen. */
    private val onPenDownTarget: ((OnyxPenTarget) -> Unit)? = null,
) {
    private var syncAfterStroke = false
    private var attached = false
    private var foreground = false
    private var overlays = emptyList<BooxRect>()
    private var available = false
    private var appliedPalmRegion: Pair<BooxRect, List<BooxRect>>? = null
    private var appliedStyle: Triple<String, Float, Int>? = null
    private var appliedRegion: Pair<List<BooxRect>, List<BooxRect>>? = null
    private var uiKey: Any? = null
    private var appliedUiKey: Any? = null
    private var lastPausedChange: Any? = null
    private var resumeAt = 0L
    private var appliedInkRevision = 0
    /** Until when a change of the pen bar only folds it away, which the engine need not pause for. */
    private var foldExpectedUntil = 0L
    /** The surfaces the engine last wrote on, to notice one of them moving to another page. */
    private var appliedSheets: Set<Pair<Int, Int>>? = null
    private var repaintPending = false
    private var isDrawingActive = false
    private var inCommit = false
    private var quickFlushRequested = false
    private var hoveredAt = 0L
    private var rawRenderPausedForFlush = false
    private var debugLogged = false
    private var livePreviewTarget: OnyxPenTarget? = null
    private val livePreviewPoints = mutableListOf<InkSample>()
    private var livePreviewPosted = false
    private var strokeFirstPoint: InkSample? = null
    /** Where the stroke's first point fell on the screen, for the device log. */
    private var strokeFirstRaw: Pair<Float, Float>? = null
    private var strokeTargetForLog: OnyxPenTarget? = null
    private var strokeLogged = true

    /**
     * Every surface the one raw input belongs to, in view at once: the book's page and the
     * notebook's sheet. The first is the one whose brush the engine holds, as it holds only one.
     */
    @Volatile private var configuredTargets: List<OnyxPenTarget> = emptyList()
    @Volatile private var activeStroke: OnyxPenTarget? = null
    @Volatile private var inputEnabled = false

    val callbacks = object : PenCallbacks {
        override fun onBeginRawDrawing(shortcutDrawing: Boolean, point: InkSample?) =
            beginStrokeFor(configuredTargets.singleOrNull(), point, allowLivePreview = true)
        override fun onRawDrawingTouchPointMove(point: InkSample) = moveLivePreview(point)
        override fun onEndRawDrawing(outLimitRegion: Boolean) = endStroke()
        override fun onRawDrawingTouchPointListReceived(points: List<InkSample>, isErasing: Boolean) = commit(points, isErasing)
        override fun onBeginRawErasing(shortcutErasing: Boolean) =
            beginStrokeFor(configuredTargets.singleOrNull(), null, allowLivePreview = false)
        override fun onEndRawErasing(outLimitRegion: Boolean) = endStroke()
        override fun onRawErasingTouchPointListReceived(points: List<InkSample>) = commit(points, true)
    }

    private fun usesHardwarePreview(page: OnyxPenTarget): Boolean =
        useHardwareInkPreview && OnyxPenTool.fromToolId(page.tool).usesRawPreview

    /**
     * A stroke starts on the surface its first point fell on. A null [strokeTarget] means the point
     * fell on neither surface in view; the stroke is then no one's and nothing is saved.
     */
    internal fun beginStrokeFor(
        strokeTarget: OnyxPenTarget?,
        startPoint: InkSample?,
        allowLivePreview: Boolean,
        rawPoint: Pair<Float, Float>? = null,
    ) {
        // What the finger changed waits for the pen to lift: taken in now it would cost the pen's line.
        if (syncAfterFinger) syncAfterStroke = true
        syncAfterFinger = false
        endFinger()
        isDrawingActive = true
        strokeFirstPoint = startPoint
        strokeFirstRaw = rawPoint
        strokeTargetForLog = strokeTarget
        strokeLogged = false
        if (strokeTarget == null) {
            activeStroke = null
            clearLivePreview()
            return
        }
        ops.logInfo("down tool=${strokeTarget.tool} inputOn=$inputEnabled flushPaused=$rawRenderPausedForFlush")
        onPenDown?.invoke()
        onPenDownTarget?.invoke(strokeTarget)
        ops.cancelPosted(FLUSH_TOKEN)
        ops.cancelPosted(REARM_TOKEN)
        if (rawRenderPausedForFlush && usesHardwarePreview(strokeTarget)) {
            ops.setRawDrawingRenderEnabled(true)
            applyHardwareStyle(strokeTarget)
            rawRenderPausedForFlush = false
        }
        val captured = strokeTarget.takeIf { inputEnabled }
        activeStroke = captured
        clearLivePreview()
        if (allowLivePreview && captured != null && !usesHardwarePreview(captured) && captured.tool != "eraser") {
            livePreviewTarget = captured
            if (startPoint != null) {
                livePreviewPoints += startPoint
                emitLivePreview()
            }
        }
    }

    private fun moveLivePreview(point: InkSample) {
        val page = livePreviewTarget ?: return
        if (!inputEnabled) return
        val last = livePreviewPoints.lastOrNull()
        val thresholdSq = if (page.tool == "lasso") 64f else 9f
        if (last != null) {
            val dx = point.x - last.x
            val dy = point.y - last.y
            if (dx * dx + dy * dy < thresholdSq) return
        }
        val freehand = OnyxPenTool.fromToolId(page.tool).usesRawPreview
        if (freehand || page.tool == "lasso" || livePreviewPoints.isEmpty()) {
            livePreviewPoints += point
        } else {
            val anchor = livePreviewPoints.first()
            livePreviewPoints.clear()
            livePreviewPoints += anchor
            livePreviewPoints += point
        }
        // One preview per frame at most: the pen reports far more often than the screen can draw,
        // and a shape sent on every report queued updates the panel could not keep up with.
        if (!livePreviewPosted) {
            livePreviewPosted = true
            ops.postDelayed(PREVIEW_TOKEN, if (freehand) 16L else PREVIEW_SHAPE_FRAME_MS) {
                livePreviewPosted = false
                emitLivePreview()
            }
        }
    }

    private fun emitLivePreview() {
        val page = livePreviewTarget ?: return
        if (livePreviewPoints.isEmpty()) return
        onLivePreview(NativeInkPreview(page.tool, page.shape, page.widthDp, page.color, livePreviewPoints.toList()))
    }

    private fun clearLivePreview() {
        if (livePreviewTarget != null || livePreviewPoints.isNotEmpty()) {
            if (livePreviewPosted) {
                ops.cancelPosted(PREVIEW_TOKEN)
                livePreviewPosted = false
            }
            livePreviewTarget = null
            livePreviewPoints.clear()
            onLivePreview(null)
        }
    }

    private fun endStroke() {
        isDrawingActive = false
        // A stroke the engine ends without ever sending its points is logged too: it is one the
        // owner's hand made, and it is worth knowing it was not saved.
        if (!strokeLogged) logStroke(strokeTargetForLog ?: activeStroke, 0, saved = false, why = "no points")
        activeStroke = null
        clearLivePreview()
        resumeHeldSync()
    }

    /** Applies a change that arrived while the pen was down, now that it has lifted. */
    private fun resumeHeldSync() {
        if (!syncAfterStroke) return
        syncAfterStroke = false
        ops.postDelayed(HELD_SYNC_TOKEN, 0L) { sync() }
    }

    private fun commit(points: List<InkSample>, erasing: Boolean) {
        isDrawingActive = false
        clearLivePreview()
        val captured = activeStroke
        activeStroke = null
        if (captured == null) {
            logStroke(strokeTargetForLog, points.size, saved = false, why = if (strokeTargetForLog == null) "no target" else "input off")
            return
        }
        if (points.isEmpty()) {
            logStroke(captured, 0, saved = false, why = "empty")
            return
        }
        val current = configuredTargets
        // The stroke belongs to the surface it began on; a page turn or a closing notebook takes
        // that surface away, and the stroke is not written on whatever took its place.
        val stillInView = current.any { it.book == captured.book && it.page == captured.page }
        if (!attached || !foreground || !stillInView) {
            logStroke(captured, points.size, saved = false, why = if (!stillInView) "target gone" else "session off")
            return
        }
        val effectiveErasing = erasing || captured.tool == "eraser"
        ops.logInfo("stroke tool=${captured.tool} pts=${points.size} erasing=$effectiveErasing")
        logStroke(captured, points.size, saved = true, why = if (effectiveErasing) "erasing" else "")
        quickFlushRequested = false
        inCommit = true
        try {
            onStroke(captured, points, effectiveErasing)
        } finally {
            inCommit = false
        }
        val quickFlush = quickFlushRequested
        quickFlushRequested = false
        resumeHeldSync()
        if (effectiveErasing || quickFlush) {
            // The firmware's track stays until the page is handed back; a moment's wait lets the
            // app draw the page without the erased or converted ink first.
            if (usesHardwarePreview(captured)) scheduleIdleFlush(ERASER_FLUSH_DELAY_MS)
        } else {
            if (usesHardwarePreview(captured)) {
                val idleMs = when (OnyxPenTool.fromToolId(captured.tool)) {
                    OnyxPenTool.MARKER, OnyxPenTool.PENCIL, OnyxPenTool.CHARCOAL -> MARKER_FLUSH_IDLE_MS
                    // The dashed loop only marks the selection; the app draws its own box at once.
                    OnyxPenTool.LASSO -> ERASER_FLUSH_DELAY_MS
                    else -> PEN_FLUSH_IDLE_MS
                }
                scheduleIdleFlush(idleMs)
            } else {
                ops.enableUiPost()
                ops.invalidatePanel()
            }
        }
    }

    /** One line for the owner's hand on a device: which surface, where it began, and whether it was kept. */
    private fun logStroke(target: OnyxPenTarget?, points: Int, saved: Boolean, why: String) {
        val label = when {
            target == null -> "none"
            target.book < 0 -> "notebook page=${target.page}"
            target.side -> "side book=${target.book} page=${target.page}"
            else -> "book=${target.book} page=${target.page}"
        }
        val first = (strokeFirstRaw?.let { "(${it.first.roundToInt()},${it.second.roundToInt()})" }
            ?: strokeFirstPoint?.let { "(${it.x.roundToInt()},${it.y.roundToInt()})" }) ?: "none"
        ops.logPenStroke(
            "stroke target=$label first=$first points=$points saved=$saved" + if (why.isEmpty()) "" else " ($why)",
        )
        strokeFirstPoint = null
        strokeFirstRaw = null
        strokeLogged = true
    }

    /** Gives the engine one area as it always has, and a book with a notebook beside it both at once. */
    private fun applyLimits(region: Pair<List<BooxRect>, List<BooxRect>>) {
        val limits = region.first
        if (limits.size == 1) ops.setLimitRect(limits[0], region.second) else ops.setLimitRects(limits, region.second)
    }

    /** The pen is near the page, so a stroke is about to begin. */
    fun penHovered() {
        hoveredAt = ops.uptimeMillis()
        endFinger()
    }

    /** A finger writes on the page, or did a moment ago: the app draws and the engine waits. */
    private var fingerWriting = false
    private var syncAfterFinger = false

    /**
     * A finger came down to write. The engine reads only the pen, so the app draws the line itself,
     * and what the app draws shows only while the engine does not hold the screen.
     */
    fun fingerDown() {
        if (!attached || !foreground || isDrawingActive) return
        ops.cancelPosted(FINGER_TOKEN)
        fingerWriting = true
        if (!inputEnabled || !ops.isRawDrawingCreated() || configuredTargets.firstOrNull()?.let(::usesHardwarePreview) != true) return
        ops.cancelPosted(FLUSH_TOKEN)
        ops.cancelPosted(REARM_TOKEN)
        ops.setRawDrawingRenderEnabled(false)
        ops.enableUiPost()
        rawRenderPausedForFlush = true
    }

    /** The finger lifted; the engine takes the screen back once no other line has followed, or as the pen nears. */
    fun fingerUp() {
        if (fingerWriting) ops.postDelayed(FINGER_TOKEN, FINGER_REST_MS) { endFinger() }
    }

    private fun endFinger() {
        if (!fingerWriting) return
        fingerWriting = false
        ops.cancelPosted(FINGER_TOKEN)
        val page = configuredTargets.firstOrNull()
        if (rawRenderPausedForFlush && inputEnabled && page != null && usesHardwarePreview(page) && ops.isRawDrawingCreated()) {
            ops.setRawDrawingRenderEnabled(true)
            applyHardwareStyle(page)
            rawRenderPausedForFlush = false
        }
        if (syncAfterFinger) {
            syncAfterFinger = false
            sync()
        }
    }

    /** Whether the engine holds the pen now, as the last availability report said. */
    fun isAvailable(): Boolean = available

    private fun scheduleIdleFlush(delayMs: Long, waits: Int = 0) {
        ops.cancelPosted(FLUSH_TOKEN)
        ops.cancelPosted(REARM_TOKEN)
        ops.postDelayed(FLUSH_TOKEN, delayMs) {
            // Handing the screen over under a pen about to write takes the new line away for a moment.
            if (waits < HOVER_MAX_WAITS && hoveredAt > 0L && ops.uptimeMillis() - hoveredAt < HOVER_FRESH_MS) {
                scheduleIdleFlush(HOVER_WAIT_MS, waits + 1)
            } else if (!isDrawingActive && attached && foreground && configuredTargets.firstOrNull()?.let(::usesHardwarePreview) == true) {
                performPanelFlush(fullClear = false)
            }
        }
    }

    /**
     * Flushes the firmware preview promptly when a completed stroke was converted (for instance,
     * scribble-to-erase or circle-to-highlight) instead of waiting for the full pen idle window.
     */
    fun requestQuickFlush() {
        if (inCommit) {
            quickFlushRequested = true
            return
        }
        if (!isDrawingActive && attached && foreground && configuredTargets.firstOrNull()?.let(::usesHardwarePreview) == true) {
            scheduleIdleFlush(ERASER_FLUSH_DELAY_MS)
        }
    }

    /** Returns false when the pen engine is not ready yet, so the caller can try again shortly. */
    fun requestPanelFlush(fullClear: Boolean = false): Boolean {
        // Ink erased while the pen is still down reaches the screen through the app's own drawing;
        // the hand-over waits until the pen lifts.
        if (isDrawingActive || !attached || !foreground || configuredTargets.isEmpty() || !ops.isRawDrawingCreated()) {
            return false
        }
        ops.cancelPosted(FLUSH_TOKEN)
        ops.cancelPosted(REARM_TOKEN)
        performPanelFlush(fullClear)
        return true
    }

    private fun performPanelFlush(fullClear: Boolean) {
        val page = configuredTargets.firstOrNull() ?: return
        ops.logInfo("flush tool=${page.tool} full=$fullClear")
        val usesRaw = usesHardwarePreview(page)
        ops.setRawDrawingRenderEnabled(false)
        ops.enableUiPost()
        if (fullClear) ops.refreshPanel() else ops.invalidatePanel()
        if (!usesRaw) {
            rawRenderPausedForFlush = false
            return
        }
        rawRenderPausedForFlush = true
        ops.postDelayed(REARM_TOKEN, PANEL_FLUSH_REARM_MS) {
            val latest = configuredTargets.firstOrNull()
            if (!isDrawingActive && !fingerWriting && attached && foreground && latest != null &&
                usesHardwarePreview(latest) && ops.isRawDrawingCreated()
            ) {
                ops.logInfo("flush over")
                ops.setRawDrawingRenderEnabled(true)
                applyHardwareStyle(latest)
                rawRenderPausedForFlush = false
            }
        }
    }

    fun attach() {
        if (attached) return
        attached = true
        sync()
    }

    fun configure(page: OnyxPenTarget?, excluded: List<BooxRect>, uiRevision: Any? = null, inkRevision: Int = 0) =
        configure(listOfNotNull(page), excluded, uiRevision, inkRevision)

    /**
     * One raw input, with every surface in view: the book's page and the notebook's sheet beside
     * it. The first target is the one whose brush the engine is given, since it holds only one.
     */
    fun configure(pages: List<OnyxPenTarget>, excluded: List<BooxRect>, uiRevision: Any? = null, inkRevision: Int = 0) {
        configuredTargets = pages
        overlays = excluded
        uiKey = uiRevision
        if (inkRevision != appliedInkRevision) {
            appliedInkRevision = inkRevision
            repaintPending = true
        }
        // Ink the engine painted on a page just left stays on the panel, over the new page, until
        // the app's drawing of that page is let through and the screen is refreshed.
        val sheets = pages.map { it.book to it.page }.toSet()
        if (sheets.isNotEmpty()) {
            if (appliedSheets != null && sheets != appliedSheets) repaintPending = true
            appliedSheets = sheets
        }
        if (pages.isNotEmpty() && (onPenDown != null || onPenDownTarget != null) && isDrawingActive) {
            if (!syncAfterStroke) ops.logInfo("change held until the pen lifts")
            syncAfterStroke = true
            return
        }
        if (pages.isEmpty()) closeInput() else sync()
    }

    /**
     * The pen bar is about to fold because the pen came near the page. Folding only takes the app's
     * drawing away, so the engine keeps writing instead of pausing for it: a pause here lost the
     * first stroke to the app's slower path, and it reached the screen only when the pen lifted.
     */
    fun expectFold() {
        ops.logInfo("fold drawing=$isDrawingActive inputOn=$inputEnabled")
        foldExpectedUntil = ops.uptimeMillis() + FOLD_WINDOW_MS
    }

    fun setForeground(isForeground: Boolean) {
        if (foreground == isForeground) return
        foreground = isForeground
        sync()
    }

    fun detach() {
        if (!attached) return
        attached = false
        closeInput()
    }

    fun sync() {
        val pages = configuredTargets
        val page = pages.firstOrNull()
        if (!attached || !foreground || page == null || !ops.isSurfaceReady()) {
            pauseInput()
            return
        }
        // Each line a finger writes changes the page; the engine takes that in once the finger rests.
        if (fingerWriting) {
            syncAfterFinger = true
            return
        }
        val (w, h) = ops.surfaceSize()
        val surface = BooxRect(0, 0, w, h)
        val region = computeStylusLimitsAndExcludes(surface, overlays, pages.map { it.bounds })
        if (region.first.isEmpty()) {
            pauseInput()
            return
        }

        val style = Triple(page.tool, page.widthPx, page.colorArgb)
        val styleChanged = appliedStyle != style
        val regionChanged = appliedRegion != region
        val uiChanged = appliedUiKey != uiKey

        if (ops.isRawDrawingCreated() && ops.isRawDrawingInputEnabled() && inputEnabled &&
            !repaintPending && !rawRenderPausedForFlush && !styleChanged && !regionChanged && !uiChanged
        ) {
            syncPalmLock(pages, region)
            return
        }

        if ((uiChanged || regionChanged) && ops.uptimeMillis() < foldExpectedUntil &&
            ops.isRawDrawingCreated() && ops.isRawDrawingInputEnabled() && inputEnabled &&
            !repaintPending && !rawRenderPausedForFlush && !styleChanged
        ) {
            // The bar folding away: the engine takes the larger page as it is and lets the app's
            // drawing of the folded bar through, without waiting for the screen to settle.
            if (regionChanged) {
                // The engine takes a new area only while it is off, as when it starts; given one while
                // on, it kept refusing the pen where the folded bar had been. The pen is only hovering,
                // so the switch costs no ink, and switching on resets the brush, which is set again after.
                ops.setRawDrawingEnabled(false)
                applyLimits(region)
                ops.setRawDrawingEnabled(true)
                val renderPreview = usesHardwarePreview(page)
                ops.setRawDrawingRenderEnabled(renderPreview)
                if (renderPreview) applyHardwareStyle(page)
            } else {
                applyLimits(region)
            }
            ops.enableUiPost()
            appliedRegion = region
            appliedUiKey = uiKey
            syncPalmLock(pages, region)
            return
        }

        ops.cancelPosted(RESUME_TOKEN)
        ops.cancelPosted(FLUSH_TOKEN)
        ops.cancelPosted(REARM_TOKEN)
        rawRenderPausedForFlush = false

        val prevLimits = appliedRegion?.first
        // A page that grows (a sheet that closes, a bar that folds) lets the engine paint over what
        // the app has not drawn yet, so it settles first. Any area not inside an older one counts.
        val limitExpanded = prevLimits != null && region.first.any { limit ->
            prevLimits.none { prev ->
                limit.left >= prev.left && limit.top >= prev.top &&
                    limit.right <= prev.right && limit.bottom <= prev.bottom
            }
        }
        // While the firmware paints ink it holds back the app's own drawing, so a toolbar or panel
        // that opens in that state arrives half-painted. A change in the pen UI therefore pauses
        // raw drawing until the UI has reached the screen, as the firmware's own reader does.
        // A new width or colour is chosen in the pen panel, which repaints to show the choice.
        val hardwareUiChange = (uiChanged || (styleChanged && appliedStyle != null)) && usesHardwarePreview(page)
        val needsSettle = repaintPending || limitExpanded || hardwareUiChange
        val desiredChange = listOf(style, region, uiKey, repaintPending)

        if (ops.isRawDrawingCreated() && needsSettle) {
            if (lastPausedChange != desiredChange) {
                lastPausedChange = desiredChange
                inputEnabled = false
                setAvailability(false)
                clearLivePreview()
                ops.setRawDrawingEnabled(false)
                ops.enableUiPost()
                val settle = if (repaintPending) INK_REPAINT_SETTLE_MS else if (hardwareUiChange) HARDWARE_UI_SETTLE_MS else UI_SETTLE_MS
                val now = ops.uptimeMillis()
                val candidateResume = now + settle
                if (candidateResume > resumeAt) resumeAt = candidateResume
                if (repaintPending) {
                    repaintPending = false
                    ops.cancelPosted(REPAINT_TOKEN)
                    ops.postDelayed(REPAINT_TOKEN, INK_REPAINT_DELAY_MS) { ops.refreshPanel() }
                }
            }
        }

        // Opening pen mode puts the pen bar on screen; give it the same time before the first start.
        if (!ops.isRawDrawingCreated() && hardwareUiChange && lastPausedChange != desiredChange) {
            lastPausedChange = desiredChange
            ops.enableUiPost()
            resumeAt = maxOf(resumeAt, ops.uptimeMillis() + HARDWARE_UI_SETTLE_MS)
        }

        val waitRemaining = resumeAt - ops.uptimeMillis()
        if (waitRemaining > 0) {
            inputEnabled = false
            setAvailability(false)
            ops.postDelayed(RESUME_TOKEN, waitRemaining) { sync() }
            return
        }
        resumeAt = 0L
        lastPausedChange = null

        val firstCreate = !ops.isRawDrawingCreated()
        val wasInputEnabled = ops.isRawDrawingInputEnabled()
        val enabled = runCatching {
            if (firstCreate) {
                ops.openRawDrawing()
                ops.setPenUpRefreshEnabled(false)
                ops.enableSideBtnErase(true)
                if (!debugLogged) {
                    debugLogged = true
                    ops.hardwareInkDebugSummary().takeIf { it.isNotEmpty() }?.let(ops::logInfo)
                }
            }
            val renderPreview = usesHardwarePreview(page)
            ops.enableFingerTouch(false)
            // The engine takes new areas only while it is off: a pen button dragged elsewhere was
            // still written over at its new place, so it is switched off for them as for a fold.
            val moved = wasInputEnabled && regionChanged
            if (moved) ops.setRawDrawingEnabled(false)
            applyLimits(region)
            // The firmware builds its brush from the style it holds when raw drawing is switched on.
            // A style set while raw drawing stays on is not picked up and the next stroke is painted
            // with the old brush, so a change of tool, width or colour turns raw drawing off first.
            // The firmware's own reader does the same on every toolbar change.
            val restyle = renderPreview && styleChanged && wasInputEnabled
            if (restyle && !moved) ops.setRawDrawingEnabled(false)
            if (!wasInputEnabled || restyle || moved) {
                if (renderPreview) applyHardwareStyle(page)
                ops.setRawDrawingEnabled(true)
            }
            // TouchHelper.setRawDrawingEnabled(true) resets rawDrawingRenderEnabled to true and calls
            // resetPenDefaultRawDrawing(), so render disable and style re-application MUST come after it.
            ops.setRawDrawingRenderEnabled(renderPreview)
            if (renderPreview) {
                applyHardwareStyle(page)
            } else {
                clearLivePreview()
                ops.enableUiPost()
            }
            val shouldLogTransition = firstCreate || !wasInputEnabled || styleChanged || prevLimits != region.first
            appliedStyle = style
            appliedRegion = region
            appliedUiKey = uiKey
            repaintPending = false
            if (shouldLogTransition) {
                ops.logInfo("raw input on tool=${page.tool} rawRender=$renderPreview widthPx=${page.widthPx} region=${region.first}")
            }
            ops.isRawDrawingCreated() && ops.isRawDrawingInputEnabled()
        }.getOrDefault(false)

        if (!enabled) {
            closeInput()
            return
        }
        inputEnabled = true
        setAvailability(true)
        syncPalmLock(pages, region)
    }

    private fun syncPalmLock(pages: List<OnyxPenTarget>, region: Pair<List<BooxRect>, List<BooxRect>>) {
        // One touch-lock area at a time, as the firmware takes one: all the pages the pen may write
        // on, with their bars left free. With one page this is that page, exactly as before.
        val palmRegion = if (pages.any { it.palmLock }) {
            unionOf(region.first)?.let { canvas ->
                val (ox, oy) = ops.surfaceScreenOrigin()
                fun BooxRect.onScreen() = BooxRect(left + ox, top + oy, right + ox, bottom + oy)
                canvas.onScreen() to region.second.map { it.onScreen() }
            }
        } else null
        if (palmRegion != appliedPalmRegion) {
            if (palmRegion == null) clearPalmLock()
            else if (ops.applyPalmLock(palmRegion.first, palmRegion.second)) appliedPalmRegion = palmRegion
        }
    }

    private fun applyHardwareStyle(page: OnyxPenTarget) {
        val tool = OnyxPenTool.fromToolId(page.tool)
        // For the eraser the target's shape carries its mode.
        val style = if (tool == OnyxPenTool.ERASER) eraserTrackStyle(page.shape) else tool.toTouchHelperStyle()
        ops.setStrokeStyle(style)
        ops.setStrokeParams(style, penStrokeParams(page.tool, page.widthPx))
        ops.setStrokeWidth(page.widthPx)
        ops.setStrokeColor(page.colorArgb)
    }

    private fun pauseInput() {
        ops.cancelPosted(FINGER_TOKEN)
        fingerWriting = false
        syncAfterFinger = false
        ops.cancelPosted(RESUME_TOKEN)
        ops.cancelPosted(FLUSH_TOKEN)
        ops.cancelPosted(REARM_TOKEN)
        resumeAt = 0L
        lastPausedChange = null
        inputEnabled = false
        isDrawingActive = false
        activeStroke = null
        rawRenderPausedForFlush = false
        clearLivePreview()
        runCatching {
            ops.setRawDrawingEnabled(false)
            ops.enableUiPost()
        }
        clearPalmLock()
        setAvailability(false)
    }

    private fun closeInput() {
        pauseInput()
        ops.cancelPosted(REPAINT_TOKEN)
        runCatching {
            ops.closeRawDrawing()
            ops.enableUiPost()
        }
        appliedStyle = null
        appliedRegion = null
        appliedUiKey = null
    }

    private fun clearPalmLock() {
        if (appliedPalmRegion != null) {
            ops.releasePalmLock()
            appliedPalmRegion = null
        }
    }

    private fun setAvailability(value: Boolean) {
        if (available == value) return
        available = value
        onAvailabilityChanged(value)
    }

    companion object {
        const val UI_SETTLE_MS = 160L
        const val HARDWARE_UI_SETTLE_MS = 420L
        /** How long after the pen's hover a change of the bar still counts as its folding. */
        const val FOLD_WINDOW_MS = 600L
        const val INK_REPAINT_DELAY_MS = 80L
        const val INK_REPAINT_SETTLE_MS = 320L
        // The firmware's own reader leaves finished strokes as the pen engine painted them and only
        // hands the screen back to the app once the pen has rested for about a second. A repaint
        // sent sooner lands between strokes, and one that is cut short by raw drawing coming back
        // leaves the page washed out, so the engine stays off until the waveform has run.
        const val MARKER_FLUSH_IDLE_MS = 900L
        const val PEN_FLUSH_IDLE_MS = 1200L
        const val PANEL_FLUSH_REARM_MS = 420L
        /** How long after a finger's line the engine takes the screen back; the line is drawn and shown by then. */
        const val FINGER_REST_MS = 1_200L
        const val HOVER_FRESH_MS = 250L
        const val HOVER_WAIT_MS = 200L
        /** A pen held over the page for two seconds is resting there, and the page is drawn anyway. */
        const val HOVER_MAX_WAITS = 10
        private val RESUME_TOKEN = Any()
        private val REPAINT_TOKEN = Any()
        private val FLUSH_TOKEN = Any()
        private val REARM_TOKEN = Any()
        private val HELD_SYNC_TOKEN = Any()
        private val PREVIEW_TOKEN = Any()
        private val FINGER_TOKEN = Any()
        const val ERASER_FLUSH_DELAY_MS = 120L
        const val PREVIEW_SHAPE_FRAME_MS = 40L
    }
}

class OnyxPenSession(
    private val surfaceView: SurfaceView,
    private val booxDisplay: BooxDisplay,
    onStroke: (OnyxPenTarget, List<InkSample>, Boolean) -> Unit,
    onAvailabilityChanged: (Boolean) -> Unit,
    onLivePreview: (NativeInkPreview?) -> Unit = {},
    onPenDown: (() -> Unit)? = null,
    // Whether the firmware paints the stroke itself while the pen moves. That is the fast path;
    // a surface with a single fixed pen can use it even where the reader's page cannot.
    private val hardwarePreview: Boolean = booxDisplay.useHardwareInkPreview,
    /** The same touch with the surface it fell on, for a book and a notebook sharing one pen. */
    onPenDownTarget: ((OnyxPenTarget) -> Unit)? = null,
) {
    private var helper: TouchHelper? = null
    private var maxPressure = 0f
    private val posted = mutableMapOf<Any, Runnable>()
    /**
     * The stroke log exists for the owner's hand on a device. A debug build is debuggable and a
     * release build is not, so the log is on exactly where it is wanted and off in release.
     */
    private val penDebug: Boolean by lazy {
        (surfaceView.context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }

    /**
     * The surfaces this one raw input writes on. [strokeTarget] is fixed from the first point of a
     * stroke, so a line that wanders over the other surface stays on the one it began on.
     */
    @Volatile private var targets: List<OnyxPenTarget> = emptyList()
    @Volatile private var strokeTarget: OnyxPenTarget? = null

    /**
     * The surface the first point of a stroke fell on. One surface takes every stroke, exactly as
     * before; with more, the engine's first point decides, and a point on neither belongs to none.
     */
    private fun targetFor(point: TouchPoint): OnyxPenTarget? =
        targetForFirstPoint(targets, point.x, point.y)

    private fun projectPoint(touchPoint: TouchPoint, page: OnyxPenTarget?): InkSample? {
        if (page == null) return null
        if (!touchPoint.x.isFinite() || !touchPoint.y.isFinite()) return null
        val pressure = if (recordsInkPressure(page.tool)) normalizeInkPressure(touchPoint.pressure, maxPressure) else null
        val tilt = if (recordsInkTilt(page.tool)) touchPoint.tiltX to touchPoint.tiltY else null
        return projectOnyxSample(touchPoint.x, touchPoint.y, pressure, page.projection, tilt)
    }

    private val rawCallback = object : RawInputCallback() {
        override fun onBeginRawDrawing(shortcutDrawing: Boolean, touchPoint: TouchPoint) {
            val page = targetFor(touchPoint)
            strokeTarget = page
            controller.beginStrokeFor(
                page, projectPoint(touchPoint, page), allowLivePreview = true,
                rawPoint = touchPoint.x to touchPoint.y,
            )
        }

        override fun onEndRawDrawing(outLimitRegion: Boolean, touchPoint: TouchPoint) =
            controller.callbacks.onEndRawDrawing(outLimitRegion)

        override fun onRawDrawingTouchPointMoveReceived(touchPoint: TouchPoint) {
            projectPoint(touchPoint, strokeTarget)?.let { controller.callbacks.onRawDrawingTouchPointMove(it) }
        }

        override fun onRawDrawingTouchPointListReceived(touchPointList: TouchPointList) {
            noteInkArea(touchPointList)
            controller.callbacks.onRawDrawingTouchPointListReceived(projectList(touchPointList, erasing = false), false)
        }

        override fun onBeginRawErasing(shortcutErasing: Boolean, touchPoint: TouchPoint) {
            val page = targetFor(touchPoint)
            strokeTarget = page
            controller.beginStrokeFor(
                page, projectPoint(touchPoint, page), allowLivePreview = false,
                rawPoint = touchPoint.x to touchPoint.y,
            )
        }

        override fun onEndRawErasing(outLimitRegion: Boolean, touchPoint: TouchPoint) =
            controller.callbacks.onEndRawErasing(outLimitRegion)

        override fun onRawErasingTouchPointMoveReceived(touchPoint: TouchPoint) = Unit

        override fun onRawErasingTouchPointListReceived(touchPointList: TouchPointList) =
            controller.callbacks.onRawErasingTouchPointListReceived(projectList(touchPointList, erasing = true))
    }

    // Where the firmware has painted ink since the screen was last handed back to the app.
    private var inkArea: android.graphics.Rect? = null

    private fun noteInkArea(list: TouchPointList) {
        val points = list.points.orEmpty().filter { it.x.isFinite() && it.y.isFinite() }
        if (points.isEmpty()) return
        // The widest brush either surface may have drawn with: the book's eraser reach and the
        // sheet's can differ, and the panel area handed back must cover the wider track.
        val margin = ((targets.maxOfOrNull { it.widthPx } ?: regionWidth ?: 0f) + INK_AREA_MARGIN_PX).toInt()
        val stroke = android.graphics.Rect(
            points.minOf { it.x }.toInt() - margin, points.minOf { it.y }.toInt() - margin,
            points.maxOf { it.x }.toInt() + margin, points.maxOf { it.y }.toInt() + margin,
        )
        inkArea = inkArea?.apply { union(stroke) } ?: stroke
    }

    private fun projectList(list: TouchPointList, erasing: Boolean): List<InkSample> {
        val page = strokeTarget ?: return emptyList()
        val pressureSensitive = !erasing && recordsInkPressure(page.tool)
        // With more than one surface in view, a stroke is clipped to the one it began on and never
        // reaches into the other: a line begun on the page stops at the page's edge.
        val clip = targets.size > 1
        return list.points.orEmpty().mapNotNull { point ->
            if (!point.x.isFinite() || !point.y.isFinite()) return@mapNotNull null
            if (clip && !page.takesRawPoint(point.x, point.y, clip)) return@mapNotNull null
            val pressure = if (pressureSensitive) normalizeInkPressure(point.pressure, maxPressure) else null
            val tilt = if (pressureSensitive && recordsInkTilt(page.tool)) point.tiltX to point.tiltY else null
            projectOnyxSample(point.x, point.y, pressure, page.projection, tilt)
        }
    }

    private var regionLimit: BooxRect? = null
    private var regionStyle: Int? = null
    private var regionWidth: Float? = null
    private var regionColor: Int? = null
    private var regionParams: FloatArray? = null
    /** The firmware's pens that hold this app's settings and not the ones they come with. */
    private val changedStyles = mutableSetOf<Int>()

    /** Gives the firmware the pen tip's brush for the drawing region, once all of it is known. */
    private fun pushRegionStyle() {
        val limit = regionLimit ?: return
        val style = regionStyle ?: return
        val width = regionWidth ?: return
        val color = regionColor ?: return
        val origin = IntArray(2).also(surfaceView::getLocationOnScreen)
        val eraserTrack = style == ERASER_TRACK_STYLE || style == TouchHelper.STROKE_STYLE_DASH
        booxDisplay.applyFirmwareBrush(
            android.graphics.Rect(limit.left + origin[0], limit.top + origin[1], limit.right + origin[0], limit.bottom + origin[1]),
            style, width, color,
            eraserParams = if (eraserTrack) eraserTrackParams(style, width) else null,
            penParams = regionParams.takeUnless { eraserTrack },
        )
    }

    private fun ensureHelper(): TouchHelper =
        helper ?: TouchHelper.create(surfaceView, rawCallback).also { helper = it }

    private val ops = object : PenSessionOps {
        override fun uptimeMillis(): Long = android.os.SystemClock.uptimeMillis()
        override fun isSurfaceReady(): Boolean = surfaceView.holder.surface.isValid
        override fun surfaceSize(): Pair<Int, Int> = surfaceView.width to surfaceView.height
        override fun surfaceScreenOrigin(): Pair<Int, Int> {
            val location = IntArray(2).also(surfaceView::getLocationOnScreen)
            return location[0] to location[1]
        }

        override fun isRawDrawingCreated(): Boolean = helper?.isRawDrawingCreated == true
        override fun isRawDrawingInputEnabled(): Boolean = helper?.isRawDrawingInputEnabled == true
        override fun openRawDrawing() {
            val touchHelper = ensureHelper().openRawDrawing()
            // Explicitly pause the EPD pen started by openRawDrawing, even if the SDK's render flag is false.
            if (!hardwarePreview) touchHelper.forceSetRawDrawingEnabled(false)
        }
        override fun closeRawDrawing() {
            // Other apps write with the same pens: they are left as they come.
            changedStyles.forEach(booxDisplay::restoreFirmwarePen)
            changedStyles.clear()
            helper?.closeRawDrawing()
            helper = null
        }

        override fun setLimitRect(limit: BooxRect, excludes: List<BooxRect>) {
            // The engine keeps the areas it was last told to leave alone when it is given none, so a
            // pen bar that folded away went on refusing the pen where it had been. A single pixel in
            // the screen's corner, outside any page, stands in for "none" and replaces them.
            val kept = excludes.map(BooxRect::toAndroidRect).ifEmpty { listOf(android.graphics.Rect(0, 0, 1, 1)) }
            ensureHelper().setLimitRect(limit.toAndroidRect(), kept)
            regionLimit = limit
        }

        override fun setLimitRects(limits: List<BooxRect>, excludes: List<BooxRect>) {
            // The SDK's own multi-area form: every page the pen may write on in one call, with the
            // same stand-in for no exclusions. The engine holds one brush, so it is the first
            // surface's, the notebook's bar having chosen it; each stroke is still saved at its own
            // surface's width and projection once the pen lifts.
            val kept = excludes.map(BooxRect::toAndroidRect).ifEmpty { listOf(android.graphics.Rect(0, 0, 1, 1)) }
            ensureHelper().setLimitRect(limits.map(BooxRect::toAndroidRect), kept)
            // The firmware's own handwriting brush takes one area, and a brush left out of it is
            // whatever the last app set. The smallest rectangle holding both pages covers the book
            // half too; the engine still paints only where its limits allow. One area is itself.
            regionLimit = unionOf(limits)
        }

        override fun setRawDrawingEnabled(enabled: Boolean) {
            if (hardwarePreview) {
                helper?.setRawDrawingEnabled(enabled)
            } else {
                helper?.setRawInputReaderEnable(enabled)
            }
        }
        override fun setRawDrawingRenderEnabled(enabled: Boolean) { helper?.setRawDrawingRenderEnabled(enabled) }
        override fun enableFingerTouch(enabled: Boolean) { ensureHelper().enableFingerTouch(enabled) }
        @Suppress("DEPRECATION")
        override fun setPenUpRefreshEnabled(enabled: Boolean) { ensureHelper().setPenUpRefreshEnabled(enabled) }
        override fun enableSideBtnErase(enabled: Boolean) { ensureHelper().enableSideBtnErase(enabled) }
        // TouchHelper keeps the width to itself and never tells the firmware, and the firmware's
        // brush engine stays on whatever the last app left it at. Measured on the Note Air6 C: with
        // only the TouchHelper calls, every stroke was painted with the pen last picked in the
        // firmware's own reader. So the style, width and colour are also given to the firmware
        // directly, the brush engine is switched to match, and the same is filed for the region.
        override fun setStrokeStyle(style: Int) {
            // The eraser track style is the firmware's own; the SDK may not know it.
            runCatching { ensureHelper().setStrokeStyle(style) }
            regionStyle = style
            runCatching { ensureHelper().setBrushRawDrawingEnabled(true) }
        }
        override fun setStrokeWidth(widthPx: Float) {
            ensureHelper().setStrokeWidth(widthPx)
            regionWidth = widthPx
        }
        override fun setStrokeParams(style: Int, params: Pair<Float, Float>?) {
            val own = firmwarePenParams(style)
            regionParams = if (own != null) {
                // The device keeps the last settings it was given, so such a pen is always told which.
                if (params != null) changedStyles += style else changedStyles -= style
                (params ?: own).let { (first, second) -> floatArrayOf(first, second) }
            } else params?.let { (ratio, angle) -> booxDisplay.squareNibParameters(style, ratio, angle) }
        }
        override fun setStrokeColor(colorArgb: Int) {
            ensureHelper().setStrokeColor(colorArgb)
            regionColor = colorArgb
            pushRegionStyle()
        }
        override fun enableUiPost() { booxDisplay.enableUiPost(surfaceView) }
        override fun disableUiPost() { booxDisplay.disableUiPost(surfaceView) }
        override fun hardwareInkDebugSummary(): String = booxDisplay.hardwareInkDebugSummary()
        override fun invalidatePanel() {
            val root = surfaceView.rootView
            val area = inkArea?.let { ink ->
                val origin = IntArray(2).also(surfaceView::getLocationInWindow)
                ink.offset(origin[0], origin[1])
                ink.takeIf { it.intersect(0, 0, root.width, root.height) }
            }
            inkArea = null
            booxDisplay.invalidatePanel(root, area)
        }
        override fun refreshPanel() { booxDisplay.refresh(surfaceView.rootView) }
        override fun applyPalmLock(canvasScreenBounds: BooxRect, excludes: List<BooxRect>): Boolean =
            booxDisplay.applyPalmLock(canvasScreenBounds, excludes)

        override fun releasePalmLock() { booxDisplay.releasePalmLock() }

        override fun postDelayed(token: Any, delayMs: Long, block: () -> Unit) {
            cancelPosted(token)
            val r = Runnable {
                posted.remove(token)
                block()
            }
            posted[token] = r
            surfaceView.postDelayed(r, delayMs)
        }

        override fun cancelPosted(token: Any) {
            posted.remove(token)?.let(surfaceView::removeCallbacks)
        }

        override fun logInfo(message: String) {
            android.util.Log.i("FumihaInk", message)
        }

        override fun logPenStroke(message: String) {
            if (penDebug) android.util.Log.d("FumihaPen", message)
        }
    }

    private val controller = OnyxPenController(
        ops, onStroke, onAvailabilityChanged, onLivePreview, hardwarePreview, onPenDown, onPenDownTarget,
    )

    private val surfaceCallback = object : SurfaceHolder.Callback {
        override fun surfaceCreated(holder: SurfaceHolder) = controller.sync()
        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = controller.sync()
        override fun surfaceDestroyed(holder: SurfaceHolder) = controller.detach()
    }

    fun attach() {
        surfaceView.holder.setFormat(android.graphics.PixelFormat.TRANSLUCENT)
        surfaceView.holder.addCallback(surfaceCallback)
        maxPressure = booxDisplay.maximumPenPressure()
        controller.attach()
    }

    fun configure(page: OnyxPenTarget?, excluded: List<BooxRect>, uiRevision: Any? = null, inkRevision: Int = 0) {
        targets = listOfNotNull(page)
        controller.configure(page, excluded, uiRevision, inkRevision)
    }

    /**
     * The one pen input, given every surface in view: the book's page and the notebook's sheet
     * beside it. A stroke belongs to the surface its first point fell on.
     */
    fun configure(pages: List<OnyxPenTarget>, excluded: List<BooxRect>, uiRevision: Any? = null, inkRevision: Int = 0) {
        targets = pages
        controller.configure(pages, excluded, uiRevision, inkRevision)
    }

    fun setForeground(isForeground: Boolean) = controller.setForeground(isForeground)

    fun expectFold() = controller.expectFold()

    fun requestPanelFlush(fullClear: Boolean = false) = controller.requestPanelFlush(fullClear)

    fun requestQuickFlush() = controller.requestQuickFlush()

    fun penHovered() = controller.penHovered()

    fun fingerDown() = controller.fingerDown()

    fun fingerUp() = controller.fingerUp()

    /** Whether the engine holds the pen now; beside a book the notebook's session reports for both. */
    fun isPenAvailable(): Boolean = controller.isAvailable()

    fun detach() {
        surfaceView.holder.removeCallback(surfaceCallback)
        posted.values.forEach(surfaceView::removeCallbacks)
        posted.clear()
        controller.detach()
    }
}

private const val INK_AREA_MARGIN_PX = 24f
