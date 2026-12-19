package io.github.zaryob.fumiha

/**
 * Which page of a book is handed to its web view first.
 *
 * The EPUB engine loads the page being opened together with the one before it and the one after,
 * and all three are laid out on a single thread: on a mid-range phone the two that cannot be seen
 * kept the one that can from showing for seconds. So for a short while after the reader goes
 * somewhere, the pages beside the one it goes to are held back until that one has had a head start.
 * Nothing is held once that while is over, so searching, speech and the like read at full speed.
 */
internal class PageGate {
    private var page: Any? = null
    private var armedAt = 0L
    private var servedAt: Long? = null

    /** The reader is about to show [page] at [now]; with null nothing is held. */
    @Synchronized
    fun arm(page: Any?, now: Long) {
        this.page = page
        armedAt = now
        servedAt = null
    }

    /**
     * For how many milliseconds the page [asked] is to be held at [now], having first been asked
     * for at [since]; 0 hands it out. Ask again once that time has passed.
     */
    @Synchronized
    fun hold(asked: Any, since: Long, now: Long): Long {
        val target = page ?: return 0
        if (now - armedAt > ARMED_MS) return 0
        if (asked == target) {
            if (servedAt == null) servedAt = now
            return 0
        }
        // The page itself may be asked for a moment after its neighbours.
        val served = servedAt ?: return if (now - since < LATE_MS) POLL_MS else 0
        return (served + HEAD_START_MS - now).coerceAtLeast(0)
    }

    companion object {
        /** How long the page being shown has the web view to itself. */
        const val HEAD_START_MS = 1200L
        private const val ARMED_MS = 5000L
        private const val LATE_MS = 400L
        private const val POLL_MS = 20L
    }
}
