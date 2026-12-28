package io.github.zaryob.fumiha.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.toSize

/** A cover in the window. [ground] is the colour it lies on where that is not the screen's paper. */
class CoverPlace(val bounds: Rect, val visible: Boolean, val ground: Color?)

/**
 * Where the covers on the screen stand, for as long as they are on it. The same thing may have more
 * than one cover there, each in a spot of its own; a cover in one of the [foremost] spots goes before the others.
 */
class CoverPlaces<T : Any>(private val foremost: Set<String> = emptySet()) {
    private class Cover<T>(val of: T, val spot: String) {
        var place: CoverPlace? = null
    }

    private val covers = LinkedHashSet<Cover<T>>()

    /** What has its cover in the air: the cover is not drawn in the place it is to land on until it does. */
    var lifted by mutableStateOf<T?>(null)

    /** The cover of [of] in [spot], seen or not. */
    fun inSpot(of: T, spot: String): CoverPlace? = covers.lastOrNull { it.of == of && it.spot == spot }?.place

    /** The cover of [of] that can be seen now; of two, the one that came last, which lies over the other. */
    fun at(of: T): CoverPlace? = foremostOf(of)?.place

    private fun foremostOf(of: T): Cover<T>? {
        val seen = covers.filter { it.of == of && it.place?.visible == true }
        return seen.lastOrNull { it.spot in foremost } ?: seen.lastOrNull()
    }

    /** Keeps where this cover of [of] stands. Where nothing may move there is no need to know. */
    @Composable
    fun placed(modifier: Modifier, of: T, spot: String = "", ground: Color? = null): Modifier {
        if (!LocalMotion.current) return modifier
        val cover = remember(of, spot) { Cover(of, spot) }
        DisposableEffect(cover) {
            covers += cover
            onDispose { covers -= cover }
        }
        return modifier.onGloballyPositioned {
            val seen = it.boundsInWindow()
            cover.place = CoverPlace(Rect(it.positionInWindow(), it.size.toSize()), seen.width > 0f && seen.height > 0f, ground)
        }.drawWithContent { if (lifted != of || foremostOf(of) !== cover) drawContent() }
    }
}
