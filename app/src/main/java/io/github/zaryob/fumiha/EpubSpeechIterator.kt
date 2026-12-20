package io.github.zaryob.fumiha

import kotlinx.coroutines.CancellationException
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.content.Content
import org.readium.r2.shared.util.Url

// The page script skips the very same nodes when locating the sentence being spoken.
internal const val EPUB_SILENT_ROLES = "footnote|footnotes|endnote|endnotes|noteref|pagebreak|pageheader|pagefooter"
// Furigana says the word beside it a second time, in the letters it is read by.
internal const val EPUB_SILENT_TAGS = "rt|rp"
private val silentRole = Regex("""(?:^|\s)(?:doc-)?(?:$EPUB_SILENT_ROLES)(?=\s|$)""", RegexOption.IGNORE_CASE)

/** Some EPUBs mark an enclosing aside as a note but the EPUB engine returns its paragraphs as ordinary body
 * text, and it returns the furigana of a Japanese book along with the words. Index just the marked
 * passages of the current chapter, also when the WebView is asleep. */
@OptIn(ExperimentalReadiumApi::class)
internal class EpubSpeechIterator(private val publication: Publication, private val source: Content.Iterator) {
    private var chapter: Url? = null
    private var omissions: Map<String, SilentLetters> = emptyMap()
    private var printed: String? = null
    private var places = IntArray(0)

    suspend fun nextOrNull(): Content.Element? {
        while (true) {
            val element = source.nextOrNull() ?: return null
            printed = null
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
                    // A chapter that cannot be inspected can still be read through the EPUB engine.
                    emptyMap()
                }
            }
            val passage = omissions[selector] ?: return element
            if (passage.mute) continue
            // The EPUB engine hands a block over in pieces, one for each of its lines broken by hand.
            val kept = passage.spoken(element.segments.map { it.text }) ?: return element
            if (kept.texts.all(String::isBlank)) continue
            printed = element.text
            places = kept.places
            return element.copy(segments = element.segments.zip(kept.texts) { segment, text -> segment.copy(text = text) })
        }
    }

    /**
     * Where a passage chosen on the page begins in the text last returned. The page gives it with
     * the letters that are not read aloud, which that text no longer has.
     */
    fun passageStart(before: String, passage: String, after: String): Int? {
        val at = passageStart(printed ?: return null, before, passage, after) ?: return null
        return places.binarySearch(at).let { if (it < 0) -it - 1 else it }
    }

    private suspend fun markedPassages(locator: Locator): Map<String, SilentLetters> {
        val resource = publication.get(locator.href) ?: return emptyMap()
        val bytes = try {
            resource.read().getOrNull() ?: return emptyMap()
        } finally {
            resource.close()
        }
        val html = bytes.decodeToString()
        if (!silentNames.containsMatchIn(html)) return emptyMap()
        return silentLetters(Jsoup.parse(html).body())
    }

    private companion object {
        val silentNames = Regex("$EPUB_SILENT_ROLES|<(?:$EPUB_SILENT_TAGS)\\b", RegexOption.IGNORE_CASE)
    }
}

/** The letters a block prints in its own lines, and which of them are not read aloud. */
internal class SilentLetters(
    private val letters: String,
    private val silent: BooleanArray,
    /** Whether the page shows a space before each letter, which the speaking text may leave out. */
    private val spaced: BooleanArray,
) {
    /** Whether nothing in the block is read aloud: it lies in a note. */
    val mute get() = letters.isEmpty()
    private var read = 0

    /** What is left to say of a piece of the block, and where each letter kept stood in the piece. */
    class Kept(val texts: List<String>, val places: IntArray)

    /**
     * Leaves the silent letters out of [pieces], which follow one another in the block. Null when
     * they are to be read as they are: nothing in them is silent, or they are not found in the block.
     */
    fun spoken(pieces: List<String>): Kept? {
        val wanted = pieces.joinToString("").filter(::isLetter)
        if (wanted.isEmpty()) return null
        // A line can stand in the block twice; the pieces come in the order they are printed in.
        val start = letters.indexOf(wanted, read).takeIf { it >= 0 } ?: letters.indexOf(wanted)
        if (start < 0) return null
        read = start + wanted.length
        if ((start until read).none { silent[it] }) return null
        var letter = start
        var place = 0
        val places = ArrayList<Int>()
        val texts = pieces.map { piece ->
            buildString {
                var gap = false
                // The letter before was silent; the page can still show a word break after it.
                var cut = false
                for (c in piece) {
                    if (isLetter(c)) {
                        val quiet = silent[letter]
                        // The engine drops the space the page keeps beside a silent marking.
                        if (cut && !quiet && spaced[letter] && isNotEmpty() && !last().isWhitespace()) {
                            append(' ')
                            places += place
                        }
                        if (!quiet) {
                            append(c)
                            places += place
                        }
                        cut = quiet
                        gap = quiet
                        letter++
                    } else {
                        val keep = !(gap && (isEmpty() || last().isWhitespace()))
                        if (keep) {
                            append(c)
                            places += place
                            if (c.isWhitespace()) cut = false
                        }
                        gap = !keep
                    }
                    place++
                }
            }
        }
        return Kept(texts, places.toIntArray())
    }
}

/** The blocks of [body] holding letters that are printed but not read aloud, by their selector. */
internal fun silentLetters(body: Element): Map<String, SilentLetters> {
    fun silent(element: Element) = silentTag.matches(element.normalName()) ||
        silentRole.containsMatchIn(element.attr("epub:type")) || silentRole.containsMatchIn(element.attr("role"))
    val passages = mutableMapOf<String, SilentLetters>()
    val blocks = LinkedHashSet<Element>()
    for (node in body.allElements.filter(::silent)) {
        if (node.isBlock) {
            for (child in node.allElements) if (child.isBlock) passages[child.cssSelector()] = SilentLetters("", BooleanArray(0), BooleanArray(0))
        } else {
            node.parents().firstOrNull { it.isBlock }?.let(blocks::add)
        }
    }
    for (block in blocks) {
        val letters = StringBuilder()
        val flags = ArrayList<Boolean>()
        val spaces = ArrayList<Boolean>()
        var space = false
        fun read(node: Node, quiet: Boolean) {
            when (node) {
                is TextNode -> for (c in node.wholeText) {
                    if (isLetter(c)) {
                        letters.append(c)
                        flags += quiet
                        spaces += space
                        // A silent marking hides a space from the speaking text; the page still shows it.
                        space = quiet && space
                    } else if (c.isWhitespace() && !quiet) {
                        space = true
                    }
                }
                // A block within has a selector of its own, and the EPUB engine returns its text under it.
                is Element -> if (node === block || !node.isBlock) {
                    val mute = quiet || (node !== block && silent(node))
                    node.childNodes().forEach { read(it, mute) }
                }
            }
        }
        read(block, false)
        passages.putIfAbsent(block.cssSelector(), SilentLetters(letters.toString(), flags.toBooleanArray(), spaces.toBooleanArray()))
    }
    return passages
}

// The EPUB engine and the page do not agree on the spaces and the hidden hyphens of a line.
private fun isLetter(c: Char) = !c.isWhitespace() && c != '\u00ad' && c != '\u00a0' && c != '\u200b'

private val silentTag = Regex(EPUB_SILENT_TAGS)
