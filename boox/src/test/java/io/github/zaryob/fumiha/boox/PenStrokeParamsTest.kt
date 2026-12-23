package io.github.zaryob.fumiha.boox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PenStrokeParamsTest {
    @Test
    fun theBallpointDoesNotFollowTheHandAndTheFountainPenDoes() {
        assertEquals(0f, penStrokeParams("ballpoint", 11.6f)!!.first, 0f)
        assertNull(penStrokeParams("pen", 11.6f))
        assertEquals(0.3f, FOUNTAIN_PARAMS.first, 0f)
        assertEquals(FOUNTAIN_PARAMS.second, penStrokeParams("ballpoint", 11.6f)!!.second, 0f)
    }

    @Test
    fun theSquareNibKeepsItsRatioAndAngle() {
        assertEquals(calligraphyNibRatio(32f) to calligraphyParamAngle("calligraphy"), penStrokeParams("calligraphy", 32f))
    }

    @Test
    fun thePencilWidensLessThanTheCharcoalAsThePenLeans() {
        assertEquals(CHARCOAL_PARAMS.first to 1f, penStrokeParams("pencil", 9f))
        assertNull(penStrokeParams("charcoal", 9f))
        assertEquals(CHARCOAL_PARAMS, firmwarePenParams(OnyxPenTool.PENCIL.toTouchHelperStyle()))
        assertEquals(FOUNTAIN_PARAMS, firmwarePenParams(OnyxPenTool.BALLPOINT.toTouchHelperStyle()))
    }
}
