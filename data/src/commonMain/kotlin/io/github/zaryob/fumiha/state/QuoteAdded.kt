package io.github.zaryob.fumiha.state

/** Puts the chosen words into a notebook without leaving the page they are on; what a phone does with "To notebook". */
const val ADD_QUOTE_HERE = "scrapAdd:page"

/** Takes the quote just added to another notebook, named after the colon; [QUOTE_NOTEBOOK_NEW] is the one just made. */
const val MOVE_QUOTE = "scrapMove"
const val QUOTE_NOTEBOOK_NEW = "new"

/** Asks which notebook the quote just added belongs in; the answer "false" puts the question away. */
const val CHOOSE_QUOTE_NOTEBOOK = "scrapToastChange"

/** Opens the notebook of the quote just added beside the book, with the quote in hand. */
const val OPEN_QUOTE_NOTEBOOK = "scrapToastBeside"

/** What the state keeps of a quote that went into a notebook by itself, under "r.scrapToast"; written once it is stored. */
fun quoteAddedFields(notebook: String, title: String, page: Int, item: String, madePage: Boolean): Map<String, Any?> = mapOf(
    "noteId" to notebook, "noteTitle" to title, "page" to page, "itemId" to item, "added" to true, "madePage" to madePage,
)

/** A quote has just gone into a notebook by itself, and the line that says so is shown. */
fun UiState.quoteJustAdded(): Boolean = b("r.scrapToast.added") && s("r.scrapToast.noteId").isNotEmpty()

/** It is being asked which notebook the quote just added belongs in. */
fun UiState.choosesQuoteNotebook(): Boolean = quoteJustAdded() && b("r.scrapToast.choosing")

/** The notebook last [chosen] for a book's quotes, as long as it is still among [notebooks]; null leaves it to the book's own. */
fun notebookForQuotes(chosen: String?, notebooks: Collection<String>): String? = chosen?.takeIf { it in notebooks }
