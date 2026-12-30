package io.github.zaryob.fumiha

/** What the sleep timer does to the screen when it runs out. */
internal enum class SleepScreen {
    /** An e-ink device keeps its front light and goes by its own auto-sleep time. */
    LeaveToDevice,

    /** The app darkens the screen, and the system's own sleep follows. */
    Darken,
}

/**
 * An e-ink reader keeps its light as the reader set it; everywhere else the screen is darkened by
 * the app. The device's own countdown then puts an e-ink reader to sleep, and a phone or tablet
 * sleeps once its screen is no longer kept on.
 */
internal fun sleepScreenOn(eInk: Boolean): SleepScreen =
    if (eInk) SleepScreen.LeaveToDevice else SleepScreen.Darken
