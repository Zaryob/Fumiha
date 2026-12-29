package io.github.zaryob.fumiha.ink

import kotlin.concurrent.Volatile
import kotlin.math.roundToInt

data class InkProjection(val left: Float, val top: Float, val width: Float, val height: Float)
data class DemoStroke(
    val w: Float,
    val c: String,
    val pts: String,
    val kind: String = "",
    val pageWidth: Float = 0f,
    val paperAspect: Float = 0f,
    /** A shape's line style, one of [shapeLineStyles]; empty for a solid line. */
    val dash: String = "",
    /** Text content for a keyboard text-box annotation on the ink layer (`kind == "textbox"`). */
    val text: String = "",
)

fun DemoStroke.inkFields(): Map<String, Any> =
    mapOf("w" to w, "c" to c, "pts" to pts, "kind" to kind, "pageWidth" to pageWidth, "paperAspect" to paperAspect) +
        (if (dash.isNotEmpty()) mapOf("dash" to dash) else emptyMap()) +
        (if (text.isNotEmpty()) mapOf("text" to text) else emptyMap())

val penMarkTools = setOf("marker", "underline", "strike")

/**
 * A passage marked line by line is one mark to the reader, not one per line. Marks of the same
 * kind and colour drawn one after another on neighbouring lines are grouped; each group lists the
 * positions of its strokes in [strokes], in drawing order.
 */
fun inkMarkGroups(strokes: List<DemoStroke>): List<List<Int>> {
    val groups = mutableListOf<MutableList<Int>>()
    var previous: DemoStroke? = null
    var previousTop = 0f
    var previousBottom = 0f
    strokes.forEachIndexed { index, stroke ->
        if (stroke.kind !in penMarkTools) return@forEachIndexed
        val ys = parseStrokePoints(stroke.pts).map { it.second }.filter { it.isFinite() }
        if (ys.isEmpty()) return@forEachIndexed
        val top = ys.min() - stroke.pageWidth / 2
        val bottom = ys.max() + stroke.pageWidth / 2
        val reach = maxOf(stroke.pageWidth * INK_MARK_LINE_REACH, INK_MARK_MIN_REACH)
        val last = previous
        val joins = last != null && last.kind == stroke.kind && last.c == stroke.c &&
            top - previousBottom <= reach && previousTop - bottom <= reach
        if (joins) groups.last() += index else groups += mutableListOf(index)
        previous = stroke
        previousTop = top
        previousBottom = bottom
    }
    return groups
}

// How far apart, in page ink units, two marks may sit and still belong to neighbouring lines.
private const val INK_MARK_LINE_REACH = 1.6f
private const val INK_MARK_MIN_REACH = 34f

/**
 * Set where the device's own pen engine draws the strokes. Its charcoal comes out wider than the
 * width it is given, which [penToolWidth] makes up for.
 */
@Volatile
var devicePenEngine: Boolean = false

/**
 * The width a stroke is written and saved with. The pens one writes with are as thick as each other
 * at the same number, under an ordinary hand; the marker and the calligraphy nibs stay broad. So
 * does the engine's brush: narrowed to the others, it no longer swelled under a pressing hand.
 */
fun penToolWidth(tool: String, width: Float, engine: Boolean = devicePenEngine): Float = width * when (tool) {
    "brush" -> if (engine) 1.9f else 1.1f
    "charcoal" -> if (engine) 0.8f else 1f
    "marker" -> 4.8f
    "underline", "strike" -> 0.7f
    "lasso" -> 1.1f
    "calligraphy", "calligraphyLeft" -> 2.5f
    else -> 1f
}

/** The width a pen is shown with on its button and in its sample, which no pen engine draws. */
fun penShownWidth(tool: String, width: Float): Float = penToolWidth(tool, width, engine = false)

/** The colour a notebook stroke keeps from the pen in hand, including marker transparency. */
fun notebookInkColor(tool: String, hex: String): String {
    val clean = hex.trim().removePrefix("#")
    val rgb = when (clean.length) {
        3 -> clean.map { "$it$it" }.joinToString("")
        6 -> clean
        8 -> clean.takeLast(6)
        else -> "1E1D1B"
    }
    return if (tool == "marker") "#66$rgb" else "#$rgb"
}

fun penEraserRadius(mode: String): Float = if (mode == "area") 34f else 18f

/**
 * The eraser's modes: "stroke" takes whole strokes it touches, "partial" rubs out only the ink
 * under it like a real eraser, and "area" also clears what a closed loop encloses.
 */
fun penEraseMode(saved: String): String = saved.takeIf { it == "area" || it == "partial" } ?: "stroke"

