package io.github.zaryob.fumiha

/** How long the new view is given to be drawn before the panel is cleaned. */
internal const val NOTEBOOK_SWITCH_REFRESH_MS = 600L

/** Where a notebook is on the screen, if anywhere: its own screen, over the book, or beside it. */
internal fun notebookView(screen: String, fullNotebook: Boolean, split: String): String = when {
    screen == "notes" -> "screen"
    screen != "reader" -> ""
    fullNotebook -> "overBook"
    split == "text" -> "besideBook"
    else -> ""
}

/**
 * A notebook coming or going swaps nearly the whole screen, and the panel's ordinary update leaves
 * the old page showing through. That change asks for one full refresh.
 */
internal fun leavesGhostsBehind(before: String, after: String): Boolean = before != after
