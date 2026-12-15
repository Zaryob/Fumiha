package io.github.zaryob.fumiha

import kotlinx.coroutines.CancellationException
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.content.Content
import org.readium.r2.shared.util.Url

// The page script skips the very same nodes when locating the sentence being spoken.
internal const val EPUB_SILENT_ROLES = "footnote|footnotes|endnote|endnotes|noteref|pagebreak|pageheader|pagefooter"
private val silentRole = Regex("""(?:^|\s)(?:doc-)?(?:$EPUB_SILENT_ROLES)(?=\s|$)""", RegexOption.IGNORE_CASE)

/** Some EPUBs mark an enclosing aside as a note but Readium returns its paragraphs as ordinary body
 * text. Index just the marked passages of the current chapter, also when the WebView is asleep. */
@OptIn(ExperimentalReadiumApi::class)
internal class EpubSpeechIterator(private val publication: Publication, private val source: Content.Iterator) {
    private var chapter: Url? = null
    private var omissions: Map<String, Passage> = emptyMap()

    private class Passage(val original: String, val spoken: String)

    suspend fun nextOrNull(): Content.Element? {
        while (true) {
            val element = source.nextOrNull() ?: return null
            if (element !is Content.TextElement) return element
            if (element.role == Content.TextElement.Role.Footnote) continue
            val locator = element.locator
            val selector = locator.locations.otherLocations["cssSelector"] as? String ?: return element
            if (chapter != locator.href) {
                chapter = locator.href
                omissions = try {
                    markedPassages(locator)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    // A chapter that cannot be inspected can still be read through Readium.
                    emptyMap()
                }
            }
            val passage = omissions[selector] ?: return element
            if (passage.spoken.isEmpty()) continue
            // Readium can collapse the space next to an inline page marker. Only replace
            // whole paragraphs, preserving the source if the locator covers a fragment.
            if (element.text.filterNot(Char::isWhitespace) != passage.original.filterNot(Char::isWhitespace)) return element
            val first = element.segments.firstOrNull() ?: return element
            return element.copy(segments = listOf(first.copy(text = passage.spoken)))
        }
    }

    private suspend fun markedPassages(locator: Locator): Map<String, Passage> {
        val resource = publication.get(locator.href) ?: return emptyMap()
        val bytes = try {
            resource.read().getOrNull() ?: return emptyMap()
        } finally {
            resource.close()
        }
        val html = bytes.decodeToString()
        if (!silentRoleNames.containsMatchIn(html)) return emptyMap()
        val body = Jsoup.parse(html).body()
        val excluded = body.getAllElements().filter {
            silentRole.containsMatchIn(it.attr("epub:type")) || silentRole.containsMatchIn(it.attr("role"))
        }
        val passages = mutableMapOf<String, Passage>()
        val inline = mutableMapOf<Element, Pair<String, String>>()
        for (node in excluded) {
            if (node.isBlock) {
                for (child in node.getAllElements()) {
                    if (child.isBlock) passages[child.cssSelector()] = Passage("", "")
                }
            } else {
                val parent = node.parents().firstOrNull { it.isBlock } ?: continue
                inline.getOrPut(parent) { parent.cssSelector() to parent.text() }
            }
        }
        // Record selectors before removing inline page numbers so sibling indices stay unchanged.
        for (node in excluded) if (!node.isBlock) node.remove()
        for ((parent, pair) in inline) {
            val (selector, original) = pair
            passages.putIfAbsent(selector, Passage(original, parent.text()))
        }
        return passages
    }

    private companion object {
        val silentRoleNames = Regex(EPUB_SILENT_ROLES, RegexOption.IGNORE_CASE)
    }
}
