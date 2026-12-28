package io.github.zaryob.fumiha.reader

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.FootPanel
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalMotion
import io.github.zaryob.fumiha.core.ui.Motion
import io.github.zaryob.fumiha.core.ui.rideOnPanel
import kotlinx.coroutines.flow.collectLatest

/** The timing of a pen bar, in milliseconds from the touch that opened it or sent it away. */
internal object PenBarTiming {
    /** A phone's bar with its pens, from the first frame to the last pen in place. */
    const val PHONE = 340
    /** A tablet's bar with its buttons. */
    const val TABLET = 320
    const val LEAVE = Motion.QUICK
    /** The last pens of a full row, and the far buttons of a long bar, come together. */
    const val LAST_PEN = 4
    const val LAST_BUTTON = 8

    private fun part(ms: Float, whole: Int, from: Float, to: Float): Float =
        Motion.Enter.transform(((ms / whole - from) / (to - from)).coerceIn(0f, 1f))

    /** How much of its way a phone's bar has come. */
    fun slid(ms: Float): Float = part(ms, PHONE, 0f, .6f)

    /** How far the pen in place [order] of a phone's row is out of it. */
    fun penOut(ms: Float, order: Int): Float = order.coerceIn(0, LAST_PEN).let { part(ms, PHONE, .16f + it * .09f, .62f + it * .09f) }

    /** How much of its length a tablet's bar has. */
    fun stretched(ms: Float): Float = part(ms, TABLET, 0f, .75f)

    /** How far the button in place [order] of a tablet's bar, counted from the round button, has settled. */
    fun buttonIn(ms: Float, order: Int): Float =
        order.coerceIn(0, LAST_BUTTON).let { part(ms, TABLET, .16f + it * .045f, .62f + it * .045f) }

    /** How much of its way out a leaving bar has gone. */
    fun left(ms: Float): Float = Motion.Exit.transform((ms / LEAVE).coerceIn(0f, 1f))
}

/** The side a pen bar comes from: the edge a phone's slides in over, or the end of a tablet's that is at the round button. */
internal enum class PenBarSide(val x: Int, val y: Int) { LEFT(-1, 0), TOP(0, -1), RIGHT(1, 0), BOTTOM(0, 1) }

/** The part of a bar of [size] that is seen while [share] of its length has grown out of its end at [from]. */
internal fun stretchedPart(size: Size, share: Float, from: PenBarSide): Rect = when (from) {
    PenBarSide.LEFT -> Rect(0f, 0f, size.width * share, size.height)
    PenBarSide.RIGHT -> Rect(size.width * (1f - share), 0f, size.width, size.height)
    PenBarSide.TOP -> Rect(0f, 0f, size.width, size.height * share)
    PenBarSide.BOTTOM -> Rect(0f, size.height * (1f - share), size.width, size.height)
}

/** How a bar comes and goes: it slides over an edge by [travel] pixels, or with no travel stretches out of the round button. */
internal class PenBarWay(val from: PenBarSide, val travel: Float?, val tucked: Boolean = false)

/**
 * The coming and going of the one pen bar on a screen. Only what is drawn moves: the bar is laid
 * out, touched and told to the pen engine in its place from the first frame, and is gone for all of
 * them as soon as it is shut. What leaves is a picture of the bar as it was last drawn.
 */
@Stable
internal class PenBarMotion(first: GraphicsLayer?, second: GraphicsLayer?) {
    /** A bar on its way out: its picture, where it stood, how it goes, and how much of it was still hidden. */
    class Gone(val layer: GraphicsLayer, val at: Offset, val way: PenBarWay, val hidden: Float)

    /** The picture that the bar in view is drawn through, and the one kept for what leaves. */
    var front = first
        private set
    private var back = second
    private var open: Boolean? = null

