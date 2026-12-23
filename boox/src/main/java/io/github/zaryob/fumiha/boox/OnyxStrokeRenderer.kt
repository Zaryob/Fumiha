package io.github.zaryob.fumiha.boox

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import com.onyx.android.sdk.data.note.TouchPoint
import com.onyx.android.sdk.data.note.ShapeCreateArgs
import com.onyx.android.sdk.pen.NeoBrushPenWrapper
import com.onyx.android.sdk.pen.NeoCharcoalPen
import com.onyx.android.sdk.pen.NeoCharcoalPenV2Wrapper
import com.onyx.android.sdk.pen.NeoFountainPenWrapper
import com.onyx.android.sdk.pen.NeoMarkerPenWrapper
import com.onyx.android.sdk.pen.NeoPen
import com.onyx.android.sdk.pen.NeoPenConfig
import com.onyx.android.sdk.pen.NeoSquarePen
import com.onyx.android.sdk.pen.PenRenderArgs
import io.github.zaryob.fumiha.reader.NATIVE_SAMPLE_STRIDE
import io.github.zaryob.fumiha.reader.NativeStrokeRenderer

/**
 * Redraws saved fountain, brush, charcoal and marker strokes with the same BOOX pen engine that
 * paints the hardware preview, so a stroke keeps its shape when the preview layer is released.
 * The pencil is the firmware's fine charcoal held narrow, and the charcoal its coarse one, as they
 * are written. Strokes saved without pressure and any engine failure fall back to the built-in
 * renderer.
 */
