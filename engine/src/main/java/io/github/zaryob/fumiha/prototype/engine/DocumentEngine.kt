package io.github.zaryob.fumiha.prototype.engine

data class DemoChapter(val title: String, val page: Int)

data class DemoDocument(
    val pages: Int,
    val chapters: List<DemoChapter>,
    val passages: List<String>,
) {
    fun chapterAt(page: Int): Int = chapters.indexOfLast { page >= it.page }.coerceAtLeast(0)
}

interface DocumentEngine {
    fun document(bookId: Int): DemoDocument
}

class FakeDocumentEngine(private val sample: DemoDocument) : DocumentEngine {
    override fun document(bookId: Int): DemoDocument = sample
}
