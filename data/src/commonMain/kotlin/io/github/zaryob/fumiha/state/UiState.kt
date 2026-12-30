package io.github.zaryob.fumiha.state

import io.github.zaryob.fumiha.data.isSampleBook
import io.github.zaryob.fumiha.engine.DocumentTimeline
import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.engine.encodeInkSamples
import io.github.zaryob.fumiha.engine.parseInkSamples
import kotlin.math.roundToInt

data class DemoBook(
    val id: Int,
    val t: String,
    val a: String,
    val f: String,
    val p: Int,
    val series: String,
    val sn: Int,
    val tags: List<String>,
    val mb: Double,
    val dir: String,
    val last: Int,
    val added: Int,
    val pages: Int,
    val fixed: Boolean,
    val filename: String = "",
    val favorite: Boolean = false,
    val folderIds: Set<String> = emptySet(),
    val openedAt: Long = -last.toLong(),
    val addedAt: Long = added.toLong(),
    val positionLabel: String = "",
    /** Whether its file is on another device: it is shown with what was synced of it, and cannot be opened here. */
    val elsewhere: Boolean = false,
) {
    /** The book the guided tour left here, which is not one of the reader's own. */
    val sample: Boolean get() = isSampleBook(filename)
}

data class DemoShelf(val n: String, val ids: List<Int>, val catalogId: Long? = null)
data class CatalogFolder(val id: String, val name: String, val parent: String?, val bookCount: Int)
data class CatalogSource(val uri: String, val name: String, val bookCount: Int)
data class ReaderResult(
    val id: String,
    val text: String,
    val page: Int,
    val style: String = "",
    val colorIndex: Int = -1,
    val chapter: String = "",
    val createdAt: Long = 0L,
    val note: String = "",
    val quote: String = "",
    /** The hand's own lines of the note, as a short picture in the list of notes. */
    val ink: List<Any?> = emptyList(),
)
enum class CatalogNoteKind { HIGHLIGHT, UNDERLINE, NOTEBOOK }
data class CatalogNoteResult(val id: String, val book: Int, val page: Int?, val quote: String, val note: String, val kind: CatalogNoteKind)
/**
 * Reading time for the statistics screen. [daysMillis] runs Monday to Sunday of this week; [booksMillis] is every
 * book's time ever, and the two other maps are each book's time today and this week.
 */
data class CatalogReadingStats(
    val todayMillis: Long,
    val daysMillis: List<Long>,
    val totalMillis: Long,
    val booksMillis: Map<Int, Long>,
    val todayBooksMillis: Map<Int, Long> = emptyMap(),
    val weekBooksMillis: Map<Int, Long> = emptyMap(),
)
data class CatalogView(
    val folders: List<CatalogFolder> = emptyList(),
    val shelves: List<DemoShelf> = emptyList(),
    val recent: List<DemoBook> = emptyList(),
    val sources: List<CatalogSource> = emptyList(),
    val loading: Boolean = false,
    val hasSources: Boolean = false,
    val appVersion: String = "",
    /**
     * Whether removing a book from the library deletes it here, rather than hiding it so it can be
     * brought back. The delete sheet asks in the words the platform's removal really does.
     */
    val removeDeletesBook: Boolean = false,
    /** Whether the settings' sleep timer is honoured here; where it is not, its row is not shown. */
    val supportsSleepTimer: Boolean = true,
    /** Whether the volume keys may turn pages here; Apple keeps them for the volume alone. */
    val supportsVolumeKeys: Boolean = true,
    /** Books synced from other devices whose file is not on this one. */
    val elsewhere: List<DemoBook> = emptyList(),
    /** Books read to the end that are not among the library's own, but are among those of the devices synced with. */
    val finishedElsewhere: Int = 0,
)
/** Minutes the screen may be left untouched before it sleeps; 0 is off. Settings and the reader offer the same ones. */
val screenSleepMinutes = listOf(0, 15, 30, 45, 60, 90)

/** The minutes a new install waits, and the ones offered when a time is first asked for. */
const val SCREEN_SLEEP_DEFAULT_MINUTES = 30

/** Whether a mark of the reader's own is shown each day: as chosen in the settings, else on a phone alone, and not on e-ink. */
fun UiState.showsDayHighlight(phone: Boolean, eInk: Boolean): Boolean = value("opt.dayHighlight") as? Boolean ?: (phone && !eInk)

/**
 * When the screen goes dark while a book is read, as the one choice a phone offers: "device" leaves
 * it to the device's own time, "always" keeps it on, and a number is the minutes the reader picked.
 * The time counts only while the screen is kept on, so with that off there is no time to name.
 */
fun UiState.screenStay(): String = when {
    !b("opt.awake", true) -> "device"
    i("opt.sleep", SCREEN_SLEEP_DEFAULT_MINUTES) <= 0 -> "always"
    else -> "${i("opt.sleep", SCREEN_SLEEP_DEFAULT_MINUTES)}"
}

/** The minutes the third choice stands for: the ones last picked, or the usual ones where none were. */
fun UiState.screenStayMinutes(): Int = i("opt.sleep", SCREEN_SLEEP_DEFAULT_MINUTES).takeIf { it > 0 } ?: SCREEN_SLEEP_DEFAULT_MINUTES


