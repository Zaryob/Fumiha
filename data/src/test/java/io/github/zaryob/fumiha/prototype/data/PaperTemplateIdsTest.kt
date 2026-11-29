package io.github.zaryob.fumiha.prototype.data

import io.github.zaryob.fumiha.engine.BuiltInPaperTemplateIds
import io.github.zaryob.fumiha.engine.COVER_NONE_ID
import io.github.zaryob.fumiha.engine.isCoverTemplateId
import io.github.zaryob.fumiha.engine.isCustomTemplateId
import io.github.zaryob.fumiha.engine.isValidPaperTemplateId
import io.github.zaryob.fumiha.engine.normalizePaperTemplateId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaperTemplateIdsTest {
    @Test fun legacyAndNewBuiltInIdsAreValidWhileCoverNoneIsSelectionOnly() {
        listOf("dot", "ruled", "grid", "blank", "cornell", "todo", "english-4line", "mm-paper", "cover-band").forEach {
            assertTrue(it, isValidPaperTemplateId(it))
        }
        assertTrue(BuiltInPaperTemplateIds.containsAll(listOf("dot", "ruled", "grid", "blank")))
        assertFalse(isValidPaperTemplateId(COVER_NONE_ID))
        assertTrue(isCoverTemplateId("cover-spiral"))
        assertFalse(isCoverTemplateId(COVER_NONE_ID))
        assertFalse(isCoverTemplateId("cornell"))
    }

    @Test fun customIdsRequireNonEmptySuffixAndNormalizeFallsBackToDot() {
        assertTrue(isCustomTemplateId("custom:abc-123"))
        assertFalse(isCustomTemplateId("custom:"))
        assertEquals("custom:abc-123", normalizePaperTemplateId("custom:abc-123"))
        assertEquals("dot", normalizePaperTemplateId("unknown-id"))
        assertEquals("dot", normalizePaperTemplateId(""))
    }

    @Test fun reducerPreservesColonInCustomTemplateIdAndRejectsUnknown() {
        var state = initialCatalogState().reduce("noteCreate:Deneme")
        state = state.reduce("noteTemplate:custom:abc-123")
        assertEquals("custom:abc-123", state.noteTemplate())
        assertEquals("custom:abc-123", state.studyNotebooks().first().template)

        state = state.reduce("noteTemplate:not-a-template")
        assertEquals("custom:abc-123", state.noteTemplate())
    }
}
