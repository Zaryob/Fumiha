package io.github.zaryob.fumiha.state

/** After this long away from a book its page says once that this is where reading stopped. */
const val LONG_BREAK_MS = 3L * 24 * 60 * 60 * 1000

/** Set while the foot line says so; it goes with the first move in the book and with leaving the reader. */
private const val WERE_HERE = "r.wereHere"

/** Goes to the head of the chapter that begins on the page after the colon, also from within that same page. */
const val CHAPTER_HEAD = "chapterHead"

/** Whether someone back at [now] has been away from a book last read at [lastRead] for long; never for one not read yet. */
fun isLongBreak(lastRead: Long?, now: Long): Boolean = lastRead != null && lastRead > 0 && now - lastRead >= LONG_BREAK_MS

/**
 * The book in this state as it is come back to at [now]. [elsewhere] says that it was opened at a
 * passage or a page that was asked for, which is not where reading stopped.
 */
fun UiState.comingBack(lastRead: Long?, now: Long, elsewhere: Boolean = false): UiState =
    update(WERE_HERE to (!elsewhere && isLongBreak(lastRead, now)))

/** The app is back at [now] with the book still open, having been left at [leftAt]; a line already there stays until a move. */
fun UiState.backInApp(leftAt: Long?, now: Long): UiState = if (isLongBreak(leftAt, now)) comingBack(leftAt, now) else this

/** The page has been left, by a turn or a jump: the line has been read, and does not come again for this return. */
fun UiState.movedOn(): UiState = if (b(WERE_HERE)) update(WERE_HERE to false) else this

/** Whether the foot line may still say it, before a turn that can yet be taken back. */
val UiState.saysWereHere: Boolean get() = b(WERE_HERE)

/** A page let go of too early has fallen back: nothing was turned, and what was [said] before the pull stands. */
fun UiState.turnTakenBack(said: Boolean): UiState = if (said) update(WERE_HERE to true) else this

/**
 * This state, come from [before] by an action: leaving the reader ends the line as a turned page
 * does, and the way back to a note goes with the page it was opened from.
 */
internal fun UiState.leavingReaderOf(before: UiState): UiState {
    if (before.s("screen") != "reader" || s("screen") == "reader") return this
    val left = movedOn()
    return if (left.value("r.returnNote") != null) left.update("r.returnNote" to null) else left
}

/** What the foot line says after a long break. [chapterPage] is where the chapter begins; null in a book that names no chapter there. */
data class WereHere(val chapterPage: Int?)

/**
 * The line shown after a long break, or null. At the head of a chapter and on the book's first page
 * there is nothing before the place to look back at, so nothing is said. While a flowing book has not
 * told how far into the chapter its page is, the line waits.
 */
fun UiState.wereHere(): WereHere? {
    if (!b(WERE_HERE) || b("r.menuHint")) return null
    val page = i("r.page")
    val start = document.chapters.lastOrNull { it.page <= page }?.page ?: return WereHere(null).takeIf { page > 1 }
    val within = page > start || i("r.parts") > 0 && i("r.part") > 1
    return WereHere(start).takeIf { within }
}