    var moves by mutableIntStateOf(0)
        private set
    /** Time since the bar began to open; past the end while nothing comes. */
    var ms by mutableFloatStateOf(PenBarTiming.PHONE.toFloat())
        private set
    private var leaveMs by mutableFloatStateOf(0f)
    /** How much of the bar was hidden as it began to open: less than all where it turned back on its way out. */
    private var hiddenFirst = 1f
    var gone by mutableStateOf<Gone?>(null)
        private set

    // Of the bar in view: whether its picture is there, where it stands and which way it goes.
    var drawn = false
    var at = Offset.Zero
    var way: PenBarWay? = null
    /** The side the bar in view comes from, known before anything of it is laid out. */
    var from = PenBarSide.BOTTOM
    /** The bar of a tablet and the round button it grows out of, and the menu that button may still ride on. */
    var bar: LayoutCoordinates? = null
    var button: LayoutCoordinates? = null
    var menu: FootPanel? = null

    val coming: Boolean get() = ms < PenBarTiming.PHONE

    /** How much of the bar in view is still hidden. */
    fun hidden(way: PenBarWay): Float =
        if (!coming) 0f else hiddenFirst * (1f - if (way.travel == null) PenBarTiming.stretched(ms) else PenBarTiming.slid(ms))

    /** The same of a bar that is leaving. */
    fun hidden(gone: Gone): Float = gone.hidden + (1f - gone.hidden) * PenBarTiming.left(leaveMs)

    fun leaveAlpha(): Float = PenBarTiming.left(leaveMs).let { 1f - it * it }

    /** The pens of a bar caught on its way out are all there as it comes back. */
    fun penOut(order: Int): Float = if (hiddenFirst < 1f) 1f else PenBarTiming.penOut(ms, order)
    fun buttonIn(order: Int): Float = if (hiddenFirst < 1f) 1f else PenBarTiming.buttonIn(ms, order)

    fun goTo(next: Boolean, moving: Boolean) {
        val before = open
        open = next
        if (!moving) {
            if (gone != null) gone = null
            if (coming) ms = PenBarTiming.PHONE.toFloat()
            drawn = false
            return
        }
        // A screen that is entered with its bar open shows it standing.
        if (before == null || before == next) return
        if (next) {
            hiddenFirst = gone?.let(::hidden) ?: 1f
            gone = null
            ms = 0f
        } else {
            val picture = front
            val last = way
            gone = if (drawn && picture != null && last != null) Gone(picture, at, last, hidden(last)) else null
            front = back.also { back = front }
            drawn = false
            ms = PenBarTiming.PHONE.toFloat()
            leaveMs = 0f
        }
        moves++
    }

    suspend fun play() {
        if (coming) {
            forget()
            animate(0f, PenBarTiming.PHONE.toFloat(), animationSpec = tween(PenBarTiming.PHONE, easing = LinearEasing)) { now, _ -> ms = now }
        } else if (gone != null) {
            animate(0f, PenBarTiming.LEAVE.toFloat(), animationSpec = tween(PenBarTiming.LEAVE, easing = LinearEasing)) { now, _ -> leaveMs = now }
            forget()
        }
    }

    /** Lets go of the picture of what has left, and of all that was drawn in it. */
    private fun forget() {
        gone = null
        back?.record(Density(1f), LayoutDirection.Ltr, IntSize(1, 1)) { }
    }
}

/** The motion the pen bar drawn here follows. Only the one bar of a page has it; a note's own pad does not. */
internal val LocalPenBarMotion = compositionLocalOf<PenBarMotion?> { null }

/** Remembered where the screen is and not where the bar is, so that it can still draw a bar that is gone. */
@Composable
internal fun rememberPenBarMotion(): PenBarMotion {
    val first = rememberGraphicsLayer()
    val second = rememberGraphicsLayer()
    val motion = remember(first, second) { PenBarMotion(first, second) }
    LaunchedEffect(motion) { snapshotFlow { motion.moves }.collectLatest { if (it > 0) motion.play() } }
    return motion
}

