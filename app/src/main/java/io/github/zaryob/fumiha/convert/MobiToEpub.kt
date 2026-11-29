package io.github.zaryob.fumiha.convert

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.parser.Parser
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.Inflater

internal data class MobiSummary(
    val metadata: ConvertedMetadata,
    val coverBytes: ByteArray?,
    val kf8: Boolean,
    val parts: Int,
    val tocEntries: Int,
    val images: Int,
)

/**
 * Converts Mobipocket (MOBI 6, PRC, AZW) and Kindle Format 8 (AZW3, KF8 and hybrid MOBI) books
 * into an EPUB so they are read by the same engine as EPUBs: styles, images, links, the table of
 * contents, search, selection and read-aloud all come along.
 */
internal object MobiToEpub {
    fun convert(source: ByteArray, target: File): MobiSummary = convert(MobiFile(source), target)

    /** Reads [source] through a memory map rather than copying the whole book into memory first. */
    fun convert(source: File, target: File): MobiSummary = convert(MobiFile(PalmDatabase.map(source)), target)

    private fun convert(mobi: MobiFile, target: File): MobiSummary {
        val temporary = File(target.parentFile, target.name + ".part")
        try {
            val summary = temporary.outputStream().buffered().use { out -> convert(mobi, out) }
            if (!temporary.renameTo(target)) throw MobiFormatException("Cannot store converted book")
            return summary
        } finally {
            temporary.delete()
        }
    }

    fun convert(mobi: MobiFile, out: java.io.OutputStream): MobiSummary {
        val kf8 = mobi.kf8
        val header = kf8 ?: mobi.mobi6
        val metadata = metadata(mobi, header)
        val builder = EpubBuilder(metadata, out)
        val resources = Resources(mobi.db, mobi.firstResource)
        val cover = header.exthInt(201)?.takeIf { it >= 0 }?.let(resources::image)
        val converted = if (kf8 != null) Kf8Book(mobi.db, kf8, resources).build(builder)
        else Mobi6Book(mobi.db, mobi.mobi6, resources).build(builder)
        resources.flush(builder)
        if (cover != null) builder.coverHref = cover.removePrefix("../")
        builder.finish()
        return MobiSummary(metadata, header.exthInt(201)?.let(resources::bytes), kf8 != null, converted.first, converted.second, resources.count)
    }

    fun metadata(mobi: MobiFile, header: MobiHeader = mobi.kf8 ?: mobi.mobi6): ConvertedMetadata {
        val title = header.exthString(503) ?: header.title.ifBlank { mobi.db.name }
        val language = header.exthString(524) ?: localeLanguage(header.locale)
        return ConvertedMetadata(
            title = cleanText(title),
            authors = header.exthStrings(100).flatMap { splitAuthors(it) }.map(::cleanText).distinct(),
            language = language,
            publisher = cleanText(header.exthString(101).orEmpty()),
            description = header.exthString(103)?.let { Jsoup.parse(it).text() }.orEmpty(),
            identifier = header.exthString(104)?.let { "urn:isbn:$it" } ?: header.exthString(113)?.let {
                if (UUID.matches(it)) "urn:uuid:$it" else "urn:asin:$it"
            }.orEmpty(),
            date = header.exthString(106).orEmpty(),
            subjects = header.exthStrings(105).map(::cleanText).filter { it.length <= 64 }.distinct().take(12),
        )
    }

    private fun splitAuthors(raw: String): List<String> =
        raw.split('&', ';').map(String::trim).filter(String::isNotEmpty).ifEmpty { listOf(raw) }

    private fun cleanText(text: String) = text.replace('\u0000', ' ').replace(Regex("\\s+"), " ").trim()

    private fun localeLanguage(locale: Int): String {
        if (locale == MobiHeader.NONE) return ""
        return LANGUAGES[locale and 0xFF].orEmpty()
    }

    private val UUID = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")