/**
 * An EPUB page has no fixed number: the same position starts other text at another font size,
 * margin or screen size. Its ink is saved on a sheet of the layout it was written in, numbered
 * `layout * EPUB_INK_LAYOUT_STRIDE + turn * EPUB_INK_TURN_STRIDE + position`, so it shows again
 * only on that layout.
 *
 * One position can take more than one screen, and each screen has its own sheet: the turn says
 * which screen of its chapter it is. Sheets written before screens were told apart have no turn (0).
 */
const val EPUB_INK_LAYOUT_STRIDE = 10_000_000
private const val EPUB_INK_LAYOUTS = 199
private const val EPUB_INK_TURN_STRIDE = 100_000
private const val EPUB_INK_TURNS = 97

/** The layout number an EPUB ink sheet is saved under, from a description of the layout. */
fun epubInkLayout(signature: String): Int = (signature.hashCode() and Int.MAX_VALUE) % EPUB_INK_LAYOUTS + 1

/**
 * The sheet of [position] on [layout]: the one of the [screen]th screen of its chapter, or with
 * null the one every screen of the position shared before screens were told apart.
 */
fun epubInkSheet(layout: Int, position: Int, screen: Int? = null): Int =
    layout * EPUB_INK_LAYOUT_STRIDE + (screen?.let { it.mod(EPUB_INK_TURNS) + 1 } ?: 0) * EPUB_INK_TURN_STRIDE +
        position.coerceIn(1, EPUB_INK_TURN_STRIDE - 1)

/** The screen of its chapter, from 0, an EPUB ink [sheet] was written on; null when the sheet does not say. */
fun epubInkScreen(sheet: Int): Int? =
    (kotlin.math.abs(sheet) % EPUB_INK_LAYOUT_STRIDE / EPUB_INK_TURN_STRIDE).takeIf { it in 1..EPUB_INK_TURNS }?.minus(1)

/** Where ink goes for the moment between a page turn and the page saying which screen it shows. */
fun epubInkWaitingSheet(layout: Int, position: Int): Int =
    layout * EPUB_INK_LAYOUT_STRIDE + (EPUB_INK_TURNS + 1) * EPUB_INK_TURN_STRIDE + position.coerceIn(1, EPUB_INK_TURN_STRIDE - 1)

/** Whether [sheet] is the one that stands in while a page has not said which screen it shows. */
fun isEpubInkWaitingSheet(sheet: Int): Boolean =
    kotlin.math.abs(sheet) % EPUB_INK_LAYOUT_STRIDE / EPUB_INK_TURN_STRIDE == EPUB_INK_TURNS + 1

/**
 * What a page shows before it has said which screen it is, as one joined list: the sheet its
 * position [shared], which is every screen's; the screen's own sheet as far as it can be told
 * ([guessed], null when it cannot); and last what is [written] meanwhile, which waits on the sheet
 * that stands in. So the handwriting is there with the page, and only the writing waits.
 */
fun epubInkBeforeAnswer(shared: List<Any?>, guessed: List<Any?>?, written: List<Any?>): List<Any?> =
    joinInkParts(listOfNotNull(shared, guessed, written))

/**
 * The same list back as the sheets it was joined of, each to be saved where it came from: the
 * shared, the guessed own (null when none was shown) and the waiting. A list without a mark was
 * cleared and written on anew: what was shown is gone, and all of it waits.
 */
fun epubInkAfterEdit(joined: List<Any?>, guessShown: Boolean): Triple<List<Any?>, List<Any?>?, List<Any?>> {
    val parts = splitInkParts(joined)
    return when {
        parts.size == 1 -> Triple(emptyList(), emptyList<Any?>().takeIf { guessShown }, parts[0])
        guessShown && parts.size >= 3 -> Triple(parts[0], parts[1], parts.drop(2).flatten())
        else -> Triple(parts[0], emptyList<Any?>().takeIf { guessShown }, parts.drop(1).flatten())
    }
}

/**
 * A list a page showed before it said which screen it is, as the sheet it turned out to write on
 * shows the same strokes: [step] is such a list, kept as a step to take back or bring again. What
 * was written meanwhile goes after the screen's [own] strokes, as it is saved there; with [own]
 * null the page could not say, and it goes after the shared ones. [joined] tells whether the sheet
 * shows the shared strokes with its own. A [guessed] sheet that was shown for another screen is no
 * longer in view, so a step that changed it has no list here, nor has one that changed the shared
 * strokes of a sheet that shows none: then the answer is null.
 */
fun epubInkStepAfterAnswer(
    step: List<Any?>, guessShown: Boolean, guessIsOwn: Boolean, guessed: List<Any?>, own: List<Any?>?, joined: Boolean,
): List<Any?>? {
    val (shared, guess, written) = epubInkAfterEdit(step, guessShown)
    if (guess != null && !guessIsOwn && !sameInk(guess, guessed)) return null
    if (own == null) return shared + written
    val screen = (if (guess != null && guessIsOwn) guess else own) + written
    return when {
        joined -> joinInkSheets(shared, screen)
        shared.isEmpty() -> screen
        else -> null
    }
}

