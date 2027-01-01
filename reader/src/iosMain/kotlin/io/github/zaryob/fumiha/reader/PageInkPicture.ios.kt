package io.github.zaryob.fumiha.reader

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.create

/**
 * The handwriting on the page in sight, kept so that a picture of it can go with the page as it
 * is turned. The page itself is a view of the system's, and a picture taken of that view has none
 * of the handwriting, which is drawn over it here: without this the writing was gone a moment
 * before its page left, and the next page's writing lay on the page that was leaving.
 */
object PageInkPicture {
    private var owner: Any? = null
    private var draw: (DrawScope.() -> Unit)? = null
    private var size: IntSize = IntSize.Zero
    private var density: Density = Density(1f)
    private var origin: Offset = Offset.Zero

    /** True from the moment a page is held for its turn until it has left: the writing is not drawn meanwhile. */
    var held by mutableStateOf(false)
        private set

    internal fun show(by: Any, size: IntSize, density: Density, draw: (DrawScope.() -> Unit)?) {
        owner = by
        this.size = size
        this.density = density
        this.draw = draw
    }

    internal fun place(by: Any, at: Offset) {
        if (owner == null || owner === by) origin = at
    }

    internal fun forget(by: Any) {
        if (owner === by) {
            owner = null
            draw = null
        }
    }

    /** Where the writing lies in the window, in pixels: left, top, width, height. */
    fun frame(): List<Double> = listOf(origin.x.toDouble(), origin.y.toDouble(), size.width.toDouble(), size.height.toDouble())

    /** The curl can need the current strokes before Compose has drawn its next frame. */
    fun currentBitmap(): ImageBitmap? {
        val strokes = draw ?: return null
        if (size.width <= 0 || size.height <= 0) return null
        return runCatching {
            val bitmap = ImageBitmap(size.width, size.height)
            CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(bitmap), size.toSize()) { strokes() }
            bitmap
        }.getOrNull()
    }

    /** The writing as a picture with nothing behind it, or null where the page has none. Holds the writing back until [release]. */
    @OptIn(ExperimentalForeignApi::class)
    fun take(): NSData? {
        val picture = runCatching {
            val bitmap = currentBitmap() ?: return@runCatching null
            val bytes = org.jetbrains.skia.Image.makeFromBitmap(bitmap.asSkiaBitmap()).encodeToData()?.bytes
            bytes?.takeIf { it.isNotEmpty() }?.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
        }.getOrNull()
        held = true
        return picture
    }

    /** The page has left, or was not turned after all: the writing is drawn again. */
    fun release() {
        held = false
    }
}
