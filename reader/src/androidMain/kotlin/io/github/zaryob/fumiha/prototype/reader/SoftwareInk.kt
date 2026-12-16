package io.github.zaryob.fumiha.prototype.reader

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * The pens drawn by the app itself, where no device pen engine draws them: on any Android that is
 * not a BOOX. Each tip keeps the look the BOOX gives it as far as plain drawing allows: the
 * calligraphy nib is square and slanted, the marker lets the page show through, the pencil and the
 * charcoal have grain, and the fountain pen and the brush thin out at their ends.
 *
 * A finger gives no pressure, so the pens that follow pressure thin at the start and the end of a
 * stroke instead. The same drawing serves the stroke while it is written and once it is kept, so a
 * stroke does not change when the pen lifts.
 */
object SoftwareInk : NativeStrokeRenderer {
    private val tips = setOf("pen", "brush", "pencil", "charcoal", "marker", "calligraphy", "calligraphyLeft")

    /**
     * The marker's ink. It is laid on as the BOOX lays it, multiplied into the page, so the words
     * under it stay black; at this strength the page's own colour still shows.
     */
    const val MARKER_ALPHA = 0.55f
    /** Below this, the marker was asked for less ink, as at night, and is laid over the page instead. */
    private const val MARKER_NIGHT_ALPHA = 0.38f
    private const val PENCIL_ALPHA = 0.85f
    private const val CHARCOAL_ALPHA = 0.95f

    fun draws(kind: String): Boolean = kind in tips

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()

    // Grain is a pattern fixed to the canvas, like the tooth of paper: a stroke drawn again over the
    // same place keeps the same grain.
    private val pencilGrain by lazy { grain(seed = 7, size = 64, coverage = 0.8f, soft = 0.3f) }
    private val charcoalGrain by lazy { grain(seed = 11, size = 48, coverage = 0.78f, soft = 0.2f) }

    @Synchronized
    override fun draw(canvas: Canvas, kind: String, samples: FloatArray, widthPx: Float, argb: Int): Boolean {
        val count = samples.size / NATIVE_SAMPLE_STRIDE
        if (count < 2 || kind !in tips || widthPx <= 0f) return false
        val xs = FloatArray(count) { samples[it * NATIVE_SAMPLE_STRIDE] }
        val ys = FloatArray(count) { samples[it * NATIVE_SAMPLE_STRIDE + 1] }
        val pressures = FloatArray(count) { samples[it * NATIVE_SAMPLE_STRIDE + 2] }
        when (kind) {
            "marker" -> drawMarker(canvas, xs, ys, widthPx, argb)
            "calligraphy", "calligraphyLeft" -> drawNib(canvas, kind, xs, ys, pressures, widthPx, argb)
            "pencil", "charcoal" -> drawGrained(canvas, kind, xs, ys, pressures, samples, widthPx, argb)
            else -> {
                fill.shader = null
                fill.color = argb
                canvas.drawPath(outline(xs, ys, radii(kind, xs, ys, pressures, widthPx)), fill)
            }
        }
        return true
    }

    /** A flat, see-through band of even width, drawn as one shape so it does not darken where it crosses itself. */
    private fun drawMarker(canvas: Canvas, xs: FloatArray, ys: FloatArray, widthPx: Float, argb: Int) {
        path.reset()
        path.moveTo(xs[0], ys[0])
        for (i in 1 until xs.size) path.lineTo(xs[i], ys[i])
        line.shader = null
        line.strokeWidth = widthPx
        line.strokeCap = Paint.Cap.SQUARE
        val asked = (argb ushr 24) / 255f
        // At night a dark page would swallow a multiplied marker, so it is laid over the page, faint.
        val night = asked < MARKER_NIGHT_ALPHA
        val alpha = if (night) asked else MARKER_ALPHA
        line.color = (argb and 0xFFFFFF) or ((alpha * 255f).toInt() shl 24)
        if (!night) multiply(line)
        canvas.drawPath(path, line)
        line.xfermode = null
        if (android.os.Build.VERSION.SDK_INT >= 29) line.blendMode = null
    }

    /**
     * A square nib held at a slant, as the BOOX draws it: twice the width it is given long, and about
     * eleven pixels thick. Its edge rises to the right for the right hand and to the left for the
     * left, so strokes across the edge are broad and strokes along it are hairlines.
     */
    private fun drawNib(canvas: Canvas, kind: String, xs: FloatArray, ys: FloatArray, pressures: FloatArray, widthPx: Float, argb: Int) {
        val length = widthPx * 2f
        val ratio = (widthPx / NIB_PX_PER_RATIO).coerceIn(1f, 10f)
        val thickness = max(1.5f, length / ratio)
        val angle = Math.toRadians(if (kind == "calligraphyLeft") 45.0 else -45.0)
        val ax = cos(angle).toFloat()
        val ay = sin(angle).toFloat()
        // Across the nib, for its thickness.
        val bx = -ay
        val by = ax
        val hull = FloatArray(16)
        path.reset()
        for (i in 1 until xs.size) {
            var n = 0
            for (j in intArrayOf(i - 1, i)) {
                val half = length / 2f * pressureScale(pressures[j])
                val t = thickness / 2f
                for ((sa, sb) in NIB_CORNERS) {
                    hull[n++] = xs[j] + sa * half * ax + sb * t * bx
                    hull[n++] = ys[j] + sa * half * ay + sb * t * by
                }
            }
            addHull(path, hull)
        }
        fill.shader = null
        fill.color = argb
        canvas.drawPath(path, fill)
    }

