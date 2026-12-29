package io.github.zaryob.fumiha.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.ClothSea
import io.github.zaryob.fumiha.core.ui.LocalMotion
import io.github.zaryob.fumiha.core.ui.Motion
import io.github.zaryob.fumiha.core.ui.drawsColour
import io.github.zaryob.fumiha.core.ui.motionSpec
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.state.UiState
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * The birds of the empty library: they fly in once from the left while the sun comes up, take their
 * places and stay there. The whole way is counted from 0 to 1; at 1 everything is at rest.
 */

/** How long the birds take, from the first one seen to the last wing still. */
internal const val BIRDS_ARRIVE_MS = 2400

/** How far left of the picture's edge the birds begin. */
private const val BIRDS_BEGIN = -60f

/** Whether the birds have come in since the empty library was last gone to. Kept here, as a phone turned over builds its page anew. */
private object BirdsMemory {
    var came = false
}

/**
 * Whether the empty library is no longer what is shown, so that the birds come in anew the next
 * time. A sheet over it and a library that is still being read do not count.
 */
internal fun leftEmptyLibrary(screen: String, held: Boolean, sources: Boolean): Boolean = screen != "library" || held || sources

/** Notes when the empty library is left. Stands over all the library's screens. */
@Composable
internal fun WatchEmptyLibrary(state: UiState) {
    val left = leftEmptyLibrary(
        state.s("screen"), state.books.isNotEmpty() || state.elsewhereShown.isNotEmpty(), state.catalog?.hasSources == true,
    )
    SideEffect { if (left) BirdsMemory.came = false }
}

/** How far the birds have come, to be read while drawing. They are in their places at once where nothing may move or they came before. */
@Composable
internal fun birdsArrival(): () -> Float {
    val moves = LocalMotion.current
    val way = remember { Animatable(if (moves && !BirdsMemory.came) 0f else 1f) }
    val spec = motionSpec<Float>(BIRDS_ARRIVE_MS, LinearEasing)
    LaunchedEffect(moves) {
        BirdsMemory.came = true
        // A touch has the birds in their places and the sun up at once.
        if (way.value < 1f && LibraryEffects.orTouch { way.animateTo(1f, spec) }) way.snapTo(1f)
    }
    return { if (moves) way.value else 1f }
}

/** The part of the way from [from] to [to] that is done at [at]. */
private fun flightPart(at: Float, from: Float, to: Float): Float = ((at - from) / (to - from)).coerceIn(0f, 1f)

/** How much of its way bird [index] of [count] has flown at [at]: each sets out a little after the one before it. */
internal fun birdFlown(at: Float, index: Int, count: Int): Float {
    val turn = if (count > 1) index / (count - 1f) else 0f
    return Motion.Enter.transform(flightPart(at, turn * 0.175f, 0.82f + turn * 0.15f))
}

/** How high bird [index] holds its wings at [at], from -1 to 1; 0 is at rest. The beat dies away as the birds take their places. */
internal fun wingBeat(at: Float, index: Int): Float =
    if (at >= 1f) 0f else sin(at * BIRDS_ARRIVE_MS * 0.019f + index * 1.1f) * (1f - flightPart(at, 0.72f, 1f))

/** How much of its way up the sun still has before it at [at]. */
internal fun sunBelow(at: Float): Float = 1f - Motion.Standard.transform(flightPart(at, 0f, 0.7f))

/** A bird at rest: the middle of its body, and how far a wing reaches. */
internal class Bird(val x: Float, val y: Float, val wing: Float)

/** How a bird at rest is drawn: how high its wing tips are, and where and how high its wings bend, all by the reach of a wing. */
internal class BirdShape(val tip: Float, val bendAt: Float, val bend: Float)

