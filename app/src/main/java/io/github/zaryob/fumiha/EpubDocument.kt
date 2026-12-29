package io.github.zaryob.fumiha

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Point
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.graphics.pdf.models.selection.SelectionBoundary
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.annotation.RequiresApi
import io.github.zaryob.fumiha.data.DocumentMetadata
import io.github.zaryob.fumiha.pdf.OpenPdf
import io.github.zaryob.fumiha.engine.DocumentChapter
import io.github.zaryob.fumiha.engine.DocumentTimeline
import java.io.Closeable
import java.io.IOException
import kotlin.coroutines.coroutineContext
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import org.json.JSONObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.isRestricted
import org.readium.r2.shared.publication.epub.EpubLayout
import org.readium.r2.shared.publication.epub.layoutOf
import org.readium.r2.shared.publication.presentation.presentation
import org.readium.r2.shared.publication.services.content.content
import org.readium.r2.shared.publication.services.PositionsService
import org.readium.r2.shared.publication.services.positions
import org.readium.r2.shared.publication.services.positionsServiceFactory
import org.readium.r2.shared.publication.services.search.StringSearchService
import org.readium.r2.shared.publication.services.search.search
import org.readium.r2.shared.publication.services.search.searchServiceFactory
import org.readium.r2.shared.util.Try
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.http.HttpClient
import org.readium.r2.shared.util.http.HttpError
import org.readium.r2.shared.util.toAbsoluteUrl
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.epub.EpubParser
import io.github.zaryob.fumiha.state.BookWords
import io.github.zaryob.fumiha.pdf.READER_SEARCH_LIMIT
import io.github.zaryob.fumiha.pdf.ReadingDocument
import io.github.zaryob.fumiha.pdf.TextTarget

