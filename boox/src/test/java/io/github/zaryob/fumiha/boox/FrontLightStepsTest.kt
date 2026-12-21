package io.github.zaryob.fumiha.boox

import com.onyx.android.sdk.api.device.brightness.BrightnessType
import com.onyx.android.sdk.device.BaseDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FrontLightStepsTest {
    @Test fun selectsTheFirmwareControlsForEachFrontLightMode() {
        assertEquals(BaseDevice.LIGHT_TYPE_CTM_BRIGHTNESS, frontLightProviderType(BrightnessType.CTM, warm = false))
        assertEquals(BaseDevice.LIGHT_TYPE_CTM_TEMPERATURE, frontLightProviderType(BrightnessType.CTM, warm = true))
        assertEquals(BaseDevice.LIGHT_TYPE_CTM_COLD, frontLightProviderType(BrightnessType.WARM_AND_COLD, warm = false))
        assertEquals(BaseDevice.LIGHT_TYPE_CTM_WARM, frontLightProviderType(BrightnessType.WARM_AND_COLD, warm = true))
        assertEquals(BaseDevice.LIGHT_TYPE_FL, frontLightProviderType(BrightnessType.FL, warm = false))
        assertNull(frontLightProviderType(BrightnessType.FL, warm = true))
        assertNull(frontLightProviderType(BrightnessType.NONE, warm = false))
    }
}
