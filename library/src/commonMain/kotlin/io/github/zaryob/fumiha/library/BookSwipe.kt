package io.github.zaryob.fumiha.library

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import io.github.zaryob.fumiha.core.ui.BACK_MS
import io.github.zaryob.fumiha.core.ui.BackSwipe
import io.github.zaryob.fumiha.core.ui.LeftPage
import io.github.zaryob.fumiha.core.ui.LocalBackSwipe
import io.github.zaryob.fumiha.core.ui.LocalCloth
import io.github.zaryob.fumiha.core.ui.LocalMotion
import io.github.zaryob.fumiha.core.ui.Motion
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.SeenBeneath
import io.github.zaryob.fumiha.core.ui.ShelfPicture
import io.github.zaryob.fumiha.core.ui.drawPageAside
import io.github.zaryob.fumiha.library.resources.Res
import io.github.zaryob.fumiha.library.resources.catalog_supported_formats
import io.github.zaryob.fumiha.state.UiState
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

/** What a book's page drawn aside does now. */
internal enum class BookAside { FOLLOWS, FALLS_BACK, LEAVES, ENDS }

/** The same for a gesture that is [active] or over, on [screen], where Back was to lead to [below]. */
internal fun bookAside(active: Boolean, screen: String, below: String): BookAside = when {
    screen == "reader" -> if (active) BookAside.FOLLOWS else BookAside.FALLS_BACK
    screen == below -> BookAside.LEAVES
    else -> BookAside.ENDS
}

/**
 * The page of the open book drawn aside by a Back gesture, with the library underneath. What moves is
 * the picture the book's cover would close over: the reader stays as it is behind it, and is there
 * again when the gesture is given up.
 */
internal object BookSwipe {
    class Aside(val below: UiState, val page: ShelfPicture, val shots: List<LeftPage.Shot>, val ground: Color, private val swipe: BackSwipe) {
        var does by mutableStateOf(BookAside.FOLLOWS)
            private set
        var kept by mutableFloatStateOf(1f)
        var gone by mutableFloatStateOf(0f)
        var belowDrawn = false
        private var from = 0f
        private var leant = 0f
        val fromRight = swipe.fromRight
        val progress: Float get() = if (does == BookAside.FOLLOWS) swipe.progress else from * kept
        val lean: Float get() = if (does == BookAside.FOLLOWS) swipe.lean else leant

        fun go(next: BookAside) {
            if (next == does) return
            from = progress
            leant = lean
            kept = 1f
            does = next
        }
    }

    var aside by mutableStateOf<Aside?>(null)
        private set

    fun update(state: UiState, layout: BackLayout, swipe: BackSwipe?, motion: Boolean) {
        val now = aside
        if (now != null) {
            // Once it leaves it is only a picture over the library, whatever is done there.
            val next = if (now.does == BookAside.LEAVES && state.s("screen") != "reader") BookAside.LEAVES
                else bookAside(swipe?.active == true, state.s("screen"), now.below.s("screen"))
            if (!motion || next == BookAside.ENDS) end() else now.go(next)
            return
        }
        if (!motion || swipe?.active != true || BookOpening.opening != null) return
        val below = state.beneathBook(layout) ?: return
        val page = LeftPage.picture.drawn ?: return
        BookClosing.end()
        LeftPage.carry()
        // A view of the system's leaves a hole in the page's picture there, through which its own picture is seen.
        if (libraryOnIos) page.layer.compositingStrategy = CompositingStrategy.Offscreen
        aside = Aside(below, page, LeftPage.shots, LeftPage.ground, swipe)
    }

    /** The library is touched: what is still on its way out is gone at once. */
    fun touched() {
        if (aside?.does == BookAside.LEAVES) end()
    }

    fun end() {
        if (aside == null) return
        aside = null
        LeftPage.putDown()
    }
}

/** Draws the open book's page aside with a Back gesture, over what it leads to. */
@Composable
internal fun BookSwipeOverlay(state: UiState) {
    BookSwipe.update(state, backLayout(), LocalBackSwipe.current, LocalMotion.current)
    val aside = BookSwipe.aside ?: return
    val below = rememberGraphicsLayer()
    val whole = rememberGraphicsLayer()
    DisposableEffect(aside) { onDispose { if (BookSwipe.aside === aside) BookSwipe.end() } }
    LaunchedEffect(aside, aside.does) {
        when (aside.does) {
            BookAside.FALLS_BACK -> animate(1f, 0f, animationSpec = tween(BACK_MS, easing = Motion.Enter)) { left, _ -> aside.kept = left }
            BookAside.LEAVES -> animate(0f, 1f, animationSpec = tween(BACK_MS, easing = LinearEasing)) { at, _ -> aside.gone = at }
            else -> return@LaunchedEffect
        }
        if (BookSwipe.aside === aside) BookSwipe.end()
    }
    val window = LocalWindowInfo.current.containerSize
    if (window.width <= 0 || window.height <= 0) return
    // The library reaches to the window's edges in its paper's colour.
    val paper = Paper
    OverWindow(window) { Canvas(Modifier.fillMaxSize()) { drawRect(paper) } }
    if (aside.does == BookAside.FOLLOWS) {
        val formats = stringResource(Res.string.catalog_supported_formats)
        SeenBeneath(below, { aside.belowDrawn = true }, Modifier.fillMaxSize()) {
            CompositionLocalProvider(
                LocalStateBeneath provides aside.below, LocalCloth provides libraryCloth(aside.below),
                LocalCatalogCovers provides (BookClosing.images ?: LocalCatalogCovers.current),
            ) { LibraryScreen(aside.below, formats) }
        }
    } else Spacer(Modifier.fillMaxSize().drawBehind { if (aside.belowDrawn) drawLayer(below) })
    OverWindow(window) {
        Canvas(Modifier.fillMaxSize()) {
            whole.record {
                drawRect(aside.ground)
                aside.shots.forEach {
                    drawImage(
                        it.picture, dstOffset = IntOffset(it.at.left.roundToInt(), it.at.top.roundToInt()),
                        dstSize = IntSize(it.at.width.roundToInt(), it.at.height.roundToInt()),
                    )
                }
                translate(aside.page.at.x, aside.page.at.y) { drawLayer(aside.page.layer) }
            }
            drawPageAside(whole, aside.progress, aside.lean, aside.gone, aside.fromRight)
        }
    }
}