fun parseDemoStroke(map: Map<*, *>): DemoStroke = DemoStroke(
    w = (map["w"] as? Number)?.toFloat() ?: 3f,
    c = map["c"]?.toString() ?: "#1E1D1B",
    pts = map["pts"]?.toString().orEmpty(),
    kind = map["kind"]?.toString().orEmpty(),
    pageWidth = (map["pageWidth"] as? Number)?.toFloat() ?: 0f,
    paperAspect = (map["paperAspect"] as? Number)?.toFloat() ?: 0f,
    dash = map["dash"]?.toString()?.takeIf { it in shapeLineStyles }.orEmpty(),
    text = map["text"]?.toString().orEmpty(),
)

fun parseInkFieldsList(items: List<Any?>): List<DemoStroke> = items.mapNotNull { item ->
    (item as? Map<*, *>)?.let(::parseDemoStroke)
}

fun encodeInkFieldsList(strokes: List<DemoStroke>): List<Map<String, Any>> = strokes.map(DemoStroke::inkFields)

/**
 * An EPUB screen can show two saved sheets at once: its own, and the one every screen of its
 * position shared before screens were told apart. While it does, the two are edited as one list,
 * the shared strokes first, with this mark between them. The mark has no points, so nothing draws
 * or erases it, and it is never saved: the list is split at it and each part goes back to its sheet.
 */
const val INK_SHEET_BREAK = "sheetbreak"

private val inkSheetBreak: Map<String, Any> = DemoStroke(0f, "", "", INK_SHEET_BREAK).inkFields()

fun isInkSheetBreak(stroke: Any?): Boolean = (stroke as? Map<*, *>)?.get("kind") == INK_SHEET_BREAK

/** The strokes of the [shared] sheet and of the screen's [own], as the one list the page shows and edits. */
fun joinInkSheets(shared: List<Any?>, own: List<Any?>): List<Any?> = shared + inkSheetBreak + own

/** Several sheets as one list, in order, with the mark between each two. */
fun joinInkParts(parts: List<List<Any?>>): List<Any?> =
    parts.drop(1).fold(parts.firstOrNull().orEmpty()) { joined, part -> joined + inkSheetBreak + part }

/** A list joined of several sheets back as those sheets: one more than it has marks. */
fun splitInkParts(joined: List<Any?>): List<List<Any?>> {
    val parts = mutableListOf(mutableListOf<Any?>())
    for (stroke in joined) if (isInkSheetBreak(stroke)) parts += mutableListOf<Any?>() else parts.last() += stroke
    return parts
}

/**
 * A joined list back as its shared and its own strokes. A list without the mark was cleared and
 * written on anew, so all of it is the screen's own.
 */
fun splitInkSheets(joined: List<Any?>): Pair<List<Any?>, List<Any?>> {
    val at = joined.indexOfFirst(::isInkSheetBreak)
    if (at < 0) return emptyList<Any?>() to joined
    return joined.take(at) to joined.drop(at + 1).filterNot(::isInkSheetBreak)
}

fun snapLinearMarkPoints(points: List<Pair<Float, Float>>, tool: String): List<Pair<Float, Float>> {
    if (tool != "underline" && tool != "strike" || points.size < 2) return points
    val start = points.first()
    val end = points.last()
    val dx = kotlin.math.abs(end.first - start.first)
    val dy = kotlin.math.abs(end.second - start.second)
    val horizontalSnap = dx >= maxOf(dy * 0.5f, 12f) || dy <= 18f
    return if (horizontalSnap) {
        val avgY = points.map { it.second }.average().toFloat()
        listOf(start.first to avgY, end.first to avgY)
    } else {
        listOf(start, end)
    }
}

// A marker keeps its full colour but is multiplied onto the page, so the print underneath stays
// black instead of being washed out (translucent) or painted over (opaque). Only untyped wide
// strokes from older saves keep the translucent highlighter look.
fun inkMultipliesOntoPage(kind: String): Boolean = kind == "marker" || kind == "fill"

fun inkStrokeOpacity(kind: String, width: Float): Float = when {
    kind.isEmpty() && width >= 10f -> 0.32f
    kind == "fill" -> 0.42f
    kind == "pencil" -> 0.74f
    kind == "charcoal" -> 0.82f
    else -> 1f
}

val readerPenTips = listOf("pen", "brush", "ballpoint", "pencil", "marker", "charcoal", "calligraphy", "calligraphyLeft")

const val PEN_SLOT_MIN = 1
const val PEN_SLOT_DEFAULT = 3
const val PEN_SLOT_MAX = 5

fun defaultPenPreset(index: Int): ReaderPenPreset {
    val tool = when (index) {
        0 -> "pen"
        1, 2 -> "marker"
        3 -> "ballpoint"
        else -> "pencil"
    }
    val color = when (index) {
        1 -> "#D4A017"
        2 -> "#2E5E8E"
        3 -> "#B84336"
        4 -> "#3D7051"
        else -> "#1E1D1B"
    }
    val width = if (index >= 4) 4 else 3
    return ReaderPenPreset(tool, width, color)
}

