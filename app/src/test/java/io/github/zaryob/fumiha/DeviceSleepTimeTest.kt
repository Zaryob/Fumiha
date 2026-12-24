package io.github.zaryob.fumiha

import android.content.SharedPreferences
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceSleepTimeTest {
    private val kept = mutableMapOf<String, Any>()
    private var device = 300_000
    private var allowed = true

    private fun time(): DeviceSleepTime {
        val editor = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SharedPreferences.Editor::class.java)) { self, method, args ->
            when (method.name) {
                "putInt" -> self.also { kept[args[0] as String] = args[1] }
                "remove" -> self.also { kept.remove(args[0]) }
                "commit" -> true
                else -> null
            }
        }
        val preferences = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SharedPreferences::class.java)) { _, method, args ->
            if (method.name == "edit") editor else kept[args[0]] ?: args[1]
        } as SharedPreferences
        return DeviceSleepTime(preferences, { device }) { millis -> allowed.also { if (it) device = millis } }
    }

    @Test fun theDevicesOwnTimeComesBackAfterTheBook() {
        val time = time()
        assertTrue(time.hold(900_000))
        assertEquals(900_000, device)
        assertEquals(300_000, time.own)
        // The timer changed, then read aloud: the device's own is still the one before the first.
        assertTrue(time.hold(1_800_000))
        assertTrue(time.hold(DeviceSleepTime.NEVER))
        time.release()
        assertEquals(300_000, device)
        assertTrue(kept.isEmpty())
    }

    @Test fun anAppClosedInTheMiddlePutsItBackAtItsNextStart() {
        time().hold(900_000)
        time().release()
        assertEquals(300_000, device)
    }

    @Test fun aTimeTheReaderChangedMeanwhileStays() {
        val time = time()
        time.hold(900_000)
        device = 600_000
        assertEquals(600_000, time.own)
        time.release()
        assertEquals(600_000, device)
        time.release()
        assertEquals(600_000, device)
    }

    @Test fun aRefusalLeavesNothingBehind() {
        allowed = false
        assertFalse(time().hold(900_000))
        assertEquals(300_000, device)
        assertTrue(kept.isEmpty())
    }

    @Test fun releasingWithNothingHeldDoesNothing() {
        time().release()
        assertEquals(300_000, device)
    }
}
