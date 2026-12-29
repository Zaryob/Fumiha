package io.github.zaryob.fumiha.reader

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PhoneCropRowsTest {
    @Test
    fun theEdgesAreCutOnlyWhileThePageIsLaidOutCropped() {
        assertEquals("off", cropChoice("page", "manual"))
        assertEquals("off", cropChoice("split", "auto"))
        assertEquals("auto", cropChoice("crop", "auto"))
        assertEquals("auto", cropChoice("crop", ""))
        assertEquals("manual", cropChoice("crop", "manual"))
    }

    @Test
    fun thereIsSomethingToClearOnceThePageIsCroppedOrHasRegions() {
        assertFalse(cropHasSomethingToClear("page", "", "", 0))
        assertFalse(cropHasSomethingToClear("split", "", "", 0))
        assertTrue(cropHasSomethingToClear("crop", "", "", 0))
        assertTrue(cropHasSomethingToClear("custom", "", "", 0))
        assertTrue(cropHasSomethingToClear("page", "0.1,0.1,0.9,0.9", "", 0))
        assertTrue(cropHasSomethingToClear("page", "", "0.1,0.1,0.9,0.9", 0))
        assertTrue(cropHasSomethingToClear("page", "", "", 2))
    }
}
