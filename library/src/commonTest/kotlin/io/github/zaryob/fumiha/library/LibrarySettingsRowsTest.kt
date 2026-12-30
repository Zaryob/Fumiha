package io.github.zaryob.fumiha.library

import io.github.zaryob.fumiha.state.CatalogView
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LibrarySettingsRowsTest {
    @Test
    fun aLibraryThatDeletesShowsNoBringBackRow() {
        // iOS removes a book for good, so "Removed books → bring back" would do nothing there.
        assertFalse(showsRemovedBooks(CatalogView(removeDeletesBook = true)))
        // A library that hides its books has some to bring back.
        assertTrue(showsRemovedBooks(CatalogView(removeDeletesBook = false)))
        assertTrue(showsRemovedBooks(null))
    }

    @Test
    fun theSleepTimerIsShownOnlyWhereItIsHonoured() {
        assertFalse(showsSleepTimer(CatalogView(supportsSleepTimer = false)))
        assertTrue(showsSleepTimer(CatalogView(supportsSleepTimer = true)))
        assertTrue(showsSleepTimer(null))
    }

    @Test
    fun theVolumeKeysAreOfferedOnlyWhereTheyTurnPages() {
        assertFalse(showsVolumeKeys(CatalogView(supportsVolumeKeys = false)))
        assertTrue(showsVolumeKeys(CatalogView()))
    }

    @Test
    fun motionSettingsAreHiddenOnEInk() {
        assertFalse(showsMotionSettings(eInk = true))
        assertTrue(showsMotionSettings(eInk = false))
    }
}
