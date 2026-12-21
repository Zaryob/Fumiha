package io.github.zaryob.fumiha.state

import io.github.zaryob.fumiha.notebook.sortedAs as sortedAsNotebook

// The notebook model now lives in :notebook. These aliases and forwarders keep the state
// module's existing names and signatures working.
typealias StudyNotebookView = io.github.zaryob.fumiha.notebook.StudyNotebookView
typealias StudyEntryView = io.github.zaryob.fumiha.notebook.StudyEntryView
typealias NotebookCover = io.github.zaryob.fumiha.notebook.NotebookCover

val notebookCoverPatterns get() = io.github.zaryob.fumiha.notebook.notebookCoverPatterns
val notebookCoverColors get() = io.github.zaryob.fumiha.notebook.notebookCoverColors
val notebookSorts get() = io.github.zaryob.fumiha.notebook.notebookSorts

const val NOTEBOOK_COVER_PAGE = io.github.zaryob.fumiha.notebook.NOTEBOOK_COVER_PAGE

fun defaultNotebookCover(notebookId: String): NotebookCover =
    io.github.zaryob.fumiha.notebook.defaultNotebookCover(notebookId)
fun notebookCover(raw: String, notebookId: String): NotebookCover? =
    io.github.zaryob.fumiha.notebook.notebookCover(raw, notebookId)
fun notebookBooks(owners: Map<String, String?>, lastUsed: Map<String, String>): Map<String, String> =
    io.github.zaryob.fumiha.notebook.notebookBooks(owners, lastUsed)
fun bookNotebooks(
    owners: Map<String, String?>,
    lastUsed: Map<String, String>,
    updatedAt: Map<String, Long>,
): Map<String, String> = io.github.zaryob.fumiha.notebook.bookNotebooks(owners, lastUsed, updatedAt)

fun List<StudyNotebookView>.sortedAs(sort: String, names: Comparator<in String>): List<StudyNotebookView> =
    this.sortedAsNotebook(sort, names)

/** The notebook the library offers to open from a book, if the book has one. */
fun UiState.notebookOfBook(book: Int): StudyNotebookView? {
    val id = (value("notes.byBook") as? Map<*, *>)?.get(book.toString())?.toString() ?: return null
    return studyNotebooks().firstOrNull { it.id == id }
}