    private val LANGUAGES = mapOf(
        1 to "ar", 2 to "bg", 3 to "ca", 4 to "zh", 5 to "cs", 6 to "da", 7 to "de", 8 to "el", 9 to "en",
        10 to "es", 11 to "fi", 12 to "fr", 13 to "he", 14 to "hu", 15 to "is", 16 to "it", 17 to "ja",
        18 to "ko", 19 to "nl", 20 to "no", 21 to "pl", 22 to "pt", 24 to "ro", 25 to "ru", 26 to "hr",
        27 to "sk", 28 to "sq", 29 to "sv", 30 to "th", 31 to "tr", 32 to "ur", 33 to "id", 34 to "uk",
        35 to "be", 36 to "sl", 37 to "et", 38 to "lv", 39 to "lt", 41 to "fa", 42 to "vi", 43 to "hy",
        44 to "az", 45 to "eu", 47 to "mk", 54 to "af", 55 to "ka", 57 to "hi", 62 to "ms",
    )
}

/** Images and fonts kept after the text records; added to the EPUB only when referenced. */
private class Resources(private val db: PalmDatabase, private val first: Int) {
    private val used = linkedMapOf<Int, Pair<String, String>>()
    val count get() = used.size

    fun bytes(index: Int): ByteArray? {
        val record = first + index
        if (first < 0 || record !in 0 until db.recordCount) return null
        return db.record(record)
    }

    /** Returns the path of resource [index] (0-based) relative to a text document. */
    fun image(index: Int): String? {
        used[index]?.let { return "../" + it.first }
        val data = bytes(index) ?: return null
        val (_, extension) = imageMediaType(data) ?: return null
        val href = "images/image%05d.%s".format(index + 1, extension)
        used[index] = href to "image"
        return "../$href"
    }

    fun font(index: Int): String? {
        used[index]?.let { return "../" + it.first }
        val data = bytes(index) ?: return null
        if (data.size < 24 || String(data, 0, 4, Charsets.ISO_8859_1) != "FONT") return image(index)
        val font = decodeFont(data) ?: return null
        val extension = when {
            font.size > 4 && font[0] == 'O'.code.toByte() && font[1] == 'T'.code.toByte() -> "otf"
            font.size > 4 && font[0] == 'w'.code.toByte() && font[1] == 'O'.code.toByte() -> "woff"
            else -> "ttf"
        }
        val href = "fonts/font%05d.%s".format(index + 1, extension)
        used[index] = href to "font"
        fonts[index] = font
        return "../$href"
    }

    /** Any resource: fonts are recognised by their FONT header. */
    fun embed(index: Int): String? {
        val data = bytes(index) ?: return null
        return if (data.size >= 4 && String(data, 0, 4, Charsets.ISO_8859_1) == "FONT") font(index) else image(index)
    }

    private val fonts = hashMapOf<Int, ByteArray>()

    fun flush(builder: EpubBuilder) {
        for ((index, entry) in used) {
            val (href, kind) = entry
            if (builder.hasResource(href)) continue
            if (kind == "font") {
                val type = when (href.substringAfterLast('.')) { "otf" -> "font/otf"; "woff" -> "font/woff"; else -> "font/ttf" }
                builder.addResource(href, type, fonts.getValue(index))
            } else {
                val data = bytes(index) ?: continue
                builder.addResource(href, imageMediaType(data)?.first ?: continue, data)
            }
        }
    }

    private fun decodeFont(data: ByteArray): ByteArray? = runCatching {
        val flags = u32(data, 8).toInt()
        val dataStart = u32(data, 12).toInt()
        val xorLength = u32(data, 16).toInt()
        val xorStart = u32(data, 20).toInt()
        var font = data.copyOfRange(dataStart.coerceIn(0, data.size), data.size)
        if (flags and 2 != 0 && xorLength > 0) {
            val key = data.copyOfRange(xorStart, xorStart + xorLength)
            for (n in 0 until minOf(font.size, 1040)) font[n] = (font[n].toInt() xor key[n % xorLength].toInt()).toByte()
        }
        if (flags and 1 != 0) {
            val inflater = Inflater()
            inflater.setInput(font)
            val out = ByteArrayOutputStream(font.size * 2)
            val buffer = ByteArray(64 * 1024)
            while (!inflater.finished()) {
                val n = inflater.inflate(buffer)
                if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
                out.write(buffer, 0, n)
            }
            inflater.end()
            font = out.toByteArray()
        }
        font
    }.getOrNull()
}

