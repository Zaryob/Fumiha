package io.github.zaryob.fumiha.data

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.net.URISyntaxException
import java.util.zip.ZipFile

internal data class EpubResource(val path: String, val mime: String)

internal data class EpubPackage(
    val title: String,
    val author: String,
    val covers: List<EpubResource>,
    val series: String = "",
    val seriesIndex: Int = 0,
    val tags: List<String> = emptyList(),
)

private data class ManifestItem(val resource: EpubResource, val isCover: Boolean)

internal fun epubPackage(archive: ZipFile): EpubPackage {
    val container = archive.readEntry("META-INF/container.xml", XML_LIMIT) ?: throw IOException("Missing EPUB container")
    var firstPackage: String? = null
    var opfPackage: String? = null
    container.inputStream().eachTag { tag ->
        if (tag.name == "rootfile") {
            val path = tag.attr("full-path")?.takeIf(String::isNotBlank)
            if (firstPackage == null) firstPackage = path
            if (opfPackage == null && tag.attr("media-type") == OPF_MIME) opfPackage = path
        }
    }

    val path = opfPackage ?: firstPackage ?: throw IOException("Missing EPUB package path")
    val opf = archive.readEntry(path, XML_LIMIT) ?: throw IOException("Missing EPUB package")
    val items = linkedMapOf<String, ManifestItem>()
    var title = ""
    var author = ""
    var legacyCover: String? = null
    var guideCover: String? = null
    var calibreSeries = ""
    var calibreSeriesIndex = 0
    val tags = linkedSetOf<String>()
    val collections = linkedMapOf<String, String>()
    val collectionTypes = mutableMapOf<String, String>()
    val groupPositions = mutableMapOf<String, Int>()
    var anonCollectionSeq = 0
    opf.inputStream().eachTag { tag ->
        when (tag.name) {
            "title" -> if (title.isEmpty()) title = tag.nextText().cleanMetadata()
            "creator" -> if (author.isEmpty()) author = tag.nextText().cleanMetadata()
            "subject" -> {
                val subject = tag.nextText().cleanMetadata().take(48)
                if (subject.isNotBlank() && tags.size < MAX_TAGS) tags.add(subject)
            }
            "meta" -> {
                val name = tag.attr("name")
                val property = tag.attr("property")
                when {
                    name == "cover" -> legacyCover = tag.attr("content")
                    name == "calibre:series" && calibreSeries.isEmpty() ->
                        calibreSeries = tag.attr("content").orEmpty().cleanMetadata()
                    name == "calibre:series_index" && calibreSeriesIndex == 0 ->
                        calibreSeriesIndex = tag.attr("content").orEmpty().parseSeriesIndex()
                    property == "belongs-to-collection" -> {
                        val id = tag.attr("id").orEmpty().ifBlank { "_anon_${anonCollectionSeq++}" }
                        val value = tag.nextText().cleanMetadata()
                        if (value.isNotEmpty()) collections[id] = value
                    }
                    property == "collection-type" -> {
                        val target = tag.attr("refines").orEmpty().removePrefix("#")
                        val value = tag.nextText().cleanMetadata().lowercase()
                        if (target.isNotEmpty() && value.isNotEmpty()) collectionTypes[target] = value
                    }
                    property == "group-position" -> {
                        val target = tag.attr("refines").orEmpty().removePrefix("#")
                        val index = tag.nextText().parseSeriesIndex()
                        if (target.isNotEmpty() && index > 0) groupPositions[target] = index
                    }
                }
            }
            "reference" -> if (tag.attr("type") == "cover") guideCover = tag.attr("href")
            "item" -> {
                val id = tag.attr("id")
                val resourcePath = tag.attr("href")?.let { resolveEpubPath(path, it) }
                if (id != null && resourcePath != null) {
                    val properties = tag.attr("properties").orEmpty().split(WHITESPACE)
                    val resource = EpubResource(resourcePath, tag.attr("media-type").orEmpty())
                    items[id] = ManifestItem(resource, "cover-image" in properties)
                }
            }
        }
    }

    val chosenCollectionId = collections.keys.firstOrNull { collectionTypes[it] == "series" }
        ?: collections.keys.firstOrNull { it !in collectionTypes }
    val resolvedSeries = (chosenCollectionId?.let(collections::get) ?: calibreSeries).trim()
    val resolvedSeriesIndex = when {
        chosenCollectionId != null && (groupPositions[chosenCollectionId] ?: 0) > 0 ->
            groupPositions.getValue(chosenCollectionId)
        resolvedSeries == calibreSeries && calibreSeriesIndex > 0 -> calibreSeriesIndex
        chosenCollectionId != null -> groupPositions[chosenCollectionId] ?: calibreSeriesIndex
        else -> calibreSeriesIndex
    }

    val covers = buildList {
        items.values.filter(ManifestItem::isCover).forEach { add(it.resource) }
        items[legacyCover]?.let { add(it.resource) }
        val guidePath = guideCover?.let { resolveEpubPath(path, it) }
        if (guidePath != null) {
            val declared = items.values.firstOrNull { it.resource.path == guidePath }?.resource
            add(declared ?: EpubResource(guidePath, ""))
        }
    }
    return EpubPackage(title, author, covers, resolvedSeries, resolvedSeriesIndex, tags.toList())
}