/** The page, or the EPUB position, an ink sheet is shown under in lists and exports. */
fun inkSheetPage(sheet: Int): Int = kotlin.math.abs(sheet) % EPUB_INK_LAYOUT_STRIDE % EPUB_INK_TURN_STRIDE

/**
 * The screen of its chapter, counted from 0, an EPUB [sheet] belongs to when [layout] is the one it
 * was written on; -1 on any other layout, and for a sheet every screen of the position shared.
 */
fun inkSheetScreen(sheet: Int, layout: Int): Int {
    val own = kotlin.math.abs(sheet)
    if (own / EPUB_INK_LAYOUT_STRIDE != layout || isEpubInkWaitingSheet(own)) return -1
    return own % EPUB_INK_LAYOUT_STRIDE / EPUB_INK_TURN_STRIDE - 1
}

/**
 * The number an EPUB screen writes under while it shows its [own] sheet together with the one its
 * position shared: the own sheet's number with a minus sign. Nothing is saved under it. Its
 * strokes are the two sheets joined (see [io.github.zaryob.fumiha.ink.joinInkSheets]), kept apart
 * from the saved sheets so that lists and exports never meet a stroke twice.
 */
fun inkJoinedSheet(own: Int): Int = -own

/**
 * The sheet every screen of its position shared, for the screen whose [own] sheet this is: the
 * same layout and position with no turn. It is worked out from the number, so a joined sheet
 * always knows where its shared strokes are saved.
 */
fun epubInkSharedSheet(own: Int): Int = own / EPUB_INK_LAYOUT_STRIDE * EPUB_INK_LAYOUT_STRIDE + inkSheetPage(own)

/** Whether two saved lists hold the same strokes, however their numbers are written, standing by the same text. */
fun sameInk(one: List<Any?>, other: List<Any?>): Boolean =
    one == other || io.github.zaryob.fumiha.ink.parseInkFieldsList(one) == io.github.zaryob.fumiha.ink.parseInkFieldsList(other) &&
        one.filterIsInstance<Map<*, *>>().map(::inkAnchorFields) == other.filterIsInstance<Map<*, *>>().map(::inkAnchorFields)

/** The number of the book the pen was last taken up in. */
internal const val PEN_USED_BOOK = "r.penBook"

/** Where the strokes of [sheet] of [book] are kept while the book is open. */
fun inkPath(book: Int, sheet: Int): String = if (sheet < 0) "r.inkJoined.$book:${-sheet}" else "r.ink.$book:$sheet"

internal data class Fixture(
    val initial: Map<String, Any?>,
    val tours: List<Map<String, Any?>>,
    val books: List<DemoBook>,
    val shelves: List<DemoShelf>,
    val sampleDocument: DocumentTimeline?,
)

