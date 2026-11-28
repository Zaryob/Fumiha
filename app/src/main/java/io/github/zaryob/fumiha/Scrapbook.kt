package io.github.zaryob.fumiha

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** A notebook page is laid out on a fixed sheet, so a composition survives rotation unchanged. */
internal const val SCRAP_WIDTH = 1000f
internal const val SCRAP_HEIGHT = 1333f
private const val SCRAP_MARGIN = 60f
private const val SCRAP_GAP = 28f
private const val SCRAP_UNDO_STEPS = 30

/**
 * Something placed on a page: a quote copied from a book, which keeps where it came from, or a box
 * of typed text. Position and width are in sheet units; the height is what the page last measured.
 */
internal data class ScrapItem(
    val id: String,
    val kind: String,
    val x: Float,
    val y: Float,
    val w: Float,
    val text: String,
    val h: Float = 0f,
    val bookKey: String = "",
    val bookTitle: String = "",
    val page: Int = 0,
    val location: String = "",
) {
    val isQuote get() = kind == "quote"
    val bottom get() = y + max(h, 40f)
    fun contains(px: Float, py: Float) = px in x..(x + w) && py in y..bottom
}

internal data class ScrapStroke(val id: String, val width: Float, val color: String, val points: List<Pair<Float, Float>>) {
    val left get() = points.minOf { it.first }
    val top get() = points.minOf { it.second }
    val right get() = points.maxOf { it.first }
    val bottom get() = points.maxOf { it.second }
    fun near(px: Float, py: Float, slop: Float) =
        px in (left - slop)..(right + slop) && py in (top - slop)..(bottom + slop) &&
            points.any { (x, y) -> (x - px) * (x - px) + (y - py) * (y - py) <= slop * slop * 4 }
}

internal data class ScrapPage(val items: List<ScrapItem> = emptyList(), val strokes: List<ScrapStroke> = emptyList()) {
    val isEmpty get() = items.isEmpty() && strokes.isEmpty()

    fun itemAt(x: Float, y: Float): ScrapItem? = items.lastOrNull { it.contains(x, y) }
    fun strokeAt(x: Float, y: Float): ScrapStroke? = strokes.lastOrNull { it.near(x, y, 14f) }

    /** Everything that lies wholly inside the rectangle, for a rubber-band selection. */
    fun idsInside(left: Float, top: Float, right: Float, bottom: Float): Set<String> =
        items.filter { it.x >= left && it.y >= top && it.x + it.w <= right && it.bottom <= bottom }.map { it.id }.toSet() +
            strokes.filter { it.left >= left && it.top >= top && it.right <= right && it.bottom <= bottom }.map { it.id }

    fun moved(ids: Set<String>, dx: Float, dy: Float): ScrapPage = copy(
        items = items.map { item ->
            if (item.id !in ids) item else item.copy(
                x = (item.x + dx).coerceIn(0f, SCRAP_WIDTH - item.w),
                y = (item.y + dy).coerceIn(0f, SCRAP_HEIGHT - 40f),
            )
        },
        strokes = strokes.map { stroke ->
            if (stroke.id !in ids) stroke else stroke.copy(points = stroke.points.map { (x, y) -> x + dx to y + dy })
        },
    )

    fun without(ids: Set<String>): ScrapPage =
        copy(items = items.filterNot { it.id in ids }, strokes = strokes.filterNot { it.id in ids })

    /** An item dropped at a point, kept inside the sheet. */
    fun placed(item: ScrapItem, x: Float, y: Float): ScrapPage = copy(
        items = items + item.copy(
            x = x.coerceIn(0f, SCRAP_WIDTH - item.w),
            y = y.coerceIn(0f, SCRAP_HEIGHT - 40f),
        ),
    )

    /**
     * The first free spot for an item of this size, scanning down the left margin: where
     * "place here" puts a quote when the page is not touched. Null when the page is full.
     */
    fun firstFreeSpot(width: Float, height: Float): Pair<Float, Float>? {
        var y = SCRAP_MARGIN
        while (y + height <= SCRAP_HEIGHT - SCRAP_MARGIN) {
            val blocker = items.filter { it.x < SCRAP_MARGIN + width && it.x + it.w > SCRAP_MARGIN && it.y < y + height && it.bottom > y }
                .maxOfOrNull { it.bottom }
            val ink = strokes.filter { it.left < SCRAP_MARGIN + width && it.right > SCRAP_MARGIN && it.top < y + height && it.bottom > y }
                .maxOfOrNull { it.bottom }
            val next = listOfNotNull(blocker, ink).maxOrNull() ?: return SCRAP_MARGIN to y
            y = next + SCRAP_GAP
        }
        return null
    }
}

