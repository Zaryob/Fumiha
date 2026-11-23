package io.github.zaryob.fumiha

import android.content.Context
import android.os.Build
import android.view.View
import com.onyx.android.sdk.api.device.FrontLightController
import com.onyx.android.sdk.api.device.epd.EpdController
import com.onyx.android.sdk.api.device.epd.UpdateMode

internal class BooxDisplay private constructor(private val context: Context) {
    val hasLight: Boolean
        get() = runCatching {
            FrontLightController.hasFLBrightness(context) || FrontLightController.hasCTMBrightness(context)
        }.getOrDefault(false)

    fun refresh(view: View): Boolean = runCatching {
        EpdController.invalidate(view, UpdateMode.GC)
        true
    }.getOrDefault(false)

    fun changeLight(delta: Int): Boolean = runCatching {
        if (FrontLightController.hasCTMBrightness(context)) {
            val levels = FrontLightController.getColdLightValues(context).orEmpty().distinct().sorted()
            if (levels.isEmpty()) return false
            val current = FrontLightController.getColdLightConfigValue(context)
            val index = levels.indices.minBy { kotlin.math.abs(levels[it] - current) }
            val next = levels[(index + delta).coerceIn(levels.indices)]
            if (next == current) true else FrontLightController.setColdLightDeviceValue(context, next)
        } else if (FrontLightController.hasFLBrightness(context)) {
            if (delta > 0) FrontLightController.increaseBrightness(context, 1)
            else FrontLightController.decreaseBrightness(context, 1)
        } else {
            false
        }
    }.getOrDefault(false)

    companion object {
        fun detect(context: Context): BooxDisplay? {
            val vendor = listOf(Build.BRAND, Build.MANUFACTURER).any {
                it.contains("onyx", ignoreCase = true) || it.contains("boox", ignoreCase = true)
            }
            if (!vendor) return null
            val panel = runCatching { EpdController.getEpdWidth() > 0f && EpdController.getEpdHeight() > 0f }.getOrDefault(false)
            return if (panel) BooxDisplay(context.applicationContext) else null
        }
    }
}
