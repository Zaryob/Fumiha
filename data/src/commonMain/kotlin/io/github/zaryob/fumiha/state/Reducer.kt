package io.github.zaryob.fumiha.state

import io.github.zaryob.fumiha.engine.isValidPaperTemplateId
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToInt

internal class Reducer(private var state: UiState) {
    private var fields = state.fields
    private val reader get() = text("screen") == "reader"
    private val lib get() = text("screen") == "library"
    private val page get() = int("r.page")
    private val left get() = text("hand") == "left"
    private val flow get() = state.books.firstOrNull { it.id == int("r.book") }?.fixed != true || text("r.pdf.layout") == "reflow"

    fun update(values: Array<out Pair<String, Any?>>): UiState {
        values.forEach { (path, value) -> save(path, value) }
        return state.copy(fields = fields)
    }

    fun dispatch(action: String): UiState {
        val command = action.substringBefore(':')
        val payload = action.substringAfter(':', "")
        val args = payload.split(':')
        val first = args[0]
        val second = args.getOrElse(1) { "" }
        val delta = first.toIntOrNull() ?: 0
        if (command != "stub") save("msg", "")
        when (command) {
            "go" -> go(first)
            "libDirect" -> library()
            // A book still opening has no page to draw the question over, so it is simply left.
            "lib" -> if (reader && !flag("r.err") && !flag("r.loading") && flag("opt.exitConfirm") && !flag("r.exitConfirm")) {
                save("r.exitConfirm", true)
            } else library()
            "exitDocumentConfirm" -> {
                save("r.exitConfirm", false)
                if (state.catalog != null && list("stack").lastOrNull() == "search") {
                    save("screen", "search")
                    save("stack", list("stack").dropLast(1))
                } else library()
            }
            "exitDocumentCancel" -> save("r.exitConfirm", false)
            "notesSelectToggle" -> {
                val next = !flag("r.notes.select")
                save("r.notes.select", next)
                save("r.notes.selected", emptyList<String>())
                save("r.notes.confirmDelete", false)
            }
            "notesSelectItem" -> if (payload.isNotEmpty()) {
                val cur = list("r.notes.selected").filterIsInstance<String>()
                save("r.notes.selected", if (payload in cur) cur - payload else cur + payload)
                save("r.notes.confirmDelete", false)
            }
            "notesSelectAll" -> {
                val ids = payload.split(',').filter { it.isNotBlank() }.distinct()
                val cur = list("r.notes.selected").filterIsInstance<String>()
                save("r.notes.selected", if (ids.isNotEmpty() && ids.all { it in cur }) emptyList() else ids)
                save("r.notes.confirmDelete", false)
            }
            "notesFilterReset" -> {
                save("r.notes.q", "")
                save("r.notes.type", "all")
                save("r.notes.color", -2)
                save("r.notes.chapter", "all")
                save("r.notes.selected", emptyList<String>())
                save("r.notes.confirmDelete", false)
                save("r.tocPage", 0)
            }
            "back" -> back()
            // A keyboard's Escape closes what is open: a panel, a search, the contents, the menu,
            // then the split. It never leaves the book, unlike Back.
            "escape" -> escape()
            // The profile edits a draft first, so leaving without saving changes nothing.
            "profileEdit" -> startProfileEdit()
            "profileSave" -> saveProfile()
            "profileCancel" -> {
                save("profile.edit", false)
                clearProfileDrafts()
            }
            // The platform writes the picked photo to the profile's draft file and names it here.
            "profilePhotoChosen" -> if (flag("profile.edit") && payload.isNotEmpty()) {
                save("profile.draft.photo", payload)
                save("profile.draft.photoRev", int("profile.draft.photoRev") + 1)
            }
            "profilePhotoRemoved" -> if (flag("profile.edit")) {
                save("profile.draft.photo", "")
                save("profile.draft.photoRev", int("profile.draft.photoRev") + 1)
            }
            "profileGenreAdd" -> addProfileGenre()
            "profileGenreRemove" -> removeProfileGenre(first.toIntOrNull())
            "sheet" -> toggle("sheet", first)
            "set" -> {
                // A shortcut or a saved state from before the drawing split was removed names it.
                val value = payload.substringAfter(':', "").let { if (first == "r.split" && it == "ink") "text" else it }
                put(first, if (first in textFields) value else parse(value))
                if (first == "lib.source") {
                    save("lib.dir", null)
                    save("lib.shelf", null)
                    save("lib.page", 0)
                }
            }
            "tog" -> put(first, !flag(first))
            // One choice sets both of the settings the screen's time is kept in.
            "screenStay" -> when (first) {
                "device" -> put("opt.awake", false)
                "always" -> {
                    put("opt.awake", true)
                    put("opt.sleep", 0)
                }
                else -> first.toIntOrNull()?.takeIf { it > 0 }?.let {
                    put("opt.awake", true)
                    put("opt.sleep", it)
                }
            }
            "step" -> step(first, second.toDouble(), args[2].toDouble(), args[3].toDouble())
            "stub" -> {
                save("msg", payload)
                if (lib) save("sheet", null)
            }
            "view" -> put("lib.view", if (text("lib.view") == "cover") "list" else "cover")
            "sort" -> {
                save("lib.asc", if (text("lib.sort") == first) !flag("lib.asc") else first in ascendingSorts)
                put("lib.sort", first)
            }
            "filt" -> {
                toggleList("lib.f.$first", payload.substringAfter(':'))
                save("lib.page", 0)
            }
            "tabFmt" -> {
                save("screen", "library")
                save("lib.f.fmt", if (first.isEmpty()) emptyList<String>() else listOf(first))
                save("lib.page", 0)
            }
            "clearf" -> {
                filterGroups.forEach { save("lib.f.$it", emptyList<String>()) }
                save("lib.page", 0)
            }
            "select" -> selectBooks()
            "selall" -> save("lib.sel", state.copy(fields = fields).libraryBooks().map(DemoBook::id))
            "book" -> if (flag("lib.select")) toggleList("lib.sel", delta) else open(delta)
            "info" -> {
                save("lib.book", delta)
                save("sheet", "book")
            }
            // A book whose file is on another device: told so, in place of being opened.
            "elsewhere" -> {
                save("lib.book", delta)
                save("sheet", "elsewhere")
            }
            "open" -> open(delta)
            "tabclose" -> closeTab(delta)
            "finish" -> state = state.copy(books = state.books.map { book ->
                if (book.id == delta) book.copy(p = if (book.p == 100) 0 else 100) else book
            })
            "lpage" -> save("lib.page", (int("lib.page") + delta).coerceAtLeast(0))
            "dir" -> {
                save("lib.dir", payload)
                save("lib.page", 0)
            }
            "shelf" -> {
                save("lib.shelf", delta)
                save("lib.page", 0)
            }
            "up" -> up()
            "zone" -> when {
                state.penToolsOpen() && !flag("r.menu") -> penFold()
                text("r.sel").isNotEmpty() -> save("r.sel", null)
                flag("r.menu") -> menu(false)
                flag("r.touch") && !(flag("r.pen.on") && flag("r.pen.palm")) -> zoneAction(state.readerZones().getOrNull(delta).orEmpty())
            }
            "zact" -> zoneAction(first)
            // A touch in the middle of the page beside the book: the menu opens for that page.
            "sideMenu" -> when {
                state.penToolsOpen() && !flag("r.menu") -> penFold()
                flag("r.menu") -> menu(false)
                else -> menu(true, side = true)
            }
            "turn" -> turn(delta)
            "ch" -> chapter(delta)
            "jump" -> {
                if (state.catalog != null && delta != page) save("r.prev", page)
                put("r.page", delta)
                save("r.pdf.grid", 1)
                save("r.sel", null)
            }
            "backpos" -> backPosition()
            "bm" -> bookmark()
            "find" -> find()
            "findsel" -> {
                save("r.sel", null)
                save("r.find", "uyku")
                find()
            }
            // The offer to read a PDF as text is answered either way; taking it up is the platform's to do.
            "pdfTextOffer" -> save("r.pdf.textOffer", false)
            "navPanel" -> menu(true, "nav")
            "panel" -> {
                toggle("r.panel", first)
                save("r.more", null)
            }
            "readerIndex" -> if (first in listOf("toc", "notes", "bm", "ink")) {
                menu(true, "toc")
                // Handwriting is listed with the notes.
                put("r.toc", if (first == "ink") "notes" else first)
                if (first == "ink") save("r.notes.type", "ink")
            }
            // The drawing split is gone; what still names it opens the book's notebook beside it.
            "split" -> toggle("r.split", if (first == "ink") "text" else first)
            "splitTab" -> splitTabFields(first).forEach { (key, value) -> save(key, value) }
            // Only a quote that went in by itself can still be sent elsewhere.
            CHOOSE_QUOTE_NOTEBOOK -> if (state.quoteJustAdded()) save("r.scrapToast.choosing", first != "false")
            "splitTabbed" -> save("r.splitTabbed", first == "true")
            "pendone" -> {
                save("r.pen.on", false)
                save("r.pen.sub", null)
            }
            "penSphere" -> penSphere()
            "penStart" -> {
                save("r.pen.on", true)
                save("r.pen.expanded", true)
                save("r.pen.sub", null)
                save("r.quickOpen", false)
                menu(false)
            }
            // A touch on the page shuts the panel beside the pen bar; the bar stays until it is closed.
            "penFold" -> penFold()
            // The pen comes near the page to write: the whole bar makes way, and the pen stays in hand.
            "penFoldBar" -> {
                penFold()
                save("r.pen.expanded", false)
            }
            "penDock" -> {
                // Keep an explicit side choice while the button moves between edges.
                save("r.pen.dock", first.takeIf { it in listOf("side", "top", "bottom") })
                save("r.pen.sub", null)
            }
            "fab" -> {
                val x = first.toDoubleOrNull()?.takeIf { it.isFinite() }
                val y = second.toDoubleOrNull()?.takeIf { it.isFinite() }
                // The button settles on the nearer side edge; that edge is where its bars open.
                if (x != null) save("r.fab.x", if (x >= .5) 1.0 else 0.0)
                if (y != null) save("r.fab.y", y.coerceIn(0.0, 1.0))
            }
            // With the pen in hand the button shows that pen, so a tap brings its bar back.
            "fabTap" -> if (flag("r.quick")) {
                save("r.quickOpen", !flag("r.quickOpen"))
                save("r.pen.sub", null)
                menu(false)
            } else penSphere()
            "penSub" -> toggle("r.pen.sub", first)
            "penPreset" -> {
                val count = state.copy(fields = fields).penSlotCount()
                first.toIntOrNull()?.takeIf { it in 0 until count }?.let { index ->
                    val same = flag("r.pen.on") && int("r.pen.slot") == index && text("r.pen.tool") in readerPenTips
                    selectPenPreset(index)
                    save("r.pen.on", true)
                    // Tapping the pen already in hand opens its settings; the bar stays for the next pen.
                    save("r.pen.sub", if (same && text("r.pen.sub") != "style") "style" else null)
                }
            }
            "penPresetAdd" -> {
                val cur = state.copy(fields = fields).penSlotCount()
                if (cur < PEN_SLOT_MAX) {
                    val nextCount = cur + 1
                    save("r.pen.slotCount", nextCount)
                    val preset = defaultPenPreset(cur)
                    save("r.pen.presets.$cur.tool", preset.tool)
                    save("r.pen.presets.$cur.w", preset.width)
                    save("r.pen.presets.$cur.color", preset.color)
                    selectPenPreset(cur)
                    save("r.pen.on", true)
                    save("r.pen.sub", "style")
                }
            }
            "penPresetRemove" -> {
                val cur = state.copy(fields = fields).penSlotCount()
                val idx = first.toIntOrNull() ?: int("r.pen.slot")
                if (cur > PEN_SLOT_MIN && idx in 0 until cur) {
                    val snapshot = state.copy(fields = fields)
                    for (i in idx until cur - 1) {
                        val moved = snapshot.penPreset(i + 1)
                        save("r.pen.presets.$i.tool", moved.tool)
                        save("r.pen.presets.$i.w", moved.width)
                        save("r.pen.presets.$i.color", moved.color)
                    }
                    val last = cur - 1
                    save("r.pen.slotCount", last)
                    for (s in last until PEN_SLOT_MAX) {
                        save("r.pen.presets.$s.tool", null)
                        save("r.pen.presets.$s.w", null)
                        save("r.pen.presets.$s.color", null)
                    }
                    val targetSlot = int("r.pen.slot").coerceIn(0, last - 1)
                    selectPenPreset(targetSlot)
                    save("r.pen.sub", null)
                }
            }
            // A pen picked on a notebook page or in the live note: the pen changes, the book's page
            // stays out of pen mode.
            "penPick" -> {
                val count = state.copy(fields = fields).penSlotCount()
                first.toIntOrNull()?.takeIf { it in 0 until count }?.let { selectPenPreset(it) }
            }
            "inkTextOpen" -> {
                // payload: [split|page:]x:y:editIndex (editIndex = -1 for new)
                val hasSurface = first == "split" || first == "page"
                val splitMode = if (hasSurface) first == "split" else text("r.split") == "ink"
                val base = if (hasSurface) 1 else 0
                val x = args.getOrNull(base)?.toFloatOrNull() ?: 500f
                val y = args.getOrNull(base + 1)?.toFloatOrNull() ?: 500f
                val editIdx = args.getOrNull(base + 2)?.toIntOrNull() ?: -1
                val existing = if (editIdx >= 0) state.copy(fields = fields).ink(splitMode).getOrNull(editIdx) else null
                save("r.pen.textDraft", mapOf(
                    "open" to true,
                    "split" to splitMode,
                    "x" to x.toDouble(),
                    "y" to y.toDouble(),
                    "editIndex" to editIdx,
                    "size" to (existing?.w?.toInt() ?: 16).coerceIn(10, 40),
                    "color" to (existing?.c?.ifBlank { null } ?: text("r.pen.color").ifEmpty { "#1E1D1B" }),
                    "text" to (existing?.text ?: ""),
                    "was" to (existing?.text ?: ""),
                    "wasSize" to (existing?.w?.toInt() ?: 16).coerceIn(10, 40),
                    "page" to page,
                ))
            }
            // The text box as it is typed, before it is put on the page.
            "inkTextDraft" -> if (flag("r.pen.textDraft.open")) save("r.pen.textDraft.text", payload)
            "inkTextSize" -> if (flag("r.pen.textDraft.open")) first.toIntOrNull()?.let { save("r.pen.textDraft.size", it.coerceIn(10, 40)) }
            "inkTextClose" -> save("r.pen.textDraft", null)
            "inkFill" -> {
                // payload: [split|page:]color:pts
                val hasSurface = first == "split" || first == "page"
                val splitMode = if (hasSurface) first == "split" else text("r.split") == "ink"
                val rest = if (hasSurface) payload.substringAfter(':', "") else payload
                val rawColor = rest.substringBefore(':')
                val color = rawColor.ifBlank { text("r.pen.color").ifEmpty { "#1E1D1B" } }
                val pts = rest.substringAfter(':', "")
                // The colours have done their part once the page is touched.
                if (text("r.pen.tool") == "fill") penFold()
                if (pts.isNotBlank()) {
                    val stroke = DemoStroke(2f, color, pts, kind = "fill").inkFields()
                    val before = list(strokeKey(splitMode))
                    val area = parseStrokePoints(pts)
                    val old = before.indexOfLast { item ->
                        val painted = (item as? Map<*, *>)?.takeIf { it["kind"] == "fill" }?.let(::parseDemoStroke)
                        painted != null && io.github.zaryob.fumiha.ink.fillsSameArea(parseStrokePoints(painted.pts), area)
                    }
                    commitInkEdit(splitMode, if (old < 0) before + stroke else before.toMutableList().also { it[old] = stroke })
                }
            }
            "inkTextCommit" -> {
                // payload: [split|page:]x:y:size:color:editIndex:encodedText
                val hasSurface = first == "split" || first == "page"
                val splitMode = if (hasSurface) first == "split" else flag("r.pen.textDraft.split")
                val parts = if (hasSurface) payload.substringAfter(':', "").split(':', limit = 6) else payload.split(':', limit = 6)
                val x = parts.getOrNull(0)?.toFloatOrNull()
                val y = parts.getOrNull(1)?.toFloatOrNull()
                val size = parts.getOrNull(2)?.toFloatOrNull()?.coerceIn(10f, 40f) ?: 16f
                val color = parts.getOrNull(3)?.ifBlank { "#1E1D1B" } ?: "#1E1D1B"
                val editIdx = parts.getOrNull(4)?.toIntOrNull() ?: -1
                val encoded = parts.getOrNull(5).orEmpty()
                val decoded = runCatching { decodeFormText(encoded) }.getOrDefault(encoded).trim()
                if (x != null && y != null && decoded.isNotEmpty()) {
                    val entry = DemoStroke(size, color, "${x.roundToInt()},${y.roundToInt()}", kind = "textbox", text = decoded).inkFields()
                    val cur = list(strokeKey(splitMode))
                    val at = textBoxPlace(cur, editIdx)
                    val updated = if (at in cur.indices) {
                        cur.mapIndexed { i, item -> if (i == at) entry else item }
                    } else {
                        cur + entry
                    }
                    commitInkEdit(splitMode, updated)
                }
                save("r.pen.textDraft", null)
            }
            "penPresetTip" -> if (first in readerPenTips) {
                save("r.pen.tool", first)
                save("r.pen.presets.${int("r.pen.slot")}.tool", first)
            }
            // A squeeze on a Pencil Pro opens the pen's palette beside its bar, as a tap on the
            // pen in hand does. The request counter also opens the notebook's own palette.
            "penPalette" -> openPenPalette(attributes = false)
            "penAttributes" -> openPenPalette(attributes = true)
            "penTool" -> {
                // A panel tool opens its options when picked; tapping it again hides or reopens them.
                val same = flag("r.pen.on") && first in penPanelTools && text("r.pen.tool") == first
                save("r.pen.on", true)
                if (first.isNotEmpty()) save("r.pen.tool", first)
                if (same) {
                    save("r.pen.sub", if (text("r.pen.sub").isEmpty()) "hide" else null)
                } else if (first == "shapes" || first == "fill") {
                    save("r.pen.sub", null)
                } else {
                    // A newly picked tool keeps its options shut; they open on a second tap.
                    save("r.pen.sub", "hide".takeIf { first in penPanelTools })
                }
            }
            "inkFillMiss" -> {
                if (text("r.pen.tool") == "fill") penFold()
                save("msg", payload)
            }
            // A message has been up long enough; the line above has taken it away, as any command does.
            "messageOver" -> Unit
            "dictionaryMessageOver" -> save("dictionaryImportStatus", null)
            "lassoCancel" -> {
                selectPenPreset(int("r.pen.slot"))
                save("r.pen.on", true)
                save("r.pen.sub", null)
                save(LASSO_PATH, null)
            }
            // A drawn lasso stays on the page until the pen bar is told what to do with it.
            "lassoKeep" -> save(LASSO_PATH, if (parseStrokePoints(payload).size > 2)
                mapOf("page" to state.copy(fields = fields).lassoPage(), "pts" to payload) else null)
            "lassoDrop" -> save(LASSO_PATH, null)
            "penShape" -> {
                save("r.pen.on", true)
                save("r.pen.tool", "shapes")
                if (first in penShapes) save("r.pen.shape", first)
                save("r.pen.sub", "hide")
            }
            // A line style is picked beside the shapes; the panel stays open for the next choice.
            "penDash" -> if (first in shapeLineStyles) {
                save("r.pen.on", true)
                save("r.pen.tool", "shapes")
                save("r.pen.dash", first)
            }
            "penPalm" -> {
                val next = !flag("r.pen.palm")
                save("r.pen.palm", next)
                save("msg", if (next) "El dokunuşu kilitlendi · yalnız kalem" else if (flag("r.touch")) "El dokunuşu açıldı" else "Parmak dokunuşu kapalı · yalnız kalem")
            }
            "penScribbleErase" -> {
                val next = !flag("r.pen.scribbleErase")
                save("r.pen.scribbleErase", next)
            }
            "penCircleHighlight" -> {
                val next = value("r.pen.circleHighlight") == false
                save("r.pen.circleHighlight", next)
            }
            "undo" -> {
                val splitMode = first == "split" || (first.isEmpty() && text("r.split") == "ink" && text("r.pen.surface") != "page")
                val key = strokeKey(splitMode)
                val uKey = undoKey(splitMode)
                val rKey = redoKey(splitMode)
                val current = list(key)
                val undoStack = list(uKey)
                if (undoStack.isNotEmpty()) {
                    val prev = undoStack.last() as? List<*> ?: emptyList<Any?>()
                    save(uKey, undoStack.dropLast(1))
                    save(rKey, (list(rKey) + listOf(current)).takeLast(30))
                    save(key, prev)
                } else {
                    // The mark between two sheets shown together is not a stroke to take back.
                    val last = current.indexOfLast { !isInkSheetBreak(it) }
                    if (last >= 0) {
                        save(rKey, (list(rKey) + listOf(current)).takeLast(30))
                        save(key, current.filterIndexed { index, _ -> index != last })
                    }
                }
                save("r.pen.sub", null)
            }
            "redo" -> {
                val splitMode = first == "split" || (first.isEmpty() && text("r.split") == "ink" && text("r.pen.surface") != "page")
                val key = strokeKey(splitMode)
                val uKey = undoKey(splitMode)
                val rKey = redoKey(splitMode)
                val redoStack = list(rKey)
                if (redoStack.isNotEmpty()) {
                    val current = list(key)
                    val lastEntry = redoStack.last()
                    val restored = if (lastEntry is List<*>) lastEntry else current + lastEntry
                    save(uKey, (list(uKey) + listOf(current)).takeLast(30))
                    save(rKey, redoStack.dropLast(1))
                    save(key, restored)
                }
                save("r.pen.sub", null)
            }
            "clearink" -> {
                val splitMode = first == "split" || (first.isEmpty() && text("r.split") == "ink" && text("r.pen.surface") != "page")
                if (list(strokeKey(splitMode)).isNotEmpty()) commitInkEdit(splitMode, emptyList<Any>())
            }
            "ink", "inksplit" -> {
                val splitMode = command == "inksplit"
                val key = strokeKey(splitMode)
                val pts = args.getOrElse(2) { "" }
                val kind = args.getOrNull(3).orEmpty()
                val toolForCheck = kind.ifEmpty { text("r.pen.tool").ifEmpty { "pen" } }
                val before = list(key)
                if (flag("r.pen.scribbleErase") && toolForCheck in scribbleEraseTools && before.isNotEmpty()) {
                    val erased = findScribbleErasedIndices(parseInkFieldsList(before), parseStrokePoints(pts))
                    if (erased.isNotEmpty()) {
                        commitInkEdit(splitMode, before.filterIndexed { index, _ -> index !in erased })
                        return state.copy(fields = fields)
                    }
                }
                val stroke = buildMap {
                    put("w", first.toDoubleOrNull())
                    put("c", second)
                    put("pts", pts)
                    kind.takeIf { it.isNotEmpty() }?.let { put("kind", it) }
                    args.getOrNull(4)?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }?.let { put("pageWidth", it) }
                    args.getOrNull(5)?.takeIf { it in shapeLineStyles && it != "solid" }?.let { put("dash", it) }
                }
                commitInkEdit(splitMode, before + stroke)
            }
            "eraseink", "erasesplit" -> {
                val splitMode = command == "erasesplit"
                val before = list(strokeKey(splitMode))
                val updated = before.filterIndexed { index, _ -> index != delta }
                if (updated != before) commitInkEdit(splitMode, updated)
            }
            "eraseInkBatch" -> {
                val splitMode = first == "split"
                // A stroke is named by its place in the list, or by its own name after a "#".
                val picked = second.split(',')
                val removed = picked.mapNotNull(String::toIntOrNull).toSet()
                val names = picked.filter { it.startsWith("#") }.map { it.drop(1) }.toSet()
                val before = list(strokeKey(splitMode))
                commitInkEdit(splitMode, before.filterIndexed { index, stroke -> index !in removed && inkId(stroke).let { it == null || it !in names } })
            }
            // The strokes named as "eraseInkBatch" names them, once more beside themselves.
            "inkCopy" -> {
                val before = list(strokeKey(false))
                val copies = inkCopies(second.split(','), list(CARRIED_INK_PATH), before)
                if (copies.isNotEmpty()) commitInkEdit(false, before + copies)
            }
            "eraseInkAt" -> {
                val splitMode = first == "split"
                val before = list(strokeKey(splitMode))
                val (updated, changed) = applyEraseInkAtPayload(before, payload, state.copy(fields = fields).s("r.pen.erase", "stroke"))
                if (changed) commitInkEdit(splitMode, updated)
            }
            "liveOpen" -> openLiveNote(payload, "text")
            "liveMode" -> save("r.live.mode", if (first == "ink") "ink" else "text")
            "liveText" -> save("r.live.text", payload)
            // The menu of the chosen words, or of a mark, gives way to the note to them.
            "noteTool" -> {
                val marked = text("r.tool.mode") == "annotation"
                if (marked || text("r.tool.mode") == "selection") {
                    save("r.tool.mode", if (marked) "annotationNote" else "selectionNote")
                    save(NOTE_DRAFT, if (marked) text("r.tool.note") else "")
                    save(NOTE_INK_BEFORE, list("r.tool.ink"))
                    save(QUOTE_TOO, false)
                    save(QUOTE_INTO_ASKED, false)
                    // The note that is opened to be written shows its field and pad, not the reading of it.
                    save(NOTE_READ, false)
                }
            }
            // A saved mark's note is read first; its Edit opens the field and the pad.
            "noteEdit" -> save(NOTE_READ, false)
            // The reading gives way to the mark's own menu, where its words, colour and copy are.
            "annotationMenu" -> if (text("r.tool.mode") in listOf("annotation", "annotationNote")) save("r.tool.mode", "annotation")
            "noteText" -> save(NOTE_DRAFT, payload.take(NOTE_LENGTH))
            // The handwriting pads: "live" for the live note, "note" for a highlight's note card.
            "liveInk", "noteInk" -> {
                // The shape of the pad, and of the 176 dp pad its card would have.
                val pad = args.getOrNull(3)?.toFloatOrNull()?.takeIf { it.isFinite() && it > 0f }
                val plain = args.getOrNull(4)?.toFloatOrNull()?.takeIf { it.isFinite() && it > 0f }
                val key = padInkKey(command)
                val pts = args.getOrElse(2) { "" }
                val activeTool = text("r.pen.tool").ifEmpty { "pen" }
                val before = list(key)
                if (flag("r.pen.scribbleErase") && activeTool in scribbleEraseTools && before.isNotEmpty()) {
                    val erased = scribbledNoteInk(before, pts, pad, plain)
                    if (erased.isNotEmpty()) {
                        commitPadInkEdit(command, before.filterIndexed { index, _ -> index !in erased })
                        return state.copy(fields = fields)
                    }
                }
                val stroke = buildMap {
                    put("w", first.toDoubleOrNull())
                    put("c", second)
                    put("pts", pts)
                    // The pen it was written with, so the pad draws it back as that pen and not as a plain one.
                    args.getOrNull(5)?.takeIf { it in notePenTools }?.let { put("kind", it) }
                }
                commitPadInkEdit(command, addNoteStroke(before, stroke, pad, plain))
            }
            "liveUndoInk", "noteUndoInk" -> {
                val key = padInkKey(command)
                val uKey = padUndoKey(command)
                val undoStack = list(uKey)
                val current = list(key)
                if (undoStack.isNotEmpty()) {
                    val prev = undoStack.last() as? List<*> ?: emptyList<Any?>()
                    save(uKey, undoStack.dropLast(1))
                    save(key, prev)
                } else if (current.isNotEmpty()) {
                    save(key, current.dropLast(1))
                }
            }
            // A pad's eraser: "<mode>:<radius>:<points>", in the pad's ink units, and the two shapes as above.
            "liveErase", "noteErase" -> {
                val key = padInkKey(command)
                val (updated, changed) = eraseNoteInk(list(key), args.take(3).joinToString(":"), first,
                    args.getOrNull(3)?.toFloatOrNull()?.takeIf { it.isFinite() && it > 0f }, args.getOrNull(4)?.toFloatOrNull()?.takeIf { it.isFinite() && it > 0f })
                if (changed) commitPadInkEdit(command, updated)
            }
            "liveClearInk", "noteClearInk" -> {
                val key = padInkKey(command)
                if (list(key).isNotEmpty()) commitPadInkEdit(command, emptyList<Any>())
            }
            "liveTarget" -> save("notes.active", first)
            "liveSave" -> commitLiveNote(openSplitAfter = false)
            "liveToSplit" -> commitLiveNote(openSplitAfter = true)
            "liveClose" -> save("r.live.open", false)
            "lassoNote" -> {
                save(LASSO_PATH, null)
                openLiveNote(payload.ifBlank { "Kement alıntısı · S. $page" }, "ink")
            }
            "lassoRect" -> {
                save(LASSO_PATH, null)
                val extracted = args.drop(4).joinToString(":").trim()
                val label = extracted.ifEmpty { "Kement bölgesi · S. $page" }
                openLiveNote(label, if (extracted.isNotEmpty()) "text" else "ink")
            }
            "noteSelect" -> {
                save("notes.browse", false)
                save("notes.active", first)
                save("notes.query", "")
                notebookOpened(first)
            }
            // A notebook the host opened by itself, beside a book or beside another notebook.
            "noteOpened" -> notebookOpened(first)
            "noteOpen" -> {
                // Back from the page leads to where it was opened from: the shelf, or the library and its books.
                save("notes.fromShelf", text("screen") == "notes" && flag("notes.browse"))
                save("notes.view", null)
                save("notes.menu", null)
                save("notes.active", first)
                save("notes.query", "")
                save("notes.browse", false)
                save("sheet", null)
                notebookOpened(first)
                if (text("screen") != "notes") go("notes")
            }
            // The notebooks entry lists every notebook; picking or creating one goes to its page.
            "notesIndex" -> {
                save("notes.view", null)
                save("notes.menu", null)
                save("notes.browse", true)
                save("sheet", null)
                if (text("screen") != "notes") go("notes")
            }
            "noteCreate" -> {
                createNotebook(payload)
                save("notes.fromShelf", flag("notes.browse"))
                save("notes.browse", false)
            }
            "noteRename" -> renameNotebook(first, payload.substringAfter(':', ""))
            "noteDelete" -> deleteNotebook(first)
            "noteTemplate" -> setNotebookTemplate(payload)
            "noteAddEntry" -> {
                val targetOverride = first.takeIf { it.startsWith("nb-") }
                val kind = if (targetOverride != null) "text" else first
                appendNotebookEntry(kind, payload.substringAfter(':', ""), targetOverride)
            }
            "noteAddSketch" -> appendNotebookSketch(payload)
            "noteEntryEdit" -> editNotebookEntry(first, payload.substringAfter(':', ""))
            "noteEntryDelete" -> deleteNotebookEntry(first)
            "noteEntryMove" -> moveNotebookEntry(first, second.toIntOrNull() ?: 0)
            "noteCiteJump" -> jumpToCitation(first, second, args.getOrNull(2)?.toIntOrNull() ?: 1, args.getOrNull(3).orEmpty())
            "noteClearFocus" -> save("notes.focusEntry", null)
            "noteReturn" -> {
                val targetId = (value("r.returnNote.noteId") ?: text("notes.active")).toString()
                if (targetId.isNotEmpty()) save("notes.active", targetId)
                notebookOpened(targetId)
                save("notes.focusEntry", value("r.returnNote.entryId"))
                save("r.returnNote", null)
                save("r.menu", false)
                save("r.pen.on", false)
                go("notes")
            }
            "splittext" -> save("r.splitText.${int("r.book")}", payload)
            "pan" -> {
                save("r.pdf.panX", first.toDoubleOrNull() ?: 0.0)
                save("r.pdf.panY", second.toDoubleOrNull() ?: 0.0)
            }
            "qbt" -> if (first in list("r.qb") || list("r.qb").size < QUICK_TOOL_LIMIT) toggleList("r.qb", first)
            "qbm" -> moveQuickTool(first, second.toIntOrNull() ?: 0)
            "qbmove" -> placeQuickTool(first, second.toIntOrNull() ?: -1)
            "bmdel" -> {
                save("r.bms", list("r.bms").filterIsInstance<Number>().map(Number::toInt).filter { it != delta })
            }
            "qbreset" -> save("r.qb", state.fixture.initial.valueAt("r.qb"))
            "theme" -> theme(payload)
            "themeSave" -> saveCustomTheme(first.toIntOrNull(), payload.substringAfter(':', ""))
            "themeRename" -> renameCustomTheme(first.toIntOrNull(), payload.substringAfter(':', ""))
            "themeReset" -> resetCustomTheme(first.toIntOrNull())
            "nightMode" -> toggleNightMode()
            "tts" -> tts()
            "sel" -> save("r.sel", first.ifEmpty { null })
            "hl" -> {
                save("r.hl", if (text("r.hl") == first && text("r.sel") != "note") null else first)
                save("r.sel", null)
            }
            "foot" -> {
                save("r.sel", "foot")
                save("r.menu", false)
            }
            "zsel" -> {
                save("zsel", delta)
                save("zask", null)
            }
            "zset" -> (value("zsel") as? Number)?.toInt()?.let { index ->
                // A layout of one's own that is kept is not written over before the reader has said so.
                if (state.replacesOwnTouchZones(index, first)) save("zask", first) else setZone(index, first)
            }
            // The answer to that question.
            "zask" -> {
                val index = (value("zsel") as? Number)?.toInt()
                val asked = text("zask")
                save("zask", null)
                if (first == "yes" && index != null && asked.isNotEmpty()) setZone(index, asked)
            }
            "tpage" -> save("r.tocPage", (int("r.tocPage") + delta).coerceAtLeast(0))
        }
        return state.copy(fields = fields)
    }

    /** What the zone does already changes nothing, so the layout stays the one it is. */
    private fun setZone(index: Int, action: String) {
        val changed = state.touchZonesWith(index, action)
        if (changed == state.strings("zones")) return
        save("zones", changed)
        save("zp", "custom")
    }

    private fun go(screen: String) {
        save("r.finished", false)
        save("stack", list("stack") + text("screen"))
        save("screen", screen)
        save("sheet", null)
        // A phone's settings open on the list of their pages, not on the page last looked at.
        if (screen == "settings") save("set.page", null)
    }

    private fun library() {
        save("screen", "library")
        save("sheet", null)
        save("lib.source", "all")
        save("lib.dir", null)
        save("lib.shelf", null)
        save("lib.page", 0)
        save("stack", emptyList<String>())
        mapOf("menu" to false, "panel" to null, "sel" to null, "tts" to false, "err" to false, "exitConfirm" to false, "finished" to false)
            .forEach { (key, value) -> save("r.$key", value) }
    }

    /** Back closes the one thing [backLayer] names; the order is written there and nowhere else. */
    private fun back() {
        when (state.copy(fields = fields).backLayer()) {
            BackLayer.ExitQuestion -> save("r.exitConfirm", false)
            BackLayer.NoteCard -> save("r.live.open", false)
            BackLayer.ToolCard -> save("r.tool.mode", null)
            BackLayer.MenuPage -> save("r.more", menuPageAbove(text("r.more")))
            BackLayer.Menu -> menu(false)
            BackLayer.Selection -> {
                save("r.sel", null)
                save("r.tool.mode", null)
            }
            BackLayer.PageGrid -> save("r.pdf.grid", 1)
            BackLayer.TextDraft -> save("r.pen.textDraft", null)
            BackLayer.PenPanel -> penFold()
            BackLayer.Pen -> {
                save("r.pen.on", false)
                save("r.pen.sub", null)
            }
            BackLayer.Panel -> save("r.panel", null)
            BackLayer.SpeechOptions -> save("r.ttsOptions", false)
            BackLayer.Speech -> save("r.tts", false)
            BackLayer.TextOffer -> save("r.pdf.textOffer", false)
            // A platform closes the page beside the book itself, with what it has to finish there,
            // before the reducer is asked; this is for a state with no platform behind it.
            BackLayer.NotebookTab -> splitTabFields("book").forEach { (key, value) -> save(key, value) }
            BackLayer.SidePage -> save("r.split", null)
            BackLayer.Book -> when {
                // While the book is still opening the question would be asked unseen and Back would
                // seem dead, so Back leaves at once.
                flag("opt.exitConfirm") && !flag("r.loading") -> save("r.exitConfirm", true)
                state.catalog != null && list("stack").lastOrNull() == "search" -> {
                    save("screen", "search")
                    save("stack", list("stack").dropLast(1))
                }
                else -> library()
            }
            BackLayer.FolderQuestion -> save("folders.askScan", false)
            // The list of every author was opened from the filters and goes back to them.
            BackLayer.Sheet -> save("sheet", if (text("sheet") == "authors") "filter" else null)
            BackLayer.BookSelection -> selectBooks()
            BackLayer.Folder -> up()
            BackLayer.Source -> put("lib.source", "all")
            BackLayer.Filters -> {
                filterGroups.forEach { save("lib.f.$it", emptyList<String>()) }
                save("lib.page", 0)
            }
            // These are the platform's to close: it holds what they show.
            BackLayer.NearbyReceive, BackLayer.NearbySend, BackLayer.SyncOffer, BackLayer.NotebookPen, BackLayer.Leave -> Unit
            BackLayer.Screen -> when {
                text("screen") == "notes" && text("sheet").isNotEmpty() -> save("sheet", null)
                text("screen") == "notes" && text("notes.view").isNotEmpty() -> save("notes.view", null)
                text("screen") == "notes" && text("notes.menu").isNotEmpty() -> save("notes.menu", null)
                text("screen") == "zones" && text("zask").isNotEmpty() -> save("zask", null)
                text("screen") == "zones" && value("zsel") != null -> save("zsel", null)
                // A phone's page of settings goes back to the list it was opened from.
                text("screen") == "settings" && text("set.page").isNotEmpty() -> save("set.page", menuPageAbove(text("set.page")))
                // Back leaves the edit mode first, so leaving the screen never keeps an unsaved draft.
                text("screen") == "profile" && flag("profile.edit") -> {
                    save("profile.edit", false)
                    clearProfileDrafts()
                }
                else -> {
                    val stack = list("stack")
                    save("screen", stack.lastOrNull() ?: "library")
                    save("stack", stack.dropLast(1))
                    save("r.err", false)
                }
            }
        }
    }

    /** Escape closes what is open and stops there; the book itself is never left. */
    private fun escape() {
        when {
            reader && !flag("r.err") -> when {
                flag("r.exitConfirm") -> save("r.exitConfirm", false)
                flag("r.live.open") -> save("r.live.open", false)
                text("r.tool.mode").isNotEmpty() -> save("r.tool.mode", null)
                text("r.sel").isNotEmpty() -> save("r.sel", null)
                text("r.more").isNotEmpty() -> save("r.more", menuPageAbove(text("r.more")))
                text("r.panel").isNotEmpty() -> save("r.panel", null)
                flag("r.menu") -> save("r.menu", false)
                flag("r.ttsOptions") -> save("r.ttsOptions", false)
                int("r.pdf.grid") > 1 -> save("r.pdf.grid", 1)
                flag("r.pen.textDraft.open") -> save("r.pen.textDraft", null)
                flag("r.pen.on") -> {
                    save("r.pen.on", false)
                    save("r.pen.sub", null)
                }
                state.notebookTabInFront() -> splitTabFields("book").forEach { (key, value) -> save(key, value) }
                text("r.split").isNotEmpty() -> save("r.split", null)
                else -> Unit
            }
            lib -> when {
                text("sheet").isNotEmpty() -> save("sheet", null)
                flag("lib.select") -> selectBooks()
                else -> Unit
            }
            text("screen") == "notes" && text("sheet").isNotEmpty() -> save("sheet", null)
            text("screen") == "notes" && text("notes.menu").isNotEmpty() -> save("notes.menu", null)
            else -> Unit
        }
    }

    /** Copies the saved profile into the draft the edit fields write to. */
    private fun startProfileEdit() {
        val genres = list("profile.genres").filterIsInstance<String>().take(PROFILE_GENRE_LIMIT)
        save("profile.draft.name", text("profile.name"))
        save("profile.draft.bio", text("profile.bio"))
        save("profile.draft.current", text("profile.current"))
        save("profile.draft.accent", profileAccent(text("profile.accent")))
        save("profile.draft.genres", genres)
        // The draft photo starts as the saved one, so Save without a new choice changes nothing.
        save("profile.draft.photo", text("profile.photo"))
        save("profile.draft.photoRev", int("profile.photoRev"))
        save("profile.genre.input", "")
        save("profile.edit", true)
    }

    /** Limits run here too, so a pasted or synced value cannot grow past what the screen shows. */
    private fun saveProfile() {
        save("profile.name", text("profile.draft.name").trim().take(PROFILE_NAME_LIMIT))
        save("profile.bio", text("profile.draft.bio").trim().take(PROFILE_BIO_LIMIT))
        save("profile.current", text("profile.draft.current").trim().take(PROFILE_CURRENT_LIMIT))
        save("profile.accent", profileAccent(text("profile.draft.accent")))
        save("profile.genres", normalizedProfileGenres(list("profile.draft.genres").filterIsInstance<String>()))
        val savedRev = int("profile.photoRev")
        val beforePhoto = text("profile.photo")
        val nextPhoto = text("profile.draft.photo")
        save("profile.photo", nextPhoto)
        // Say plainly whether the photo was taken away. A profile saved with no photo and none
        // removed keeps saying "not removed", so a sync does not read silence as a removal.
        save("profile.photoRemoved", when {
            nextPhoto.isNotEmpty() -> false
            beforePhoto.isNotEmpty() -> true
            else -> flag("profile.photoRemoved")
        })
        // A new photo bumps the revision so its loader reloads; removing one clears both keys.
        if (int("profile.draft.photoRev") != savedRev) {
            save("profile.photoRev", if (nextPhoto.isEmpty()) 0 else savedRev + 1)
        }
        save("profile.edit", false)
        clearProfileDrafts()
    }

    private fun addProfileGenre() {
        val genre = text("profile.genre.input").trim().take(PROFILE_GENRE_LENGTH)
        val genres = list("profile.draft.genres").filterIsInstance<String>()
        if (genre.isNotEmpty() && genres.size < PROFILE_GENRE_LIMIT && genres.none { it.equals(genre, ignoreCase = true) }) {
            save("profile.draft.genres", genres + genre)
        }
        save("profile.genre.input", "")
    }

    private fun removeProfileGenre(index: Int?) {
        if (index == null) return
        val genres = list("profile.draft.genres").filterIsInstance<String>()
        if (index in genres.indices) save("profile.draft.genres", genres.filterIndexed { position, _ -> position != index })
    }

    private fun clearProfileDrafts() {
        save("profile.draft.name", "")
        save("profile.draft.bio", "")
        save("profile.draft.current", "")
        save("profile.draft.accent", PROFILE_ACCENT_DEFAULT)
        save("profile.draft.genres", emptyList<String>())
        save("profile.draft.photo", "")
        save("profile.draft.photoRev", 0)
        save("profile.genre.input", "")
    }

    private fun selectBooks() {
        save("lib.select", !flag("lib.select"))
        save("lib.sel", emptyList<Int>())
        save("sheet", null)
    }

    private fun open(id: Int) {
        val switchingBook = int("r.book") != id
        if (!reader) go("reader")
        save("r.book", id)
        keepTab(id)
        save("r.err", false)
        save("r.exitConfirm", false)
        save("r.finished", false)
        save("r.sel", null)
        if (switchingBook) {
            // The way back to the note that brought the reader to a book is no way back from another.
            save("r.returnNote", null)
            save("r.notes.q", "")
            save("r.notes.type", "all")
            save("r.notes.color", -2)
            save("r.notes.chapter", "all")
            save("r.notes.select", false)
            save("r.notes.selected", emptyList<String>())
            save("r.notes.confirmDelete", false)
        }
        menu(false)
    }

    private fun ids(path: String) = list(path).filterIsInstance<Number>().map(Number::toInt)

    /** Every opened book stays as a tab; past the limit the one looked at longest ago gives way. */
    private fun keepTab(id: Int) {
        var open = ids("r.tabs").let { if (id in it) it else it + id }
        var used = ids("r.tabsUsed").filter { it != id && it in open } + id
        while (open.size > READER_TAB_LIMIT) {
            val oldest = open.firstOrNull { it !in used } ?: used.first()
            open = open - oldest
            used = used - oldest
        }
        save("r.tabs", open)
        save("r.tabsUsed", used)
    }

    private fun closeTab(id: Int) {
        val open = ids("r.tabs")
        val index = open.indexOf(id)
        if (index < 0) return
        val rest = open - id
        save("r.tabs", rest)
        save("r.tabsUsed", ids("r.tabsUsed") - id)
        // The library's list of open books goes away with the last of them.
        if (rest.isEmpty() && text("sheet") == "open") save("sheet", null)
        if (!reader || int("r.book") != id) return
        // Closed, the book is left as if it had never been opened: no way back to the note it came from.
        save("r.returnNote", null)
        val next = rest.getOrNull(index) ?: rest.lastOrNull()
        if (next == null) library() else open(next)
    }

    private fun padInkKey(command: String) = if (command.startsWith("note")) "r.tool.ink" else "r.live.ink"

    /** The pens a handwriting pad keeps with a stroke; the eraser and the page's own tools are not among them. */
    private val notePenTools = setOf("pen", "brush", "ballpoint", "pencil", "marker", "charcoal", "calligraphy", "calligraphyLeft")
    private fun padUndoKey(command: String) = if (command.startsWith("note")) "r.tool.undo" else "r.live.undo"

    private fun commitPadInkEdit(command: String, next: List<Any?>) {
        val key = padInkKey(command)
        val uKey = padUndoKey(command)
        val before = list(key)
        if (before == next) return
        save(uKey, (list(uKey) + listOf(before)).takeLast(30))
        save(key, next)
    }

    /**
     * Where the text box being edited stands in [ink]: at [index], where it was opened, unless the page
     * was laid out anew or turned since. Then it is looked for by its words; -1 when it is not there.
     */
    private fun textBoxPlace(ink: List<Any?>, index: Int): Int {
        val was = if (flag("r.pen.textDraft.open")) text("r.pen.textDraft.was") else ""
        if (index < 0 || was.isEmpty()) return index
        fun same(item: Any?) = (item as? Map<*, *>)?.let { it["kind"] == "textbox" && it["text"] == was } == true
        return if (same(ink.getOrNull(index))) index else ink.indexOfLast(::same)
    }

    private fun commitInkEdit(split: Boolean, next: List<Any?>) {
        val key = strokeKey(split)
        val uKey = undoKey(split)
        val rKey = redoKey(split)
        val before = list(key)
        if (before == next) return
        save(uKey, (list(uKey) + listOf(before)).takeLast(30))
        save(rKey, emptyList<Any>())
        save(key, next)
        save("r.pen.surface", if (split) "split" else "page")
    }

    private fun penFold() {
        save("r.quickOpen", false)
        save("r.pen.sub", "hide".takeIf { text("r.pen.tool") in penPanelTools })
    }

    private fun penSphere() {
        val active = flag("r.pen.on")
        val expanded = value("r.pen.expanded") != false
        if (!active) {
            save("r.pen.on", true)
            save("r.pen.expanded", true)
        } else {
            save("r.pen.expanded", !expanded)
        }
        save("r.pen.sub", null)
        save("r.quickOpen", false)
        menu(false)
    }

    private fun placeQuickTool(tool: String, target: Int) {
        val tools = list("r.qb").toMutableList()
        val index = tools.indexOf(tool)
        if (index < 0 || target !in tools.indices || target == index) return
        tools.removeAt(index)
        tools.add(target, tool)
        save("r.qb", tools)
    }

    private fun moveQuickTool(tool: String, delta: Int) {
        val tools = list("r.qb").toMutableList()
        val index = tools.indexOf(tool)
        if (index < 0 || delta !in listOf(-1, 1) || index + delta !in tools.indices) return
        tools.removeAt(index)
        tools.add(index + delta, tool)
        save("r.qb", tools)
    }

    private fun up() {
        val folder = text("lib.dir")
        save("lib.dir", state.catalog?.folders?.firstOrNull { it.id == folder }?.parent)
        save("lib.shelf", null)
        save("lib.page", 0)
    }

    private fun zoneAction(action: String) {
        when (action) {
            "next" -> turn(1)
            "prev" -> turn(-1)
            "nextch" -> chapter(1)
            "prevch" -> chapter(-1)
            "menu" -> menu(!flag("r.menu"))
            "bm" -> bookmark()
            "toc" -> menu(true, "toc")
            "goto" -> menu(true)
            "backpos" -> backPosition()
            "fplus" -> step("r.f.size", 1.0, 12.0, 36.0)
            "fminus" -> step("r.f.size", -1.0, 12.0, 36.0)
            "night" -> toggleNightMode()
            "tts" -> tts()
            "refresh" -> save("msg", "Tam yenileme yapıldı")
            "pen" -> {
                val opening = !flag("r.pen.on") || text("r.pen.tool") == "eraser"
                if (opening) selectPenPreset(int("r.pen.slot"))
                save("r.pen.on", opening)
                save("r.pen.sub", null)
                // Handwriting from the tool bar opens the pen tools beside it; the bar stays.
                if (opening) save("r.pen.expanded", true)
                menu(false)
            }
            "progress" -> menu(true, "nav")
            "look" -> menu(true, "look")
            // The screen's settings are part of the look page.
            "display" -> menu(true, "look")
            "refreshpanel" -> {
                menu(true, "look")
                save("r.more", "refresh")
            }
            "eraser" -> {
                save("r.pen.on", !flag("r.pen.on") || text("r.pen.tool") != "eraser")
                save("r.pen.tool", "eraser")
                save("r.pen.sub", null)
            }
            "gest" -> {
                save("r.gest", !flag("r.gest"))
                save("msg", if (flag("r.gest")) "Hareketler (kıstırma, kaydırma) açık" else "Hareketler (kıstırma, kaydırma) kapalı")
            }
            "touchx" -> {
                save("r.touch", !flag("r.touch"))
                save("msg", if (flag("r.touch")) "Parmak dokunuşu açık" else "Parmak dokunuşu kapalı · yalnız kalem")
            }
            "zoomsel" -> save("msg", "Yakınlaştırılacak alanı sayfada çiz")
            "zoomreset" -> put("r.pdf.zoom", "fit")
            "find" -> find()
            "auto" -> save("msg", "Otomatik sayfa çevirme: 30 sn")
            "shot" -> save("msg", "Ekran görüntüsü kaydedildi")
            "rotate" -> save("msg", "Ekran yönü: yatay")
        }
    }

    private fun turn(delta: Int) {
        val step = if (text("r.pdf.theme") == "two" && !flow) 2 else 1
        save("r.page", (page + delta * step).coerceIn(1, state.document.pages))
        resetPan()
        // The way back to a note is a hint for the page it opened: a turn puts it away. Where the
        // notebook has a tab of its own at the foot, that tab is the way back and the hint stays.
        if (value("r.returnNote.noteId") != null && !state.copy(fields = fields).notebookInTab()) save("r.returnNote", null)
    }

    private fun chapter(delta: Int) {
        val doc = state.document
        if (doc.chapters.isEmpty()) return
        val index = (doc.chapterAt(page) + delta).coerceIn(doc.chapters.indices)
        put("r.page", doc.chapters[index].page)
    }

    private fun backPosition() {
        val current = page
        save("r.page", int("r.prev"))
        save("r.prev", current)
    }

    private fun bookmark() {
        val now = state.copy(fields = fields)
        val kept = now.ints("r.bms")
        val here = now.bookmarksHere
        save("r.bms", if (here.isEmpty()) (kept + now.shownPage).sorted() else kept - here.toSet())
    }

    /**
     * Opens or closes the reader's menu. It belongs to the page that was touched: [side] is true
     * for the page standing beside the book, and any other way in gives it back to the book.
     */
    private fun menu(open: Boolean, panel: String? = null, side: Boolean = false) {
        // Going from one of the menu's pages to another keeps the menu with the page it was opened on.
        val stays = open && flag("r.menu") && text("r.focus") == "side"
        save("r.menu", open)
        // The line that says where the menu is has done its work once the menu has been opened.
        if (open && flag("r.menuHint")) save("r.menuHint", false)
        save("r.panel", panel)
        save("r.more", null)
        save("r.focus", if (open && (side || stays)) "side" else null)
    }

    private fun find() {
        menu(true, "toc")
        save("r.toc", "find")
        save("r.tocPage", 0)
    }

    private fun tts() {
        save("r.tts", !flag("r.tts"))
        menu(false)
    }

    private fun toggleNightMode() {
        val next = !(flag("r.night") || text("r.bg") == "night")
        save("r.night", next)
        save("r.nightFromTheme", false)
        if (next) {
            if (text("r.bg") != "night") save("r.bgBeforeNight", text("r.bg").ifEmpty { "doc" })
            save("r.bg", "night")
        } else {
            val previous = text("r.bgBeforeNight").takeIf { it in readingBackgrounds && it != "night" } ?: "doc"
            save("r.bg", previous)
        }
    }

    private fun theme(name: String) {
        val wasNightTheme = text("r.theme") == "Gece" || flag("r.nightFromTheme")
        if (name.startsWith("custom:")) {
            val slot = name.substringAfter("custom:").toIntOrNull()?.takeIf { it in 0 until CUSTOM_THEME_COUNT } ?: return
            val current = state.copy(fields = fields).customTheme(slot)
            if (current.saved && current.values.isNotEmpty()) {
                current.values.forEach { (key, value) -> if (key in customThemeSnapshotKeys) save(key, value) }
                val savedBg = current.values["r.bg"]?.toString()
                val savedNight = current.values["r.night"] == true || savedBg == "night"
                if (savedBg != null || current.values.containsKey("r.night")) {
                    if (savedNight) {
                        save("r.night", true)
                        save("r.bg", "night")
                    } else {
                        save("r.night", false)
                        save("r.bg", savedBg?.takeIf { it in readingBackgrounds && it != "night" } ?: "doc")
                    }
                } else if (wasNightTheme) {
                    val previous = text("r.bgBeforeNight").takeIf { it in readingBackgrounds && it != "night" } ?: "doc"
                    save("r.night", false)
                    save("r.bg", previous)
                }
                save("r.nightFromTheme", false)
                save("r.theme", name)
            } else {
                saveCustomTheme(slot, current.name)
            }
            return
        }
        val values = when (name) {
            "Sıkı" -> listOf(16, 1.3, 28, 400)
            "Ferah" -> listOf(20, 1.8, 88, 400)
            "Büyük punto" -> listOf(28, 1.5, 40, 600)
            "Kalın" -> listOf(19, 1.55, 56, 600)
            "Gece" -> listOf(19, 1.55, 56, 400)
            else -> listOf(19, 1.55, 56, 400)
        }
        save("r.theme", name)
        listOf("size", "line", "margin", "weight").zip(values).forEach { (key, value) -> save("r.f.$key", value) }
        if (name == "Gece") {
            if (text("r.bg") != "night") save("r.bgBeforeNight", text("r.bg").ifEmpty { "doc" })
            save("r.night", true)
            save("r.bg", "night")
            save("r.nightFromTheme", true)
        } else if (wasNightTheme) {
            val previous = text("r.bgBeforeNight").takeIf { it in readingBackgrounds && it != "night" } ?: "doc"
            save("r.night", false)
            save("r.bg", previous)
            save("r.nightFromTheme", false)
        }
    }

    private fun saveCustomTheme(slot: Int?, rawName: String) {
        val index = slot?.takeIf { it in 0 until CUSTOM_THEME_COUNT } ?: return
        val existing = state.copy(fields = fields).customTheme(index)
        val cleanName = rawName.trim().take(24).ifEmpty { existing.name }
        val snapshot = customThemeSnapshotKeys.associateWith { key -> value(key) }
        save("r.customThemes.$index.name", cleanName)
        save("r.customThemes.$index.saved", true)
        save("r.customThemes.$index.values", snapshot)
        save("r.theme", "custom:$index")
    }

    private fun renameCustomTheme(slot: Int?, rawName: String) {
        val index = slot?.takeIf { it in 0 until CUSTOM_THEME_COUNT } ?: return
        val cleanName = rawName.trim().take(24).ifEmpty { if (index == 0) "Özel 1" else "Özel 2" }
        save("r.customThemes.$index.name", cleanName)
    }

    private fun resetCustomTheme(slot: Int?) {
        val index = slot?.takeIf { it in 0 until CUSTOM_THEME_COUNT } ?: return
        save("r.customThemes.$index.name", if (index == 0) "Özel 1" else "Özel 2")
        save("r.customThemes.$index.saved", false)
        save("r.customThemes.$index.values", emptyMap<String, Any?>())
        if (text("r.theme") == "custom:$index") save("r.theme", "Varsayılan")
    }

    private fun put(path: String, newValue: Any?) {
        val oldLeft = left
        val oldPreset = text("zp")
        val value = if (path == "r.page" && newValue is Number) {
            newValue.toDouble().roundToInt().coerceIn(1, state.document.pages).also {
                if (abs(it - page) > 1) save("r.prev", page)
            }
        } else newValue
        save(path, value)
        if (path.startsWith("lib.") && path != "lib.page") save("lib.page", 0)
        when (path) {
            "r.bg" -> {
                val bg = value?.toString().orEmpty()
                save("r.nightFromTheme", false)
                if (bg == "night") {
                    save("r.night", true)
                } else if (bg in readingBackgrounds) {
                    save("r.night", false)
                    save("r.bgBeforeNight", bg)
                }
            }
            "r.night" -> {
                val night = value == true
                save("r.nightFromTheme", false)
                if (night) {
                    if (text("r.bg") != "night") save("r.bgBeforeNight", text("r.bg").ifEmpty { "doc" })
                    save("r.bg", "night")
                } else if (text("r.bg") == "night") {
                    val prev = text("r.bgBeforeNight").takeIf { it in readingBackgrounds && it != "night" } ?: "doc"
                    save("r.bg", prev)
                }
            }
            "lib.source" -> {
                save("screen", "library")
                save("lib.dir", null)
                save("lib.shelf", null)
                save("lib.page", 0)
                save("sheet", null)
            }
            "hand", "zp" -> {
                // One's own layout is in the zones while it is in use and kept apart otherwise, always
                // for the hand in use.
                val kept = list(if (oldPreset == "custom") "zones" else "ownZones").filterIsInstance<String>()
                val own = if (left != oldLeft) mirrorTouchZones(kept) else kept
                val preset = text("zp")
                save("ownZones", own)
                // The first time, one's own layout starts at the one its picture shows.
                save("zones", if (preset == "custom") own.ifEmpty { touchZoneExample(left) } else touchZonePreset(preset, left))
                save("zsel", null)
                save("zask", null)
            }
            "r.pdf.manual" -> {
                save("r.pdf.zoom", "manual")
                resetPan()
            }
            "r.pdf.zoom" -> resetPan()
            "r.pen.w", "r.pen.color" -> if (text("r.pen.tool") in readerPenTips) {
                save("r.pen.presets.${int("r.pen.slot")}.${path.substringAfterLast('.')}", value)
            }
            "r.toc", "r.notes.q", "r.notes.type", "r.notes.color", "r.notes.chapter" -> {
                save("r.tocPage", 0)
                save("r.notes.selected", emptyList<String>())
                save("r.notes.confirmDelete", false)
            }
            "r.pdf.grid" -> if (int(path) > 1) save("r.menu", false)
        }
    }

    /**
     * Opens the pen bar and its settings panel. The colour palette needs a pen in hand, so an
     * eraser or a shape tool gives way to the pen that was writing before it. Ink attributes open
     * the eraser's own panel while it is the tool in hand.
     */
    private fun openPenPalette(attributes: Boolean) {
        save("r.pen.on", true)
        save("r.pen.expanded", true)
        save("r.quickOpen", false)
        save("r.menu", false)
        val current = text("r.pen.tool")
        val eraser = current == "eraser"
        if (!attributes && current !in readerPenTips) {
            val previous = text("r.pen.previous")
            save("r.pen.tool", previous.takeIf { it in readerPenTips } ?: "pen")
        }
        save("r.pen.sub", if (attributes && eraser) null else "style")
        save("r.pen.paletteKind", if (attributes && eraser) "eraser" else "style")
        save("r.pen.paletteRequest", int("r.pen.paletteRequest") + 1)
    }

    private fun selectPenPreset(index: Int) {
        val current = state.copy(fields = fields)
        val slotCount = current.penSlotCount()
        for (slot in 0 until slotCount) {
            val prefix = "r.pen.presets.$slot"
            val preset = current.penPreset(slot)
            save("$prefix.tool", preset.tool)
            save("$prefix.w", preset.width)
            save("$prefix.color", preset.color)
        }
        val preset = state.copy(fields = fields).penPreset(index.coerceIn(0, slotCount - 1))
        save("r.pen.slot", index.coerceIn(0, slotCount - 1))
        save("r.pen.tool", preset.tool)
        save("r.pen.w", preset.width)
        save("r.pen.color", preset.color)
    }

    private fun resetPan() {
        save("r.pdf.panX", 0)
        save("r.pdf.panY", 0)
    }

    private fun step(path: String, delta: Double, min: Double, max: Double) {
        val current = (value(path) as? Number)?.toDouble() ?: min
        put(path, (round((current + delta) * 100) / 100).coerceIn(min, max))
    }

    private fun toggle(path: String, value: String) = save(path, if (text(path) == value) null else value)

    private fun toggleList(path: String, value: Any) {
        val items = list(path)
        fun matches(item: Any?) = item == value || (item is Number && value is Number && item.toDouble() == value.toDouble())
        save(path, if (items.any(::matches)) items.filterNot(::matches) else items + value)
    }

    /** Puts the notebook [id] first among those opened; its cover colours the screens of the notebooks. */
    private fun notebookOpened(id: String) {
        if (id.isNotEmpty()) save("notes.opened", state.openedNotebooksWith(id))
    }

    private fun ensureActiveNotebookId(): String {
        val existing = list("notes.list").filterIsInstance<Map<*, *>>()
        val current = text("notes.active")
        if (current.isNotEmpty() && existing.any { it["id"] == current }) return current
        existing.firstOrNull()?.get("id")?.toString()?.takeIf { it.isNotEmpty() }?.let { firstId ->
            save("notes.active", firstId)
            return firstId
        }
        val createdId = "nb-default"
        val created = mapOf(
            "id" to createdId,
            "title" to "Çalışma Defteri",
            "template" to text("notes.template").ifEmpty { "dot" },
            "count" to 0,
        )
        save("notes.list", listOf(created))
        save("notes.active", createdId)
        return createdId
    }

    private fun openLiveNote(quote: String, mode: String) {
        ensureActiveNotebookId()
        val bookId = int("r.book")
        val bookTitle = state.books.firstOrNull { it.id == bookId }?.t.orEmpty()
        save("r.sel", null)
        save("r.live", mapOf(
            "open" to true,
            "mode" to mode,
            "quote" to quote,
            "text" to "",
            "page" to page,
            "bookId" to bookId,
            "bookTitle" to bookTitle,
            "ink" to emptyList<Any>(),
        ))
    }

    private fun commitLiveNote(openSplitAfter: Boolean) {
        val targetId = ensureActiveNotebookId()
        val quote = text("r.live.quote")
        val body = text("r.live.text").trim()
        val inkStrokes = list("r.live.ink")
        val mode = text("r.live.mode").ifEmpty { "text" }
        val entryPage = int("r.live.page").takeIf { it > 0 } ?: page
        val bookId = int("r.book")
        val bookTitle = text("r.live.bookTitle").ifEmpty { state.books.firstOrNull { it.id == bookId }?.t.orEmpty() }
        if (quote.isNotEmpty() || body.isNotEmpty() || inkStrokes.isNotEmpty()) {
            val entry = mapOf(
                "id" to "entry-${list("notes.entries").size + 1}",
                "noteId" to targetId,
                "kind" to when {
                    inkStrokes.isNotEmpty() -> "sketch"
                    quote.isNotEmpty() -> "quote"
                    else -> "text"
                },
                "body" to body,
                "quote" to quote,
                "bookId" to bookId,
                "bookTitle" to bookTitle,
                "page" to entryPage,
                "citation" to "S. $entryPage",
                "ink" to wholeNoteInk(inkStrokes),
            )
            save("notes.entries", listOf(entry) + list("notes.entries"))
            bumpNotebookCount(targetId)
        }
        save("r.live.open", false)
        save("r.live.text", "")
        save("r.live.ink", emptyList<Any>())
        if (openSplitAfter) {
            save("r.split", "text")
            save("r.pen.on", false)
            save("r.menu", false)
        } else {
            save("msg", "Çalışma notuna kaydedildi")
        }
    }

    private fun renameNotebook(id: String, rawTitle: String) {
        val clean = rawTitle.trim()
        if (id.isEmpty() || clean.isEmpty()) return
        save("notes.list", list("notes.list").map { item ->
            val map = item as? Map<*, *> ?: return@map item
            if (map["id"] == id) map + ("title" to clean) else map
        })
    }

    private fun deleteNotebook(id: String) {
        if (id.isEmpty()) return
        val remaining = list("notes.list").filterNot { (it as? Map<*, *>)?.get("id") == id }
        save("notes.list", remaining)
        save("notes.entries", list("notes.entries").filterNot { (it as? Map<*, *>)?.get("noteId") == id })
        if (text("notes.active") == id) {
            val next = remaining.firstOrNull() as? Map<*, *>
            save("notes.active", next?.get("id")?.toString().orEmpty())
            next?.get("template")?.toString()?.let { save("notes.template", it) }
        }
    }

    private fun editNotebookEntry(entryId: String, rawBody: String) {
        val clean = rawBody.trim()
        if (entryId.isEmpty() || clean.isEmpty()) return
        save("notes.entries", list("notes.entries").map { item ->
            val map = item as? Map<*, *> ?: return@map item
            if (map["id"] == entryId) map + ("body" to clean) else map
        })
    }

    private fun deleteNotebookEntry(entryId: String) {
        if (entryId.isEmpty()) return
        val entries = list("notes.entries")
        val targetNoteId = entries.filterIsInstance<Map<*, *>>().firstOrNull { it["id"] == entryId }?.get("noteId")?.toString()
        save("notes.entries", entries.filterNot { (it as? Map<*, *>)?.get("id") == entryId })
        if (!targetNoteId.isNullOrEmpty()) {
            save("notes.list", list("notes.list").map { item ->
                val map = item as? Map<*, *> ?: return@map item
                if (map["id"] == targetNoteId) {
                    val count = ((map["count"] as? Number)?.toInt() ?: 0) - 1
                    map + ("count" to count.coerceAtLeast(0))
                } else map
            })
        }
    }

    private fun moveNotebookEntry(entryId: String, delta: Int) {
        if (entryId.isEmpty() || delta == 0) return
        val all = list("notes.entries").toMutableList()
        val target = all.getOrNull(all.indexOfFirst { (it as? Map<*, *>)?.get("id") == entryId }) as? Map<*, *> ?: return
        val noteId = target["noteId"]
        val indicesInNote = all.indices.filter { (all[it] as? Map<*, *>)?.get("noteId") == noteId }
        val pos = indicesInNote.indexOfFirst { (all[it] as? Map<*, *>)?.get("id") == entryId }
        val nextPos = (pos + delta).coerceIn(0, (indicesInNote.size - 1).coerceAtLeast(0))
        if (pos < 0 || pos == nextPos) return
        val a = indicesInNote[pos]
        val b = indicesInNote[nextPos]
        val tmp = all[a]
        all[a] = all[b]
        all[b] = tmp
        save("notes.entries", all)
    }

    private fun createNotebook(rawTitle: String) {
        val existing = list("notes.list").filterIsInstance<Map<*, *>>()
        val title = rawTitle.trim().ifEmpty { "Çalışma Defteri ${existing.size + 1}" }
        val id = "nb-${existing.size + 1}"
        val template = text("notes.template").ifEmpty { "dot" }
        val notebook = mapOf("id" to id, "title" to title, "template" to template, "count" to 0)
        save("notes.list", listOf(notebook) + existing)
        save("notes.active", id)
        save("notes.template", template)
    }

    private fun setNotebookTemplate(raw: String) {
        val tpl = raw.trim().takeIf(::isValidPaperTemplateId) ?: return
        save("notes.template", tpl)
        val activeId = text("notes.active")
        if (activeId.isNotEmpty()) {
            save("notes.list", list("notes.list").map { item ->
                val map = item as? Map<*, *> ?: return@map item
                if (map["id"] == activeId) map + ("template" to tpl) else map
            })
        }
    }

    private fun appendNotebookEntry(kind: String, body: String, targetNotebookId: String? = null) {
        val clean = body.trim()
        if (clean.isEmpty()) return
        val targetId = targetNotebookId?.takeIf { it.isNotEmpty() } ?: ensureActiveNotebookId()
        val entry = mapOf(
            "id" to "entry-${list("notes.entries").size + 1}",
            "noteId" to targetId,
            "kind" to kind.ifEmpty { "text" },
            "body" to clean,
            "quote" to "",
            "bookId" to null,
            "bookTitle" to "",
            "page" to 0,
            "citation" to "",
            "ink" to emptyList<Any>(),
        )
        save("notes.entries", listOf(entry) + list("notes.entries"))
        bumpNotebookCount(targetId)
    }

    private fun appendNotebookSketch(payload: String) {
        val strokes = decodeStudyInk(payload)
        if (strokes.isEmpty()) return
        val targetId = ensureActiveNotebookId()
        val inkMaps = strokes.map(DemoStroke::inkFields)
        val entry = mapOf(
            "id" to "entry-${list("notes.entries").size + 1}",
            "noteId" to targetId,
            "kind" to "ink",
            "body" to "",
            "quote" to "",
            "bookId" to null,
            "bookTitle" to "",
            "page" to 0,
            "citation" to "",
            "ink" to inkMaps,
        )
        save("notes.entries", listOf(entry) + list("notes.entries"))
        bumpNotebookCount(targetId)
    }

    private fun bumpNotebookCount(notebookId: String) {
        save("notes.list", list("notes.list").map { item ->
            val map = item as? Map<*, *> ?: return@map item
            if (map["id"] == notebookId) {
                val count = (map["count"] as? Number)?.toInt() ?: 0
                map + ("count" to (count + 1))
            } else map
        })
    }

    private fun jumpToCitation(noteId: String, rawBookId: String, targetPage: Int, entryId: String) {
        val bookId = rawBookId.toIntOrNull() ?: return
        val noteTitle = list("notes.list").filterIsInstance<Map<*, *>>()
            .firstOrNull { it["id"] == noteId }?.get("title")?.toString().orEmpty()
        open(bookId)
        save("r.page", targetPage.coerceIn(1, state.document.pages))
        save("r.returnNote", mapOf("noteId" to noteId, "noteTitle" to noteTitle, "page" to targetPage, "entryId" to entryId))
    }

    private fun strokeKey(split: Boolean = false) = state.copy(fields = fields).inkKey(split)
    private fun undoKey(split: Boolean = false) = state.copy(fields = fields).undoKey(split)
    private fun redoKey(split: Boolean = false) = state.copy(fields = fields).redoKey(split)
    private fun value(path: String) = fields.valueAt(path)
    private fun text(path: String) = value(path)?.toString().orEmpty()
    private fun int(path: String) = (value(path) as? Number)?.toInt() ?: 0
    private fun flag(path: String) = value(path) == true
    private fun list(path: String): List<Any?> = value(path) as? List<*> ?: emptyList()
    private fun save(path: String, value: Any?) {
        // The book keeps its pen near once the pen was taken up in it.
        if (path == "r.pen.on" && value == true) fields = fields.updated(PEN_USED_BOOK.split('.'), int("r.book"))
        // Remember the tool that was in hand before this one, so the Pencil can switch back to it.
        if (path == "r.pen.tool") {
            val before = text("r.pen.tool")
            val after = value?.toString()
            if (!after.isNullOrEmpty() && after != before && before.isNotEmpty()) {
                fields = fields.updated(listOf("r", "pen", "previous"), before)
            }
        }
        fields = fields.updated(path.split('.'), value)
    }

    private fun parse(value: String): Any? = when (value) {
        "null" -> null
        "true" -> true
        "false" -> false
        else -> value.toIntOrNull() ?: value.toDoubleOrNull() ?: value
    }

    private companion object {
        val textFields = setOf(
            "q.text", "set.q", "r.find", "dev", "notes.query", "r.live.text", "r.notes.q",
            // The split ratio is a stop name ("50", "40", "30"), kept as text so both platforms'
            // preference stores hand back the same thing they were given.
            "r.splitRatio",
            // Profile text stays text even when it reads like a number, so a name or a title survives.
            "profile.name", "profile.bio", "profile.current", "profile.accent", "profile.photo",
            "profile.draft.name", "profile.draft.bio", "profile.draft.current", "profile.draft.accent",
            "profile.draft.photo", "profile.genre.input",
        )
        val ascendingSorts = setOf("title", "author", "series")
        val filterGroups = libraryFilterGroups
    }
}

private fun Map<String, Any?>.valueAt(path: String): Any? =
    path.split('.').fold(this as Any?) { node, key -> (node as? Map<*, *>)?.get(key) }

@Suppress("UNCHECKED_CAST")
private fun Map<String, Any?>.updated(path: List<String>, value: Any?): Map<String, Any?> {
    val key = path.first()
    return this + (key to if (path.size == 1) value else {
        ((get(key) as? Map<String, Any?>) ?: emptyMap()).updated(path.drop(1), value)
    })
}
