package io.github.zaryob.fumiha.state

/** Where the note page leaves word of the note it has just kept: the mark's id, or [NEW_NOTE] for words marked with it. */
const val NOTE_KEPT = "r.noteKept"
const val NEW_NOTE = "new"

/** The longest note a mark takes. */
const val NOTE_LENGTH = 4_000

/**
 * The note of a saved mark is read before it is written: the card first shows what was kept, and
 * its Edit opens the pad and the field. Set when a mark that has a note is touched.
 */
const val NOTE_READ = "r.tool.noteRead"

/** The note to words of the book as it is typed, before it is kept. */
internal const val NOTE_DRAFT = "r.tool.draft"

/** The handwriting the note had when it was opened, to tell whether anything was written since. */
internal const val NOTE_INK_BEFORE = "r.tool.inkBefore"

/** What leaves a note that is being written, other than its own Done and the removal of its mark. */
private val NOTE_LEAVING = setOf(
    "dismissTool", "back", "escape", "annotationGo", "liveOpen", "scrapHighlights",
    "lib", "libDirect", "go", "open", "book", "openNote", "tabclose",
)

/** Of those, the ones that lead back to the page the note was opened from, which says that it was kept. */
private val NOTE_PUT_AWAY = setOf("dismissTool", "back", "escape")

/** A note that was written and not kept yet: [mark] is the mark it belongs to, null for words not marked so far. */
data class UnkeptNote(val mark: String?, val text: String, val blank: Boolean) {
    /** What the note's own Done asks for. */
    val action: String get() = if (mark == null) "saveMark:$text" else "annotationEdit:$text"
}

fun UiState.writingNote(): Boolean = s("r.tool.mode").let { it == "selectionNote" || it == "annotationNote" }

/** The text of the open note as it stands. */
fun UiState.noteDraft(): String = s(NOTE_DRAFT)

/** What the open note holds that is not kept yet; null when there is nothing new in it. */
fun UiState.unkeptNote(): UnkeptNote? {
    val text = noteDraft()
    val blank = text.isBlank() && list("r.tool.ink").isEmpty()
    return when (s("r.tool.mode")) {
        "selectionNote" -> if (blank) null else UnkeptNote(null, text, blank = false)
        "annotationNote" -> if (text.trim() == s("r.tool.note").trim() && list("r.tool.ink") == list(NOTE_INK_BEFORE)) null
        else UnkeptNote(s("r.tool.id"), text, blank)
        else -> null
    }
}

/** What has to be kept before [action] is carried out, because it leaves the note. */
fun UiState.noteLeftBy(action: String): UnkeptNote? =
    if (action.substringBefore(':') in NOTE_LEAVING) unkeptNote() else null

/** Whether the page says that a note was kept when [action] left it. An emptied note has nothing to tell of. */
fun UnkeptNote.toldAfter(action: String): Boolean = !blank && action.substringBefore(':') in NOTE_PUT_AWAY
