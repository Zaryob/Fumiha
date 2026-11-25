package io.github.zaryob.fumiha

import android.graphics.Color
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.onyx.android.sdk.data.note.TouchPoint
import com.onyx.android.sdk.pen.RawInputCallback
import com.onyx.android.sdk.pen.TouchHelper
import com.onyx.android.sdk.pen.data.TouchPointList

/** Pen tools supported by the BOOX floating stylus bar and TouchHelper raw drawing engine. */
enum class OnyxPenTool(val toolId: String) {
    FOUNTAIN("fountain"),
    PENCIL("pencil"),
    BRUSH("brush"),
    MARKER("marker"),
    CHARCOAL("charcoal"),
    LASSO("lasso"),
    ERASER("eraser");

    companion object {
        fun fromToolId(id: String): OnyxPenTool = entries.firstOrNull { it.toolId == id } ?: FOUNTAIN
    }
}

internal fun OnyxPenTool.toTouchHelperStyle(): Int = when (this) {
    OnyxPenTool.FOUNTAIN -> TouchHelper.STROKE_STYLE_FOUNTAIN
    OnyxPenTool.PENCIL -> TouchHelper.STROKE_STYLE_PENCIL
    OnyxPenTool.BRUSH -> TouchHelper.STROKE_STYLE_NEO_BRUSH
    OnyxPenTool.MARKER -> TouchHelper.STROKE_STYLE_MARKER
    OnyxPenTool.CHARCOAL -> TouchHelper.STROKE_STYLE_CHARCOAL
    OnyxPenTool.LASSO -> TouchHelper.STROKE_STYLE_DASH
    OnyxPenTool.ERASER -> TouchHelper.STROKE_STYLE_DASH
}

internal fun computeStylusLimitAndExcludes(
    surfaceBounds: BooxRect,
    floatingOverlays: List<BooxRect>,
): Pair<BooxRect, List<BooxRect>> {
    if (!surfaceBounds.isValid) return BooxRect(0, 0, 0, 0) to emptyList()
    val excludes = floatingOverlays.mapNotNull { it.clipTo(surfaceBounds) }.distinct()
    return surfaceBounds to excludes
}

/**
 * Manages the Onyx `TouchHelper` low-latency stylus pipeline over a `SurfaceView` while keeping
 * floating Compose bars interactive through explicit `excludeRectList` bounds.
 */
