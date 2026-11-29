package io.github.zaryob.fumiha.convert

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.Base64
import java.util.zip.ZipFile

internal data class Fb2Summary(val metadata: ConvertedMetadata, val coverBytes: ByteArray?, val documents: Int, val tocEntries: Int)

/**
 * Converts FictionBook 2 (FB2 and zipped FB2) into an EPUB: sections become documents, notes keep
 * their links, and poems, epigraphs, citations, tables and images keep their structure.
 */
internal object Fb2ToEpub {
    fun convert(source: File, target: File): Fb2Summary {
        val xml = readFb2(source)
        val temporary = File(target.parentFile, target.name + ".part")
        try {
            val summary = temporary.outputStream().buffered().use { out -> convert(xml, out) }
            if (!temporary.renameTo(target)) throw IOException("Cannot store converted book")
            return summary
        } finally {
            temporary.delete()
        }
    }

    fun readFb2(file: File): Document {
        val zipped = file.inputStream().use { val h = ByteArray(4); it.read(h) == 4 && h[0] == 'P'.code.toByte() && h[1] == 'K'.code.toByte() }
        return if (zipped) ZipFile(file).use { zip ->
            val entry = zip.entries().asSequence().firstOrNull { !it.isDirectory && it.name.endsWith(".fb2", ignoreCase = true) }
                ?: zip.entries().asSequence().firstOrNull { !it.isDirectory } ?: throw IOException("Empty FB2 archive")
            zip.getInputStream(entry).use(::parse)
        } else file.inputStream().buffered().use(::parse)
    }

    private fun parse(stream: InputStream): Document {
        val bytes = stream.readBytes()
        // jsoup reads the charset from the XML declaration (windows-1251 is common in FB2).
        return Jsoup.parse(ByteArrayInputStream(bytes), null, "", Parser.xmlParser())
    }

    fun metadata(fb2: Document): ConvertedMetadata {
        val info = fb2.selectFirst("description > title-info")
        val publish = fb2.selectFirst("description > publish-info")
        val authors = info?.children()?.filter { it.normalName() == "author" }.orEmpty().mapNotNull { author ->
            listOf("first-name", "middle-name", "last-name").mapNotNull { author.child(it)?.text()?.trim() }
                .filter(String::isNotEmpty).joinToString(" ").ifEmpty { author.child("nickname")?.text()?.trim().orEmpty() }
                .takeIf(String::isNotEmpty)
        }
        val sequence = info?.children()?.firstOrNull { it.normalName() == "sequence" }
        return ConvertedMetadata(
            title = info?.child("book-title")?.text()?.trim().orEmpty(),
            authors = authors,
            language = info?.child("lang")?.text()?.trim().orEmpty(),
            publisher = publish?.child("publisher")?.text()?.trim().orEmpty(),
            description = info?.child("annotation")?.text()?.trim().orEmpty(),
            identifier = publish?.child("isbn")?.text()?.trim()?.takeIf(String::isNotEmpty)?.let { "urn:isbn:$it" }
                ?: fb2.selectFirst("description > document-info > id")?.text()?.trim()?.takeIf(String::isNotEmpty)?.let { "urn:fb2:$it" }.orEmpty(),
            date = info?.child("date")?.let { it.attr("value").ifBlank { it.text() } }?.trim().orEmpty(),
            subjects = info?.children()?.filter { it.normalName() == "genre" }.orEmpty().map { it.text().trim() }.filter(String::isNotEmpty).distinct().take(8),
            series = sequence?.attr("name")?.trim().orEmpty(),
            seriesIndex = sequence?.attr("number")?.trim()?.toDoubleOrNull() ?: 0.0,
        )
    }