private class Mobi6Book(private val db: PalmDatabase, private val header: MobiHeader, private val resources: Resources) {
    /** Returns the number of documents and of table-of-contents entries. */
    fun build(builder: EpubBuilder): Pair<Int, Int> {
        val raw = header.rawText()
        val charset = header.charset
        if (!looksLikeHtml(raw)) return plainText(builder, String(raw, charset))
        val latin = String(raw, Charsets.ISO_8859_1)
        val ncx = MobiIndex.read(db, header.absolute(header.ncxIndex))
        val ncxPoints = ncx?.entries.orEmpty().mapNotNull { entry ->
            val pos = entry.tag(1) ?: return@mapNotNull null
            val label = ncx!!.cncxString(entry.tag(3), charset)?.trim()?.takeIf(String::isNotEmpty) ?: return@mapNotNull null
            Triple(label, entry.tag(4) ?: 0, pos)
        }
        val targets = sortedSetOf<Int>()
        FILEPOS.findAll(latin).forEach { m -> m.groupValues[1].toIntOrNull()?.let(targets::add) }
        ncxPoints.forEach { targets += it.third }

        // Anchors are inserted in the byte stream because filepos values are byte offsets.
        val anchored = StringBuilder(latin.length + targets.size * 32)
        var cursor = 0
        for (target in targets) {
            if (target <= 0 || target >= latin.length) continue
            var at = target
            val lt = latin.lastIndexOf('<', at - 1)
            val gt = latin.lastIndexOf('>', at - 1)
            if (lt > gt) at = lt // inside a tag: anchor before it
            if (at < cursor) at = cursor
            anchored.append(latin, cursor, at).append("<a id=\"filepos").append(target).append("\"></a>")
            cursor = at
        }
        anchored.append(latin, cursor, latin.length)
        var html = String(anchored.toString().toByteArray(Charsets.ISO_8859_1), charset)

        val headStyles = STYLE.findAll(html.substringBefore("<body", html.take(0))).joinToString("") { it.value }
        html = GUIDE.replace(html, "")
        val bodyStart = BODY_OPEN.find(html)?.range?.last?.plus(1) ?: 0
        val bodyEnd = html.lastIndexOf("</body", ignoreCase = true).takeIf { it >= bodyStart } ?: html.length
        val body = html.substring(bodyStart, bodyEnd)
        val chunks = PAGEBREAK.split(body).flatMap(::splitLarge).filter { it.isNotBlank() && hasContent(it) }
            .ifEmpty { listOf(body) }

        val names = chunks.indices.map { "part%04d.xhtml".format(it + 1) }
        val owner = hashMapOf<Int, Int>()
        chunks.forEachIndexed { i, chunk -> ANCHOR_ID.findAll(chunk).forEach { owner[it.groupValues[1].toInt()] = i } }

        val headings = mutableListOf<NavPoint>()
        chunks.forEachIndexed { i, chunk ->
            val document = Jsoup.parse("<html><head>$headStyles</head><body>$chunk</body></html>")
            document.select("script, mbp|frameset").remove()
            for (element in document.getAllElements()) {
                if (element.tagName().startsWith("mbp:")) element.unwrap()
            }
            for (a in document.select("a[filepos]")) {
                val pos = a.attr("filepos").trimStart('0').ifEmpty { "0" }.toIntOrNull()
                a.removeAttr("filepos")
                val part = pos?.let(owner::get)
                if (part != null) a.attr("href", names[part] + "#filepos" + pos)
            }
            for (img in document.select("img")) {
                val index = listOf("recindex", "hirecindex", "lorecindex").firstNotNullOfOrNull { key ->
                    img.attr(key).trimStart('0').toIntOrNull()
                }
                listOf("recindex", "hirecindex", "lorecindex").forEach(img::removeAttr)
                val href = index?.let { resources.image(it - 1) }
                if (href != null) img.attr("src", href) else if (!img.hasAttr("src")) img.remove()
                if (!img.hasAttr("alt")) img.attr("alt", "")
            }
            kindleParagraphs(document)
            if (ncxPoints.isEmpty()) {
                document.select("h1, h2, h3").forEachIndexed { h, heading ->
                    val text = heading.text().trim()
                    if (text.isEmpty() || text.length > 160) return@forEachIndexed
                    val id = heading.id().ifEmpty { "h${i + 1}-$h".also(heading::id) }
                    headings += NavPoint(text, names[i] + "#" + id, heading.tagName()[1] - '1')
                }
            }
            builder.addXhtml("text/" + names[i], EpubBuilder.serializeXhtml(document), inSpine = true)
        }
        val nav = ncxPoints.mapNotNull { (label, depth, pos) ->
            owner[pos]?.let { NavPoint(label, "text/" + names[it] + "#filepos" + pos, depth) }
        }.ifEmpty { headings.map { it.copy(href = "text/" + it.href) } }
        builder.nav = nav
        return chunks.size to nav.size
    }