/** 16 e-ink-friendly pen colors (preserving the original 5 in front). */
val penPalette16: List<Pair<String, String>> = listOf(
    "#1E1D1B" to "Siyah",
    "#2E5E8E" to "Mavi",
    "#D4A017" to "Sarı",
    "#B84336" to "Kırmızı",
    "#3D7051" to "Yeşil",
    "#6B4E9B" to "Mor",
    "#C86A28" to "Turuncu",
    "#1E7A8C" to "Turkuaz",
    "#6E473B" to "Kahverengi",
    "#B44B7D" to "Pembe",
    "#4E5D6C" to "Arduvaz",
    "#7D8C38" to "Zeytin",
    "#8C867C" to "Gri",
    "#3A7BD5" to "Gök mavisi",
    "#D98C5F" to "Mercan",
    "#F2EFE9" to "Beyaz",
)

/**
 * The nibs the fountain pen tip writes with, as on the device's own pen bar: the round nib and the
 * square calligraphy nib held for the right hand or the left.
 */
val fountainPenNibs = listOf("pen", "calligraphy", "calligraphyLeft")
val readerPenPresetKeys = (0 until PEN_SLOT_MAX).flatMap { index -> listOf("tool", "w", "color").map { "r.pen.presets.$index.$it" } }
data class ReaderPenPreset(val tool: String, val width: Int, val color: String)

const val PEN_WIDTH_MIN = 1
const val PEN_WIDTH_MAX = 18

/** Tools whose options panel opens with the tool and is hidden by tapping the selected tool again. */
val penPanelTools = listOf("eraser", "shapes", "fill", "lasso")

/** Maps a position along the thickness rail (0 = thin end, 1 = thick end) to a stored pen width. */
fun penWidthAtFraction(fraction: Float): Int {
    if (fraction.isNaN()) return PEN_WIDTH_MIN
    val span = PEN_WIDTH_MAX - PEN_WIDTH_MIN
    return PEN_WIDTH_MIN + (fraction.coerceIn(0f, 1f) * span).roundToInt()
}

fun penWidthFraction(width: Int): Float =
    (width.coerceIn(PEN_WIDTH_MIN, PEN_WIDTH_MAX) - PEN_WIDTH_MIN).toFloat() / (PEN_WIDTH_MAX - PEN_WIDTH_MIN)

const val READER_INK_WIDTH = 1000
const val READER_INK_HEIGHT = 1333
fun parseStrokePoints(pts: String): List<Pair<Float, Float>> =
    parseInkSamples(pts).map { it.x to it.y }

fun encodeStudyInk(strokes: List<DemoStroke>): String =
    strokes.filter { it.pts.isNotBlank() }.joinToString(";") { stroke ->
        val cleanColor = stroke.c.replace('|', ' ').replace(';', ' ').ifBlank { "#1E1D1B" }
        val cleanPts = stroke.pts.replace('|', ' ').replace(';', ' ').trim()
        val aspect = stroke.paperAspect.takeIf { it.isFinite() && it > 0f }
        "${stroke.w}|$cleanColor|$cleanPts" + (aspect?.let { "|$it" } ?: "")
    }

fun decodeStudyInk(raw: String): List<DemoStroke> = raw.split(';').mapNotNull { token ->
    val parts = token.split('|')
    if (parts.size < 3) return@mapNotNull null
    val w = parts[0].toFloatOrNull()?.takeIf { it.isFinite() && it > 0f } ?: 3f
    val c = parts[1].ifBlank { "#1E1D1B" }
    val pts = parts[2].trim()
    val aspect = parts.getOrNull(3)?.toFloatOrNull()?.takeIf { it.isFinite() && it > 0f } ?: 0f
    if (pts.isBlank()) null else DemoStroke(w = w, c = c, pts = pts, paperAspect = aspect)
}

fun boundingBoxOfPoints(points: List<Pair<Float, Float>>): List<Float>? {
    if (points.isEmpty()) return null
    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    for ((x, y) in points) {
        if (x < minX) minX = x
        if (y < minY) minY = y
        if (x > maxX) maxX = x
        if (y > maxY) maxY = y
    }
    return listOf(minX, minY, maxX, maxY)
}

private fun pointNearSegment(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float, maxDistSq: Float): Boolean {
    val dx = bx - ax
    val dy = by - ay
    val lenSq = dx * dx + dy * dy
    val t = if (lenSq == 0f) 0f else (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0f, 1f)
    val cx = ax + t * dx
    val cy = ay + t * dy
    val rx = px - cx
    val ry = py - cy
    return rx * rx + ry * ry <= maxDistSq
}