/** Says whether the bar stands [open] now. It is said on every pass that draws the page, with the bar or without it. */
@Composable
internal fun PenBarMotion.Stands(open: Boolean) {
    val allowed = LocalMotion.current
    Snapshot.withoutReadObservation { goTo(open, allowed) }
}

/** The bar on its way out. It lies over the page and takes no touch and no stroke. */
@Composable
internal fun PenBarMotion.Leaving() {
    if (!LocalMotion.current) return
    val here = remember { arrayOf(Offset.Zero) }
    Spacer(
        Modifier.fillMaxSize().onGloballyPositioned { here[0] = it.positionInRoot() }
            .graphicsLayer { alpha = if (gone?.way?.travel == null && gone != null) leaveAlpha() else 1f }
            .drawBehind {
                val bar = gone ?: return@drawBehind
                val from = bar.at - here[0]
                val size = Size(bar.layer.size.width.toFloat(), bar.layer.size.height.toFloat())
                translate(from.x, from.y) { drawBar(size, bar.way, hidden(bar)) { drawLayer(bar.layer) } }
            },
    )
}

/** Draws the bar of [size] with [hidden] of it still, or already, away. */
private fun DrawScope.drawBar(size: Size, way: PenBarWay, hidden: Float, draw: DrawScope.() -> Unit) {
    if (hidden <= 0f) return draw()
    if (hidden >= 1f) return
    if (way.travel != null) {
        val slide: DrawScope.() -> Unit = { translate(way.from.x * way.travel * hidden, way.from.y * way.travel * hidden) { draw() } }
        // What comes out from under its neighbour is cut at that edge and lies on it nowhere.
        if (!way.tucked) slide()
        else if (way.from == PenBarSide.RIGHT) clipRect(left = -size.width, top = 0f, right = size.width, bottom = size.height) { slide() }
        else clipRect(left = 0f, top = 0f, right = size.width * 2, bottom = size.height) { slide() }
        return
    }
    // The bar keeps its round ends and its frame at every length.
    val seen = stretchedPart(size, 1f - hidden, way.from)
    val line = 1.5.dp.toPx()
    if (seen.width <= line * 2 || seen.height <= line * 2) return
    val round = minOf(18.dp.toPx(), seen.minDimension / 2)
    clipPath(Path().apply { addRoundRect(RoundRect(seen, CornerRadius(round))) }) { draw() }
    drawRoundRect(
        Ink, seen.topLeft + Offset(line / 2, line / 2), Size(seen.width - line, seen.height - line),
        CornerRadius((round - line / 2).coerceAtLeast(0f)), style = Stroke(line),
    )
}

/** A phone's bar, which slides in over the edge [from]. [travel] is how far, where that is not its own size. */
@Composable
internal fun Modifier.penBarSlides(from: PenBarSide, travel: Dp? = null, tucked: Boolean = false): Modifier =
    movesAsPenBar(from) { size ->
        val own = if (from.x != 0) size.width else size.height
        // Past its own height a bar goes on until its shadow is off the screen too.
        PenBarWay(from, travel?.toPx() ?: if (tucked) own else own + 40.dp.toPx(), tucked)
    }

/** A tablet's bar, which stretches out of the round button at its end [from] and is drawn back into it. */
@Composable
internal fun Modifier.penBarStretches(from: PenBarSide): Modifier {
    val motion = LocalPenBarMotion.current
    if (motion == null || !LocalMotion.current) return this
    return movesAsPenBar(from) { PenBarWay(from, null) }.onPlaced { motion.bar = it }
}

