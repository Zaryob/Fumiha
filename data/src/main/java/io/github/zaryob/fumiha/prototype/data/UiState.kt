package io.github.zaryob.fumiha.prototype.data

import android.content.Context
import io.github.zaryob.fumiha.prototype.engine.DemoChapter
import io.github.zaryob.fumiha.prototype.engine.DemoDocument
import io.github.zaryob.fumiha.prototype.engine.DocumentEngine
import io.github.zaryob.fumiha.prototype.engine.FakeDocumentEngine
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
)

data class DemoShelf(val n: String, val ids: List<Int>)
data class DemoStroke(val w: Float, val c: String, val pts: String)

internal data class Fixture(
    val initial: Map<String, Any?>,
    val tours: List<Map<String, Any?>>,
    val books: List<DemoBook>,
    val shelves: List<DemoShelf>,
    val engine: DocumentEngine,
)

@ConsistentCopyVisibility
data class UiState internal constructor(
    internal val fields: Map<String, Any?>,
    internal val fixture: Fixture,
    val books: List<DemoBook>,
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

    val shelves get() = fixture.shelves
    val recent get() = books.filter { it.p in 1..99 }.sortedBy { it.last }.take(12)
    val leftHand get() = s("hand") == "left"
    val color get() = b("color")
    val document get() = fixture.engine.document(i("r.book"))

    internal fun inkKey(split: Boolean = false) = if (split) {
        "r.splitInk.${i("r.book")}"
    } else {
        "r.ink.${i("r.book")}:${i("r.page")}"
    }

    fun ink(split: Boolean = false) = list(inkKey(split)).mapNotNull { stroke ->
        (stroke as? Map<*, *>)?.let {
            DemoStroke((it["w"] as? Number)?.toFloat() ?: 3f, it["c"].toString(), it["pts"].toString())
        }
    }

    fun libraryBooks(): List<DemoBook> {
        val shelf = (value("lib.shelf") as? Number)?.toInt()?.let(shelves::getOrNull)
        fun matches(group: String, value: String) = strings("lib.f.$group").let { it.isEmpty() || value in it }
        return books.filter { book ->
            val status = when (book.p) { 0 -> "new"; 100 -> "done"; else -> "reading" }
            (s("lib.source") != "folders" || s("lib.dir").let { it.isEmpty() || it == book.dir }) &&
                (s("lib.source") != "shelves" || shelf == null || book.id in shelf.ids) &&
                matches("status", status) && matches("fmt", book.f) && matches("series", book.series) &&
                matches("author", book.a) &&
                strings("lib.f.tag").let { it.isEmpty() || it.any(book.tags::contains) }
        }
    }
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
    val document = DemoDocument(
        json.getInt("pages"),
        json.getJSONArray("chapters").values().map {
            val chapter = it as List<*>
            DemoChapter(chapter[0].toString(), (chapter[1] as Number).toInt())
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
        FakeDocumentEngine(document),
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
