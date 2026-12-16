package io.github.zaryob.fumiha.prototype.data

import kotlin.test.Test
import kotlin.test.assertEquals

// Kept to the Android side: it sorts with the JVM's Turkish collator, which iOS does not have.
class NotebookSortTest {
    @Test fun notebooksSortByLastWrittenNameOrBook() {
        fun notebook(id: String, title: String, book: String, updated: Long) =
            StudyNotebookView(id, title, "dot", 0, bookTitle = book, updatedAt = updated)
        val all = listOf(
            notebook("a", "Çalışma", "", 30), notebook("b", "Alıntılar", "Zaman", 10),
            notebook("c", "Dersler", "Anna Karenina", 50), notebook("d", "Zihin", "", 20),
        )
        val turkish = java.text.Collator.getInstance(java.util.Locale.forLanguageTag("tr"))
        fun ids(sort: String) = all.sortedAs(sort, turkish).map { it.id }

        assertEquals(listOf("c", "a", "d", "b"), ids("recent"))
        // Ç comes after C in the Turkish alphabet, not at the end with the other accented letters.
        assertEquals(listOf("b", "a", "c", "d"), ids("title"))
        assertEquals(listOf("c", "b", "a", "d"), ids("book"))
        assertEquals(ids("recent"), ids("something else"))
    }
}
