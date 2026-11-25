package io.github.zaryob.fumiha

import android.app.Application
import android.os.Build
import com.onyx.android.sdk.rx.RxManager
import org.lsposed.hiddenapibypass.HiddenApiBypass

/**
 * Initializes Onyx hidden-API exemptions on Android 11+ and configures Onyx SDK context
 * when running on BOOX e-ink hardware (while staying harmless on non-BOOX devices and tests).
 */
class FumihaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { HiddenApiBypass.addHiddenApiExemptions("") }
        }
        if (BooxDisplay.isBooxVendor()) {
            runCatching { RxManager.Builder.initAppContext(this) }
        }
    }
}
