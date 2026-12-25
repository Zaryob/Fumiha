package io.github.zaryob.fumiha.ink

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * Pen tips whose strokes can erase underlying ink when scribbled back and forth. Pencil and brush
 * are left out, since rubbing back and forth is how they shade; charcoal erases by choice.
 */
val scribbleEraseTools = setOf("pen", "fountain", "ballpoint", "charcoal", "calligraphy", "calligraphyLeft")

/** Pen tips whose closed loops around book text can turn into highlights. */
val circleHighlightTools = scribbleEraseTools + setOf("brush", "pencil", "marker")

/** Highlight colour used when a circled passage turns into a marker stroke. */
fun highlightMarkerColor(colorScreen: Boolean, highlightIndex: Int): String = when {
    !colorScreen -> "#8C867C"
    highlightIndex == 1 -> "#2E5E8E"
    highlightIndex == 2 -> "#3D7051"
    highlightIndex == 3 -> "#B5527A"
    else -> "#D4A017"
}

private enum class ScribbleKind { NONE, BACK_AND_FORTH, ZIGZAG }

private data class StrokeAxes(
    val u: FloatArray,
    val v: FloatArray,
    val spanU: Float,
    val spanV: Float,
    val pathLength: Float,
    val diagonal: Float,
)

private fun analyzeAxes(pts: List<Pair<Float, Float>>): StrokeAxes {
    var minX = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    var sumX = 0.0
    var sumY = 0.0
    var pathLength = 0.0
    for (i in pts.indices) {
        val (x, y) = pts[i]
        if (x < minX) minX = x
        if (x > maxX) maxX = x
        if (y < minY) minY = y
        if (y > maxY) maxY = y
        sumX += x
        sumY += y
        if (i > 0) {
            val (px, py) = pts[i - 1]
            pathLength += hypot((x - px).toDouble(), (y - py).toDouble())
        }
    }
    val cx = sumX / pts.size
    val cy = sumY / pts.size
    var sxx = 0.0
    var syy = 0.0
    var sxy = 0.0
    for ((x, y) in pts) {
        val dx = x - cx
        val dy = y - cy
        sxx += dx * dx
        syy += dy * dy
        sxy += dx * dy
    }
    val angle = 0.5 * atan2(2.0 * sxy, sxx - syy)
    val cosA = cos(angle).toFloat()
    val sinA = sin(angle).toFloat()
    val u = FloatArray(pts.size)
    val v = FloatArray(pts.size)
    var minU = Float.POSITIVE_INFINITY
    var maxU = Float.NEGATIVE_INFINITY
    var minV = Float.POSITIVE_INFINITY
    var maxV = Float.NEGATIVE_INFINITY
    for (i in pts.indices) {
        val dx = (pts[i].first - cx).toFloat()
        val dy = (pts[i].second - cy).toFloat()
        val pu = dx * cosA + dy * sinA
        val pv = -dx * sinA + dy * cosA
        u[i] = pu
        v[i] = pv
        if (pu < minU) minU = pu
        if (pu > maxU) maxU = pu
        if (pv < minV) minV = pv
        if (pv > maxV) maxV = pv
    }
    val diagonal = hypot((maxX - minX).toDouble(), (maxY - minY).toDouble()).toFloat()
    return StrokeAxes(u, v, maxU - minU, maxV - minV, pathLength.toFloat(), diagonal)
}

private fun countAxisReversals(coords: FloatArray, minSwing: Float): Int {
    if (coords.size < 3 || minSwing <= 0f) return 0
    var dir = 0
    var extreme = coords[0]
    var reversals = 0
    for (i in 1 until coords.size) {
        val cur = coords[i]
        when (dir) {
            0 -> {
                val delta = cur - extreme
                if (abs(delta) >= minSwing) {
                    dir = if (delta > 0f) 1 else -1
                    extreme = cur
                }
            }
            1 -> {
                if (cur > extreme) {
                    extreme = cur
                } else if (extreme - cur >= minSwing) {
                    reversals++
                    dir = -1
                    extreme = cur
                }
            }
            -1 -> {
                if (cur < extreme) {
                    extreme = cur
                } else if (cur - extreme >= minSwing) {
                    reversals++
                    dir = 1
                    extreme = cur
                }
            }
        }
    }
    return reversals
}