@ConsistentCopyVisibility
data class UiState internal constructor(
    internal val fields: Map<String, Any?>,
    internal val fixture: Fixture,
    val books: List<DemoBook>,
    val catalog: CatalogView? = null,
    private val openDocument: DocumentTimeline? = null,
) {
    fun value(path: String): Any? = path.split('.').fold(fields as Any?) { node, key ->
        (node as? Map<*, *>)?.get(key)
    }
    fun s(path: String, default: String = "") = value(path)?.toString() ?: default
    fun b(path: String, default: Boolean = false) = value(path) as? Boolean ?: default
    fun i(path: String, default: Int = 0) = (value(path) as? Number)?.toInt() ?: default
    /** A wall clock value, which an Int would cut down; the profile's save time is one. */
    fun l(path: String, default: Long = 0L) = (value(path) as? Number)?.toLong() ?: default
    fun n(path: String, default: Double = 0.0) = (value(path) as? Number)?.toDouble() ?: default
    fun list(path: String): List<Any?> = value(path) as? List<*> ?: emptyList()
    fun strings(path: String) = list(path).filterIsInstance<String>()
    fun ints(path: String) = list(path).filterIsInstance<Number>().map(Number::toInt)

    val shelves get() = catalog?.shelves ?: fixture.shelves
    val recent get() = catalog?.recent ?: books.filter { it.p in 1..99 }.sortedBy { it.last }.take(12)
    private val syncs get() = b("sync.connected") || b("sync.icloud.on")
    /** The books of other devices, while this one syncs with them. */
    val elsewhere: List<DemoBook> get() = if (syncs) catalog?.elsewhere.orEmpty() else emptyList()
    /** Those of them the reader wants in the library, among this device's own. */
    val elsewhereShown: List<DemoBook> get() = if (b("lib.elsewhereHidden")) emptyList() else elsewhere
    /** Whether the library has a book of the reader's own; the tour's sample book is not one. */
    val hasOwnBooks: Boolean get() = books.any { !it.sample }
    /** Books read to the end on whichever device, so that each of them counts alike. */
    val finishedBooks: Int get() = books.count { it.p == 100 && !it.sample } + if (syncs) catalog?.finishedElsewhere ?: 0 else 0
    val leftHand get() = s("hand") == "left"
    /** The open book runs from right to left, so the page after this one lies to the left. */
    val rightToLeft get() = b("r.rtl")
    /** Forward lies on the left: in a right-to-left book, and for the left hand, which has it there already. */
    val forwardOnLeft get() = rightToLeft && !leftHand
    /** The touch zones as the open book has them. */
    fun readerZones(): List<String> = strings("zones").let { if (forwardOnLeft) mirrorTouchZones(it) else it }
    val color get() = b("color")
    /** Marks are drawn in their colours, unless the screen shows only greys, where they are a light grey. */
    val markColors get() = color && !b("dev.mono")
    val document get() = openDocument ?: fixture.sampleDocument ?: emptyDocument

    fun withCatalog(books: List<DemoBook>, catalog: CatalogView) = copy(books = books, catalog = catalog).keepingShelfOf(this)
    fun withDocument(document: DocumentTimeline?) = copy(openDocument = document)
    fun reduce(action: String) = Reducer(this).dispatch(action).leavingReaderOf(this)
    fun update(vararg values: Pair<String, Any?>) = Reducer(this).update(values)

    /**
     * The sheet the page in view writes its ink on: the page number, or in an EPUB its position
     * on the layout it is read in (see [EPUB_INK_LAYOUT_STRIDE]).
     */
    fun inkSheet(): Int = if (b("r.epub")) {
        // The page a turn is bringing is drawn before the book says where it is: its sheet is
        // named ahead ("r.inkAhead"), so its handwriting comes with its text and not after it.
        // A sheet of another position is left from before a chapter turn and is not this page's.
        i("r.inkAhead").takeIf { it != 0 }
            ?: i("r.inkSheet").takeIf { it != 0 && inkSheetPage(it) == i("r.page") } ?: i("r.page")
    } else {
        i("r.page")
    }

    /**
     * The sheet a stroke aimed at [aimed] is written on now. An EPUB screen's sheet can change
     * under the pen while the page stays (the page says which screen it is, or saved ink arrives):
     * the stroke then goes to the sheet in view. Null when the page itself moved away.
     */
    fun inkSheetFor(aimed: Int): Int? {
        val current = inkSheet()
        if (current == aimed) return current
        val samePage = b("r.epub") && inkSheetPage(current) == inkSheetPage(aimed) &&
            kotlin.math.abs(current) / EPUB_INK_LAYOUT_STRIDE == kotlin.math.abs(aimed) / EPUB_INK_LAYOUT_STRIDE
        return current.takeIf { samePage }
    }

    /** Whether the page in view has any handwriting; the mark between two joined sheets is none. */
    fun hasInk(): Boolean = list(inkKey()).any { !isInkSheetBreak(it) }

    internal fun inkKey(split: Boolean = false) = if (split) {
        "r.splitInk.${i("r.book")}"
    } else {
        inkPath(i("r.book"), inkSheet())
    }

    fun undoKey(split: Boolean = false) = if (split) {
        "r.undoSplitInk.${i("r.book")}"
    } else {
        "r.undoInk.${i("r.book")}:${inkSheet()}"
    }

    fun redoKey(split: Boolean = false) = if (split) {
        "r.redoSplitInk.${i("r.book")}"
    } else {
        "r.redoInk.${i("r.book")}:${inkSheet()}"
    }

    fun canUndoInk(split: Boolean = false): Boolean = list(undoKey(split)).isNotEmpty()
    fun canRedoInk(split: Boolean = false): Boolean = list(redoKey(split)).isNotEmpty()
    fun canUndoPadInk(prefix: String): Boolean = list(if (prefix == "note") "r.tool.undo" else "r.live.undo").isNotEmpty()

    fun ink(split: Boolean = false) = inkStrokes(list(inkKey(split)))

    fun pageInk(page: Int) = inkStrokes(list(inkPath(i("r.book"), page)))

    private fun inkStrokes(strokes: List<Any?>) = strokes.mapNotNull { stroke ->
        (stroke as? Map<*, *>)?.let {
            DemoStroke(
                (it["w"] as? Number)?.toFloat() ?: 3f, it["c"].toString(), it["pts"].toString(),
                it["kind"] as? String ?: "", (it["pageWidth"] as? Number)?.toFloat() ?: 0f,
                (it["paperAspect"] as? Number)?.toFloat() ?: 0f,
                (it["dash"] as? String)?.takeIf { dash -> dash in shapeLineStyles }.orEmpty(),
                it["text"] as? String ?: "",
            )
        }
    }

    fun redoInk(split: Boolean = false): List<DemoStroke> {
        val raw = list(redoKey(split))
        val last = raw.lastOrNull()
        return if (last is List<*>) inkStrokes(last) else inkStrokes(raw)
    }

    /** The handwriting on the note card of a highlight. */
    fun noteCardInk() = padInk("r.tool.ink")
    fun liveNoteInk() = padInk("r.live.ink")
    private fun padInk(key: String) = flatNoteInk(list(key))

    fun penSlotCount(): Int = i("r.pen.slotCount", PEN_SLOT_DEFAULT).coerceIn(PEN_SLOT_MIN, PEN_SLOT_MAX)

    fun penPreset(index: Int): ReaderPenPreset {
        val prefix = "r.pen.presets.$index"
        val def = defaultPenPreset(index)
        val fallbackTool = if (index == 0) s("r.pen.tool").takeIf { it in readerPenTips } ?: def.tool else def.tool
        val fallbackColor = if (index == 0) s("r.pen.color", def.color).ifBlank { def.color } else def.color
        val fallbackWidth = if (index == 0) i("r.pen.w", def.width) else def.width
        return ReaderPenPreset(
            s("$prefix.tool").takeIf { it in readerPenTips } ?: fallbackTool,
            i("$prefix.w", fallbackWidth).coerceIn(1, 18),
            s("$prefix.color").ifBlank { fallbackColor },
        )
    }

    /** Whether the pen's bar is showing. It opens with the pen and stays until its own button closes it. */
    fun penExpanded(): Boolean = value("r.pen.expanded") != false
    /**
     * Whether the pen belongs to the open book: it is out, this is the book it was last taken up in,
     * or there is handwriting on any of its pages.
     */
    fun penUsedInBook(): Boolean {
        val book = i("r.book")
        fun written(key: String) = (value(key) as? Map<*, *>)?.any { (sheet, strokes) ->
            sheet.toString().startsWith("$book:") && (strokes as? List<*>)?.isNotEmpty() == true
        } == true
        return b("r.pen.on") || (value(PEN_USED_BOOK) as? Number)?.toInt() == book || written("r.ink") || written("r.inkJoined")
    }

    /**
     * Where the folded pen button rests, as fractions of the reading area. It always sits on a side
     * edge; until the reader drags it, it waits at the bottom on the writing hand's side.
     */
    fun fabX(): Double = (value("r.fab.x") as? Number)?.toDouble()?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0)
        ?: if (leftHand) 0.0 else 1.0
    fun fabY(): Double = (value("r.fab.y") as? Number)?.toDouble()?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0) ?: DEFAULT_FAB_Y
    fun fabSide(): String = if (fabX() >= .5) "right" else "left"
    /** The pen bar opens on the edge its folded button rests on, unless the reader pinned it to the top or bottom. */
    fun penDock(): String = s("r.pen.dock").takeIf { it in listOf("top", "bottom") } ?: fabSide()
    fun penSub(): String = s("r.pen.sub")

    /** Which settings panel is open beside the pen bar, or null when only the bar shows. */
    fun penPanel(): String? {
        val sub = penSub()
        val tool = s("r.pen.tool")
        return when {
            sub == "more" || sub == "dock" -> sub
            sub == "style" -> "style".takeIf { tool in readerPenTips }
            sub == "hide" -> null
            tool in penPanelTools -> tool
            else -> null
        }
    }
    /**
     * Whether something a touch on the page puts away is open: the shortcut bar, or a settings
     * panel beside the pen bar. The pen bar itself stays while the page is written on.
     */
    fun penToolsOpen(): Boolean = when {
        b("r.quickOpen") && !b("r.pen.on") -> b("r.quick")
        !b("r.pen.on") -> false
        else -> penPanel() != null
    }
    /** The tool in hand on a notebook's page, which takes shapes and fills beside the pens. */
    fun notebookTool(): String = s("r.pen.tool").takeIf { it in notebookShapeTools } ?: notePenTool()

    fun notePenTool(): String = s("r.pen.tool").takeIf { it in readerPenTips || it == "eraser" } ?: "pen"

    /** The physical eraser on the back of a pen always removes whole strokes. */
    fun eraseModeFor(tool: String): String = if (tool == "eraser") penEraseMode(s("r.pen.erase")) else "stroke"

    fun penShape(): String = s("r.pen.shape", "line").takeIf { it in penShapes } ?: "line"
    /** The line style shapes are drawn with: one of [shapeLineStyles]. */
    fun penDash(): String = s("r.pen.dash").takeIf { it in shapeLineStyles } ?: "solid"
    fun penPalmLock(): Boolean = b("r.pen.palm")
    fun penScribbleErase(): Boolean = b("r.pen.scribbleErase")
    fun penCircleHighlight(): Boolean = value("r.pen.circleHighlight") != false
    fun isNightMode(): Boolean = readingBackground() == "night"
    /**
     * The ground the book is read on. "device" is the app's own default: the sheet follows the
     * screen, dark on a phone in its dark appearance and light on one that is not.
     */
    fun readingBackground(): String = if (b("r.night")) "night" else when (val chosen = s("r.bg", READING_BACKGROUND_DEVICE)) {
        READING_BACKGROUND_DEVICE -> if (SystemAppearance.dark) "night" else "doc"
        else -> chosen.takeIf { it in readingBackgrounds } ?: "doc"
    }
    fun customTheme(slot: Int): CustomReadingTheme {
        val clean = slot.coerceIn(0, CUSTOM_THEME_COUNT - 1)
        val prefix = "r.customThemes.$clean"
        val defaultName = if (clean == 0) "Özel 1" else "Özel 2"
        val name = s("$prefix.name").ifBlank { defaultName }
        val saved = b("$prefix.saved")
        val raw = value("$prefix.values") as? Map<*, *>
        val values = raw?.entries?.mapNotNull { (k, v) -> (k as? String)?.let { it to v } }?.toMap().orEmpty()
        return CustomReadingTheme(clean, name, saved, values)
    }

    /** Returns the subset of `r.notes.selected` annotation IDs that pass the active Notes panel filters. */
    fun visibleSelectedNoteIds(): Set<String> {
        val rawSelected = strings("r.notes.selected").toSet()
        if (rawSelected.isEmpty()) return emptySet()
        val filter = noteFilter()
        return list("r.annotations").filterIsInstance<ReaderResult>().asSequence()
            .filter { item ->
                filter.passes(
                    text = item.text, about = "${item.chapter} ${item.page}", style = item.style.ifEmpty { "highlight" },
                    colorIndex = item.colorIndex, chapter = noteChapter(item.page), hasNote = item.note.isNotBlank(),
                )
            }
            .map(ReaderResult::id)
            .filter { it in rawSelected }
            .toSet()
    }
    fun readerTouchEnabled(): Boolean = b("r.touch") && !(b("r.pen.on") && penPalmLock())
    fun liveNoteOpen(): Boolean = b("r.live.open")

    /**
     * Whether the page turns are the keyboard's to give: the reader is showing, and no menu,
     * dialog or text field — the find box, the page box, a note's editor — is waiting for keys.
     */
    fun readerPageKeysFree(): Boolean {
        val tool = s("r.tool.mode")
        // The pen's width slider takes the page keys while it is open, as it always has.
        val stylePanel = b("r.pen.on") && penPanel() == "style"
        // A state saved before the drawing split was removed still names it; it is the notebook.
        val split = s("r.split").let { if (it == "ink") "text" else it }
        return s("screen") == "reader" && !b("r.menu") && !b("r.goto") && !b("r.live.open") &&
            !b("r.scrap.full") && !b("r.pdf.select") && !b("r.pen.textDraft.open") &&
            split != "text" && !stylePanel &&
            (tool.isEmpty() || tool == "selection" || tool == "annotation")
    }

    /** The notebook quotes pointing into the open book, in reading order; see [quotesIntoBook]. */
    fun bookQuotes(): List<BookQuote> = quotesIntoBook(i("r.book"), list("r.bookScrapQuotes"))
    fun noteTemplate(): String = s("notes.template", "dot")

    fun studyNotebooks(): List<StudyNotebookView> = notebooksAt("notes.list")

    /** Notebooks deleted lately, which can still be brought back, the last deleted first. */
    fun deletedNotebooks(): List<StudyNotebookView> = notebooksAt("notes.bin")

    private fun notebooksAt(path: String): List<StudyNotebookView> = list(path).mapNotNull { item ->
        (item as? Map<*, *>)?.let {
            StudyNotebookView(
                id = it["id"]?.toString().orEmpty(),
                title = it["title"]?.toString().orEmpty(),
                template = it["template"]?.toString()?.ifEmpty { "dot" } ?: "dot",
                count = (it["count"] as? Number)?.toInt() ?: 0,
                book = (it["book"] as? Number)?.toInt() ?: 0,
                bookTitle = it["bookTitle"]?.toString().orEmpty(),
                updatedAt = (it["updated"] as? Number)?.toLong() ?: 0L,
                cover = it["cover"]?.toString().orEmpty(),
                deletedAt = (it["deleted"] as? Number)?.toLong() ?: 0L,
                pages = (it["pages"] as? Number)?.toInt() ?: 0,
            )
        }?.takeIf { it.id.isNotEmpty() }
    }

    fun studyEntries(): List<StudyEntryView> = list("notes.entries").mapNotNull { item ->
        (item as? Map<*, *>)?.let {
            val parsedStrokes = (it["ink"] as? List<*>)?.mapNotNull { raw ->
                (raw as? Map<*, *>)?.let { stroke ->
                    val pts = stroke["pts"]?.toString().orEmpty()
                    if (pts.isBlank()) null else DemoStroke(
                        (stroke["w"] as? Number)?.toFloat() ?: 3f,
                        stroke["c"]?.toString() ?: "#1E1D1B",
                        pts,
                        paperAspect = (stroke["paperAspect"] as? Number)?.toFloat() ?: 0f,
                    )
                }
            }.orEmpty()
            StudyEntryView(
                id = it["id"]?.toString().orEmpty(),
                noteId = it["noteId"]?.toString().orEmpty(),
                kind = it["kind"]?.toString()?.ifEmpty { "text" } ?: "text",
                body = it["body"]?.toString().orEmpty(),
                quote = it["quote"]?.toString().orEmpty(),
                bookId = (it["bookId"] as? Number)?.toInt(),
                bookKey = it["bookKey"]?.toString(),
                bookTitle = it["bookTitle"]?.toString().orEmpty(),
                page = (it["page"] as? Number)?.toInt() ?: 0,
                citation = it["citation"]?.toString().orEmpty(),
                location = it["location"]?.toString().orEmpty(),
                hasInk = parsedStrokes.isNotEmpty(),
                inkStrokes = parsedStrokes,
            )
        }?.takeIf { it.id.isNotEmpty() }
    }

    fun libraryBooks(): List<DemoBook> {
        val shelf = (value("lib.shelf") as? Number)?.toInt()?.let(shelves::getOrNull)
        fun matches(group: String, value: String) = strings("lib.f.$group").let { it.isEmpty() || value in it }
        val candidates = when {
            s("lib.source") == "recent" && catalog != null -> catalog.recent
            // A book of another device is on no shelf or folder here, and nothing can be done to it by choosing it.
            s("lib.source", "all") == "all" && !b("lib.select") -> books + elsewhereShown
            else -> books
        }
        return candidates.filter { book ->
            val status = when (book.p) { 0 -> "new"; 100 -> "done"; else -> "reading" }
            (s("lib.source") != "folders" || s("lib.dir").let {
                it.isEmpty() || if (catalog == null) it == book.dir else it in book.folderIds
            }) &&
                (s("lib.source") != "shelves" || shelf == null || book.id in shelf.ids) &&
                (s("lib.source") != "favorites" || book.favorite) &&
                (!b("lib.favorites") || book.favorite) &&
                matches("status", status) && matches("fmt", book.f) && matches("series", book.series) &&
                matches("author", book.a) &&
                strings("lib.f.tag").let { it.isEmpty() || it.any(book.tags::contains) }
        }
    }
}


