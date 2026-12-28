package io.github.zaryob.fumiha.state

/** What leads out of the open book whatever stands open over its page. */
private val BOOK_LEAVING = setOf("go", "libDirect", "exitDocumentConfirm", "openNote")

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

/** What has to be done before [action], because it leaves something that is being written. */
fun UiState.draftsLeftBy(action: String): List<String> = listOfNotNull(liveNoteLeftBy(action))

/** What puts away all that is being written over the page, keeping what is written. */
fun UiState.draftsPutAway(): List<String> = listOfNotNull(liveNotePutAway())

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
    }
    if (kept.isEmpty()) return null
    return kept.entries.joinToString("\n") { (key, value) -> "$key=${encodeFormText(value)}" }
}

private val LIVE_NOTE_FIELDS = listOf("mode", "quote", "text", "page", "location", "bookTitle")

/** Opens again what [storedDrafts] kept of the book that is open now. A text that cannot be read changes nothing. */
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
    return next
}
