package io.github.zaryob.fumiha.notebook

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