    /** MOBI 6 sets a paragraph's first-line indent with width and its top margin with height. */
    private fun kindleParagraphs(document: Document) {
        for (p in document.select("p[width], p[height], div[width], div[height]")) {
            val style = StringBuilder(p.attr("style"))
            p.attr("width").takeIf { LENGTH.matches(it) }?.let { style.append(";text-indent:").append(unit(it)) }
            p.attr("height").takeIf { LENGTH.matches(it) }?.let { style.append(";margin-top:").append(unit(it)) }
            p.removeAttr("width").removeAttr("height")
            if (style.isNotEmpty()) p.attr("style", style.toString().trimStart(';'))
        }
    }

    private fun unit(value: String) = if (value.last().isDigit()) value + "px" else value

    private fun plainText(builder: EpubBuilder, text: String): Pair<Int, Int> {
        val paragraphs = text.replace("\r\n", "\n").split(Regex("\\n\\s*\\n|\\n(?=\\s)"))
            .map(String::trim).filter(String::isNotEmpty)
        val chunks = paragraphs.chunked(400)
        chunks.forEachIndexed { i, chunk ->
            val body = chunk.joinToString("") { "<p>" + EpubBuilder.esc(it).replace("\n", "<br/>") + "</p>" }
            builder.addXhtml("text/part%04d.xhtml".format(i + 1), EpubBuilder.serializeXhtml(Jsoup.parse("<body>$body</body>")), inSpine = true)
        }
        if (chunks.isEmpty()) builder.addXhtml("text/part0001.xhtml", EpubBuilder.serializeXhtml(Jsoup.parse("<p></p>")), inSpine = true)
        return chunks.size.coerceAtLeast(1) to 0
    }

    private fun looksLikeHtml(raw: ByteArray): Boolean {
        val head = String(raw, 0, minOf(raw.size, 4096), Charsets.ISO_8859_1).lowercase()
        return "<html" in head || "<body" in head || "<p" in head || "<div" in head || "<h" in head
    }

    private fun hasContent(html: String) = html.contains(Regex("(?i)<img|[^\\s<>]+(?![^<]*>)"))

