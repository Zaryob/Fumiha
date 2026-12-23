package io.github.zaryob.fumiha.ink

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import io.github.zaryob.fumiha.ink.inkMultipliesOntoPage
import kotlin.concurrent.Volatile
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Multiplatform Compose renderer for the app's own pen tips (`pen`, `brush`, `pencil`, `charcoal`,
 * `marker`, `calligraphy`, `calligraphyLeft`), mirroring `SoftwareInk.kt` on Android so previews
 * and handwritten strokes match across platforms.
 */
object CommonSoftwareInk {
    const val SAMPLE_STRIDE = 5
    const val MARKER_ALPHA = 0.55f
    private const val MARKER_NIGHT_ALPHA = 0.38f
    private const val PENCIL_ALPHA = 0.85f
    private const val CHARCOAL_ALPHA = 0.95f
    private const val PENCIL_TILE = 64
    private const val CHARCOAL_TILE = 48
    /** A square this wide holds every grain a whole number of times. */
    const val GRAIN_PERIOD = 192
    /** How far, in pixels, a compact outline may lie from the full one. */
    private const val OUTLINE_TOLERANCE = 0.2f
    private const val NIB_PX_PER_RATIO = 5.383f
    private const val NIB_PRESSURE_SENSITIVITY = 0.375f

    private val tips = setOf("pen", "brush", "pencil", "charcoal", "marker", "calligraphy", "calligraphyLeft")
    private val nibCorners = arrayOf(-1f to -1f, -1f to 1f, 1f to -1f, 1f to 1f)

    private val pencilGrainBrush by lazy { grainBrush(seed = 7, size = PENCIL_TILE, coverage = 0.8f, soft = 0.3f) }
    private val charcoalGrainBrush by lazy { grainBrush(seed = 11, size = CHARCOAL_TILE, coverage = 0.78f, soft = 0.2f) }

    fun draws(kind: String): Boolean = kind in tips

    fun draw(
        scope: DrawScope,
        kind: String,
        samples: FloatArray,
        widthPx: Float,
        color: Color,
        multiply: Boolean = inkMultipliesOntoPage(kind),
        /** Barrel roll in degrees for each sample; NaN (or null) keeps the nib at its fixed angle. */
        rolls: FloatArray? = null,
        /** The same shape in as few points as show it, for a stroke written into a file. */
        compact: Boolean = false,
    ): Boolean {
        val count = samples.size / SAMPLE_STRIDE
        if (count < 2 || kind !in tips || widthPx <= 0f) return false
        val xs = FloatArray(count) { samples[it * SAMPLE_STRIDE] }
        val ys = FloatArray(count) { samples[it * SAMPLE_STRIDE + 1] }
        val pressures = FloatArray(count) { samples[it * SAMPLE_STRIDE + 2] }
        val blend = if (multiply) BlendMode.Multiply else BlendMode.SrcOver
        when (kind) {
            "marker" -> drawMarker(scope, xs, ys, widthPx, color, multiply, compact)
            "calligraphy", "calligraphyLeft" -> drawNib(scope, kind, xs, ys, pressures, widthPx, color, blend, rolls, compact)
            "pencil", "charcoal" -> drawGrained(scope, kind, xs, ys, pressures, samples, widthPx, color, blend, compact)
            else -> scope.drawPath(
                band(xs, ys, radii(kind, xs, ys, pressures, widthPx), compact),
                color = color,
                style = Fill,
                blendMode = blend,
            )
        }
        return true
    }

    private fun drawMarker(
        scope: DrawScope,
        xs: FloatArray,
        ys: FloatArray,
        widthPx: Float,
        color: Color,
        multiply: Boolean,
        compact: Boolean,
    ) {
        val kept = if (compact) keptPoints(xs, ys, null) else xs.indices.toList().toIntArray()
        val path = Path().apply {
            moveTo(xs[0], ys[0])
            // A pen that never left its spot still leaves a dot.
            if (kept.size < 2) lineTo(xs[0], ys[0])
            for (k in 1 until kept.size) lineTo(xs[kept[k]], ys[kept[k]])
        }
        val asked = color.alpha
        val night = asked < MARKER_NIGHT_ALPHA
        val alpha = if (night) asked else MARKER_ALPHA
        scope.drawPath(
            path = path,
            color = color.copy(alpha = alpha),
            style = Stroke(width = widthPx, cap = StrokeCap.Square, join = StrokeJoin.Round),
            blendMode = if (night || !multiply) BlendMode.SrcOver else BlendMode.Multiply,
        )
    }

