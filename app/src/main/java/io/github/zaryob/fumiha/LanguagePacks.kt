package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.state.PACK_COMING
import io.github.zaryob.fumiha.state.PACK_WIFI
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** How a pack that was asked for fares: it comes, waits for Wi-Fi, or has ended in one of the other ways. */
internal enum class PackFetch(val over: Boolean) { COMING(false), WIFI(false), HERE(true), OFFLINE(true), FAILED(true), STOPPED(true) }

/**
 * What a pack can do over the connection there is. One allowed over Wi-Fi alone waits for it while
 * the device is [online] some other way, and one that has [waited] goes on waiting without any.
 */
internal fun packOver(wifiOnly: Boolean, online: Boolean, wifi: Boolean, waited: Boolean): PackFetch = when {
    wifi || online && !wifiOnly -> PackFetch.COMING
    wifiOnly && (online || waited) -> PackFetch.WIFI
    else -> PackFetch.OFFLINE
}

/**
 * The language packs being fetched. A fetch goes on by itself, whatever becomes of the sheet or
 * page that asked for it, until the pack is here, cannot come, or is given up with [stop].
 * [changed] hears of every step, on the thread of [scope].
 */
internal class LanguagePacks(
    private val scope: CoroutineScope,
    private val online: () -> Boolean,
    private val wifi: () -> Boolean,
    private val pause: Long = 1_000L,
    private val fetch: suspend (pair: Pair<String, String>, wifiOnly: Boolean) -> Unit,
    private val changed: (Fetch) -> Unit,
) {
    /** The packs of [codes] on their way, for a translation between the languages of [pair]. */
    class Fetch(val pair: Pair<String, String>, val codes: List<String>, @Volatile var wifiOnly: Boolean, first: PackFetch) {
        val state = MutableStateFlow(first)
        var job: Job? = null
    }

    private val fetches = ArrayList<Fetch>()

    /** The fetch that brings all of [codes], if one is under way. */
    @Synchronized
    fun on(codes: List<String>): Fetch? = fetches.firstOrNull { it.codes.containsAll(codes) }

    /** Every language whose pack is on its way, with what it waits for. */
    @Synchronized
    fun coming(): Map<String, String> =
        fetches.flatMap { fetch -> fetch.codes.map { it to if (fetch.state.value == PackFetch.WIFI) PACK_WIFI else PACK_COMING } }.toMap()

    /** Fetches [codes], or lets the fetch already bringing them go on, now over mobile data too where that is allowed. */
    @Synchronized
    fun ask(pair: Pair<String, String>, codes: List<String>, wifiOnly: Boolean): Fetch {
        on(codes)?.let { going ->
            if (!wifiOnly) going.wifiOnly = false
            return going
        }
        val asked = Fetch(pair, codes, wifiOnly, packOver(wifiOnly, online(), wifi(), waited = false))
        if (asked.state.value.over) return asked
        fetches += asked
        asked.job = scope.launch { run(asked) }
        return asked
    }

    /** Waits no longer for the packs of [codes]. A download the system has begun may still end by itself. */
    fun stop(codes: List<String>) {
        val given = synchronized(this) { fetches.filter { fetch -> fetch.codes.any { it in codes } } }
        for (fetch in given) {
            fetch.job?.cancel()
            end(fetch, PackFetch.STOPPED)
        }
    }

    private suspend fun run(asked: Fetch) {
        changed(asked)
        var waited = false
        while (true) {
            when (packOver(asked.wifiOnly, online(), wifi(), waited)) {
                PackFetch.WIFI -> {
                    waited = true
                    step(asked, PackFetch.WIFI)
                    delay(pause)
                }
                PackFetch.COMING -> {
                    step(asked, PackFetch.COMING)
                    try {
                        // The system itself never gives up without a connection, and would be waited for for good.
                        failWhenGone(
                            { packOver(asked.wifiOnly, online(), wifi(), waited = false) == PackFetch.COMING },
                            { fetch(asked.pair, asked.wifiOnly) }, pause = pause,
                        )
                        return end(asked, PackFetch.HERE)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: IOException) {
                        // Wi-Fi that went away in the middle is waited for again.
                        if (!asked.wifiOnly) return end(asked, PackFetch.OFFLINE)
                        waited = true
                    } catch (_: Exception) {
                        return end(asked, PackFetch.FAILED)
                    }
                }
                else -> return end(asked, PackFetch.OFFLINE)
            }
        }
    }

    private fun step(asked: Fetch, to: PackFetch) {
        if (asked.state.value == to) return
        asked.state.value = to
        changed(asked)
    }

    private fun end(asked: Fetch, how: PackFetch) {
        synchronized(this) { fetches -= asked }
        asked.state.value = how
        changed(asked)
    }
}
