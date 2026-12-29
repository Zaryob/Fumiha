package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What the translation beside a tablet's book says for each state of the translator. */
class TabletTranslationNoticeTest {
    private fun said(status: String, unsupported: Boolean = false, hasText: Boolean = false, slow: Boolean = false, packAsked: Boolean = false) =
        translationNotice(status, unsupported, hasText, slow, packAsked)

    @Test
    fun everyStateOfAPackHasItsOwnWords() {
        assertEquals(TranslationNotice.PACK_NEEDED, said("need_model"))
        assertEquals(TranslationNotice.PACK_COMING, said("downloading"))
        assertEquals(TranslationNotice.PACK_SLOW, said("downloading", slow = true))
        assertEquals(TranslationNotice.PACK_WAITS_WIFI, said("waiting_wifi"))
        assertEquals(TranslationNotice.OFFLINE, said("offline"))
        assertEquals(TranslationNotice.PACK_FAILED, said("error", packAsked = true))
        assertEquals(TranslationNotice.FAILED, said("error"))
    }

    @Test
    fun aLanguageThatIsNotKnownIsSaidBeforeTheFailure() {
        assertEquals(TranslationNotice.UNSUPPORTED, said("error", unsupported = true))
    }

    @Test
    fun theTranslationItselfIsLeftAlone() {
        assertNull(said("ready", hasText = true))
        assertNull(said("translating", hasText = true))
        assertEquals(TranslationNotice.TRANSLATING, said("translating"))
    }
}
