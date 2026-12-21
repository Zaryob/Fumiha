package io.github.zaryob.fumiha

import android.app.Application
import io.github.zaryob.fumiha.boox.Boox
import io.github.zaryob.fumiha.boox.BooxDisplay

/**
 * On BOOX e-ink hardware, opens only the hidden APIs the Onyx SDK calls (Android 11+) and gives the
 * SDK the app context. Other devices keep Android's normal restrictions, and no Onyx class is
 * touched: [Boox.init] is reached only after the vendor check says the device is a BOOX.
 */
class FumihaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (!BooxDisplay.isBooxVendor()) return
        Boox.init(this)
    }
}
