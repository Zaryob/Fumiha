package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.state.initialCatalogState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.readium.r2.navigator.preferences.TextAlign

class EpubAutoAlignmentTest {
    @Test fun automaticIsTheDefault() {
        assertEquals("auto", epubAppearanceDefaults["r.a.align"])
        assertEquals("auto", initialCatalogState().s("r.a.align"))
        assertEquals(TextAlign.START, epubPreferences(initialCatalogState()).textAlign)
    }

    @Test fun storedValuesKeepTheirMeaning() {
        assertEquals(TextAlign.LEFT, EpubAutoAlignment.textAlign("left"))
        assertEquals(TextAlign.JUSTIFY, EpubAutoAlignment.textAlign("justify"))
        assertEquals(TextAlign.START, EpubAutoAlignment.textAlign("auto"))
        assertEquals(TextAlign.START, EpubAutoAlignment.textAlign(null))
        assertEquals(TextAlign.START, EpubAutoAlignment.textAlign(""))
    }

    @Test fun forcedChoicesAreNeverLeftToThePage() {
        val base = initialCatalogState()
        assertEquals(TextAlign.JUSTIFY, epubPreferences(base.update("r.a.align" to "justify")).textAlign)
        assertEquals(TextAlign.LEFT, epubPreferences(base.update("r.a.align" to "left")).textAlign)
        assertEquals(TextAlign.LEFT, epubPreferences(base.update("r.a.align" to "left"), keepJustified = true).textAlign)
    }

    @Test fun booksTheRuleDoesNotApplyToStayJustifiedOnAutomatic() {
        val base = initialCatalogState()
        assertEquals(TextAlign.JUSTIFY, epubPreferences(base, keepJustified = true).textAlign)
        assertEquals(TextAlign.JUSTIFY, epubPreferences(base, vertical = true).textAlign)
        assertEquals(TextAlign.START, epubPreferences(base, landscape = true).textAlign)
    }

    @Test fun justifiesWhenWordsBreakOrLinesAreLong() {
        val enough = EpubAutoAlignment.MIN_CHARS_PER_LINE.toDouble()
        assertTrue(EpubAutoAlignment.shouldJustify(hyphenating = true, breakable = true, charsPerLine = 30.0))
        assertTrue(EpubAutoAlignment.shouldJustify(hyphenating = false, breakable = false, charsPerLine = enough))
        assertTrue(EpubAutoAlignment.shouldJustify(hyphenating = false, breakable = true, charsPerLine = enough + 20))
    }

    @Test fun staysAtTheStartWhenLinesAreShortAndWordsStayWhole() {
        val short = EpubAutoAlignment.MIN_CHARS_PER_LINE - 0.5
        assertFalse(EpubAutoAlignment.shouldJustify(hyphenating = false, breakable = true, charsPerLine = short))
        assertFalse(EpubAutoAlignment.shouldJustify(hyphenating = true, breakable = false, charsPerLine = short))
        assertFalse(EpubAutoAlignment.shouldJustify(hyphenating = false, breakable = false, charsPerLine = 0.0))
    }

    @Test fun countsCharactersFromTheLineAndCharacterWidths() {
        assertEquals(36.0, EpubAutoAlignment.charsPerLine(lineWidth = 252.0, averageChar = 7.0), 0.001)
        assertEquals(0.0, EpubAutoAlignment.charsPerLine(lineWidth = 0.0, averageChar = 7.0), 0.0)
        assertEquals(0.0, EpubAutoAlignment.charsPerLine(lineWidth = 252.0, averageChar = 0.0), 0.0)
    }

    @Test fun thePageScriptCarriesTheRule() {
        val script = epubHyphenationScript("tr")
        assertTrue("MIN_CHARS = ${EpubAutoAlignment.MIN_CHARS_PER_LINE}," in script)
        assertFalse("a placeholder was left in the script", Regex("/\\*[A-Z_]+\\*/").containsMatchIn(script))
        listOf("fh-justify", "--USER__textAlign:\\s*start", "--USER__bodyHyphens:\\s*auto", "text-wrap:pretty",
            "hyphenate-limit-chars:6 3 2", "text-justify:inter-word", "MutationObserver", "'resize'").forEach {
            assertTrue("script lacks $it", it in script)
        }
        assertFalse("the script must not move words with spacing", "word-spacing" in script)
    }

    @Test fun thePageScriptRunsOnceAndMeasuresWithoutTouchingThePage() {
        val script = epubHyphenationScript("tr")
        assertTrue("if (window.fumihaHyphens) return;" in script)
        assertTrue("measureText" in script)
        assertFalse("a measuring element lays the whole page out again", "getBoundingClientRect" in script)
        // The hyphens that did not fit are drawn once every line has been looked at, not while looking.
        val looking = script.substringAfter("function step() {").substringBefore("if (at < marks.length)")
        assertTrue("end(marks[at])" in looking)
        assertFalse("the page is changed while it is being measured", "appendChild" in looking)
        // A page handed through twice carries the script once.
        val page = "<html><head><title>t</title></head><body><p>a</p></body></html>".toByteArray()
        val once = withScriptInHead(page, script)
        assertEquals(once.toList(), withScriptInHead(once, script).toList())
        assertEquals(1, Regex("fumihaHyphens = true").findAll(String(once)).count())
    }

    @Test fun aBookLanguageCannotBreakOutOfTheScript() {
        val script = epubHyphenationScript("en\"</script><b>")
        assertFalse("</script>" in script)
        assertTrue("var book = \"en\\\"\\u003c/script\\u003e\\u003cb\\u003e\";" in script)
        assertTrue("var book = \"\";" in epubHyphenationScript(null))
    }
}