    private fun multiply(paint: Paint) {
        if (android.os.Build.VERSION.SDK_INT >= 29) paint.blendMode = android.graphics.BlendMode.MULTIPLY
        else paint.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.MULTIPLY)
    }

    private fun pressureScale(pressure: Float): Float =
        if (pressure < 0f) 1f else 1f - NIB_PRESSURE_SENSITIVITY * (1f - pressure.coerceIn(0f, 1f))

    /**
     * The pencil and the charcoal: their band filled through a grain, so the paper shows between
     * the grains. A pen held at a slant lays a wider band.
     */
    private fun drawGrained(
        canvas: Canvas, kind: String, xs: FloatArray, ys: FloatArray, pressures: FloatArray, samples: FloatArray,
        widthPx: Float, argb: Int,
    ) {
        val count = xs.size
        val radii = radii(kind, xs, ys, pressures, widthPx)
        for (i in 0 until count) {
            val tiltX = samples[i * NATIVE_SAMPLE_STRIDE + 3]
            val tiltY = samples[i * NATIVE_SAMPLE_STRIDE + 4]
            if (!tiltX.isNaN() && !tiltY.isNaN()) {
                val lean = min(hypot(tiltX, tiltY), 70f) / 70f
                radii[i] *= 1f + lean * 1.5f
            }
        }
        val charcoal = kind == "charcoal"
        val alpha = if (charcoal) CHARCOAL_ALPHA else PENCIL_ALPHA
        fill.color = (argb and 0xFFFFFF) or ((alpha * 255f).toInt() shl 24)
        fill.shader = if (charcoal) charcoalGrain else pencilGrain
        canvas.drawPath(outline(xs, ys, radii), fill)
        fill.shader = null
    }

    /**
     * How wide the band is at each point, as a radius. With pressure it follows the pen; without,
     * the fountain pen and the brush thin out over their first and last stretch, the brush to a point.
     */
    private fun radii(kind: String, xs: FloatArray, ys: FloatArray, pressures: FloatArray, widthPx: Float): FloatArray {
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

    /** The band round a line of points, each its own radius wide: discs joined by straight sides. */
    private fun outline(xs: FloatArray, ys: FloatArray, radii: FloatArray): Path {
        path.reset()
        for (i in xs.indices) {
            val r = max(radii[i], 0.5f)
            path.addCircle(xs[i], ys[i], r, Path.Direction.CW)
            if (i == 0) continue
            val dx = xs[i] - xs[i - 1]
            val dy = ys[i] - ys[i - 1]
            val length = hypot(dx, dy)
            if (length == 0f) continue
            val nx = -dy / length
            val ny = dx / length
            val r0 = max(radii[i - 1], 0.5f)
            // Clockwise like the discs, so where they overlap the shape stays filled.
            path.moveTo(xs[i - 1] - nx * r0, ys[i - 1] - ny * r0)
            path.lineTo(xs[i] - nx * r, ys[i] - ny * r)
            path.lineTo(xs[i] + nx * r, ys[i] + ny * r)
            path.lineTo(xs[i - 1] + nx * r0, ys[i - 1] + ny * r0)
            path.close()
        }
        return path
    }

    /** Adds the convex hull of eight points to [target], always turning the same way. */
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

    /**
     * A tile of grain: most of it ink, the rest gaps where the paper shows. [soft] lets part of the
     * ink through at half strength, so the edge of a grain is not hard.
     */
    private fun grain(seed: Int, size: Int, coverage: Float, soft: Float): BitmapShader {
        val random = Random(seed)
        val pixels = ByteArray(size * size) {
            val roll = random.nextFloat()
            when {
                roll < coverage - soft -> 255.toByte()
                roll < coverage -> 140.toByte()
                else -> 0
            }
        }
        val tile = Bitmap.createBitmap(size, size, Bitmap.Config.ALPHA_8)
        tile.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(pixels))
        return BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
            setLocalMatrix(Matrix())
        }
    }

    // The BOOX gives a 0.5 mm nib a width of 31.8 px and a ratio of 5.9.
    private const val NIB_PX_PER_RATIO = 5.383f
    private const val NIB_PRESSURE_SENSITIVITY = 0.375f
    private val NIB_CORNERS = arrayOf(-1f to -1f, -1f to 1f, 1f to -1f, 1f to 1f)
}
