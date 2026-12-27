package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertEquals

class LicenceParagraphsTest {
    private val text = "  A HEADING\n\nThe first line\n  and the next.\n   \nLast.\n"

    @Test
    fun aParagraphsLinesRunOnWhereTheyAreJoined() {
        assertEquals(listOf("A HEADING", "The first line and the next.", "Last."), licenceParagraphs(text, joined = true))
    }

    @Test
    fun linesInTheMiddleOfTheSheetStayLines() {
        assertEquals(listOf("A LICENCE\nVersion 3"), licenceParagraphs("                A LICENCE\n                 Version 3\n", joined = true))
    }

    @Test
    fun theRowsOfSignsBetweenLicencesAreLeftOut() {
        assertEquals(listOf("0BSD", "org.tukaani:xz"), licenceParagraphs("=======\n0BSD\n=======\norg.tukaani:xz\n", joined = false))
    }

    @Test
    fun aListKeepsItsLines() {
        assertEquals(listOf("  A HEADING", "The first line\n  and the next.", "Last."), licenceParagraphs(text, joined = false))
    }
}
