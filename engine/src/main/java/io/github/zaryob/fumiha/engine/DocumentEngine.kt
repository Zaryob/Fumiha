package io.github.zaryob.fumiha.engine

import java.io.Closeable

interface DocumentEngine<Source, Document : Closeable> {
    suspend fun open(source: Source, format: BookFormat): Document
}

data class DocumentChapter(val title: String, val page: Int)

data class DocumentTimeline(
    val pages: Int,
    val chapters: List<DocumentChapter>,
    val passages: List<String>,
) {
    fun chapterAt(page: Int): Int = chapters.indexOfLast { page >= it.page }.coerceAtLeast(0)
}
