package io.github.zaryob.fumiha.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Something open inside a screen as Back sees it: whether it lies [over] what is written on, and
 * whether the screen under it is shown while a finger draws it aside ([showsBeneath]).
 */
data class InnerPage(val over: Boolean = true, val showsBeneath: Boolean = false)

/**
 * What stands open inside a screen and closes itself, like the papers inside a new notebook, in the
 * order it was opened. The app's state does not know of it. Android's own Back keeps such a list; this
 * is the one for a system that has none.
 */
class InnerBacks {
    private class Open(val page: InnerPage, val close: () -> Unit)

    private val open = mutableListOf<Open>()

    /** What was opened last, or null when nothing inside the screen is open. */
    val top: InnerPage? get() = open.lastOrNull()?.page

    /** Remembers what [close] puts away, until the function given back is called. */
    fun add(page: InnerPage, close: () -> Unit): () -> Unit {
        val entry = Open(page, close)
        open += entry
        return { open -= entry }
    }

    /** Closes what was opened last. */
    fun close() {
        open.lastOrNull()?.close?.invoke()
    }
}

/** The list Back asks before the app's own; null where the system keeps it, and for a screen that is only looked at. */
val LocalInnerBacks = staticCompositionLocalOf<InnerBacks?> { null }

/** Has Back call [onBack] for as long as this is shown, through [LocalInnerBacks]. */
@Composable
fun InnerBackHandler(page: InnerPage = InnerPage(), onBack: () -> Unit) {
    val backs = LocalInnerBacks.current ?: return
    val back by rememberUpdatedState(onBack)
    DisposableEffect(backs, page) {
        val gone = backs.add(page) { back() }
        onDispose(gone)
    }
}
