package io.github.zaryob.fumiha.state

/** How long the offer to put a deleted notebook back stays: as long as the library's for a removed book. */
const val REMOVED_NOTEBOOK_MS = REMOVED_BOOKS_MS

/**
 * The notebook deleted last, while the offer to put it back stands. It lies among the deleted ones all the same.
 * [active], [browse] and [opened] say which notebook was open, whether the list of them was on screen, and in what
 * order they had been opened; the [then] values what the deletion made of the first two.
 */
data class RemovedNotebook(
    val id: String,
    val title: String,
    val active: String,
    val browse: Boolean,
    val opened: String,
    val thenActive: String,
    val thenBrowse: Boolean,
)

/** The notebook the screens of the notebooks offer to put back; null when none was deleted a moment ago. */
fun UiState.removedNotebook(): RemovedNotebook? = value("notes.removed") as? RemovedNotebook

/** This state with the offer to put the notebook [id] back, in place of any earlier one; [before] is the state it was deleted in. */
fun UiState.offeringNotebook(id: String, before: UiState): UiState {
    val notebook = before.studyNotebooks().firstOrNull { it.id == id } ?: return update("notes.removed" to null)
    return update(
        "notes.removed" to RemovedNotebook(
            id, notebook.title, before.s("notes.active"), before.b("notes.browse"), before.s("notes.opened"),
            thenActive = s("notes.active"), thenBrowse = b("notes.browse"),
        ),
    )
}

/**
 * The offer is taken: it goes, and the notebook is the open one and the one opened last again if it
 * was. Someone who has gone to another notebook since stays there.
 */
fun UiState.puttingNotebookBack(removed: RemovedNotebook): UiState {
    val stayed = s("notes.active") == removed.thenActive && b("notes.browse") == removed.thenBrowse
    val gone = update("notes.removed" to null)
    if (!stayed) return gone
    return gone.update("notes.active" to removed.active, "notes.browse" to removed.browse, "notes.opened" to removed.opened)
}

/** The notebook [id] was brought back or deleted for good from the list of the deleted ones: nothing is left to offer. */
fun UiState.withoutNotebookOffer(id: String): UiState = if (removedNotebook()?.id == id) update("notes.removed" to null) else this

/**
 * When a notebook put back counts as last changed. It takes its own time again, [before], and with it
 * its place in the list, unless a sync may have told the other devices of the deletion made at
 * [deletedAt]: then it counts as changed [now], so that they bring it back as well.
 */
fun notebookBackTime(before: Long, deletedAt: Long, lastSync: Long, syncing: Boolean, now: Long): Long =
    if (syncing || lastSync >= deletedAt) now else before
