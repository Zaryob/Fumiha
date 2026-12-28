package io.github.zaryob.fumiha.state

import kotlin.math.roundToInt

/** What leads out of the open book whatever stands open over its page. */
private val BOOK_LEAVING = setOf("go", "libDirect", "exitDocumentConfirm", "openNote")

/** What takes the page away from under a text box. */
private val PAGE_LEAVING = setOf("turn", "unturn", "jump", "ch", "backpos", "forwardpos", "bookmarkGo", "epubSeek")

/** What opens the quick note anew, for other words. */
private val LIVE_NOTE_OPENING = setOf("liveOpen", "lassoNote", "lassoRect")

/** Whether [action] leaves the open book: another tab closed, or this book asked for again, does not. */
private fun UiState.bookLeftBy(action: String): Boolean {
    val payload = action.substringAfter(':', "")
    return when (val command = action.substringBefore(':')) {
        // Asked first whether to leave, the book is left by the answer.
        "lib" -> !b("opt.exitConfirm") || b("r.exitConfirm") || b("r.loading") || b("r.err")
        "open", "book" -> payload.toIntOrNull() != i("r.book")
        "tabclose" -> payload.toIntOrNull() == i("r.book")
        else -> command in BOOK_LEAVING
    }
}

/** Whether [action] is Back or Escape and closes [layer]. */
private fun UiState.closedBy(action: String, layer: BackLayer): Boolean = when (action) {
    "back" -> backLayer() == layer
    // Escape closes the same things on the page, only it never leaves the book.
    "escape" -> s("screen") == "reader" && !b("r.err") && backLayer() == layer
    else -> false
}

/** Whether the quick note holds anything written; the words it was opened with are not. */
private fun UiState.liveNoteWritten(): Boolean = s("r.live.text").isNotBlank() || list("r.live.ink").isNotEmpty()

/**
 * What puts the open quick note away with nothing lost: its own save, or its closing when nothing was
 * written in it. Null when no quick note is open.
 */
fun UiState.liveNotePutAway(): String? = when {
    !liveNoteOpen() -> null
    liveNoteWritten() -> "liveSave"
    else -> "liveClose"
}

/** [liveNotePutAway], when [action] leaves the quick note by another way than its own buttons. */
fun UiState.liveNoteLeftBy(action: String): String? = liveNotePutAway()?.takeIf {
    s("screen") == "reader" &&
        (closedBy(action, BackLayer.NoteCard) || action.substringBefore(':') in LIVE_NOTE_OPENING || bookLeftBy(action))
}

/** What the text box's own save asks for: its words, as they stand, on the page. */
fun UiState.pageTextSave(): String {
    val surface = if (b("r.pen.textDraft.split")) "split" else "page"
    val x = n("r.pen.textDraft.x", 500.0).roundToInt()
    val y = n("r.pen.textDraft.y", 500.0).roundToInt()
    val color = s("r.pen.textDraft.color").ifBlank { s("r.pen.color", "#1E1D1B") }
    val words = encodeFormText(s("r.pen.textDraft.text").trim())
    return "inkTextCommit:$surface:$x:$y:${i("r.pen.textDraft.size", 16)}:$color:${i("r.pen.textDraft.editIndex", -1)}:$words"
}

/** Whether the open text box holds words the page does not have yet. An emptied one has nothing to put there. */
private fun UiState.pageTextWritten(): Boolean {
    val words = s("r.pen.textDraft.text").trim()
    return words.isNotEmpty() &&
        (words != s("r.pen.textDraft.was").trim() || i("r.pen.textDraft.size", 16) != i("r.pen.textDraft.wasSize", 16))
}

/**
 * What puts the open text box away with nothing lost: its own save, or its closing when there is
 * nothing new in it. Null when none is open.
 */
fun UiState.pageTextPutAway(): String? = when {
    !b("r.pen.textDraft.open") -> null
    pageTextWritten() -> pageTextSave()
    else -> "inkTextClose"
}

