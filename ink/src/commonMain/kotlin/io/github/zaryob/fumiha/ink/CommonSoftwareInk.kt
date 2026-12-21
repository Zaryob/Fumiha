package io.github.zaryob.fumiha.ink

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import io.github.zaryob.fumiha.ink.inkMultipliesOntoPage
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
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
    private const val NIB_PX_PER_RATIO = 5.383f
    private const val NIB_PRESSURE_SENSITIVITY = 0.375f

    private val tips = setOf("pen", "brush", "pencil", "charcoal", "marker", "calligraphy", "calligraphyLeft")
    private val nibCorners = arrayOf(-1f to -1f, -1f to 1f, 1f to -1f, 1f to 1f)

    private val pencilGrainBrush by lazy { grainBrush(seed = 7, size = 64, coverage = 0.8f, soft = 0.3f) }
    private val charcoalGrainBrush by lazy { grainBrush(seed = 11, size = 48, coverage = 0.78f, soft = 0.2f) }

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
    ): Boolean {
        val count = samples.size / SAMPLE_STRIDE
        if (count < 2 || kind !in tips || widthPx <= 0f) return false
        val xs = FloatArray(count) { samples[it * SAMPLE_STRIDE] }
        val ys = FloatArray(count) { samples[it * SAMPLE_STRIDE + 1] }
        val pressures = FloatArray(count) { samples[it * SAMPLE_STRIDE + 2] }
        val blend = if (multiply) BlendMode.Multiply else BlendMode.SrcOver
        when (kind) {
            "marker" -> drawMarker(scope, xs, ys, widthPx, color, multiply)
            "calligraphy", "calligraphyLeft" -> drawNib(scope, kind, xs, ys, pressures, widthPx, color, blend, rolls)
            "pencil", "charcoal" -> drawGrained(scope, kind, xs, ys, pressures, samples, widthPx, color, blend)
            else -> scope.drawPath(
                outline(xs, ys, radii(kind, xs, ys, pressures, widthPx)),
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
    ) {
        val path = Path().apply {
            moveTo(xs[0], ys[0])
            for (i in 1 until xs.size) lineTo(xs[i], ys[i])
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
    ) {
        val length = widthPx * 2f
        val ratio = (widthPx / NIB_PX_PER_RATIO).coerceIn(1f, 10f)
        val thickness = max(1.5f, length / ratio)
        val hull = FloatArray(16)
        val path = Path()
        for (i in 1 until xs.size) {
            var n = 0
            for (j in intArrayOf(i - 1, i)) {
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
