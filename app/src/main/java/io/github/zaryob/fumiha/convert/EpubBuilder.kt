package io.github.zaryob.fumiha.convert

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Entities
import org.jsoup.parser.Parser
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Book data shared by every format the reader turns into an EPUB before opening it. */
internal data class ConvertedMetadata(
    val title: String = "",
    val authors: List<String> = emptyList(),
    val language: String = "",
    val publisher: String = "",
    val description: String = "",
    val identifier: String = "",
    val date: String = "",
    val subjects: List<String> = emptyList(),
    val series: String = "",
    val seriesIndex: Double = 0.0,
)

internal data class NavPoint(val title: String, val href: String, val depth: Int)

/**
 * Writes a minimal EPUB 3 package. Text documents are passed as HTML of any quality: they are
 * re-serialised as well-formed XHTML so that Readium (and the WebView in XML mode) accept them.
 *
 * Each document and resource goes into the archive as soon as it is added, so a book's images and
 * text are not all held in memory at once; the package file and the table of contents, which list
 * them, follow in [finish]. Only the mimetype has to come first in an EPUB archive.
 */
internal class EpubBuilder(private val metadata: ConvertedMetadata, stream: OutputStream) {
    private class Item(val id: String, val href: String, val mediaType: String, val properties: String? = null)

    private val items = mutableListOf<Item>()
    private val spine = mutableListOf<String>()
    private val usedHrefs = hashSetOf<String>()
    private val zip = ZipOutputStream(stream)
    var nav: List<NavPoint> = emptyList()
    var coverHref: String? = null

    init {
        val mimetype = "application/epub+zip".toByteArray(Charsets.US_ASCII)
        zip.putNextEntry(ZipEntry("mimetype").apply {
            method = ZipEntry.STORED
            size = mimetype.size.toLong()
            compressedSize = size
            crc = CRC32().apply { update(mimetype) }.value
        })
        zip.write(mimetype)
        zip.closeEntry()
        zip.entry("META-INF/container.xml", CONTAINER.toByteArray())
    }

    /** Adds a text document; [html] may be tag soup ([xml] = false) or XHTML-ish ([xml] = true). */
    fun addDocument(href: String, html: String, xml: Boolean = false, title: String = "") {
        val document = if (xml) Jsoup.parse(html, "", Parser.xmlParser()).let(::xmlToHtmlDocument)
        else Jsoup.parse(html)
        if (document.title().isBlank() && title.isNotBlank()) document.title(title)
        addXhtml(href, serializeXhtml(document), inSpine = true)
    }

    fun addXhtml(href: String, xhtml: String, inSpine: Boolean, properties: String? = null) {
        val id = add(href, "application/xhtml+xml", xhtml.toByteArray(Charsets.UTF_8), properties)
        if (inSpine) spine += id
    }

    fun addResource(href: String, mediaType: String, bytes: ByteArray, properties: String? = null): String {
        add(href, mediaType, bytes, properties)
        return href
    }

    fun hasResource(href: String) = href in usedHrefs

    private fun add(href: String, mediaType: String, bytes: ByteArray, properties: String?): String {
        require(usedHrefs.add(href)) { "Duplicate EPUB entry $href" }
        val id = "i" + items.size
        zip.entry("OEBPS/$href", bytes)
        items += Item(id, href, mediaType, properties)
        return id
    }

    /** Writes the cover page, the table of contents and the package file, and closes the archive. */
    fun finish() {
        addCoverPage()
        zip.entry("OEBPS/nav.xhtml", buildNav().toByteArray())
        zip.entry("OEBPS/content.opf", buildOpf().toByteArray())
        // Closes the stream it was given too, as writing the whole book at once did.
        zip.close()
    }

    private fun ZipOutputStream.entry(name: String, bytes: ByteArray) {
        putNextEntry(ZipEntry(name))
        write(bytes)
        closeEntry()
    }

    /** Opens the book on its cover, as Kindle and most EPUBs do. */
    private fun addCoverPage() {
        val cover = coverHref ?: return
        if (hasResource(COVER_PAGE)) return
        val page = """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE html>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops"><head><meta charset="utf-8" /><title>${esc(metadata.title)}</title>
<style>html, body { margin: 0; padding: 0; height: 100%; text-align: center; } img { max-width: 100%; max-height: 98vh; height: auto; }</style>
</head><body epub:type="cover"><img src="../${esc(cover)}" alt="${esc(metadata.title)}" /></body></html>"""
        val id = add(COVER_PAGE, "application/xhtml+xml", page.toByteArray(Charsets.UTF_8), null)
        spine.add(0, id)
    }

