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

/** Whether the words the open note is to go into a notebook as well when the note is kept. Off each time a note is opened. */
const val QUOTE_TOO = "r.tool.quoteToo"

/** Puts the words of a note just kept into the notebook, if that was asked for: the mark's id after the colon, or [NEW_NOTE]. */
const val QUOTE_OF_NOTE = "quoteOfNote"

/**
 * Puts the saved mark being looked at into the notebook whole: its words, the note written to it and
 * the hand's own lines. The card asks for it with "Deftere ekle" where the note is there already.
 */
const val MARK_TO_NOTEBOOK = "markToNotebook"

/** Tells under [QUOTE_INTO] which notebook this book's quotes go to; an id after the colon makes it that one from now on. */
const val TELL_QUOTE_NOTEBOOK = "quoteInto"

/** The "id" and "title" of that notebook. One that is made only with its first quote has a title alone. */
const val QUOTE_INTO = "r.quoteInto"

/** The note's page asks which notebook that is to be. */
const val QUOTE_INTO_ASKED = "r.tool.quoteAsked"

/** Beside [NOTE_KEPT]: the note was kept, and the quote that was to go with it could not be placed. */
const val NOTE_KEPT_ALONE = "r.noteKeptAlone"

/**
 * What the state keeps of a quote that went into a notebook by itself, under "r.scrapToast"; written
 * once it is stored. [withNote] tells that a note was kept with it.
 */
fun quoteAddedFields(
    notebook: String, title: String, page: Int, item: String, madePage: Boolean, withNote: Boolean = false,
): Map<String, Any?> = mapOf(
    "noteId" to notebook, "noteTitle" to title, "page" to page, "itemId" to item, "added" to true, "madePage" to madePage, "withNote" to withNote,
)

/** Whether the note's words go into a notebook when [action] leaves the page of [note], as they do with its Done. */
fun UiState.quoteGoesWith(note: UnkeptNote, action: String): Boolean = b(QUOTE_TOO) && note.toldAfter(action)

/** A quote has just gone into a notebook by itself, and the line that says so is shown. */
fun UiState.quoteJustAdded(): Boolean = b("r.scrapToast.added") && s("r.scrapToast.noteId").isNotEmpty()

/** It is being asked which notebook the quote just added belongs in. */
fun UiState.choosesQuoteNotebook(): Boolean = quoteJustAdded() && b("r.scrapToast.choosing")

/** The notebook last [chosen] for a book's quotes, as long as it is still among [notebooks]; null leaves it to the book's own. */
fun notebookForQuotes(chosen: String?, notebooks: Collection<String>): String? = chosen?.takeIf { it in notebooks }
