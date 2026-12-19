package io.github.zaryob.fumiha

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.io.Closeable
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.withTimeout

/** What reads a book aloud: the device's own speech engine, or the natural voice. */
internal interface SpeechEngine : Closeable {
    suspend fun voices(): List<OfflineVoice>
    suspend fun prepare(locale: Locale, preferred: String): Boolean
    suspend fun selectVoice(locale: Locale, preferred: String): Boolean

    /**
     * Adds [text] behind whatever is being spoken, so it can be prepared while the sentence before
     * it still sounds and no gap is heard between the two. [onStart] runs on the main thread when
     * its sound begins. [onProgress] reports the position in the spoken text on the main thread.
     * The result is true once it was spoken to the end, false when it was
     * interrupted or refused.
     */
    fun enqueue(text: String, speed: Float, onProgress: ((Int) -> Unit)? = null, onStart: (() -> Unit)? = null): Deferred<Boolean>

    /** Reads on at [speed] without starting over, and says whether it can. */
    fun changeSpeed(speed: Float): Boolean = false

    /** How loud, from 0 to 1, for the sleep timer's fade; a device voice takes it from the next sentence. */
    var volume: Float

    /** Falls silent and forgets what waits; everything waiting reports false. */
    fun interrupt()
}

/** A speech engine installed on the device, by its package. */
internal data class DeviceEngine(val id: String, val name: String)

/** The speech engines on the device, the one chosen in Android's own settings first. */
internal fun deviceEngines(context: Context): List<DeviceEngine> {
    val packages = context.packageManager
    val usual = Settings.Secure.getString(context.contentResolver, Settings.Secure.TTS_DEFAULT_SYNTH)
    return packages.queryIntentServices(Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE), 0)
        .map { DeviceEngine(it.serviceInfo.packageName, it.loadLabel(packages).toString()) }.distinctBy { it.id }
        .sortedWith(compareBy({ it.id != usual }, { it.name }))
}

/** Speaks with [engineId], or with the engine chosen in Android's settings when it is null or gone. */
internal class OfflineSpeech(context: Context, engineId: String? = null) : SpeechEngine {
    override var volume: Float = 1f

    private val ready = CompletableDeferred<Int>()
    private val engine = TextToSpeech(context.applicationContext, { status -> ready.complete(status) }, engineId)
    private val main = Handler(Looper.getMainLooper())
    private val queued = ConcurrentHashMap<String, Queued>()
    private var rate: Float? = null

    private class Queued(val lastIndex: Int, val onProgress: ((Int) -> Unit)?, val onStart: (() -> Unit)?) {
        val done = CompletableDeferred<Boolean>()
        @Volatile var dropped = false
    }

    override suspend fun voices(): List<OfflineVoice> =
        installedVoices().distinctBy { it.name to it.locale }.let { voices ->
            // Some engines give every language's voice the same name; there the language tells them apart.
            val names = voices.groupingBy { it.name }.eachCount()
            voices.map { OfflineVoice(if (names.getValue(it.name) > 1) it.fullName() else it.name, it.locale) }
        }
            .sortedWith(compareBy({ it.locale.displayName }, { it.id }))

    override suspend fun prepare(locale: Locale, preferred: String): Boolean {
        if (!selectVoice(locale, preferred)) return false
        // Spoken as media, so the volume keys, a headset and audio focus treat it like an audiobook.
        engine.setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
        )
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {
                // The engine calls from its own thread; the reader's state belongs to the main one.
                val entry = queued[id ?: return] ?: return
                main.post { if (!entry.dropped) entry.onStart?.invoke() }
            }
            override fun onRangeStart(id: String?, start: Int, end: Int, frame: Int) {
                val entry = queued[id ?: return] ?: return
                val progress = entry.onProgress ?: return
                main.post { if (!entry.dropped) progress((end - 1).coerceAtLeast(start)) }
            }

