package io.github.zaryob.fumiha.prototype.ui

import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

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
 * How a new page comes in when [page] changes: "slide", a soft edge sweeping across from the side the
 * page is turned towards, or "curl", a wider shaded leaf crossing it, or nothing at all. The page itself
 * stays where it is and only the edge is drawn over it: moving the page, a web view in an EPUB, made
 * the turn stutter at 60 frames a second on a mid-range phone. [rightToLeft] books turn the other way.
 */
@Composable
fun Modifier.pageTurn(page: Int, style: String, rightToLeft: Boolean): Modifier {
    if (!LocalMotion.current || style !in setOf("slide", "curl")) return this
    val progress = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(1f) }
    val last = androidx.compose.runtime.remember { intArrayOf(page) }
    val direction = androidx.compose.runtime.remember { floatArrayOf(1f) }
    androidx.compose.runtime.LaunchedEffect(page) {
        if (page == last[0]) return@LaunchedEffect
        direction[0] = (if (page > last[0]) 1f else -1f) * (if (rightToLeft) -1f else 1f)
        last[0] = page
        progress.snapTo(0f)
        // The edge holds still while the new page is drawn, which is the heavy part, and only
        // then sweeps: frames asked for during the drawing were the ones that came late.
        kotlinx.coroutines.delay(PAGE_DRAW_MS)
        progress.animateTo(1f, tween(if (style == "curl") Motion.MEDIUM else Motion.SHORT, easing = Motion.Standard))
    }
    return drawWithContent {
        drawContent()
        val p = progress.value
        if (p >= 1f) return@drawWithContent
        val forward = direction[0] > 0
        // The edge goes from the side the page is turned towards across to the other side.
        val edge = if (forward) size.width * (1f - p) else size.width * p
        val band = size.width * if (style == "curl") 0.22f else 0.08f
        val shade = androidx.compose.ui.graphics.Color.Black.copy(alpha = (if (style == "curl") 0.30f else 0.16f) * (1f - p))
        val clear = androidx.compose.ui.graphics.Color.Transparent
        val start = if (forward) edge else edge - band
        drawRect(
            androidx.compose.ui.graphics.Brush.horizontalGradient(
                if (forward) listOf(shade, clear) else listOf(clear, shade), startX = start, endX = start + band,
            ),
            topLeft = androidx.compose.ui.geometry.Offset(start, 0f),
            size = androidx.compose.ui.geometry.Size(band, size.height),
        )
        if (style == "curl") {
            // The part not yet turned lies a little in the leaf's shadow.
            val dark = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.08f * (1f - p))
            if (forward) drawRect(dark, size = androidx.compose.ui.geometry.Size(edge, size.height))
            else drawRect(dark, topLeft = androidx.compose.ui.geometry.Offset(edge, 0f), size = androidx.compose.ui.geometry.Size(size.width - edge, size.height))
        }
    }
}

/** How long a turned page takes to be drawn before its edge moves, on a mid-range phone. */
private const val PAGE_DRAW_MS = 140L
