package io.github.zaryob.fumiha

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/**
 * Keeps the screen on while a book is open and, with a sleep timer set, lets it go to sleep once
 * the reader has not touched it for that long: a reader who falls asleep does not leave it lit.
 * Any touch or key wakes it again. The screen effects are given from outside so this can be tested.
 */
internal class ReadingWakeTimer(
    private val clock: () -> Long,
    private val keepScreenOn: (Boolean) -> Unit,
    private val sleepScreen: () -> Unit,
    private val wakeScreen: () -> Unit,
) {
    private val lastActivity = MutableStateFlow(clock())

    @Volatile var asleep = false
        private set

    /** The screen was let go ahead of time, so that the device's own countdown ends with ours. */
    @Volatile private var letGo = false

    /**
     * The device waits by itself for as long as the timer asks, so the screen is not held at all.
     * Letting go of it counts as use to the device: held and let go, it began its wait again when
     * the light went out, and stood dark but awake for as long once more.
     */
    @Volatile private var deviceCounts = false

    /** The reader is off the screen: the device sleeps, or another app is in front. */
    private val away = MutableStateFlow(false)

    /**
     * The reader left the screen. A device that went to sleep by its own time kept the countdown
     * here running, and it ended the moment the device woke: the light went out in the reader's face.
     */
    fun left() {
        away.value = true
    }

    /** The reader is on screen again: the countdown starts over, and a light it had put out comes back. */
    fun returned() {
        lastActivity.value = clock()
        if (!away.value) return
        away.value = false
        activity()
    }

    /** A touch, key or page turn. Returns true when it woke the screen, so it should do nothing else. */
    fun activity(): Boolean {
        lastActivity.value = clock()
        if (letGo && !deviceCounts) {
            letGo = false
            keepScreenOn(true)
        }
        if (!asleep) return false
        asleep = false
        wakeScreen()
        letGo = deviceCounts
        keepScreenOn(!deviceCounts)
        return true
    }

    /**
     * Runs while the reader is shown with these settings; cancelled when they change.
     * [busy] is true while something else keeps the reader going, such as reading aloud.
     *
     * The device starts its own countdown, [deviceSleepMs], only when it is let go. Let go at the
     * end, it would stand with its light out and its screen still on for that long again; so it is
     * let go that much earlier, and the light goes out as the device falls asleep.
     */
    suspend fun run(
        keepAwake: Boolean,
        sleepAfterMs: Long,
        deviceSleepMs: Long = 0,
        busy: () -> Boolean = { false },
    ) {
        if (!keepAwake) {
            keepScreenOn(false)
            return
        }
        lastActivity.value = clock()
        deviceCounts = sleepAfterMs in 1..deviceSleepMs
        letGo = deviceCounts && !busy()
        keepScreenOn(!letGo)
        val letGoAfterMs = (sleepAfterMs - deviceSleepMs.coerceAtLeast(0)).coerceAtLeast(0)
        try {
            if (sleepAfterMs <= 0) awaitCancellation()
            while (true) {
                if (away.value) away.first { !it }
                val idle = clock() - lastActivity.value
                if (idle >= sleepAfterMs && busy()) {
                    delay(BUSY_CHECK_MS)
                } else if (idle >= sleepAfterMs) {
                    asleep = true
                    letGo = false
                    keepScreenOn(false)
                    sleepScreen()
                    val stamp = lastActivity.value
                    lastActivity.first { it != stamp }
                } else {
                    val release = idle >= letGoAfterMs && !busy()
                    if (release != letGo) {
                        letGo = release
                        keepScreenOn(!release)
                    }
                    val next = if (idle < letGoAfterMs) letGoAfterMs else sleepAfterMs
                    delay((next - idle).coerceIn(MIN_CHECK_MS, MAX_CHECK_MS))
                }
            }
        } finally {
            if (asleep) {
                asleep = false
                wakeScreen()
            }
            letGo = false
            deviceCounts = false
            keepScreenOn(false)
        }
    }

    companion object {
        private const val MIN_CHECK_MS = 50L
        private const val MAX_CHECK_MS = 30_000L
        private const val BUSY_CHECK_MS = 5_000L
    }
}