internal class OnyxPenSession(
    private val surfaceView: SurfaceView,
    private val booxDisplay: BooxDisplay,
    private val onStrokeCommit: (pointsNormalized: List<Pair<Float, Float>>, tool: OnyxPenTool) -> Unit,
    private val onEraseCommit: (pointsNormalized: List<Pair<Float, Float>>) -> Unit,
    private val onRawStrokeActiveChanged: (Boolean) -> Unit = {},
) {
    private var touchHelper: TouchHelper? = null
    private var attached = false
    private var enabled = false
    private var palmLocked = false
    private var activeTool = OnyxPenTool.FOUNTAIN
    private var strokeWidthPx = 4f
    private var strokeColorArgb = Color.rgb(30, 29, 27)
    private var lastSurfaceBounds = BooxRect(0, 0, 0, 0)
    private var lastExcludes: List<BooxRect> = emptyList()

    private val surfaceCallback = object : SurfaceHolder.Callback {
        override fun surfaceCreated(holder: SurfaceHolder) {
            updateSurfaceBounds()
            if (enabled) reopenRawDrawing()
        }

        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            updateSurfaceBounds(BooxRect(0, 0, width, height))
        }

        override fun surfaceDestroyed(holder: SurfaceHolder) {
            detach()
        }
    }

    private val rawCallback = object : RawInputCallback() {
        override fun onBeginRawDrawing(shortcutDrawing: Boolean, touchPoint: TouchPoint) {
            onRawStrokeActiveChanged(true)
        }

        override fun onEndRawDrawing(outLimitRegion: Boolean, touchPoint: TouchPoint) {
            onRawStrokeActiveChanged(false)
        }

        override fun onRawDrawingTouchPointMoveReceived(touchPoint: TouchPoint) = Unit

        override fun onRawDrawingTouchPointListReceived(touchPointList: TouchPointList) {
            val normalized = normalizePoints(touchPointList.points.orEmpty())
            if (normalized.size >= 2) {
                onStrokeCommit(normalized, activeTool)
            }
        }

        override fun onBeginRawErasing(shortcutErasing: Boolean, touchPoint: TouchPoint) {
            onRawStrokeActiveChanged(true)
        }

        override fun onEndRawErasing(outLimitRegion: Boolean, touchPoint: TouchPoint) {
            onRawStrokeActiveChanged(false)
        }

        override fun onRawErasingTouchPointMoveReceived(touchPoint: TouchPoint) = Unit

        override fun onRawErasingTouchPointListReceived(touchPointList: TouchPointList) {
            val normalized = normalizePoints(touchPointList.points.orEmpty())
            if (normalized.size >= 2) {
                onEraseCommit(normalized)
            }
        }
    }

    fun attach() {
        if (attached) return
        attached = true
        surfaceView.setZOrderOnTop(true)
        surfaceView.holder.setFormat(android.graphics.PixelFormat.TRANSPARENT)
        surfaceView.holder.addCallback(surfaceCallback)
        booxDisplay.enablePenPost(surfaceView)
        touchHelper = runCatching { TouchHelper.create(surfaceView, rawCallback) }.getOrNull()
        updateSurfaceBounds()
    }

    fun updateOverlays(overlayBoundsInSurface: List<BooxRect>) {
        lastExcludes = overlayBoundsInSurface
        applyLimitRect()
    }

    fun configureStyle(tool: OnyxPenTool, widthPx: Float, colorArgb: Int, palmLock: Boolean) {
        activeTool = tool
        strokeWidthPx = widthPx.coerceIn(1f, 36f)
        strokeColorArgb = colorArgb
        palmLocked = palmLock
        runCatching {
            touchHelper?.apply {
                setStrokeStyle(tool.toTouchHelperStyle())
                setStrokeWidth(strokeWidthPx)
                setStrokeColor(strokeColorArgb)
            }
        }
        syncPalmLockRegion()
    }

    fun setDrawingEnabled(shouldDraw: Boolean) {
        enabled = shouldDraw
        if (shouldDraw) {
            reopenRawDrawing()
        } else {
            pause()
        }
    }

    fun pause() {
        runCatching {
            touchHelper?.setRawDrawingEnabled(false)
            booxDisplay.releasePalmLock()
        }
    }

    fun resume() {
        if (!enabled) return
        runCatching {
            applyLimitRect()
            touchHelper?.setRawDrawingEnabled(true)
            touchHelper?.setRawDrawingRenderEnabled(activeTool != OnyxPenTool.LASSO && activeTool != OnyxPenTool.ERASER)
            syncPalmLockRegion()
        }
    }

    fun detach() {
        if (!attached) return
        attached = false
        runCatching {
            booxDisplay.releasePalmLock()
            surfaceView.holder.removeCallback(surfaceCallback)
            touchHelper?.setRawDrawingEnabled(false)
            touchHelper?.closeRawDrawing()
        }
        touchHelper = null
    }

    private fun reopenRawDrawing() {
        val helper = touchHelper ?: return
        if (!lastSurfaceBounds.isValid) {
            updateSurfaceBounds()
        }
        if (!lastSurfaceBounds.isValid) return
        val (limit, excludes) = computeStylusLimitAndExcludes(lastSurfaceBounds, lastExcludes)
        runCatching {
            helper.closeRawDrawing()
            helper
                .setStrokeStyle(activeTool.toTouchHelperStyle())
                .setStrokeWidth(strokeWidthPx)
                .setStrokeColor(strokeColorArgb)
                .setLimitRect(limit.toAndroidRect(), excludes.map { it.toAndroidRect() })
                .openRawDrawing()
            helper.setRawDrawingRenderEnabled(activeTool != OnyxPenTool.LASSO && activeTool != OnyxPenTool.ERASER)
            helper.setRawDrawingEnabled(true)
        }
        syncPalmLockRegion()
    }

    private fun updateSurfaceBounds(explicit: BooxRect? = null) {
        val next = explicit ?: BooxRect(0, 0, surfaceView.width, surfaceView.height)
        if (!next.isValid || next == lastSurfaceBounds) return
        lastSurfaceBounds = next
        applyLimitRect()
    }

    private fun applyLimitRect() {
        val helper = touchHelper ?: return
        if (!lastSurfaceBounds.isValid) return
        val (limit, excludes) = computeStylusLimitAndExcludes(lastSurfaceBounds, lastExcludes)
        runCatching {
            helper.setLimitRect(limit.toAndroidRect(), excludes.map { it.toAndroidRect() })
        }
        syncPalmLockRegion()
    }

    private fun syncPalmLockRegion() {
        if (palmLocked && enabled && lastSurfaceBounds.isValid) {
            booxDisplay.applyPalmLock(lastSurfaceBounds, lastExcludes)
        } else {
            booxDisplay.releasePalmLock()
        }
    }

    private fun normalizePoints(points: List<TouchPoint>): List<Pair<Float, Float>> {
        val width = surfaceView.width.toFloat()
        val height = surfaceView.height.toFloat()
        if (width <= 0f || height <= 0f) return emptyList()
        return points.map { point ->
            (point.x / width).coerceIn(0f, 1f) to (point.y / height).coerceIn(0f, 1f)
        }
    }
}
