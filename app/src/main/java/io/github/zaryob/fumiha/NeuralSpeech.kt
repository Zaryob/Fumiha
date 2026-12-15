package io.github.zaryob.fumiha

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.text.Normalizer
import java.util.Collections
import java.util.Locale
import java.util.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

internal const val NEURAL_VOICE = "supertonic:"

/** The natural voices, by the names their publisher gave them: five women's and five men's. */
internal val neuralVoices = listOf("F1", "F2", "F3", "F4", "F5", "M1", "M2", "M3", "M4", "M5")

private val neuralLanguages = setOf(
    "en", "ko", "ja", "ar", "bg", "cs", "da", "de", "el", "es", "et", "fi", "fr", "hi", "hr", "hu",
    "id", "it", "lt", "lv", "nl", "pl", "pt", "ro", "ru", "sk", "sl", "sv", "tr", "uk", "vi",
)

/** Text as the voice was taught to read it: accents apart, one kind of dash and quote, a closing stop, its language named. */
internal fun neuralPrompt(text: String, locale: Locale, continuing: Boolean = false): String {
    var plain = Normalizer.normalize(text, Normalizer.Form.NFKD)
        .replace(Regex("[–‑—]"), "-")
        .replace(Regex("[“”«»„]"), "\"")
        .replace(Regex("[‘’´`]"), "'")
        .replace(Regex("""[_\[\]|/#→←*•]"""), " ")
        .replace(Regex("""[\x{1F000}-\x{1FAFF}\x{2600}-\x{27BF}♥☆♡©\\]"""), "")
        .replace(Regex("""\s+([,.!?;:'])"""), "$1")
        .replace(Regex("""\s+"""), " ").trim()
    if (plain.isEmpty()) return ""
    if (continuing && plain.last().isLetterOrDigit()) plain += ","
    if (plain.last() !in ".!?;:,'\")}…。」』】〉》") plain += "."
    val language = locale.language.let { if (it in neuralLanguages) it else "na" }
    return "<$language>$plain</$language>"
}

/**
 * Reads aloud with a voice made on the device by a small neural network, which carries a
 * sentence's melody to its end the way a person does. While one sentence sounds the next is made,
 * so none waits for the one before it. The network is Supertonic's: it guesses how long the
 * sentence takes, then shapes noise into speech of that length in [STEPS] steps.
 */
internal class NeuralSpeech(private val store: NeuralVoiceStore) : SpeechEngine {
    private class Entry(val text: String, val speed: Float, val onProgress: ((Int) -> Unit)?, val onStart: (() -> Unit)?) {
        val done = CompletableDeferred<Boolean>()
        @Volatile var dropped = false
    }

    private class Style(val ttl: OnnxTensor, val duration: OnnxTensor) : AutoCloseable {
        override fun close() {
            ttl.close()
            duration.close()
        }
    }

    // Voice changes and synthesis share one lane. A style can only be released between inferences.
    private val worker = SupervisorJob()
    private val scope = CoroutineScope(worker + Dispatchers.Default.limitedParallelism(1))
    private val networks = mutableListOf<OrtSession>()
    private val main = Handler(Looper.getMainLooper())
    private val waiting = Channel<Entry>(Channel.UNLIMITED)
    private val spoken = Channel<Sound>(3)

    /** A breath of [entry]'s speech, ready to be heard. */
    private class Sound(val entry: Entry, val samples: ShortArray, val start: Int, val length: Int, val last: Boolean)

    private val entries: MutableSet<Entry> = Collections.synchronizedSet(LinkedHashSet())
    private val random = Random()
    private var locale = Locale.ROOT

    private lateinit var environment: OrtEnvironment
    private lateinit var durationNet: OrtSession
    private lateinit var textNet: OrtSession
    private lateinit var shapingNet: OrtSession
    private lateinit var soundNet: OrtSession
    private lateinit var letters: LongArray
    private var rate = 44_100
    private var chunk = 0
    private var channels = 0
    private var style: Style? = null
    @Volatile private var track: AudioTrack? = null

    override suspend fun voices(): List<OfflineVoice> = emptyList()

