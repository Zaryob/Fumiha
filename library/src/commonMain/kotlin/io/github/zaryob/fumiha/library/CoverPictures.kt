package io.github.zaryob.fumiha.library

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Things kept by the id of their book, as many as [limit] holds by their [size]. What was asked for
 * or kept longest ago gives way first.
 */
internal class KeptByBook<T : Any>(private val limit: Long, private val size: (T) -> Long) {
    // In the order of use, the last used at the end.
    private val held = LinkedHashMap<Int, T>()
    private var total = 0L

    operator fun get(id: Int): T? {
        val it = held.remove(id) ?: return null
        held[id] = it
        return it
    }

    operator fun set(id: Int, value: T) {
        remove(id)
        val takes = size(value)
        if (takes > limit) return
        held[id] = value
        total += takes
        while (total > limit) remove(held.keys.first())
    }

    fun remove(id: Int) {
        held.remove(id)?.let { total -= size(it) }
    }
}

/**
 * The covers the library has shown since the app was started, so that one shown again has its picture
 * from its first frame, before it is read anew. Used from the main thread only.
 */
internal object CoverPictures {
    private val kept = KeptByBook<ImageBitmap>(limit = 32L * 1024 * 1024) { it.width * it.height * 4L }

    fun of(id: Int): ImageBitmap? = kept[id]

    /** Keeps the cover just read for book [id]; a book that has none any more loses the one it had. */
    suspend fun keep(id: Int, picture: ImageBitmap?) {
        if (picture == null) kept.remove(id) else kept[id] = withContext(Dispatchers.Default) { picture.small() }
    }
}

/** As large as a cover is drawn on the library's pages; the pictures in the files can be many times that. */
private const val KEPT_EDGE = 640

private fun ImageBitmap.small(): ImageBitmap {
    val size = fitted(width, height, KEPT_EDGE)
    if (size.width == width && size.height == height) return this
    return ImageBitmap(size.width, size.height).also {
        Canvas(it).drawImageRect(this, dstSize = size, paint = Paint().apply { filterQuality = FilterQuality.Medium })
    }
}

/** The size of a [width] by [height] picture with neither side longer than [edge]. It is never made larger. */
internal fun fitted(width: Int, height: Int, edge: Int): IntSize {
    val scale = edge.toFloat() / maxOf(width, height)
    if (scale >= 1f) return IntSize(width, height)
    return IntSize((width * scale).roundToInt().coerceAtLeast(1), (height * scale).roundToInt().coerceAtLeast(1))
}
