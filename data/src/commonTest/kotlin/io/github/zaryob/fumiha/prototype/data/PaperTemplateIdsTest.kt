package io.github.zaryob.fumiha.prototype.data

import io.github.zaryob.fumiha.engine.BuiltInPaperTemplateIds
import io.github.zaryob.fumiha.engine.COVER_NONE_ID
import io.github.zaryob.fumiha.engine.CalendarDate
import io.github.zaryob.fumiha.engine.DatedPlanner
import io.github.zaryob.fumiha.engine.datedTemplate
import io.github.zaryob.fumiha.engine.datedTemplates
import io.github.zaryob.fumiha.engine.isCoverTemplateId
import io.github.zaryob.fumiha.engine.isCustomTemplateId
import io.github.zaryob.fumiha.engine.isValidPaperTemplateId
import io.github.zaryob.fumiha.engine.normalizePaperTemplateId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.Test

class PaperTemplateIdsTest {
    @Test fun legacyAndNewBuiltInIdsAreValidWhileCoverNoneIsSelectionOnly() {
        listOf("dot", "ruled", "grid", "blank", "cornell", "todo", "english-4line", "mm-paper", "cover-band").forEach {
            assertTrue(isValidPaperTemplateId(it), it)
        }
        assertTrue(BuiltInPaperTemplateIds.containsAll(listOf("dot", "ruled", "grid", "blank")))
        assertFalse(isValidPaperTemplateId(COVER_NONE_ID))
        assertTrue(isCoverTemplateId("cover-spiral"))
        assertFalse(isCoverTemplateId(COVER_NONE_ID))
        assertFalse(isCoverTemplateId("cornell"))
    }

    @Test fun datedPlannerPagesNameARealDayAndFollowOneAnother() {
        assertTrue(isValidPaperTemplateId("day@2026-12-17"))
        assertTrue(isValidPaperTemplateId("week@2026-12-14"))
        assertFalse(isValidPaperTemplateId("day@2026-02-30"))
        assertFalse(isValidPaperTemplateId("month@2026-12-01"))
        assertFalse(isValidPaperTemplateId("day@"))
        assertEquals("week@2026-12-14", normalizePaperTemplateId("week@2026-12-14"))
        assertEquals("day@2027-01-01", datedTemplate("day@2026-12-31")?.next()?.id)
        assertEquals("week@2026-12-21", datedTemplate("week@2026-12-14")?.next()?.id)
        assertEquals(
            listOf("week@2026-12-28", "week@2027-01-04", "week@2027-01-11"),
            datedTemplates(DatedPlanner.WEEK, CalendarDate(2026, 12, 28), 3),
        )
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
