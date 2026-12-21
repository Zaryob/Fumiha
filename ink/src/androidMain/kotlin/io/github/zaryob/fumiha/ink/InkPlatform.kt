package io.github.zaryob.fumiha.ink

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Told the window area a stroke or shape being drawn by the app now covers, and null when it ends,
 * so an E Ink panel can update just that area quickly while the pen moves.
 */
fun interface InkPreviewFrame {
    fun onPreview(area: android.graphics.Rect?)
}

val LocalInkPreviewFrame = staticCompositionLocalOf<InkPreviewFrame?> { null }

/**
 * Redraws a saved stroke with the device's own pen engine so it keeps the look of the hardware
 * preview. [samples] packs [NATIVE_SAMPLE_STRIDE] values per point: x and y in pixels, normalised
 * pressure (-1 when absent) and the pen's tilt (NaN when absent).
 * Returning false falls back to the built-in renderer.
 */
fun interface NativeStrokeRenderer {
    fun draw(canvas: android.graphics.Canvas, kind: String, samples: FloatArray, widthPx: Float, argb: Int): Boolean
}

val LocalNativeStrokeRenderer = staticCompositionLocalOf<NativeStrokeRenderer?> { null }

/** Each sample handed to the native renderer: x, y, pressure (-1 if none), tilt x and y (NaN if none). */
const val NATIVE_SAMPLE_STRIDE = 5
