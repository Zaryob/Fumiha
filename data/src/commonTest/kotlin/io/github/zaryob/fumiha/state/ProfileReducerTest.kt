package io.github.zaryob.fumiha.state

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProfileReducerTest {

    @Test
    fun editSeedsDraftsAndSaveKeepsThem() {
        var state = initialCatalogState()
            .update("profile.name" to "Ada Lovelace", "profile.bio" to "Mathematician", "profile.accent" to "sage")

        state = state.reduce("profileEdit")
        assertTrue(state.b("profile.edit"))
        assertEquals("Ada Lovelace", state.s("profile.draft.name"))
        assertEquals("Mathematician", state.s("profile.draft.bio"))
        assertEquals("sage", state.s("profile.draft.accent"))

        state = state.reduce("set:profile.draft.name:Grace Hopper")
            .reduce("set:profile.draft.current:Notes on the Mark I")
            .reduce("profileSave")

        assertFalse(state.b("profile.edit"))
        assertEquals("Grace Hopper", state.s("profile.name"))
        assertEquals("Notes on the Mark I", state.s("profile.current"))
        assertEquals("sage", state.s("profile.accent"))
    }

    @Test
    fun cancelLeavesTheSavedProfileAlone() {
        var state = initialCatalogState().update("profile.name" to "Ada")
        state = state.reduce("profileEdit")
            .reduce("set:profile.draft.name:Grace")
            .reduce("profileCancel")

        assertFalse(state.b("profile.edit"))
        assertEquals("Ada", state.s("profile.name"))
    }

    @Test
    fun backLeavesEditModeBeforeTheScreen() {
        var state = initialCatalogState()
            .update("screen" to "profile", "profile.name" to "Ada")
            .reduce("profileEdit")
            .reduce("set:profile.draft.name:Grace")
            .reduce("back")

        assertEquals("profile", state.s("screen"))
        assertFalse(state.b("profile.edit"))
        assertEquals("Ada", state.s("profile.name"))
    }

    @Test
    fun bioAndNameAreClampedWhenSaved() {
        var state = initialCatalogState().reduce("profileEdit")
        state = state.reduce("set:profile.draft.bio:${"a".repeat(PROFILE_BIO_LIMIT + 40)}")
            .reduce("set:profile.draft.name:${"n".repeat(PROFILE_NAME_LIMIT + 10)}")
            .reduce("profileSave")

        assertEquals(PROFILE_BIO_LIMIT, state.s("profile.bio").length)
        assertEquals(PROFILE_NAME_LIMIT, state.s("profile.name").length)
    }

    @Test
    fun genresStopAtFiveAndIgnoreDuplicates() {
        var state = initialCatalogState().reduce("profileEdit")
        repeat(PROFILE_GENRE_LIMIT + 2) { index ->
            state = state.reduce("set:profile.genre.input:genre $index").reduce("profileGenreAdd")
        }
        assertEquals(PROFILE_GENRE_LIMIT, state.strings("profile.draft.genres").size)

        // A duplicate in another case is the same genre.
        state = state.reduce("set:profile.genre.input:GENRE 0").reduce("profileGenreAdd")
        assertEquals(PROFILE_GENRE_LIMIT, state.strings("profile.draft.genres").size)

        state = state.reduce("profileGenreRemove:0")
        assertEquals(PROFILE_GENRE_LIMIT - 1, state.strings("profile.draft.genres").size)
        assertFalse(state.strings("profile.draft.genres").contains("genre 0"))

        state = state.reduce("profileSave")
        assertEquals(PROFILE_GENRE_LIMIT - 1, state.strings("profile.genres").size)
    }

    @Test
    fun unknownAccentFallsBackToTheDefault() {
        val state = initialCatalogState()
            .reduce("profileEdit")
            .reduce("set:profile.draft.accent:not-a-colour")
            .reduce("profileSave")

        assertEquals(PROFILE_ACCENT_DEFAULT, state.s("profile.accent"))
    }

    @Test
    fun streakCountsBackFromToday() {
        assertEquals(4, readingStreakDays(listOf(0L, 0L, 0L, 5L, 5L, 5L, 5L)))
        // Nothing yet today still leaves yesterday's streak standing.
        assertEquals(3, readingStreakDays(listOf(5L, 5L, 5L, 0L)))
        assertEquals(0, readingStreakDays(listOf(0L, 0L, 0L)))
        assertEquals(1, readingStreakDays(emptyList(), activeTodayExtraMillis = 60_000L))
    }

    @Test
    fun streakCrossesWeekBoundariesAndStopsAtAGap() {
        // Two Monday-first weeks read in a row still count as one streak.
        assertEquals(14, readingStreakDays(List(14) { 5L }))
        // A missed day ends the streak at the first day read after it.
        assertEquals(3, readingStreakDays(listOf(5L, 5L, 0L, 5L, 5L, 5L)))
        // The whole window counts, not just the week leading up to today.
        assertEquals(READING_STREAK_WINDOW_DAYS, readingStreakDays(List(READING_STREAK_WINDOW_DAYS) { 1L }))
    }

    @Test
    fun initialsUseTheFirstTwoWords() {
        assertEquals("AL", profileInitials("Ada Lovelace"))
        assertEquals("A", profileInitials("  Ada  "))
        assertEquals("", profileInitials("   "))
    }

    @Test
    fun choosingAPhotoStaysADraftUntilSave() {
        var state = initialCatalogState()
            .update("profile.photo" to "", "profile.photoRev" to 3)

        state = state.reduce("profileEdit").reduce("profilePhotoChosen:photo.draft.jpg")

        assertEquals("photo.draft.jpg", state.s("profile.draft.photo"))
        assertEquals(4, state.i("profile.draft.photoRev"))
        assertEquals("", state.s("profile.photo"))
        assertEquals(3, state.i("profile.photoRev"))

        state = state.reduce("profileSave")

        assertFalse(state.b("profile.edit"))
        assertEquals("photo.draft.jpg", state.s("profile.photo"))
        assertEquals(4, state.i("profile.photoRev"))
        assertEquals("", state.s("profile.draft.photo"))
    }

    @Test
    fun cancelDiscardsTheDraftPhotoAndKeepsTheSavedOne() {
        var state = initialCatalogState()
            .update("profile.photo" to "photo.jpg", "profile.photoRev" to 2)

        state = state.reduce("profileEdit").reduce("profilePhotoChosen:photo.draft.jpg")
        state = state.reduce("profileCancel")

        assertEquals("photo.jpg", state.s("profile.photo"))
        assertEquals(2, state.i("profile.photoRev"))
        assertEquals("", state.s("profile.draft.photo"))
    }

    @Test
    fun removingAPhotoClearsBothKeysOnSave() {
        var state = initialCatalogState()
            .update("profile.photo" to "photo.jpg", "profile.photoRev" to 5)

        state = state.reduce("profileEdit").reduce("profilePhotoRemoved")

        assertEquals("", state.s("profile.draft.photo"))
        assertEquals(6, state.i("profile.draft.photoRev"))
        assertEquals("photo.jpg", state.s("profile.photo"))

        state = state.reduce("profileSave")

        assertEquals("", state.s("profile.photo"))
        assertEquals(0, state.i("profile.photoRev"))
    }

    @Test
    fun savingWithoutAPhotoChangeKeepsItsRevision() {
        var state = initialCatalogState()
            .update("profile.photo" to "photo.jpg", "profile.photoRev" to 1)

        state = state.reduce("profileEdit").reduce("set:profile.draft.name:Ada").reduce("profileSave")

        assertEquals("photo.jpg", state.s("profile.photo"))
        assertEquals(1, state.i("profile.photoRev"))
    }

    @Test
    fun savingWithoutAPhotoSaysItWasNotRemoved() {
        var state = initialCatalogState().update("profile.name" to "Ada")
        state = state.reduce("profileEdit")
            .reduce("set:profile.draft.bio:Kıyıda bir yaz")
            .reduce("profileSave")
        assertEquals("", state.s("profile.photo"))
        // No photo here is not a removal: a sync must keep the photo the other device holds.
        assertFalse(state.b("profile.photoRemoved"))
    }

    @Test
    fun removingAPhotoIsStatedWhenSaved() {
        var state = initialCatalogState().update("profile.photo" to "photo.jpg", "profile.photoRev" to 2)
        state = state.reduce("profileEdit").reduce("profilePhotoRemoved").reduce("profileSave")
        assertEquals("", state.s("profile.photo"))
        assertTrue(state.b("profile.photoRemoved"))
    }

    @Test
    fun choosingAPhotoAgainSaysItIsNotRemoved() {
        var state = initialCatalogState()
            .update("profile.photo" to "", "profile.photoRev" to 0, "profile.photoRemoved" to true)
        state = state.reduce("profileEdit")
            .reduce("profilePhotoChosen:photo.draft.jpg")
            .reduce("profileSave")
        assertEquals("photo.draft.jpg", state.s("profile.photo"))
        assertFalse(state.b("profile.photoRemoved"))
    }

    @Test
    fun photoActionsOutsideEditModeChangeNothing() {
        val state = initialCatalogState()
            .update("profile.photo" to "photo.jpg", "profile.photoRev" to 1)
            .reduce("profilePhotoRemoved")

        assertEquals("photo.jpg", state.s("profile.photo"))
        assertEquals(1, state.i("profile.photoRev"))
        assertEquals("", state.s("profile.draft.photo"))
    }
}