/** A rough height for text that has not been laid out yet, in sheet units. */
internal fun estimateScrapHeight(text: String, width: Float, quote: Boolean): Float {
    val perLine = max(8f, width / 17f)
    val lines = text.split('\n').sumOf { ceil(max(1, it.length) / perLine).toInt() }
    return 44f + lines * 44f + if (quote) 64f else 0f
}

/** Lays a notebook's older list of text and quote entries out on pages, top to bottom. */
internal fun pagesFromEntries(entries: List<ScrapItem>): List<ScrapPage> {
    val pages = mutableListOf(ScrapPage())
    var y = SCRAP_MARGIN
    for (entry in entries) {
        val height = estimateScrapHeight(entry.text, entry.w, entry.isQuote)
        if (y + height > SCRAP_HEIGHT - SCRAP_MARGIN && !pages.last().isEmpty) {
            pages += ScrapPage()
            y = SCRAP_MARGIN
        }
        pages[pages.lastIndex] = pages.last().copy(items = pages.last().items + entry.copy(x = SCRAP_MARGIN, y = y, h = height))
        y += height + SCRAP_GAP
    }
    return pages
}

internal fun ScrapPage.encode(): String = JSONObject().apply {
    put("items", JSONArray(items.map { item ->
        JSONObject().put("id", item.id).put("kind", item.kind).put("x", item.x.toDouble()).put("y", item.y.toDouble())
            .put("w", item.w.toDouble()).put("h", item.h.toDouble()).put("text", item.text).put("bookKey", item.bookKey)
            .put("bookTitle", item.bookTitle).put("page", item.page).put("location", item.location)
    }))
    put("strokes", JSONArray(strokes.map { stroke ->
        JSONObject().put("id", stroke.id).put("w", stroke.width.toDouble()).put("c", stroke.color)
            .put("pts", stroke.points.joinToString(" ") { (x, y) -> "${(x * 10).toInt() / 10f},${(y * 10).toInt() / 10f}" })
    }))
}.toString()

internal fun decodeScrapPage(raw: String): ScrapPage = runCatching {
    val json = JSONObject(raw)
    val items = json.optJSONArray("items")
    val strokes = json.optJSONArray("strokes")
    ScrapPage(
        items = List(items?.length() ?: 0) { index ->
            val item = checkNotNull(items).getJSONObject(index)
            ScrapItem(
                id = item.getString("id"), kind = item.optString("kind", "text"),
                x = item.optDouble("x", 0.0).toFloat(), y = item.optDouble("y", 0.0).toFloat(),
                w = item.optDouble("w", 400.0).toFloat(), text = item.optString("text"),
                h = item.optDouble("h", 0.0).toFloat(), bookKey = item.optString("bookKey"),
                bookTitle = item.optString("bookTitle"), page = item.optInt("page"), location = item.optString("location"),
            )
        },
        strokes = List(strokes?.length() ?: 0) { index ->
            val stroke = checkNotNull(strokes).getJSONObject(index)
            ScrapStroke(
                id = stroke.getString("id"), width = stroke.optDouble("w", 3.0).toFloat(), color = stroke.optString("c", "#1E1D1B"),
                points = stroke.optString("pts").split(' ').mapNotNull { point ->
                    val x = point.substringBefore(',').toFloatOrNull()
                    val y = point.substringAfter(',', "").toFloatOrNull()
                    if (x != null && y != null) x to y else null
                },
            )
        }.filter { it.points.isNotEmpty() },
    )
}.getOrDefault(ScrapPage())

/**
 * The open notebook's pages and what is being done to them. Every edit goes through [edit], which
 * keeps the step for undo and saves the page shortly after; nothing has to be saved by hand.
 */