/** [pageTextPutAway], when [action] leaves the text box by another way than its own buttons. */
fun UiState.pageTextLeftBy(action: String): String? = pageTextPutAway()?.takeIf {
    s("screen") == "reader" && (closedBy(action, BackLayer.TextDraft) || action.substringBefore(':') in PAGE_LEAVING || bookLeftBy(action))
}

/** What has to be done before [action], because it leaves something that is being written. */
fun UiState.draftsLeftBy(action: String): List<String> = listOfNotNull(liveNoteLeftBy(action), pageTextLeftBy(action))

/** What puts away all that is being written over the page, keeping what is written. */
fun UiState.draftsPutAway(): List<String> = listOfNotNull(liveNotePutAway(), pageTextPutAway())

/** Whether [action] asked for nothing more than to close what [draftsLeftBy] has just put away. */
fun closesOnly(action: String): Boolean = action == "back" || action == "escape"

/**
 * What is written over the page and not saved yet, as one text the device keeps while the app is away:
 * the app may be ended there. Null when there is nothing to keep. [withStoredDrafts] reads it back.
 */
fun UiState.storedDrafts(): String? {
    if (s("screen") != "reader") return null
    val kept = buildMap {
        if (liveNoteOpen() && liveNoteWritten()) {
            for (key in LIVE_NOTE_FIELDS) put("r.live.$key", s("r.live.$key"))
            put("r.live.ink", encodeStudyInk(liveNoteInk()))
            put("notes.active", s("notes.active"))
        }
        if (b("r.pen.textDraft.open") && pageTextWritten()) for (key in PAGE_TEXT_FIELDS) put("r.pen.textDraft.$key", s("r.pen.textDraft.$key"))
    }
    if (kept.isEmpty()) return null
    return kept.entries.joinToString("\n") { (key, value) -> "$key=${encodeFormText(value)}" }
}

private val LIVE_NOTE_FIELDS = listOf("mode", "quote", "text", "page", "location", "bookTitle")
private val PAGE_TEXT_FIELDS = listOf("text", "x", "y", "size", "color", "editIndex", "was", "wasSize", "page")

/**
 * Opens again what [storedDrafts] kept of the book that is open now. The state is given back as it is
 * where there is nothing to open: the text cannot be read, or a text box belongs to another page than
 * the one shown and has to wait for it.
 */
fun UiState.withStoredDrafts(raw: String): UiState {
    val kept = runCatching {
        raw.lines().filter { '=' in it }.associate { it.substringBefore('=') to decodeFormText(it.substringAfter('=')) }
    }.getOrNull() ?: return this
    var next = this
    val ink = decodeStudyInk(kept["r.live.ink"].orEmpty()).map { stroke ->
        buildMap<String, Any> {
            put("w", stroke.w.toDouble())
            put("c", stroke.c)
            put("pts", stroke.pts)
            if (stroke.paperAspect > 0f) put("paperAspect", stroke.paperAspect)
        }
    }
    if (kept["r.live.text"].orEmpty().isNotBlank() || ink.isNotEmpty()) {
        val note = LIVE_NOTE_FIELDS.associateWith { kept["r.live.$it"].orEmpty() }
        next = next.update(
            "r.live" to note + mapOf(
                "open" to true, "page" to (note["page"]?.toIntOrNull() ?: i("r.page")), "bookId" to i("r.book"), "ink" to ink,
            ),
        )
        kept["notes.active"]?.takeIf { it.isNotEmpty() }?.let { next = next.update("notes.active" to it) }
    }
    val box = PAGE_TEXT_FIELDS.associateWith { kept["r.pen.textDraft.$it"].orEmpty() }
    if (!box["text"].isNullOrBlank() && box["page"]?.toIntOrNull() == i("r.page")) {
        fun number(key: String, otherwise: Int) = box[key]?.toDoubleOrNull()?.roundToInt() ?: otherwise
        next = next.update(
            "r.pen.textDraft" to box + mapOf(
                "open" to true, "split" to false, "x" to number("x", 500).toDouble(), "y" to number("y", 500).toDouble(),
                "size" to number("size", 16), "wasSize" to number("wasSize", 16), "editIndex" to number("editIndex", -1),
                "page" to i("r.page"),
            ),
        )
    }
    return next
}
