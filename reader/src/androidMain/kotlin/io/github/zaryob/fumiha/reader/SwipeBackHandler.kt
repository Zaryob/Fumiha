package io.github.zaryob.fumiha.reader

import android.content.res.Resources
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.zaryob.fumiha.core.ui.BackSwipe

/**
 * Answers the system's Back with [onBack], at once and exactly once for each. While a finger draws the
 * screen aside [swipe] is told where it is, if [follows] says so as the gesture begins. A key or a
 * button has no way to follow, and neither has a device whose system says nothing before the finger
 * is gone; there only [onBack] is called.
 */
@Composable
fun SwipeBackHandler(enabled: Boolean = true, swipe: BackSwipe?, follows: () -> Boolean = { true }, onBack: () -> Unit) {
    val back by rememberUpdatedState(onBack)
    val asked by rememberUpdatedState(follows)
    val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher ?: return
    val owner = LocalLifecycleOwner.current
    val callback = remember(swipe) {
        object : OnBackPressedCallback(enabled) {
            private var from = Float.NaN
            private var refused = false

            override fun handleOnBackStarted(backEvent: BackEventCompat) {
                from = backEvent.touchY
                refused = false
            }

            override fun handleOnBackProgressed(backEvent: BackEventCompat) {
                if (swipe == null || refused || backEvent.progress <= 0f && !swipe.underWay) return
                if (!swipe.underWay) {
                    if (!asked()) {
                        refused = true
                        return
                    }
                    swipe.begin(fromRight = backEvent.swipeEdge == BackEventCompat.EDGE_RIGHT)
                }
                val lean = (backEvent.touchY - from) / Resources.getSystem().displayMetrics.density
                swipe.move(backEvent.progress, if (lean.isNaN()) 0f else lean)
            }

            override fun handleOnBackCancelled() {
                swipe?.end()
            }

            override fun handleOnBackPressed() {
                swipe?.end()
                back()
            }
        }
    }
    SideEffect { callback.isEnabled = enabled }
    DisposableEffect(owner, dispatcher, callback) {
        dispatcher.addCallback(owner, callback)
        onDispose {
            callback.remove()
            swipe?.end()
        }
    }
}