    companion object {
        val FILEPOS = Regex("(?i)<[^<>]+filepos=['\"]?0*(\\d+)")
        val ANCHOR_ID = Regex("<a id=\"filepos(\\d+)\"></a>")
        val PAGEBREAK = Regex("(?i)<mbp:pagebreak[^>]*>")
        val GUIDE = Regex("(?is)<guide>.*?</guide>")
        val STYLE = Regex("(?is)<style[^>]*>.*?</style>")
        val BODY_OPEN = Regex("(?i)<body[^>]*>")
        val LENGTH = Regex("-?\\d+(\\.\\d+)?(em|px|pt|%)?")
    }
}

/** Keeps each XHTML document small enough for quick pagination in the WebView. */
private fun splitLarge(html: String): List<String> {
    if (html.length <= MAX_PART) return listOf(html)
    val parts = mutableListOf<String>()
    var start = 0
    while (html.length - start > MAX_PART) {
        val window = start + MAX_PART * 2 / 3
        val boundary = BLOCK_START.find(html, window)?.range?.first?.takeIf { it < start + MAX_PART * 3 / 2 }
            ?: html.indexOf('<', start + MAX_PART).takeIf { it > 0 }
            ?: break
        parts += html.substring(start, boundary)
        start = boundary
    }
    parts += html.substring(start)
    return parts
}

private const val MAX_PART = 160_000
private val BLOCK_START = Regex("(?i)<(?:h[1-6]|p|div)[\\s>]")

private class Kf8Book(private val db: PalmDatabase, private val header: MobiHeader, private val resources: Resources) {
    private class Part(val name: String, val start: Int, val end: Int, var text: String) {
        /** The assembled markup, which link positions refer to, before any link in it is rewritten. */
        val original = text
        /** Every tag that can be linked to, in order: where it starts and ends, and its id. */
        val anchors: List<Triple<Int, Int, String>> by lazy {
            ID_ATTR.findAll(original).mapNotNull { m -> anchorOf(m.value)?.let { Triple(m.range.first, m.range.last + 1, it) } }.toList()
        }
    }
    private class Fragment(val insert: Int, val file: Int, val start: Int, val length: Int)

    private lateinit var parts: List<Part>
    private lateinit var fragments: List<Fragment>

