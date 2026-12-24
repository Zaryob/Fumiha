package io.github.zaryob.fumiha

import android.content.SharedPreferences
import androidx.core.content.edit
import java.io.File
import kotlin.math.ceil

/**
 * What the natural voice costs this device, as seconds of work for a second of sound: a part that is
 * always the same, and one for each of the steps the sound is shaped in, where nearly all the work is.
 */
internal data class VoiceCost(val fixed: Float, val step: Float) {
    /** Work for a second of sound made in [steps]: under 1 the voice keeps up with itself. */
    fun load(steps: Int) = fixed + steps * step

    /** How many times faster than speech the voice is made while it is listened to. */
    val ratio: Float get() = 1f / load(LIVE_STEPS).coerceAtLeast(.01f)

    /** Moves towards a new measurement; one slow breath, or the heat of a long reading, tells by degrees. */
    fun after(measured: VoiceCost) = VoiceCost(fixed + (measured.fixed - fixed) * WEIGHT, step + (measured.step - step) * WEIGHT)

    companion object {
        /** Steps while somebody listens, always the same: a voice that changes from sentence to sentence is heard to. */
        const val LIVE_STEPS = 5

        /** Steps for a chapter made ahead, which nobody waits for. */
        const val FULL_STEPS = 8
        private const val WEIGHT = .35f
    }
}

/**
 * The device's [VoiceCost], kept from one reading to the next, and how the networks run best on it.
 *
 * XNNPACK shapes the sound faster on some processors and more slowly on others. The first reading does
 * without it, a later one tries it, and whichever took less is kept to. Where it is clearly slower that
 * reading goes on without it after a breath or two: a slow phone cannot keep up with a trial.
 */
internal class VoicePace(private val preferences: SharedPreferences, private val dark: () -> Boolean = { false }) {
    /** Read anew each time: a chapter prepared beside the open book measures the same device. */
    val cost: VoiceCost? get() = kept(FIXED, STEP)

    /**
     * The cost while the screen is off, measured apart. Some phones then leave the app only their weak
     * cores, whatever it plays: one that made speech in 0.6 of its length took 1.7 times its length.
     */
    val darkCost: VoiceCost? get() = kept(DARK_FIXED, DARK_STEP)

    private fun kept(fixed: String, step: String) =
        preferences.getFloat(step, 0f).takeIf { it > 0f }?.let { VoiceCost(preferences.getFloat(fixed, 0f), it) }

    /** How many times faster than speech the voice is made with the screen off: as measured, or as bad as was seen. */
    private val darkRatio: Float get() = darkCost?.ratio ?: ((cost?.ratio ?: 9f) / DARK_LOSS)

    /**
     * Whether the voice is made so slowly, now or once the screen goes off, that every moment is
     * better used to make what comes next.
     */
    val behind: Boolean get() = minOf(cost?.ratio ?: 9f, darkRatio) < 1.25f

    /** Whether the voice was measured not to keep up with itself, be it only with the screen off. */
    val failing: Boolean get() = minOf(cost?.ratio ?: 9f, darkCost?.ratio ?: 9f) < 1f

    /**
     * Steps a chapter is prepared in: more than while somebody listens, unless this device is so slow
     * that they would only add to an hour of work and heat. Null until its speed is known.
     */
    val preparingSteps: Int? get() = cost?.let { if (behind) VoiceCost.LIVE_STEPS else VoiceCost.FULL_STEPS }

    /** Minutes it takes to prepare [letters], or null until the speed is known. */
    fun minutes(letters: Float): Int? = (darkCost.takeIf { dark() } ?: cost)?.let { ceil(letters / LETTERS_A_SECOND * it.load(preparingSteps ?: VoiceCost.LIVE_STEPS) / 60).toInt() }

