package io.github.zaryob.fumiha.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay

/** A word that something was done, and one that takes reading or can be touched. */
const val MESSAGE_MS = 4_000L
const val LONG_MESSAGE_MS = 8_000L

/**
 * How long a message stays on the screen, or null where it stays until something replaces it: one
 * that ends in an ellipsis says that work is under way, and the end of the work has its own word.
 */
fun messageStays(message: String): Long? = when {
    message.endsWith('…') || message.endsWith("...") -> null
    message.length > 45 -> LONG_MESSAGE_MS
    else -> MESSAGE_MS
}

/**
 * Takes [message] away once it has been up long enough, by asking for [action]. A message used to
 * stay until the next thing the reader did. [held] keeps one that says what to do on the page.
 */
@Composable
fun MessageTimeout(message: String, action: String = "messageOver", held: Boolean = false) {
    val dispatch by rememberUpdatedState(LocalDispatch.current)
    LaunchedEffect(message, held) {
        if (message.isEmpty() || held) return@LaunchedEffect
        delay(messageStays(message) ?: return@LaunchedEffect)
        dispatch(action)
    }
}
