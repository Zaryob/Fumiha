package io.github.zaryob.fumiha.state

/** What the list of languages says of a language's pack: on the device, coming, waiting for Wi-Fi, or not there. */
const val PACK_HERE = "here"
const val PACK_COMING = "coming"
const val PACK_WIFI = "wifi"
const val PACK_NONE = "none"

/** Every language the translator knows with the state of its pack: those [here], and those [coming] with what each waits for. */
fun packStates(here: Set<String>, coming: Map<String, String>): Map<String, String> =
    TRANSLATION_LANGUAGES.associate { it.code to if (it.code in here) PACK_HERE else coming[it.code] ?: PACK_NONE }

/** The pack states a platform has put into the state; empty until it has looked. */
fun UiState.packStates(): Map<String, String> =
    (value("r.translate.packs") as? Map<*, *>)?.entries?.associate { "${it.key}" to "${it.value}" }.orEmpty()

/**
 * A language to translate into at once while the pack of [dst] cannot come: one whose pack is on
 * the device, when the text's own language [src] has its pack too.
 */
fun otherTarget(src: String, dst: String, packs: Map<String, String>): String? =
    if (packs[src] != PACK_HERE) null else TRANSLATION_LANGUAGES.map { it.code }.firstOrNull { it != src && it != dst && packs[it] == PACK_HERE }

/** Whether the translation that waits for the packs of [codes] is on the screen, so that their coming needs no word of its own. */
fun UiState.translationAwaits(codes: List<String>): Boolean {
    val pair = listOf(s("r.translate.src", "en").ifBlank { "en" }, s("r.translate.dst", "tr").ifBlank { "tr" })
    return (s("r.tool.mode") == "translate" || s("r.split") == "translate") && pair.containsAll(codes)
}
