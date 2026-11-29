package io.github.zaryob.fumiha

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import com.onyx.android.sdk.data.note.TouchPoint
import com.onyx.android.sdk.data.note.ShapeCreateArgs
import com.onyx.android.sdk.pen.NeoBrushPenWrapper
import com.onyx.android.sdk.pen.NeoCharcoalPenV2Wrapper
import com.onyx.android.sdk.pen.NeoCharcoalPenWrapper
import com.onyx.android.sdk.pen.NeoFountainPenWrapper
import com.onyx.android.sdk.pen.NeoMarkerPenWrapper
import com.onyx.android.sdk.pen.NeoPenConfig
import com.onyx.android.sdk.pen.NeoPencilPen
import com.onyx.android.sdk.pen.PencilNeoPenRender
import com.onyx.android.sdk.pen.PenRenderArgs
import io.github.zaryob.fumiha.prototype.reader.NATIVE_SAMPLE_STRIDE
import io.github.zaryob.fumiha.prototype.reader.NativeStrokeRenderer

/**
 * Redraws saved fountain, brush, charcoal and marker strokes with the same BOOX pen engine that
 * paints the hardware preview, so a stroke keeps its shape when the preview layer is released.
 * The ballpoint shares the fountain pen's engine and the pencil the grained charcoal, as on the
 * firmware. Strokes saved without pressure and any engine failure fall back to the built-in
 * renderer.
 */
internal class OnyxStrokeRenderer(
    private val maxPressure: Float,
    // The marker engine widens the band with pen pressure. That only matches what was drawn when
    // the firmware painted the live stroke; where the app paints it at a fixed width, the saved
    // stroke keeps that even band instead of turning into an uneven one on release.
    private val engineMarker: Boolean = true,
    // The screen's density, which the pencil's grain is scaled by.
    private val dpi: Float = 320f,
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

    override fun draw(canvas: Canvas, kind: String, samples: FloatArray, widthPx: Float, argb: Int): Boolean {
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
        val points = ArrayList<TouchPoint>(count)
        var tilted = false
        for (index in 0 until count) {
            val at = index * NATIVE_SAMPLE_STRIDE
            val pressure = samples[at + 2]
            if (pressure < 0f) return false
            val tiltX = samples[at + 3]
            val tiltY = samples[at + 4]
            points += if (kind == "pencil" && !tiltX.isNaN() && !tiltY.isNaN()) {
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
                // The firmware's pencil widens as the pen leans; a stroke that kept its tilt is
                // redrawn the same way so it does not shrink once the page is repainted.
                "pencil" -> if (!drawPencil(canvas, points, widthPx, argb, tilted)) {
                    NeoCharcoalPenV2Wrapper.drawNormalStroke(charcoalArgs(canvas, points, widthPx, argb).setTiltEnabled(tilted))
                }
                "charcoal" -> NeoCharcoalPenWrapper.drawNormalStroke(
                    PenRenderArgs()
                        .setCreateArgs(ShapeCreateArgs().setMaxPressure(maxPressure))
                        .setCanvas(canvas)
                        .setPaint(paint)
                        .setColor(argb)
                        .setStrokeWidth(widthPx)
                        .setPoints(points)
                        .setScreenMatrix(android.graphics.Matrix())
                        .setErase(false),
                )
                else -> {
                    // The firmware's log shows it building the fountain pen three pixels wider
                    // than the width it is given; the saved stroke is drawn as wide as that.
                    val width = if (engineMarker) widthPx + FIRMWARE_FOUNTAIN_EXTRA_PX else widthPx
                    NeoFountainPenWrapper.drawStroke(canvas, paint, points, 1f, width, maxPressure, false)
                }
            }
            true
        } catch (error: Throwable) {
            failed = true
            false
        }
    }

    /**
     * The firmware writes the ballpoint with its fast fountain pen at a low pressure sensitivity
     * and three pixels wider than asked, so the line it shows is nearly even. The saved stroke is
     * drawn as that even line; the full-pressure fountain engine made a thin ballpoint visibly
     * thinner or fatter once the page was repainted.
     */
    private fun drawBallpoint(canvas: Canvas, samples: FloatArray, count: Int, widthPx: Float, argb: Int): Boolean {
        if (count < 2) return false
        val path = android.graphics.Path()
        for (index in 0 until count) {
            val x = samples[index * NATIVE_SAMPLE_STRIDE]
            val y = samples[index * NATIVE_SAMPLE_STRIDE + 1]
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        paint.color = argb
        paint.strokeWidth = if (engineMarker) widthPx + FIRMWARE_FOUNTAIN_EXTRA_PX else widthPx
        canvas.drawPath(path, paint)
        return true
    }

    /**
     * The pencil's grain as the device's own reader draws a saved pencil stroke: its pencil pen on
     * the grained charcoal engine, laid down through the pen's brush masks.
     */
    private fun drawPencil(canvas: Canvas, points: List<TouchPoint>, widthPx: Float, argb: Int, tilted: Boolean): Boolean {
        val config = NeoPencilPen.Companion.defaultPenConfig().apply {
            type = NeoPenConfig.NEOPEN_PEN_TYPE_CHARCOAL_V2
            width = widthPx
            color = argb
            pressureSensitivity = 0f
            velocitySensitivity = 0f
            maxTouchPressure = maxPressure
            dpi = this@OnyxStrokeRenderer.dpi
            displayScaleX = 1f
            displayScaleY = 1f
            tiltEnabled = tilted
        }
        val pen = NeoPencilPen.Companion.create(config) ?: return false
        val render = PencilNeoPenRender(pen)
        return try {
            render.render(canvas, paint, points)
            true
        } finally {
            render.destroyPen()
        }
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
        val SUPPORTED = setOf("pen", "ballpoint", "brush", "charcoal", "pencil")
        const val FIRMWARE_FOUNTAIN_EXTRA_PX = 3f
        const val MAX_MARKER_PIXELS = 6_000_000L
        const val UNKNOWN_MARKER_PRESSURE = 0.5f
    }
}
