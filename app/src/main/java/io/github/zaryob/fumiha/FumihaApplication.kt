package io.github.zaryob.fumiha

import android.app.Application
import android.os.Build
import com.onyx.android.sdk.rx.RxManager
import org.lsposed.hiddenapibypass.HiddenApiBypass

/**
 * On BOOX e-ink hardware, opens only the hidden APIs the Onyx SDK calls (Android 11+) and gives the
 * SDK the app context. Other devices keep Android's normal restrictions.
 */
class FumihaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (!BooxDisplay.isBooxVendor()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { HiddenApiBypass.addHiddenApiExemptions(*ONYX_HIDDEN_APIS) }
        }
        runCatching { RxManager.Builder.initAppContext(this) }
    }

    private companion object {
        /**
         * The hidden members the Onyx SDK and BooxDisplay look up, measured on a BOOX Note Air 6C
         * (Android 16) through start-up, the notebook pen, the eraser, pen changes, refresh,
         * front light and the reader. Onyx's own e-ink and handwriting classes are opened whole;
         * elsewhere only the members the app reaches, so the SDK's look-ups of task, power,
         * app-freeze and certificate calls stay refused. VMRuntime is left out on purpose:
         * through it the SDK tries to exempt every hidden API, and that stays refused.
         */
        val ONYX_HIDDEN_APIS = arrayOf(
            "Landroid/onyx/ViewUpdateHelper;",
            "Landroid/onyx/hardware/DeviceController;",
            // The pen tip's brush handed to the firmware (BooxDisplay.applyFirmwareBrush).
            "Landroid/onyx/handwriting/StrokeConfig;",
            "Landroid/onyx/handwriting/PenConfig;",
            "Landroid/view/View;->invalidateWithUpdateMode(",
            "Landroid/view/View;->postInvalidateWithUpdateMode(",
            // Palm rejection while the pen writes (BooxDisplay.applyPalmLock / releasePalmLock).
            "Landroid/hardware/input/InputManager;->setAppCTPDisableRegion(",
            "Landroid/hardware/input/InputManager;->appResetCTPDisableRegion(",
            "Landroid/os/Build;->getString(",
            "Lcom/android/internal/app/LocalePicker;->updateLocale(",
        )
    }
}
