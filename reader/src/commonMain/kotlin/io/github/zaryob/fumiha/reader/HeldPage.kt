package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import io.github.zaryob.fumiha.state.UiState
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * The page of the book beside, as it stood at [at] in the window when the book it was beside was
 * closed, with the colour its margins have. Its book is opened again in the whole reader, which takes a second; the picture stays on
 * the paper until that page is drawn, so the reader never looks at an empty screen.
 */
class HeldPage(val book: Int, val picture: ImageBitmap, val at: Offset, val paper: Color) {
    /** The book's page has been drawn under the picture. */
    var drawn by mutableStateOf(false)
}

/** How long the picture stays for a page that never comes. */
private const val HELD_PAGE_LIMIT_MS = 4_000L

/** Frames between a page that says it is laid out and one seen on the screen. */
private const val HELD_PAGE_FRAMES = 3

@Composable
fun HeldPageOverlay(state: UiState, held: HeldPage?, done: () -> Unit) {
    if (held == null) return
    // Another book, an error or the library is not what the picture stands for.
    val wanted = state.s("screen") == "reader" && state.i("r.book") == held.book && !state.b("r.err")
    LaunchedEffect(held, wanted, held.drawn) {
        if (wanted) {
            if (held.drawn) repeat(HELD_PAGE_FRAMES) { withFrameNanos { } } else delay(HELD_PAGE_LIMIT_MS)
        }
        done()
    }
    if (!wanted) return
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(
        Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }
            .background(held.paper).testTag("held-page"),
    ) {
        val density = LocalDensity.current
        Image(
            held.picture, contentDescription = null, contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .offset { IntOffset((held.at.x - origin.x).roundToInt(), (held.at.y - origin.y).roundToInt()) }
                .size(with(density) { held.picture.width.toDp() }, with(density) { held.picture.height.toDp() }),
        )
    }
}
