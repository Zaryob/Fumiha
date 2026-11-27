package io.github.zaryob.fumiha.prototype.data

import android.content.Context
import io.github.zaryob.fumiha.engine.DocumentChapter
import io.github.zaryob.fumiha.engine.DocumentTimeline
import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.engine.encodeInkSamples
import io.github.zaryob.fumiha.engine.parseInkSamples
import org.json.JSONArray
import org.json.JSONObject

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
)

data class DemoShelf(val n: String, val ids: List<Int>, val catalogId: Long? = null)
data class CatalogFolder(val id: String, val name: String, val parent: String?, val bookCount: Int)
data class ReaderResult(val id: String, val text: String, val page: Int)
enum class CatalogNoteKind { HIGHLIGHT, UNDERLINE, NOTEBOOK }
data class CatalogNoteResult(val id: String, val book: Int, val page: Int?, val quote: String, val note: String, val kind: CatalogNoteKind)
data class CatalogReadingStats(val todayMillis: Long, val daysMillis: List<Long>, val totalMillis: Long, val booksMillis: Map<Int, Long>)
data class InkProjection(val left: Float, val top: Float, val width: Float, val height: Float)
data class CatalogView(
    val folders: List<CatalogFolder> = emptyList(),
    val shelves: List<DemoShelf> = emptyList(),
    val recent: List<DemoBook> = emptyList(),
    val loading: Boolean = false,
    val hasSources: Boolean = false,
    val appVersion: String = "",
)
data class DemoStroke(val w: Float, val c: String, val pts: String, val paperAspect: Float = 0f, val kind: String = "")
fun inkStrokeOpacity(kind: String, width: Float): Float = when {
    kind == "marker" || (kind.isEmpty() && width >= 10f) -> 0.32f
    kind == "pencil" -> 0.74f
    kind == "charcoal" -> 0.82f
    else -> 1f
}

val readerPenTips = listOf("pen", "brush", "ballpoint", "pencil", "marker", "charcoal")
val readerPenPresetKeys = (0..2).flatMap { index -> listOf("tool", "w", "color").map { "r.pen.presets.$index.$it" } }
data class ReaderPenPreset(val tool: String, val width: Int, val color: String)

