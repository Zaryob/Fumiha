package io.github.zaryob.fumiha

import android.content.Context
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.io.Closeable
import java.text.BreakIterator
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.withTimeout

internal class OfflineSpeech(context: Context) : Closeable {
    private val ready = CompletableDeferred<Int>()
    private val engine = TextToSpeech(context.applicationContext) { status -> ready.complete(status) }
    private val main = Handler(Looper.getMainLooper())
    private val queued = ConcurrentHashMap<String, Queued>()

    private class Queued(val done: CompletableDeferred<Boolean>, val onStart: (() -> Unit)?) {
        @Volatile var dropped = false
    }

    suspend fun voices(): List<OfflineVoice> =
        installedVoices().map { OfflineVoice(it.name, it.locale) }
            .sortedWith(compareBy({ it.locale.displayName }, { it.id }))

    suspend fun prepare(locale: Locale, preferred: String): Boolean {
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

    /**
     * Adds [text] behind whatever is being spoken, so the engine can prepare it while the sentence
     * before it still sounds and no gap is heard between the two. [onStart] runs on the main thread
     * when its sound begins. The result is true once it was spoken to the end, false when it was
     * interrupted or refused.
     */
    fun enqueue(text: String, speed: Float, onStart: (() -> Unit)? = null): Deferred<Boolean> {
        val id = UUID.randomUUID().toString()
        val entry = Queued(CompletableDeferred(), onStart)
        queued[id] = entry
        engine.setSpeechRate(speed)
        if (engine.speak(text, TextToSpeech.QUEUE_ADD, null, id) != TextToSpeech.SUCCESS) finish(id, false)
        return entry.done
    }

    private fun finish(id: String?, success: Boolean) {
        queued.remove(id ?: return)?.done?.complete(success)
    }

    /** Silences the engine and empties its queue; everything waiting reports false. */
    fun interrupt() {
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

/** A stretch of a text to speak in one breath: [text] is what lies at [start] until [end], trimmed. */
internal data class SpeechSegment(val start: Int, val end: Int, val text: String)

internal fun speechSentences(text: String, locale: Locale): Sequence<String> = speechSegments(text, locale).map { it.text }

/**
 * The sentences of [text] with their places in it. A sentence too long for an engine is cut at a
 * space, and one with nothing to pronounce, such as a row of asterisks, is left out.
 */
internal fun speechSegments(text: String, locale: Locale): Sequence<SpeechSegment> = sequence {
    val boundaries = BreakIterator.getSentenceInstance(locale)
    boundaries.setText(text)
    var start = boundaries.first()
    while (true) {
        val end = boundaries.next()
        if (end == BreakIterator.DONE) break
        var offset = start
        while (offset < end) {
            val limit = minOf(end, offset + 700)
            val space = if (limit == end) limit else text.lastIndexOf(' ', limit)
            val next = if (space > offset) space else limit
            var from = offset
            var to = next
            while (from < to && text[from].isWhitespace()) from++
            while (to > from && text[to - 1].isWhitespace()) to--
            val part = text.substring(from, to)
            if (part.any(Char::isLetterOrDigit)) yield(SpeechSegment(from, to, part))
            offset = next
        }
        start = end
    }
}
