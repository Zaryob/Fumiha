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

/**
 * Where the covers of notebooks stand on the screen, whichever list or shelf they are on, and which
 * notebook's page is ready: what the opening and closing of a notebook's cover needs to know.
 */
object NotebookCovers {
    /** A cover in the window. [ground] is the colour it lies on where that is not the screen's paper. */
    class Place(val bounds: Rect, val visible: Boolean, val ground: Color?)

    private class Cover(val id: String) {
        var place: Place? = null
    }

    private val covers = LinkedHashSet<Cover>()

    /** The notebook whose cover is in the air: it is not drawn in its place until it lands there. */
    var lifted by mutableStateOf<String?>(null)

    /** The notebooks whose page has been ready to be seen since a cover last began to open. */
    val pagesReady = HashSet<String>()

    /** The cover of notebook [id] that can be seen now; of two, the one that came last, which lies over the other. */
    fun at(id: String): Place? = covers.lastOrNull { it.id == id && it.place?.visible == true }?.place

    /** Keeps where this cover of notebook [id] stands. Where nothing may move there is no need to know. */
    @Composable
    internal fun placed(modifier: Modifier, id: String, ground: Color?): Modifier {
        if (!LocalMotion.current) return modifier
        val cover = remember(id) { Cover(id) }
        DisposableEffect(cover) {
            covers += cover
            onDispose { covers -= cover }
        }
        return modifier.onGloballyPositioned {
            val seen = it.boundsInWindow()
            cover.place = Place(Rect(it.positionInWindow(), it.size.toSize()), seen.width > 0f && seen.height > 0f, ground)
        }.drawWithContent { if (lifted != id) drawContent() }
    }
}

/** This is the cover of notebook [id], lying on [ground]: the notebook opens from here and closes to here. */
@Composable
fun Modifier.notebookCoverPlace(id: String, ground: Color? = null): Modifier = NotebookCovers.placed(this, id, ground)
