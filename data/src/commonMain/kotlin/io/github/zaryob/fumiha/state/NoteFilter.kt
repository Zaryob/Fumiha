package io.github.zaryob.fumiha.state

/**
 * What the list of a book's notes is narrowed to: words, a kind of mark, a colour and a chapter.
 * The list on screen and the marks a delete of the chosen ones takes both ask [passes], so what is
 * deleted is never a note the list does not show.
 */
data class NoteFilter(
    val query: String = "",
    /** "all", a mark's style, "ink" for what the pen wrote, or "note" for a mark with words written to it. */
    val type: String = "all",
    /** A highlight colour's index; below -1 for any. */
    val color: Int = -2,
    /** The chapter's place in the book's list of chapters; null for any, [NO_CHAPTER] for one the book does not have. */
    val chapter: Int? = null,
) {
    /** The kinds of mark that pass: several can be chosen at once, and none chosen lets every kind through. */
    val kinds: List<String> get() = type.split(',').filter { it.isNotEmpty() && it != "all" }

    val active: Boolean get() = query.isNotEmpty() || kinds.isNotEmpty() || color >= -1 || chapter != null

    /**
     * Whether a note is in the narrowed list. [text] is its words and [about] what is said of it
     * beside them; [chapter] is where it stands in the book's list of chapters.
     */
    fun passes(text: String, about: String, style: String, colorIndex: Int, chapter: Int, hasNote: Boolean = false): Boolean =
        (query.isEmpty() || text.contains(query, ignoreCase = true) || about.contains(query, ignoreCase = true)) &&
            (kinds.isEmpty() || kinds.any { style == it || (it == "note" && hasNote) }) &&
            (color < -1 || colorIndex == color) &&
            (this.chapter == null || (this.chapter >= 0 && chapter == this.chapter))

    companion object {
        const val NO_CHAPTER = -1
    }
}

/** The chapter a filter kept as [raw] asks for: "all", "current" for the one being read, or "ch:" and its place in the list. */
fun UiState.noteFilterChapter(raw: String = s("r.notes.chapter")): Int? {
    val count = document.chapters.size
    return when {
        raw.isEmpty() || raw == "all" -> null
        count == 0 -> NoteFilter.NO_CHAPTER
        raw == "current" -> document.chapterAt(i("r.page", 1))
        raw.startsWith("ch:") -> raw.substring(3).toIntOrNull()?.takeIf { it in 0 until count } ?: NoteFilter.NO_CHAPTER
        else -> NoteFilter.NO_CHAPTER
    }
}

/** The filter the notes' list has now. */
fun UiState.noteFilter(): NoteFilter = NoteFilter(
    query = s("r.notes.q").trim(),
    type = s("r.notes.type").ifEmpty { "all" },
    color = i("r.notes.color", -2),
    chapter = noteFilterChapter(),
)

/** Where a note on [page] stands in the book's list of chapters; [NoteFilter.NO_CHAPTER] in a book without chapters. */
fun UiState.noteChapter(page: Int): Int = if (document.chapters.isEmpty()) NoteFilter.NO_CHAPTER else document.chapterAt(page)
