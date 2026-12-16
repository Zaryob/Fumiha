package io.github.zaryob.fumiha

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtException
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
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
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

internal val neuralLanguages = setOf(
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
 * sentence takes, then shapes noise into speech of that length in as many steps as [pace] finds
 * the device has time for. What was [prepared] is played as it lies, and as long as nothing else is
 * asked for the networks, some 600 MB in memory, are not even opened.
 *
 * [onWaiting] tells the main thread when the voice falls silent to make more and when it goes on.
 */
internal class NeuralSpeech(
    private val store: NeuralVoiceStore,
    private val pace: VoicePace,
    private val prepared: PreparedSpeech,
    private val onWaiting: (Boolean) -> Unit = {},
) : SpeechEngine {
    /** A sentence to be spoken, or when [silent] one only to be made and kept. */
    private class Entry(
        val text: String, val speed: Float, val onProgress: ((Int) -> Unit)?, val onStart: (() -> Unit)?, val silent: Boolean = false,
    ) {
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
    private val spoken = Channel<Sound>(16)

    /** Sentences handed over whose sound is not all made yet. */
    private val unmade = AtomicInteger()

    /** The last breaths made, at hand without unpacking them; all that was made is in [prepared]. */
    private val recent = object : LinkedHashMap<String, ShortArray>(32, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ShortArray>) = values.sumOf { it.size } > RECENT_SAMPLES
    }

    /** A breath of [entry]'s speech, ready to be heard; [made] now, or found as it was kept. */
    private class Sound(val entry: Entry, val samples: ShortArray, val start: Int, val length: Int, val last: Boolean, val made: Boolean)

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
    private var voiceName = ""
    private var warm = false

    /** Ends the network's run under way, which on a slow device takes seconds, once nobody waits for it. */
    private var running: OrtSession.RunOptions? = null
    private val runs = Any()
    @Volatile private var making: Entry? = null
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

    internal val networksOpen: Boolean get() = networks.isNotEmpty()

    /** Opens the networks at the first breath that has to be made. */
    private fun openNetworks() {
        if (networks.isNotEmpty()) return
        OrtSession.SessionOptions().use { options ->
            options.setIntraOpNumThreads(THREADS)
            fun open(name: String) = environment.createSession(store.file("onnx/$name.onnx").path, options).also { networks += it }
            durationNet = open("duration_predictor")
            textNet = open("text_encoder")
            shapingNet = open("vector_estimator")
            soundNet = open("vocoder")
        }
    }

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
        voiceName = name
    }

    override fun enqueue(text: String, speed: Float, onProgress: ((Int) -> Unit)?, onStart: (() -> Unit)?): Deferred<Boolean> {
        // Whoever wants to hear something does not wait for what was made for later.
        letGo { it.silent }
        val entry = Entry(text, speed, onProgress, onStart)
        entries += entry
        unmade.incrementAndGet()
        waiting.trySend(entry)
        return entry.done
    }

    /** Makes [text] and keeps it while nothing is heard, until the next [enqueue] or [interrupt]. */
    fun makeAhead(text: String, speed: Float) {
        val entry = Entry(text, speed, null, null, silent = true)
        entries += entry
        waiting.trySend(entry)
    }

    /** Drops the sentences [which] names, and ends the network's run if it was made for one of them. */
    private fun letGo(which: (Entry) -> Boolean): List<Entry> {
        val cut = synchronized(entries) { entries.filter(which).also { entries -= it.toSet() } }
        for (entry in cut) entry.dropped = true
        if (cut.isNotEmpty()) synchronized(runs) { if (making?.dropped == true) running?.setTerminate(true) }
        return cut
    }

    private fun finish(entry: Entry, whole: Boolean) {
        entries -= entry
        entry.done.complete(whole)
    }

    private suspend fun make() {
        val ahead = ArrayDeque<Entry>()
        // Letters of what was last sent to be heard: how long there is to make the next breath in.
        var before = 0
        while (true) {
            val entry = ahead.removeFirstOrNull() ?: waiting.receiveCatching().getOrNull() ?: return
            try {
                if (entry.dropped) {
                    before = 0
                    continue
                }
                making = entry
                val parts = breaths(entry.text)
                var offset = 0
                for ((index, part) in parts.withIndex()) {
                    if (entry.dropped) break
                    val last = index == parts.lastIndex
                    val kept = kept(part, entry.speed, last)
                    if (kept == null && parts.size == 1) {
                        while (true) ahead += waiting.tryReceive().getOrNull() ?: break
                        // A device that gathers sound before it speaks loses nothing by making more of it at
                        // once, and gets more to be heard for the same work.
                        val least = if (entry.silent || pace.lead > 0) GATHERED_LETTERS else 0
                        val limit = (before * .8f / (pace.cost?.let { it.load(it.steps) } ?: 1f)).toInt().coerceIn(least, JOINED_LETTERS)
                        joinNext(entry, ahead, limit)
                    }
                    val sound = kept ?: recent[key(part, entry.speed, last)] ?: made(part, entry.speed, last) { entry.dropped } ?: break
                    offset = entry.text.indexOf(part, offset)
                    if (!entry.dropped && !entry.silent) spoken.send(Sound(entry, sound, offset, part.length, last, made = kept == null))
                    offset += part.length
                    before = part.length
                }
                if (entry.silent) entries -= entry
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.w("Fumiha", "Could not make speech", error)
                finish(entry, false)
            } finally {
                making = null
                if (!entry.silent) unmade.decrementAndGet()
            }
        }
    }

    /**
     * Makes [entry] in one breath with the sentences behind it, as long as they come to no more than
     * [limit] letters: spoken together their melody runs on, where each alone begins anew. They are
     * kept apart all the same, so the reading can go back to any of them.
     */
    private fun joinNext(entry: Entry, ahead: List<Entry>, limit: Int) {
        val texts = mutableListOf(entry.text)
        for (next in ahead) {
            if (next.dropped || next.silent != entry.silent || next.speed != entry.speed || texts.sumOf { it.length } + next.text.length > limit) break
            if (breaths(next.text).size != 1 || kept(next.text.trimEnd(), next.speed, true) != null) break
            texts += next.text
        }
        if (texts.size < 2) return
        val parts = texts.map { breaths(it).single() }
        val steps = pace.steps
        together(parts, entry.speed, steps) { entry.dropped }?.forEachIndexed { at, sound ->
            val key = key(parts[at], entry.speed, true)
            recent[key] = sound
            prepared.keep(key, sound, rate, draft = steps < fullSteps())
        }
    }

    /** Speaks [parts] in one breath and gives back each of them; null when they cannot be told apart. */
    private fun together(parts: List<String>, speed: Float, steps: Int, dropped: () -> Boolean): List<ShortArray>? {
        // A heading has no stop of its own, and would run into the sentence after it.
        val whole = wave(parts.joinToString(" ") { if (it.last().isLetterOrDigit()) "$it." else it }, speed, true, steps, dropped) ?: return null
        return splitSpeech(whole, parts.map { it.length }, rate)?.map { it.withPause(true, speed) }
    }

    private fun fullSteps() = pace.cost?.unhurriedSteps ?: VoiceCost.FULL_STEPS

    private fun ShortArray.withPause(last: Boolean, speed: Float) = copyOf(size + pause(last, speed))

    /** What is silent between two sentences, or between two parts of a long one. */
    private fun pause(last: Boolean, speed: Float) = (rate * (if (last) PAUSE_SECONDS else PART_SECONDS) / speed).toInt()

    private fun key(part: String, speed: Float, last: Boolean) = prepared.key(voiceName, speed, neuralPrompt(part, locale, continuing = !last), last)

    /** A breath from memory or from what was kept. */
    private fun kept(part: String, speed: Float, last: Boolean) = key(part, speed, last).let { recent[it] ?: prepared.read(it) }

    /** A breath made now, and kept. */
    private fun made(part: String, speed: Float, last: Boolean, dropped: () -> Boolean): ShortArray? {
        val key = key(part, speed, last)
        val steps = pace.steps
        return voice(part, speed, last, steps, dropped)?.also {
            recent[key] = it
            prepared.keep(key, it, rate, draft = steps < fullSteps())
        }
    }

    /** Makes [texts] ahead of their reading. [onMade] hears how many are done; the caller's job ends it between steps. */
    suspend fun prepareAll(texts: List<String>, speed: Float, onMade: (Int) -> Unit) {
        val caller = currentCoroutineContext()
        val steps = fullSteps()
        var index = 0
        while (index < texts.size) {
            val parts = breaths(texts[index])
            fun wanted(at: Int) = breaths(texts[at]).singleOrNull()?.takeUnless { prepared.has(key(it, speed, true)) }
            val joined = scope.async {
                val row = ArrayList<String>()
                while (index + row.size < texts.size) {
                    val next = wanted(index + row.size) ?: break
                    if (row.isNotEmpty() && row.sumOf { it.length } + next.length > JOINED_LETTERS) break
                    row += next
                }
                // Written before it counts as done: a preparing that is stopped goes on from what is on the disk.
                val sounds = if (row.size > 1) together(row, speed, steps) { !caller.isActive } else null
                sounds?.forEachIndexed { at, sound -> prepared.write(key(row[at], speed, true), sound, rate) }
                sounds?.size ?: 0
            }.await()
            if (joined > 0) {
                repeat(joined) { onMade(++index) }
                continue
            }
            for ((at, part) in parts.withIndex()) {
                caller.ensureActive()
                scope.async {
                    val last = at == parts.lastIndex
                    val key = key(part, speed, last)
                    if (!prepared.has(key)) {
                        voice(part, speed, last, steps) { !caller.isActive }?.let { prepared.write(key, it, rate) }
                    }
                }.await()
            }
            onMade(++index)
        }
    }

    /** One breath of speech, and the silence after it. */
    private fun voice(text: String, speed: Float, last: Boolean, steps: Int, dropped: () -> Boolean) =
        wave(text, speed, last, steps, dropped)?.let { whole ->
            val heard = speechWithin(whole, rate)
            whole.copyOfRange(heard.first, heard.last + 1).withPause(last, speed)
        }

    /** One breath as the networks make it, with some silence at both ends. */
    private fun wave(text: String, speed: Float, last: Boolean, steps: Int, dropped: () -> Boolean): ShortArray? {
        val voice = checkNotNull(style)
        val ids = neuralPrompt(text, locale, continuing = !last).codePoints().toArray()
            .map { letters.getOrElse(it) { -1L } }.filter { it >= 0 }.toLongArray()
        if (ids.isEmpty()) return ShortArray(0)
        openNetworks()
        val began = System.nanoTime()
        val opened = mutableListOf<AutoCloseable>()
        fun <T : AutoCloseable> T.kept() = also { opened += it }
        fun floats(values: FloatArray, vararg dims: Long) = OnnxTensor.createTensor(environment, FloatBuffer.wrap(values), dims)
        val run = OrtSession.RunOptions()
        synchronized(runs) { running = run }
        try {
            // Dropped before the run could be ended from outside.
            if (dropped()) return null
            val textIds = OnnxTensor.createTensor(environment, LongBuffer.wrap(ids), longArrayOf(1, ids.size.toLong())).kept()
            val textMask = floats(FloatArray(ids.size) { 1f }, 1, 1, ids.size.toLong()).kept()
            val length = durationNet.run(mapOf("text_ids" to textIds, "style_dp" to voice.duration, "text_mask" to textMask), run).kept()
            val seconds = (length[0] as OnnxTensor).floatBuffer.get(0) / (speed * NATURAL_PACE)
            val samples = (seconds * rate).toInt()
            val frames = ((samples + chunk - 1) / chunk).coerceAtLeast(1)
            val meaning = textNet.run(mapOf("text_ids" to textIds, "style_ttl" to voice.ttl, "text_mask" to textMask), run).kept()[0] as OnnxTensor
            val initial = FloatArray(channels * frames) { random.nextGaussian().toFloat() }
            var latent = floats(initial, 1, channels.toLong(), frames.toLong()).kept()
            val mask = floats(FloatArray(frames) { 1f }, 1, 1, frames.toLong()).kept()
            val total = floats(floatArrayOf(steps.toFloat()), 1).kept()
            // Hand the output tensor directly to the next step. Copying every frame to a Kotlin
            // array and back for every step caused bursts of allocation during playback.
            var previous: OrtSession.Result? = null
            val shaping = System.nanoTime()
            try {
                for (step in 0 until steps) {
                    if (dropped()) return null
                    val next = floats(floatArrayOf(step.toFloat()), 1).use { current ->
                        shapingNet.run(mapOf(
                            "noisy_latent" to latent, "text_emb" to meaning, "style_ttl" to voice.ttl, "latent_mask" to mask,
                            "text_mask" to textMask, "current_step" to current, "total_step" to total,
                        ), run)
                    }
                    previous?.close()
                    previous = next
                    latent = next[0] as OnnxTensor
                }
                val shaped = System.nanoTime()
                if (dropped()) return null
                return soundNet.run(mapOf("latent" to latent), run).use { result ->
                    val wave = (result[0] as OnnxTensor).floatBuffer
                    val count = minOf(samples, wave.remaining())
                    val pcm = ShortArray(count)
                    for (i in 0 until count) pcm[i] = (wave.get().coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
                    // The first breath also warms the networks up, and a word is too short to judge by.
                    val heard = speechWithin(pcm, rate).count() / rate.toFloat()
                    if (warm && heard >= .8f) {
                        val step = (shaped - shaping) / 1e9f / steps / heard
                        pace.record(VoiceCost((System.nanoTime() - began) / 1e9f / heard - steps * step, step))
                    }
                    warm = true
                    pcm
                }
            } finally {
                previous?.close()
            }
        } catch (error: OrtException) {
            if (dropped()) return null
            throw error
        } finally {
            synchronized(runs) {
                running = null
                run.close()
            }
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
        // Nothing sounds yet, which whoever started the reading knows.
        var told = true
        fun tell(waits: Boolean) {
            if (told == waits) return
            told = waits
            main.post { onWaiting(waits) }
        }
        val ready = ArrayDeque<Sound>()
        while (true) {
            val silent = out.playState != AudioTrack.PLAYSTATE_PLAYING || written - out.playbackHeadPosition < rate / 10
            if (ready.isEmpty()) {
                if (silent && unmade.get() > 0) tell(true)
                // While sentences are being made the silence is watched for; with none, there is nothing to watch.
                ready += spoken.tryReceive().getOrNull() ?: if (unmade.get() > 0) {
                    delay(40)
                    continue
                } else spoken.receiveCatching().getOrNull() ?: return
                // Out of sound on a device that makes it no faster than it is spoken: better one wait
                // for a stretch of sentences than a short one before each of them. A sentence that was
                // kept sounds at once, and the next ones are made meanwhile.
                val dry = out.playState != AudioTrack.PLAYSTATE_PLAYING || written - out.playbackHeadPosition < rate / 10
                val lead = pace.lead * rate
                while (dry && ready.first().made && ready.sumOf { it.samples.size } < lead) {
                    val more = spoken.tryReceive().getOrNull()
                    if (more != null) ready += more else if (unmade.get() == 0) break else delay(60)
                    ready.removeAll { it.entry.dropped }
                    if (ready.isEmpty()) break
                }
                if (ready.isEmpty()) continue
            }
            val piece = ready.removeFirst()
            val entry = piece.entry
            if (entry.dropped) continue
            tell(false)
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
                val pause = pause(piece.last, entry.speed)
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
        val cut = letGo { true }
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
        /** A minute or so of sound. */
        const val RECENT_SAMPLES = 4_000_000

        const val THREADS = 4
        const val BLOCK = 2_048
        /** With the room left around each sentence this comes to what the voice leaves between two it speaks together. */
        const val PAUSE_SECONDS = 0.25f
        const val PART_SECONDS = 0.12f

        /** The pace its makers let the voice speak at; the reader's speed counts from there. */
        const val NATURAL_PACE = 1.05f

        /** The most that is spoken in one breath, some fifteen seconds. */
        const val JOINED_LETTERS = 240
        const val GATHERED_LETTERS = 160
    }
}

/** Loudness of every hundredth of a second, and below which of it nothing is said. */
private fun loudness(sound: ShortArray, rate: Int): Pair<FloatArray, Float> {
    val step = rate / 100
    val levels = FloatArray(sound.size / step) { at ->
        var sum = 0.0
        for (i in at * step until (at + 1) * step) sum += sound[i].toDouble() * sound[i]
        kotlin.math.sqrt(sum / step).toFloat()
    }
    return levels to (levels.maxOrNull() ?: 0f) * .015f
}

/** The part of [sound] in which something is said, with a little room for a soft beginning or end. */
internal fun speechWithin(sound: ShortArray, rate: Int): IntRange {
    val (levels, silence) = loudness(sound, rate)
    val first = levels.indexOfFirst { it > silence }
    if (first < 0) return sound.indices
    val room = rate * 6 / 100
    val step = rate / 100
    return (first * step - room).coerceAtLeast(0) until ((levels.indexOfLast { it > silence } + 1) * step + room).coerceAtMost(sound.size)
}

/**
 * Cuts speech of several sentences between them, each [letters] long: in the longest silence near
 * the place where that share of the letters has been said. Null when one of them has no silence to
 * be cut in, for a sentence must not lose its end to the next.
 */
internal fun splitSpeech(sound: ShortArray, letters: List<Int>, rate: Int): List<ShortArray>? {
    val (levels, silence) = loudness(sound, rate)
    val first = levels.indexOfFirst { it > silence }
    val end = levels.indexOfLast { it > silence } + 1
    if (first < 0) return null
    val step = rate / 100
    val cuts = ArrayList<Int>()
    var said = 0
    for (length in letters.dropLast(1)) {
        said += length
        val due = first + (end - first) * said / letters.sum()
        val reach = ((end - first) * .12f).toInt().coerceIn(40, 120)
        val from = maxOf(due - reach, (cuts.lastOrNull() ?: first) + 20)
        var best = 0..-1
        var begin = -1
        for (i in from..minOf(due + reach, end)) {
            if (i < end && levels[i] <= silence) {
                if (begin < 0) begin = i
            } else if (begin >= 0) {
                if (i - begin > best.count()) best = begin until i
                begin = -1
            }
        }
        if (best.count() < 18) return null
        cuts += (best.first + best.last) / 2
    }
    val edges = listOf(0) + cuts.map { it * step } + sound.size
    return edges.zipWithNext { a, b -> sound.copyOfRange(a, b).let { piece -> speechWithin(piece, rate).let { piece.copyOfRange(it.first, it.last + 1) } } }
}
