package io.github.zaryob.fumiha.library

import kotlin.test.Test
import kotlin.test.assertEquals

class PhoneSettingsTest {
    @Test
    fun aStepIsWrittenWithAsManyDecimalsAsItHas() {
        assertEquals("19", phoneStepText(19.0, 1.0))
        assertEquals("1,0", phoneStepText(1.0, 0.1, ','))
        assertEquals("1.55", phoneStepText(1.55, 0.05))
        // Steps added up in binary do not show their dust.
        assertEquals("1.30", phoneStepText(1.0 + 0.05 * 6, 0.05))
    }
}