    fun convert(fb2: Document, out: java.io.OutputStream): Fb2Summary {
        val metadata = metadata(fb2)
        val builder = EpubBuilder(metadata, out)
        // Pictures are decoded one at a time as they are written, not all of them up front.
        val binaryElements = fb2.select("binary").associateBy { it.attr("id") }
        fun binary(id: String): ByteArray? = binaryElements[id]?.let { element ->
            runCatching { Base64.getMimeDecoder().decode(element.wholeText().trim()) }.getOrNull()
        }
        val imageHrefs = linkedMapOf<String, String>()
        fun image(reference: String): String? {
            val id = reference.removePrefix("#")
            imageHrefs[id]?.let { return "../$it" }
            val data = binary(id)?.takeIf { it.isNotEmpty() } ?: return null
            val (type, extension) = imageMediaType(data) ?: return null
            val href = "images/" + safeName(id.substringBeforeLast('.')) + "-" + imageHrefs.size + "." + extension
            builder.addResource(href, type, data)
            imageHrefs[id] = href
            return "../$href"
        }

        val bodies = fb2.children().firstOrNull { it.normalName() == "fictionbook" }?.children()
            ?.filter { it.normalName() == "body" }.orEmpty()
            .ifEmpty { fb2.select("body").toList() }
        val main = bodies.firstOrNull { it.attr("name").isBlank() } ?: bodies.firstOrNull()
        val noteBodies = bodies.filter { it !== main }

        // Each top-level section of the main body is a document; notes get a document of their own.
        class Unit(val name: String, val nodes: List<Element>, val notes: Boolean, val title: String = "")
        val units = mutableListOf<Unit>()
        if (main != null) {
            val leading = main.children().takeWhile { it.normalName() != "section" }
            val sections = main.children().filter { it.normalName() == "section" }
            if (leading.isNotEmpty()) units += Unit("text/part%04d.xhtml".format(units.size + 1), leading, false)
            sections.forEach { units += Unit("text/part%04d.xhtml".format(units.size + 1), listOf(it), false) }
            main.children().dropWhile { it.normalName() != "section" }.filter { it.normalName() != "section" }.takeIf { it.isNotEmpty() }?.let {
                units += Unit("text/part%04d.xhtml".format(units.size + 1), it, false)
            }
        }
        noteBodies.forEachIndexed { i, body -> units += Unit("text/notes%02d.xhtml".format(i + 1), listOf(body), true) }
        if (units.isEmpty()) throw IOException("FB2 has no body")

        val owner = hashMapOf<String, String>()
        for (unit in units) for (node in unit.nodes) {
            if (node.id().isNotEmpty()) owner[node.id()] = unit.name
            node.select("[id]").forEach { owner[it.id()] = unit.name }
        }

        val nav = mutableListOf<NavPoint>()
        var headingCounter = 0
        for (unit in units) {
            val document = Document.createShell("")
            val lang = metadata.language
            if (lang.isNotBlank()) document.selectFirst("html")!!.attr("lang", lang).attr("xml:lang", lang)
            document.head().appendElement("link").attr("rel", "stylesheet").attr("type", "text/css").attr("href", "../styles/fb2.css")
            val context = Context(unit.name, owner, ::image, nav, unit.notes) { "fb2-h" + headingCounter++ }
            for (node in unit.nodes) {
                if (unit.notes) {
                    val wrapper = document.body().appendElement("section").addClass("notes")
                    node.children().forEach { convertBlock(it, wrapper, context, depth = 1) }
                } else convertBlock(node, document.body(), context, depth = 1)
            }
            if (document.title().isBlank()) document.title(nav.lastOrNull { it.href.startsWith(unit.name) }?.title ?: metadata.title)
            builder.addXhtml(unit.name, EpubBuilder.serializeXhtml(document), inSpine = true)
        }
        builder.addResource("styles/fb2.css", "text/css", CSS.toByteArray())
        builder.nav = nav
        val coverId = fb2.selectFirst("description > title-info > coverpage")?.children()?.firstOrNull()?.let(::href)
        val coverBytes = coverId?.removePrefix("#")?.let(::binary)?.takeIf { it.isNotEmpty() }
        coverId?.let(::image)?.let { builder.coverHref = it.removePrefix("../") }
        builder.finish()
        return Fb2Summary(metadata, coverBytes, units.size, nav.size)
    }