private fun countSharpCusps(pts: List<Pair<Float, Float>>, minSegLen: Float = 8f): Int {
    if (pts.size < 3) return 0
    val filtered = ArrayList<Pair<Float, Float>>(pts.size)
    filtered += pts.first()
    for (i in 1 until pts.size) {
        val prev = filtered.last()
        val cur = pts[i]
        if (hypot((cur.first - prev.first).toDouble(), (cur.second - prev.second).toDouble()) >= minSegLen) {
            filtered += cur
        }
    }
    if (filtered.size < 3) return 0
    var cusps = 0
    for (i in 1 until filtered.lastIndex) {
        val ax = filtered[i].first - filtered[i - 1].first
        val ay = filtered[i].second - filtered[i - 1].second
        val bx = filtered[i + 1].first - filtered[i].first
        val by = filtered[i + 1].second - filtered[i].second
        val lenA = hypot(ax.toDouble(), ay.toDouble()).toFloat()
        val lenB = hypot(bx.toDouble(), by.toDouble()).toFloat()
        if (lenA > 1e-3f && lenB > 1e-3f) {
            val cosTheta = (ax * bx + ay * by) / (lenA * lenB)
            if (cosTheta <= -0.55f) cusps++
        }
    }
    return cusps
}

private fun classifyScribble(points: List<Pair<Float, Float>>): ScribbleKind {
    val pts = points.filter { (x, y) -> x.isFinite() && y.isFinite() }
    if (pts.size < 6) return ScribbleKind.NONE
    val axes = analyzeAxes(pts)
    if (axes.pathLength < 120f || axes.diagonal < 24f) return ScribbleKind.NONE
    val ratio = axes.pathLength / axes.diagonal
    // Deliberate back-and-forth scratch-out reverses repeatedly across its primary axis, unlike
    // cursive words ("minimum", "mmmm") where the pen advances monotonically along u.
    val revU = countAxisReversals(axes.u, max(22f, axes.spanU * 0.35f))
    if (revU >= 3 && ratio >= 2.2f) return ScribbleKind.BACK_AND_FORTH
    // Tall steep zig-zag scratch-out: reject low-aspect cursive oscillations (spanV << spanU).
    val revV = countAxisReversals(axes.v, max(26f, axes.spanV * 0.55f))
    if (revV >= 5 &&
        axes.spanV >= 38f &&
        axes.spanV >= axes.spanU * 0.42f &&
        axes.pathLength >= 200f &&
        ratio >= 2.75f &&
        countSharpCusps(pts) >= 4
    ) {
        return ScribbleKind.ZIGZAG
    }
    return ScribbleKind.NONE
}

/**
 * Recognizes a deliberate scratch-out / scribble-to-erase gesture in ink coordinates (1000 × 1333).
 * Distinguishes back-and-forth or steep multi-pass scratch-outs from straight lines, circles, and
 * cursive words such as "minimum".
 */
fun isScribbleEraseGesture(points: List<Pair<Float, Float>>): Boolean =
    classifyScribble(points) != ScribbleKind.NONE

/** The path without the points that add nothing at this scale, so a long stroke stays quick to test. */
private fun thinned(points: List<Pair<Float, Float>>, step: Float): List<Pair<Float, Float>> {
    if (points.size < 3) return points
    val out = arrayListOf(points.first())
    for (i in 1 until points.lastIndex) {
        val (x, y) = points[i]
        val (px, py) = out.last()
        if ((x - px) * (x - px) + (y - py) * (y - py) >= step * step) out += points[i]
    }
    out += points.last()
    return out
}

private fun countDistinctHitPasses(
    target: DemoStroke,
    targetPoints: List<Pair<Float, Float>>,
    scribblePoints: List<Pair<Float, Float>>,
    radius: Float,
    minPassSeparationArc: Float,
): Int {
    var passes = 0
    var inHit = false
    var lastPassEndArc = Float.NEGATIVE_INFINITY
    var arc = 0f
    for (i in 0 until scribblePoints.lastIndex) {
        val a = scribblePoints[i]
        val b = scribblePoints[i + 1]
        val segLen = hypot((b.first - a.first).toDouble(), (b.second - a.second).toDouble()).toFloat()
        val hitsNow = strokeErasedBy(target, targetPoints, listOf(a, b), radius)
        if (hitsNow) {
            if (!inHit && arc - lastPassEndArc >= minPassSeparationArc) {
                passes++
                inHit = true
            }
        } else if (inHit) {
            inHit = false
            lastPassEndArc = arc
        }
        arc += segLen
    }
    return passes
}

/**
 * Returns the indices of [strokes] erased by a scribble gesture, or an empty set when the stroke
 * is not a scribble or does not cross existing ink across multiple passes.
 */
