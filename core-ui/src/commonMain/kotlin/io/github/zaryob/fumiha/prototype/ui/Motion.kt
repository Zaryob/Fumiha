package io.github.zaryob.fumiha.prototype.ui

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
 * How a new page comes in when [page] changes: "slide" from the side it is turned towards, "curl"
 * turning on its spine like a leaf, or nothing at all. [rightToLeft] books turn the other way.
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
        progress.animateTo(1f, tween(if (style == "curl") Motion.MEDIUM else Motion.SHORT, easing = Motion.Enter))
    }
    return graphicsLayer {
        val left = 1f - progress.value
        if (left == 0f) return@graphicsLayer
        val d = direction[0]
        if (style == "slide") {
            translationX = d * left * size.width * 0.3f
            alpha = 1f - left * 0.6f
        } else {
            // The leaf turns on the spine: the left edge going forward, the right going back.
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (d > 0) 0f else 1f, 0.5f)
            rotationY = -d * left * 40f
            cameraDistance = 14f * density
            alpha = 1f - left * 0.3f
        }
    }.drawWithContent {
        drawContent()
        // The turning leaf is shaded away from its spine, so the turn shows on a page of white too.
        val left = 1f - progress.value
        if (style == "curl" && left > 0f) {
            val d = direction[0]
            val shade = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.28f * left)
            val clear = androidx.compose.ui.graphics.Color.Transparent
            drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(if (d > 0) listOf(clear, shade) else listOf(shade, clear)))
        }
    }
}
