package io.github.zaryob.fumiha

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedDispatcher
import io.github.zaryob.fumiha.core.ui.backFinishes
import io.github.zaryob.fumiha.core.ui.backProgress
import kotlin.math.abs

/**
 * Tells a finger that comes in from the left edge from every other touch there. It is one only once
 * it has gone [slop] pixels inwards, and more so than up or down, before it has rested long enough to
 * pick a word. Until then the touch is the page's: a tap at the edge turns the page as ever.
 */
internal class EdgeSwipe(private val slop: Float, private val restMs: Long) {
    private var waits = false
    private var fromX = 0f
    private var fromY = 0f
    private var since = 0L

    fun down(x: Float, y: Float, at: Long, edge: Float) {
        waits = x < edge
        fromX = x
        fromY = y
        since = at
    }

    /** Another finger, or the touch is over. */
    fun giveUp() {
        waits = false
    }

    /** Whether the finger, now here, is found to be coming in from the edge. */
    fun comesIn(x: Float, y: Float, at: Long): Boolean {
        if (!waits) return false
        val across = x - fromX
        val along = abs(y - fromY)
        if (at - since > restMs || along > slop && along >= across || across < -slop) waits = false
        else if (across > slop && across > along) {
            waits = false
            return true
        }
        return false
    }
}

/**
 * Back by a finger from the left edge while a page is on the screen. The system leaves its own gesture
 * out for as long as it hides its bars there: the first swipe would only bring them in. The gesture is
 * handed to the app's Back like the system's, with its progress, and the page's views are told that
 * the touch was not theirs. The pen never starts it.
 */
internal class EdgeBack(private val back: OnBackPressedDispatcher, private val view: () -> View) {
    /** How wide the edge is, in pixels; none where the device has no such gesture. */
    var edge = 0

    private val swipe by lazy {
        EdgeSwipe(ViewConfiguration.get(view().context).scaledTouchSlop.toFloat(), ViewConfiguration.getLongPressTimeout().toLong())
    }
    private var follows = false
    private var fromX = 0f
    private var speed: VelocityTracker? = null

    /**
     * Whether [event] belongs to the gesture and is not for the views, which are sent what they have to
     * know through [views]. [may] is asked as a finger comes down on the edge.
     */
    @SuppressLint("VisibleForTests")
    fun takes(event: MotionEvent, may: () -> Boolean, views: (MotionEvent) -> Unit): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                stop()
                if (event.x >= edge || event.getToolType(0) != MotionEvent.TOOL_TYPE_FINGER || !may()) swipe.giveUp()
                else {
                    fromX = event.x
                    swipe.down(event.x, event.y, event.eventTime, edge.toFloat())
                }
                return false
            }
            MotionEvent.ACTION_POINTER_DOWN -> swipe.giveUp()
            MotionEvent.ACTION_MOVE -> {
                if (!follows && swipe.comesIn(event.x, event.y, event.eventTime)) {
                    follows = true
                    speed = VelocityTracker.obtain()
                    val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
                    views(cancel)
                    cancel.recycle()
                    back.dispatchOnBackStarted(told(event))
                }
                if (follows) {
                    speed?.addMovement(event)
                    back.dispatchOnBackProgressed(told(event))
                }
            }
            MotionEvent.ACTION_UP -> {
                swipe.giveUp()
                if (follows) {
                    val density = view().resources.displayMetrics.density
                    speed?.computeCurrentVelocity(1000)
                    val fast = (speed?.xVelocity ?: 0f) / density
                    val finishes = backFinishes((event.x - fromX) / density, fast)
                    stop(cancel = !finishes)
                    if (finishes) back.onBackPressed()
                    return true
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                swipe.giveUp()
                if (follows) {
                    stop()
                    return true
                }
            }
        }
        return follows
    }

    @SuppressLint("VisibleForTests")
    private fun stop(cancel: Boolean = true) {
        if (!follows) return
        follows = false
        speed?.recycle()
        speed = null
        if (cancel) back.dispatchOnBackCancelled()
    }

    @SuppressLint("VisibleForTests")
    private fun told(event: MotionEvent): BackEventCompat {
        val density = view().resources.displayMetrics.density
        return BackEventCompat(event.x, event.y, backProgress((event.x - fromX) / density, view().width / density), BackEventCompat.EDGE_LEFT)
    }
}