    fun build(builder: EpubBuilder): Pair<Int, Int> {
        val raw = header.rawText()
        val flows = flows(raw)
        val text = String(flows.first(), Charsets.ISO_8859_1)
        val charset = header.charset
        fragments = MobiIndex.read(db, header.absolute(header.fragmentIndex))?.entries.orEmpty().mapNotNull { entry ->
            val insert = entry.text.trim().toIntOrNull() ?: return@mapNotNull null
            Fragment(insert, entry.tag(3) ?: 0, entry.tag(6, 0) ?: 0, entry.tag(6, 1) ?: 0)
        }
        val skeletons = MobiIndex.read(db, header.absolute(header.skeletonIndex))?.entries.orEmpty()
        parts = assemble(text, skeletons)

        val flowNames = hashMapOf<Int, String>()
        fun flowHref(index: Int, mime: String): String? {
            if (index !in flows.indices || index == 0) return null
            flowNames[index]?.let { return "../$it" }
            val name = when {
                "css" in mime -> "styles/flow%04d.css".format(index)
                "svg" in mime -> "images/flow%04d.svg".format(index)
                else -> "styles/flow%04d.txt".format(index)
            }
            flowNames[index] = name
            return "../$name"
        }

        val ncx = MobiIndex.read(db, header.absolute(header.ncxIndex))
        val tocTargets = ncx?.entries.orEmpty().mapNotNull { entry ->
            val label = ncx!!.cncxString(entry.tag(3), charset)?.trim()?.takeIf(String::isNotEmpty) ?: return@mapNotNull null
            val fid = entry.tag(6, 0)
            val off = entry.tag(6, 1)
            val pos = if (fid != null && off != null && fid in fragments.indices) fragments[fid].insert + off else entry.tag(1) ?: return@mapNotNull null
            Triple(label, entry.tag(4) ?: 0, pos)
        }

        for (part in parts) {
            part.text = POS_LINK.replace(part.text) { m ->
                val fid = fromBase32(m.groupValues[1])
                val off = fromBase32(m.groupValues[2])
                val pos = fragments.getOrNull(fid)?.insert?.plus(off)
                pos?.let(::target)?.let { "\"" + it + "\"" } ?: "\"#\""
            }
        }
        for (part in parts) {
            var markup = String(part.text.toByteArray(Charsets.ISO_8859_1), charset)
            markup = FLOW_LINK.replace(markup) { m -> flowHref(fromBase32(m.groupValues[1]), m.groupValues[2]) ?: "" }
            markup = EMBED_LINK.replace(markup) { m -> resources.embed(fromBase32(m.groupValues[1]) - 1) ?: "" }
            val xml = runCatching { Jsoup.parse(markup, "", Parser.xmlParser()) }.getOrNull()
            val document = if (xml != null && xml.selectFirst("body") != null) EpubBuilder.xmlToHtmlDocument(xml) else Jsoup.parse(markup)
            document.select("script").remove()
            // Ebook makers leave links to files that the Kindle build does not carry.
            document.select("link[href]").filter { link -> !link.attr("href").startsWith("../") && "://" !in link.attr("href") }
                .forEach { it.remove() }
            for (element in document.select("[aid]")) {
                if (!element.hasAttr("id")) element.attr("id", "aid-" + element.attr("aid"))
                element.removeAttr("aid")
            }
            document.select("[data-AmznRemoved], [data-amznremoved]").forEach { it.removeAttr("data-AmznRemoved") }
            builder.addXhtml("text/" + part.name, EpubBuilder.serializeXhtml(document), inSpine = true)
            // Written out; only the original markup is still needed, to resolve the contents.
            part.text = ""
        }
        for ((index, name) in flowNames) {
            var content = String(flows[index], charset)
            if (name.endsWith(".css")) {
                content = EMBED_LINK.replace(content) { m -> resources.embed(fromBase32(m.groupValues[1]) - 1) ?: "" }
                content = FLOW_LINK.replace(content) { m -> flowHref(fromBase32(m.groupValues[1]), m.groupValues[2]) ?: "" }
                builder.addResource(name, "text/css", content.toByteArray(Charsets.UTF_8))
            } else if (name.endsWith(".svg")) {
                builder.addResource(name, "image/svg+xml", content.toByteArray(Charsets.UTF_8))
            } else builder.addResource(name, "text/plain", content.toByteArray(Charsets.UTF_8))
        }
        val nav = tocTargets.mapNotNull { (label, depth, pos) -> target(pos)?.let { NavPoint(label, "text/$it", depth) } }
        builder.nav = nav
        return parts.size to nav.size
    }

    private fun flows(raw: ByteArray): List<ByteArray> {
        val index = header.absolute(header.fdstIndex)
        if (index < 0 || !db.recordStartsWith(index, "FDST")) return listOf(raw)
        val record = db.record(index)
        val count = u32(record, 8).toInt().coerceIn(0, 4096)
        val flows = (0 until count).map { i ->
            val start = u32(record, 12 + i * 8).toInt().coerceIn(0, raw.size)
            val end = u32(record, 16 + i * 8).toInt().coerceIn(start, raw.size)
            raw.copyOfRange(start, end)
        }
        return flows.ifEmpty { listOf(raw) }
    }