private fun segmentsWithinDistance(
    ax: Float, ay: Float, bx: Float, by: Float,
    cx: Float, cy: Float, dx: Float, dy: Float,
    maxDistSq: Float,
): Boolean {
    fun orient(px: Float, py: Float, qx: Float, qy: Float, rx: Float, ry: Float): Float =
        (qx - px) * (ry - py) - (qy - py) * (rx - px)

    fun onSeg(px: Float, py: Float, qx: Float, qy: Float, rx: Float, ry: Float): Boolean =
        rx in minOf(px, qx) - 1e-3f..maxOf(px, qx) + 1e-3f &&
            ry in minOf(py, qy) - 1e-3f..maxOf(py, qy) + 1e-3f

    val o1 = orient(ax, ay, bx, by, cx, cy)
    val o2 = orient(ax, ay, bx, by, dx, dy)
    val o3 = orient(cx, cy, dx, dy, ax, ay)
    val o4 = orient(cx, cy, dx, dy, bx, by)
    if ((o1 > 0f && o2 < 0f || o1 < 0f && o2 > 0f) && (o3 > 0f && o4 < 0f || o3 < 0f && o4 > 0f)) {
        return true
    }
    if (kotlin.math.abs(o1) < 1e-4f && onSeg(ax, ay, bx, by, cx, cy)) return true
    if (kotlin.math.abs(o2) < 1e-4f && onSeg(ax, ay, bx, by, dx, dy)) return true
    if (kotlin.math.abs(o3) < 1e-4f && onSeg(cx, cy, dx, dy, ax, ay)) return true
    if (kotlin.math.abs(o4) < 1e-4f && onSeg(cx, cy, dx, dy, bx, by)) return true

    return pointNearSegment(ax, ay, cx, cy, dx, dy, maxDistSq) ||
        pointNearSegment(bx, by, cx, cy, dx, dy, maxDistSq) ||
        pointNearSegment(cx, cy, ax, ay, bx, by, maxDistSq) ||
        pointNearSegment(dx, dy, ax, ay, bx, by, maxDistSq)
}

fun findErasedStrokeIndices(
    strokes: List<DemoStroke>,
    eraserPoints: List<Pair<Float, Float>>,
    radius: Float,
): Set<Int> {
    if (strokes.isEmpty() || eraserPoints.isEmpty()) return emptySet()
    val hit = linkedSetOf<Int>()
    strokes.forEachIndexed { index, stroke ->
        if (strokeErasedBy(stroke, parseStrokePoints(stroke.pts), eraserPoints, radius)) hit.add(index)
    }
    return hit
}

/** Whether the eraser path touches [stroke], whose points [pts] the caller has already read. */
internal fun strokeErasedBy(
    stroke: DemoStroke,
    pts: List<Pair<Float, Float>>,
    eraserPoints: List<Pair<Float, Float>>,
    radius: Float,
): Boolean {
    if (pts.isEmpty() || eraserPoints.isEmpty()) return false
    val maxD = radius + maxOf(stroke.w, stroke.pageWidth) / 2f
    val maxDSq = maxD * maxD
    return when {
        stroke.kind == "fill" && pts.size >= 3 -> {
            eraserPoints.any { (ex, ey) -> pointInLoop(ex, ey, pts) } ||
                eraserPoints.any { (ex, ey) -> pts.zipWithNext().any { (a, b) -> pointNearSegment(ex, ey, a.first, a.second, b.first, b.second, maxDSq) } }
        }
        stroke.kind == "textbox" && pts.isNotEmpty() -> {
            val (tx, ty) = pts[0]
            val lines = stroke.text.lines().ifEmpty { listOf("") }
            val lineH = (stroke.w * 2.2f).coerceAtLeast(22f)
            val boxW = (lines.maxOf { it.length } * stroke.w * 1.15f).coerceIn(90f, 520f)
            val boxH = (lines.size * lineH).coerceAtLeast(lineH)
            eraserPoints.any { (ex, ey) ->
                ex in (tx - radius)..(tx + boxW + radius) && ey in (ty - lineH - radius)..(ty + boxH + radius)
            }
        }
        pts.size == 1 -> {
            val (sx, sy) = pts[0]
            eraserPoints.any { (ex, ey) -> (ex - sx) * (ex - sx) + (ey - sy) * (ey - sy) <= maxDSq } ||
                eraserPoints.zipWithNext().any { (e0, e1) ->
                    pointNearSegment(sx, sy, e0.first, e0.second, e1.first, e1.second, maxDSq)
                }
        }
        else -> {
            // A lone eraser point is a segment of no length.
            val last = (eraserPoints.lastIndex - 1).coerceAtLeast(0)
            (0..last).any { i ->
                val (ax, ay) = eraserPoints[i]
                val (bx, by) = eraserPoints[minOf(i + 1, eraserPoints.lastIndex)]
                val left = minOf(ax, bx) - maxD
                val right = maxOf(ax, bx) + maxD
                val top = minOf(ay, by) - maxD
                val bottom = maxOf(ay, by) + maxD
                (0 until pts.lastIndex).any { j ->
                    val (cx, cy) = pts[j]
                    val (dx, dy) = pts[j + 1]
                    // Most pairs are nowhere near each other, and this is far cheaper to find out.
                    maxOf(cx, dx) >= left && minOf(cx, dx) <= right && maxOf(cy, dy) >= top && minOf(cy, dy) <= bottom &&
                        segmentsWithinDistance(ax, ay, bx, by, cx, cy, dx, dy, maxDSq)
                }
            }
        }
    }
}

