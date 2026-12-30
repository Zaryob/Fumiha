package io.github.zaryob.fumiha

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import io.github.zaryob.fumiha.state.BOOK_FINISHED
import io.github.zaryob.fumiha.data.Book

/** A thing holding the app's icon offers. */
internal enum class AppShortcut { Continue, LastNotebook, Listen }

/**
 * The actions holding the app's icon offers, in the order they stand. Nothing is offered until a
 * book has been read, for both Continue and Listen open that one; the notebook is left out when
 * none was written in.
 */
internal fun appShortcuts(bookId: String?, notebookId: String?): List<AppShortcut> = when {
    bookId.isNullOrEmpty() -> emptyList()
    notebookId.isNullOrEmpty() -> listOf(AppShortcut.Continue, AppShortcut.Listen)
    else -> listOf(AppShortcut.Continue, AppShortcut.LastNotebook, AppShortcut.Listen)
}

/** The book the icon's Continue and Listen open: the one read last that is not finished. */
internal fun shortcutBook(books: List<Book>): Book? = books.filter { it.opened != null && it.progress != BOOK_FINISHED }.maxByOrNull { it.opened ?: 0L }

/**
 * What a long press on the app's icon offers, kept in step with the library: the book read last,
 * the notebook written in last, and that book read aloud. Each opens the link the home screen's
 * widgets open, so it asks nothing new of the app.
 */
internal object AppShortcuts {
    private const val CONTINUE = "continue"
    private const val NOTEBOOK = "notebook"
    private const val LISTEN = "listen"

    /** What was published last in this run, with the book and notebook it opens, so that the same is not published again. */
    private var standing: Triple<List<AppShortcut>, String?, String?>? = null

    /** One shortcut as it is drawn: its id, its label, its icon, and the link it opens. */
    private class Offer(val id: String, val label: Int, val icon: Int, val uri: String)

    /**
     * Brings the shortcuts up to date: [bookId] is the book read last and [notebookId] the notebook
     * written in last, either empty when the library has none.
     */
    fun publish(context: Context, bookId: String?, notebookId: String?) {
        val actions = appShortcuts(bookId, notebookId)
        val asked = Triple(actions, bookId, notebookId)
        if (asked == standing) return
        standing = asked
        runCatching {
            if (actions.isEmpty()) ShortcutManagerCompat.removeAllDynamicShortcuts(context)
            else ShortcutManagerCompat.setDynamicShortcuts(
                context,
                actions.map { action -> shortcut(context, action, bookId.orEmpty(), notebookId.orEmpty()) },
            )
        }
    }

    private fun shortcut(context: Context, action: AppShortcut, bookId: String, notebookId: String): ShortcutInfoCompat {
        val book = "fumiha://open?bookId=" + Uri.encode(bookId)
        val offer = when (action) {
            AppShortcut.Continue -> Offer(CONTINUE, R.string.shortcut_continue, R.drawable.ic_widget_library, book)
            AppShortcut.LastNotebook ->
                Offer(NOTEBOOK, R.string.shortcut_notebook, R.drawable.ic_widget_notes, "fumiha://notes?id=" + Uri.encode(notebookId))
            AppShortcut.Listen -> Offer(LISTEN, R.string.shortcut_listen, R.drawable.ic_read_aloud, "$book&listen=1")
        }
        return ShortcutInfoCompat.Builder(context, offer.id)
            .setShortLabel(context.getString(offer.label))
            .setLongLabel(context.getString(offer.label))
            .setIcon(IconCompat.createWithResource(context, offer.icon))
            .setIntent(Intent(Intent.ACTION_VIEW, Uri.parse(offer.uri), context, ReadingActivity::class.java))
            .build()
    }
}