fun findScribbleErasedIndices(
    strokes: List<DemoStroke>,
    scribblePoints: List<Pair<Float, Float>>,
    radius: Float = penEraserRadius("stroke"),
): Set<Int> {
    if (strokes.isEmpty() || scribblePoints.size < 6) return emptySet()
    val kind = classifyScribble(scribblePoints)
    if (kind == ScribbleKind.NONE) return emptySet()
    // This runs on the main thread as the pen lifts: each stroke's points are read once, and both
    // paths are thinned well below the eraser's radius, or a long scribble freezes the reader.
    val path = thinned(scribblePoints, 4f)
    val targets = strokes.map { stroke ->
        val points = parseStrokePoints(stroke.pts)
        if (stroke.kind == "fill" || stroke.kind == "textbox") points else thinned(points, 4f)
    }
    val hit = strokes.indices.filter { strokeErasedBy(strokes[it], targets[it], path, radius) }
    if (hit.isEmpty()) return emptySet()
    var totalArc = 0f
    for (i in 0 until scribblePoints.lastIndex) {
        val a = scribblePoints[i]
        val b = scribblePoints[i + 1]
        totalArc += hypot((b.first - a.first).toDouble(), (b.second - a.second).toDouble()).toFloat()
    }
    val minSeparation = max(24f, totalArc * 0.12f)
    return hit.filterTo(LinkedHashSet()) { idx ->
        val stroke = strokes[idx]
        countDistinctHitPasses(stroke, targets[idx], path, radius, minSeparation) >= 2 ||
            (kind == ScribbleKind.BACK_AND_FORTH && countStrokeCrossings(stroke, targets[idx], path, radius) >= 2)
    }
}

private fun countStrokeCrossings(
    target: DemoStroke,
    targetPoints: List<Pair<Float, Float>>,
    scribblePoints: List<Pair<Float, Float>>,
    radius: Float,
): Int {
    val axes = analyzeAxes(scribblePoints)
    val minSwing = max(20f, axes.spanU * 0.30f)
    // Split scribble into monotonic sweeps along its major axis u and count how many sweeps touch target.
    var sweepsTouching = 0
    var sweepTouched = false
    var dir = 0
    var extreme = axes.u[0]
    for (i in 1 until scribblePoints.size) {
        val segHit = strokeErasedBy(target, targetPoints, listOf(scribblePoints[i - 1], scribblePoints[i]), radius)
        if (segHit && !sweepTouched) {
            sweepsTouching++
            sweepTouched = true
        }
        val cur = axes.u[i]
        when (dir) {
            0 -> if (abs(cur - extreme) >= minSwing) {
                dir = if (cur > extreme) 1 else -1
                extreme = cur
            }
            1 -> if (cur > extreme) extreme = cur else if (extreme - cur >= minSwing) {
                dir = -1
                extreme = cur
                if (segHit) {
                    sweepsTouching++
                    sweepTouched = true
                } else {
                    sweepTouched = false
                }
            }
            -1 -> if (cur < extreme) extreme = cur else if (cur - extreme >= minSwing) {
                dir = 1
                extreme = cur
                if (segHit) {
                    sweepsTouching++
                    sweepTouched = true
                } else {
                    sweepTouched = false
                }
            }
        }
    }
    return sweepsTouching
}

private fun segmentsIntersect(
    ax: Float, ay: Float, bx: Float, by: Float,
    cx: Float, cy: Float, dx: Float, dy: Float,
): Boolean {
    fun ccw(px: Float, py: Float, qx: Float, qy: Float, rx: Float, ry: Float): Float =
        (qy - py) * (rx - px) - (qx - px) * (ry - py)
    val d1 = ccw(ax, ay, bx, by, cx, cy)
    val d2 = ccw(ax, ay, bx, by, dx, dy)
    val d3 = ccw(cx, cy, dx, dy, ax, ay)
    val d4 = ccw(cx, cy, dx, dy, bx, by)
    return ((d1 > 0f && d2 < 0f) || (d1 < 0f && d2 > 0f)) &&
        ((d3 > 0f && d4 < 0f) || (d3 < 0f && d4 > 0f))
}

/**
 * Recognizes a closed (or overshot self-crossing) loop drawn around words on a page, returning the
 * trimmed closed polygon in ink coordinates, or null when the stroke is an open letter ("C", "U")
 * or a small/portrait single glyph ("o", "0").
 */
