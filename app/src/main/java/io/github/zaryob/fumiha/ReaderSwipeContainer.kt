package io.github.zaryob.fumiha

import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import androidx.compose.ui.geometry.Offset
import io.github.zaryob.fumiha.core.ui.PageCurl
import kotlin.math.abs

/**
 * Which way a finger dragged the page: -1 to the left, 1 to the right. Zero means it is not a
 * swipe: too little travel, more down than across, a finger held long enough that the page is
 * drawing a selection, which the drag belongs to, or a stylus, whose drag is the ink's.
 */
internal fun swipeDirection(dx: Float, dy: Float, slop: Float, heldMs: Long, longPressMs: Long, stylus: Boolean = false): Int =
    if (stylus || heldMs > longPressMs) 0 else dragDirection(dx, dy, slop)

/** The way a drag goes, once it is known to be a sideways drag at all. */
internal fun dragDirection(dx: Float, dy: Float, least: Float): Int = when {
    abs(dx) < least || abs(dx) <= abs(dy) -> 0
    dx < 0f -> -1
    else -> 1
}

/**
 * The turn a swipe asks for: the page is pulled the way the finger goes, so forward is to the left,
 * and to the right in a book that runs from right to left. The touch zones have no say: the left
 * hand's layout and a reader's own zones move what a tap does, not which way a page is pulled.
 */
internal fun swipeTurn(direction: Int, rightToLeft: Boolean): Int = if (rightToLeft) direction else -direction

/**
 * The taps of one finger on the page: down and up again in its place, before it would have picked a word.
 * A handle of picked words is a window of the system's own, so dragging one is no touch on the page at all.
 */
internal class PageTaps(private val slop: Float, private val longPressMs: Long) {
    /** When the finger of the last whole tap came down, which also tells one tap from another. */
    var last: Long? = null
        private set
    private var downAt: Long? = null
    private var x = 0f
    private var y = 0f

    fun down(x: Float, y: Float, at: Long) {
        this.x = x
        this.y = y
        downAt = at
    }

    fun moved(x: Float, y: Float) {
        if (abs(x - this.x) >= slop || abs(y - this.y) >= slop) downAt = null
    }

    fun up(at: Long) {
        downAt?.takeIf { at - it <= longPressMs }?.let { last = it }
        downAt = null
    }

    /** A second finger came down, or the touch was taken away. */
    fun lost() {
        downAt = null
    }
}

/** A shorter drag is an unsteady tap, and turns nothing. */
private const val SWIPE_LEAST_DP = 32

/**
 * The container the book is laid in. A finger dragged sideways turns the page, chapter ends
 * included; everything else (a tap, a long press, a selection, two
 * fingers) is left to the page itself. The drag is taken before the chapter's own view sees it,
 * so the page does not scroll and then turn as well. A stylus is never taken: its drag belongs to
 * the ink, which sits over the page whether the pen is the book's or the notebook's beside it.
 */
internal class ReaderSwipeContainer(context: Context) : FrameLayout(context) {
    /** A swipe was made: -1 to the left, 1 to the right. */
    var onSwipe: ((direction: Int) -> Unit)? = null

    /** Whether a swipe may turn the page now: not while a selection or a tool holds the page. */
    var swipeAllowed: () -> Boolean = { true }

    /** The sheet the page is while it is turned as paper: it follows a drag, and settles by itself how that ends. */
    var curl: PageCurl? = null

    /** Whether [x] lies beside the page, where it is drawn to the side: the chapter's own view takes no touch there. */
    var besidePage: (x: Float) -> Boolean = { false }

    /** A tap beside the page, in this view's own pixels. */
    var onTapBeside: ((x: Float, y: Float) -> Unit)? = null

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val least = SWIPE_LEAST_DP * context.resources.displayMetrics.density
    private val longPressMs = ViewConfiguration.getLongPressTimeout().toLong()
    /** The taps on the page, seen even where the chapter's own view keeps a touch to itself. */
    val taps = PageTaps(slop.toFloat(), longPressMs)
    private var downX = 0f
    private var downY = 0f
    private var downAt = 0L
    private var swiping = false
    private var stylus = false
    private var beside = false
    /** The page has gone along with this drag, so its end is no swipe. */
    private var curling = false

