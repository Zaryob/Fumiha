package io.github.zaryob.fumiha

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EpubFuriganaTest {
    private val line = "<ruby>漢<rt>かん</rt>字<rt>じ</rt></ruby>を<ruby>読<rp>(</rp><rt>よ</rt><rp>)</rp></ruby>む。"

    private fun letters(html: String) = silentLetters(Jsoup.parse(html).body())

    @Test
    fun furiganaIsNotReadAloud() {
        val block = letters("<p>$line</p>").values.single()
        val kept = block.spoken(listOf("漢かん字じを読(よ)む。"))!!
        assertEquals(listOf("漢字を読む。"), kept.texts)
        assertEquals(listOf(0, 3, 5, 6, 10, 11), kept.places.toList())
    }

    @Test
    fun blockIsReadLineByLine() {
        val block = letters("<div>かんの話。<br/>$line<br/>かんの話。</div>").values.single()
        assertNull(block.spoken(listOf("かんの話。")))
        assertEquals(listOf("漢字を読む。"), block.spoken(listOf("漢かん字じを読(よ)む。"))!!.texts)
        assertNull(block.spoken(listOf("かんの話。")))
    }

    @Test
    fun segmentsKeepTheirOwnLetters() {
        val block = letters("<p>The word <span lang=\"ja\">$line</span> is read.</p>").values.single()
        val kept = block.spoken(listOf("The word ", "漢かん字じを読(よ)む。", " is read."))!!
        assertEquals(listOf("The word ", "漢字を読む。", " is read."), kept.texts)
    }

    @Test
    fun noteMarksAndNotesStaySilent() {
        val blocks = letters(
            "<p id=\"a\">One<a epub:type=\"noteref\" href=\"#n\">1</a> two.</p><p id=\"b\">Plain.</p>" +
                "<aside id=\"n\" epub:type=\"footnote\"><p id=\"c\">A note.</p></aside>",
        )
        assertEquals(listOf("One two."), blocks.getValue("#a").spoken(listOf("One1 two."))!!.texts)
        assertFalse("#b" in blocks)
        assertTrue(blocks.getValue("#n").mute)
        assertTrue(blocks.getValue("#c").mute)
    }

    @Test
    fun pageBreakMarkKeepsTheWordBreak() {
        // The EPUB engine drops the space beside a marker, but the page keeps it and looks for it.
        val block = letters("<p>one<span role=\"doc-pagebreak\">123</span> <span>continues</span>.</p>").values.single()
        assertEquals(listOf("one continues."), block.spoken(listOf("one123continues."))!!.texts)
        // No space on the page, none in the words.
        val tight = letters("<p>one<span role=\"doc-noteref\">1</span>word.</p>").values.single()
        assertEquals(listOf("oneword."), tight.spoken(listOf("one1word."))!!.texts)
    }

    @Test
    fun innerBlockAnswersForItsOwnText() {
        val blocks = letters("<div id=\"d\">外<p id=\"p\">$line</p></div>")
        assertEquals(setOf("#p"), blocks.keys)
    }

    @Test
    fun searchReadsAroundFurigana() {
        val text = searchText("<html><body><p>前の文。</p><p>$line</p></body></html>")
        assertEquals("前の文。 漢字を読む。", text.plain)
        assertTrue(text.aided)
        val at = text.plain.indexOf("漢字を読")
        val printed = text.printed("漢字を読", at.toDouble() / text.plain.length)!!
        assertEquals("漢かん字じを読", printed.highlight)
        assertEquals("前の文。 ", printed.before)
        assertEquals("(よ)む。", printed.after)
        assertNull(text.printed("読む", 0.0))
    }

    @Test
    fun plainBookIsSearchedAsBefore() {
        val text = searchText("<html><body><h1>Title</h1><p>Some&nbsp;text &amp;amp; more.</p></body></html>")
        assertEquals("Title Some text & more.", text.plain)
        assertFalse(text.aided)
    }
}
