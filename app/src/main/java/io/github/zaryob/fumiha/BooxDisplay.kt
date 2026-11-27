package io.github.zaryob.fumiha

import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.view.View
import com.onyx.android.sdk.api.device.EpdDeviceManager
import com.onyx.android.sdk.api.device.FrontLightController
import com.onyx.android.sdk.api.device.brightness.BrightnessController
import com.onyx.android.sdk.api.device.epd.EpdController
import com.onyx.android.sdk.api.device.epd.UpdateMode
import com.onyx.android.sdk.api.device.epd.UpdateOption
import com.onyx.android.sdk.device.BaseDevice
import com.onyx.android.sdk.device.Device

/** Application-wide e-ink refresh presets mapped from Onyx UpdateOption. */
enum class BooxRefreshPreset {
    NORMAL,
    FAST_QUALITY,
    REGAL,
    FAST,
    FAST_X,
}

/** Platform-independent integer rectangle for testable exclude/touch-lock geometry. */
data class BooxRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val isValid: Boolean get() = right > left && bottom > top

    fun clipTo(bounds: BooxRect): BooxRect? {
        val clipped = BooxRect(
            left = maxOf(left, bounds.left),
            top = maxOf(top, bounds.top),
            right = minOf(right, bounds.right),
            bottom = minOf(bottom, bounds.bottom),
        )
        return clipped.takeIf { it.isValid }
    }

    fun toAndroidRect(): Rect = Rect(left, top, right, bottom)
}

internal fun BooxRefreshPreset.toUpdateOption(): UpdateOption = when (this) {
    BooxRefreshPreset.NORMAL -> UpdateOption.NORMAL
    BooxRefreshPreset.FAST_QUALITY -> UpdateOption.FAST_QUALITY
    BooxRefreshPreset.REGAL -> UpdateOption.REGAL
    BooxRefreshPreset.FAST -> UpdateOption.FAST
    BooxRefreshPreset.FAST_X -> UpdateOption.FAST_X
}

internal fun computeDisableAndExcludeBounds(
    canvasBounds: BooxRect,
    overlayBounds: List<BooxRect>,
): Pair<List<BooxRect>, List<BooxRect>> {
    if (!canvasBounds.isValid) return emptyList<BooxRect>() to emptyList()
    val excludes = overlayBounds.mapNotNull { it.clipTo(canvasBounds) }.distinct()
    return listOf(canvasBounds) to excludes
}

/**
 * Adapter around Onyx BOOX hardware APIs (`EpdController`, `EpdDeviceManager`, `Device`,
 * `FrontLightController` / `BrightnessController`) following OnyxAndroidDemo guidelines.
 */
internal class BooxDisplay private constructor(private val context: Context) {
    val hasLight: Boolean
        get() = runCatching {
            FrontLightController.hasFLBrightness(context) || FrontLightController.hasCTMBrightness(context)
        }.getOrDefault(false)

    val hasWarmLight: Boolean
        get() = runCatching { FrontLightController.hasCTMBrightness(context) }.getOrDefault(false)

    fun refresh(view: View): Boolean = runCatching {
        EpdController.invalidate(view, UpdateMode.GC)
        true
    }.getOrDefault(false)

    fun repaintAll(): Boolean = runCatching {
        EpdController.repaintEveryThing(UpdateMode.GC)
        true
    }.getOrDefault(false)

    fun setGcInterval(interval: Int): Boolean = runCatching {
        EpdDeviceManager.setGcInterval(interval.coerceAtLeast(1))
        true
    }.getOrDefault(false)

    fun applyReadingRefresh(view: View, isTextPage: Boolean, regal: Boolean): Boolean = runCatching {
        if (regal) {
            EpdDeviceManager.applyWithGCIntervalWitRegal(view, isTextPage)
        } else {
            EpdDeviceManager.applyWithGCIntervalWithoutRegal(view)
        }
        true
    }.getOrDefault(false)

    fun applyRefreshMode(preset: BooxRefreshPreset): Boolean = runCatching {
        Device.currentDevice().setAppScopeRefreshMode(preset.toUpdateOption())
        true
    }.getOrDefault(false)

    fun enterFastAnimation(): Boolean = runCatching {
        EpdDeviceManager.enterAnimationUpdate(true)
        true
    }.getOrDefault(false)

