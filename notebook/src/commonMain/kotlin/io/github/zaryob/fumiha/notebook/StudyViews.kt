package io.github.zaryob.fumiha.notebook

import io.github.zaryob.fumiha.ink.DemoStroke

data class StudyNotebookView(
    val id: String,
    val title: String,
    val template: String,
    val count: Int,
    /** The book this notebook belongs with, as the library numbers it; 0 when it belongs with none. */
    val book: Int = 0,
    val bookTitle: String = "",
    /** When the notebook was last written in, in milliseconds; 0 when not known. */
    val updatedAt: Long = 0,
    /** Its cover as chosen, empty when it wears its default one; see [notebookCover]. */
    val cover: String = "",
    /** When it was deleted, for one waiting among the deleted notebooks; otherwise 0. */
    val deletedAt: Long = 0,
    /** How many pages it has; 0 when not known. */
    val pages: Int = 0,
)

data class StudyEntryView(
    val id: String,
    val noteId: String,
    val kind: String,
    val body: String,
    val quote: String,
    val bookId: Int?,
    val bookKey: String?,
    val bookTitle: String,
    val page: Int,
    val citation: String,
    val location: String = "",
    val hasInk: Boolean = false,
    val inkStrokes: List<DemoStroke> = emptyList(),
)

