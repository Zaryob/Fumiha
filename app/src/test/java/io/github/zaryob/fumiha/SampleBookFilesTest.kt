package io.github.zaryob.fumiha

import java.io.File
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/** The sample books the app carries hold the words of the tour, and the sentence the note lies on is among them. */
class SampleBookFilesTest {
    private val resources = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
        .first { File(it, "settings.gradle.kts").isFile }.resolve("reader/src/commonMain/composeResources")

    private fun parse(file: File) = file.inputStream().use { DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(it) }

    @Test
    fun theBooksHoldTheWordsOfTheTour() {
        for ((language, folder) in mapOf("en" to "values", "tr" to "values-tr", "ja" to "values-ja")) {
            val arrays = parse(resources.resolve("$folder/tour_strings.xml")).getElementsByTagName("string-array")
            val noted = parse(resources.resolve("$folder/sample_book_strings.xml")).getElementsByTagName("string")
                .let { all -> List(all.length) { all.item(it) as Element } }.first { it.getAttribute("name") == "sample_noted" }.textContent
            ZipFile(resources.resolve("files/sample/$language.epub")).use { book ->
                for (index in 0..1) {
                    val items = (arrays.item(index) as Element).getElementsByTagName("item")
                    val words = List(items.length) { items.item(it).textContent.replace("|", "") }
                    val page = book.getInputStream(book.getEntry("OEBPS/chapter-${index + 1}.xhtml")).reader().readText()
                    val written = Regex("<p>(.*?)</p>").findAll(page).map { it.groupValues[1].replace("&amp;", "&") }.toList()
                    assertEquals("$language: run scripts/make-sample-book.py", words, written)
                    if (index == 0) assertTrue("$language: the noted sentence", words.any { noted in it })
                }
            }
        }
    }
}