    private class Context(
        val file: String,
        val owner: Map<String, String>,
        val image: (String) -> String?,
        val nav: MutableList<NavPoint>,
        val notes: Boolean,
        val nextId: () -> String,
    )

    private fun convertBlock(source: Element, target: Element, context: Context, depth: Int) {
        when (source.normalName()) {
            "section" -> {
                val section = target.appendElement("section")
                copyId(source, section)
                if (context.notes && source.id().isNotEmpty()) section.attr("epub:type", "footnote")
                source.children().forEach { convertBlock(it, section, context, depth + 1) }
            }
            "title" -> {
                val level = depth.coerceIn(1, 6)
                val heading = target.appendElement("h$level")
                copyId(source, heading)
                source.children().forEachIndexed { i, p ->
                    if (i > 0) heading.appendElement("br")
                    convertInline(p, heading, context)
                }
                if (source.children().isEmpty()) convertInline(source, heading, context)
                val text = heading.text().trim()
                if (text.isNotEmpty() && !context.notes) {
                    val id = target.id().takeIf { target.normalName() == "section" && it.isNotEmpty() }
                        ?: heading.id().ifEmpty { context.nextId().also(heading::id) }
                    context.nav += NavPoint(text.take(160), context.file + "#" + id, depth)
                }
            }
            "p" -> convertInline(source, target.appendElement("p").also { copyId(source, it) }, context)
            "subtitle" -> convertInline(source, target.appendElement("p").addClass("subtitle").also { copyId(source, it) }, context)
            "text-author" -> convertInline(source, target.appendElement("p").addClass("text-author"), context)
            "empty-line" -> target.appendElement("p").addClass("empty-line").appendChild(TextNode(" "))
            "epigraph" -> blockContainer(source, target.appendElement("blockquote").addClass("epigraph"), context, depth)
            "cite" -> blockContainer(source, target.appendElement("blockquote").addClass("cite"), context, depth)
            "annotation" -> blockContainer(source, target.appendElement("div").addClass("annotation"), context, depth)
            "poem" -> blockContainer(source, target.appendElement("div").addClass("poem"), context, depth)
            "stanza" -> blockContainer(source, target.appendElement("div").addClass("stanza"), context, depth)
            "v" -> convertInline(source, target.appendElement("p").addClass("verse"), context)
            "date" -> convertInline(source, target.appendElement("p").addClass("date"), context)
            "image" -> {
                val src = href(source)?.let(context.image) ?: return
                val figure = target.appendElement("div").addClass("image")
                copyId(source, figure)
                figure.appendElement("img").attr("src", src).attr("alt", source.attr("alt"))
                source.attr("title").takeIf(String::isNotBlank)?.let { figure.appendElement("p").addClass("caption").text(it) }
            }
            "table" -> {
                val table = target.appendElement("table")
                copyId(source, table)
                for (row in source.children().filter { it.normalName() == "tr" }) {
                    val tr = table.appendElement("tr")
                    for (cell in row.children()) {
                        val td = tr.appendElement(if (cell.normalName() == "th") "th" else "td")
                        listOf("colspan", "rowspan", "align").forEach { a -> cell.attr(a).takeIf(String::isNotBlank)?.let { td.attr(a, it) } }
                        convertInline(cell, td, context)
                    }
                }
            }
            "body" -> source.children().forEach { convertBlock(it, target, context, depth) }
            else -> if (source.children().isNotEmpty()) blockContainer(source, target.appendElement("div"), context, depth)
            else if (source.text().isNotBlank()) convertInline(source, target.appendElement("p"), context)
        }
    }