internal fun ZipFile.coverCandidates(pkg: EpubPackage): Sequence<String> = sequence {
    for (cover in pkg.covers) {
        if (cover.isMarkup()) yieldAll(embeddedImages(cover.path)) else yield(cover.path)
    }
}.distinct()

private fun EpubResource.isMarkup(): Boolean =
    mime in MARKUP_TYPES || path.substringAfterLast('.').lowercase() in MARKUP_SUFFIXES

private fun ZipFile.embeddedImages(path: String): List<String> {
    val markup = readEntry(path, XML_LIMIT) ?: return emptyList()
    val images = mutableListOf<String>()
    try {
        markup.inputStream().eachTag { tag ->
            if (images.size < MAX_WRAPPED_IMAGES) {
                val href = when {
                    tag.name == "img" && tag.namespace in HTML_NAMESPACES -> tag.attr("src")
                    tag.name == "image" && tag.namespace == SVG_NAMESPACE ->
                        tag.attr("href") ?: tag.getAttributeValue(XLINK_NAMESPACE, "href")
                    else -> null
                }
                href?.let { resolveEpubPath(path, it) }?.let(images::add)
            }
        }
    } catch (_: XmlPullParserException) {
        return emptyList()
    }
    return images
}

private fun resolveEpubPath(documentPath: String, href: String): String? {
    val uri = try {
        URI(href.trim().replace(" ", "%20"))
    } catch (_: URISyntaxException) {
        return null
    }
    if (uri.isAbsolute || uri.rawAuthority != null || uri.rawPath.isNullOrEmpty()) return null
    val relative = uri.path
    if (relative.startsWith('/') || '\\' in relative || '\u0000' in relative) return null
    val segments = ArrayDeque<String>()
    for (segment in (documentPath.substringBeforeLast('/', "") + "/" + relative).split('/')) {
        when (segment) {
            "", "." -> Unit
            ".." -> if (segments.removeLastOrNull() == null) return null
            else -> segments.addLast(segment)
        }
    }
    return segments.joinToString("/")
}

internal fun ZipFile.readEntry(name: String, limit: Int): ByteArray? {
    val entry = getEntry(name) ?: return null
    if (entry.isDirectory || entry.size !in 0..limit.toLong()) return null
    return getInputStream(entry).use { input ->
        val bytes = ByteArray(entry.size.toInt())
        var offset = 0
        while (offset < bytes.size) {
            val count = input.read(bytes, offset, bytes.size - offset)
            if (count < 0) return@use null
            offset += count
        }
        bytes.takeIf { input.read() == -1 }
    }
}

private fun InputStream.eachTag(block: (XmlPullParser) -> Unit) {
    val parser = Xml.newPullParser().apply {
        setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
        setInput(this@eachTag, null)
    }
    while (parser.next() != XmlPullParser.END_DOCUMENT) {
        if (parser.eventType == XmlPullParser.START_TAG) block(parser)
    }
}

private fun XmlPullParser.attr(name: String): String? = getAttributeValue(null, name)

private fun String.cleanMetadata(): String = trim().replace(WHITESPACE, " ").take(512)
private fun String.parseSeriesIndex(): Int =
    trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }?.let { kotlin.math.round(it).toInt() } ?: 0

private val WHITESPACE = Regex("\\s+")
private const val MAX_TAGS = 8
private val MARKUP_TYPES = setOf("application/xhtml+xml", "text/html", "image/svg+xml")
private val MARKUP_SUFFIXES = setOf("xhtml", "html", "htm", "svg")
private val HTML_NAMESPACES = setOf("", "http://www.w3.org/1999/xhtml")
private const val OPF_MIME = "application/oebps-package+xml"
private const val SVG_NAMESPACE = "http://www.w3.org/2000/svg"
private const val XLINK_NAMESPACE = "http://www.w3.org/1999/xlink"
private const val XML_LIMIT = 2 * 1024 * 1024
private const val MAX_WRAPPED_IMAGES = 8
