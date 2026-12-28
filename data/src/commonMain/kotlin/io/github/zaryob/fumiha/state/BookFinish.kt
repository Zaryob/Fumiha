package io.github.zaryob.fumiha.state

/** How the reader goes on from the page in view, as far as the end of a book is concerned. */
enum class LastMove {
    /** A turn to the page after it, however it was asked for. */
    Forward,
    /** The book is left for the library. */
    ToLibrary,
    /** The voice has read the last sentence there is. */
    VoiceEnded,
    /** To another book, a notebook, a page over this one, or by a link: the book is only put aside. */
    Elsewhere,
}

/** What a finished book's progress is, in percent. Reading alone never comes to it. */
const val BOOK_FINISHED = 100

/**
 * Whether [move] finishes a book that is at [progress]: the reader has its last page before them, alone or
 * as one of two, and goes on from it. A book already finished is not finished again.
 */
fun bookEnds(move: LastMove, onLastPage: Boolean, progress: Int?): Boolean = progress != BOOK_FINISHED && when (move) {
    LastMove.Forward, LastMove.ToLibrary -> onLastPage
    LastMove.VoiceEnded -> true
    LastMove.Elsewhere -> false
}

/** The progress kept of a book that was at [kept] and is now read as far as [reached] percent: a page that is only seen does not finish it. */
fun keptProgress(kept: Int?, reached: Int): Int =
    if (kept == BOOK_FINISHED) BOOK_FINISHED else reached.coerceIn(0, BOOK_FINISHED - 1)

/** Whether the last page of the open book is in view. A flowing book that is not laid out yet cannot say, and has not. */
fun UiState.onLastPage(): Boolean {
    if (b("r.loading") || b("r.err")) return false
    val screens = i("r.parts")
    if (screens > 0) {
        val files = ints("r.scr.starts")
        val lastFile = if (files.isNotEmpty()) i("r.scr.file") == files.lastIndex else i("r.page") >= document.pages
        return lastFile && i("r.part") >= screens
    }
    if (b("r.epub")) return false
    // Two pages of one book beside each other are turned as one.
    val linked = s("r.split") == "doc" && b("r.compare.linked") && i("r.compare.book") == i("r.book")
    return i("r.page") + (if (linked || pdfSpread()) 1 else 0) >= document.pages
}

/** What [action] is for the open book when it brings the screen from this state to [next]. */
fun UiState.moveOf(action: String, next: UiState): LastMove =
    // "libDirect" is a link's, a widget's, and the way out of a book that is still opening.
    if (s("screen") == "reader" && next.s("screen") in listOf("library", "search") && action != "libDirect") LastMove.ToLibrary
    else LastMove.Elsewhere