const val READER_INK_WIDTH = 1000
const val READER_INK_HEIGHT = 1333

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
    fun n(path: String, default: Double = 0.0) = (value(path) as? Number)?.toDouble() ?: default
    fun list(path: String): List<Any?> = value(path) as? List<*> ?: emptyList()
    fun strings(path: String) = list(path).filterIsInstance<String>()
    fun ints(path: String) = list(path).filterIsInstance<Number>().map(Number::toInt)

    val shelves get() = catalog?.shelves ?: fixture.shelves
    val recent get() = catalog?.recent ?: books.filter { it.p in 1..99 }.sortedBy { it.last }.take(12)
    val leftHand get() = s("hand") == "left"
    val color get() = b("color")
    val document get() = openDocument ?: fixture.sampleDocument ?: emptyDocument

    fun withCatalog(books: List<DemoBook>, catalog: CatalogView) = copy(books = books, catalog = catalog)
    fun withDocument(document: DocumentTimeline?) = copy(openDocument = document)
    fun reduce(action: String) = Reducer(this).dispatch(action)
    fun update(vararg values: Pair<String, Any?>) = Reducer(this).update(values)

    internal fun inkKey(split: Boolean = false) = if (split) {
        "r.splitInk.${i("r.book")}"
    } else {
        "r.ink.${i("r.book")}:${i("r.page")}"
    }

    fun redoKey(split: Boolean = false) = if (split) {
        "r.redoSplitInk.${i("r.book")}"
    } else {
        "r.redoInk.${i("r.book")}:${i("r.page")}"
    }

    fun ink(split: Boolean = false) = list(inkKey(split)).mapNotNull { stroke ->
        (stroke as? Map<*, *>)?.let {
            DemoStroke(
                (it["w"] as? Number)?.toFloat() ?: 3f, it["c"].toString(), it["pts"].toString(),
                paperAspect = (it["paperAspect"] as? Number)?.toFloat() ?: 0f,
                kind = it["kind"] as? String ?: "",
            )
        }
    }

    fun redoInk(split: Boolean = false) = list(redoKey(split)).mapNotNull { stroke ->
        (stroke as? Map<*, *>)?.let {
            DemoStroke(
                (it["w"] as? Number)?.toFloat() ?: 3f, it["c"].toString(), it["pts"].toString(),
                paperAspect = (it["paperAspect"] as? Number)?.toFloat() ?: 0f,
                kind = it["kind"] as? String ?: "",
            )
        }
    }

    fun liveNoteInk() = list("r.live.ink").mapNotNull { stroke ->
        (stroke as? Map<*, *>)?.let {
            DemoStroke(
                (it["w"] as? Number)?.toFloat() ?: 3f, it["c"].toString(), it["pts"].toString(),
                paperAspect = (it["paperAspect"] as? Number)?.toFloat() ?: 0f,
            )
        }
    }

    fun penPreset(index: Int): ReaderPenPreset {
        val prefix = "r.pen.presets.$index"
        val fallbackTool = if (index == 0) s("r.pen.tool").takeIf { it in readerPenTips } ?: "pen" else "marker"
        val fallbackColor = when (index) {
            1 -> "#D4A017"
            2 -> "#2E5E8E"
            else -> s("r.pen.color", "#1E1D1B")
        }
        return ReaderPenPreset(
            s("$prefix.tool").takeIf { it in readerPenTips } ?: fallbackTool,
            i("$prefix.w", if (index == 0) i("r.pen.w", 3) else 3).coerceIn(1, 18),
            s("$prefix.color").ifBlank { fallbackColor },
        )
    }

    fun penExpanded(): Boolean = value("r.pen.expanded") != false
    fun penDock(): String = s("r.pen.dock", "bottom")
    fun penSub(): String = s("r.pen.sub")
    fun penShape(): String = s("r.pen.shape", "line")
    fun penPalmLock(): Boolean = b("r.pen.palm")
    fun readerTouchEnabled(): Boolean = b("r.touch") && !(b("r.pen.on") && penPalmLock())
    fun liveNoteOpen(): Boolean = b("r.live.open")
    fun noteTemplate(): String = s("notes.template", "dot")

    fun studyNotebooks(): List<StudyNotebookView> = list("notes.list").mapNotNull { item ->
        (item as? Map<*, *>)?.let {
            StudyNotebookView(
                id = it["id"]?.toString().orEmpty(),
                title = it["title"]?.toString().orEmpty(),
                template = it["template"]?.toString()?.ifEmpty { "dot" } ?: "dot",
                count = (it["count"] as? Number)?.toInt() ?: 0,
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
        val candidates = if (s("lib.source") == "recent" && catalog != null) catalog.recent else books
        return candidates.filter { book ->
            val status = when (book.p) { 0 -> "new"; 100 -> "done"; else -> "reading" }
            (s("lib.source") != "folders" || s("lib.dir").let {
                it.isEmpty() || if (catalog == null) it == book.dir else it in book.folderIds
            }) &&
                (s("lib.source") != "shelves" || shelf == null || book.id in shelf.ids) &&
                (!b("lib.favorites") || book.favorite) &&
                matches("status", status) && matches("fmt", book.f) && matches("series", book.series) &&
                matches("author", book.a) &&
                strings("lib.f.tag").let { it.isEmpty() || it.any(book.tags::contains) }
        }
    }
}

data class StudyNotebookView(
    val id: String,
    val title: String,
    val template: String,
    val count: Int,
)

data class StudyEntryView(
    val id: String,
    val noteId: String,
    val kind: String,
    val body: String,
    val quote: String,
    val bookId: Int?,
    val bookKey: String?,
    val bookTitle: String,
    val page: Int,
    val citation: String,
    val location: String = "",
    val hasInk: Boolean = false,
    val inkStrokes: List<DemoStroke> = emptyList(),
)

fun parseStrokePoints(pts: String): List<Pair<Float, Float>> = pts.trim().split(' ').mapNotNull { raw ->
    val p = raw.split(',')
    val x = p.getOrNull(0)?.toFloatOrNull()
    val y = p.getOrNull(1)?.toFloatOrNull()
    if (x != null && y != null) x to y else null
}

fun encodeStudyInk(strokes: List<DemoStroke>): String =
    strokes.filter { it.pts.isNotBlank() }.joinToString(";") { stroke ->
        val cleanColor = stroke.c.replace('|', ' ').replace(';', ' ').ifBlank { "#1E1D1B" }
        val cleanPts = stroke.pts.replace('|', ' ').replace(';', ' ').trim()
        "${stroke.w}|$cleanColor|$cleanPts"
    }

fun decodeStudyInk(raw: String): List<DemoStroke> = raw.split(';').mapNotNull { token ->
    val parts = token.split('|')
    if (parts.size < 3) return@mapNotNull null
    val w = parts[0].toFloatOrNull()?.takeIf { it.isFinite() && it > 0f } ?: 3f
    val c = parts[1].ifBlank { "#1E1D1B" }
    val pts = parts.drop(2).joinToString(" ").trim()
    if (pts.isBlank()) null else DemoStroke(w = w, c = c, pts = pts)
}

fun boundingBoxOfPoints(points: List<Pair<Float, Float>>): List<Float>? {
    if (points.isEmpty()) return null
    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    for ((x, y) in points) {
        if (x < minX) minX = x
        if (y < minY) minY = y
        if (x > maxX) maxX = x
        if (y > maxY) maxY = y
    }
    return listOf(minX, minY, maxX, maxY)
}

fun findErasedStrokeIndices(
    strokes: List<DemoStroke>,
    eraserPoints: List<Pair<Float, Float>>,
    radius: Float,
): Set<Int> {
    if (strokes.isEmpty() || eraserPoints.isEmpty()) return emptySet()
    fun pointNearSegment(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float, maxDistSq: Float): Boolean {
        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        val t = if (lenSq == 0f) 0f else (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0f, 1f)
        val cx = ax + t * dx
        val cy = ay + t * dy
        val rx = px - cx
        val ry = py - cy
        return rx * rx + ry * ry <= maxDistSq
    }
    val hit = linkedSetOf<Int>()
    strokes.forEachIndexed { index, stroke ->
        val pts = parseStrokePoints(stroke.pts)
        if (pts.isEmpty()) return@forEachIndexed
        val maxD = radius + stroke.w / 2f
        val maxDSq = maxD * maxD
        val intersects = eraserPoints.any { (ex, ey) ->
            if (pts.size == 1) {
                val rx = ex - pts[0].first
                val ry = ey - pts[0].second
                rx * rx + ry * ry <= maxDSq
            } else {
                pts.zipWithNext().any { (a, b) ->
                    pointNearSegment(ex, ey, a.first, a.second, b.first, b.second, maxDSq)
                }
            }
        }
        if (intersects) hit.add(index)
    }
    return hit
}

fun buildShapeStrokePoints(
    shape: String,
    start: Pair<Float, Float>,
    end: Pair<Float, Float>,
): List<Pair<Float, Float>> {
    val (x1, y1) = start
    val (x2, y2) = end
    return when (shape) {
        "rect" -> listOf(x1 to y1, x2 to y1, x2 to y2, x1 to y2, x1 to y1)
        "circle" -> {
            val cx = (x1 + x2) / 2f
            val cy = (y1 + y2) / 2f
            val rx = kotlin.math.abs(x2 - x1) / 2f
            val ry = kotlin.math.abs(y2 - y1) / 2f
            (0..32).map { step ->
                val theta = (step / 32.0) * 2.0 * kotlin.math.PI
                (cx + rx * kotlin.math.cos(theta)).toFloat() to (cy + ry * kotlin.math.sin(theta)).toFloat()
            }
        }
        else -> listOf(start, end)
    }
}

private val emptyDocument = DocumentTimeline(1, emptyList(), emptyList())

val liveReaderQuickTools = setOf("pen", "eraser", "touchx", "menu", "bm", "toc", "prev", "next", "zoomreset",
    "refresh", "tts", "backpos", "find", "fminus", "fplus", "prevch", "nextch", "split")

fun UiState.pdfSpread(): Boolean {
    val book = books.firstOrNull { it.id == i("r.book") }
    return catalog != null && book?.fixed == true && b("r.landscape") && b("r.pdf.spread") &&
        s("r.pdf.layout", "page") == "page" && s("r.pdf.zoom") == "fit" && i("r.pdf.grid", 1) == 1 &&
        s("r.split").isEmpty() && !b("r.pen.on") && !b("r.pdf.select")
}

fun initialCatalogState(): UiState {
    val defaults = mapOf(
        "screen" to "library",
        "color" to true,
        "hand" to "right",
        "lib" to mapOf("source" to "all", "view" to "cover", "sort" to "recent", "page" to 0),
        "opt" to mapOf("autoScan" to false, "volKeys" to false),
        "zp" to "classic",
        "zones" to touchZonePreset("classic", false),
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
            "qb" to listOf("bm", "find", "pen", "eraser", "zoomreset"), "quickOpen" to true,
            "f" to mapOf("size" to 19, "family" to "serif", "line" to 1.55, "margin" to 56, "weight" to 400),
            "a" to mapOf("align" to "justify"),
            "pdf" to mapOf("zoom" to "fit", "manual" to 100, "grid" to 1),
            "pen" to mapOf("on" to false, "tool" to "pen", "shape" to "line", "w" to 3, "color" to "#1E1D1B", "expanded" to true, "dock" to "bottom", "palm" to false, "sub" to null),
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

class FakePrototypeRepository(context: Context) : PrototypeRepository {
    private val fixture = context.resources.openRawResource(R.raw.prototype_fixture)
        .bufferedReader().use { readFixture(JSONObject(it.readText())) }

    override val tourCount get() = fixture.tours.size
    override fun initial() = UiState(fixture.initial, fixture, fixture.books)
    override fun tour(number: Int) = UiState(fixture.tours[number - 1], fixture, fixture.books)
    override fun dispatch(state: UiState, action: String) = Reducer(state).dispatch(action)
}

private fun readFixture(json: JSONObject): Fixture {
    val books = json.getJSONArray("books").objects { obj ->
        DemoBook(
            obj.getInt("id"), obj.getString("t"), obj.getString("a"), obj.getString("f"), obj.getInt("p"),
            obj.optString("series"), obj.getInt("sn"), obj.getJSONArray("tags").values().filterIsInstance<String>(),
            obj.getDouble("mb"), obj.getString("dir"), obj.getInt("last"), obj.getInt("added"),
            obj.getInt("pages"), obj.getBoolean("fixed"),
        )
    }
    val document = DocumentTimeline(
        json.getInt("pages"),
        json.getJSONArray("chapters").values().map {
            val chapter = it as List<*>
            DocumentChapter(chapter[0].toString(), (chapter[1] as Number).toInt())
        },
        json.getJSONArray("passages").values().filterIsInstance<String>(),
    )
    return Fixture(
        json.getJSONObject("initial").fields(),
        json.getJSONArray("tours").objects { it.getJSONObject("state").fields() },
        books,
        json.getJSONArray("shelves").objects { shelf ->
            DemoShelf(shelf.getString("n"), shelf.getJSONArray("ids").values().filterIsInstance<Number>().map(Number::toInt))
        },
        document,
    )
}

private inline fun <T> JSONArray.objects(transform: (JSONObject) -> T) = List(length()) { transform(getJSONObject(it)) }
private fun JSONObject.fields(): Map<String, Any?> = keys().asSequence().associateWith { deserialize(get(it)) }
private fun JSONArray.values(): List<Any?> = List(length()) { deserialize(get(it)) }
private fun deserialize(value: Any?): Any? = when {
    value == null || value == JSONObject.NULL -> null
    value is JSONObject -> value.fields()
    value is JSONArray -> value.values()
    else -> value
}