@Composable
private fun Modifier.movesAsPenBar(from: PenBarSide, way: DrawScope.(Size) -> PenBarWay): Modifier {
    val motion = LocalPenBarMotion.current
    if (motion == null || !LocalMotion.current) return this
    motion.from = from
    // A bar taken away with its page leaves no picture to be drawn later.
    DisposableEffect(motion) { onDispose { motion.drawn = false } }
    return onGloballyPositioned { motion.at = it.positionInRoot() }
        // The bar is drawn once; on its way only its place on the screen is drawn again.
        .graphicsLayer { }
        .drawWithContent {
            val now = way(size)
            motion.way = now
            val hidden = motion.hidden(now)
            if (hidden <= 0f) return@drawWithContent drawContent()
            val ride = if (now.travel == null) buttonRide(motion) else 0f
            translate(top = ride) { drawBar(this@drawWithContent.size, now, hidden) { this@drawWithContent.drawContent() } }
        }
        .graphicsLayer { }
        .drawWithContent {
            val picture = motion.front ?: return@drawWithContent drawContent()
            picture.record { this@drawWithContent.drawContent() }
            motion.drawn = true
            drawLayer(picture)
        }
}

/** How far from its place the round button is drawn as it comes down with a menu; the bar stays at it. */
private fun DrawScope.buttonRide(motion: PenBarMotion): Float {
    val menu = motion.menu ?: return 0f
    val button = motion.button?.takeIf { it.isAttached } ?: return 0f
    return rideOnPanel(menu, button.positionInRoot().y + button.size.height, button.size.height.toFloat())
}

/** The round button [motion]'s bar grows out of, which may still be coming down with a [menu]. */
internal fun Modifier.penBarButton(motion: PenBarMotion, menu: FootPanel?): Modifier {
    motion.menu = menu
    return onPlaced { motion.button = it }
}

/** The row, or the column, a phone's pens come out of: nothing of a pen is seen outside it on its way. */
@Composable
internal fun Modifier.penBox(): Modifier {
    val motion = LocalPenBarMotion.current
    if (motion == null || !LocalMotion.current) return this
    return drawWithContent { if (motion.coming) clipRect { this@drawWithContent.drawContent() } else drawContent() }
}

/**
 * What the pen in place [order] of a phone's row shows comes out of the row after the pen before it.
 * It goes on the inside of the button: the button itself is touched in its place from the first frame.
 */
@Composable
internal fun Modifier.penComesOut(order: Int): Modifier {
    val motion = LocalPenBarMotion.current
    if (motion == null || !LocalMotion.current) return this
    return drawWithContent {
        val away = if (motion.coming) 1f - motion.penOut(order) else 0f
        if (away == 0f) return@drawWithContent drawContent()
        val far = 56.dp.toPx() * away
        translate(motion.from.x * far, motion.from.y * far) { this@drawWithContent.drawContent() }
    }
}

/** What a button of a tablet's bar shows settles as the bar reaches it. It too goes on the inside of the button. */
@Composable
internal fun Modifier.settlesOnPenBar(): Modifier {
    val motion = LocalPenBarMotion.current
    if (motion == null || !LocalMotion.current) return this
    var order by remember { mutableIntStateOf(0) }
    return onPlaced { inside ->
        val bar = motion.bar?.takeIf { it.isAttached && inside.isAttached } ?: return@onPlaced
        val middle = bar.localBoundingBoxOf(inside, clipBounds = false).center
        order = buttonOrder(middle, Size(bar.size.width.toFloat(), bar.size.height.toFloat()), motion.from)
    }.graphicsLayer {
        val settled = if (motion.coming) motion.buttonIn(order) else 1f
        // The sign and the word do not lie on each other, so each fades by itself.
        compositingStrategy = CompositingStrategy.ModulateAlpha
        alpha = settled
        translationX = motion.from.x * 14.dp.toPx() * (1f - settled)
        translationY = motion.from.y * 14.dp.toPx() * (1f - settled)
    }
}

/** Which button from the round one the button round [middle] is, in a bar of [size] whose buttons are as long as the bar is thick. */
internal fun buttonOrder(middle: Offset, size: Size, from: PenBarSide): Int {
    val far = when (from) {
        PenBarSide.LEFT -> middle.x
        PenBarSide.RIGHT -> size.width - middle.x
        PenBarSide.TOP -> middle.y
        PenBarSide.BOTTOM -> size.height - middle.y
    }
    return (far / size.minDimension.coerceAtLeast(1f)).toInt().coerceAtLeast(0)
}
