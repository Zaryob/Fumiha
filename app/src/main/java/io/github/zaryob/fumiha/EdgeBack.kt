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
 * it has gone [slop] pixels inwards, and more so than up or down; where a word can be picked, before it
 * has rested the [restMs] that takes. Until then the touch is the screen's: a tap at the edge is one as ever.
 */
internal class EdgeSwipe(private val slop: Float, private val restMs: Long) {
    private var waits = false
    private var fromX = 0f
    private var fromY = 0f
    private var since = 0L
    private var picksWords = false

    fun down(x: Float, y: Float, at: Long, edge: Float, picksWords: Boolean) {
        this.picksWords = picksWords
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
        if (picksWords && at - since > restMs || along > slop && along >= across || across < -slop) waits = false
        else if (across > slop && across > along) {
            waits = false
            return true
        }
        return false
    }
}

/** Whether a device goes back by a swipe from the side: its [navigation] says so (0 and 1 are those with keys), or, where it says nothing, the [edges] it keeps for that. */
internal fun goesBackBySwipe(navigation: Int, edges: Int): Boolean = navigation == 2 || navigation !in 0..1 && edges > 0

/**
 * Back by a finger from the left edge, on every screen. The gesture is handed to the app's Back like
 * the system's, with its progress, and the views are told that the touch was not theirs, so that what
 * lies under the finger is not pressed when it lifts. Should the system take the touch for a gesture of
 * its own after all, the touch is cancelled here and only the system's counts. The pen never starts it.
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
     * know through [views]. [may] is asked as a finger comes down on the edge; [picksWords] says whether
     * one that rests there picks a word.
     */
    @SuppressLint("VisibleForTests")
    fun takes(event: MotionEvent, may: () -> Boolean, picksWords: Boolean, views: (MotionEvent) -> Unit): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                stop()
                if (event.x >= edge || event.getToolType(0) != MotionEvent.TOOL_TYPE_FINGER || !may()) swipe.giveUp()
                else {
                    fromX = event.x
                    swipe.down(event.x, event.y, event.eventTime, edge.toFloat(), picksWords)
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