    private fun buildOpf(): String = buildString {
        val language = metadata.language.ifBlank { "und" }
        append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
        append("""<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="uid" xml:lang="${esc(language)}">""")
        append("""<metadata xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:opf="http://www.idpf.org/2007/opf">""")
        append("<dc:identifier id=\"uid\">").append(esc(metadata.identifier.ifBlank { "urn:fumiha:" + metadata.title.hashCode().toUInt() })).append("</dc:identifier>")
        append("<dc:title>").append(esc(metadata.title.ifBlank { "Untitled" })).append("</dc:title>")
        append("<dc:language>").append(esc(language)).append("</dc:language>")
        metadata.authors.filter(String::isNotBlank).forEach { append("<dc:creator>").append(esc(it)).append("</dc:creator>") }
        if (metadata.publisher.isNotBlank()) append("<dc:publisher>").append(esc(metadata.publisher)).append("</dc:publisher>")
        if (metadata.description.isNotBlank()) append("<dc:description>").append(esc(metadata.description)).append("</dc:description>")
        if (metadata.date.isNotBlank()) append("<dc:date>").append(esc(metadata.date)).append("</dc:date>")
        metadata.subjects.filter(String::isNotBlank).forEach { append("<dc:subject>").append(esc(it)).append("</dc:subject>") }
        append("<meta property=\"dcterms:modified\">2000-01-01T00:00:00Z</meta>")
        if (metadata.series.isNotBlank()) {
            append("<meta name=\"calibre:series\" content=\"").append(esc(metadata.series)).append("\"/>")
            if (metadata.seriesIndex > 0) {
                append("<meta name=\"calibre:series_index\" content=\"").append(metadata.seriesIndex).append("\"/>")
            }
        }
        val cover = coverHref?.let { href -> items.firstOrNull { it.href == href } }
        if (cover != null) append("<meta name=\"cover\" content=\"").append(cover.id).append("\"/>")
        append("</metadata><manifest>")
        append("<item id=\"nav\" href=\"nav.xhtml\" media-type=\"application/xhtml+xml\" properties=\"nav\"/>")
        for (item in items) {
            val properties = listOfNotNull(item.properties, "cover-image".takeIf { item === cover }).joinToString(" ")
            append("<item id=\"").append(item.id).append("\" href=\"").append(esc(item.href))
                .append("\" media-type=\"").append(item.mediaType).append('"')
            if (properties.isNotEmpty()) append(" properties=\"").append(properties).append('"')
            append("/>")
        }
        append("</manifest><spine>")
        spine.forEach { append("<itemref idref=\"").append(it).append("\"/>") }
        append("</spine></package>")
    }

    private class NavNode(val point: NavPoint, val children: MutableList<NavNode> = mutableListOf())

