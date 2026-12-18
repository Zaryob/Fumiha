package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.prototype.data.initialCatalogState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.readium.r2.navigator.preferences.ReadingProgression
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.util.Language

class EpubWritingModeTest {
    // The template most Japanese publishers use keeps both ways of writing in one sheet.
    private val template = """
        @charset "UTF-8";
        /* html.vrtl { writing-mode: horizontal-tb; } */
        .vrtl { -webkit-writing-mode: vertical-rl; -epub-writing-mode: vertical-rl; writing-mode: vertical-rl; }
        .hltr { -webkit-writing-mode: horizontal-tb; -epub-writing-mode: horizontal-tb; writing-mode: horizontal-tb; }
        p { margin: 0; }
    """.trimIndent()

    private fun page(html: String = "<html>", body: String = "<body>", head: String = "") =
        "<?xml version='1.0'?>$html<head><title>t</title>$head</head>$body<p>本文</p></body></html>"

    private fun flow(html: String, path: String = "item/xhtml/p-001.xhtml", files: Map<String, String> = emptyMap()) =
        runBlocking { declaredWritingFlow(html, path) { files[it] } }

    private val linked = "<link rel='stylesheet' type='text/css' href='../style/book-style.css'/>"

    @Test fun theClassOnThePageChoosesBetweenTheTwoRulesOfOneSheet() {
        val files = mapOf("item/style/book-style.css" to "@import \"style-standard.css\";", "item/style/style-standard.css" to template)
        assertEquals(WritingFlow.VERTICAL, flow(page("<html class='vrtl'>", head = linked), files = files))
        assertEquals(WritingFlow.HORIZONTAL, flow(page("<html class='hltr'>", head = linked), files = files))
        assertNull(flow(page(head = linked), files = files))
    }

    @Test fun aSheetIsFoundBesideTheChapterThatLinksIt() {
        val head = "<link rel='stylesheet' href='../c.css'/>"
        assertEquals(WritingFlow.VERTICAL, flow(page(head = head), "a/b.xhtml", mapOf("c.css" to "html { writing-mode: vertical-rl }")))
        assertNull(flow(page(head = head), "a/b.xhtml", mapOf("a/c.css" to "html { writing-mode: vertical-rl }")))
    }

    @Test fun theBodyIsBelievedBeforeThePage() {
        val head = "<style>html { writing-mode: vertical-rl; } body.cover { writing-mode: horizontal-tb; }</style>"
        assertEquals(WritingFlow.HORIZONTAL, flow(page(body = "<body class='cover'>", head = head)))
        assertEquals(WritingFlow.VERTICAL, flow(page(head = head)))
    }

    @Test fun aStyleWrittenOnTheTagWinsUnlessTheSheetInsists() {
        val plain = "<style>html { writing-mode: horizontal-tb; }</style>"
        val insisting = "<style>html { writing-mode: horizontal-tb !important; }</style>"
        val tag = "<html style='writing-mode: vertical-rl'>"
        assertEquals(WritingFlow.VERTICAL, flow(page(tag, head = plain)))
        assertEquals(WritingFlow.HORIZONTAL, flow(page(tag, head = insisting)))
    }

    @Test fun theMoreExactRuleWinsWhateverItsPlace() {
        val head = "<style>html.main { writing-mode: vertical-rl; } html { writing-mode: horizontal-tb; }</style>"
        assertEquals(WritingFlow.VERTICAL, flow(page("<html class='main'>", head = head)))
        assertEquals(WritingFlow.HORIZONTAL, flow(page(head = "<style>html { writing-mode: tb-rl; } html { writing-mode: lr-tb; }</style>")))
    }

    @Test fun onlyWhatReachesTheScreenCounts() {
        assertNull(flow(page(head = "<style>@media print { html { writing-mode: vertical-rl; } }</style>")))
        assertEquals(WritingFlow.VERTICAL, flow(page(head = "<style>@media screen { html { writing-mode: vertical-rl; } }</style>")))
        assertNull(flow(page(head = "<link rel='alternate stylesheet' href='v.css'/>"), "p.xhtml", mapOf("v.css" to "html { writing-mode: vertical-rl }")))
        assertNull(flow(page(head = "<style>.tate, blockquote { writing-mode: vertical-rl; }</style>")))
        assertNull(flow(page()))
    }

    @OptIn(ExperimentalReadiumApi::class)
    @Test fun theLayoutIsSaidOutrightToTheEpubEngine() {
        val state = initialCatalogState()
        assertEquals(false, epubPreferences(state).verticalText)
        assertNull(epubPreferences(state).readingProgression)
        val vertical = epubPreferences(state, vertical = true, rightToLeft = true, language = Language("ja"))
        assertEquals(true, vertical.verticalText)
        assertEquals(ReadingProgression.RTL, vertical.readingProgression)
        assertEquals(Language("ja"), vertical.language)
        assertEquals(ReadingProgression.LTR, epubPreferences(state, rightToLeft = false).readingProgression)
    }
}
