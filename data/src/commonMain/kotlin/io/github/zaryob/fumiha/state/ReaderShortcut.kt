package io.github.zaryob.fumiha.state

/** The reader's keyboard commands. */
enum class ReaderShortcut { PageNext, PagePrevious, FindInBook, NewNote, SplitNotebook, QuotePrevious, QuoteNext }

/** The keys a reader shortcut answers to, named so no platform's key codes leak into the table. */
enum class ShortcutKey { Left, Right, Space, F, N, D, BracketLeft, BracketRight }

/** One row of the shortcut table: the key and the modifiers a reader command answers to. */
data class ShortcutBinding(
    val shortcut: ReaderShortcut,
    val key: ShortcutKey,
    /** The platform's command key: Ctrl on Android, ⌘ on Apple platforms. */
    val command: Boolean = false,
    val shift: Boolean = false,
) {
    /** Whether this row turns the page, the one thing a text field must keep its keys from. */
    val turnsPage: Boolean get() = shortcut == ReaderShortcut.PageNext || shortcut == ReaderShortcut.PagePrevious
}

/**
 * Every shortcut the reader binds, in the order a discoverability list shows them.
 * The arrows and the space bar are the page's own keys; the command key carries the rest.
 */
val readerShortcutBindings: List<ShortcutBinding> = listOf(
    ShortcutBinding(ReaderShortcut.PagePrevious, ShortcutKey.Left),
    ShortcutBinding(ReaderShortcut.PageNext, ShortcutKey.Right),
    ShortcutBinding(ReaderShortcut.PageNext, ShortcutKey.Space),
    ShortcutBinding(ReaderShortcut.PagePrevious, ShortcutKey.Space, shift = true),
    ShortcutBinding(ReaderShortcut.FindInBook, ShortcutKey.F, command = true),
    ShortcutBinding(ReaderShortcut.NewNote, ShortcutKey.N, command = true),
    ShortcutBinding(ReaderShortcut.SplitNotebook, ShortcutKey.D, command = true),
    ShortcutBinding(ReaderShortcut.QuotePrevious, ShortcutKey.BracketLeft, command = true),
    ShortcutBinding(ReaderShortcut.QuoteNext, ShortcutKey.BracketRight, command = true),
)

/**
 * The reader shortcut a key and its modifiers stand for, or none when they stand for none.
 * Alt takes no part: AltGr types with it, and on a Turkish keyboard `[` and `]` need it.
 */
fun readerShortcut(
    key: ShortcutKey,
    command: Boolean = false,
    shift: Boolean = false,
    alt: Boolean = false,
): ReaderShortcut? {
    if (alt) return null
    return readerShortcutBindings
        .firstOrNull { it.key == key && it.command == command && it.shift == shift }
        ?.shortcut
}

/** A notebook quote that points back into the book being read. */
data class BookQuote(val page: Int, val noteId: String, val bookId: Int, val entryId: String)

/**
 * The quotes the open book's notebooks keep for it, in reading order: by page, then by notebook
 * and quote, so the same list on both platforms walks the same order.
 */
fun quotesIntoBook(bookId: Int, rows: List<Any?>): List<BookQuote> = rows.mapNotNull { raw ->
    val map = raw as? Map<*, *>
    val page = (map?.get("page") as? Number)?.toInt() ?: 0
    val noteId = map?.get("noteId")?.toString().orEmpty()
    val itemId = map?.get("itemId")?.toString().orEmpty()
    if (page < 1 || noteId.isEmpty() || itemId.isEmpty()) null else BookQuote(page, noteId, bookId, itemId)
}.sortedWith(compareBy({ it.page }, { it.noteId }, { it.entryId }))

/** The quote to go to from [page]: the nearest one ahead or behind it, none at either edge. */
fun quoteFrom(quotes: List<BookQuote>, page: Int, forward: Boolean): BookQuote? =
    if (forward) quotes.firstOrNull { it.page > page } else quotes.lastOrNull { it.page < page }

/**
 * What each shortcut does, as the action the reader already answers. A quote jump is the notes
 * list's own way back into the book; null means there is no quote left in that direction.
 */
fun readerShortcutAction(shortcut: ReaderShortcut, page: Int, quotes: List<BookQuote>): String? =
    when (shortcut) {
        ReaderShortcut.PageNext -> "turn:1"
        ReaderShortcut.PagePrevious -> "turn:-1"
        ReaderShortcut.FindInBook -> "find"
        ReaderShortcut.NewNote -> "noteNewPage"
        ReaderShortcut.SplitNotebook -> "split:text"
        ReaderShortcut.QuotePrevious -> quoteFrom(quotes, page, forward = false)?.let(::citationAction)
        ReaderShortcut.QuoteNext -> quoteFrom(quotes, page, forward = true)?.let(::citationAction)
    }

private fun citationAction(quote: BookQuote): String =
    "noteCiteJump:${quote.noteId}:${quote.bookId}:${quote.page}:${quote.entryId}"
