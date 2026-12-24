package io.github.zaryob.fumiha

import android.content.SharedPreferences
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoicePaceTest {
    @Test fun theRatioIsThatOfTheStepsSomebodyListensTo() {
        assertEquals(1f, VoiceCost(fixed = .25f, step = .15f).ratio, .001f)
        assertEquals(2f, VoiceCost(fixed = .25f, step = .05f).ratio, .001f)
    }

    @Test fun oneSlowBreathMovesTheMeasureOnlyPartOfTheWay() {
        val usual = VoiceCost(.1f, .05f)
        val after = usual.after(VoiceCost(.1f, .25f))
        assertTrue(after.step in .1f..(.15f))
    }

    @Test fun threadsGoToTheStrongCores() {
        // Kirin 710: four strong and four weak.
        assertEquals(4, strongCores(List(4) { 1_700_000 } + List(4) { 2_200_000 }))
        // One prime core, three strong, four weak.
        assertEquals(4, strongCores(List(4) { 1_800_000 } + List(3) { 2_420_000 } + 2_840_000))
        // Two strong, six weak.
        assertEquals(2, strongCores(List(6) { 2_000_000 } + List(2) { 2_600_000 }))
        assertEquals(4, strongCores(List(8) { 2_000_000 }))
        // The device does not tell.
        assertEquals(4, strongCores(List(8) { 0 }))
        assertEquals(2, strongCores(List(4) { 0 }))
        assertEquals(1, strongCores(listOf(0)))
    }

    /** A device whose speed was measured as [fixed] and [step], or not yet. */
    private fun pace(fixed: Float = 0f, step: Float = 0f, more: Map<String, Any> = emptyMap()): VoicePace {
        val kept = mapOf<String, Any>("speech.cost.fixed" to fixed, "speech.cost.step" to step) + more
        return VoicePace(Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SharedPreferences::class.java)) { _, method, args ->
            if (method.name == "getFloat" || method.name == "getInt") kept[args[0]] ?: args[1] else error(method.name)
        } as SharedPreferences)
    }

    @Test fun aSlowDevicePreparesInNoMoreStepsThanItReadsIn() {
        assertEquals(VoiceCost.FULL_STEPS, pace(.05f, .03f).preparingSteps)
        assertEquals(VoiceCost.LIVE_STEPS, pace(.5f, .4f).preparingSteps)
        assertNull(pace().preparingSteps)
    }

    @Test fun whatIsLeftIsToldInMinutes() {
        // Ten minutes of speech at two and a half times their length.
        assertEquals(25, pace(.5f, .4f).minutes(9_000f))
        assertEquals(0, pace(.5f, .4f).minutes(0f))
        assertNull(pace().minutes(9_000f))
    }

    @Test fun theFirstReadingDoesWithoutTheAcceleratorAndALaterOneTriesIt() {
        fun tried(name: String, step: Float) = mapOf("speech.$name.step" to step, "speech.$name.step.count" to 8)
        assertFalse(pace().accelerated)
        assertFalse(pace(more = tried("xnnpack", .1f)).accelerated)
        assertTrue(pace(more = tried("cpu", .1f)).accelerated)
        assertTrue(pace(more = tried("cpu", .1f) + tried("xnnpack", .08f)).accelerated)
        assertFalse(pace(more = tried("cpu", .1f) + tried("xnnpack", .12f)).accelerated)
        // Two breaths clearly slower are enough; two that are not, or one alone, go on being tried.
        fun begun(step: Float, breaths: Int) = mapOf("speech.xnnpack.step" to step, "speech.xnnpack.step.count" to breaths)
        assertFalse(pace(more = tried("cpu", .1f) + begun(.17f, 2)).accelerated)
        assertTrue(pace(more = tried("cpu", .1f) + begun(.17f, 1)).accelerated)
        assertTrue(pace(more = tried("cpu", .1f) + begun(.105f, 2)).accelerated)
    }

    @Test fun otherNetworksAreMeasuredAnew() {
        val kept = mutableMapOf<String, Any>("speech.cost.step" to .4f, "speech.cost.fixed" to .5f, "speech.cpu.step" to .4f, "speech.cpu.step.count" to 9)
        val editor = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SharedPreferences.Editor::class.java)) { self, method, args ->
            when (method.name) {
                "remove" -> self.also { kept.remove(args[0]) }
                "putInt", "putFloat" -> self.also { kept[args[0] as String] = args[1] }
                "apply" -> null
                else -> error(method.name)
            }
        }
        val pace = VoicePace(Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SharedPreferences::class.java)) { _, method, args ->
            when (method.name) {
                "getFloat", "getInt" -> kept[args[0]] ?: args[1]
                "edit" -> editor
                else -> error(method.name)
            }
        } as SharedPreferences)
        pace.openedWith(fast = true)
        assertNull(pace.cost)
        assertFalse(pace.accelerated)
        pace.record(VoiceCost(.1f, .05f), accelerated = false)
        pace.openedWith(fast = true)
        assertEquals(VoiceCost(.1f, .05f), pace.cost)
        pace.openedWith(fast = false)
        assertNull(pace.cost)
    }

    @Test fun aPhoneThatWillLagWithItsScreenOffGetsAheadWhileItIsOn() {
        val dark = { fixed: Float, step: Float -> mapOf<String, Any>("speech.cost.dark.fixed" to fixed, "speech.cost.dark.step" to step) }
        // A Kirin 710 needs 0.6 of the speech's length, and 1.7 on its weak cores alone.
        assertTrue(pace(.15f, .09f).behind)
        assertTrue(pace(.15f, .09f, dark(.45f, .25f)).behind)
        assertTrue(pace(.15f, .09f, dark(.45f, .25f)).failing)
        assertFalse("Not known to fail before it was measured", pace(.15f, .09f).failing)
        // A phone that keeps its cores, and one fast enough on the weak ones.
        assertFalse(pace(.15f, .09f, dark(.15f, .09f)).behind)
        assertFalse(pace(.03f, .02f).behind)
        assertFalse(pace().behind)
    }

    @Test fun theScreenOffIsMeasuredApart() {
        val kept = mutableMapOf<String, Any>()
        val editor = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SharedPreferences.Editor::class.java)) { self, method, args ->
            if (method.name.startsWith("put")) self.also { kept[args[0] as String] = args[1] } else null
        }
        var off = false
        val pace = VoicePace(Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SharedPreferences::class.java)) { _, method, args ->
            if (method.name == "edit") editor else kept[args[0]] ?: args[1]
        } as SharedPreferences) { off }
        pace.record(VoiceCost(.15f, .09f), accelerated = false)
        off = true
        pace.record(VoiceCost(.45f, .25f), accelerated = false)
        assertEquals(VoiceCost(.15f, .09f), pace.cost)
        assertEquals(VoiceCost(.45f, .25f), pace.darkCost)
        assertEquals("Only what the strong cores did counts for the way to run", 1, kept["speech.cpu.step.count"])
        // Ten minutes of speech: seventeen with the screen off, six with it on.
        assertEquals(17, pace.minutes(9_000f))
        off = false
        assertEquals(6, pace.minutes(9_000f))
    }
}