/**
 * The eraser path as a closed region when it was drawn as a loop, so the area eraser clears what
 * the loop encloses and not only the ink under its outline. A back-and-forth rub also ends near
 * where it began but encloses almost nothing, and stays a plain rub. A loop whose ends run on past
 * each other is closed where its line crosses itself. Ask [insideEraserLoop] what lies in it.
 */
fun eraserLoop(points: List<Pair<Float, Float>>): List<Pair<Float, Float>>? {
    if (points.size < 6) return null
    val perimeter = pathLength(points)
    if (perimeter < LOOP_LEAST) return null
    val gap = distance(points.first(), points.last())
    if (gap <= perimeter * 0.25f && enclosesEnough(points, perimeter)) return points
    return crossedLoop(points, perimeter)
}

/** A round shorter than this is a dab of the eraser, not a loop. */
private const val LOOP_LEAST = 90f

private fun distance(a: Pair<Float, Float>, b: Pair<Float, Float>): Float =
    kotlin.math.hypot((b.first - a.first).toDouble(), (b.second - a.second).toDouble()).toFloat()

private fun pathLength(points: List<Pair<Float, Float>>): Float =
    points.zipWithNext().sumOf { (a, b) -> distance(a, b).toDouble() }.toFloat()

internal fun loopArea(points: List<Pair<Float, Float>>): Double {
    var twiceArea = 0.0
    for (i in points.indices) {
        val (x1, y1) = points[i]
        val (x2, y2) = points[(i + 1) % points.size]
        twiceArea += x1.toDouble() * y2 - x2.toDouble() * y1
    }
    return kotlin.math.abs(twiceArea) / 2.0
}

private fun enclosesEnough(points: List<Pair<Float, Float>>, perimeter: Float): Boolean =
    loopArea(points) >= perimeter.toDouble() * perimeter * 0.012

/**
 * The widest part of the path that leaves a point and comes back to it by crossing itself, when it
 * makes up a good part of the path. The crossings of a rub cut off slivers, which enclose nothing.
 */
private fun crossedLoop(points: List<Pair<Float, Float>>, length: Float): List<Pair<Float, Float>>? {
    // A stylus reports hundreds of points; a couple of hundred show the crossings as well.
    val step = maxOf(2f, length / 200f)
    val path = ArrayList<Pair<Float, Float>>()
    for (point in points) if (path.isEmpty() || distance(path.last(), point) >= step) path += point
    var best: List<Pair<Float, Float>>? = null
    var bestArea = 0.0
    for (i in 0 until path.lastIndex) for (j in i + 2 until path.lastIndex) {
        val at = crossing(path[i], path[i + 1], path[j], path[j + 1]) ?: continue
        val loop = listOf(at) + path.subList(i + 1, j + 1)
        val around = pathLength(loop) + distance(loop.last(), at)
        if (around < LOOP_LEAST || around < length * 0.4f || !enclosesEnough(loop, around)) continue
        val area = loopArea(loop)
        if (area > bestArea) {
            best = loop
            bestArea = area
        }
    }
    return best
}

/** Where the lines a-b and c-d cross, or null when they do not. */
private fun crossing(
    a: Pair<Float, Float>, b: Pair<Float, Float>, c: Pair<Float, Float>, d: Pair<Float, Float>,
): Pair<Float, Float>? {
    val rx = b.first - a.first
    val ry = b.second - a.second
    val sx = d.first - c.first
    val sy = d.second - c.second
    val cross = rx * sy - ry * sx
    if (kotlin.math.abs(cross) < 1e-6f) return null
    val t = ((c.first - a.first) * sy - (c.second - a.second) * sx) / cross
    val u = ((c.first - a.first) * ry - (c.second - a.second) * rx) / cross
    return if (t in 0f..1f && u in 0f..1f) a.first + t * rx to a.second + t * ry else null
}

/**
 * Whether the eraser went round this point, once or more. [pointInLoop] takes what is gone round
 * twice for outside, which kept the ink a hand had circled over and over.
 */
fun insideEraserLoop(x: Float, y: Float, loop: List<Pair<Float, Float>>): Boolean {
    var turns = 0
    var j = loop.lastIndex
    for (i in loop.indices) {
        val (xi, yi) = loop[i]
        val (xj, yj) = loop[j]
        if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) turns += if (yi > yj) 1 else -1
        j = i
    }
    return turns != 0
}

fun pointInLoop(x: Float, y: Float, loop: List<Pair<Float, Float>>): Boolean {
    var inside = false
    var j = loop.lastIndex
    for (i in loop.indices) {
        val (xi, yi) = loop[i]
        val (xj, yj) = loop[j]
        if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside
        j = i
    }
    return inside
}

