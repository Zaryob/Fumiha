package io.github.zaryob.fumiha.state

/** An app of the device that takes chosen words, under the name it gives itself; [id] is how the platform opens it. */
data class TextApp(val id: String, val name: String)

/** The [TextApp.id] of a search on the web, which goes to whatever app the device searches with. */
const val WEB_SEARCH_APP = "web"

/** The icon an app that takes words is listed under: a search, a translator, or a dictionary for all the others. */
fun textAppIcon(app: TextApp): String = when {
    app.id == WEB_SEARCH_APP -> "search"
    "translat" in app.id.lowercase() || "translat" in app.name.lowercase() -> "translate"
    else -> "dict"
}

/** In the order they are offered: the dictionaries, the translators, and the web last. */
fun orderedTextApps(apps: List<TextApp>): List<TextApp> =
    apps.distinctBy { it.id }.sortedWith(compareBy({ listOf("dict", "translate", "search").indexOf(textAppIcon(it)) }, { it.name.lowercase() }))