fun detectCircleHighlightLoop(points: List<Pair<Float, Float>>): List<Pair<Float, Float>>? {
    val pts = points.filter { (x, y) -> x.isFinite() && y.isFinite() }
    if (pts.size < 8) return null

    val cumLen = FloatArray(pts.size)
    for (i in 1 until pts.size) {
        val dx = pts[i].first - pts[i - 1].first
        val dy = pts[i].second - pts[i - 1].second
        cumLen[i] = cumLen[i - 1] + hypot(dx.toDouble(), dy.toDouble()).toFloat()
    }
    val totalLen = cumLen.last()
    if (totalLen < 180f) return null

    val directGap = hypot(
        (pts.last().first - pts.first().first).toDouble(),
        (pts.last().second - pts.first().second).toDouble(),
    ).toFloat()

    // Check for an overshot loop whose start and end segments actually cross or pass within tight closure.
    var crossStart = -1
    var crossEnd = -1
    outer@ for (i in 0 until pts.lastIndex) {
        if (cumLen[i] > totalLen * 0.28f) break
        for (j in pts.lastIndex - 1 downTo i + 5) {
            if (cumLen[j + 1] < totalLen * 0.72f) break
            val segLen = cumLen[j + 1] - cumLen[i]
            if (segLen < max(160f, totalLen * 0.65f)) continue
            if (segmentsIntersect(
                    pts[i].first, pts[i].second, pts[i + 1].first, pts[i + 1].second,
                    pts[j].first, pts[j].second, pts[j + 1].first, pts[j + 1].second,
                )
            ) {
                crossStart = i
                crossEnd = j + 1
                break@outer
            }
        }
    }

    var bestStart = -1
    var bestEnd = -1
    var bestGap = Float.POSITIVE_INFINITY
    var bestLen = 0f
    if (crossStart < 0) {
        for (i in pts.indices) {
            if (cumLen[i] > totalLen * 0.22f) break
            for (j in pts.lastIndex downTo i + 6) {
                if (cumLen[j] < totalLen * 0.78f) break
                val segLen = cumLen[j] - cumLen[i]
                if (segLen < max(170f, totalLen * 0.72f)) continue
                val gap = hypot(
                    (pts[j].first - pts[i].first).toDouble(),
                    (pts[j].second - pts[i].second).toDouble(),
                ).toFloat()
                if (gap < bestGap) {
                    bestGap = gap
                    bestStart = i
                    bestEnd = j
                    bestLen = segLen
                }
            }
        }
    }

    val maxTightGap = kotlin.math.min(30f, totalLen * 0.095f)
    val loop: List<Pair<Float, Float>> = when {
        crossStart >= 0 -> pts.subList(crossStart, crossEnd + 1)
        directGap <= maxTightGap -> pts
        bestStart >= 0 && bestGap <= kotlin.math.min(22f, bestLen * 0.08f) -> pts.subList(bestStart, bestEnd + 1)
        else -> return null
    }

    if (loop.size < 8) return null

    var minX = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    var perimeter = 0.0
    var twiceArea = 0.0
    for (i in loop.indices) {
        val (x1, y1) = loop[i]
        val (x2, y2) = loop[(i + 1) % loop.size]
        if (x1 < minX) minX = x1
        if (x1 > maxX) maxX = x1
        if (y1 < minY) minY = y1
        if (y1 > maxY) maxY = y1
        perimeter += hypot((x2 - x1).toDouble(), (y2 - y1).toDouble())
        twiceArea += x1.toDouble() * y2 - x2.toDouble() * y1
    }
    val width = maxX - minX
    val height = maxY - minY
    // Reject portrait loops ("0") and single-glyph round loops ("o", "O"): circling book text is
    // either a horizontal oval around a word (width >= 75 && width >= 1.35 * height) or a large
    // multi-word / multi-line enclosure (width >= 135 && width >= 0.85 * height).
    val horizontalWordOval = width >= 75f && width >= height * 1.35f
    val multiWordEnclosure = width >= 135f && width >= height * 0.85f
    if ((!horizontalWordOval && !multiWordEnclosure) || height < 24f || width > 960f || height > 900f || perimeter < 180.0) {
        return null
    }

    val area = abs(twiceArea) / 2.0
    val bboxArea = width.toDouble() * height.toDouble()
    if (area < perimeter * perimeter * 0.015 || area < bboxArea * 0.42) return null

    // A single oval/loop winds once around its centre; open arcs ("C"), figure-8s and scribbles fail.
    val cx = (minX + maxX) * 0.5
    val cy = (minY + maxY) * 0.5
    var totalAngle = 0.0
    for (i in loop.indices) {
        val (x1, y1) = loop[i]
        val (x2, y2) = loop[(i + 1) % loop.size]
        val ax = x1 - cx
        val ay = y1 - cy
        val bx = x2 - cx
        val by = y2 - cy
        if ((ax == 0.0 && ay == 0.0) || (bx == 0.0 && by == 0.0)) continue
        totalAngle += atan2(ax * by - ay * bx, ax * bx + ay * by)
    }
    val turns = abs(totalAngle) / (2.0 * PI)
    if (turns < 0.90 || turns > 1.25) return null

    // Reject multi-pass scribbles that happened to close.
    val axes = analyzeAxes(loop)
    if (countAxisReversals(axes.u, max(14f, axes.spanU * 0.28f)) > 2) return null
    if (countAxisReversals(axes.v, max(14f, axes.spanV * 0.28f)) > 2) return null

    return loop
}

