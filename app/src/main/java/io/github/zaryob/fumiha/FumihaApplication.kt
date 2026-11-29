package io.github.zaryob.fumiha

import android.app.Application
import android.os.Build
import com.onyx.android.sdk.rx.RxManager
import org.lsposed.hiddenapibypass.HiddenApiBypass

/**
 * On BOOX e-ink hardware, opens the hidden APIs the Onyx SDK calls (Android 11+) and gives the
 * SDK the app context. Other devices keep Android's normal restrictions.
 */
class FumihaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (!BooxDisplay.isBooxVendor()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { HiddenApiBypass.addHiddenApiExemptions("") }
        }
        runCatching { RxManager.Builder.initAppContext(this) }
    }
}