    fun exitFastAnimation(): Boolean = runCatching {
        EpdDeviceManager.exitAnimationUpdate(true)
        true
    }.getOrDefault(false)

    fun enablePenPost(view: View): Boolean = runCatching {
        EpdController.enablePost(view, 1)
        true
    }.getOrDefault(false)

    fun applyPalmLock(canvasBounds: BooxRect, excludeOverlays: List<BooxRect>): Boolean = runCatching {
        val (disableList, excludeList) = computeDisableAndExcludeBounds(canvasBounds, excludeOverlays)
        if (disableList.isEmpty()) return false
        EpdController.setAppCTPDisableRegion(
            context,
            disableList.map { it.toAndroidRect() }.toTypedArray(),
            excludeList.map { it.toAndroidRect() }.toTypedArray(),
        )
        true
    }.getOrDefault(false)

    fun releasePalmLock(): Boolean = runCatching {
        EpdController.appResetCTPDisableRegion(context)
        true
    }.getOrDefault(false)

    fun warmBrightnessPercent(): Int? = runCatching {
        val provider = BrightnessController.getBrightnessProvider(context, BaseDevice.LIGHT_TYPE_CTM_WARM)
        val count = provider.values?.size ?: return@runCatching null
        if (count <= 1) 0 else ((provider.index * 100f) / (count - 1)).toInt().coerceIn(0, 100)
    }.getOrNull()

    fun coldBrightnessPercent(): Int? = runCatching {
        val provider = BrightnessController.getBrightnessProvider(context, BaseDevice.LIGHT_TYPE_CTM_COLD)
        val count = provider.values?.size ?: return@runCatching null
        if (count <= 1) 0 else ((provider.index * 100f) / (count - 1)).toInt().coerceIn(0, 100)
    }.getOrNull()

    fun frontLightLevel(warm: Boolean): FrontLightLevel? = runCatching {
        val values = frontLightSteps(warm) ?: return null
        val current = when {
            warm -> FrontLightController.getWarmLightConfigValue(context)
            FrontLightController.hasCTMBrightness(context) -> FrontLightController.getColdLightConfigValue(context)
            else -> FrontLightController.getBrightness(context)
        }
        values.nearest(current)?.let { FrontLightLevel(it, values.lastIndex) }
    }.getOrNull()

    fun setFrontLightStep(warm: Boolean, index: Int): Boolean = runCatching {
        val value = frontLightSteps(warm)?.at(index) ?: return false
        when {
            warm -> FrontLightController.setWarmLightDeviceValue(context, value)
            FrontLightController.hasCTMBrightness(context) -> FrontLightController.setColdLightDeviceValue(context, value)
            else -> FrontLightController.setBrightness(context, value)
        }
    }.getOrDefault(false)

    private fun frontLightSteps(warm: Boolean): FrontLightSteps? {
        val dual = FrontLightController.hasCTMBrightness(context)
        val values = when {
            warm && dual -> FrontLightController.getWarmLightValues(context).orEmpty().toList()
            warm -> return null
            dual -> FrontLightController.getColdLightValues(context).orEmpty().toList()
            FrontLightController.hasFLBrightness(context) -> FrontLightController.getFrontLightValueList(context).orEmpty()
            else -> return null
        }
        return FrontLightSteps(values)
    }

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

    fun changeWarmLight(delta: Int): Boolean = runCatching {
        if (!FrontLightController.hasCTMBrightness(context)) return false
        val levels = FrontLightController.getWarmLightValues(context).orEmpty().distinct().sorted()
        if (levels.isEmpty()) return false
        val current = FrontLightController.getWarmLightConfigValue(context)
        val index = levels.indices.minBy { kotlin.math.abs(levels[it] - current) }
        val next = levels[(index + delta).coerceIn(levels.indices)]
        if (next == current) true else FrontLightController.setWarmLightDeviceValue(context, next)
    }.getOrDefault(false)

    companion object {
        fun isBooxVendor(): Boolean = listOf(Build.BRAND, Build.MANUFACTURER).any {
            it.contains("onyx", ignoreCase = true) || it.contains("boox", ignoreCase = true)
        }

        fun detect(context: Context): BooxDisplay? {
            if (!isBooxVendor()) return null
            val panel = runCatching { EpdController.getEpdWidth() > 0f && EpdController.getEpdHeight() > 0f }.getOrDefault(false)
            return if (panel) BooxDisplay(context.applicationContext) else null
        }
    }
}
