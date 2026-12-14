package io.github.zaryob.fumiha.engine

import java.io.Closeable

interface DocumentEngine<Source, Document : Closeable> {
    suspend fun open(source: Source, format: BookFormat): Document
}

/** A heading of the book. [level] is 0 for a chapter and counts up for the headings nested under it. */
data class DocumentChapter(val title: String, val page: Int, val level: Int = 0)

/**
 * [chapters] are what the reader moves between and measures progress by. [sections] is the fuller
 * table of contents, chapters and the headings under them in the book's own order; it is empty
 * when the book has nothing below its chapters.
 */
data class DocumentTimeline(
    val pages: Int,
    val chapters: List<DocumentChapter>,
    val passages: List<String>,
    val sections: List<DocumentChapter> = emptyList(),
) {
    fun chapterAt(page: Int): Int = chapters.indexOfLast { page >= it.page }.coerceAtLeast(0)
}
