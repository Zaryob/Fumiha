package io.github.zaryob.fumiha.data

data class StudyNoteEntry(
    val id: String,
    val notebookId: String,
    val kind: String,
    val body: String = "",
    val quote: String = "",
    val bookId: String? = null,
    val bookTitle: String = "",
    val page: Int? = null,
    val location: String? = null,
    val inkPayload: String? = null,
    val createdAt: Long,
    val sortOrder: Int = 0,
)

/** How long a deleted notebook can be brought back. */
const val NOTEBOOK_BIN_DAYS = 30