    private fun blockContainer(source: Element, target: Element, context: Context, depth: Int) {
        copyId(source, target)
        source.children().forEach { convertBlock(it, target, context, depth) }
    }

    private fun convertInline(source: Element, target: Element, context: Context) {
        for (node in source.childNodes()) convertInlineNode(node, target, context)
    }

    private fun convertInlineNode(node: Node, target: Element, context: Context) {
        if (node is TextNode) {
            target.appendText(node.text())
            return
        }
        val element = node as? Element ?: return
        val mapped = when (element.normalName()) {
            "strong" -> "strong"
            "emphasis" -> "em"
            "strikethrough" -> "s"
            "sub" -> "sub"
            "sup" -> "sup"
            "code" -> "code"
            "style" -> "span"
            "a" -> {
                val link = href(element).orEmpty()
                val a = target.appendElement("a")
                if (link.startsWith("#")) {
                    val id = link.removePrefix("#")
                    val file = context.owner[id]
                    if (file != null) a.attr("href", relative(context.file, file) + "#" + safeId(id))
                    if (element.attr("type") == "note") a.attr("epub:type", "noteref").addClass("noteref")
                } else if (link.isNotBlank()) a.attr("href", link)
                convertInline(element, a, context)
                return
            }
            "image" -> {
                href(element)?.let(context.image)?.let { target.appendElement("img").addClass("inline").attr("src", it).attr("alt", "") }
                return
            }
            "p", "v", "subtitle", "text-author" -> {
                // Block content where inline is expected: keep the words, separated.
                if (target.childNodeSize() > 0) target.appendElement("br")
                convertInline(element, target, context)
                return
            }
            else -> {
                convertInline(element, target, context)
                return
            }
        }
        val out = target.appendElement(mapped)
        copyId(element, out)
        convertInline(element, out, context)
    }

    private fun copyId(source: Element, target: Element) {
        if (source.id().isNotBlank() && !target.hasAttr("id")) target.attr("id", safeId(source.id()))
    }

    private fun href(element: Element): String? =
        element.attributes().firstOrNull { it.key == "href" || it.key.endsWith(":href") }?.value?.trim()?.takeIf(String::isNotEmpty)

    private fun relative(from: String, to: String) = if (from.substringBeforeLast('/') == to.substringBeforeLast('/')) to.substringAfterLast('/') else "../$to"

    private fun safeName(text: String) = text.replace(Regex("[^A-Za-z0-9_-]"), "_").take(48).ifEmpty { "image" }

    // FB2 ids are XML ids already; only whitespace has to go.
    private fun safeId(text: String) = text.replace(Regex("\\s"), "_")

    private fun Element.child(name: String): Element? = children().firstOrNull { it.normalName() == name }

    private const val CSS = """
section.notes section { margin-bottom: 1em; }
.subtitle { text-align: center; font-weight: bold; margin: 1em 0; text-indent: 0; }
.empty-line { margin: 0; }
blockquote.epigraph { margin: 1em 0 1em 30%; font-style: italic; }
blockquote.cite { margin: 1em 2em; }
.text-author { text-align: right; font-style: italic; text-indent: 0; }
.poem { margin: 1em 0 1em 2em; }
.stanza { margin: 0.8em 0; }
.verse { margin: 0; text-indent: 0; }
.date { text-align: right; font-style: italic; text-indent: 0; }
.image { text-align: center; margin: 1em 0; text-indent: 0; }
.image img { max-width: 100%; height: auto; }
.caption { text-align: center; font-size: 0.9em; text-indent: 0; }
img.inline { height: 1em; vertical-align: middle; }
a.noteref { vertical-align: super; font-size: 0.75em; line-height: 0; text-decoration: none; }
h1, h2, h3, h4, h5, h6 { text-align: center; text-indent: 0; }
table { border-collapse: collapse; margin: 1em auto; }
td, th { border: 1px solid; padding: 0.2em 0.4em; }
"""
}
