package io.github.zaryob.fumiha.reader

import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DictionaryMarkupTest {
    @Test
    fun aMeaningInHtmlIsShownWithoutItsTags() {
        val shown = dictionaryMarkup("""<p><b style="color: #00b">Illness</b> <i>n.</i> &amp; so&nbsp;on</p><ol><li>The state of being ill.</li><li>A
            disease; <a href="bword://sickness">sickness</a>.</li></ol>""")
        assertEquals("Illness n. & so\u00A0on\n\n1. The state of being ill.\n2. A disease; sickness.", shown.text)
        fun words(at: Int) = shown.spanStyles[at].let { shown.text.substring(it.start, it.end) }
        val bold = shown.spanStyles.indexOfFirst { it.item.fontWeight == FontWeight.Bold }
        val slanted = shown.spanStyles.indexOfFirst { it.item.fontStyle == FontStyle.Italic }
        assertEquals("Illness", words(bold))
        assertEquals("n.", words(slanted))
    }

    @Test
    fun aWordThatLeadsToAnotherEntryAsksForIt() {
        var asked = ""
        val shown = dictionaryMarkup("""See <a href='bword://ill humour'>ill humour</a> or <a href="https://example.org">here</a>""") { asked = it }
        val links = shown.getLinkAnnotations(0, shown.length)
        assertEquals(1, links.size)
        assertEquals("ill humour", shown.text.substring(links[0].start, links[0].end))
        (links[0].item as LinkAnnotation.Clickable).let { it.linkInteractionListener!!.onClick(it) }
        assertEquals("ill humour", asked)
    }

    @Test
    fun aMeaningWithoutTagsStaysAsItIs() {
        for (plain in listOf("ill\n  1. sick", "a < b and c > d", "<illness> see sick", "AT&amp;T", "")) assertEquals(plain, dictionaryMarkup(plain).text)
    }

    @Test
    fun tagsLeftOpenOrClosedTwiceDoNoHarm() {
        assertEquals("one two three", dictionaryMarkup("<b>one <i>two</b> three</i></b>").text)
        assertEquals("a\nb", dictionaryMarkup("<br><br>a<br/>b<br><br>").text)
        assertTrue(dictionaryMarkup("<p></p><ul></ul>").text.isEmpty())
        assertEquals("ü 😀 &unknown;", dictionaryMarkup("<span>&#252; &#x1F600; &unknown;</span>").text)
    }

    @Test
    fun theFirstMeaningIsOneLine() {
        assertEquals("The state of being ill.", firstMeaning("illness", "<p><b>Illness</b> <i>n.</i></p><ol><li>The state of being ill.</li><li>A disease.</li></ol>"))
        assertEquals("Güneşin doğduğu yönde; doğu tarafında.", firstMeaning("doğuda", "Doğuda\n[do:uda]\nGüneşin doğduğu yönde; doğu tarafında.\nbaşka"))
        assertEquals("ilk", firstMeaning("söz", "1. ilk 2. ikinci"))
        assertEquals("", firstMeaning("söz", "söz\n/søz/"))
    }

    @Test
    fun onlyOneWordIsAWord() {
        assertEquals("Doğuda", singleWord(" “Doğu\u00adda,” "))
        assertEquals(null, singleWord("Doğuda tuzlalar"))
        assertEquals(null, singleWord("…"))
    }
}
