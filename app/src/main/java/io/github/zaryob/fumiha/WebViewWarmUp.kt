package io.github.zaryob.fumiha

import android.os.Handler
import android.os.Looper
import android.os.MessageQueue
import android.webkit.WebView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

/** Whether this process has already started the system web view engine. */
private var webViewWarmed = false

/**
 * Starts the system web view engine once, while the library sits idle, so the first book opened
 * does not pay for it. On an old phone the first web view made in a process loads the engine and
 * takes about a second.
 *
 * The view is made off any window and thrown away at once: it must draw nothing and cost no e-ink
 * refresh. The engine itself stays loaded for the chapters the reader makes. Idle and a short wait
 * keep it out of the first frames of the library, and [stillIdle] stops it once a book is opening.
 */
@Composable
internal fun WarmUpWebViewOnIdle(stillIdle: () -> Boolean) {
    val context = LocalContext.current.applicationContext
    val idleCheck by rememberUpdatedState(stillIdle)
    DisposableEffect(Unit) {
        if (webViewWarmed) {
            onDispose { }
        } else {
            val handler = Handler(Looper.getMainLooper())
            val warm = Runnable {
                if (webViewWarmed || !idleCheck()) return@Runnable
                webViewWarmed = true
                runCatching { WebView(context) }.getOrNull()?.destroy()
            }
            val queue = Looper.myQueue()
            val idle = MessageQueue.IdleHandler {
                handler.postDelayed(warm, WARM_DELAY_MS)
                false
            }
            queue.addIdleHandler(idle)
            onDispose {
                queue.removeIdleHandler(idle)
                handler.removeCallbacks(warm)
            }
        }
    }
}

/** A little after the library's first frame, so scrolling it is not held up by the engine coming up. */
private const val WARM_DELAY_MS = 400L
