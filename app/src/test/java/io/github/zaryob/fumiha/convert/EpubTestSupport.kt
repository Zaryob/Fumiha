package io.github.zaryob.fumiha.convert

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import java.io.File
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory

/** Opens a generated EPUB the strict way: every XHTML must be well-formed XML and every link must resolve. */
internal class EpubReport(val documents: Int, val text: String, val links: List<String>, val brokenLinks: List<String>, val images: Int, val navEntries: Int)

internal fun validateEpub(file: File): EpubReport {
    ZipFile(file).use { zip ->
        assertEquals("mimetype", zip.entries().nextElement().name)
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val opf = factory.newDocumentBuilder().parse(zip.getInputStream(zip.getEntry("OEBPS/content.opf")))
        val manifest = opf.getElementsByTagNameNS("*", "item")
        val hrefs = (0 until manifest.length).map { manifest.item(it).attributes.getNamedItem("href").nodeValue }
        hrefs.forEach { assertTrue("manifest entry $it exists", zip.getEntry("OEBPS/$it") != null) }
        val ids = hashMapOf<String, MutableSet<String>>()
        val links = mutableListOf<Pair<String, String>>()
        val text = StringBuilder()
        var documents = 0
        var images = 0
        for (href in hrefs.filter { it.endsWith(".xhtml") }) {
            val doc = factory.newDocumentBuilder().parse(zip.getInputStream(zip.getEntry("OEBPS/$href")))
            val name = href.substringAfterLast('/')
            val all = doc.getElementsByTagName("*")
            val own = ids.getOrPut(name) { hashSetOf() }
            for (i in 0 until all.length) {
                val element = all.item(i) as org.w3c.dom.Element
                if (element.hasAttribute("id")) own += element.getAttribute("id")
                if (element.localName == "a" && element.hasAttribute("href")) links += name to element.getAttribute("href")
                if (element.localName == "img") {
                    images++
                    val src = element.getAttribute("src")
                    assertTrue("image $src exists", zip.getEntry("OEBPS/" + File(File(href).parent ?: "", src).normalize().path) != null)
                }
            }
            if (href != "nav.xhtml" && !href.endsWith("/nav.xhtml")) {
                documents++
                text.append(doc.documentElement.textContent)
            }
        }
        val nav = factory.newDocumentBuilder().parse(zip.getInputStream(zip.getEntry("OEBPS/nav.xhtml")))
        val navLinks = nav.getElementsByTagName("a")
        val internal = links.filter { !it.second.contains("://") && !it.second.startsWith("mailto:") }
        val broken = internal.filter { (from, link) ->
            val file = link.substringBefore('#').substringAfterLast('/').ifEmpty { from }
            val fragment = link.substringAfter('#', "")
            val known = ids[file] ?: return@filter true
            fragment.isNotEmpty() && fragment !in known
        }.map { "${it.first} -> ${it.second}" }
        return EpubReport(documents, text.toString(), internal.map { it.second }, broken, images, navLinks.length)
    }
}

