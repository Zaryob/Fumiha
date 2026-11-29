package io.github.zaryob.fumiha

/** How long the new view is given to be drawn before the panel is cleaned. */
internal const val NOTEBOOK_SWITCH_REFRESH_MS = 600L

/**
 * What fills the screen, for deciding when the panel needs a full refresh: a book (which one, and
 * whether a notebook is over it or beside it), a notebook on its own screen, or the library and the
 * other pages around it. The touch-zone and quick-bar settings are drawn over the book and count as
 * nothing; null while a book is still opening, so it is judged once it is shown.
 */
internal fun panelView(screen: String, book: Int, loading: Boolean, fullNotebook: Boolean, split: String): String? = when (screen) {
    "notes" -> "notebook"
    "zones", "qbset" -> ""
    "reader" -> when {
        loading -> null
        fullNotebook -> "book:$book:overBook"
        split == "text" -> "book:$book:besideBook"
        else -> "book:$book"
    }
    else -> "library"
}

/**
 * Another book, the library, or a notebook coming or going swaps nearly the whole screen, and the
 * panel's ordinary update leaves the old page showing through. That change asks for one full refresh.
 */
internal fun leavesGhostsBehind(before: String, after: String): Boolean =
    before != after && before.isNotEmpty() && after.isNotEmpty()
