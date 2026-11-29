package io.github.zaryob.fumiha.convert

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class Fb2ToEpubTest {
    @get:Rule val temp = TemporaryFolder()

    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0)

    private fun fb2(encoding: String = "UTF-8") = """<?xml version="1.0" encoding="$encoding"?>
<FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0" xmlns:l="http://www.w3.org/1999/xlink">
<description><title-info><genre>prose</genre><author><first-name>Sabahattin</first-name><last-name>Ali</last-name></author>
<book-title>Kürk Mantolu Madonna</book-title><lang>tr</lang><sequence name="Seri" number="2"/>
<coverpage><image l:href="#cover.png"/></coverpage></title-info></description>
<body><title><p>Kitap</p></title><epigraph><p>Söz</p><text-author>Biri</text-author></epigraph>
<section id="s1"><title><p>Birinci</p><p>Bölüm</p></title><p>Çok <emphasis>güzel</emphasis> bir gün<a l:href="#n1" type="note">1</a>.</p>
<image l:href="#cover.png"/><poem><stanza><v>dize bir</v><v>dize iki</v></stanza></poem>
<section><title><p>Alt</p></title><p>İç metin &amp; devam</p><empty-line/><p><a l:href="#s2">ikinciye git</a></p></section></section>
<section id="s2"><title><p>İkinci</p></title><p>Son.</p><table><tr><th>a</th><td>b</td></tr></table></section></body>
<body name="notes"><title><p>Notlar</p></title><section id="n1"><title><p>1</p></title><p>Dipnot metni.</p></section></body>
<binary id="cover.png" content-type="image/png">${Base64.getEncoder().encodeToString(png)}</binary>
</FictionBook>"""

    @Test fun fb2BecomesAValidEpubWithNotesImagesAndNestedToc() {
        val source = temp.newFile("book.fb2").apply { writeText(fb2()) }
        val out = File(temp.root, "book.epub")
        val summary = Fb2ToEpub.convert(source, out)
        assertEquals("Kürk Mantolu Madonna", summary.metadata.title)
        assertEquals(listOf("Sabahattin Ali"), summary.metadata.authors)
        assertEquals("Seri", summary.metadata.series)
        assertTrue(summary.coverBytes!!.contentEquals(png))
        val report = validateEpub(out)
        assertTrue(report.text.contains("İç metin & devam"))
        assertTrue(report.text.contains("Dipnot metni."))
        assertTrue("note link", report.links.any { it.endsWith("notes01.xhtml#n1") })
        assertTrue("cross-section link", report.links.any { it.endsWith("#s2") })
        assertEquals(emptyList<String>(), report.brokenLinks)
        assertTrue(report.images >= 1)
        assertTrue("toc has Birinci, Alt, İkinci and the title", report.navEntries >= 4)
        ZipFile(out).use { zip ->
            val nav = zip.getInputStream(zip.getEntry("OEBPS/nav.xhtml")).readBytes().decodeToString()
            assertTrue(nav, Regex("Birinci.*<ol><li><a[^>]*>Alt</a>").containsMatchIn(nav))
            val opf = zip.getInputStream(zip.getEntry("OEBPS/content.opf")).readBytes().decodeToString()
            assertTrue(opf.contains("cover-image"))
        }
    }

    @Test fun zippedWindows1254Fb2IsDecoded() {
        val source = temp.newFile("book.fb2.zip")
        ZipOutputStream(source.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("book.fb2"))
            zip.write(fb2("windows-1254").toByteArray(charset("windows-1254")))
            zip.closeEntry()
        }
        val out = File(temp.root, "zipped.epub")
        val summary = Fb2ToEpub.convert(source, out)
        assertEquals("Kürk Mantolu Madonna", summary.metadata.title)
        assertTrue(validateEpub(out).text.contains("Çok güzel bir gün"))
    }
}