val liveReaderQuickTools = setOf("pen", "eraser", "touchx", "menu", "bm", "toc", "prev", "next", "zoomreset",
    "refresh", "tts", "backpos", "find", "fminus", "fplus", "prevch", "nextch", "progress", "look", "display",
    "refreshpanel", "notebook", "night")

val readingBackgrounds = setOf("device", "doc", "light", "sepia", "night")
/** The choice that lets the screen decide: dark where it is dark, light where it is not. */
const val READING_BACKGROUND_DEVICE = "device"
/**
 * Whether the screen is in its dark appearance now. The screens say so where they can read it,
 * and the reading ground asks here, since what a book is drawn on is read far from a composition.
 */
object SystemAppearance {
    var dark: Boolean = false
}
const val CUSTOM_THEME_COUNT = 2
data class CustomReadingTheme(val slot: Int, val name: String, val saved: Boolean, val values: Map<String, Any?>)
val customThemeSnapshotKeys = listOf(
    "r.f.size", "r.f.family", "r.f.weight", "r.f.line", "r.f.margin", "r.f.marginTop", "r.f.marginBottom",
    "r.a.align", "r.a.cols", "r.a.hyph", "r.a.indent", "r.a.para", "r.a.letter", "r.a.nopub",
    "r.bg", "r.night",
)