    /** Hands a drag that has just been judged a swipe to the page, if it curls. */
    private fun pull(ev: MotionEvent) {
        curling = curl?.grab(Offset(downX, downY), Offset(ev.x, ev.y), ev.eventTime, height.toFloat()) == true
    }

    /** Moves the page with the finger, or lets go of it. True while the drag is the page's. */
    private fun curled(ev: MotionEvent): Boolean {
        if (!curling) return false
        when {
            ev.actionMasked == MotionEvent.ACTION_UP -> curl?.release(ev.eventTime)
            ev.actionMasked == MotionEvent.ACTION_CANCEL || ev.pointerCount > 1 -> curl?.letFall()
            else -> {
                curl?.move(Offset(ev.x, ev.y), ev.eventTime)
                return true
            }
        }
        curling = false
        swiping = false
        // The rest of a touch that lost its page is nobody's.
        spent = ev.actionMasked != MotionEvent.ACTION_UP && ev.actionMasked != MotionEvent.ACTION_CANCEL
        return true
    }

    private var spent = false

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> taps.down(ev.x, ev.y, ev.eventTime)
            MotionEvent.ACTION_MOVE -> taps.moved(ev.x, ev.y)
            MotionEvent.ACTION_UP -> taps.up(ev.eventTime)
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> taps.lost()
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                downAt = ev.eventTime
                swiping = false
                spent = false
                if (curling) curl?.letFall()
                curling = false
                val tool = ev.getToolType(0)
                stylus = tool == MotionEvent.TOOL_TYPE_STYLUS || tool == MotionEvent.TOOL_TYPE_ERASER
                beside = !stylus && besidePage(ev.x)
                if (!stylus) curl?.touched()
                if (beside) return true
            }
            MotionEvent.ACTION_MOVE -> {
                // Two fingers are a pinch or a page held still, never a turn.
                if (ev.pointerCount > 1) {
                    swiping = false
                } else if (!stylus && !swiping && swipeAllowed()) {
                    swiping = swipeDirection(
                        dx = ev.x - downX, dy = ev.y - downY, slop = slop.toFloat(),
                        heldMs = ev.eventTime - downAt, longPressMs = longPressMs,
                    ) != 0
                    if (swiping) pull(ev)
                }
            }
        }
        return swiping
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (stylus) return false
        if (spent || curled(ev)) return true
        if (beside) return touchBeside(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_UP -> {
                if (swiping) {
                    // The drag was already judged a swipe when it began; a slow one still counts.
                    val direction = dragDirection(ev.x - downX, ev.y - downY, least)
                    swiping = false
                    if (direction != 0) onSwipe?.invoke(direction)
                    return true
                }
            }
            MotionEvent.ACTION_CANCEL -> swiping = false
            MotionEvent.ACTION_MOVE -> if (swiping) {
                if (ev.pointerCount > 1) swiping = false else return true
            }
        }
        return swiping
    }

    /** A finger that came down beside the page swipes and taps as it does on the page. */
    private fun touchBeside(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> if (ev.pointerCount == 1 && !swiping && swipeAllowed() && swipeDirection(
                    ev.x - downX, ev.y - downY, slop.toFloat(), ev.eventTime - downAt, longPressMs) != 0) {
                swiping = true
                pull(ev)
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> beside = false
            MotionEvent.ACTION_UP -> {
                beside = false
                val dx = ev.x - downX
                val dy = ev.y - downY
                val held = ev.eventTime - downAt
                if (abs(dx) < slop && abs(dy) < slop) {
                    if (held <= longPressMs) onTapBeside?.invoke(ev.x, ev.y)
                } else if (swipeAllowed()) {
                    val direction = dragDirection(dx, dy, least)
                    if (direction != 0) onSwipe?.invoke(direction)
                }
            }
        }
        return true
    }
}
