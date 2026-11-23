package io.github.zaryob.fumiha.prototype.data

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
            "lib" -> library()
            "back" -> back()
            "sheet" -> toggle("sheet", first)
            "set" -> {
                val value = payload.substringAfter(':', "")
                put(first, if (first in textFields) value else parse(value))
            }
            "tog" -> put(first, !flag(first))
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
            "open" -> open(delta)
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
                text("r.sel").isNotEmpty() -> save("r.sel", null)
                flag("r.menu") -> menu(false)
                flag("r.touch") -> zoneAction(list("zones").getOrNull(delta)?.toString().orEmpty())
            }
            "zact" -> zoneAction(first)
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
            "panel" -> {
                toggle("r.panel", first)
                save("r.more", null)
            }
            "split" -> toggle("r.split", first)
            "pendone" -> save("r.pen.on", false)
            "undo" -> save(strokeKey(), list(strokeKey()).dropLast(1))
            "clearink" -> save(strokeKey(), emptyList<Any>())
            "ink", "inksplit" -> {
                val key = strokeKey(command == "inksplit")
                val stroke = mapOf("w" to first.toDoubleOrNull(), "c" to second, "pts" to args.getOrElse(2) { "" })
                save(key, list(key) + stroke)
            }
            "eraseink", "erasesplit" -> {
                val key = strokeKey(command == "erasesplit")
                save(key, list(key).filterIndexed { index, _ -> index != delta })
            }
            "splittext" -> save("r.splitText.${int("r.book")}", payload)
            "pan" -> {
                save("r.pdf.panX", first.toDoubleOrNull() ?: 0.0)
                save("r.pdf.panY", second.toDoubleOrNull() ?: 0.0)
            }
            "qbt" -> if (first in list("r.qb") || list("r.qb").size < 10) toggleList("r.qb", first)
            "qbm" -> moveQuickTool(first, second.toIntOrNull() ?: 0)
            "qbreset" -> save("r.qb", state.fixture.initial.valueAt("r.qb"))
            "theme" -> theme(payload)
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
            "zsel" -> save("zsel", delta)
            "zset" -> {
                val index = value("zsel") as? Number
                if (index != null) {
                    save("zones", list("zones").mapIndexed { i, value -> if (i == index.toInt()) first else value })
                    save("zp", "custom")
                }
            }
            "tpage" -> save("r.tocPage", (int("r.tocPage") + delta).coerceAtLeast(0))
        }
        return state.copy(fields = fields)
    }

    private fun go(screen: String) {
        save("stack", list("stack") + text("screen"))
        save("screen", screen)
        save("sheet", null)
    }

    private fun library() {
        save("screen", "library")
        save("stack", emptyList<String>())
        mapOf("menu" to false, "panel" to null, "sel" to null, "tts" to false, "err" to false)
            .forEach { (key, value) -> save("r.$key", value) }
    }

    private fun back() {
        when {
            reader && !flag("r.err") -> when {
                text("r.sel").isNotEmpty() -> save("r.sel", null)
                int("r.pdf.grid") > 1 -> save("r.pdf.grid", 1)
                flag("r.pen.on") -> save("r.pen.on", false)
                text("r.more").isNotEmpty() -> save("r.more", null)
                text("r.panel").isNotEmpty() -> save("r.panel", null)
                flag("r.menu") -> save("r.menu", false)
                flag("r.tts") -> save("r.tts", false)
                state.catalog != null && list("stack").lastOrNull() == "search" -> {
                    save("screen", "search")
                    save("stack", list("stack").dropLast(1))
                }
                else -> library()
            }
            lib -> when {
                text("sheet").isNotEmpty() -> save("sheet", null)
                flag("lib.select") -> selectBooks()
                state.catalog != null && text("lib.dir").isEmpty() && value("lib.shelf") == null -> put("lib.source", "all")
                else -> up()
            }
            text("screen") == "zones" && value("zsel") != null -> save("zsel", null)
            else -> {
                val stack = list("stack")
                save("screen", stack.lastOrNull() ?: "library")
                save("stack", stack.dropLast(1))
                save("r.err", false)
            }
        }
    }

    private fun selectBooks() {
        save("lib.select", !flag("lib.select"))
        save("lib.sel", emptyList<Int>())
        save("sheet", null)
    }

    private fun open(id: Int) {
        if (!reader) go("reader")
        save("r.book", id)
        save("r.err", false)
        save("r.sel", null)
        menu(false)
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
            "tts" -> tts()
            "refresh" -> save("msg", "Tam yenileme yapıldı")
            "pen" -> {
                save("r.pen.on", !flag("r.pen.on") || text("r.pen.tool") == "eraser")
                if (text("r.pen.tool") == "eraser") save("r.pen.tool", "pen")
                menu(false)
            }
            "eraser" -> {
                save("r.pen.on", !flag("r.pen.on") || text("r.pen.tool") != "eraser")
                save("r.pen.tool", "eraser")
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
            "split" -> toggle("r.split", "ink")
            "auto" -> save("msg", "Otomatik sayfa çevirme: 30 sn")
            "blank" -> save("msg", "Not için boş sayfa eklendi")
            "shot" -> save("msg", "Ekran görüntüsü kaydedildi")
            "rotate" -> save("msg", "Ekran yönü: yatay")
        }
    }

    private fun turn(delta: Int) {
        val step = if (text("r.pdf.theme") == "two" && !flow) 2 else 1
        save("r.page", (page + delta * step).coerceIn(1, state.document.pages))
        resetPan()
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
        toggleList("r.bms", page)
        save("r.bms", list("r.bms").filterIsInstance<Number>().map(Number::toInt).sorted())
    }

    private fun menu(open: Boolean, panel: String? = null) {
        save("r.menu", open)
        save("r.panel", panel)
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

    private fun theme(name: String) {
        val values = when (name) {
            "Sıkı" -> listOf(16, 1.3, 28, 400)
            "Ferah" -> listOf(20, 1.8, 88, 400)
            "Büyük punto" -> listOf(28, 1.5, 40, 600)
            else -> listOf(19, 1.55, 56, 400)
        }
        save("r.theme", name)
        listOf("size", "line", "margin", "weight").zip(values).forEach { (key, value) -> save("r.f.$key", value) }
    }

    private fun put(path: String, newValue: Any?) {
        val oldLeft = left
        val value = if (path == "r.page" && newValue is Number) {
            newValue.toDouble().roundToInt().coerceIn(1, state.document.pages).also {
                if (abs(it - page) > 1) save("r.prev", page)
            }
        } else newValue
        save(path, value)
        if (path.startsWith("lib.") && path != "lib.page") save("lib.page", 0)
        when (path) {
            "lib.source" -> {
                save("lib.dir", null)
                save("lib.shelf", null)
                save("lib.page", 0)
                save("sheet", null)
            }
            "hand", "zp" -> {
                val custom = list("zones").filterIsInstance<String>()
                val preset = text("zp")
                val zones = if (preset == "custom") {
                    if (left != oldLeft) mirrorTouchZones(custom) else custom
                } else touchZonePreset(preset, left)
                save("zones", zones)
                save("zsel", null)
            }
            "r.pdf.manual" -> {
                save("r.pdf.zoom", "manual")
                resetPan()
            }
            "r.pdf.zoom" -> resetPan()
            "r.toc" -> save("r.tocPage", 0)
            "r.pdf.grid" -> if (int(path) > 1) save("r.menu", false)
        }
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

    private fun strokeKey(split: Boolean = false) = state.copy(fields = fields).inkKey(split)
    private fun value(path: String) = fields.valueAt(path)
    private fun text(path: String) = value(path)?.toString().orEmpty()
    private fun int(path: String) = (value(path) as? Number)?.toInt() ?: 0
    private fun flag(path: String) = value(path) == true
    private fun list(path: String): List<Any?> = value(path) as? List<*> ?: emptyList()
    private fun save(path: String, value: Any?) {
        fields = fields.updated(path.split('.'), value)
    }

    private fun parse(value: String): Any? = when (value) {
        "null" -> null
        "true" -> true
        "false" -> false
        else -> value.toIntOrNull() ?: value.toDoubleOrNull() ?: value
    }

    private companion object {
        val textFields = setOf("q.text", "set.q", "r.find", "dev")
        val ascendingSorts = setOf("title", "author", "series")
        val filterGroups = listOf("status", "fmt", "tag", "series", "author")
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