    private fun buildNav(): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
        append("""<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops"><head><title>""")
        append(esc(metadata.title)).append("</title></head><body><nav epub:type=\"toc\" id=\"toc\"><ol>")
        // A point nests under the closest earlier point with a smaller depth, so skipped levels still nest.
        val roots = mutableListOf<NavNode>()
        val stack = ArrayDeque<NavNode>()
        for (point in nav.filter { it.title.isNotBlank() && it.href.isNotBlank() }) {
            while (stack.isNotEmpty() && stack.last().point.depth >= point.depth) stack.removeLast()
            val node = NavNode(point)
            (stack.lastOrNull()?.children ?: roots) += node
            stack.addLast(node)
        }
        fun emit(node: NavNode) {
            append("<li><a href=\"").append(esc(node.point.href)).append("\">").append(esc(node.point.title)).append("</a>")
            if (node.children.isNotEmpty()) {
                append("<ol>")
                node.children.forEach(::emit)
                append("</ol>")
            }
            append("</li>")
        }
        roots.forEach(::emit)
        if (roots.isEmpty() && spine.isNotEmpty()) {
            append("<li><a href=\"").append(esc(items.first { it.id == spine.first() }.href)).append("\">")
                .append(esc(metadata.title.ifBlank { "Start" })).append("</a></li>")
        }
        append("</ol></nav></body></html>")
    }

    companion object {
        private const val COVER_PAGE = "text/cover.xhtml"
        private const val CONTAINER = """<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>"""

        fun esc(text: String): String = buildString(text.length) {
            for (c in text) when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                else -> if (c.code < 0x20 && c != '\n' && c != '\t' && c != '\r') Unit else append(c)
            }
        }

        /** Serialises a parsed HTML document as XHTML 1.1-compatible markup. */
        fun serializeXhtml(document: Document): String {
            document.outputSettings()
                .syntax(Document.OutputSettings.Syntax.xml)
                .escapeMode(Entities.EscapeMode.xhtml)
                .charset(Charsets.UTF_8)
                .prettyPrint(false)
            val html = document.selectFirst("html") ?: document.appendElement("html")
            html.attr("xmlns", "http://www.w3.org/1999/xhtml")
            // XHTML links target ids; old books mark anchors with name only.
            document.select("a[name]:not([id])").forEach { it.attr("id", it.attr("name")) }
            // Attributes whose names are not valid XML names would break the XHTML parser.
            for (element in document.getAllElements()) {
                val bad = element.attributes().asList().filter { attribute ->
                    val key = attribute.key
                    !XML_NAME.matches(key) || ':' in key && key.substringBefore(':') !in KNOWN_PREFIXES
                }
                bad.forEach { element.removeAttr(it.key) }
            }
            if (html.selectFirst("[epub:type]") != null) html.attr("xmlns:epub", "http://www.idpf.org/2007/ops")
            if (html.selectFirst("[xlink:href]") != null) html.attr("xmlns:xlink", "http://www.w3.org/1999/xlink")
            val head = document.head()
            if (head.selectFirst("meta[charset]") == null) head.prependElement("meta").attr("charset", "utf-8")
            val title = head.selectFirst("title") ?: head.appendElement("title")
            if (title.text().isBlank()) {
                title.text(document.selectFirst("h1, h2, h3")?.text()?.trim()?.take(120).orEmpty())
            }
            return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<!DOCTYPE html>\n" + html.outerHtml()
        }

        /** Moves an XML-parsed (XHTML) tree into an HTML document so the usual serialisation applies. */
        fun xmlToHtmlDocument(xml: Document): Document {
            val out = Document.createShell("")
            val root = xml.children().firstOrNull { it.normalName() == "html" }
            val head = root?.children()?.firstOrNull { it.normalName() == "head" }
            val body = root?.children()?.firstOrNull { it.normalName() == "body" }
            head?.childNodes()?.toList()?.forEach { out.head().appendChild(it) }
            if (body != null) {
                body.attributes().forEach { out.body().attr(it.key, it.value) }
                body.childNodes().toList().forEach { out.body().appendChild(it) }
            } else {
                (root ?: xml).childNodes().toList().filter { it !== head }.forEach { out.body().appendChild(it) }
            }
            root?.attributes()?.forEach { if (it.key != "xmlns") out.selectFirst("html")!!.attr(it.key, it.value) }
            return out
        }

        private val XML_NAME = Regex("[A-Za-z_][A-Za-z0-9_.:-]*")
        private val KNOWN_PREFIXES = setOf("xml", "xmlns", "epub", "xlink")
    }
}

internal fun imageMediaType(bytes: ByteArray): Pair<String, String>? {
    if (bytes.size < 8) return null
    fun at(i: Int) = bytes[i].toInt() and 0xFF
    return when {
        at(0) == 0xFF && at(1) == 0xD8 && at(2) == 0xFF -> "image/jpeg" to "jpg"
        at(0) == 0x89 && at(1) == 0x50 && at(2) == 0x4E && at(3) == 0x47 -> "image/png" to "png"
        at(0) == 'G'.code && at(1) == 'I'.code && at(2) == 'F'.code -> "image/gif" to "gif"
        at(0) == 'B'.code && at(1) == 'M'.code -> "image/bmp" to "bmp"
        bytes.size > 12 && at(0) == 'R'.code && at(1) == 'I'.code && at(8) == 'W'.code && at(9) == 'E'.code -> "image/webp" to "webp"
        else -> null
    }
}