internal class EpubDocument private constructor(
    val publication: Publication,
    val positions: List<Locator>,
    private val chapters: Map<Int, Locator>,
    val mapChapters: List<Pair<String, Locator>>,
    override val timeline: DocumentTimeline,
    private val flows: WritingFlows,
    /** Lets the page the reader goes to load ahead of its neighbours; armed just before going there. */
    val pageGate: PageGate,
) : ReadingDocument {
    private val resourcePositions = buildMap {
        var start = 0
        for ((href, count) in positions.groupingBy { it.href }.eachCount()) {
            put(href, start until start + count)
            start += count
        }
    }
    private val fixedResources = publication.readingOrder.filter { publication.metadata.presentation.layoutOf(it) == EpubLayout.FIXED }
        .mapTo(hashSetOf()) { it.url() }
    var current: Locator? = null

    /** The first letter the page showed when it last lay at rest; see [EpubFirstLetter]. */
    var firstLetter: EpubFirstLetter? = null

    private val fixed = publication.metadata.presentation.layout == EpubLayout.FIXED
    private val cjk = publication.isCjk()

    // The style sheets say how the book is written; one that says nothing is judged by its spine.
    private val ownVertical = !fixed && flows.vertical >= flows.horizontal &&
        (flows.vertical > 0 || publication.isVerticalCjk())

    /** The reader's choice for this book: "vertical", "horizontal", or anything else to follow the book. */
    var flow = "auto"

    /** Whether the book is laid out in vertical lines, which the reader pages itself. */
    val vertical get() = !fixed && when (flow) {
        "vertical" -> true
        "horizontal" -> false
        else -> ownVertical
    }

    /** Whether the next page lies to the left. Vertical lines run that way; the same book in rows does not. */
    val rightToLeft get() = when {
        vertical -> true
        fixed -> publication.isRightToLeft()
        cjk || flows.vertical > 0 -> false
        else -> publication.isRightToLeft()
    }

    /** Whether the book's own vertical styling has to be overruled to lay it in rows. */
    val horizontalOverride get() = !fixed && !vertical && (flow == "horizontal" || flows.vertical > 0)

    /** Whether the reader is offered the choice between vertical lines and rows. */
    val flowChoice = !fixed && (cjk || flows.vertical > 0)

    /** The files of the book in reading order, for counting its screens; none where every file is a page of its own. */
    val screenFiles: List<String> = if (fixed) emptyList() else resourcePositions.keys.map { it.toString() }

    /** The position each of them begins at, from 1. */
    val screenStarts: List<Int> = if (fixed) emptyList() else resourcePositions.values.map { it.first + 1 }

    /** The place that opens [screen], from 0, of the [screens] a file is laid out in. */
    fun screenPlace(file: Int, screen: Int, screens: Int): Locator? =
        screenStarts.getOrNull(file)?.let { locator(it) }?.atShare((screen + .01) / screens.coerceAtLeast(1))

    fun progressFraction(locator: Locator): Double {
        val locations = locator.locations
        val resource = resourcePositions[locator.href]
        val withinResource = if (locator.href in fixedResources) 1.0
        else locations.progression?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0)
        val fraction = if (resource != null && withinResource != null) {
            val count = resource.last - resource.first + 1
            (resource.first + count * withinResource) / positions.size
        } else {
            locations.totalProgression?.takeIf { it.isFinite() }
                ?: locations.position?.let { (it - 1).toDouble() / positions.size } ?: 0.0
        }
        return fraction.coerceIn(0.0, 1.0)
    }

    fun progress(locator: Locator): Int {
        val fraction = progressFraction(locator)
        return (fraction * 100).roundToInt().coerceAtMost(if (fraction >= 1.0) 100 else 99)
    }

    fun locator(position: Int, chapter: Boolean = false): Locator? =
        (if (chapter) chapters[position] else null) ?: positions.getOrNull(position - 1)

    fun locatorForProgress(percent: Int): Locator {
        val fraction = percent.coerceIn(0, 100) / 100.0
        val offset = fraction * positions.size
        val locator = positions[offset.toInt().coerceAtMost(positions.lastIndex)]
        val resource = resourcePositions.getValue(locator.href)
        if (locator.href in fixedResources) return locator
        val size = resource.last - resource.first + 1
        return locator.copyWithLocations(progression = ((offset - resource.first) / size).coerceIn(0.0, 1.0), totalProgression = fraction)
    }

    /** Where the file named [file] begins. */
    fun fileStart(file: String): Locator? = positions.firstOrNull { it.file == file }

    /** Where the file [locator] stands in begins. */
    fun resourceStart(locator: Locator): Locator? = resourcePositions[locator.href]?.let { positions.getOrNull(it.first) }

    fun restore(location: String?): Locator? =
        location?.let { foreign[it] ?: parse(it)?.let(::inThisBook) }

    /**
     * Where a book kept at [location] opens. A device that showed a whole chapter on one screen kept 1
     * for it, and no screen begins at a chapter's end: here the chapter may take several, and it opens on the first.
     */
    fun reopen(location: String?): Locator? = restore(location)?.let { place ->
        if ((place.locations.progression ?: 0.0) < 1.0 || place.href in fixedResources) place
        else place.copyWithLocations(progression = 0.0)
    }

    /** Places kept by a device that cuts this book into other files, by how they were written; see [learn]. */
    private val foreign = java.util.concurrent.ConcurrentHashMap<String, Locator>()

    private fun parse(location: String): Locator? = runCatching { Locator.fromJSON(JSONObject(location)) }.getOrNull()

    private fun isForeign(place: Locator) =
        place.href !in resourcePositions && filesByPath[place.href.path?.trimStart('/')] == null

    /**
     * Finds the places among [locations] that name no file of this book. A MOBI or FB2 book is read here
     * as an EPUB made from it, and an iPhone cuts it its own way: such a place is found by its words, or
     * by how far through the book it was. [restore] knows them from then on.
     */
    suspend fun learn(locations: Collection<String?>) {
        val unknown = locations.filterNotNull().distinct().filterNot { foreign.containsKey(it) }
            .mapNotNull { raw -> parse(raw)?.takeIf(::isForeign)?.let { raw to it } }
        if (unknown.isEmpty()) return
        val files = resourcePositions.keys.toList()
        val words = if (unknown.none { (_, place) -> !place.text.highlight.isNullOrBlank() }) null else withContext(Dispatchers.IO) {
            BookWords(files.map { file ->
                publication.get(file)?.let { resource ->
                    try {
                        resource.read().getOrNull()?.decodeToString()?.let { searchText(it).plain }
                    } finally {
                        resource.close()
                    }
                }.orEmpty()
            })
        }
        for ((raw, place) in unknown) {
            val share = place.locations.totalProgression?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0) ?: 0.0
            val found = words?.find(place.text.highlight.orEmpty(), place.text.before.orEmpty(), place.text.after.orEmpty(), share)
            val resource = found?.let { resourcePositions.getValue(files[it.chapter]) }
            foreign[raw] = if (found != null && resource != null) {
                val into = resource.first + (found.at * (resource.last - resource.first + 1)).toInt().coerceAtMost(resource.last - resource.first)
                positions[into].copyWithLocations(progression = found.at, position = into + 1).copy(text = place.text)
            } else locatorForProgress((share * 100).roundToInt()).copy(text = Locator.Text())
        }
    }

    /** Whether any place of this book was kept by a device that cuts it into other files. */
    val hasForeign: Boolean get() = foreign.isNotEmpty()

    /** The position a place found in the book lies at, by how far into its file it is; null where that is not known. */
    fun foundPosition(location: String?): Int? {
        val found = location?.let(::parse) ?: return null
        val file = resourcePositions[found.href] ?: return found.locations.position
        val within = found.locations.progression?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0) ?: return found.locations.position
        return positionAt(file, within)
    }

    /** The position a place kept by another device stands at in this book, when its own number says nothing here. */
    fun foreignPosition(location: String?): Int? = location?.let { foreign[it] }?.locations?.position

    private val filesByPath by lazy { resourcePositions.keys.associateBy { it.path?.trimStart('/') } }

    /** [place] with its file named as this book names it: another device may escape the same name differently. */
    private fun inThisBook(place: Locator): Locator =
        if (place.href in resourcePositions) place
        else filesByPath[place.href.path?.trimStart('/')]?.let { place.copy(href = it) } ?: place

    @OptIn(ExperimentalReadiumApi::class)
    fun speechIterator(start: Locator? = current): EpubSpeechIterator? =
        publication.content(start)?.iterator()?.let { EpubSpeechIterator(publication, it) }

    @OptIn(ExperimentalReadiumApi::class)
    suspend fun search(query: String): List<TextTarget> {
        val iterator = publication.search(query) ?: return emptyList()
        try {
            val results = mutableListOf<TextTarget>()
            val texts = HashMap<Url, SearchText?>()
            while (results.size < READER_SEARCH_LIMIT) {
                coroutineContext.ensureActive()
                val batch = iterator.next().getOrElse { throw IOException(it.message) } ?: break
                results += batch.locators.take(READER_SEARCH_LIMIT - results.size).map { locator ->
                    val context = listOfNotNull(locator.text.before?.takeLast(42), locator.text.highlight, locator.text.after?.take(42))
                        .joinToString("").trim().ifBlank { locator.title ?: query }
                    TextTarget(locator.locations.position ?: 0, context, printedPlace(locator, texts).toJSON().toString())
                }
            }
            return results
        } finally {
            iterator.close()
        }
    }

    /**
     * The place of a search result as the page can find it again: the search reads a chapter
     * without its furigana, and the page holds them.
     */
    private suspend fun printedPlace(found: Locator, texts: MutableMap<Url, SearchText?>): Locator {
        if (found.href !in texts) {
            texts[found.href] = publication.get(found.href)?.let { resource ->
                try {
                    resource.read().getOrNull()?.decodeToString()
                } finally {
                    resource.close()
                }
            }?.let(::searchText)?.takeIf { it.aided }
        }
        val text = texts[found.href] ?: return found
        val printed = text.printed(found.text.highlight ?: return found, found.locations.progression ?: return found)
        return found.copy(text = printed ?: return found)
    }

    override fun close() = publication.close()

    companion object {
        @OptIn(ExperimentalReadiumApi::class)
        private val searchWithoutAids = StringSearchService.createDefaultFactory(extractorFactory = SearchTextExtractorFactory())

        suspend fun open(context: Context, uri: Uri): EpubDocument {
            val url = uri.toAbsoluteUrl() ?: throw IOException("EPUB URI unavailable")
            val offline = object : HttpClient {
                override suspend fun stream(request: org.readium.r2.shared.util.http.HttpRequest) =
                    Try.failure(HttpError.IO(IOException("Network resources are disabled")))
            }
            val asset = AssetRetriever(context.contentResolver, offline).retrieve(url)
                .getOrElse { throw IOException(it.message) }
            val gate = PageGate()
            val publication = try {
                PublicationOpener(EpubParser()).open(
                    asset,
                    allowUserInteraction = false,
                    onCreatePublication = {
                        hyphenatePages(gate)
                        servicesBuilder.searchServiceFactory = searchWithoutAids
                        // The positions are the same for an unchanged file: take them from its cache
                        // instead of reading every chapter again.
                        val keptPositions = EpubPositionsCache.forBook(
                            context, uri, manifest.readingOrder.map { it.url().toString() },
                        )
                        if (keptPositions != null) {
                            val enginePositions = servicesBuilder.positionsServiceFactory
                            servicesBuilder.positionsServiceFactory = { services ->
                                val engine = enginePositions?.invoke(services) as? PositionsService
                                val cached = keptPositions.read()
                                if (engine == null && cached == null) null
                                else CachedPositionsService(engine, cached, keptPositions::write)
                            }
                        }
                    },
                )
                    .getOrElse { throw IOException(it.message) }
            } catch (error: Exception) {
                asset.close()
                throw error
            }
            try {
                if (publication.isRestricted) throw IOException("EPUB is restricted")
                val positions = publication.positions()
                val flows = try {
                    publication.writingFlows()
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    WritingFlows()
                }
                if (positions.isEmpty()) throw IOException("EPUB has no reading positions")
                val firstPosition = positions.asReversed().associateBy { it.href }
                val chapterLinks = publication.tableOfContents.flatMap { it.withChildren() }.mapNotNull { link ->
                    val locator = publication.locatorFromLink(link) ?: return@mapNotNull null
                    val position = firstPosition[locator.href]?.locations?.position ?: return@mapNotNull null
                    val label = link.title?.takeUnless { it.isBlank() } ?: return@mapNotNull null
                    DocumentChapter(label, position) to locator
                }
                val timelineChapters = chapterLinks.distinctBy { it.first.page }
                return EpubDocument(
                    publication, positions, timelineChapters.associate { (chapter, locator) -> chapter.page to locator },
                    chapterLinks.map { (chapter, locator) -> chapter.title to locator },
                    DocumentTimeline(positions.size, timelineChapters.map { it.first }.sortedBy { it.page }, emptyList()),
                    flows,
                    gate,
                )
            } catch (error: Exception) {
                publication.close()
                throw error
            }
        }
    }
}


private fun org.readium.r2.shared.publication.Link.withChildren(): List<org.readium.r2.shared.publication.Link> =
    listOf(this) + children.flatMap { it.withChildren() }

/** The position, from 1, that lies [within] a file's share of the book's positions, which count from 0 in [file]. */
internal fun positionAt(file: IntRange, within: Double): Int {
    val count = file.last - file.first + 1
    return file.first + (within * count).toInt().coerceIn(0, count - 1) + 1
}
