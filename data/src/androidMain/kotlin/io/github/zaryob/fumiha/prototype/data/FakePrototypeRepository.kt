package io.github.zaryob.fumiha.prototype.data

import android.content.Context
import io.github.zaryob.fumiha.engine.DocumentChapter
import io.github.zaryob.fumiha.engine.DocumentTimeline
import org.json.JSONArray
import org.json.JSONObject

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