class OnyxStrokeRenderer(
    private val maxPressure: Float,
    // The marker engine widens the band with pen pressure. That only matches what was drawn when
    // the firmware painted the live stroke; where the app paints it at a fixed width, the saved
    // stroke keeps that even band instead of turning into an uneven one on release.
    private val engineMarker: Boolean = true,
) : NativeStrokeRenderer {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private var failed = false

    private class MarkerImage(val bitmap: Bitmap, val left: Float, val top: Float)

    private val markerImages = object : android.util.LruCache<List<Any>, MarkerImage>(48) {}
    // BlendMode.MULTIPLY leaves the page untouched where the bitmap is transparent; the older
    // PorterDuff MULTIPLY modulates alpha too and would black out the whole bitmap rectangle.
    private val markerPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        if (android.os.Build.VERSION.SDK_INT >= 29) blendMode = android.graphics.BlendMode.MULTIPLY
    }

    /**
     * The marker engine paints through a bitmap it shares between calls, which a deferred hardware
     * canvas would read after the next stroke has overwritten it. Each stroke is therefore rendered
     * once into its own bitmap and multiplied onto the page so the print underneath stays black.
     */
    private fun drawMarker(canvas: Canvas, samples: FloatArray, widthPx: Float, argb: Int): Boolean {
        val key = listOf(samples.contentHashCode(), samples.size, widthPx, argb)
        val image = markerImages.get(key) ?: run {
            val count = samples.size / NATIVE_SAMPLE_STRIDE
            val raw = ArrayList<TouchPoint>(count)
            for (index in 0 until count) {
                val at = index * NATIVE_SAMPLE_STRIDE
                val pressure = samples[at + 2].takeIf { it >= 0f } ?: UNKNOWN_MARKER_PRESSURE
                raw += TouchPoint(samples[at], samples[at + 1], pressure * maxPressure, widthPx, index.toLong())
            }
            val points = NeoMarkerPenWrapper.computeStrokePoints(raw, widthPx, maxPressure) ?: return false
            if (points.isEmpty()) return false
            val pad = (points.maxOf { it.size } + 2f).coerceAtLeast(widthPx)
            val left = kotlin.math.floor(points.minOf { it.x } - pad)
            val top = kotlin.math.floor(points.minOf { it.y } - pad)
            val width = (points.maxOf { it.x } + pad - left).toInt() + 1
            val height = (points.maxOf { it.y } + pad - top).toInt() + 1
            if (width <= 0 || height <= 0 || width.toLong() * height > MAX_MARKER_PIXELS) return false
            for (point in points) {
                point.x -= left
                point.y -= top
            }
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            paint.color = argb
            paint.strokeWidth = widthPx
            NeoMarkerPenWrapper.drawStroke(Canvas(bitmap), paint, points, widthPx, false)
            MarkerImage(bitmap, left, top).also { markerImages.put(key, it) }
        }
        canvas.drawBitmap(image.bitmap, image.left, image.top, markerPaint)
        return true
    }

    // Saved ink is drawn on a thread of its own while a stroke's preview is drawn on the main one;
    // the shared paint and the pen engine take one stroke at a time.
    @Synchronized
    override fun draw(canvas: Canvas, kind: String, samples: FloatArray, widthPx: Float, argb: Int): Boolean =
        drawPressed(canvas, kind, withHandPressure(kind, samples, widthPx), widthPx, argb)

    private fun drawPressed(canvas: Canvas, kind: String, samples: FloatArray, widthPx: Float, argb: Int): Boolean {
        if (failed || maxPressure <= 0f) return false
        if (kind == "marker") {
            if (!engineMarker) return false
            return try {
                drawMarker(canvas, samples, widthPx, argb)
            } catch (error: Throwable) {
                failed = true
                false
            }
        }
        if (kind !in SUPPORTED) return false
        val count = samples.size / NATIVE_SAMPLE_STRIDE
        if (kind == "ballpoint") return drawBallpoint(canvas, samples, count, widthPx, argb)
        if (isCalligraphyTool(kind)) return drawCalligraphy(canvas, kind, samples, count, widthPx, argb)
        if (kind == "pencil") return drawPencil(canvas, samples, count, widthPx, argb)
        if (kind == "pen" && engineMarker) return drawFountain(canvas, samples, count, widthPx, argb)
        val points = ArrayList<TouchPoint>(count)
        var tilted = false
        for (index in 0 until count) {
            val at = index * NATIVE_SAMPLE_STRIDE
            val pressure = samples[at + 2]
            if (pressure < 0f) return false
            val tiltX = samples[at + 3]
            val tiltY = samples[at + 4]
            points += if (kind == "charcoal" && !tiltX.isNaN() && !tiltY.isNaN()) {
                tilted = true
                val tx = tiltX.toInt()
                val ty = tiltY.toInt()
                TouchPoint(samples[at], samples[at + 1], pressure * maxPressure,
                    TouchPoint.tilt2Size(tx, ty).toFloat(), tx, ty, index.toLong())
            } else {
                TouchPoint(samples[at], samples[at + 1], pressure * maxPressure, widthPx, index.toLong())
            }
        }
        paint.color = argb
        paint.strokeWidth = widthPx
        return try {
            when (kind) {
                "brush" -> NeoBrushPenWrapper.drawStroke(canvas, paint, points, widthPx, maxPressure, false)
                // The firmware's charcoal widens as the pen leans; drawn without the tilt, a stroke
                // written with the pen leaning dropped to a thin line the moment the page was repainted.
                "charcoal" -> NeoCharcoalPenV2Wrapper.drawNormalStroke(charcoalArgs(canvas, points, widthPx, argb).setTiltEnabled(tilted))
                // A fountain stroke the app painted itself.
                else -> NeoFountainPenWrapper.drawStroke(canvas, paint, points, 1f, widthPx, maxPressure, false)
            }
            true
        } catch (error: Throwable) {
            failed = true
            false
        }
    }

    /**
     * A ballpoint draws one even line however hard it is pressed, as the firmware is told to write
     * it, see [penStrokeParams]; the fountain pen is the one that follows the hand. The firmware
     * builds the pen three pixels wider than asked, and the saved line is as wide as that. Where
     * the app paints the live stroke itself, the line thins a little under a light hand.
     */
    private fun drawBallpoint(canvas: Canvas, samples: FloatArray, count: Int, widthPx: Float, argb: Int): Boolean {
        val full = if (engineMarker) widthPx + FIRMWARE_FOUNTAIN_EXTRA_PX else widthPx
        return drawDabs(canvas, samples, count, argb) { pressure ->
            if (engineMarker) full else full * (1f - BALLPOINT_PRESSURE_SENSITIVITY * (1f - pressure))
        }
    }

    /**
     * The fountain pen at the widths the firmware wrote it, see [fastPenWidth]. The older engine
     * this was drawn with halved the middle of the stroke the moment the pen was lifted. The
     * firmware's own engine is not used either: it takes each step between two points for a turn
     * of the pen, and the saved points, close together and in whole units, gave a ragged edge.
     */
    private fun drawFountain(canvas: Canvas, samples: FloatArray, count: Int, widthPx: Float, argb: Int): Boolean {
        // Strokes saved without pressure are the built-in renderer's.
        for (index in 0 until count) if (samples[index * NATIVE_SAMPLE_STRIDE + 2] < 0f) return false
        val full = widthPx + FIRMWARE_FOUNTAIN_EXTRA_PX
        return drawDabs(canvas, samples, count, argb) { pressure -> fastPenWidth(full, pressure) }
    }

    /**
     * Lays a stroke down as a band of overlapping round dabs, [widthAt] each pressure, close enough
     * that its edge stays smooth however the width changes from one point to the next.
     */
    private inline fun drawDabs(canvas: Canvas, samples: FloatArray, count: Int, argb: Int, widthAt: (Float) -> Float): Boolean {
        if (count < 2) return false
        val xs = FloatArray(count)
        val ys = FloatArray(count)
        val radius = FloatArray(count)
        for (index in 0 until count) {
            val x = samples[index * NATIVE_SAMPLE_STRIDE]
            val y = samples[index * NATIVE_SAMPLE_STRIDE + 1]
            // The pressure is evened out along the stroke, so the width swells and thins gradually
            // instead of jumping. The points were saved in whole units, and a thin line showed every
            // step of that: each is set in the middle of the ones right beside it, none of them far
            // enough to round a corner off.
            var pressures = 0f
            var pressed = 0
            var sumX = 0f
            var sumY = 0f
            var beside = 0
            val reach = minOf(DAB_SMOOTHING, index, count - 1 - index)
            for (near in maxOf(index - DAB_SMOOTHING, 0)..minOf(index + DAB_SMOOTHING, count - 1)) {
                val at = near * NATIVE_SAMPLE_STRIDE
                if (samples[at + 2] >= 0f) {
                    pressures += samples[at + 2].coerceAtMost(1f)
                    pressed++
                }
                if (kotlin.math.abs(near - index) <= reach &&
                    kotlin.math.hypot(samples[at] - x, samples[at + 1] - y) <= SAVED_STEP_PX
                ) {
                    sumX += samples[at]
                    sumY += samples[at + 1]
                    beside++
                }
            }
            xs[index] = sumX / beside
            ys[index] = sumY / beside
            radius[index] = widthAt(if (pressed > 0) pressures / pressed else 1f) / 2f
        }
        paint.color = argb
        val style = paint.style
        paint.style = Paint.Style.FILL
        for (index in 1 until count) {
            val length = kotlin.math.hypot(xs[index] - xs[index - 1], ys[index] - ys[index - 1])
            val step = (minOf(radius[index - 1], radius[index]) * 0.5f).coerceAtLeast(0.5f)
            val dabs = (length / step).toInt().coerceAtLeast(1)
            for (dab in 0 until dabs) {
                val t = dab / dabs.toFloat()
                canvas.drawCircle(xs[index - 1] + (xs[index] - xs[index - 1]) * t, ys[index - 1] + (ys[index] - ys[index - 1]) * t,
                    radius[index - 1] + (radius[index] - radius[index - 1]) * t, paint)
            }
        }
        canvas.drawCircle(xs[count - 1], ys[count - 1], radius[count - 1], paint)
        paint.style = style
        return true
    }

    /**
     * The square calligraphy nib, built as the device's reader builds it to draw a saved stroke: the
     * engine's square pen with the nib's shape, ratio and angle, fed the stroke from pen down to up.
     */
    private fun drawCalligraphy(canvas: Canvas, kind: String, samples: FloatArray, count: Int, widthPx: Float, argb: Int): Boolean {
        if (count < 2) return false
        val points = ArrayList<TouchPoint>(count)
        for (index in 0 until count) {
            val at = index * NATIVE_SAMPLE_STRIDE
            val pressure = samples[at + 2]
            if (pressure < 0f) return false
            points += TouchPoint(samples[at], samples[at + 1], pressure, calligraphyRedrawWidth(widthPx), index.toLong())
        }
        val config = NeoSquarePen.Companion.defaultPenConfig().apply {
            color = argb
            // The nib's ratio follows the width given to the engine, as while writing; its size the
            // width the engine actually draws with.
            width = calligraphyRedrawWidth(widthPx)
            minWidth = SQUARE_NIB_MIN_WIDTH
            brushShape = NeoPenConfig.NEOPEN_BRUSH_SHAPE_RECTANGLE
            brushRatio = calligraphyNibRatio(widthPx)
            brushAngle = calligraphyRedrawAngle(kind)
            pressureSensitivity = SQUARE_NIB_PRESSURE_SENSITIVITY
            smoothLevel = SQUARE_NIB_SMOOTH_LEVEL
            maxTouchPressure = maxPressure
        }
        val pen = NeoSquarePen.Companion.create(config) ?: return false
        return drawWith(pen, canvas, points, argb)
    }

    /**
     * The pencil, with the settings the firmware is given while it is written: a fine grain that
     * darkens with the pressure and widens only a little as the pen leans.
     */
    private fun drawPencil(canvas: Canvas, samples: FloatArray, count: Int, widthPx: Float, argb: Int): Boolean {
        if (count < 2) return false
        val points = ArrayList<TouchPoint>(count)
        var tilted = false
        for (index in 0 until count) {
            val at = index * NATIVE_SAMPLE_STRIDE
            val pressure = samples[at + 2]
            if (pressure < 0f) return false
            val tiltX = samples[at + 3]
            val tiltY = samples[at + 4]
            val leans = !tiltX.isNaN() && !tiltY.isNaN()
            tilted = tilted || leans
            points += TouchPoint(samples[at], samples[at + 1], pressure.coerceAtMost(1f), widthPx,
                if (leans) tiltX.toInt() else 0, if (leans) tiltY.toInt() else 0, index.toLong())
        }
        val pen = try {
            NeoCharcoalPen.Companion.create(NeoPenConfig().apply {
                type = NeoPenConfig.NEOPEN_PEN_TYPE_CHARCOAL
                color = argb
                width = widthPx
                pressureSensitivity = CHARCOAL_PARAMS.first
                maxTouchPressure = maxPressure
                setTiltEnabled(tilted)
                setTiltScale(PENCIL_TILT_SCALE)
            })
        } catch (error: Throwable) {
            android.util.Log.w("FumihaInk", "pencil redraw failed", error)
            null
        } ?: return false
        return drawWith(pen, canvas, points, argb)
    }

    /** Feeds [pen] the whole stroke, from pen down to up, lays down the ink it makes and lets it go. */
    private fun drawWith(pen: NeoPen, canvas: Canvas, points: List<TouchPoint>, argb: Int): Boolean = try {
        val results = listOfNotNull(
            pen.onPenDown(points.first(), true),
            if (points.size > 2) pen.onPenMove(points.subList(1, points.size - 1), null, true) else null,
            pen.onPenUp(points.last(), true),
        )
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = argb; style = Paint.Style.FILL }
        // As the engine's own render does: every step's settled ink, then the tail of the last.
        results.forEach { it.first?.draw(canvas, fill) }
        results.lastOrNull()?.second?.draw(canvas, fill)
        true
    } catch (error: Throwable) {
        android.util.Log.w("FumihaInk", "stroke redraw failed", error)
        false
    } finally {
        pen.destroy()
    }

    private fun charcoalArgs(canvas: Canvas, points: List<TouchPoint>, widthPx: Float, argb: Int): PenRenderArgs =
        PenRenderArgs()
            .setCreateArgs(ShapeCreateArgs().setMaxPressure(maxPressure))
            .setCanvas(canvas)
            .setPaint(paint)
            .setColor(argb)
            .setStrokeWidth(widthPx)
            .setPoints(points)
            .setScreenMatrix(android.graphics.Matrix())
            .setErase(false)

    private companion object {
        val SUPPORTED = setOf("pen", "ballpoint", "brush", "charcoal", "pencil", "calligraphy", "calligraphyLeft")
        // The square nib as the device's pen engine logs it.
        const val SQUARE_NIB_MIN_WIDTH = 0.001f
        const val SQUARE_NIB_PRESSURE_SENSITIVITY = 0.375f
        const val SQUARE_NIB_SMOOTH_LEVEL = 0.6f
        // The firmware's log shows it building the fountain pen three pixels wider than it is given.
        const val FIRMWARE_FOUNTAIN_EXTRA_PX = 3f
        // How much a ballpoint the app paints itself thins under a light hand.
        const val BALLPOINT_PRESSURE_SENSITIVITY = 0.3f
        // How many points either side even out a point's pressure and place.
        const val DAB_SMOOTHING = 4
        // Points this near each other differ by little more than the whole units they were saved in.
        const val SAVED_STEP_PX = 3f
        const val MAX_MARKER_PIXELS = 6_000_000L
        const val UNKNOWN_MARKER_PRESSURE = 0.5f
    }
}

