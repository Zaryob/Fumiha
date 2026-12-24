package io.github.zaryob.fumiha

import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingWakeTimerTest {
    private val events = mutableListOf<String>()
    private var screenOn = false

    private fun timer() = ReadingWakeTimer(
        clock = System::currentTimeMillis,
        keepScreenOn = { screenOn = it },
        sleepScreen = { events += "sleep" },
        wakeScreen = { events += "wake" },
    )

    @Test fun keepsTheScreenOnWhileReadingAndLetsGoAfterward() = runBlocking {
        val timer = timer()
        val job = launch { timer.run(keepAwake = true, sleepAfterMs = 0) }
        delay(50)
        assertTrue(screenOn)
        job.cancel()
        job.join()
        assertFalse(screenOn)
        assertEquals(emptyList<String>(), events)
    }

    @Test fun sleepsWhenLeftUntouchedAndATouchWakesItWithoutTurningThePage() = runBlocking {
        val timer = timer()
        val job = launch { timer.run(keepAwake = true, sleepAfterMs = 200) }
        delay(100)
        assertFalse("a touch before the timer ends is ordinary reading", timer.activity())
        delay(150)
        assertFalse("the touch restarted the countdown", timer.asleep)
        delay(200)
        assertTrue(timer.asleep)
        assertFalse(screenOn)
        assertEquals(listOf("sleep"), events)
        assertTrue("the waking touch is used up", timer.activity())
        assertTrue(screenOn)
        assertEquals(listOf("sleep", "wake"), events)
        delay(300)
        assertTrue("it sleeps again when left alone", timer.asleep)
        job.cancel()
        job.join()
        assertEquals(listOf("sleep", "wake", "sleep", "wake"), events)
        assertFalse(screenOn)
    }

    @Test fun readingAloudKeepsItAwake() = runBlocking {
        val timer = timer()
        var speaking = true
        val job = launch { timer.run(keepAwake = true, sleepAfterMs = 100, busy = { speaking }) }
        delay(300)
        assertFalse(timer.asleep)
        speaking = false
        delay(5_300)
        assertTrue(timer.asleep)
        job.cancel()
    }

    @Test fun theDeviceIsLetGoEarlySoItsOwnCountdownEndsWithTheLight() = runBlocking {
        val timer = timer()
        val job = launch { timer.run(keepAwake = true, sleepAfterMs = 600, deviceSleepMs = 300) }
        delay(150)
        assertTrue(screenOn)
        delay(300)
        assertFalse("let go while the light is still on", screenOn)
        assertFalse(timer.asleep)
        assertEquals(emptyList<String>(), events)
        assertFalse("a touch then is ordinary reading", timer.activity())
        assertTrue("and holds the screen again", screenOn)
        delay(750)
        assertTrue(timer.asleep)
        assertEquals(listOf("sleep"), events)
        job.cancel()
    }

    @Test fun aVoiceHoldsTheScreenThroughTheDevicesCountdownToo() = runBlocking {
        val timer = timer()
        val job = launch { timer.run(keepAwake = true, sleepAfterMs = 400, deviceSleepMs = 400, busy = { true }) }
        delay(300)
        assertTrue(screenOn)
        job.cancel()
    }

    @Test fun aDeviceThatSleptOnItsOwnWakesWithItsLight() = runBlocking {
        val timer = timer()
        val job = launch { timer.run(keepAwake = true, sleepAfterMs = 200) }
        delay(50)
        timer.left()
        delay(400)
        assertFalse("the countdown stands still while the device sleeps", timer.asleep)
        timer.returned()
        delay(100)
        assertEquals("the light is left alone on waking", emptyList<String>(), events)
        assertTrue(screenOn)
        delay(250)
        assertEquals("and the countdown runs again from there", listOf("sleep"), events)
        job.cancel()
    }

    @Test fun aLightTheTimerPutOutIsBackWhenTheDeviceWakes() = runBlocking {
        val timer = timer()
        val job = launch { timer.run(keepAwake = true, sleepAfterMs = 100) }
        delay(200)
        assertTrue(timer.asleep)
        timer.left()
        delay(50)
        timer.returned()
        assertFalse(timer.asleep)
        assertEquals(listOf("sleep", "wake"), events)
        assertFalse("the first touch turns the page again", timer.activity())
        job.cancel()
    }

    @Test fun switchedOffItNeverHoldsTheScreen() = runBlocking {
        val timer = timer()
        timer.run(keepAwake = false, sleepAfterMs = 100)
        assertFalse(screenOn)
        assertFalse(timer.activity())
    }

    /** Every time the screen is let go of, a Boox takes it for use and begins its own wait again. */
    @Test fun aDeviceThatKeepsTheTimeItselfIsNeverHeldAndLetGo() = runBlocking {
        val held = mutableListOf<Boolean>()
        val timer = ReadingWakeTimer(System::currentTimeMillis, { held += it }, { events += "sleep" }, { events += "wake" })
        val job = launch { timer.run(keepAwake = true, sleepAfterMs = 300, deviceSleepMs = 300) }
        delay(150)
        assertFalse(timer.activity())
        delay(200)
        assertFalse("the touch restarted the countdown", timer.asleep)
        delay(250)
        assertTrue(timer.asleep)
        assertTrue(timer.activity())
        delay(50)
        assertEquals(listOf("sleep", "wake"), events)
        assertTrue("held in between: $held", held.none { it })
        job.cancel()
        job.join()
    }
}