    /**
     * The angle of a calligraphy nib in radians. The two nibs lean opposite ways at rest, and a
     * Pencil Pro's barrel roll ([roll] in degrees) turns the nib around the stroke. A missing or
     * non-finite roll keeps the fixed lean, so strokes written before iOS 17.5 look unchanged.
     */
    fun calligraphyNibAngleRadians(kind: String, roll: Float?): Double {
        val base = if (kind == "calligraphyLeft") 45.0 else -45.0
        val turn = roll?.takeIf { it.isFinite() }?.toDouble() ?: 0.0
        return (base + turn) * PI / 180.0
    }

    private fun drawNib(
        scope: DrawScope,
        kind: String,
        xs: FloatArray,
        ys: FloatArray,
        pressures: FloatArray,
        widthPx: Float,
        color: Color,
        blendMode: BlendMode,
        rolls: FloatArray? = null,
        compact: Boolean = false,
    ) {
        val length = widthPx * 2f
        val ratio = (widthPx / NIB_PX_PER_RATIO).coerceIn(1f, 10f)
        val thickness = max(1.5f, length / ratio)
        val hull = FloatArray(16)
        val path = Path()
        // A nib turned by the hand is drawn from every point, as its angle changes along the stroke.
        val turned = rolls?.any { it.isFinite() } == true
        val kept = if (compact && !turned) keptPoints(xs, ys, FloatArray(xs.size) { length / 2f * pressureScale(pressures[it]) })
        else xs.indices.toList().toIntArray()
        for (i in 1 until kept.size) {
            var n = 0
            for (j in intArrayOf(kept[i - 1], kept[i])) {
                // A Pencil Pro's barrel roll turns the nib; without one the nib keeps its fixed lean.
                val angleRad = calligraphyNibAngleRadians(kind, rolls?.getOrNull(j))
                val ax = cos(angleRad).toFloat()
                val ay = sin(angleRad).toFloat()
                val bx = -ay
                val by = ax
                val half = length / 2f * pressureScale(pressures[j])
                val t = thickness / 2f
                for ((sa, sb) in nibCorners) {
                    hull[n++] = xs[j] + sa * half * ax + sb * t * bx
                    hull[n++] = ys[j] + sa * half * ay + sb * t * by
                }
            }
            if (compact) for (k in hull.indices) hull[k] = tenth(hull[k])
            addHull(path, hull)
        }
        scope.drawPath(path, color = color, style = Fill, blendMode = blendMode)
    }

    private fun pressureScale(pressure: Float): Float =
        if (pressure < 0f) 1f else 1f - NIB_PRESSURE_SENSITIVITY * (1f - pressure.coerceIn(0f, 1f))

    private fun drawGrained(
        scope: DrawScope,
        kind: String,
        xs: FloatArray,
        ys: FloatArray,
        pressures: FloatArray,
        samples: FloatArray,
        widthPx: Float,
        color: Color,
        blendMode: BlendMode,
        compact: Boolean,
    ) {
        val radii = radii(kind, xs, ys, pressures, widthPx)
        for (i in xs.indices) {
            val tiltX = samples[i * SAMPLE_STRIDE + 3]
            val tiltY = samples[i * SAMPLE_STRIDE + 4]
            if (!tiltX.isNaN() && !tiltY.isNaN()) {
                val lean = min(hypot(tiltX, tiltY), 70f) / 70f
                radii[i] *= 1f + lean * 1.5f
            }
        }
        val charcoal = kind == "charcoal"
        val alpha = if (charcoal) CHARCOAL_ALPHA else PENCIL_ALPHA
        if (compact) {
            // A file keeps the grain as one small tile in the stroke's own colour.
            scope.drawPath(band(xs, ys, radii, true), inkedGrain(charcoal, color), alpha = alpha, style = Fill, blendMode = blendMode)
            return
        }
        val brush = if (charcoal) charcoalGrainBrush else pencilGrainBrush
        scope.drawPath(
            path = outline(xs, ys, radii),
            brush = brush,
            alpha = alpha,
            style = Fill,
            colorFilter = ColorFilter.tint(color.copy(alpha = 1f), BlendMode.SrcIn),
            blendMode = blendMode,
        )
    }

