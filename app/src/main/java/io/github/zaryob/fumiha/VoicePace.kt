package io.github.zaryob.fumiha

import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * How fast this device makes the natural voice, measured while it does. The voice is shaped in
 * steps, and nearly all the work is in them: a quick device takes [FULL_STEPS], a slow one as few
 * as [FEWEST_STEPS], so that the sound is ready before it is due. Both costs are kept as seconds of
 * work for a second of sound.
 */
internal data class VoiceCost(val fixed: Float, val step: Float) {
    /** Work for a second of sound made in [steps]: under 1 the voice keeps up with itself. */
    fun load(steps: Int) = fixed + steps * step

    /** The most steps that leave the device room to spare. */
    val steps: Int get() = if (step <= 0f) FULL_STEPS else ((COMFORT - fixed) / step).toInt().coerceIn(FEWEST_STEPS, FULL_STEPS)

    /** Seconds of sound to have in hand before speaking, so that a slow device pauses once and not at every sentence. */
    val lead: Int get() = when {
        load(steps) <= .8f -> 0
        load(steps) <= 1f -> 8
        // Far behind, no wait anyone would sit through is long enough; there a chapter is prepared instead.
        else -> 20
    }

    /** How many times faster than speech the voice is made. */
    val ratio: Float get() = 1f / load(steps).coerceAtLeast(.01f)

    /** A chapter made ahead is not waited for, so it gets every step unless that would take the night. */
    val unhurriedSteps: Int get() = if (load(FULL_STEPS) <= 3f) FULL_STEPS else PREPARE_STEPS

    /** Moves towards a new measurement; one slow breath, or the heat of a long reading, tells by degrees. */
    fun after(measured: VoiceCost) = VoiceCost(fixed + (measured.fixed - fixed) * WEIGHT, step + (measured.step - step) * WEIGHT)

    companion object {
        const val FULL_STEPS = 8
        /** With fewer the voice turns metallic and flat. */
        const val FEWEST_STEPS = 5
        const val PREPARE_STEPS = 6

        /** Before anything is measured: soon heard on any device, and a quick one is given more at the next breath. */
        const val FIRST_STEPS = 5
        private const val COMFORT = .65f
        private const val WEIGHT = .35f
    }
}

/** The device's [VoiceCost], kept from one reading to the next. */
internal class VoicePace(private val preferences: SharedPreferences) {
    @Volatile var cost: VoiceCost? = preferences.getFloat(STEP, 0f).takeIf { it > 0f }?.let { VoiceCost(preferences.getFloat(FIXED, 0f), it) }
        private set

    val steps: Int get() = cost?.steps ?: VoiceCost.FIRST_STEPS
    val lead: Int get() = cost?.lead ?: 0

    fun record(measured: VoiceCost) {
        val now = cost?.after(measured) ?: measured
        cost = now
        preferences.edit {
            putFloat(FIXED, now.fixed)
            putFloat(STEP, now.step)
        }
    }

    private companion object {
        const val FIXED = "speech.cost.fixed"
        const val STEP = "speech.cost.step"
    }
}