/** The pen button starts above the bottom corner, where the BOOX system's own floating button sits. */
const val DEFAULT_FAB_Y = 0.72

/** How many shortcuts the floating tool bar holds. */
const val QUICK_TOOL_LIMIT = 12

fun UiState.pdfSpread(): Boolean {
    val book = books.firstOrNull { it.id == i("r.book") }
    return catalog != null && book?.fixed == true && b("r.landscape") && b("r.pdf.spread") &&
        s("r.pdf.layout", "page") == "page" && s("r.pdf.zoom") == "fit" && i("r.pdf.grid", 1) == 1 &&
        s("r.split").isEmpty() && !b("r.pen.on") && !b("r.pdf.select")
}

/** How many books can stay open as reader tabs. */
const val READER_TAB_LIMIT = 5

/** The books kept open as reader tabs, in the order they are shown. */
fun UiState.readerTabs(): List<Int> = (value("r.tabs") as? List<*>).orEmpty().filterIsInstance<Number>().map(Number::toInt)

/** The books kept open, the one read last first. */
fun UiState.openBooks(): List<DemoBook> {
    val used = ints("r.tabsUsed")
    return readerTabs().sortedByDescending(used::indexOf).mapNotNull { id -> books.firstOrNull { it.id == id } }
}

/**
 * The books a phone's library has on the strip over its covers: all the open ones once there are
 * several. Otherwise the one open book while it is being read, or else the one read last. A finished
 * book is not one to go on with: it stays in the list of open books, and off the strip.
 */
