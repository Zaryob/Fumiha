package io.github.zaryob.fumiha.prototype.data

import io.github.zaryob.fumiha.engine.SpokenNames
import org.junit.Test
import org.junit.Assert.assertEquals

class SpokenNamesCommonTest {

    @Test
    fun savedPronunciationsKeepTheExactPunctuationBetweenWords() {
        val names = SpokenNames(mapOf("D. H. Lawrence" to "David Herbert Lawrence", "O’Connor" to "O Connor"))
        assertEquals("David Herbert Lawrence, O Connor.", names.apply("D. H. Lawrence, O’Connor.", "en"))
        assertEquals("D, H, Lawrence", names.apply("D, H, Lawrence", "en"))
    }

    @Test
    fun appliesTurkishBuiltInAndCustomOverridesAcrossPlatforms() {
        val defaults = SpokenNames()
        assertEquals(
            "Maykıl geldi, Maykıl'ın annesi de.",
            defaults.apply("Michael geldi, Michael'ın annesi de.", "tr-TR"),
        )
        assertEquals("Michael came.", defaults.apply("Michael came.", "en-US"))
        assertEquals("Jijek", defaults.apply("Žižek", "tr"))
        assertEquals("Röne Dekart", defaults.apply("RENÉ DESCARTES", "tr"))
        assertEquals(
            "Sen Simon ve Şarl Bodler, Çarls Dikıns",
            defaults.apply("Saint-Simon ve Charles Baudelaire, Charles Dickens", "tr"),
        )
        assertEquals("Şarl dö Gol", defaults.apply("Charles de Gaulle", "tr"))

        val turkishSentence = "Anne sade bir Helen heykeli gördü. Gide gide Marksist oldu, de sade bir hayat. Can Frank öder."
        assertEquals(turkishSentence, defaults.apply(turkishSentence, "tr"))

        val custom = SpokenNames(mapOf("Michael" to "Mihael", "Cemil Meriç" to "Cemil Merich"))
        assertEquals("Mihael", custom.apply("Michael", "tr"))
        assertEquals("Cemil Merich wrote.", custom.apply("Cemil Meriç wrote.", "en"))

        assertEquals("Michael", SpokenNames.named(" “Michael’ın "))
        assertEquals("Jean-Paul Sartre", SpokenNames.named("Jean-Paul  Sartre,"))
        assertEquals("", SpokenNames.named("bu kadar uzun bir cümle bir ad olamaz"))
    }
}
