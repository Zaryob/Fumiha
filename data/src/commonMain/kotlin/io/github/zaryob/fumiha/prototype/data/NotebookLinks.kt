package io.github.zaryob.fumiha.prototype.data

/**
 * The book each notebook belongs with, by notebook id. A notebook made for a book ([owners]) belongs
 * with that book. One made on its own belongs with a book only when it is the notebook last used
 * from that book and from no other ([lastUsed], notebook id by book); a notebook several books
 * write into is nobody's in particular.
 */
fun notebookBooks(owners: Map<String, String?>, lastUsed: Map<String, String>): Map<String, String> {
    val users = lastUsed.entries.groupBy({ it.value }, { it.key })
    return owners.mapNotNull { (notebook, owner) ->
        val book = owner?.takeIf(String::isNotEmpty) ?: users[notebook]?.singleOrNull()
        book?.let { notebook to it }
    }.toMap()
}

/**
 * The notebook to open from each book, by book: the one last used from that book if it still
 * exists, otherwise the one made for the book that was written in most recently ([updatedAt]).
 */
fun bookNotebooks(owners: Map<String, String?>, lastUsed: Map<String, String>, updatedAt: Map<String, Long>): Map<String, String> {
    val made = owners.entries.filter { !it.value.isNullOrEmpty() }
        .groupBy({ it.value!! }, { it.key })
        .mapValues { (_, notebooks) -> notebooks.maxBy { updatedAt[it] ?: 0L } }
    return made + lastUsed.filterValues { it in owners }
}

/** The notebook the library offers to open from a book, if the book has one. */
fun UiState.notebookOfBook(book: Int): StudyNotebookView? {
    val id = (value("notes.byBook") as? Map<*, *>)?.get(book.toString())?.toString() ?: return null
    return studyNotebooks().firstOrNull { it.id == id }
}

/** The orders the list of notebooks can be shown in; the first is the one it starts in. */
val notebookSorts = listOf("recent", "title", "book")

/**
 * The notebooks in the order [sort] names: the one written in last first, by name, or by the book
 * they belong with (those with no book after the rest). Names are compared with [names], so the
 * order follows the language's own alphabet.
 */
fun List<StudyNotebookView>.sortedAs(sort: String, names: Comparator<in String>): List<StudyNotebookView> = when (sort) {
    "title" -> sortedWith(compareBy(names, StudyNotebookView::title))
    "book" -> sortedWith(
        compareBy<StudyNotebookView> { it.bookTitle.isBlank() }
            .thenBy(names, StudyNotebookView::bookTitle)
            .thenBy(names, StudyNotebookView::title),
    )
    else -> sortedByDescending(StudyNotebookView::updatedAt)
}