    /** Forgets what was measured with other networks than those opened now, [fast] ones or the publisher's. */
    fun openedWith(fast: Boolean) {
        val networks = if (fast) 3 else 1
        if (preferences.getInt(NETWORKS, 0) == networks) return
        preferences.edit {
            for (key in listOf(FIXED, STEP, DARK_FIXED, DARK_STEP, WITH, WITH + COUNT, WITHOUT, WITHOUT + COUNT)) remove(key)
            putInt(NETWORKS, networks)
        }
    }

    val threads: Int by lazy { strongCores(coreSpeeds()) }

    val accelerated: Boolean get() {
        val without = tried(WITHOUT) ?: return false
        if (preferences.getInt(WITH + COUNT, 0) >= CLEAR && preferences.getFloat(WITH, 0f) > without * CLEARLY) return false
        val with = tried(WITH) ?: return true
        return with < without
    }

    private fun tried(way: String) = preferences.getFloat(way, 0f).takeIf { it > 0f && preferences.getInt(way + COUNT, 0) >= ENOUGH }

    fun record(measured: VoiceCost, accelerated: Boolean) {
        if (dark()) {
            // Other cores: it says nothing of the cost with the screen on, nor of the better way to run.
            val now = darkCost?.after(measured) ?: measured
            preferences.edit {
                putFloat(DARK_FIXED, now.fixed)
                putFloat(DARK_STEP, now.step)
            }
            return
        }
        val now = cost?.after(measured) ?: measured
        val way = if (accelerated) WITH else WITHOUT
        val count = preferences.getInt(way + COUNT, 0)
        val before = preferences.getFloat(way, 0f)
        preferences.edit {
            putFloat(FIXED, now.fixed)
            putFloat(STEP, now.step)
            // A plain mean at first, so that no single breath decides; later it keeps up with the device.
            putFloat(way, before + (measured.step - before) / minOf(count + 1, 2 * ENOUGH))
            putInt(way + COUNT, count + 1)
        }
    }

    fun refuseAcceleration() = preferences.edit {
        putFloat(WITH, Float.MAX_VALUE)
        putInt(WITH + COUNT, ENOUGH)
    }

    private companion object {
        const val FIXED = "speech.cost.fixed"
        const val STEP = "speech.cost.step"
        const val DARK_FIXED = "speech.cost.dark.fixed"
        const val DARK_STEP = "speech.cost.dark.step"
        const val WITH = "speech.xnnpack.step"
        const val WITHOUT = "speech.cpu.step"
        const val COUNT = ".count"

        /** Which networks the rest was measured with: 1 the publisher's, 3 the fast ones. */
        const val NETWORKS = "speech.cost.networks"

        /** How many times slower the voice was seen to be made with the screen off. */
        const val DARK_LOSS = 2.8f

        /** Letters the voice speaks in a second, on the whole. */
        const val LETTERS_A_SECOND = 15f

        /** Breaths after which a way that is this many times slower needs no more trying. */
        const val CLEAR = 2
        const val CLEARLY = 1.1f

        /** Breaths after which one way of running is known well enough. */
        const val ENOUGH = 8
    }
}

/** The highest speed of each core, as far as the device tells. */
private fun coreSpeeds(): List<Int> = List(Runtime.getRuntime().availableProcessors()) { core ->
    runCatching { File("/sys/devices/system/cpu/cpu$core/cpufreq/cpuinfo_max_freq").readText().trim().toInt() }.getOrDefault(0)
}

/**
 * How many threads the networks get: one for each strong core, as the weak ones would hold the others
 * up, and no more than four, beyond which more of them gain nothing.
 */
internal fun strongCores(speeds: List<Int>): Int {
    val top = speeds.maxOrNull() ?: 0
    val strong = if (top <= 0) speeds.size / 2 else speeds.count { it >= top * .8f }
    // One prime core alone among middling ones: those next to it still count for more than the weak.
    val next = speeds.filter { it in 1 until (top * .8f).toInt() }.maxOrNull() ?: 0
    val enough = if (strong >= 2 || next == 0) strong else strong + speeds.count { it >= next * .95f && it < top * .8f }
    return enough.coerceIn(minOf(2, speeds.size.coerceAtLeast(1)), 4)
}
