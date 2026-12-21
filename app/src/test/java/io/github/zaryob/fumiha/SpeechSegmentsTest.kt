package io.github.zaryob.fumiha
import io.github.zaryob.fumiha.engine.breathLetters
import io.github.zaryob.fumiha.engine.breaths
import io.github.zaryob.fumiha.engine.speechPageTurns
import io.github.zaryob.fumiha.engine.speechSentences
import io.github.zaryob.fumiha.engine.SpeechSegment
import io.github.zaryob.fumiha.engine.SpokenNames
import io.github.zaryob.fumiha.engine.spokenText
import io.github.zaryob.fumiha.engine.sentenceStart
import io.github.zaryob.fumiha.engine.speechSegments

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

    @Test fun aSentenceTheVoiceCanTakeIsOneBreath() {
        val text = "DAVID HENRY THOREAU, Temmuz 1817'de Massachusetts eyaletine bağlı küçük bir kasaba olan Concord'da bir " +
            "kurşunkalem imalatçısının üçüncü çocuğu olarak dünyaya gelir ve hayatını orada geçirir."
        assertEquals(listOf(text), breaths(text))
        val long = "Yaşlı adam cebinden küçük bir defter çıkardı, sayfaları sararmış, kenarları kıvrılmıştı ve içinde " +
            "yıllar boyunca gördüğü rüzgârların adları, estikleri günler, getirdikleri kum ve yağmurlar, bir de yanlarında " +
            "taşıdıkları kokular yazılıydı."
        assertTrue(long.length in 210..260)
        assertEquals(listOf(long), breaths(long))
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

    @Test fun aSentenceLongerThanTheVoiceTakesIsCutWhereItPausesAndLosesNothing() {
        val text = "Bu çalışma, yukarıda da belirttiğimiz gibi, belli bir hayat akışı, belli bir fikrî gelişme süreci içinde, " +
            "Cemil Meriç’in düşüncelerinden, izlenimlerinden, duygularından, anılarından, en önemlisi, şuurlu bir kendini sigaya çekme gayretinden kaynaklanan yazılarıdır."
        assertTrue(text.length > 260)
        val parts = breaths(text)
        assertEquals(2, parts.size)
        assertTrue(parts.all { it.length <= 260 })
        assertTrue(parts.first().last() == ',')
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

    @Test fun japaneseSentencesEndAtTheirOwnStops() {
        val text = "吾輩は猫である。名前はまだ無い。どこで生れたかとんと見当がつかぬ。「何だ、これは？」と聞いた。"
        assertEquals(
            listOf("吾輩は猫である。", "名前はまだ無い。", "どこで生れたかとんと見当がつかぬ。", "「何だ、これは？」と聞いた。"),
            speechSentences(text, Locale.JAPANESE).toList(),
        )
    }

    @Test fun aLongJapaneseSentenceIsCutAfterItsCommas() {
        val clauses = "山路を登りながら、こう考えた、智に働けば角が立つ、情に棹させば流される、意地を通せば窮屈だ、"
        val text = clauses.repeat(6) + "とかくに人の世は住みにくい。"
        val limit = breathLetters(Locale.JAPANESE)
        assertEquals(120, limit)
        assertEquals(120, breathLetters(Locale.KOREAN))
        assertEquals(260, breathLetters(Locale.forLanguageTag("tr")))
        val parts = breaths(text, limit)
        assertTrue(parts.size >= 3)
        assertEquals(text, parts.joinToString(""))
        assertTrue(parts.toString(), parts.all { it.length <= limit })
        assertTrue(parts.toString(), parts.dropLast(1).all { it.endsWith("、") })
        // A quotation is not parted from the stop that closes it.
        val quoted = "彼は「そうだ、それでいいのだ、きっとそうなのだ。」と" + "静かに何度も何度も繰り返して".repeat(4) + "言った。"
        breaths(quoted, 40).drop(1).forEach { part -> assertTrue(part, part.first() !in "」。、") }
    }

    @Test fun japaneseWithoutStopsIsCutWhereAWordBegins() {
        val text = "これは句読点のない長い文でどこにも切れ目がなく".repeat(12)
        val parts = breaths(text, breathLetters(Locale.JAPANESE))
        assertEquals(text, parts.joinToString(""))
        assertTrue(parts.all { it.length <= 120 })
        parts.zipWithNext { before, next ->
            assertTrue("$before | $next", before.last() in 'ぁ'..'ゖ' && next.first() !in 'ぁ'..'ゖ')
        }
    }

    @Test fun theNaturalVoiceHearsAJapaneseBreathEndInItsOwnComma() {
        val japanese = Locale.JAPANESE
        fun taught(text: String) = "<ja>" + java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKD) + "</ja>"
        assertEquals(taught("吾輩は猫である、"), neuralPrompt("吾輩は猫である", japanese, continuing = true))
        assertEquals(taught("こう考えた、"), neuralPrompt("こう考えた、", japanese, continuing = true))
        assertEquals(taught("名前はまだ無い。"), neuralPrompt("名前はまだ無い。", japanese))
        assertEquals(taught("こえをきく."), neuralPrompt("こゑをきく", japanese))
    }

    @Test fun lettersTheVoiceWasNeverTaughtAreLeftOutAndTold() {
        val known = LongArray(0x3100) { -1L }
        "<ja>/ねこ。".forEachIndexed { index, letter -> known[letter.code] = index + 1L }
        assertEquals(listOf(1L, 2L, 3L, 4L, 6L, 7L, 8L, 1L, 5L, 2L, 3L, 4L), neuralLetters("<ja>ねこ。</ja>", known).toList())
        assertEquals("", untaughtLetters("<ja>ねこ。</ja>", known))
        assertEquals(listOf(6L, 7L, 8L), neuralLetters("ね鑢こ𠮟。", known).toList())
        assertEquals("鑢𠮟", untaughtLetters("ね鑢こ鑢𠮟。", known))
    }
}
