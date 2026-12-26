package io.github.zaryob.fumiha.core.ui

import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * How things move on the screen, the same everywhere in the app: a few durations and three curves.
 * Nothing moves on e-ink, where every frame is a refresh, nor when the reader or the device asks for
 * less motion: then the same calls change at once.
 */
object Motion {
    /** A press answered, a small mark appearing. */
    const val QUICK = 120
    /** A menu or a bar coming and going. */
    const val SHORT = 200
    /** A sheet or a page sliding in. */
    const val MEDIUM = 300
    /** Something that crosses the screen, like a book opening from its cover. */
    const val LONG = 450

    /** For something that moves from one place to another on the screen. */
    val Standard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    /** For something that comes in: quick at first, settling softly. */
    val Enter: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    /** For something that leaves: slow at first, then gone. */
    val Exit: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
}

/** Whether anything may move. Set at the app's root by [motionAllowed]; read through [motionSpec]. */
val LocalMotion = compositionLocalOf { true }

/** Whether the screen is e-ink, where a grey veil turns into a muddy dither over what is behind it. */
val LocalEInk = compositionLocalOf { false }

/** The dimming behind a dialog. An e-ink screen gets none: its border sets the dialog apart well enough. */
@Composable
fun Modifier.veil(): Modifier = if (LocalEInk.current) this else background(Color(0x66000000))

/** Motion is allowed unless the screen is e-ink, the reader turned on Reduce motion, or the device did. */
@Composable
fun motionAllowed(eInk: Boolean, reduceMotion: Boolean): Boolean = !eInk && !reduceMotion && !systemReducesMotion()

/** The animation for [duration] ms on [easing], or none at all where nothing may move. */
fun <T> motionSpec(allowed: Boolean, duration: Int = Motion.SHORT, easing: Easing = Motion.Standard): FiniteAnimationSpec<T> =
    if (allowed) tween(durationMillis = duration, easing = easing) else snap()

@Composable
fun <T> motionSpec(duration: Int = Motion.SHORT, easing: Easing = Motion.Standard): FiniteAnimationSpec<T> =
    motionSpec(LocalMotion.current, duration, easing)

/** Whether the device's own setting asks apps to keep still. */
@Composable
expect fun systemReducesMotion(): Boolean

/**
 * Fades the thing in, rising a little, when it first appears: a badge on a cover, a row of a list as
 * it scrolls into view. Where nothing may move it is simply there.
 */
@Composable
fun Modifier.appearSoftly(rise: androidx.compose.ui.unit.Dp = 0.dp): Modifier {
    if (!LocalMotion.current) return this
    val shown = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) { shown.animateTo(1f, tween(Motion.SHORT, easing = Motion.Enter)) }
    return graphicsLayer {
        alpha = shown.value
        translationY = (1f - shown.value) * rise.toPx()
    }
}

/**
 * How a new page comes in when [page] changes: "slide", the page that was read sliding off the one
 * under it, or "curl", the page rolled over as a sheet of paper is, or nothing at all. What moves is a
 * picture of the page that was read, taken as a finger touches it or once it has rested: moving the
 * page itself, a web view in an EPUB, made the turn stutter on a mid-range phone, and an edge swept
 * over the new page after it had come was only a dark bar crossing it. Without a picture the new page
 * is simply there. [rightToLeft] books turn the other way.
 */
