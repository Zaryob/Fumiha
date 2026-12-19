package io.github.zaryob.fumiha.prototype.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import io.github.zaryob.fumiha.prototype.data.DemoBook
import io.github.zaryob.fumiha.prototype.ui.LocalMotion
import io.github.zaryob.fumiha.prototype.ui.Motion
import kotlin.math.roundToInt

/**
 * A book opening from its cover: the cover grows from where it stood on the shelf to fill the
 * screen, and fades as the book comes up under it. The library keeps where each cover is; a touch
 * that opens one starts it, and [BookOpeningOverlay], drawn over everything at the app's root, plays it.
 */
object BookOpening {
    private val covers = HashMap<Int, Rect>()
    internal var opening by mutableStateOf<Opening?>(null)

    internal class Opening(val book: DemoBook, val from: Rect, val color: Boolean, val images: CatalogCovers?)

    /** Where a cover stands in the window, kept as it is laid out. */
    internal fun Modifier.coverPlace(id: Int): Modifier = onGloballyPositioned { covers[id] = it.boundsInWindow() }

    internal fun start(book: DemoBook, color: Boolean, images: CatalogCovers?) {
        val from = covers[book.id]?.takeIf { it.width > 0f && it.height > 0f } ?: return
        opening = Opening(book, from, color, images)
    }
}

@Composable
fun BookOpeningOverlay() {
    val opening = BookOpening.opening ?: return
    if (!LocalMotion.current) {
        BookOpening.opening = null
        return
    }
    val progress = remember(opening) { Animatable(0f) }
    LaunchedEffect(opening) {
        progress.animateTo(1f, tween(Motion.LONG, easing = Motion.Standard))
        BookOpening.opening = null
    }
    var origin by remember { mutableStateOf<Offset?>(null) }
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }) {
        val here = origin ?: return@BoxWithConstraints
        val full = Rect(here, androidx.compose.ui.geometry.Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()))
        val p = progress.value
        val now = lerp(opening.from, full, p).translate(-here.x, -here.y)
        val density = LocalDensity.current
        Box(
            Modifier
                .offset { IntOffset(now.left.roundToInt(), now.top.roundToInt()) }
                .size(with(density) { now.width.toDp() }, with(density) { now.height.toDp() })
                // Whole while it grows, then gone as the book shows under it.
                .graphicsLayer { alpha = if (p < 0.55f) 1f else (1f - (p - 0.55f) / 0.45f).coerceIn(0f, 1f) },
        ) {
            CompositionLocalProvider(LocalCatalogCovers provides opening.images) {
                BookCover(opening.book, opening.color, Modifier.fillMaxSize(), padding = with(density) { (now.width * 0.07f).toDp() })
            }
        }
    }
}