    internal fun radii(kind: String, xs: FloatArray, ys: FloatArray, pressures: FloatArray, widthPx: Float): FloatArray {
        val count = xs.size
        val half = widthPx / 2f
        val pressed = pressures.any { it >= 0f }
        if (pressed) {
            return FloatArray(count) { i ->
                val p = if (pressures[i] < 0f) 0.5f else pressures[i].coerceIn(0f, 1f)
                val factor = when (kind) {
                    "brush" -> 0.15f + p * 1.25f
                    else -> 0.45f + p * 0.9f
                }
                half * factor
            }
        }
        val along = FloatArray(count)
        for (i in 1 until count) along[i] = along[i - 1] + hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1])
        val total = along[count - 1]
        val (taper, thinnest) = when (kind) {
            "brush" -> widthPx * 4f to 0.12f
            "pen" -> widthPx * 2.5f to 0.45f
            else -> return FloatArray(count) { half }
        }
        val reach = min(taper, total / 2f).coerceAtLeast(0.001f)
        return FloatArray(count) { i ->
            val edge = min(along[i], total - along[i]) / reach
            val t = edge.coerceIn(0f, 1f)
            val eased = t * t * (3f - 2f * t)
            half * (thinnest + (1f - thinnest) * eased)
        }
    }

    /**
     * The band round a line of points, each its own radius wide. [compact] gives the same band for a
     * file: points that lie on the way between their neighbours are left out, stretches that meet at a
     * gentle turn are one ribbon, and at a sharper one only the gap between them is filled, instead of
     * a whole disc under every point.
     */
    internal fun band(xs: FloatArray, ys: FloatArray, radii: FloatArray, compact: Boolean): Path {
        if (!compact) return outline(xs, ys, radii)
        val sizes = FloatArray(radii.size) { max(radii[it], 0.5f) }
        val kept = keptPoints(xs, ys, sizes)
        val path = Path()
        fun disc(i: Int) = path.addOval(
            Rect(tenth(xs[i] - sizes[i]), tenth(ys[i] - sizes[i]), tenth(xs[i] + sizes[i]), tenth(ys[i] + sizes[i])),
            Path.Direction.Clockwise,
        )
        disc(kept.first())
        if (kept.size > 1) disc(kept.last())
        // The two sides of the ribbon laid so far.
        val near = ArrayList<Offset>()
        val far = ArrayList<Offset>()
        fun side(i: Int, nx: Float, ny: Float, reach: Float) {
            near += Offset(tenth(xs[i] - nx * reach), tenth(ys[i] - ny * reach))
            far += Offset(tenth(xs[i] + nx * reach), tenth(ys[i] + ny * reach))
        }
        fun lay() {
            // Clockwise like the discs, so where they overlap the shape stays filled.
            near.forEachIndexed { at, point -> if (at == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y) }
            for (at in far.indices.reversed()) path.lineTo(far[at].x, far[at].y)
            path.close()
            near.clear()
            far.clear()
        }
        var lastX = 0f
        var lastY = 0f
        var lastSlope = 0f
        var lastLength = 0f
        for (k in 1 until kept.size) {
            val a = kept[k - 1]
            val b = kept[k]
            val length = hypot(xs[b] - xs[a], ys[b] - ys[a])
            val nx = -(ys[b] - ys[a]) / length
            val ny = (xs[b] - xs[a]) / length
            val slope = abs(sizes[b] - sizes[a]) / length
            if (k == 1) side(a, nx, ny, sizes[a])
            else {
                val dot = lastX * nx + lastY * ny
                val cross = lastX * ny - lastY * nx
                val steep = max(slope, lastSlope) > 0.2f
                // How far the ribbon's corner lies out from the point, and how far it eats into the stretches.
                val half = sqrt(((1f + dot) / 2f).coerceIn(0f, 1f))
                val corner = if (half > 0.5f) sizes[a] / half else Float.MAX_VALUE
                val eaten = sizes[a] * abs(cross) / (1f + dot).coerceAtLeast(0.01f)
                if (!steep && corner - sizes[a] <= OUTLINE_TOLERANCE && eaten < min(length, lastLength) / 2f) {
                    val across = hypot(lastX + nx, lastY + ny)
                    side(a, (lastX + nx) / across, (lastY + ny) / across, corner)
                } else {
                    side(a, lastX, lastY, sizes[a])
                    lay()
                    if (dot < 0.5f || steep) disc(a)
                    else if (abs(cross) * sizes[a] > OUTLINE_TOLERANCE) addJoint(path, xs[a], ys[a], sizes[a], lastX, lastY, nx, ny, cross)
                    side(a, nx, ny, sizes[a])
                }
            }
            if (k == kept.lastIndex) {
                side(b, nx, ny, sizes[b])
                lay()
            }
            lastX = nx
            lastY = ny
            lastSlope = slope
            lastLength = length
        }
        return path
    }

    /** The wedge that opens on the outer side where a band turns; it runs the way the band's stretches do. */
    private fun addJoint(path: Path, x: Float, y: Float, r: Float, ax: Float, ay: Float, bx: Float, by: Float, cross: Float) {
        // Turning one way the gap opens on the side of the normals, turning the other way opposite them.
        val side = if (cross > 0f) -r else r
        val steps = ceil(abs(cross) * sqrt(r / (OUTLINE_TOLERANCE * 8f))).toInt().coerceIn(1, 8)
        path.moveTo(tenth(x), tenth(y))
        for (step in 0..steps) {
            val t = if (cross > 0f) step / steps.toFloat() else 1f - step / steps.toFloat()
            val mx = ax + (bx - ax) * t
            val my = ay + (by - ay) * t
            val scale = side / hypot(mx, my)
            path.lineTo(tenth(x + mx * scale), tenth(y + my * scale))
        }
        path.close()
    }

    /**
     * Which points of a line show its shape: the others lie within [OUTLINE_TOLERANCE] of the way
     * between the ones kept, in their place and in their size.
     */
    internal fun keptPoints(xs: FloatArray, ys: FloatArray, sizes: FloatArray?): IntArray {
        val last = xs.size - 1
        if (last < 1) return IntArray(xs.size) { it }
        val keep = BooleanArray(xs.size)
        keep[0] = true
        keep[last] = true
        val spans = ArrayDeque<Pair<Int, Int>>()
        spans.addLast(0 to last)
        while (spans.isNotEmpty()) {
            val (from, to) = spans.removeLast()
            if (to - from < 2) continue
            val dx = xs[to] - xs[from]
            val dy = ys[to] - ys[from]
            val square = dx * dx + dy * dy
            var worst = OUTLINE_TOLERANCE
            var at = -1
            for (i in from + 1 until to) {
                val t = if (square == 0f) 0f else (((xs[i] - xs[from]) * dx + (ys[i] - ys[from]) * dy) / square).coerceIn(0f, 1f)
                val off = hypot(xs[i] - xs[from] - dx * t, ys[i] - ys[from] - dy * t)
                val size = if (sizes == null) 0f else abs(sizes[i] - sizes[from] - (sizes[to] - sizes[from]) * t)
                val error = max(off, size)
                if (error > worst) {
                    worst = error
                    at = i
                }
            }
            if (at > 0) {
                keep[at] = true
                spans.addLast(from to at)
                spans.addLast(at to to)
            }
        }
        // A pen resting in one spot leaves the same point again and again; between two of them there is no way to draw.
        val kept = ArrayList<Int>()
        for (i in xs.indices) if (keep[i]) {
            val before = kept.lastOrNull()
            if (before != null && xs[before] == xs[i] && ys[before] == ys[i]) {
                if (sizes == null || sizes[i] <= sizes[before]) continue
                kept[kept.lastIndex] = i
            } else kept += i
        }
        return kept.toIntArray()
    }

    /** Files write a number out digit by digit; past a tenth of a pixel the digits show nothing. */
    private fun tenth(value: Float): Float = round(value * 10f) / 10f

    // Replaced, never changed, so files may be written from any thread.
    @Volatile
    private var inkedGrains: Map<Pair<Boolean, Color>, ShaderBrush> = emptyMap()

    /** The grain's tile already in [color]: one brush for a colour, so a file holds its tile once. */
    private fun inkedGrain(charcoal: Boolean, color: Color): ShaderBrush {
        val solid = color.copy(alpha = 1f)
        val key = charcoal to solid
        inkedGrains[key]?.let { return it }
        val size = if (charcoal) CHARCOAL_TILE else PENCIL_TILE
        val tile = ImageBitmap(size, size)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(tile), Size(size.toFloat(), size.toFloat())) {
            drawRect(
                if (charcoal) charcoalGrainBrush else pencilGrainBrush,
                colorFilter = ColorFilter.tint(solid, BlendMode.SrcIn),
            )
        }
        return ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated)).also { inkedGrains = inkedGrains + (key to it) }
    }

    private fun outline(xs: FloatArray, ys: FloatArray, radii: FloatArray): Path {
        val path = Path()
        for (i in xs.indices) {
            val r = max(radii[i], 0.5f)
            path.addOval(Rect(xs[i] - r, ys[i] - r, xs[i] + r, ys[i] + r), Path.Direction.Clockwise)
            if (i == 0) continue
            val dx = xs[i] - xs[i - 1]
            val dy = ys[i] - ys[i - 1]
            val length = hypot(dx, dy)
            if (length == 0f) continue
            val nx = -dy / length
            val ny = dx / length
            val r0 = max(radii[i - 1], 0.5f)
            path.moveTo(xs[i - 1] - nx * r0, ys[i - 1] - ny * r0)
            path.lineTo(xs[i] - nx * r, ys[i] - ny * r)
            path.lineTo(xs[i] + nx * r, ys[i] + ny * r)
            path.lineTo(xs[i - 1] + nx * r0, ys[i - 1] + ny * r0)
            path.close()
        }
        return path
    }

    private fun addHull(target: Path, points: FloatArray) {
        val order = (0 until points.size / 2).sortedWith(compareBy({ points[it * 2] }, { points[it * 2 + 1] }))
        fun cross(o: Int, a: Int, b: Int) =
            (points[a * 2] - points[o * 2]) * (points[b * 2 + 1] - points[o * 2 + 1]) -
                (points[a * 2 + 1] - points[o * 2 + 1]) * (points[b * 2] - points[o * 2])
        val hull = ArrayList<Int>(9)
        for (p in order) {
            while (hull.size >= 2 && cross(hull[hull.size - 2], hull[hull.size - 1], p) <= 0f) hull.removeAt(hull.size - 1)
            hull += p
        }
        val lower = hull.size + 1
        for (p in order.asReversed().drop(1)) {
            while (hull.size >= lower && cross(hull[hull.size - 2], hull[hull.size - 1], p) <= 0f) hull.removeAt(hull.size - 1)
            hull += p
        }
        hull.removeAt(hull.size - 1)
        if (hull.size < 3) return
        target.moveTo(points[hull[0] * 2], points[hull[0] * 2 + 1])
        for (k in 1 until hull.size) target.lineTo(points[hull[k] * 2], points[hull[k] * 2 + 1])
        target.close()
    }

    private fun grainBrush(seed: Int, size: Int, coverage: Float, soft: Float): ShaderBrush {
        val random = Random(seed)
        val alphas = ByteArray(size * size) {
            val roll = random.nextFloat()
            when {
                roll < coverage - soft -> 255.toByte()
                roll < coverage -> 140.toByte()
                else -> 0
            }
        }
        val image = createGrainImageBitmap(size, alphas)
        return ShaderBrush(ImageShader(image, TileMode.Repeated, TileMode.Repeated))
    }
}
