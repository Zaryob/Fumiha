package io.github.zaryob.fumiha.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned

/** How many frames a page's view has to take up a colour before it is taken to change at once. */
private const val TAKEN_UP_FRAMES = 3

/**
 * What a page that is a view of the system's and the [PageColourSpread] around it tell each other.
 * The view lays a picture of itself over itself, waits until it is drawn in the new colour and opens
 * the picture in the [circle] it is given here. All that is drawn around and over the view (the
 * status line, the handwriting, the ribbon) opens with it: it waits while the view is [held].
 */
object SystemPageSpread {
    private enum class Stage { NONE, HELD, OPEN }

    private var stage = Stage.NONE

    internal var spread: PageColourSpread? by mutableStateOf(null)

    /** What the pages lie on, and whether it has their colour; see [pageGround]. */
    internal var ground: LayoutCoordinates? = null
    internal var groundOfPage = false

    /**
     * The circle a colour chosen just now spreads in, in the window's pixels: left, top and how far it
     * grows. Empty where no touch chose it or nothing may move: the colour then changes at once.
     */
    fun circle(): List<Double> {
        val (at, reach) = spread?.circle() ?: return emptyList()
        return listOf(at.x.toDouble(), at.y.toDouble(), reach.toDouble())
    }

    /** The page's picture lies over it, and the page is taking its new colour. */
    fun held() {
        stage = Stage.HELD
    }

    /** The page has its new colour, and the picture has begun to open. */
    fun begun() {
        stage = Stage.OPEN
    }

    /** The picture is gone, open or not. */
    fun gone() {
        stage = Stage.NONE
    }

    /**
     * Waits, a frame at a time, until the page's picture opens. False where it does not: the page took
     * its colour at once, its picture was dropped, or has already opened while this side was busy.
     */
    internal suspend fun opens(nextFrame: suspend () -> Unit): Boolean {
        var frames = 0
        do nextFrame() while (stage == Stage.NONE && ++frames < TAKEN_UP_FRAMES)
        while (stage == Stage.HELD) nextFrame()
        return stage == Stage.OPEN
    }
}

/**
 * The [colour] of what the pages lie on, under the clock and behind the home bar. Where it is [ofPage]
 * the page's own, a new one spreads over it together with the page.
 */
@Composable
fun Modifier.pageGround(colour: Color, ofPage: Boolean): Modifier {
    SideEffect { SystemPageSpread.groundOfPage = ofPage }
    return onGloballyPositioned { SystemPageSpread.ground = it }.drawBehind {
        drawRect(colour)
        val ground = SystemPageSpread.ground ?: return@drawBehind
        if (ofPage) SystemPageSpread.spread?.run { drawOldGround(ground) }
    }
}
