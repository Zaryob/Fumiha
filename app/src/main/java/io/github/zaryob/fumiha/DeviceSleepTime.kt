package io.github.zaryob.fumiha

import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * The device's own auto-sleep time, set to the reader's sleep timer while a book is open. A Boox goes
 * by that time alone: it passes over the window's keep-screen-on flag and refuses the wake lock.
 *
 * What stood there before is kept in [preferences] until it is put back, so that an app closed in the
 * middle puts it back at its next start. A time the reader has changed meanwhile is left as it is.
 */
internal class DeviceSleepTime(
    private val preferences: SharedPreferences,
    private val read: () -> Int,
    private val write: (Int) -> Boolean,
) {
    /** The device's own time, whatever stands there now. */
    val own: Int get() = preferences.getInt(BEFORE, 0).takeIf { it > 0 && read() == preferences.getInt(OURS, 0) } ?: read()

    /** Sets the time to [millis], once the device's own is noted; false when the device does not let it. */
    fun hold(millis: Int): Boolean {
        val before = own
        if (read() == millis) return true
        preferences.edit(commit = true) { putInt(BEFORE, before).putInt(OURS, millis) }
        if (write(millis)) return true
        forget()
        return false
    }

    /** Puts the device's own time back, if it is still ours that stands there. */
    fun release() {
        val before = preferences.getInt(BEFORE, 0)
        if (before <= 0) return
        if (read() == preferences.getInt(OURS, 0) && !write(before)) return
        forget()
    }

    private fun forget() = preferences.edit(commit = true) { remove(BEFORE).remove(OURS) }

    companion object {
        private const val BEFORE = "sleep.device.before"
        private const val OURS = "sleep.device.ours"

        /** Where the screen is not to sleep at all: the timer is off, or a book is being read aloud. */
        const val NEVER = 24 * 60 * 60_000
    }
}