/**
 * The stroke as a hand would have pressed it, when it was written with a finger, which has no
 * pressure to give: an ordinary hand's pressure, rising over the first stretch and falling over the
 * last as a pen set down and lifted does. Without it the engine's pens drew nothing for a finger,
 * and a plain line of one width stood in for the brush, the pencil and the rest.
 */
internal fun withHandPressure(kind: String, samples: FloatArray, widthPx: Float): FloatArray {
    if (kind !in PRESSED_PENS) return samples
    val count = samples.size / NATIVE_SAMPLE_STRIDE
    if (count < 2 || (0 until count).any { samples[it * NATIVE_SAMPLE_STRIDE + 2] >= 0f }) return samples
    val line = roundedLine(samples, count)
    val points = line.size / 2
    val along = FloatArray(points)
    for (index in 1 until points) {
        along[index] = along[index - 1] + kotlin.math.hypot(
            line[index * 2] - line[index * 2 - 2], line[index * 2 + 1] - line[index * 2 - 1])
    }
    val total = along[points - 1]
    val reach = minOf(widthPx * HAND_REACH, total / 2f).coerceAtLeast(0.001f)
    val pressed = FloatArray(points * NATIVE_SAMPLE_STRIDE) { Float.NaN }
    for (index in 0 until points) {
        val at = index * NATIVE_SAMPLE_STRIDE
        val t = (minOf(along[index], total - along[index]) / reach).coerceIn(0f, 1f)
        pressed[at] = line[index * 2]
        pressed[at + 1] = line[index * 2 + 1]
        pressed[at + 2] = HAND_PRESSURE * (HAND_TOUCH + (1f - HAND_TOUCH) * t * t * (3f - 2f * t))
    }
    return pressed
}

