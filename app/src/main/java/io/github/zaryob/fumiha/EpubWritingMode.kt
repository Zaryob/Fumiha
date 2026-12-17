package io.github.zaryob.fumiha

import java.net.URI
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.epub.EpubLayout
import org.readium.r2.shared.publication.epub.layoutOf
import org.readium.r2.shared.publication.presentation.presentation
import org.readium.r2.shared.util.Url

/** The direction the lines of a page run in. */
internal enum class WritingFlow { VERTICAL, HORIZONTAL }

/** How much of a book declares each direction, counted in characters of the chapters looked at. */
internal data class WritingFlows(val vertical: Long = 0, val horizontal: Long = 0)

private class FlowRule(val selector: String, val flow: WritingFlow, val important: Boolean, val weight: Int)

/**
 * The direction the styles of the page [html] give its lines, or null when they name none.
 *
 * A vertical Japanese book says so in its styles, with `writing-mode` on the page or its body, and
 * not always in its metadata. Looking for the words alone would not do: a common template carries
 * both a vertical and a horizontal rule in one sheet and picks between them by the class of the
 * page. So the rules are matched against the page, as a browser would.
 *
 * [path] is where the page lies in the book, and [read] gives the text of a style sheet by its path.
 */
internal suspend fun declaredWritingFlow(
    html: String,
    path: String,
    read: suspend (String) -> String?,
): WritingFlow? {
    val page = Jsoup.parse(opening(html))
    val rules = mutableListOf<FlowRule>()
    val seen = hashSetOf<String>()
    for (element in page.select("link[href], style")) {
        if (element.normalName() == "style") {
            collectFlowRules(element.data(), path, read, seen, rules, 0)
            continue
        }
        val kinds = element.attr("rel").lowercase().split(SPACES)
        if ("stylesheet" !in kinds || "alternate" in kinds) continue
        val sheet = resolvePath(path, element.attr("href"))?.takeIf(seen::add) ?: continue
        collectFlowRules(read(sheet) ?: continue, sheet, read, seen, rules, 0)
    }
    // The direction of the body is the one that reaches the screen.
    return page.selectFirst("body")?.let { flowOf(it, rules) }
        ?: page.selectFirst("html")?.let { flowOf(it, rules) }
}

/** Sums the directions that chapters spread over the book declare, each weighed by its length. */
internal suspend fun Publication.writingFlows(): WritingFlows {
    val pages = readingOrder.filter { metadata.presentation.layoutOf(it) != EpubLayout.FIXED }
    val sample = if (pages.size <= FLOW_SAMPLES) {
        pages
    } else {
        List(FLOW_SAMPLES) { pages[it * (pages.size - 1) / (FLOW_SAMPLES - 1)] }
    }
    val sheets = hashMapOf<String, String>()
    var vertical = 0L
    var horizontal = 0L
    for (link in sample) {
        val path = link.url().toString()
        val html = text(path) ?: continue
        // A cover or a colophon is often horizontal in a vertical book, and is short.
        when (declaredWritingFlow(html, path) { sheets.getOrPut(it) { text(it).orEmpty() } }) {
            WritingFlow.VERTICAL -> vertical += html.length
            WritingFlow.HORIZONTAL -> horizontal += html.length
            null -> Unit
        }
    }
    return WritingFlows(vertical, horizontal)
}

private suspend fun Publication.text(path: String): String? {
    val resource = Url(path)?.let { get(it) } ?: return null
    return try {
        resource.read().getOrNull()?.decodeToString()
    } finally {
        resource.close()
    }
}

/** The head of [html] and its opening body tag, which are all that decide the direction. */
private fun opening(html: String): String {
    val body = BODY_TAG.find(html) ?: return html
    return html.substring(0, body.range.last + 1) + "</body></html>"
}

private fun flowOf(element: Element, rules: List<FlowRule>): WritingFlow? {
    val own = declaredFlow(element.attr("style"))?.let { FlowRule("", it.first, it.second, Int.MAX_VALUE) }
    val matching = rules.filter { runCatching { element.`is`(it.selector) }.getOrDefault(false) } + listOfNotNull(own)
    return matching.reduceOrNull { best, rule ->
        if (compareValuesBy(rule, best, { it.important }, { it.weight }) >= 0) rule else best
    }?.flow
}

