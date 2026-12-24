package io.github.zaryob.fumiha

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import io.github.zaryob.fumiha.pdf.TextTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Words just gone to light up over the highlight they may have, and leave it as it was. */
class LitPlaceTest {
    private val text = "Biri balık pazarının yanındaki küçük çanı çaldı"
    private val words = TextTarget(1, "küçük")

    private fun page(lit: Float?): AnnotatedString = buildAnnotatedString {
        append(text)
        addStyle(SpanStyle(background = Color.Yellow), 31, 36)
        addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), 31, 36)
        if (lit != null) lightUp(text, 0, words, lit)
    }

    @Test fun aHighlightIsKeptWhileItsWordsAreLitAndAfter() {
        val before = page(null)
        for (strongly in listOf(.2f, 1f)) {
            val lit = page(strongly)
            assertEquals(before.spanStyles, lit.spanStyles.dropLast(1))
            assertEquals(31 to 36, lit.spanStyles.last().let { it.start to it.end })
            assertEquals(null, lit.spanStyles.last().item.textDecoration)
        }
        assertEquals(before, page(null))
    }

    @Test fun wordsNotOnThisPageLightNothing() {
        val page = buildAnnotatedString { append(text); lightUp(text, 0, TextTarget(1, "deniz"), 1f) }
        assertTrue(page.spanStyles.isEmpty())
    }
}