/**
 * The points of [samples] as x, y after x, y, on a rounded line through them. A finger is reported
 * far less often than the pen, and a wide band laid straight from point to point showed every corner.
 */
private fun roundedLine(samples: FloatArray, count: Int): FloatArray {
    fun raw(index: Int, axis: Int) = samples[index.coerceIn(0, count - 1) * NATIVE_SAMPLE_STRIDE + axis]
    // Saved in whole units, the points stand a little to either side of the line; its ends stay put.
    fun at(index: Int, axis: Int) = if (index <= 0 || index >= count - 1) raw(index, axis)
    else (raw(index - 1, axis) + 2f * raw(index, axis) + raw(index + 1, axis)) / 4f
    val out = ArrayList<Float>(count * 4)
    for (index in 0 until count - 1) {
        val length = kotlin.math.hypot(at(index + 1, 0) - at(index, 0), at(index + 1, 1) - at(index, 1))
        val steps = kotlin.math.ceil(length / HAND_STEP_PX).toInt().coerceIn(1, HAND_MOST_STEPS)
        for (step in 0 until steps) {
            val t = step / steps.toFloat()
            for (axis in 0..1) {
                val before = at(index - 1, axis)
                val from = at(index, axis)
                val to = at(index + 1, axis)
                val after = at(index + 2, axis)
                out += 0.5f * (2f * from + (to - before) * t + (2f * before - 5f * from + 4f * to - after) * t * t +
                    (3f * from - before - 3f * to + after) * t * t * t)
            }
        }
    }
    out += raw(count - 1, 0)
    out += raw(count - 1, 1)
    return out.toFloatArray()
}

/** How near each other the points of the rounded line stand, and how many at most between two of the finger's. */
private const val HAND_STEP_PX = 3f
private const val HAND_MOST_STEPS = 40

/** The pens that follow the hand's pressure, and the pressure of an ordinary hand, from 0 to 1. */
private val PRESSED_PENS = setOf("pen", "brush", "pencil", "charcoal", "calligraphy", "calligraphyLeft")
private const val HAND_PRESSURE = 0.6f
/** The share of it a stroke begins and ends with, and over how many of its widths it grows to the whole. */
private const val HAND_TOUCH = 0.35f
private const val HAND_REACH = 3f

/**
 * How wide the firmware's fountain pen draws at [pressure], from 0 to 1, when it is [full] wide.
 * Measured from its engine with the settings the firmware logs, at widths from 5 to 33 pixels: the
 * line follows the pressure to the power of 0.6 and never gets thinner than two pixels.
 */
internal fun fastPenWidth(full: Float, pressure: Float): Float =
    (full * 0.987f * Math.pow(pressure.coerceIn(0f, 1f).toDouble(), 0.6).toFloat()).coerceAtLeast(minOf(2f, full))