    override suspend fun prepare(locale: Locale, preferred: String): Boolean = scope.async {
        this@NeuralSpeech.locale = locale
        environment = OrtEnvironment.getEnvironment().apply { setTelemetry(false) }
        val config = JSONObject(store.file("onnx/tts.json").readText())
        rate = config.getJSONObject("ae").getInt("sample_rate")
        val ttl = config.getJSONObject("ttl")
        chunk = config.getJSONObject("ae").getInt("base_chunk_size") * ttl.getInt("chunk_compress_factor")
        channels = ttl.getInt("latent_dim") * ttl.getInt("chunk_compress_factor")
        letters = JSONArray(store.file("onnx/unicode_indexer.json").readText()).let { array -> LongArray(array.length()) { array.getLong(it) } }
        OrtSession.SessionOptions().use { options ->
            options.setIntraOpNumThreads(THREADS)
            fun open(name: String) = environment.createSession(store.file("onnx/$name.onnx").path, options).also { networks += it }
            durationNet = open("duration_predictor")
            textNet = open("text_encoder")
            shapingNet = open("vector_estimator")
            soundNet = open("vocoder")
        }
        loadStyle(preferred)
        track = AudioTrack.Builder()
            // Spoken as media, so the volume keys, a headset and audio focus treat it like an audiobook.
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(maxOf(AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT), rate))
            .build()
        scope.launch { make() }
        scope.launch(Dispatchers.IO) { play(checkNotNull(track)) }
        true
    }.await()

    override suspend fun selectVoice(locale: Locale, preferred: String): Boolean = scope.async {
        this@NeuralSpeech.locale = locale
        loadStyle(preferred)
        true
    }.await()

    private fun loadStyle(preferred: String) {
        val name = preferred.removePrefix(NEURAL_VOICE).takeIf { it in neuralVoices } ?: neuralVoices.first()
        val json = JSONObject(store.file("voice_styles/$name.json").readText())
        fun tensor(key: String): OnnxTensor {
            val part = json.getJSONObject(key)
            val dims = part.getJSONArray("dims").let { array -> LongArray(array.length()) { array.getLong(it) } }
            val values = FloatArray(dims.fold(1L) { a, b -> a * b }.toInt())
            var at = 0
            fun read(array: JSONArray) {
                for (i in 0 until array.length()) when (val value = array.get(i)) {
                    is JSONArray -> read(value)
                    else -> values[at++] = (value as Number).toFloat()
                }
            }
            read(part.getJSONArray("data"))
            return OnnxTensor.createTensor(environment, FloatBuffer.wrap(values), dims)
        }
        val next = Style(tensor("style_ttl"), tensor("style_dp"))
        style?.close()
        style = next
    }

    override fun enqueue(text: String, speed: Float, onProgress: ((Int) -> Unit)?, onStart: (() -> Unit)?): Deferred<Boolean> {
        val entry = Entry(text, speed, onProgress, onStart)
        entries += entry
        waiting.trySend(entry)
        return entry.done
    }

    private fun finish(entry: Entry, whole: Boolean) {
        entries -= entry
        entry.done.complete(whole)
    }

    private suspend fun make() {
        for (entry in waiting) {
            if (entry.dropped) continue
            try {
                val parts = breaths(entry.text)
                var offset = 0
                for ((index, part) in parts.withIndex()) {
                    if (entry.dropped) break
                    val last = index == parts.lastIndex
                    val sound = voice(part, entry, last) ?: break
                    offset = entry.text.indexOf(part, offset)
                    if (!entry.dropped) spoken.send(Sound(entry, sound, offset, part.length, last))
                    offset += part.length
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.w("Fumiha", "Could not make speech", error)
                finish(entry, false)
            }
        }
    }

    /** One breath of speech. */
    private fun voice(text: String, entry: Entry, last: Boolean): ShortArray? {
        val voice = checkNotNull(style)
        val ids = neuralPrompt(text, locale, continuing = !last).codePoints().toArray()
            .map { letters.getOrElse(it) { -1L } }.filter { it >= 0 }.toLongArray()
        if (ids.isEmpty()) return ShortArray(0)
        val opened = mutableListOf<AutoCloseable>()
        fun <T : AutoCloseable> T.kept() = also { opened += it }
        fun floats(values: FloatArray, vararg dims: Long) = OnnxTensor.createTensor(environment, FloatBuffer.wrap(values), dims)
        try {
            val textIds = OnnxTensor.createTensor(environment, LongBuffer.wrap(ids), longArrayOf(1, ids.size.toLong())).kept()
            val textMask = floats(FloatArray(ids.size) { 1f }, 1, 1, ids.size.toLong()).kept()
            val length = durationNet.run(mapOf("text_ids" to textIds, "style_dp" to voice.duration, "text_mask" to textMask)).kept()
            val seconds = (length[0] as OnnxTensor).floatBuffer.get(0) / entry.speed
            val samples = (seconds * rate).toInt()
            val frames = ((samples + chunk - 1) / chunk).coerceAtLeast(1)
            val meaning = textNet.run(mapOf("text_ids" to textIds, "style_ttl" to voice.ttl, "text_mask" to textMask)).kept()[0] as OnnxTensor
            val initial = FloatArray(channels * frames) { random.nextGaussian().toFloat() }
            var latent = floats(initial, 1, channels.toLong(), frames.toLong()).kept()
            val mask = floats(FloatArray(frames) { 1f }, 1, 1, frames.toLong()).kept()
            val total = floats(floatArrayOf(STEPS.toFloat()), 1).kept()
            // Hand the output tensor directly to the next step. Copying every frame to a Kotlin
            // array and back for every step caused bursts of allocation during playback.
            var previous: OrtSession.Result? = null
            try {
                for (step in 0 until STEPS) {
                    if (entry.dropped) return null
                    val next = floats(floatArrayOf(step.toFloat()), 1).use { current ->
                        shapingNet.run(mapOf(
                            "noisy_latent" to latent, "text_emb" to meaning, "style_ttl" to voice.ttl, "latent_mask" to mask,
                            "text_mask" to textMask, "current_step" to current, "total_step" to total,
                        ))
                    }
                    previous?.close()
                    previous = next
                    latent = next[0] as OnnxTensor
                }
                if (entry.dropped) return null
                return soundNet.run(mapOf("latent" to latent)).use { result ->
                    val wave = (result[0] as OnnxTensor).floatBuffer
                    val count = minOf(samples, wave.remaining())
                    val pause = if (last) (rate * PAUSE_SECONDS / entry.speed).toInt() else 0
                    val pcm = ShortArray(count + pause)
                    for (i in 0 until count) pcm[i] = (wave.get().coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
                    pcm
                }
            } finally {
                previous?.close()
            }
        } finally {
            for (item in opened.asReversed()) item.close()
        }
    }

    private data class Cue(val entry: Entry, val frame: Int, val offset: Int?)

    /** Keep writing the next sentence while the speaker drains the previous one. Only the
     * callbacks wait for the playback head. Int differences also work when its counter wraps. */
    private suspend fun play(out: AudioTrack) {
        val cues = Channel<Cue>(Channel.UNLIMITED)
        scope.launch(Dispatchers.IO) {
            for ((entry, frame, offset) in cues) {
                while (!entry.dropped) {
                    val remaining = frame - out.playbackHeadPosition
                    if (remaining <= 0) break
                    delay((remaining * 1000L / rate).coerceIn(8L, 50L))
                }
                if (entry.dropped) continue
                if (offset == null) finish(entry, true)
                else main.post {
                    if (!entry.dropped) {
                        if (offset == 0) entry.onStart?.invoke() else entry.onProgress?.invoke(offset)
                    }
                }
            }
        }
        var written = 0
        for (piece in spoken) {
            val entry = piece.entry
            if (entry.dropped) continue
            synchronized(out) {
                if (!entry.dropped && out.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    written = 0
                    out.flush()
                    out.play()
                }
            }
            // The model supplies a duration per breath, without individual word timings.
            // Place progress cues on the actual audio clock, excluding trailing silence.
            cues.send(Cue(entry, written, piece.start))
            if (entry.onProgress != null) {
                val pause = if (piece.last) (rate * PAUSE_SECONDS / entry.speed).toInt() else 0
                val frames = (piece.samples.size - pause).coerceAtLeast(0)
                // A script without spaces still needs progress within a long sentence.
                var previous = 0
                for (i in 1 until piece.length) {
                    val offset = piece.start + i
                    if (entry.text[offset - 1].isWhitespace() || i - previous >= 12 || i == piece.length - 1) {
                        previous = i
                        cues.send(Cue(entry, written + (frames.toLong() * i / piece.length).toInt(), offset))
                    }
                }
            }
            var at = 0
            while (at < piece.samples.size && !entry.dropped) {
                val count = out.write(piece.samples, at, minOf(BLOCK, piece.samples.size - at))
                if (count <= 0) {
                    entry.dropped = true
                    finish(entry, false)
                    break
                }
                at += count
            }
            written += at
            if (piece.last && !entry.dropped) cues.send(Cue(entry, written, null))
        }
    }

    override fun interrupt() {
        val cut = synchronized(entries) { entries.toList().also { entries.clear() } }
        for (entry in cut) entry.dropped = true
        track?.let { out ->
            synchronized(out) {
                if (out.state == AudioTrack.STATE_INITIALIZED) {
                    out.pause()
                    out.flush()
                }
            }
        }
        for (entry in cut) entry.done.complete(false)
    }

    override fun close() {
        interrupt()
        worker.cancel()
        // A native operation may still own a tensor. Wait for the actual workers off the UI thread.
        CoroutineScope(Dispatchers.IO).launch {
            worker.join()
            track?.release()
            track = null
            style?.close()
            networks.forEach { it.close() }
        }
    }

    private companion object {
        const val STEPS = 8
        const val THREADS = 4
        const val BLOCK = 2_048
        const val PAUSE_SECONDS = 0.18f
    }
}
