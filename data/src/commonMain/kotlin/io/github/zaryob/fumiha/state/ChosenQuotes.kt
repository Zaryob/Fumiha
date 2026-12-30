package io.github.zaryob.fumiha.state

/** A quote from the open book that stands in a notebook, chosen in the list of the book's notes. */
data class ChosenQuote(val notebook: String, val item: String)

private const val QUOTE_NOTE = "quote/"

/** Deletes the chosen notes with the chosen quotes among them; without the word after the colon the marks alone. */
const val DELETE_NOTES_AND_QUOTES = "annotationDeleteBatch:quotes"

/** The name a notebook's quote has among the chosen notes, where a mark has its own id. */
fun quoteNoteId(notebook: String, item: String): String = "$QUOTE_NOTE$notebook/$item"

/** The quote [quoteNoteId] named; null for a mark. */
fun quoteOfNoteId(id: String): ChosenQuote? =
    if (!id.startsWith(QUOTE_NOTE)) null
    else id.removePrefix(QUOTE_NOTE).let { ChosenQuote(it.substringBeforeLast('/', ""), it.substringAfterLast('/')) }
        .takeIf { it.notebook.isNotEmpty() && it.item.isNotEmpty() }

private fun quoteOf(row: Map<*, *>) = ChosenQuote(row["noteId"]?.toString().orEmpty(), row["itemId"]?.toString().orEmpty())

/** Whether the quote in [row] of "r.bookScrapQuotes" is in the notes' list as [filter] narrows it. The list and a delete both ask here. */
fun UiState.quotePasses(filter: NoteFilter, row: Map<*, *>): Boolean = filter.passes(
    text = row["text"]?.toString().orEmpty(), about = row["noteTitle"]?.toString().orEmpty(), style = "highlight", colorIndex = -1,
    chapter = noteChapter((row["page"] as? Number)?.toInt() ?: 1),
)

/** The chosen quotes that the narrowed list of notes shows. */
fun UiState.visibleSelectedQuotes(): List<ChosenQuote> {
    val chosen = strings("r.notes.selected").mapNotNull(::quoteOfNoteId).toSet()
    if (chosen.isEmpty()) return emptyList()
    val filter = noteFilter()
    return list("r.bookScrapQuotes").filterIsInstance<Map<*, *>>().filter { quoteOf(it) in chosen && quotePasses(filter, it) }.map(::quoteOf).distinct()
}

/** The list of notes without [quotes], for the moment until they are out of their notebooks. */
fun UiState.withoutQuotes(quotes: Collection<ChosenQuote>): UiState =
    if (quotes.isEmpty()) this
    else update("r.bookScrapQuotes" to list("r.bookScrapQuotes").filterNot { it is Map<*, *> && quoteOf(it) in quotes })
