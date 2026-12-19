package io.github.zaryob.fumiha.prototype.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf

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
