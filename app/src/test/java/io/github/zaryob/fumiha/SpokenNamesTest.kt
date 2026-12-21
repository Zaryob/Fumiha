package io.github.zaryob.fumiha
import io.github.zaryob.fumiha.engine.speechOffset
import io.github.zaryob.fumiha.engine.spokenText
import io.github.zaryob.fumiha.engine.SpokenNames

import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class SpokenNamesTest {
    private val turkish = Locale.forLanguageTag("tr")

    @After fun forget() { SpokenNames.current = SpokenNames() }

    @Test fun aForeignNameIsSaidAsItSoundsInATurkishBookOnly() {
        assertEquals("Maykıl geldi, Maykıl'ın annesi de.", spokenText("Michael geldi, Michael’ın annesi de.".replace('’', '\''), turkish))
        assertEquals("Michael came.", spokenText("Michael came.", Locale.ENGLISH))
        assertEquals("Mişel Fuko ile MAYIS", spokenText("Michel Foucault ile MAYIS", turkish))
    }

    @Test fun accentsAndCapitalsDoNotHideAName() {
        assertEquals("Jijek", spokenText("Žižek", turkish))
        assertEquals("Röne Dekart", spokenText("RENÉ DESCARTES", turkish))
    }

    @Test fun theLongestNameIsTakenFirst() {
        assertEquals("Sen Simon ve Şarl Bodler, Çarls Dikıns", spokenText("Saint-Simon ve Charles Baudelaire, Charles Dickens", turkish))
        assertEquals("Şarl dö Gol", spokenText("Charles de Gaulle", turkish))
    }

    @Test fun turkishWordsAreLeftAlone() {
        val text = "Anne sade bir Helen heykeli gördü. Gide gide Marksist oldu, de sade bir hayat. Can Frank öder."
        assertEquals(text, spokenText(text, turkish))
    }

    @Test fun theReadersOwnWordComesFirstInEveryLanguage() {
        SpokenNames.current = SpokenNames(mapOf("Michael" to "Mihael", "Cemil Meriç" to "Cemil Merich"))
        assertEquals("Mihael", spokenText("Michael", turkish))
        assertEquals("Cemil Merich wrote.", spokenText("Cemil Meriç wrote.", Locale.ENGLISH))
        SpokenNames.current = SpokenNames()
        assertEquals("Maykıl", spokenText("Michael", turkish))
    }

    @Test fun pageTurnsFollowTheLongerOrShorterSound() {
        val text = "Schopenhauer bunu yazdı."
        assertEquals("Şopenhavır ".length, speechOffset(text, text.indexOf("bunu"), turkish))
    }

    @Test fun onlyTheNameIsTakenFromASelection() {
        assertEquals("Michael", SpokenNames.named(" “Michael’ın "))
        assertEquals("Jean-Paul Sartre", SpokenNames.named("Jean-Paul  Sartre,"))
        assertEquals("", SpokenNames.named("bu kadar uzun bir cümle bir ad olamaz"))
    }
}
