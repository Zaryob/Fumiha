package io.github.zaryob.fumiha

import com.onyx.android.sdk.api.device.brightness.BrightnessType
import com.onyx.android.sdk.device.BaseDevice

internal fun frontLightProviderType(type: BrightnessType, warm: Boolean): Int? = when (type) {
    BrightnessType.CTM -> if (warm) BaseDevice.LIGHT_TYPE_CTM_TEMPERATURE else BaseDevice.LIGHT_TYPE_CTM_BRIGHTNESS
    BrightnessType.WARM_AND_COLD -> if (warm) BaseDevice.LIGHT_TYPE_CTM_WARM else BaseDevice.LIGHT_TYPE_CTM_COLD
    BrightnessType.FL -> BaseDevice.LIGHT_TYPE_FL.takeUnless { warm }
    BrightnessType.NONE -> null
}

internal data class FrontLightLevel(val index: Int, val maxIndex: Int)
