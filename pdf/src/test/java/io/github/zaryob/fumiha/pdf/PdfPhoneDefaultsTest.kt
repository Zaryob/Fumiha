package io.github.zaryob.fumiha.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PdfPhoneDefaultsTest {
    @Test fun unconfiguredPdfsDefaultToCropAndWidthOnPhonesOnly() {
        assertEquals("crop", defaultPdfLayout(isPdf = true, isPhone = true))
        assertEquals("page", defaultPdfLayout(isPdf = true, isPhone = false))
        assertEquals("page", defaultPdfLayout(isPdf = false, isPhone = true))

        assertEquals("width", defaultPdfZoom(isPdf = true, isPhone = true, hasSavedLayout = false))
        assertEquals("fit", defaultPdfZoom(isPdf = true, isPhone = true, hasSavedLayout = true))
        assertEquals("fit", defaultPdfZoom(isPdf = true, isPhone = false, hasSavedLayout = false))
        assertEquals("fit", defaultPdfZoom(isPdf = false, isPhone = true, hasSavedLayout = false))
    }

    @Test fun verticalSteppingKeepsOverlapAndSignalsBoundary() {
        // 1000 px viewport -> step 880 px (12% overlap)
        assertEquals(880, nextVerticalStep(panY = 0, maxPanY = 1200, viewportHeight = 1000, direction = 1))
        assertEquals(1200, nextVerticalStep(panY = 880, maxPanY = 1200, viewportHeight = 1000, direction = 1))
        assertNull(nextVerticalStep(panY = 1200, maxPanY = 1200, viewportHeight = 1000, direction = 1))

        // Backward stepping returns cleanly to top then signals previous page.
        assertEquals(320, nextVerticalStep(panY = 1200, maxPanY = 1200, viewportHeight = 1000, direction = -1))
        assertEquals(0, nextVerticalStep(panY = 320, maxPanY = 1200, viewportHeight = 1000, direction = -1))
        assertNull(nextVerticalStep(panY = 0, maxPanY = 1200, viewportHeight = 1000, direction = -1))

        // No overflow -> immediate page turn.
        assertNull(nextVerticalStep(panY = 0, maxPanY = 0, viewportHeight = 1000, direction = 1))
    }
}
