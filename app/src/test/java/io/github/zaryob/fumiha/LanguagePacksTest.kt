package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.state.PACK_COMING
import io.github.zaryob.fumiha.state.PACK_WIFI
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class LanguagePacksTest {
    private val pair = "tr" to "de"

    @Test
    fun aPackWaitsForWifiOnlyWhereThatWasAskedFor() {
        assertEquals(PackFetch.COMING, packOver(wifiOnly = true, online = true, wifi = true, waited = false))
        assertEquals(PackFetch.COMING, packOver(wifiOnly = false, online = true, wifi = false, waited = false))
        assertEquals(PackFetch.WIFI, packOver(wifiOnly = true, online = true, wifi = false, waited = false))
        assertEquals(PackFetch.WIFI, packOver(wifiOnly = true, online = false, wifi = false, waited = true))
        assertEquals(PackFetch.OFFLINE, packOver(wifiOnly = true, online = false, wifi = false, waited = false))
        assertEquals(PackFetch.OFFLINE, packOver(wifiOnly = false, online = false, wifi = false, waited = true))
    }

    @Test
    fun withoutAConnectionItIsSaidAtOnce() = runBlocking {
        val packs = LanguagePacks(this, { false }, { false }, 5, { _, _ -> awaitCancellation() }) {}
        assertEquals(PackFetch.OFFLINE, packs.ask(pair, listOf("de"), wifiOnly = false).state.value)
        assertNull(packs.on(listOf("de")))
    }

    @Test
    fun aPackGoesOnOnceMobileDataIsAllowed() = runBlocking {
        val packs = LanguagePacks(this, { true }, { false }, 5, { _, _ -> }) {}
        val waiting = packs.ask(pair, listOf("de"), wifiOnly = true)
        assertEquals(PackFetch.WIFI, waiting.state.value)
        assertEquals(mapOf("de" to PACK_WIFI), packs.coming())
        assertSame(waiting, packs.ask(pair, listOf("de"), wifiOnly = false))
        withTimeout(5_000) { assertEquals(PackFetch.HERE, waiting.state.first { it.over }) }
        assertEquals(emptyMap<String, String>(), packs.coming())
    }

    @Test
    fun givingUpEndsTheWaitAndNothingArrivesAfterwards() = runBlocking {
        val steps = ArrayList<PackFetch>()
        val begun = CompletableDeferred<Unit>()
        val packs = LanguagePacks(this, { true }, { true }, 5, { _, _ -> begun.complete(Unit); awaitCancellation() }) { steps += it.state.value }
        val asked = packs.ask(pair, listOf("tr", "de"), wifiOnly = true)
        withTimeout(5_000) { begun.await() }
        assertEquals(mapOf("tr" to PACK_COMING, "de" to PACK_COMING), packs.coming())
        packs.stop(listOf("de"))
        asked.job?.join()
        assertEquals(PackFetch.STOPPED, asked.state.value)
        assertEquals(listOf(PackFetch.COMING, PackFetch.STOPPED), steps)
        assertNull(packs.on(listOf("de")))
    }

    @Test
    fun aDownloadThatFailsEnds() = runBlocking {
        val packs = LanguagePacks(this, { true }, { true }, 5, { _, _ -> error("no room") }) {}
        val broken = packs.ask(pair, listOf("de"), wifiOnly = false)
        withTimeout(5_000) { assertEquals(PackFetch.FAILED, broken.state.first { it.over }) }
        val gone = LanguagePacks(this, { true }, { true }, 5, { _, _ -> throw IOException("gone") }) {}.ask(pair, listOf("de"), wifiOnly = false)
        withTimeout(5_000) { assertEquals(PackFetch.OFFLINE, gone.state.first { it.over }) }
    }
}