/** Draws [birds] at [at], in from the left and up from [rise] below their places. */
internal fun DrawScope.drawBirds(birds: List<Bird>, at: Float, rise: Float, shape: BirdShape, color: Color, line: (Bird) -> Float) {
    birds.forEachIndexed { index, bird ->
        val flown = birdFlown(at, index, birds.size)
        val beat = wingBeat(at, index)
        val x = BIRDS_BEGIN + (bird.x - BIRDS_BEGIN) * flown
        val y = bird.y + rise * (1f - flown)
        val wing = bird.wing
        val tip = y - wing * (shape.tip + 0.75f * beat)
        val bend = y - wing * (shape.bend + 0.3f * beat)
        drawPath(Path().apply {
            moveTo(x - wing, tip)
            quadraticTo(x - wing * shape.bendAt, bend, x, y)
            quadraticTo(x + wing * shape.bendAt, bend, x + wing, tip)
        }, color, style = Stroke(line(bird), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** The birds of a tablet's picture: their places as parts of its width and height, and their size by the largest. */
private val tabletFlock = listOf(
    Bird(0.62f, 0.40f, 1f), Bird(0.52f, 0.50f, 0.82f), Bird(0.73f, 0.48f, 0.78f),
    Bird(0.43f, 0.60f, 0.66f), Bird(0.82f, 0.57f, 0.6f), Bird(0.35f, 0.70f, 0.5f),
)

private val tabletBird = BirdShape(tip = 0.55f, bendAt = 0.4f, bend = 0.5f)

/** How much larger a tablet's birds are than those of a phone. */
private const val TABLET_BIRD = 1.9f

/** The height of the picture over the way in on a tablet whose library has [height], or null where the [words] under it need the room. */
internal fun tabletSkyHeight(height: Dp, words: Dp): Dp? = ((height + 60.dp) * 0.42f).takeIf { height - it >= words }

/** How high that picture is on this screen, whose library is [height] high; null where it is not shown. */
@Composable
internal fun emptyLibrarySkyHeight(height: Dp): Dp? {
    if (!tabletLayout()) return null
    // The words and the room round them, which grow with the letters.
    return tabletSkyHeight(height, 300.dp * LocalDensity.current.fontScale.coerceAtLeast(1f))
}

/** The picture over the words that say how to begin, on a tablet whose library is [height] high. */
@Composable
internal fun EmptyLibrarySky(height: Dp) {
    emptyLibrarySkyHeight(height)?.let { TabletSunrise(Modifier.fillMaxWidth().height(it)) }
}

/** The empty library's picture on a tablet: birds before a sun over the sea, and only black lines on black-and-white e-ink. */
@Composable
internal fun TabletSunrise(modifier: Modifier) {
    val arrival = birdsArrival()
    val colours = drawsColour
    Canvas(modifier.clipToBounds().background(if (colours) ClothSea.color else Color.White).graphicsLayer()) {
        val at = arrival()
        val wide = size.width / density
        val high = size.height / density
        scale(density, density, Offset.Zero) {
            val outline = Stroke(2f)
            val sun = Offset(wide * 0.66f, high * (0.62f + 0.3f * sunBelow(at)))
            val across = min(high * 0.33f, wide * 0.2f)
            drawCircle(if (colours) Color(0xFFF4B928) else Color.White, across, sun)
            if (!colours) drawCircle(Color.Black, across, sun, style = outline)
            val sea = Path().apply {
                moveTo(0f, high * 0.8f)
                quadraticTo(wide * 0.25f, high * 0.72f, wide * 0.5f, high * 0.8f)
                quadraticTo(wide * 0.75f, high * 0.88f, wide, high * 0.78f)
                lineTo(wide, high)
                lineTo(0f, high)
                close()
            }
            drawPath(sea, if (colours) ClothSea.deep else Color.White)
            if (!colours) {
                drawPath(sea, Color.Black, style = outline)
                drawRect(Color.Black, Offset(0f, high - 2f), Size(wide, 2f))
            }
            val birds = tabletFlock.map { Bird(it.x * wide * 0.92f, it.y * high * 0.9f, 15f * TABLET_BIRD * it.wing) }
            drawBirds(birds, at, high * 0.34f, tabletBird, if (colours) Color.White else Color.Black) {
                it.wing / (15f * TABLET_BIRD) * 3f * sqrt(TABLET_BIRD)
            }
        }
    }
}
