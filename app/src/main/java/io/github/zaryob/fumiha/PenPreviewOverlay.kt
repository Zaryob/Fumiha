package io.github.zaryob.fumiha

import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.RectF
import android.view.SurfaceHolder
import android.view.SurfaceView
import io.github.zaryob.fumiha.prototype.data.InkProjection
import io.github.zaryob.fumiha.prototype.data.READER_INK_HEIGHT
import io.github.zaryob.fumiha.prototype.data.READER_INK_WIDTH
import io.github.zaryob.fumiha.prototype.data.buildShapeStrokePoints
import io.github.zaryob.fumiha.prototype.data.shapeDashIntervals
import io.github.zaryob.fumiha.prototype.data.snapLinearMarkPoints
import io.github.zaryob.fumiha.prototype.reader.NativeInkPreview

/** The tools whose stroke the firmware does not draw while the pen moves, so the app previews it. */
internal val PREVIEWED_PEN_TOOLS = setOf("shapes", "underline", "strike")

/**
 * Draws a shape or mark that is still being dragged on its own transparent surface above the page.
 *
 * The pen engine's surface sits behind the app's window, so a preview drawn by the app went through
 * a redraw and an ordinary panel refresh of the whole page for every move of the pen, and trailed
 * it. On this surface only the area the preview covers, and covered a frame ago, is redrawn.
 */
internal class PenPreviewOverlay(
    private val density: Float,
    // Puts an area of a view on the panel. While the pen engine holds the screen the panel does not
    // take a surface's new frame by itself; the handwriting repaint is what shows it.
    private val repaint: (SurfaceView, Rect) -> Unit = { _, _ -> },
) : SurfaceHolder.Callback {
    private var frames = 0
    private var surface: SurfaceView? = null
    private var ready = false
    private var lastArea: Rect? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    fun attach(view: SurfaceView) {
        if (surface === view) return
        surface = view
        view.setZOrderMediaOverlay(true)
        view.holder.setFormat(PixelFormat.TRANSLUCENT)
        view.holder.addCallback(this)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        ready = true
        clearAll(holder)
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = clearAll(holder)

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        ready = false
        lastArea = null
    }

    /** Shows [preview] in [projection]'s place on the page, or clears the surface when it is null. */
    @Synchronized
    fun draw(preview: NativeInkPreview?, projection: InkProjection?, dash: String) {
        val holder = surface?.holder ?: return
        if (!ready) {
            android.util.Log.i("FumihaInk", "preview overlay not ready")
            return
        }
        val points = if (preview != null && projection != null) displayPoints(preview, projection) else emptyList()
        val width = (preview?.width ?: 0f) * density
        val area = if (points.isEmpty()) null else {
            val margin = width + 6f * density
            RectF(points.minOf { it.first }, points.minOf { it.second }, points.maxOf { it.first }, points.maxOf { it.second })
                .apply { inset(-margin, -margin) }
                .let { Rect(it.left.toInt(), it.top.toInt(), it.right.toInt() + 1, it.bottom.toInt() + 1) }
        }
        val dirty = Rect().apply {
            lastArea?.let { union(it) }
            area?.let { union(it) }
        }
        if (dirty.isEmpty) return
        val canvas = runCatching { holder.lockCanvas(dirty) }.getOrNull() ?: return
        try {
            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            if (preview != null && points.size > 1) {
                paint.color = parseColor(preview.color)
                paint.strokeWidth = width.coerceAtLeast(1f)
                paint.pathEffect = shapeDashIntervals(dash.takeIf { preview.tool == "shapes" }.orEmpty(), paint.strokeWidth)
                    ?.let { DashPathEffect(it, 0f) }
                val path = Path()
                points.forEachIndexed { index, (x, y) -> if (index == 0) path.moveTo(x, y) else path.lineTo(x, y) }
                canvas.drawPath(path, paint)
            }
        } finally {
            holder.unlockCanvasAndPost(canvas)
        }
        lastArea = area
        surface?.let { repaint(it, Rect(dirty)) }
        frames = if (preview == null) 0 else frames + 1
        if (preview == null || frames % 10 == 1) {
            android.util.Log.i("FumihaInk", "preview overlay frame=$frames area=$dirty points=${points.size}")
        }
    }

    private fun clearAll(holder: SurfaceHolder) {
        val canvas = runCatching { holder.lockCanvas() }.getOrNull() ?: return
        try {
            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        } finally {
            holder.unlockCanvasAndPost(canvas)
        }
        lastArea = null
    }

    private fun displayPoints(preview: NativeInkPreview, projection: InkProjection): List<Pair<Float, Float>> {
        val ink = preview.points.map { it.x to it.y }
        val shaped = when {
            ink.size < 2 -> ink
            preview.tool == "shapes" -> buildShapeStrokePoints(preview.shape, ink.first(), ink.last())
            preview.tool == "underline" || preview.tool == "strike" -> snapLinearMarkPoints(ink, preview.tool)
            else -> ink
        }
        return shaped.map { (x, y) ->
            projection.left + x / READER_INK_WIDTH * projection.width to projection.top + y / READER_INK_HEIGHT * projection.height
        }
    }

    private fun parseColor(hex: String): Int = runCatching {
        Color.parseColor(if (hex.length == 4) "#" + hex.drop(1).map { "$it$it" }.joinToString("") else hex)
    }.getOrDefault(Color.BLACK)
}