fun UiState.stripBooks(): List<DemoBook> {
    val open = openBooks().filter { it.p < BOOK_FINISHED }
    if (open.size > 1) return open
    return listOfNotNull(open.singleOrNull()?.takeIf { one -> recent.any { it.id == one.id } } ?: recent.firstOrNull())
}

/**
 * Joins the tabs saved by an earlier run with the ones opened since, leaving out books that are gone.
 * Returns the tabs in display order and in order of use, most recent last.
 */
fun restoreReaderTabs(
    saved: List<Int>,
    savedUsed: List<Int>,
    current: List<Int>,
    currentUsed: List<Int>,
    known: Set<Int>,
): Pair<List<Int>, List<Int>> {
    val used = (savedUsed.filter { it !in currentUsed } + currentUsed).filter { it in known }.distinct()
    val all = (saved + current).filter { it in known }.distinct()
    val recency = all.filter { it !in used } + used
    val kept = recency.takeLast(READER_TAB_LIMIT).toSet()
    return all.filter { it in kept } to recency.filter { it in kept }
}

const val DAILY_GOAL_DEFAULT = 30
const val DAILY_GOAL_MIN = 5
const val DAILY_GOAL_MAX = 240
const val DAILY_GOAL_STEP = 5

fun initialCatalogState(): UiState {
    val defaults = mapOf(
        "screen" to "library",
        "color" to true,
        "hand" to "right",
        "lib" to mapOf("source" to "all", "view" to "cover", "sort" to "recent", "page" to 0),
        "opt" to mapOf(
            "autoScan" to false,
            "volKeys" to true,
            "exitConfirm" to false,
            "goal" to DAILY_GOAL_DEFAULT,
            "exp" to "pdf",
            "expFolder" to "ask",
            "expChapter" to true,
            "expTime" to true,
            "expPage" to true,
        ),
        "zp" to "classic",
        "zones" to touchZonePreset("classic", false),
        // The reader's own layout while a ready-made one is in use; empty until there is one.
        "ownZones" to emptyList<String>(),
        "profile" to mapOf(
            "name" to "", "bio" to "", "genres" to emptyList<String>(), "current" to "",
            "accent" to PROFILE_ACCENT_DEFAULT, "photo" to "", "photoRev" to 0,
            "edit" to false,
            "genre" to mapOf("input" to ""),
            "draft" to mapOf(
                "name" to "", "bio" to "", "current" to "",
                "accent" to PROFILE_ACCENT_DEFAULT, "genres" to emptyList<String>(),
                "photo" to "", "photoRev" to 0,
            ),
        ),
        "notes" to mapOf(
            "active" to "",
            "template" to "dot",
            "query" to "",
            "list" to emptyList<Any>(),
            "entries" to emptyList<Any>(),
        ),
        "r" to mapOf(
            "page" to 1, "prev" to 1, "toc" to "toc", "touch" to true,
            "gest" to true, "status" to true, "scope" to "all", "theme" to "Varsayılan",
            "night" to false, "bg" to "doc", "exitConfirm" to false,
            "notes" to mapOf(
                "q" to "", "type" to "all", "color" to -2, "chapter" to "all",
                "select" to false, "selected" to emptyList<String>(), "confirmDelete" to false,
            ),
            "qb" to listOf("pen", "eraser", "touchx", "menu", "toc", "notebook", "bm", "prev", "next", "tts"),
            "quick" to true, "quickOpen" to false, "splitStyle" to "h",
            "f" to mapOf(
                "size" to 19, "family" to "serif", "line" to 1.55, "margin" to 56, "weight" to 400,
                "marginTop" to PAGE_MARGIN_LEGACY_EDGE.toInt(),
                "marginBottom" to PAGE_MARGIN_LEGACY_EDGE.toInt(),
            ),
            "a" to mapOf("align" to "auto"),
            "pdf" to mapOf("zoom" to "fit", "manual" to 100, "grid" to 1),
            "pen" to mapOf("on" to false, "tool" to "pen", "shape" to "line", "w" to 3, "color" to "#1E1D1B", "expanded" to true, "palm" to false, "scribbleErase" to false, "circleHighlight" to true, "sub" to null),
            "live" to mapOf("open" to false, "mode" to "text", "quote" to "", "text" to "", "page" to 1, "ink" to emptyList<Any>()),
        ),
    )
    return UiState(defaults, Fixture(defaults, emptyList(), emptyList(), emptyList(), null), emptyList(), CatalogView(loading = true))
}