internal class ScrapbookController(
    private val scope: CoroutineScope,
    private val loadPages: suspend (String) -> List<Pair<Int, String>>,
    private val loadLegacy: suspend (String) -> List<ScrapItem>,
    private val savePage: suspend (String, Int, String) -> Unit,
) {
    var notebookId by mutableStateOf("")
        private set
    val pages = mutableStateListOf<ScrapPage>()
    var pageIndex by mutableStateOf(0)
        private set
    var mode by mutableStateOf("select")
    var selection by mutableStateOf(emptySet<String>())
    /** A quote taken from the book that is waiting for a place on the page. */
    var pending by mutableStateOf<ScrapItem?>(null)
    var editing by mutableStateOf<String?>(null)
    var loaded by mutableStateOf(false)
        private set
    var canUndo by mutableStateOf(false)
        private set

    private val history = ArrayDeque<Pair<Int, ScrapPage>>()
    private val lastPage = mutableMapOf<String, Int>()
    private val dirty = mutableSetOf<Int>()
    private var saving: Job? = null
    private var loading: Job? = null
    private var nextId = 0L

    val page: ScrapPage get() = pages.getOrNull(pageIndex) ?: ScrapPage()

    fun newId(prefix: String) = "$prefix-${System.currentTimeMillis().toString(36)}-${nextId++}"

    fun open(id: String) {
        if (id.isEmpty() || id == notebookId) return
        flush()
        loading?.cancel()
        notebookId = id
        loaded = false
        pages.clear()
        history.clear()
        canUndo = false
        selection = emptySet()
        editing = null
        loading = scope.launch {
            val stored = loadPages(id)
            val restored = if (stored.isNotEmpty()) {
                List(stored.maxOf { it.first } + 1) { index -> stored.firstOrNull { it.first == index }?.second?.let(::decodeScrapPage) ?: ScrapPage() }
            } else {
                pagesFromEntries(loadLegacy(id)).also { migrated ->
                    migrated.forEachIndexed { index, page -> if (!page.isEmpty) savePage(id, index, page.encode()) }
                }
            }
            if (notebookId != id) return@launch
            pages.addAll(restored.ifEmpty { listOf(ScrapPage()) })
            pageIndex = (lastPage[id] ?: 0).coerceIn(0, pages.lastIndex)
            loaded = true
        }
    }

    /** Forgets the open notebook, for example after it is deleted. */
    fun close() {
        flush()
        notebookId = ""
        pages.clear()
        loaded = false
    }

    fun goTo(index: Int) {
        if (index !in pages.indices) return
        pageIndex = index
        lastPage[notebookId] = index
        selection = emptySet()
        editing = null
    }

    fun addPage() {
        if (!loaded) return
        pages += ScrapPage()
        goTo(pages.lastIndex)
        markDirty(pageIndex)
    }

    fun edit(remember: Boolean = true, transform: (ScrapPage) -> ScrapPage) {
        if (!loaded || pageIndex !in pages.indices) return
        val before = pages[pageIndex]
        val after = transform(before)
        if (after == before) return
        if (remember) remember(before)
        pages[pageIndex] = after
        markDirty(pageIndex)
    }

    /** Keeps the page as it is now as one undo step, for an edit that then changes it many times. */
    fun checkpoint() {
        if (loaded && pageIndex in pages.indices) remember(pages[pageIndex])
    }

    private fun remember(before: ScrapPage) {
        history.addLast(pageIndex to before)
        while (history.size > SCRAP_UNDO_STEPS) history.removeFirst()
        canUndo = true
    }

    fun undo() {
        val (index, before) = history.removeLastOrNull() ?: return
        canUndo = history.isNotEmpty()
        if (index !in pages.indices) return
        pages[index] = before
        goTo(index)
        markDirty(index)
    }

    /** Puts the waiting quote at a point on the page, with its top-left corner there. */
    fun place(x: Float, y: Float) {
        val item = pending ?: return
        pending = null
        edit { it.placed(item, x, y) }
        selection = setOf(item.id)
        mode = "select"
    }

    /** Puts the waiting quote in the first free spot, on a new page if this one is full. */
    fun placeAuto() {
        val item = pending ?: return
        val height = estimateScrapHeight(item.text, item.w, item.isQuote)
        val spot = page.firstFreeSpot(item.w, height)
        if (spot == null) {
            pages += ScrapPage()
            goTo(pages.lastIndex)
            place(SCRAP_MARGIN, SCRAP_MARGIN)
        } else place(spot.first, spot.second)
    }

    fun addText(x: Float, y: Float): String {
        val id = newId("t")
        val width = min(520f, SCRAP_WIDTH - x.coerceIn(0f, SCRAP_WIDTH - 200f))
        edit { it.placed(ScrapItem(id, "text", 0f, 0f, max(200f, width), ""), x, y) }
        editing = id
        return id
    }

    /** Ends typing in a box; a box left empty is taken off the page again. */
    fun finishEditing() {
        val id = editing ?: return
        editing = null
        if (page.items.firstOrNull { it.id == id }?.text.isNullOrBlank()) edit(remember = false) { it.without(setOf(id)) }
    }

    fun deleteSelection() {
        val ids = selection
        if (ids.isEmpty()) return
        edit { it.without(ids) }
        selection = emptySet()
    }

    private fun markDirty(index: Int) {
        dirty += index
        saving?.cancel()
        saving = scope.launch {
            delay(400)
            val (id, snapshot) = takeDirty()
            for ((page, payload) in snapshot) savePage(id, page, payload)
        }
    }

    /** Saves what is waiting right away, before the notebook or the screen goes away. */
    fun flush() {
        saving?.cancel()
        val (id, snapshot) = takeDirty()
        if (snapshot.isNotEmpty()) scope.launch { for ((page, payload) in snapshot) savePage(id, page, payload) }
    }

    /** The pages still to be written, read now so a later change of notebook cannot misfile them. */
    private fun takeDirty(): Pair<String, List<Pair<Int, String>>> {
        val snapshot = dirty.toList().mapNotNull { index -> pages.getOrNull(index)?.let { index to it.encode() } }
        dirty.clear()
        return notebookId to snapshot
    }
}