@Composable
fun Modifier.pageTurn(page: Int, style: String, rightToLeft: Boolean): Modifier {
    if (!LocalMotion.current || style !in setOf("slide", "curl")) return this
    val layer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val turn = androidx.compose.runtime.remember { PageTurn(page) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    if (turn.page != page) {
        turn.forward = (page > turn.page) != rightToLeft
        turn.back = page < turn.page
        turn.coming = null
        turn.page = page
        // The old page covers the new one from the first frame on, before its words change under it.
        turn.leaving = turn.picture?.also { turn.paper = paperOf(it) }
        turn.held = true
        turn.picture = null
    }
    androidx.compose.runtime.LaunchedEffect(page, style) {
        if (turn.leaving != null) {
            turn.progress.snapTo(0f)
            turn.held = false
            // The old page holds still while the new one is drawn, which is the heavy part.
            kotlinx.coroutines.delay(PAGE_DRAW_MS)
            // Going back, the page before comes down over the one that was read: it needs a picture too.
            if (style == "curl" && turn.back) turn.coming = turn.pictureOf(layer)
            turn.progress.animateTo(1f, tween(if (style == "curl") Motion.LONG else Motion.MEDIUM, easing = Motion.Standard))
            turn.leaving = null
            turn.coming = null
        }
        kotlinx.coroutines.delay(PAGE_REST_MS)
        turn.take(layer)
    }
    return pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                if (event.type == androidx.compose.ui.input.pointer.PointerEventType.Press && turn.leaving == null) scope.launch { turn.take(layer) }
            }
        }
    }.drawWithContent {
        if (turn.wanted) {
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
        } else drawContent()
        val old = turn.leaving ?: return@drawWithContent
        val p = if (turn.held) 0f else turn.progress.value
        val forward = turn.forward
        if (style == "curl") {
            val coming = turn.coming
            if (coming != null) {
                drawImage(old)
                drawRolledPage(coming, 1f - p, boundLeft = !rightToLeft, turn.paper)
            } else if (turn.back) {
                // Its picture is still being taken, or could not be.
                if (p == 0f) drawImage(old) else drawRolledPage(old, p, boundLeft = rightToLeft, turn.paper)
            } else drawRolledPage(old, p, boundLeft = !rightToLeft, turn.paper)
            return@drawWithContent
        }
        val shift = size.width * p * if (forward) -1f else 1f
        val left = if (forward) 0f else shift
        val right = if (forward) size.width + shift else size.width
        if (right <= left) return@drawWithContent
        clipRect(left, 0f, right, size.height) {
            drawImage(old, topLeft = androidx.compose.ui.geometry.Offset(shift, 0f))
        }
        // The shade the leaving page throws on the one under it.
        val band = size.width * 0.03f
        val shade = Color.Black.copy(alpha = 0.18f)
        val from = if (forward) right else left - band
        drawRect(
            androidx.compose.ui.graphics.Brush.horizontalGradient(
                if (forward) listOf(shade, Color.Transparent) else listOf(Color.Transparent, shade), startX = from, endX = from + band,
            ),
            topLeft = androidx.compose.ui.geometry.Offset(from, 0f),
            size = androidx.compose.ui.geometry.Size(band, size.height),
        )
    }
}

/** One page's turns: the picture kept of the page in view, and the one of the page that is leaving. */
private class PageTurn(var page: Int) {
    val progress = androidx.compose.animation.core.Animatable(1f)
    var forward = true
    /** To an earlier page of the book, whichever way that lies. */
    var back = false
    /** The page gone back to, which comes down over the one that was read. */
    var coming by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    var paper = Color.White
    /** The leaving page has not begun to move. */
    var held = false
    var picture: androidx.compose.ui.graphics.ImageBitmap? = null
    var leaving by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    var wanted by mutableStateOf(false)
        private set

    /** Keeps a picture of the page as it is now; a page that cannot be pictured turns without one. */
    suspend fun take(layer: androidx.compose.ui.graphics.layer.GraphicsLayer) {
        if (wanted) return
        val of = page
        val taken = pictureOf(layer)
        if (of == page) picture = taken
    }

    suspend fun pictureOf(layer: androidx.compose.ui.graphics.layer.GraphicsLayer): androidx.compose.ui.graphics.ImageBitmap? {
        wanted = true
        try {
            // The next frame draws the page into the layer.
            androidx.compose.runtime.withFrameNanos { }
            androidx.compose.runtime.withFrameNanos { }
            return try {
                layer.toImageBitmap()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        } finally {
            wanted = false
        }
    }
}

/** How long a page rests before it is pictured. */
private const val PAGE_REST_MS = 350L

/** How long a turned page takes to be drawn before its edge moves, on a mid-range phone. */
private const val PAGE_DRAW_MS = 140L

/**
 * How tall or wide a small thing that is pressed is made: at least 48 dp on a phone, where such
 * things stand side by side under a thumb, and [drawn], as it always was, on a tablet and on e-ink.
 */
@Composable
fun touchSize(drawn: androidx.compose.ui.unit.Dp): androidx.compose.ui.unit.Dp =
    if (!LocalEInk.current && LocalWindowLayout.current.isSmallScreen) maxOf(drawn, 48.dp) else drawn