private suspend fun collectFlowRules(
    css: String,
    path: String,
    read: suspend (String) -> String?,
    seen: MutableSet<String>,
    rules: MutableList<FlowRule>,
    depth: Int,
) {
    val text = css.replace(CSS_NOISE, " ")
    var at = 0
    while (at < text.length) {
        val stop = text.indexOfAny(charArrayOf('{', ';', '}'), at)
        if (stop < 0) break
        val prelude = text.substring(at, stop).trim()
        if (text[stop] != '{') {
            val sheet = IMPORT.find(prelude)?.takeIf { depth < MAX_IMPORTS }
                ?.let { resolvePath(path, it.groupValues[1]) }
                ?.takeIf(seen::add)
            if (sheet != null) read(sheet)?.let { collectFlowRules(it, sheet, read, seen, rules, depth + 1) }
            at = stop + 1
            continue
        }
        val end = closing(text, stop)
        val block = text.substring(stop + 1, end)
        when {
            !prelude.startsWith("@") -> declaredFlow(block)?.let { (flow, important) ->
                selectors(prelude).forEach { rules += FlowRule(it, flow, important, weight(it)) }
            }
            groups(prelude) -> collectFlowRules(block, path, read, seen, rules, depth)
        }
        at = end + 1
    }
}

/** The direction the declarations in [block] set, and whether they mark it important. */
private fun declaredFlow(block: String): Pair<WritingFlow, Boolean>? {
    if (!block.contains("writing-mode", ignoreCase = true)) return null
    var found: Pair<WritingFlow, Boolean>? = null
    for (declaration in block.split(';')) {
        if (declaration.substringBefore(':', "").trim().lowercase() !in WRITING_MODE_NAMES) continue
        val value = declaration.substringAfter(':').lowercase()
        val flow = when (value.substringBefore('!').trim()) {
            in VERTICAL_MODES -> WritingFlow.VERTICAL
            in HORIZONTAL_MODES -> WritingFlow.HORIZONTAL
            else -> continue
        }
        val important = '!' in value
        if (found?.second != true || important) found = flow to important
    }
    return found
}

/** Whether the rules inside the block that [prelude] opens apply on a screen. */
private fun groups(prelude: String): Boolean {
    if (prelude.startsWith("@supports", ignoreCase = true)) return true
    if (!prelude.startsWith("@media", ignoreCase = true)) return false
    return !prelude.substring("@media".length).split(',').all {
        it.trim().lowercase().removePrefix("only").trim().startsWith("print")
    }
}

private fun closing(text: String, open: Int): Int {
    var depth = 0
    for (index in open until text.length) {
        when (text[index]) {
            '{' -> depth++
            '}' -> if (--depth == 0) return index
        }
    }
    return text.length
}

private fun selectors(prelude: String): List<String> {
    val parts = mutableListOf<String>()
    var depth = 0
    var from = 0
    prelude.forEachIndexed { index, char ->
        when (char) {
            '(', '[' -> depth++
            ')', ']' -> depth--
            ',' -> if (depth == 0) {
                parts += prelude.substring(from, index)
                from = index + 1
            }
        }
    }
    parts += prelude.substring(from)
    return parts.map(String::trim).filter(String::isNotEmpty)
}

/** A rough measure of how specific [selector] is, enough to rank the rules of a page and its body. */
private fun weight(selector: String): Int {
    val ids = selector.count { it == '#' }
    val classes = selector.count { it == '.' || it == '[' } + PSEUDO_CLASS.findAll(selector).count()
    return ids * 100 + classes * 10 + TYPE_NAME.findAll(selector).count()
}

private fun resolvePath(from: String, href: String): String? = runCatching {
    val target = URI(from).resolve(href.substringBefore('#').substringBefore('?').trim().replace(" ", "%20"))
    target.rawPath.removePrefix("/").takeIf { !target.isAbsolute && it.isNotEmpty() }
}.getOrNull()

private const val FLOW_SAMPLES = 8
private const val MAX_IMPORTS = 4
private val WRITING_MODE_NAMES = setOf("writing-mode", "-webkit-writing-mode", "-epub-writing-mode")
private val VERTICAL_MODES = setOf("vertical-rl", "tb-rl", "tb", "sideways-rl")
private val HORIZONTAL_MODES = setOf("horizontal-tb", "lr-tb", "lr", "rl-tb", "rl")
private val SPACES = Regex("\\s+")
private val BODY_TAG = Regex("<body\\b[^>]*>", RegexOption.IGNORE_CASE)
private val CSS_NOISE = Regex("/\\*.*?\\*/|<!\\[CDATA\\[|]]>|<!--|-->", RegexOption.DOT_MATCHES_ALL)
private val IMPORT = Regex("^@import\\s+(?:url\\(\\s*)?[\"']?([^\"')\\s;]+)", RegexOption.IGNORE_CASE)
private val PSEUDO_CLASS = Regex("(?<!:):(?!:)")
private val TYPE_NAME = Regex("(?:^|[\\s>+~(])[a-zA-Z]")
