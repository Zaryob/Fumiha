package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.state.EPUB_SILENT_TAGS
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.util.Try
import org.readium.r2.shared.util.data.ReadError
import org.readium.r2.shared.util.mediatype.MediaType
import org.readium.r2.shared.util.resource.Resource
import org.readium.r2.shared.util.resource.content.DefaultResourceContentExtractorFactory
import org.readium.r2.shared.util.resource.content.ResourceContentExtractor

/**
 * A chapter's text as it is searched and as the page holds it. A Japanese book sets furigana beside
 * its words: left in the text they split every word they explain, so that it is never found. The
 * page still holds them, and finds a passage again only when it is given with them.
 */
internal class SearchText(val plain: String, private val whole: String, private val places: IntArray) {
    /** Whether the page holds letters the search does not see. */
    val aided get() = whole.length != plain.length

    /** The passage [found] in [plain], which lies there about [share] of the way in, as the page holds it. */
    fun printed(found: String, share: Double): Locator.Text? {
        val about = (share * plain.length).roundToInt()
        val start = listOf(about, about - 1, about + 1).firstOrNull { it >= 0 && plain.startsWith(found, it) } ?: return null
        if (found.isEmpty()) return null
        val from = places[start]
        val to = places[start + found.length - 1] + 1
        return Locator.Text(
            before = whole.substring(maxOf(0, from - SEARCH_CONTEXT), from),
            highlight = whole.substring(from, to),
            after = whole.substring(to, minOf(whole.length, to + SEARCH_CONTEXT)),
        )
    }
}

/** Reads the text of a chapter out of its [html], the way the EPUB engine does for its own search. */
internal fun searchText(html: String): SearchText {
    val page = Jsoup.parse(html)
    for (aid in page.select(EPUB_SILENT_TAGS.replace('|', ','))) {
        aid.prependText(AID_BEGINS.toString())
        aid.appendText(AID_ENDS.toString())
    }
    val marked = Parser.unescapeEntities(page.body().text(), false)
    val plain = StringBuilder()
    val whole = StringBuilder()
    val places = ArrayList<Int>()
    var aids = 0
    for (c in marked) {
        when (c) {
            AID_BEGINS -> aids++
            AID_ENDS -> if (aids > 0) aids--
            else -> {
                if (aids == 0 && !(c == ' ' && plain.endsWith(' '))) {
                    plain.append(c)
                    places += whole.length
                }
                whole.append(c)
            }
        }
    }
    return SearchText(plain.toString(), whole.toString(), places.toIntArray())
}

/** Has the EPUB engine search a book without its furigana. */
@OptIn(ExperimentalReadiumApi::class)
internal class SearchTextExtractorFactory : ResourceContentExtractor.Factory {
    private val known = DefaultResourceContentExtractorFactory()

    override suspend fun createExtractor(resource: Resource, mediaType: MediaType): ResourceContentExtractor? =
        known.createExtractor(resource, mediaType)?.let { Extractor }

    private object Extractor : ResourceContentExtractor {
        override suspend fun extractText(resource: Resource): Try<String, ReadError> = withContext(Dispatchers.IO) {
            resource.read().map { searchText(it.decodeToString()).plain }
        }
    }
}

// Two code points that Unicode keeps out of every text, to tell the furigana from the words.
private const val AID_BEGINS = '\uFDD0'
private const val AID_ENDS = '\uFDD1'
private const val SEARCH_CONTEXT = 80
