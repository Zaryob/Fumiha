package io.github.zaryob.fumiha

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.io.Closeable
import java.text.BreakIterator
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout

internal class OfflineSpeech(context: Context) : Closeable {
    private val ready = CompletableDeferred<Int>()
    private val engine = TextToSpeech(context.applicationContext) { status -> ready.complete(status) }
    @Volatile private var utterance: Pair<String, CompletableDeferred<Boolean>>? = null

    suspend fun voices(): List<OfflineVoice> =
        installedVoices().map { OfflineVoice(it.name, it.locale) }
            .sortedWith(compareBy({ it.locale.displayName }, { it.id }))

    suspend fun prepare(locale: Locale, preferred: String): Boolean {
        if (!selectVoice(locale, preferred)) return false
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = Unit
            override fun onDone(id: String?) = finish(id, true)
            @Deprecated("Android callback retained for older offline engines")
            override fun onError(id: String?) = finish(id, false)
            override fun onError(id: String?, errorCode: Int) = finish(id, false)
            override fun onStop(id: String?, interrupted: Boolean) = finish(id, false)
        })
        return true
    }

    private suspend fun installedVoices(): List<Voice> {
        if (withTimeout(8_000) { ready.await() } != TextToSpeech.SUCCESS) return emptyList()
        return engine.voices.orEmpty().filter { !it.isNetworkConnectionRequired && "notInstalled" !in it.features.orEmpty() }
    }

    suspend fun selectVoice(locale: Locale, preferred: String): Boolean {
        val voices = installedVoices()
        val voice = voices.firstOrNull { it.name == preferred } ?: voices.filter { it.locale.language == locale.language }
            .maxWithOrNull(compareBy({ it.locale.country == locale.country }, { it.quality }, { -it.latency })) ?: return false
        return engine.setVoice(voice) == TextToSpeech.SUCCESS
    }

    suspend fun speak(text: String, speed: Float): Boolean {
        val id = UUID.randomUUID().toString()
        val completion = CompletableDeferred<Boolean>()
        utterance = id to completion
        engine.setSpeechRate(speed)
        return try {
            if (engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) return false
            withTimeout(240_000) { completion.await() }
        } finally {
            utterance = null
        }
    }

    private fun finish(id: String?, success: Boolean) {
        utterance?.takeIf { it.first == id }?.second?.complete(success)
    }

    fun interrupt() {
        engine.stop()
        utterance?.second?.complete(false)
    }

    override fun close() {
        engine.stop()
        engine.shutdown()
    }
}

internal data class OfflineVoice(val id: String, val locale: Locale)

internal fun speechSentences(text: String, locale: Locale): Sequence<String> = sequence {
    val boundaries = BreakIterator.getSentenceInstance(locale)
    boundaries.setText(text)
    var start = boundaries.first()
    while (true) {
        val end = boundaries.next()
        if (end == BreakIterator.DONE) break
        val sentence = text.substring(start, end).trim()
        if (sentence.isNotEmpty()) {
            var offset = 0
            while (offset < sentence.length) {
                val limit = minOf(sentence.length, offset + 700)
                val space = if (limit == sentence.length) limit else sentence.lastIndexOf(' ', limit)
                val next = if (space > offset) space else limit
                yield(sentence.substring(offset, next).trim())
                offset = next
            }
        }
        start = end
    }
}