/**
 * Finds the innermost closed stroke/shape on the page that encloses ([tapX], [tapY]), returning its
 * polygon vertices in ink coordinates so the Fill tool can paint inside it.
 */
fun findEnclosingClosedPolygon(
    strokes: List<DemoStroke>,
    tapX: Float,
    tapY: Float,
): List<Pair<Float, Float>>? {
    if (!tapX.isFinite() || !tapY.isFinite()) return null
    var bestPolygon: List<Pair<Float, Float>>? = null
    var bestArea = Double.POSITIVE_INFINITY
    for (stroke in strokes) {
        if (stroke.kind in setOf("fill", "textbox", "marker", "underline", "strike")) continue
        val pts = parseStrokePoints(stroke.pts).filter { (x, y) -> x.isFinite() && y.isFinite() }
        if (pts.size < 3) continue
        var perimeter = 0.0
        for (i in 0 until pts.lastIndex) {
            perimeter += hypot((pts[i + 1].first - pts[i].first).toDouble(), (pts[i + 1].second - pts[i].second).toDouble())
        }
        val gap = hypot((pts.last().first - pts.first().first).toDouble(), (pts.last().second - pts.first().second).toDouble())
        val closedEnough = gap <= max(32.0, perimeter * 0.18)
        if (!closedEnough || perimeter < 40.0) continue
        var twiceArea = 0.0
        for (i in pts.indices) {
            val (x1, y1) = pts[i]
            val (x2, y2) = pts[(i + 1) % pts.size]
            twiceArea += x1.toDouble() * y2 - x2.toDouble() * y1
        }
        val area = abs(twiceArea) / 2.0
        if (area < 120.0) continue
        if (pointInLoop(tapX, tapY, pts) && area < bestArea) {
            bestArea = area
            bestPolygon = pts
        }
    }
    return bestPolygon
}

/**
 * Whether two fills paint the same area: a new colour then takes the earlier one's place, which
 * under a second translucent layer turned into a muddy third.
 */
fun fillsSameArea(first: List<Pair<Float, Float>>, second: List<Pair<Float, Float>>): Boolean {
    val a = boundingBoxOfPoints(first) ?: return false
    val b = boundingBoxOfPoints(second) ?: return false
    if (a.indices.any { abs(a[it] - b[it]) > 2f }) return false
    val here = loopArea(first)
    val there = loopArea(second)
    return abs(here - there) <= max(4.0, max(here, there) * 0.02)
}

/** Returns the index of an existing textbox stroke near ([tapX], [tapY]), or -1 if none was hit. */
fun findTextBoxIndexAt(strokes: List<DemoStroke>, tapX: Float, tapY: Float): Int {
    for (index in strokes.indices.reversed()) {
        val stroke = strokes[index]
        if (stroke.kind != "textbox") continue
        val anchor = parseStrokePoints(stroke.pts).firstOrNull() ?: continue
        val lines = stroke.text.lines().ifEmpty { listOf("") }
        val lineH = (stroke.w * 2.2f).coerceAtLeast(22f)
        val boxW = (lines.maxOf { it.length } * stroke.w * 1.15f).coerceIn(90f, 520f)
        val boxH = (lines.size * lineH).coerceAtLeast(lineH)
        if (tapX in (anchor.first - 14f)..(anchor.first + boxW + 14f) &&
            tapY in (anchor.second - lineH - 10f)..(anchor.second + boxH + 14f)) {
            return index
        }
    }
    return -1
}