    private fun assemble(text: String, skeletons: List<IndexEntry>): List<Part> {
        if (skeletons.isEmpty()) return listOf(Part("part0000.xhtml", 0, text.length, text))
        val result = mutableListOf<Part>()
        var fragment = 0
        for (skeleton in skeletons) {
            val count = skeleton.tag(1) ?: 0
            val skelStart = skeleton.tag(6, 0) ?: continue
            val skelLength = skeleton.tag(6, 1) ?: continue
            if (skelStart > text.length) continue
            var base = skelStart + skelLength
            val markup = StringBuilder(text.substring(skelStart, base.coerceAtMost(text.length)))
            var file = result.size
            for (k in 0 until count) {
                val f = fragments.getOrNull(fragment++) ?: break
                if (k == 0) file = f.file
                val slice = text.substring(base.coerceAtMost(text.length), (base + f.length).coerceAtMost(text.length))
                var at = f.insert - skelStart
                if (at !in 0..markup.length) at = markup.length
                // A corrupt insert position inside a tag is moved behind that tag.
                val lt = markup.lastIndexOf("<", at - 1)
                val gt = markup.lastIndexOf(">", at - 1)
                if (lt > gt) at = markup.indexOf(">", at).let { if (it < 0) markup.length else it + 1 }
                markup.insert(at, slice)
                base += f.length
            }
            result += Part("part%04d.xhtml".format(file), skelStart, base, markup.toString())
        }
        // File numbers can repeat in malformed books; names must stay unique.
        val seen = hashSetOf<String>()
        return result.mapIndexed { i, part ->
            if (seen.add(part.name)) part else Part("part%04d-%d.xhtml".format(i, i), part.start, part.end, part.text).also { seen += it.name }
        }
    }

    /** Resolves a position in the assembled text to "partNNNN.xhtml#id". */
    private fun target(pos: Int): String? {
        val part = parts.firstOrNull { pos >= it.start && pos < it.end } ?: parts.lastOrNull { pos >= it.start } ?: return null
        val text = part.original
        var at = (pos - part.start).coerceIn(0, text.length)
        val nextGt = text.indexOf('>', at)
        val nextLt = text.indexOf('<', at)
        if (nextLt == at || (nextGt >= 0 && (nextLt < 0 || nextGt < nextLt))) at = if (nextGt >= 0) nextGt + 1 else text.length
        // The last linkable tag that ends by the position, else (at the top of a file) the next one.
        val anchors = part.anchors
        var low = 0
        var high = anchors.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (anchors[mid].second <= at) low = mid + 1 else high = mid
        }
        val best = anchors.getOrNull(low - 1)?.third ?: anchors.firstOrNull { it.first >= at }?.third
        return part.name + (best?.let { "#$it" } ?: "")
    }

    companion object {
        /** The id a link should use for [tag]: its own id or name, else the id made from its aid. */
        private fun anchorOf(tag: String): String? {
            val attrs = ATTR.findAll(tag).associate { it.groupValues[1] to it.groupValues[2] }
            return attrs["id"] ?: attrs["name"] ?: attrs["aid"]?.let { "aid-$it" }
        }

        val ATTR = Regex("\\s(id|name|aid)=[\"']([^\"']+)[\"']")
        val POS_LINK = Regex("[\"']kindle:pos:fid:([0-9A-Va-v]{4}):off:([0-9A-Va-v]{10})[\"']")
        val FLOW_LINK = Regex("kindle:flow:([0-9A-Va-v]{4})\\?mime=([A-Za-z0-9/+.-]+)")
        val EMBED_LINK = Regex("kindle:embed:([0-9A-Va-v]{4})(?:\\?mime=[A-Za-z0-9/+.-]+)?")
        val ID_ATTR = Regex("<[^<>]*?\\s(?:id|name|aid)=[\"']([^\"']+)[\"'][^<>]*>")
    }
}

/** Fallback HTML for the paged text reader when a book cannot be converted. */
internal fun mobiRawHtml(mobi: MobiFile): String {
    val header = mobi.kf8 ?: mobi.mobi6
    val raw = header.rawText()
    val text = if (mobi.kf8 != null) {
        val fdst = header.absolute(header.fdstIndex)
        if (fdst >= 0 && mobi.db.recordStartsWith(fdst, "FDST")) {
            val record = mobi.db.record(fdst)
            val start = u32(record, 12).toInt().coerceIn(0, raw.size)
            raw.copyOfRange(start, u32(record, 16).toInt().coerceIn(start, raw.size))
        } else raw
    } else raw
    return String(text, header.charset)
}