/**
 * The places in [strokes] of those a drawn [loop] holds: a stroke is in it when at least half of its
 * line is, so one the loop only cuts across stays out. Typed text is told by the middle of its line:
 * it stands on its point, or hangs below it where the page is drawn so ([textHangs]).
 */
fun inkStrokesInLoop(strokes: List<DemoStroke>, loop: List<Pair<Float, Float>>, textHangs: Boolean = false): Set<Int> {
    val box = boundingBoxOfPoints(loop)?.takeIf { loop.size > 2 } ?: return emptySet()
    fun held(x: Float, y: Float) = x in box[0]..box[2] && y in box[1]..box[3] && insideEraserLoop(x, y, loop)
    return strokes.indices.filterTo(mutableSetOf()) { index ->
        val stroke = strokes[index]
        val points = parseStrokePoints(stroke.pts)
        val first = points.firstOrNull() ?: return@filterTo false
        if (stroke.kind == "textbox") {
            val lines = stroke.text.lines()
            // Its letters are about half as wide as they are high.
            val size = stroke.w * 1.9f
            val middle = if (textHangs) lines.size * 0.6f else (lines.size - 1) * 0.64f - 0.35f
            return@filterTo held(first.first + lines.maxOf { it.length } * size * 0.25f, first.second + size * middle)
        }
        if (points.size == 1) return@filterTo held(first.first, first.second)
        val bounds = boundingBoxOfPoints(points) ?: return@filterTo false
        if (bounds[0] > box[2] || bounds[2] < box[0] || bounds[1] > box[3] || bounds[3] < box[1]) return@filterTo false
        var whole = 0.0
        var inside = 0.0
        points.zipWithNext { from, to ->
            val dx = to.first - from.first
            val dy = to.second - from.second
            val length = kotlin.math.hypot(dx.toDouble(), dy.toDouble())
            // A shape's line has only its corners, so a long piece is asked about along its way.
            val parts = kotlin.math.ceil(length / 8.0).toInt().coerceAtLeast(1)
            var caught = 0
            repeat(parts) { part ->
                val at = (part + 0.5f) / parts
                if (held(from.first + dx * at, from.second + dy * at)) caught++
            }
            whole += length
            inside += length * caught / parts
        }
        if (whole == 0.0) held(first.first, first.second) else inside >= whole / 2
    }
}

fun eraseStrokesWithMode(
    strokes: List<DemoStroke>,
    eraserPoints: List<Pair<Float, Float>>,
    radius: Float,
    areaMode: Boolean,
    // The partial eraser rubs only along its path; a loop it closes does not clear its inside.
    fillLoop: Boolean = true,
): List<DemoStroke> {
    if (strokes.isEmpty() || eraserPoints.isEmpty()) return strokes
    val hitIndices = findErasedStrokeIndices(strokes, eraserPoints, radius)
    if (!areaMode) {
        return if (hitIndices.isEmpty()) strokes else strokes.filterIndexed { index, _ -> index !in hitIndices }
    }
    val loop = if (fillLoop) eraserLoop(eraserPoints) else null
    if (hitIndices.isEmpty() && loop == null) return strokes
    val eraserSegs = eraserPoints.zipWithNext()
    fun pointErased(x: Float, y: Float, extraHalfW: Float): Boolean {
        if (loop != null && insideEraserLoop(x, y, loop)) return true
        val dSq = (radius + extraHalfW) * (radius + extraHalfW)
        return eraserPoints.any { (ex, ey) -> (ex - x) * (ex - x) + (ey - y) * (ey - y) <= dSq } ||
            eraserSegs.any { (a, b) -> pointNearSegment(x, y, a.first, a.second, b.first, b.second, dSq) }
    }
    val out = ArrayList<DemoStroke>(strokes.size + 4)
    strokes.forEachIndexed { index, stroke ->
        if (index !in hitIndices && loop == null) {
            out += stroke
            return@forEachIndexed
        }
        val samples = parseInkSamples(stroke.pts)
        if (samples.size < 2) {
            val only = samples.firstOrNull()
            if (index !in hitIndices && (only == null || loop == null || !insideEraserLoop(only.x, only.y, loop))) out += stroke
            return@forEachIndexed
        }
        val halfW = (maxOf(stroke.w, stroke.pageWidth) / 4f).coerceAtMost(8f)
        // Resample long spans so area eraser splits clean gaps even on 2-point straight strokes.
        val dense = ArrayList<InkSample>(samples.size)
        for (i in samples.indices) {
            val cur = samples[i]
            if (i > 0) {
                val prev = samples[i - 1]
                val dx = cur.x - prev.x
                val dy = cur.y - prev.y
                val dist = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
                val steps = (dist / 6f).toInt().coerceIn(1, 200)
                for (step in 1 until steps) {
                    val f = step.toFloat() / steps
                    val p = if (prev.pressure != null && cur.pressure != null) {
                        prev.pressure!! + (cur.pressure!! - prev.pressure!!) * f
                    } else prev.pressure ?: cur.pressure
                    dense += InkSample(prev.x + dx * f, prev.y + dy * f, p, prev.tiltX, prev.tiltY)
                }
            }
            dense += cur
        }
        if (dense.none { pointErased(it.x, it.y, halfW) }) {
            out += stroke
            return@forEachIndexed
        }
        val run = ArrayList<InkSample>()
        fun flushRun() {
            if (run.size >= 2) {
                out += stroke.copy(pts = encodeInkSamples(run))
            }
            run.clear()
        }
        for (sample in dense) {
            if (pointErased(sample.x, sample.y, halfW)) {
                flushRun()
            } else {
                // Coalesce nearly-collinear dense points inside surviving runs to keep stroke size small.
                if (run.size >= 2) {
                    val a = run[run.size - 2]
                    val b = run.last()
                    val cross = kotlin.math.abs((b.x - a.x) * (sample.y - a.y) - (b.y - a.y) * (sample.x - a.x))
                    val segLen = kotlin.math.hypot((sample.x - a.x).toDouble(), (sample.y - a.y).toDouble())
                    if (segLen > 0.0 && cross / segLen < 0.25 && sample.pressure == b.pressure) {
                        run[run.lastIndex] = sample
                    } else {
                        run += sample
                    }
                } else {
                    run += sample
                }
            }
        }
        flushRun()
    }
    return out
}

