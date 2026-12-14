package io.github.zaryob.fumiha

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechSegmentsTest {
    private val turkish = Locale.forLanguageTag("tr")

    @Test fun sentencesKeepTheirPlaceInTheText() {
        val text = "  İlk cümle.  İkinci cümle burada! "
        val segments = speechSegments(text, turkish).toList()
        assertEquals(listOf("İlk cümle.", "İkinci cümle burada!"), segments.map { it.text })
        for (segment in segments) assertEquals(segment.text, text.substring(segment.start, segment.end))
    }

    @Test fun textWithNothingToPronounceIsLeftOut() {
        assertTrue(speechSentences("* * *", turkish).toList().isEmpty())
        assertTrue(speechSentences(" — \n ", turkish).toList().isEmpty())
    }

    @Test fun sentenceTooLongForAnEngineIsCutAtSpaces() {
        val text = "kelime ".repeat(300).trim() + "."
        val segments = speechSegments(text, turkish).toList()
        assertTrue(segments.size > 1)
        assertTrue(segments.all { it.text.length <= 700 })
        assertEquals(text, segments.joinToString(" ") { it.text })
        for (segment in segments) assertEquals(segment.text, text.substring(segment.start, segment.end))
    }
}
