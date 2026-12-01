package io.github.zaryob.fumiha

/**
 * The tools whose stroke the firmware cannot draw while the pen moves: shapes and the underline and
 * strike-through marks. The app takes the pen for them and draws them itself.
 */
internal val PREVIEWED_PEN_TOOLS = setOf("shapes", "underline", "strike", "fill", "textbox")

/**
 * Puts a stroke or shape the app draws under the pen on the panel quickly. The ordinary refresh of
 * every frame ran the page's full waveform and trailed the pen; while the pen moves it is held, and
 * only the area the shape covers now and covered a frame ago is updated, in the fastest waveform,
 * at the pace the panel can take. When
 * the pen lifts the ordinary refresh comes back and that area is redrawn cleanly once.
 */
internal class InkPreviewRepaint(
    private val boox: BooxDisplay,
    private val view: android.view.View,
) : io.github.zaryob.fumiha.prototype.reader.InkPreviewFrame {
    private var holding = false
    private var shown: android.graphics.Rect? = null
    private var pending: android.graphics.Rect? = null
    private var touched: android.graphics.Rect? = null
    private var posted = false
    private var lastRefreshAt = 0L
    private val flush = Runnable {
        posted = false
        val area = pending ?: return@Runnable
        pending = null
        if (holding) {
            lastRefreshAt = android.os.SystemClock.uptimeMillis()
            boox.refreshRegion(view, area, fast = true)
        }
    }

    override fun onPreview(area: android.graphics.Rect?) {
        if (area == null) {
            finish()
            return
        }
        if (!holding) {
            boox.disableUiPost(view)
            holding = true
        }
        val next = android.graphics.Rect(area).apply { shown?.let(::union) }
        pending = pending?.apply { union(next) } ?: next
        touched = touched?.apply { union(next) } ?: android.graphics.Rect(next)
        shown = android.graphics.Rect(area)
        // The app draws the new frame first; the panel is told just after, and never faster than it
        // can update: requests sent sooner queued up, and the shape fell further behind the pen.
        if (!posted) {
            posted = true
            val sincePanel = android.os.SystemClock.uptimeMillis() - lastRefreshAt
            view.postDelayed(flush, maxOf(FRAME_DELAY_MS, PANEL_UPDATE_MS - sincePanel))
        }
    }

    /** Ends the preview: the ordinary refresh comes back and the area is cleaned up once. */
    fun finish() {
        if (!holding) return
        holding = false
        view.removeCallbacks(flush)
        posted = false
        pending = null
        val area = touched
        touched = null
        shown = null
        boox.enableUiPost(view)
        if (area != null) view.postDelayed({ boox.refreshRegion(view, area, fast = false) }, SETTLE_DELAY_MS)
    }

    private companion object {
        const val FRAME_DELAY_MS = 24L
        // About how long the panel takes for one fast update.
        const val PANEL_UPDATE_MS = 120L
        const val SETTLE_DELAY_MS = 80L
    }
}
