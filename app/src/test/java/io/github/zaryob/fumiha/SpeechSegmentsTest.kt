package io.github.zaryob.fumiha

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechSegmentsTest {
    private val turkish = Locale.forLanguageTag("tr")

    @Test fun pageTurnsUseSpokenOffsetsOnEveryReplay() {
        val text = "Dr. Can yaz-\nmaya başladı."
        val breaks = listOf(text.indexOf("Can") to 2, text.indexOf("maya") to 3)
        val shown = mutableListOf<Int>()
        repeat(2) {
            val turns = checkNotNull(speechPageTurns(text, turkish, breaks) { shown.add(it) })
            turns.at("Doktor".lastIndex)
            assertTrue(shown.isEmpty())
            turns.at("Doktor ".length)
            assertEquals(listOf(2), shown)
            turns.at("Doktor Can yaz".length)
            turns.at("Doktor Can yazmaya".length)
            assertEquals(listOf(2, 3), shown)
            shown.clear()
        }
    }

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

    @Test fun titlesAndInitialsDoNotEndASentence() {
        val turkish = java.util.Locale.forLanguageTag("tr")
        assertEquals(
            listOf("Prof. Dr. C. Meriç geldi.", "Sonra oturdu."),
            speechSentences("Prof. Dr. C. Meriç geldi. Sonra oturdu.", turkish).toList(),
        )
        assertEquals(listOf("Yazan A."), speechSentences("Yazan A.", turkish).toList())
    }

    @Test fun theNaturalVoiceGetsItsTextAsItWasTaughtToReadIt() {
        val turkish = java.util.Locale.forLanguageTag("tr")
        assertEquals("<tr>\"Evet\" dedi - sonra gitti.</tr>", neuralPrompt("“Evet” dedi — sonra gitti", turkish))
        // Accents are written apart from their letters, as in the text it learned from.
        assertEquals("<tr>" + java.text.Normalizer.normalize("Ağaç?", java.text.Normalizer.Form.NFKD) + "</tr>", neuralPrompt("Ağaç ?", turkish))
        assertEquals("<na>Salve.</na>", neuralPrompt("Salve", java.util.Locale.forLanguageTag("la")))
        assertEquals("", neuralPrompt("* * *", turkish))
    }

    @Test fun aLongSentenceIsReadInBreaths() {
        val long = List(30) { "kelime$it" }.joinToString(" ") + ", " + List(30) { "devam$it" }.joinToString(" ")
        val parts = breaths(long, 260)
        assertEquals(true, parts.size > 1 && parts.all { it.length <= 260 })
        assertEquals(long, parts.joinToString(" "))
        assertEquals(listOf("Kısa."), breaths("Kısa."))
    }

    @Test fun aSentenceThatWouldNotBeReadyInTimeBeginsShortAndGrows() {
        val text = "DAVID HENRY THOREAU, Temmuz 1817'de Massachusetts eyaletine bağlı küçük bir kasaba olan Concord'da bir " +
            "kurşunkalem imalatçısının üçüncü çocuğu olarak dünyaya gelir ve hayatını orada geçirir."
        // Nothing asked of it, a sentence is one breath.
        assertEquals(listOf(text), breaths(text))
        // Behind a heading of a second and a half, only some thirty letters can be ready in time.
        val parts = breaths(text, first = 30, growth = 2.5f)
        assertEquals(text, parts.joinToString(" "))
        assertEquals(true, parts.size > 2 && parts.first().length <= 30)
        // Every breath can be made while the one before it sounds, with a word's slack.
        parts.zipWithNext().forEach { (before, after) -> assertEquals("$before | $after", true, after.length <= maxOf(30, (before.length * 2.5f).toInt()) + 25) }
        // A device that barely keeps up gains nothing from smaller breaths after the first.
        assertEquals(2, breaths(text, first = 30, growth = .9f).size)
    }

    @Test fun aChosenWordIsFoundWhereItStandsAndNotWhereItStoodFirst() {
        val text = "Bir ev gördü. Sonra başka bir ev gördü ve durdu."
        val at = passageStart(text, "gördü. Sonra başka bir ", "ev", " gördü ve durdu.")
        assertEquals(text.lastIndexOf("ev g"), at)
        assertEquals(text.indexOf("Sonra"), sentenceStart(text, at!!, Locale("tr")))
    }

    @Test fun aChosenPassageIsFoundAcrossLineBreaksAndSoftHyphens() {
        val text = "İlk cümle burada. Uzun bir kelime\nbölünmüş olabilir."
        assertEquals(text.indexOf("kelime"), passageStart(text, "Uzun  bir ", "ke\u00adlime bölün", "müş olabilir."))
    }

    @Test fun aPassageThatRunsIntoTheNextParagraphIsFoundInTheFirst() {
        val text = "Söz burada bitiyor."
        assertEquals(text.indexOf("bitiyor"), passageStart(text, "Söz burada ", "bitiyor.\nYeni paragraf", " başlıyor."))
    }

    @Test fun aPassageFromAnotherParagraphIsNotFound() {
        assertEquals(null, passageStart("Ama kimse gelmedi o gün.", "Herkes bekledi. ", "Ama", " sonra kapı çaldı."))
    }

    @Test fun aLongSentenceBeginsWithAShortBreathAndLosesNothing() {
        val text = "Bu çalışma, yukarıda da belirttiğimiz gibi, belli bir hayat akışı, belli bir fikrî gelişme süreci içinde, " +
            "Cemil Meriç’in düşüncelerinden, izlenimlerinden, duygularından, anılarından, en önemlisi, şuurlu bir kendini sigaya çekme gayretinden kaynaklanan yazılarıdır."
        val parts = breaths(text)
        assertTrue(parts.first().length in 25..90)
        assertTrue(parts.dropLast(1).all { it.last() == ',' })
        assertEquals(text, parts.joinToString(" "))
    }

    @Test fun aSentenceWithoutCommasIsNotCutShort() {
        val text = "Bir cümle " + "uzun ".repeat(30) + "sürüyor."
        assertEquals(listOf(text), breaths(text))
    }

    @Test fun datesTimesAndDialogueStayTogether() {
        val book = "Uzm. Dr. E. Kaya 29. Ekim günü saat 12.30'da geldi. “Başlayalım mı?” diye sordu. Eve döndük."
        assertEquals(listOf("Uzm. Dr. E. Kaya 29. Ekim günü saat 12.30'da geldi.", "“Başlayalım mı?” diye sordu.", "Eve döndük."),
            speechSentences(book, turkish).toList())
        assertEquals(listOf("T.C. Merkez Bankası 3. Bölüm için toplandı.", "Dağıldılar."),
            speechSentences("T.C. Merkez Bankası 3. Bölüm için toplandı. Dağıldılar.", turkish).toList())
    }

    @Test fun speechCleanupDoesNotChangeHighlightOffsets() {
        val text = "Prof. Dr. Can oku-\r\nmaya devam etti .\nİstan\u00adbul ’ da buluştu."
        val segments = speechSegments(text, turkish).toList()
        assertEquals(listOf("Profesör Doktor Can okumaya devam etti.", "İstanbul’da buluştu."),
            segments.map { spokenText(it.text, turkish) })
        for (segment in segments) assertEquals(segment.text, text.substring(segment.start, segment.end))
    }

    @Test fun breathCutsRespectNumbersAndPhrases() {
        val text = "Ertesi sabah kahvaltıdan sonra saat 10:45 sıralarında 12,75 lira ödeyip bilet aldık, " +
            "sonra yola çıkmak için diğer yolcularla birlikte bekledik."
        assertEquals(listOf(text), breaths(text))
        val parts = breaths(text, 92)
        assertTrue(parts.first().endsWith("aldık,"))
        assertEquals(text, parts.joinToString(" "))
        val clause = "Yıllar önce buraya hep beraber geldik ve burada uzun zaman mutlu bir hayat sürdük."
        assertEquals("Yıllar önce buraya hep beraber geldik", breaths(clause, 50).first())
        assertEquals("<tr>devam,</tr>", neuralPrompt("devam", turkish, continuing = true))
    }

    @Test fun unspacedTextNeverLosesPartOfACharacter() {
        val text = "一".repeat(259) + "𠮷" + "一".repeat(450)
        val chunks = breaths(text)
        assertEquals(text, chunks.joinToString(""))
        assertTrue(chunks.all { it.length <= 260 && !it.first().isLowSurrogate() && !it.last().isHighSurrogate() })
    }
}
