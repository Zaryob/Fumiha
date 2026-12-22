package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.state.UiState

/**
 * Two notebooks side by side. Each has a reader of its own, so each saves to its own notebook and
 * to no other; what is asked on one of them is sorted here into what is that notebook's own, what
 * belongs to the screen the two share, and what ends the pair.
 */
enum class NotebookPairRoute {
    /** The notebook the action was asked on does it: its pages, its paper, its name, its strokes. */
    Own,

    /** The first reader does it: the pen in hand, the settings, how the two pages are laid. */
    First,

    /** The pair ends first, each notebook saved; then the first reader does it. */
    EndThenFirst,

    /** The notebook it was asked on stays, alone, in the first reader's place; then that reader does it. */
    KeepThenFirst,

    /** The notebook it was asked on closes; the other stays alone. */
    Close,

    /** The notebook it was asked on stays alone; the other closes. */
    CloseOther,
}

/** A notebook is put beside the one on screen; the payload is its id. */
const val NOTEBOOK_PAIR_OPEN = "notePair"

/** The page beside the notebook the menu is open on closes. */
const val NOTEBOOK_PAIR_CLOSE = "notePairClose"

/** The notebook the menu is open on closes; the one beside it stays. */
const val NOTEBOOK_PAIR_LEAVE = "notePairLeave"

/** What only one of the two notebooks can answer: it is done to that notebook's own pages. */
private val notebookOwnCommands = setOf(
    "scrapUndo", "scrapRedo", "scrapClearInk", "noteNewPage", "noteRename", "noteTemplate", "noteCreate", "exportStudyNote",
)

/**
 * Where [action] goes when it was asked on one of two notebooks side by side: on the second one
 * with [onSecond], [first] and [second] being the notebooks the two readers hold.
 */
fun notebookPairRoute(action: String, onSecond: Boolean, first: String, second: String): NotebookPairRoute {
    val command = action.substringBefore(':')
    val payload = action.substringAfter(':', "")
    val own = if (onSecond) second else first
    val other = if (onSecond) first else second
    return when {
        command == NOTEBOOK_PAIR_CLOSE -> NotebookPairRoute.CloseOther
        command == NOTEBOOK_PAIR_LEAVE -> NotebookPairRoute.Close
        // Another notebook takes the place of the one beside; the one it was asked on stays.
        command == NOTEBOOK_PAIR_OPEN -> when {
            heldByOtherReader(payload, own) || heldByOtherReader(payload, other) -> NotebookPairRoute.First
            onSecond -> NotebookPairRoute.KeepThenFirst
            else -> NotebookPairRoute.First
        }
        // One notebook is never open in both: asked for the one beside it, the pair ends and that
        // notebook is alone on screen.
        command == "noteSelect" || command == "noteOpen" -> when {
            heldByOtherReader(payload, other) -> NotebookPairRoute.EndThenFirst
            else -> NotebookPairRoute.Own
        }
        // A notebook that is deleted is on neither page any more.
        command == "noteDelete" || command == "notePurge" ->
            if (payload == first || payload == second) NotebookPairRoute.EndThenFirst else NotebookPairRoute.First
        // A book comes to stand beside this notebook, or one of its quotes opens its book.
        command == "noteBeside" || command == "scrapSource" -> if (onSecond) NotebookPairRoute.KeepThenFirst else NotebookPairRoute.First
        command in notebookOwnCommands -> NotebookPairRoute.Own
        // The pen in hand, the settings and how the two pages are laid belong to the screen.
        else -> NotebookPairRoute.First
    }
}

/**
 * Whether [asked] may open beside the notebook [open]: it is one of [known], and not the one that
 * is open already, which can never stand in both places.
 */
fun notebookPairAllowed(asked: String, open: String, known: List<String>): Boolean =
    asked.isNotEmpty() && asked in known && !heldByOtherReader(asked, open)

/**
 * Of two pages written on in turn, the one a step is taken back on (or done again): the one
 * [written] last while it has a step, else the other; with nothing written yet, the one in
 * [front]. Null when neither has a step. [can] says for each whether it has one.
 */
fun notebookPairStepTarget(written: Int, front: Int, can: List<Boolean>): Int? {
    val start = if (written in can.indices) written else front.coerceIn(0, can.lastIndex)
    return when {
        can[start] -> start
        can[1 - start] -> 1 - start
        else -> null
    }
}

/**
 * The state the second notebook's page and menu are drawn from: everything about the notebook is
 * its own reader's ([own]), everything about the screen is the [first] reader's, so the pen in hand
 * and the settings are one for both. Each side knows the notebook beside it under "notes.pair".
 */
fun notebookPairView(own: UiState, first: UiState, beside: String): UiState {
    val notes = (own.value("notes") as? Map<*, *>).orEmpty().mapKeys { it.key.toString() } +
        mapOf("pair" to beside, "pairs" to first.b("notes.pairs"))
    return first.update("notes" to notes, "r.scrapToast" to own.value("r.scrapToast"))
}

/** The notebooks that can come to stand beside [open], the one written in last first, narrowed by [query]. */
fun notebookPairCandidates(state: UiState, open: String, query: String): List<io.github.zaryob.fumiha.state.StudyNotebookView> {
    val words = query.trim()
    return state.studyNotebooks().filter { it.id != open && (words.isEmpty() || it.title.contains(words, ignoreCase = true)) }
        .sortedByDescending { it.updatedAt }
}