            override fun onDone(id: String?) = finish(id, true)
            @Deprecated("Android callback retained for older offline engines")
            override fun onError(id: String?) = finish(id, false)
            override fun onError(id: String?, errorCode: Int) = finish(id, false)
            override fun onStop(id: String?, interrupted: Boolean) = finish(id, false)
        })
        return true
    }

    private fun Voice.fullName() = "$name@${locale.toLanguageTag()}"

    private suspend fun installedVoices(): List<Voice> {
        if (withTimeout(8_000) { ready.await() } != TextToSpeech.SUCCESS) return emptyList()
        return engine.voices.orEmpty().filter { !it.isNetworkConnectionRequired && "notInstalled" !in it.features.orEmpty() }
    }

    /** Whether a voice on the device speaks the language of [locale]. */
    suspend fun speaks(locale: Locale): Boolean = installedVoices().any { it.locale.sameLanguage(locale) }

    override suspend fun selectVoice(locale: Locale, preferred: String): Boolean {
        val voices = installedVoices()
        val chosen = voices.filter { it.name == preferred || it.fullName() == preferred }
        val native = voices.filter { it.locale.sameLanguage(locale) }
        // A voice chosen for one language does not read another's books: an English one made noise of Turkish.
        val voice = chosen.firstOrNull { it.locale.sameLanguage(locale) }
            ?: native.maxWithOrNull(compareBy({ it.locale.country == locale.country }, { it.quality }, { -it.latency }))
            ?: chosen.firstOrNull() ?: return false
        rate = null
        return engine.setVoice(voice) == TextToSpeech.SUCCESS
    }

    override fun enqueue(text: String, speed: Float, onProgress: ((Int) -> Unit)?, onStart: (() -> Unit)?): Deferred<Boolean> {
        val id = UUID.randomUUID().toString()
        val entry = Queued(text.lastIndex, onProgress, onStart)
        queued[id] = entry
        if (speed != rate && engine.setSpeechRate(speed) == TextToSpeech.SUCCESS) rate = speed
        val params = if (volume < 1f) android.os.Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume) } else null
        if (engine.speak(text, TextToSpeech.QUEUE_ADD, params, id) != TextToSpeech.SUCCESS) finish(id, false)
        return entry.done
    }

    private fun finish(id: String?, success: Boolean) {
        val entry = queued.remove(id ?: return) ?: return
        // Some device voices never report word ranges. Still reach the last page of the sentence.
        if (success) main.post { if (!entry.dropped) entry.onProgress?.invoke(entry.lastIndex) }
        entry.done.complete(success)
    }

    override fun interrupt() {
        engine.stop()
        val waiting = queued.values.toList()
        queued.clear()
        for (entry in waiting) {
            entry.dropped = true
            entry.done.complete(false)
        }
    }

    override fun close() {
        interrupt()
        engine.shutdown()
    }
}

internal data class OfflineVoice(val id: String, val locale: Locale)

/**
 * Where in [text] the [passage] chosen on the page begins, told apart from the same words elsewhere
 * by what stands [before] and [after] it; null when it is not in this text. Spaces, line breaks and
 * soft hyphens are passed over, since the page and the book's text do not agree on them, and a
 * passage that runs on into the next paragraph is found by the part that lies in this one.
 */
internal fun passageStart(text: String, before: String, passage: String, after: String): Int? {
    fun counts(c: Char) = !c.isWhitespace() && c != '\u00ad' && c != '\u00a0'
    val places = text.indices.filter { counts(text[it]) }
    val letters = String(CharArray(places.size) { text[places[it]] })
    val left = before.filter(::counts).takeLast(PASSAGE_CONTEXT)
    val chosen = passage.filter(::counts)
    if (chosen.isEmpty()) return null
    val right = (chosen + after.filter(::counts)).take(maxOf(PASSAGE_CONTEXT, minOf(chosen.length, 60)))
    val enough = minOf(10, left.length + right.length, letters.length)
    return letters.indices.firstOrNull { at ->
        val behind = minOf(at, left.length)
        val ahead = minOf(letters.length - at, right.length)
        behind + ahead >= enough && letters.startsWith(right.take(ahead), at) &&
            letters.startsWith(left.takeLast(behind), at - behind)
    }?.let { places[it] }
}

private const val PASSAGE_CONTEXT = 24

/** Engines write a language in two letters or in three: tr and tur are one. */
internal fun Locale.sameLanguage(other: Locale) = language == other.language ||
    runCatching { getISO3Language() == other.getISO3Language() }.getOrDefault(false)