fun applyEraseInkAtPayload(
    before: List<Any?>,
    payload: String,
    defaultEraseMode: String,
): Pair<List<Any?>, Boolean> {
    val parts = payload.split(':')
    // Support both legacy "<surface>:<radius>:<pts>" and "<surface>:<area|partial|stroke>:<radius>:<pts>".
    val explicitMode = parts.getOrNull(1)?.takeIf { it == "area" || it == "partial" || it == "stroke" }
    val mode = penEraseMode(explicitMode ?: defaultEraseMode)
    val areaMode = mode != "stroke"
    val radiusIndex = if (explicitMode != null) 2 else 1
    val radius = parts.getOrNull(radiusIndex)?.toFloatOrNull() ?: 28f
    val ptsRaw = parts.drop(radiusIndex + 1).joinToString(":")
    val pts = parseStrokePoints(ptsRaw)
    if (before.isEmpty() || pts.isEmpty()) return before to false
    val strokes = parseInkFieldsList(before)
    if (!areaMode) {
        val removed = findErasedStrokeIndices(strokes, pts, radius)
        if (removed.isEmpty()) return before to false
        return before.filterIndexed { index, _ -> index !in removed } to true
    }
    if (before.any(::hasInkKeptFields)) return eraseKeepingFields(before, pts, radius, fillLoop = mode == "area")
    val updated = eraseStrokesWithMode(strokes, pts, radius, areaMode = true, fillLoop = mode == "area")
    if (updated == strokes) return before to false
    return encodeInkFieldsList(updated) to true
}

/**
 * What a saved stroke may carry beside its drawing: its own name, the note it belongs to and the
 * text that note stands by. A reader that does not know them leaves them out; here they stay with
 * the stroke through every change of its list.
 */
const val INK_ID = "id"
const val INK_GROUP = "g"
const val INK_ANCHOR = "a"

private val inkKeptFields = listOf(INK_ID, INK_GROUP, INK_ANCHOR)

private fun hasInkKeptFields(stroke: Any?): Boolean = (stroke as? Map<*, *>)?.let { map -> inkKeptFields.any { map[it] != null } } == true

/**
 * The rubbing eraser on a list whose strokes carry such fields. A stroke it does not touch stays
 * the object it was; the pieces of one it cuts keep its note and its anchor, each under a name of
 * its own made from the stroke's.
 */
private fun eraseKeepingFields(
    before: List<Any?>, eraser: List<Pair<Float, Float>>, radius: Float, fillLoop: Boolean,
): Pair<List<Any?>, Boolean> {
    val out = ArrayList<Any?>(before.size + 4)
    var changed = false
    for (item in before) {
        val map = item as? Map<*, *> ?: continue
        val stroke = listOf(parseDemoStroke(map))
        val pieces = eraseStrokesWithMode(stroke, eraser, radius, areaMode = true, fillLoop = fillLoop)
        if (pieces == stroke) {
            out += item
            continue
        }
        changed = true
        val kept = inkKeptFields.mapNotNull { key -> (map[key] as? String)?.let { key to it } }.toMap()
        pieces.forEachIndexed { index, piece ->
            out += piece.inkFields() + kept + (kept[INK_ID]?.let { mapOf(INK_ID to "$it.$index") } ?: emptyMap())
        }
    }
    return if (changed) out to true else before to false
}

