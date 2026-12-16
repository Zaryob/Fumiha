package io.github.zaryob.fumiha

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class SpokenLanguageTest {
    private val english = Locale.forLanguageTag("en-US")
    private val turkish = "Yaşlı adam cebinden küçük bir defter çıkardı. İçinde yıllar boyunca gördüğü rüzgârların adları yazılıydı, " +
        "ama çocuk bunu anlamadı ve denize baktı. Sonra lambayı yaktı, kendine yeni bir sayfa açtı ve uzun uzun bekledi."
    private val plain = "The old man took a small book from his pocket and the child watched him. There were names in it that he had " +
        "written over the years, and when he read them the wind would turn. Nobody in the harbour spoke about this."

    @Test fun aTurkishPdfIsReadInTurkishOnAnEnglishPhone() = assertEquals("tr", spokenLanguage(turkish, null, english).language)

    @Test fun anEnglishBookStaysEnglishOnATurkishPhoneThoughItNamesTurkishPlaces() =
        assertEquals("en", spokenLanguage("$plain They met in Şişli, Beyoğlu, Kadıköy and Üsküdar.", null, Locale.forLanguageTag("tr-TR")).language)

    @Test fun theTextIsBelievedBeforeAWrongLabel() = assertEquals("tr", spokenLanguage(turkish, "en", english).language)

    @Test fun aRightLabelKeepsItsCountry() = assertEquals("en-GB", spokenLanguage(plain, "en-GB", english).toLanguageTag())

    @Test fun aLanguageNotKnownHereIsTakenFromTheLabel() {
        val polish = "Stary człowiek wyjął z kieszeni mały zeszyt i długo patrzył na morze, a chłopiec stał obok niego w milczeniu. " +
            "Potem zapalił lampę, otworzył nową stronę i zaczął pisać pierwsze słowo, którego nie znał nikt w porcie."
        assertEquals("pl", spokenLanguage(polish, "pl", english).language)
    }

    @Test fun aTitleOfAFewWordsIsStillTurkish() = assertEquals("tr", spokenLanguage("Çalıkuşu. Reşat Nuri Güntekin. İnkılâp Kitabevi", null, english).language)

    @Test fun anEmptyPageSaysNothing() = assertEquals(english, spokenLanguage(" 12 ", null, english))
}
