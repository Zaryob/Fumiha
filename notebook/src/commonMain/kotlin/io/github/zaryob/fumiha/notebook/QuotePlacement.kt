package io.github.zaryob.fumiha.notebook

import io.github.zaryob.fumiha.engine.isCoverTemplateId

/** Where a quote that was put into a notebook by itself stands: its page, and whether that page was added for it. */
data class QuotePlace(val page: Int, val madePage: Boolean)

/** Something is on the page besides its paper. */
private val ScrapPage.written get() = items.isNotEmpty() || strokes.isNotEmpty()

/**
 * These pages with [quote] under the last thing written in the notebook. Where it does not fit there
 * it goes to the head of the page after that, which is added if the notebook ends there. A cover
 * takes only what is put on it by hand. A quote that is in the notebook already is not put there twice.
 */
fun List<ScrapPage>.withQuoteAtEnd(quote: ScrapItem): Pair<List<ScrapPage>, QuotePlace> {
    val there = indexOfFirst { page -> page.items.any { it.id == quote.id } }
    if (there >= 0) return this to QuotePlace(there, madePage = false)
    val pages = ifEmpty { listOf(ScrapPage()) }.toMutableList()
    var index = pages.indexOfLast { it.written }.coerceAtLeast(0)
    var spot = pages[index].spotUnderAll(quote)
    while (spot == null) {
        index++
        if (index > pages.lastIndex) {
            pages += pages.followingPage()
            pages[index] = pages[index].placed(quote, SCRAP_MARGIN, SCRAP_MARGIN)
            return pages to QuotePlace(index, madePage = true)
        }
        spot = pages[index].spotUnderAll(quote)
    }
    pages[index] = pages[index].placed(quote, SCRAP_MARGIN, spot)
    return pages to QuotePlace(index, madePage = false)
}

/** How far down the page [quote] stands clear under everything on it; null where it does not fit. */
private fun ScrapPage.spotUnderAll(quote: ScrapItem): Float? {
    if (isCoverTemplateId(template)) return null
    val last = (items.map { it.bottom } + strokes.map { it.bottom }).maxOrNull() ?: return SCRAP_MARGIN
    val high = if (quote.h > 0f) quote.h else estimateScrapHeight(quote.text, quote.w, quote.isQuote)
    return (last + SCRAP_GAP).coerceAtLeast(SCRAP_MARGIN).takeIf { it + high <= height - SCRAP_MARGIN }
}

/** These pages without the item [id]; a last page that was added for it ([madePage]) goes too once nothing else is on it. */
fun List<ScrapPage>.withoutQuote(id: String, madePage: Boolean): List<ScrapPage> {
    val at = indexOfFirst { page -> page.items.any { it.id == id } }
    if (at < 0) return this
    val left = this[at].without(setOf(id))
    if (madePage && at > 0 && at == lastIndex && !left.written) return withoutPage(at)
    return toMutableList().also { it[at] = left }
}