/** The shapes the pen draws, in the order the shape picker shows them, as on the device's own reader. */
val penShapes = listOf("line", "wave", "arrow", "triangle", "circle", "rect", "trapezoid", "pentagon", "hexagon")

/** A shape's line styles: solid, then dotted and the dashed kinds, as on the device's own reader. */
val shapeLineStyles = listOf("solid", "dot", "dash", "longdash", "dashdot", "dashdotdot", "longshort")

/**
 * A line style's on and off lengths for a line [width] wide, in the same units; null for a solid
 * line. A zero-length "on" with a round cap draws a dot.
 */
fun shapeDashIntervals(style: String, width: Float): FloatArray? {
    val w = width.coerceAtLeast(1f)
    val dot = 0.01f
    return when (style) {
        "dot" -> floatArrayOf(dot, w * 2.4f)
        "dash" -> floatArrayOf(w * 3f, w * 2.2f)
        "longdash" -> floatArrayOf(w * 6f, w * 2.4f)
        "dashdot" -> floatArrayOf(w * 4.5f, w * 2f, dot, w * 2f)
        "dashdotdot" -> floatArrayOf(w * 4.5f, w * 1.8f, dot, w * 1.8f, dot, w * 1.8f)
        "longshort" -> floatArrayOf(w * 6.5f, w * 2f, w * 2f, w * 2f)
        else -> null
    }
}

/** The corners of a regular polygon with [sides] sides fitted in a box, one corner at the top. */
private fun regularPolygon(sides: Int, cx: Float, cy: Float, rx: Float, ry: Float): List<Pair<Float, Float>> =
    (0..sides).map { step ->
        val theta = -kotlin.math.PI / 2 + step * 2 * kotlin.math.PI / sides
        (cx + rx * kotlin.math.cos(theta)).toFloat() to (cy + ry * kotlin.math.sin(theta)).toFloat()
    }

fun buildShapeStrokePoints(
    shape: String,
    start: Pair<Float, Float>,
    end: Pair<Float, Float>,
): List<Pair<Float, Float>> {
    val (x1, y1) = start
    val (x2, y2) = end
    val left = minOf(x1, x2)
    val right = maxOf(x1, x2)
    val top = minOf(y1, y2)
    val bottom = maxOf(y1, y2)
    return when (shape) {
        "rect" -> listOf(x1 to y1, x2 to y1, x2 to y2, x1 to y2, x1 to y1)
        // Point up, between the two corners the drag spans.
        "triangle" -> listOf((left + right) / 2f to top, right to bottom, left to bottom, (left + right) / 2f to top)
        "trapezoid" -> {
            val inset = (right - left) / 4f
            listOf(left + inset to top, right - inset to top, right to bottom, left to bottom, left + inset to top)
        }
        "pentagon" -> regularPolygon(5, (left + right) / 2f, (top + bottom) / 2f, (right - left) / 2f, (bottom - top) / 2f)
        "hexagon" -> regularPolygon(6, (left + right) / 2f, (top + bottom) / 2f, (right - left) / 2f, (bottom - top) / 2f)
        // The head's two barbs are drawn out from the tip and back, so the arrow stays one line.
        "arrow" -> {
            val angle = kotlin.math.atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
            val length = kotlin.math.hypot((x2 - x1).toDouble(), (y2 - y1).toDouble())
            val barb = (length * 0.22).coerceIn(10.0, 48.0)
            fun barbAt(turn: Double) = (x2 - barb * kotlin.math.cos(angle + turn)).toFloat() to
                (y2 - barb * kotlin.math.sin(angle + turn)).toFloat()
            listOf(start, end, barbAt(0.5), end, barbAt(-0.5))
        }
        // A wave along the drag, a few crests long however far it reaches.
        "wave" -> {
            val dx = x2 - x1
            val dy = y2 - y1
            val length = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
            if (length < 1f) listOf(start, end) else {
                val nx = -dy / length
                val ny = dx / length
                val waves = (length / 46f).coerceAtLeast(1f)
                val amplitude = 9f
                (0..96).map { step ->
                    val t = step / 96f
                    val offset = amplitude * kotlin.math.sin(t * waves * 2 * kotlin.math.PI).toFloat()
                    (x1 + dx * t + nx * offset) to (y1 + dy * t + ny * offset)
                }
            }
        }
        "circle" -> {
            val cx = (x1 + x2) / 2f
            val cy = (y1 + y2) / 2f
            val rx = kotlin.math.abs(x2 - x1) / 2f
            val ry = kotlin.math.abs(y2 - y1) / 2f
            (0..32).map { step ->
                val theta = (step / 32.0) * 2.0 * kotlin.math.PI
                (cx + rx * kotlin.math.cos(theta)).toFloat() to (cy + ry * kotlin.math.sin(theta)).toFloat()
            }
        }
        else -> listOf(start, end)
    }
}