interface PrototypeRepository {
    val tourCount: Int
    fun initial(): UiState
    fun tour(number: Int): UiState
    fun dispatch(state: UiState, action: String): UiState
}

private val emptyDocument = DocumentTimeline(1, emptyList(), emptyList())

const val READER_INK_WIDTH = io.github.zaryob.fumiha.ink.READER_INK_WIDTH
const val READER_INK_HEIGHT = io.github.zaryob.fumiha.ink.READER_INK_HEIGHT

fun inkMarkGroups(strokes: List<DemoStroke>): List<List<Int>> = io.github.zaryob.fumiha.ink.inkMarkGroups(strokes)
fun encodeInkFieldsList(strokes: List<DemoStroke>): List<Map<String, Any>> = io.github.zaryob.fumiha.ink.encodeInkFieldsList(strokes)
fun inkMultipliesOntoPage(kind: String): Boolean = io.github.zaryob.fumiha.ink.inkMultipliesOntoPage(kind)
fun inkStrokeOpacity(kind: String, width: Float): Float = io.github.zaryob.fumiha.ink.inkStrokeOpacity(kind, width)
fun decodeStudyInk(raw: String): List<DemoStroke> = io.github.zaryob.fumiha.ink.decodeStudyInk(raw)
fun shapeDashIntervals(style: String, width: Float): FloatArray? = io.github.zaryob.fumiha.ink.shapeDashIntervals(style, width)
