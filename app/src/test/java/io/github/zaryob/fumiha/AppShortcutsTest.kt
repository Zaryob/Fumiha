package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.engine.BookFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppShortcutsTest {
    private fun book(id: String, opened: Long?) =
        Book(id = id, filename = "$id.pdf", format = BookFormat.PDF, title = id, opened = opened)

    @Test
    fun nothingIsOfferedUntilABookHasBeenRead() {
        assertEquals(emptyList<AppShortcut>(), appShortcuts(bookId = null, notebookId = null))
        // A notebook alone is not enough: Continue and Listen both need a book.
        assertEquals(emptyList<AppShortcut>(), appShortcuts(bookId = null, notebookId = "n1"))
        assertEquals(emptyList<AppShortcut>(), appShortcuts(bookId = "", notebookId = "n1"))
    }

    @Test
    fun theNotebookStandsBetweenContinueAndListen() {
        assertEquals(
            listOf(AppShortcut.Continue, AppShortcut.LastNotebook, AppShortcut.Listen),
            appShortcuts(bookId = "b1", notebookId = "n1"),
        )
        assertEquals(
            listOf(AppShortcut.Continue, AppShortcut.Listen),
            appShortcuts(bookId = "b1", notebookId = ""),
        )
    }

    @Test
    fun theBookReadLastIsTheOneToContinue() {
        val books = listOf(book("old", 10), book("new", 30), book("never", null))
        assertEquals("new", shortcutBook(books)?.id)
    }

    @Test
    fun aFinishedBookIsNotOfferedToContinue() {
        val books = listOf(book("old", 10), book("new", 30).copy(progress = 100))
        assertEquals("old", shortcutBook(books)?.id)
    }

    @Test
    fun aLibraryOnlyAddedToOffersNothingToContinue() {
        val books = listOf(book("one", null), book("two", null))
        assertNull(shortcutBook(books))
    }
}
