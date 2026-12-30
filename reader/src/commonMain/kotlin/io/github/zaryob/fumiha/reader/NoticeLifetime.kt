package io.github.zaryob.fumiha.reader

/** How long a notice at the foot of a page stands when it only says what happened. */
const val NOTICE_INFO_MS = 4_000L

/** How long it stands when it offers to take what happened back or to change it. */
const val NOTICE_ACTION_MS = 6_000L

/**
 * How long a notice with [undoOrChange] on it stays: six seconds where it offers Geri al or Değiştir,
 * and four seconds for a word that only says what happened. The offer to put a book back on its shelf
 * is another matter, and keeps its own time.
 */
fun noticeLifetimeMs(undoOrChange: Boolean): Long = if (undoOrChange) NOTICE_ACTION_MS else NOTICE_INFO_MS
