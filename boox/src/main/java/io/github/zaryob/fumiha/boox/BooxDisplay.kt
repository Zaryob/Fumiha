package io.github.zaryob.fumiha.boox

import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.view.View
import com.onyx.android.sdk.api.device.brightness.BrightnessController
import com.onyx.android.sdk.api.device.brightness.BrightnessType
import com.onyx.android.sdk.api.device.epd.EpdController
import com.onyx.android.sdk.api.device.epd.UpdateMode
import com.onyx.android.sdk.api.device.epd.UpdateOption
import com.onyx.android.sdk.device.BaseDevice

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

internal fun readerUpdateMode(profile: String, textPage: Boolean): UpdateMode = when (profile) {
    "fast" -> UpdateMode.DU
    "regal" -> if (textPage) UpdateMode.REGAL else UpdateMode.GU
    else -> UpdateMode.GU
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
class BooxDisplay private constructor(private val context: Context) {
    // The firmware paints the stroke while the pen moves. The Note Air6 C used to be excluded
    // because it kept the previous brush after a tool change; the pen session now restarts raw
    // drawing on every style change, as the firmware's own reader does.
    val useHardwareInkPreview: Boolean = true

    val usesTemperatureControl: Boolean
        get() = runCatching { BrightnessController.getBrightnessType(context) == BrightnessType.CTM }.getOrDefault(false)

    /**
     * One full flash. Measured on the Note Air6 C against the panel driver's log: a plain
     * `invalidate(view, GC)` never reaches the driver, while this request runs a full GC16 update.
     */
    fun refresh(view: View): Boolean = runCatching {
        EpdController.repaintEveryThing(UpdateMode.GC)
        true
    }.getOrDefault(false)

    /**
     * Hands finished ink over from the pen engine to the app's own drawing. The firmware's reader
     * does this with the handwriting repaint, which swaps the two without flashing the page; an
     * ordinary update of the view runs a visible refresh after every pause in writing.
     */
    fun invalidatePanel(view: View, area: Rect? = null): Boolean = runCatching {
        // Only the ink that was just drawn changes hands; repainting the whole page for it shows
        // as a full refresh after every pause in writing.
        EpdController.handwritingRepaint(view, area ?: Rect(0, 0, view.width, view.height))
        true
    }.getOrDefault(false)

    /**
     * Lets the reader choose its own waveform. The firmware keeps a refresh preset for every app
     * and, while an app-wide update is in force, ignores the mode a view asks for; the panel
     * driver's log on the Note Air6 C shows view requests being honoured only after that app-wide
     * update is cleared. The profile's mode then becomes the page view's default.
     */
    fun applyReaderUpdateMode(view: View, profile: String, textPage: Boolean): Boolean = runCatching {
        EpdController.applyAppScopeUpdate(context.packageName, false, true, UpdateMode.None, 0)
        EpdController.setViewDefaultUpdateMode(view, readerUpdateMode(profile, textPage))
    }.getOrDefault(false)

    /** Updates one area of the panel in the given waveform, leaving the rest of the screen alone. */
    fun refreshRegion(view: View, area: Rect, fast: Boolean): Boolean = runCatching {
        val clipped = Rect(area).takeIf { it.intersect(0, 0, view.width, view.height) } ?: return@runCatching false
        EpdController.refreshScreenRegion(view, clipped.left, clipped.top, clipped.right, clipped.bottom,
            if (fast) UpdateMode.ANIMATION else UpdateMode.GU)
        true
    }.getOrDefault(false)

    fun restoreUpdateMode(view: View) {
        runCatching { EpdController.resetViewUpdateMode(view) }
    }

    fun maximumPenPressure(): Float = runCatching { EpdController.getMaxTouchPressure() }.getOrDefault(0f)

    /** Resumes normal Android View/Compose UI posting to the EPD controller (`leaveScribbleMode` = `enablePost(view, 1)`). */
    fun enableUiPost(view: View): Boolean = runCatching {
        EpdController.enablePost(view, 1)
        true
    }.getOrDefault(false)

    /** Pauses normal Android View/Compose UI posting while entering hardware scribble (`enterScribbleMode` = `enablePost(view, 0)`). */
    fun disableUiPost(view: View): Boolean = runCatching {
        EpdController.enablePost(view, 0)
        true
    }.getOrDefault(false)

    /**
     * Gives the firmware the brush for the pen tip through its own handwriting class; the pen
     * SDK's setters only reach the app side. Any region brush another app left behind is cleared
     * first, and each call stands alone so one the firmware lacks does not stop the rest.
     */
    fun applyFirmwareBrush(
        region: Rect, style: Int, widthPx: Float, colorArgb: Int,
        eraserParams: FloatArray? = null, penParams: FloatArray? = null,
    ) {
        val helper = runCatching { Class.forName("android.onyx.ViewUpdateHelper") }.getOrNull() ?: return
        runCatching { helper.getMethod("clearScreenHandWritingRegionConfig").invoke(null) }
        runCatching { helper.getMethod("setStrokeStyle", Int::class.javaPrimitiveType).invoke(null, style) }
        runCatching { helper.getMethod("setStrokeWidth", Float::class.javaPrimitiveType).invoke(null, widthPx) }
        runCatching { helper.getMethod("setStrokeColor", Int::class.javaPrimitiveType).invoke(null, colorArgb) }
        (eraserParams ?: penParams)?.let { params ->
            runCatching { helper.getMethod("setStrokeParameters", Int::class.javaPrimitiveType, FloatArray::class.java).invoke(null, style, params) }
        }
        runCatching {
            val strokeClass = Class.forName("android.onyx.handwriting.StrokeConfig")
            val penClass = Class.forName("android.onyx.handwriting.PenConfig")
            fun set(target: Any, field: String, value: Any?) =
                target.javaClass.getDeclaredField(field).apply { isAccessible = true }.set(target, value)
            val stroke = strokeClass.getDeclaredConstructor().newInstance()
            set(stroke, "strokeStyle", style)
            set(stroke, "strokeWidth", widthPx)
            set(stroke, "strokeColor", colorArgb)
            if (eraserParams != null) {
                // The firmware's own reader paints the eraser's track this way.
                set(stroke, "params", eraserParams)
                set(stroke, "eraserRawDrawingEnabled", true)
                set(stroke, "eraserRawDrawingPainter", style)
            } else if (penParams != null) {
                set(stroke, "params", penParams)
            }
            val pen = penClass.getDeclaredConstructor().newInstance()
            set(pen, "button", PEN_TIP_BUTTON)
            set(pen, "strokeConfig", stroke)
            val pens = java.lang.reflect.Array.newInstance(penClass, 1).also { java.lang.reflect.Array.set(it, 0, pen) }
            helper.getMethod("setScreenHandWritingRegionConfig", Rect::class.java, pens.javaClass).invoke(null, region, pens)
        }
    }

    /**
     * The square nib's settings as the device's reader sets them: the device's own for the style,
     * with the nib's ratio and angle in the second and third places. The device keeps them too.
     */
    fun squareNibParameters(style: Int, ratio: Float, angle: Float): FloatArray? = runCatching {
        val device = com.onyx.android.sdk.device.Device.currentDevice()
        val saved = device.getStrokeParameters(style) ?: floatArrayOf(SQUARE_NIB_PRESSURE, 0f, 0f, SQUARE_NIB_SMOOTHING)
        val params = saved.copyOf(maxOf(saved.size, 4))
        params[1] = ratio
        params[2] = angle
        device.setStrokeParameters(style, params)
        params
    }.getOrNull()

    /** Gives the firmware's fountain pen its own settings back, after the ballpoint wrote with it. */
    fun restoreFountainPen() {
        runCatching {
            Class.forName("android.onyx.ViewUpdateHelper")
                .getMethod("setStrokeParameters", Int::class.javaPrimitiveType, FloatArray::class.java)
                .invoke(null, com.onyx.android.sdk.pen.TouchHelper.STROKE_STYLE_FOUNTAIN,
                    floatArrayOf(FOUNTAIN_PARAMS.first, FOUNTAIN_PARAMS.second))
        }
    }

    fun hardwareInkDebugSummary(): String = runCatching {
        val device = com.onyx.android.sdk.device.Device.currentDevice()
        val cls = device::class.java
        fun resolved(fieldName: String): Boolean = runCatching {
            val f = cls.getDeclaredField(fieldName)
            f.isAccessible = true
            f.get(null) != null
        }.getOrDefault(false)
        "device=${cls.simpleName} strokeStyle=${resolved("sMethodSetStrokeStyle")} " +
            "strokeWidth=${resolved("sMethodSetStrokeWidth")} strokeColor=${resolved("sMethodSetStrokeColor")} " +
            "regionConfig=${resolved("sMethodSetScreenHandWritingRegionConfig")} enablePost=${resolved("sMethodEnablePost")}"
    }.getOrElse { "device=unknown" }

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

    fun frontLightLevel(warm: Boolean): FrontLightLevel? = runCatching {
        val provider = frontLightProvider(warm) ?: return null
        val maxIndex = provider.maxIndex
        if (maxIndex <= 0) return null
        FrontLightLevel((provider.index ?: return null).coerceIn(0, maxIndex), maxIndex)
    }.getOrNull()

    fun setFrontLightStep(warm: Boolean, index: Int): FrontLightLevel? = runCatching {
        val provider = frontLightProvider(warm) ?: return null
        val maxIndex = provider.maxIndex
        if (maxIndex <= 0) return null
        val step = index.coerceIn(0, maxIndex)
        if (!provider.setIndex(step)) return null
        FrontLightLevel(step, maxIndex)
    }.getOrNull()

    private fun frontLightProvider(warm: Boolean) = frontLightProviderType(
        BrightnessController.getBrightnessType(context), warm,
    )?.let { BrightnessController.getBrightnessProvider(context, it) }

    companion object {
        // android.onyx.handwriting.PenButton.TIP
        private const val PEN_TIP_BUTTON = 0

        fun isBooxVendor(): Boolean = listOf(Build.BRAND, Build.MANUFACTURER).any {
            it.contains("onyx", ignoreCase = true) || it.contains("boox", ignoreCase = true)
        }

        /**
         * Whether the screen shows only shades of grey: a BOOX whose panel has no colour filter. A
         * Kaleido panel, a phone's or a tablet's screen shows colour.
         */
        fun monochrome(): Boolean = isBooxVendor() &&
            runCatching { com.onyx.android.sdk.device.Device.currentDevice().colorType == 0 }.getOrDefault(false)

        fun detect(context: Context): BooxDisplay? {
            if (!isBooxVendor()) return null
            val panel = runCatching { EpdController.getEpdWidth() > 0f && EpdController.getEpdHeight() > 0f }.getOrDefault(false)
            return if (panel) BooxDisplay(context.applicationContext) else null
        }
    }
}

// The device's defaults for the square nib, as its pen engine logs them.
private const val SQUARE_NIB_PRESSURE = 0.375f
private const val SQUARE_NIB_SMOOTHING = 0.6f
