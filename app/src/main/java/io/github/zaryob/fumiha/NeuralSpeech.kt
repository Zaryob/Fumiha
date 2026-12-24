package io.github.zaryob.fumiha
import io.github.zaryob.fumiha.engine.breathLetters
import io.github.zaryob.fumiha.engine.breaths

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtException
import ai.onnxruntime.OrtSession
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.PlaybackParams
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.text.Normalizer
import java.util.Collections
import java.util.Locale
import java.util.Random
import kotlin.math.roundToInt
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

internal const val NEURAL_VOICE = "supertonic:"

/** The natural voices, by the names their publisher gave them: five women's and five men's. */
internal val neuralVoices = listOf("F1", "F2", "F3", "F4", "F5", "M1", "M2", "M3", "M4", "M5")

private fun neuralVoice(preferred: String) = preferred.removePrefix(NEURAL_VOICE).takeIf { it in neuralVoices } ?: neuralVoices.first()

/** How many letters of [texts] are still to be prepared, a [draft] made while listening being enough or not. */
internal fun PreparedSpeech.lettersLeft(texts: List<String>, preferred: String, locale: Locale, draft: Boolean = false): Int = texts.sumOf { text ->
    val parts = breaths(text, breathLetters(locale))
    parts.withIndex().sumOf { (index, part) ->
        val last = index == parts.lastIndex
        val key = key(neuralVoice(preferred), neuralPrompt(part, locale, continuing = !last), last)
        if (has(key) || draft && has(key, draft = true)) 0 else part.length
    }
}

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
        // Two kana of the old spelling the voice was never taught; they sound like these.
        .replace('ゑ', 'え').replace('ヱ', 'エ')
    if (plain.isEmpty()) return ""
    if (continuing && plain.last().isLetterOrDigit()) plain += if (locale.language == "ja") "、" else ","
    if (plain.last() !in ".!?;:,'\")}…。、」』】〉》") plain += "."
    val language = locale.language.let { if (it in neuralLanguages) it else "na" }
    return "<$language>$plain</$language>"
}

/** The numbers the voice knows the letters of [prompt] by, in [known]. What it was never taught has none and is left out. */
internal fun neuralLetters(prompt: String, known: LongArray): LongArray =
    prompt.codePoints().toArray().map { known.getOrElse(it) { -1L } }.filter { it >= 0 }.toLongArray()

/** The letters of [prompt] the voice was never taught, each once: they leave a gap in what it says. */
internal fun untaughtLetters(prompt: String, known: LongArray): String =
    prompt.codePoints().toArray().filter { Character.isLetterOrDigit(it) && known.getOrElse(it) { -1L } < 0 }.distinct()
        .joinToString("") { String(Character.toChars(it)) }

/**
 * Reads aloud with a voice made on the device by a small neural network. While one sentence sounds
 * the next ones are made, so none waits for the one before it. The network is Supertonic's: it
 * guesses how long the sentence takes, then shapes noise into speech of that length, step by step.
 *
 * What it makes is heard as it is, for as long as the network itself says it lasts, and kept the
 * same way in [prepared]. It is always made at one pace. How fast it is read is the player's doing,
 * so another speed is heard at once and nothing that was kept is lost to it.
 *
 * [onWaiting] tells the main thread when the voice falls silent to make more and when it goes on;
 * [soft] whether sharp hissing is to be taken back a little; [hot] whether the device has grown so
 * warm that what nobody waits for is better made later.
 */
internal class NeuralSpeech(
    private val store: NeuralVoiceStore,
    private val pace: VoicePace,
    private val prepared: PreparedSpeech,
    private val soft: () -> Boolean = { false },
    private val hot: () -> Boolean = { false },
    private val onWaiting: (Boolean) -> Unit = {},
) : SpeechEngine {
    override var volume: Float = 1f
        set(value) {
            field = value.coerceIn(0f, 1f)
            runCatching { track?.setVolume(field) }
        }

    /** A sentence to be spoken. */
    private class Entry(val text: String, val onProgress: ((Int) -> Unit)?, val onStart: (() -> Unit)?) {
        val done = CompletableDeferred<Boolean>()
        @Volatile var dropped = false
    }

    private class Style(val ttl: OnnxTensor, val duration: OnnxTensor) : AutoCloseable {
        override fun close() {
            ttl.close()
            duration.close()
        }
    }

    private val worker = SupervisorJob()
    private val scope = CoroutineScope(worker + Dispatchers.Default.limitedParallelism(1))

    /** Held while the networks work or are opened, and while the voice they speak in is changed. */
    private val lane = Mutex()
    private var opening: Deferred<Unit>? = null
    private val networks = mutableListOf<OrtSession>()
    private val main = Handler(Looper.getMainLooper())
    private val waiting = Channel<Entry>(Channel.UNLIMITED)
    private val spoken = Channel<Sound>(16)

    /** Sentences to be made and kept while nobody waits for another, each only as long as it is wanted. */
    private val later = Channel<Pair<String, () -> Boolean>>(Channel.UNLIMITED)

    /** Sentences handed over whose sound is not all made yet, and sounds made but not yet taken up by the player. */
    private val unmade = AtomicInteger()

    /** The last breaths made or heard, at hand without reading them; all that was made is in [prepared]. */
    private val recent: MutableMap<String, ShortArray> = Collections.synchronizedMap(object : LinkedHashMap<String, ShortArray>(32, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ShortArray>) = values.sumOf { it.size } > RECENT_SAMPLES
    })

    /** A breath of [entry]'s speech, ready to be heard; [making] is what it cost, null when it was kept. */
    private class Sound(val entry: Entry, val samples: ShortArray, val start: Int, val length: Int, val last: Boolean, val making: Making?)
    private class Making(val steps: Int, val millis: Long)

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
    private var accelerated = false
    private var threads = 0

    /** Ends the network's run under way, which on a slow device takes seconds, once nobody waits for it. */
    private var running: OrtSession.RunOptions? = null
    private val runs = Any()
    @Volatile private var making: Entry? = null
    @Volatile private var warming = false

    /** The breath somebody waits for, and those being made for later. */
    @Volatile private var needed: String? = null
    @Volatile private var makingLater = emptySet<String>()

    @Volatile private var track: AudioTrack? = null
    private var speed = 1f

    /** Whether nothing is to be heard now, so that whoever asks for a sentence waits for its first sound. */
    @Volatile private var quiet = true
    /** When a sentence was asked for in silence; 0 once it is heard. */
    @Volatile private var askedAt = 0L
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
            // Read faster, the player takes more out of it at a time.
            .setBufferSizeInBytes(maxOf(AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT) * 4, rate * 2))
            .build()
        // The networks open at once and speak a word to themselves, until somebody asks for a real one.
        // What was kept does not wait for them.
        opening = scope.async(Dispatchers.IO) {
            lane.withLock {
                openNetworks()
                warming = true
                wave(WARMING, last = true, steps = VoiceCost.LIVE_STEPS, measured = false) { unmade.get() > 0 }
                warming = false
            }
        }
        scope.launch { make() }
        // On a thread of its own: it is busy for seconds at a time, and what is kept has to be found meanwhile.
        scope.launch(Dispatchers.IO) { makeLater() }
        scope.launch(Dispatchers.IO) { play(checkNotNull(track)) }
        true
    }.await()

    private fun openNetworks() {
        val began = SystemClock.elapsedRealtime()
        pace.openedWith(fast = store.current)
        threads = pace.threads
        accelerated = pace.accelerated
        fun open(fast: Boolean) {
            durationNet = one("duration_predictor")
            textNet = one("text_encoder")
            // The only one XNNPACK may help. The vocoder's matrix products it runs on a single core,
            // which made the whole voice up to twice as slow.
            shapingNet = one("vector_estimator", fast)
            soundNet = one("vocoder")
        }
        try {
            open(accelerated)
        } catch (error: OrtException) {
            if (!accelerated) throw error
            android.util.Log.w(LOG, "XNNPACK is not to be had", error)
            networks.forEach { it.close() }
            networks.clear()
            accelerated = false
            pace.refuseAcceleration()
            open(false)
        }
        android.util.Log.i(LOG, "opened in ${SystemClock.elapsedRealtime() - began} ms, ${if (accelerated) "xnnpack" else "cpu"}, $threads threads, ${if (store.optimized() != null) "optimized" else "original"} model")
    }

    private fun one(name: String, fast: Boolean = false): OrtSession = OrtSession.SessionOptions().use { options ->
        val lean = store.optimized()
        options.setIntraOpNumThreads(threads)
        // Threads without work sleep. Spinning, they kept twice the cores busy for no more speed.
        options.addConfigEntry("session.intra_op.allow_spinning", "0")
        if (fast) options.addXnnpack(mapOf("intra_op_num_threads" to "$threads"))
        if (lean != null) options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.NO_OPT)
        environment.createSession(lean?.resolve("$name.onnx")?.path ?: store.network(name).path, options).also { networks += it }
    }

    /** Goes on without XNNPACK once it has proved slower here. Called between breaths, with [lane] held. */
    private fun leaveAcceleration() {
        if (!accelerated || pace.accelerated) return
        val slower = shapingNet
        shapingNet = one("vector_estimator")
        networks -= slower
        slower.close()
        accelerated = false
        android.util.Log.i(LOG, "XNNPACK is slower here, going on without it")
    }

    override suspend fun selectVoice(locale: Locale, preferred: String): Boolean = scope.async {
        lane.withLock {
            this@NeuralSpeech.locale = locale
            loadStyle(preferred)
        }
        true
    }.await()

    private fun loadStyle(preferred: String) {
        val name = neuralVoice(preferred)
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
        changeSpeed(speed)
        if (quiet && entries.isEmpty()) askedAt = SystemClock.elapsedRealtime()
        val entry = Entry(text, onProgress, onStart)
        entries += entry
        unmade.incrementAndGet()
        if (warming) synchronized(runs) { if (warming) running?.setTerminate(true) }
        waiting.trySend(entry)
        return entry.done
    }

    /** The player draws the speech out or together and leaves its pitch alone; what is sounding follows at once. */
    override fun changeSpeed(speed: Float): Boolean {
        val out = track ?: return false
        if (speed == this.speed) return true
        return try {
            out.playbackParams = PlaybackParams().allowDefaults().setPitch(1f).setSpeed(speed)
            this.speed = speed
            true
        } catch (error: RuntimeException) {
            android.util.Log.w(LOG, "Cannot be read at $speed", error)
            false
        }
    }

    /**
     * Makes [text] and keeps it when nothing else is to be made, unless it is no longer [wanted] by
     * then. A device that makes speech more slowly than it speaks has to use every moment for it.
     */
    fun makeAhead(text: String, wanted: () -> Boolean = { true }) {
        later.trySend(text to wanted)
    }

    private suspend fun makeLater() {
        val queue = ArrayDeque<Pair<String, () -> Boolean>>()
        var failures = 0
        while (true) {
            if (queue.isEmpty()) queue += later.receiveCatching().getOrNull() ?: return
            while (true) queue += later.tryReceive().getOrNull() ?: break
            val (text, wanted) = queue.first()
            // Cut as the reading cuts it, or what is made here is never found there.
            val parts = breaths(text, breathLetters(locale))
            val at = parts.indices.firstOrNull { !has(parts[it], it == parts.lastIndex) }
            if (at == null || !wanted() || failures == 3) {
                queue.removeFirst()
                failures = 0
                continue
            }
            if (hot()) {
                delay(COOLING_MS)
                continue
            }
            opening?.await()
            val last = at == parts.lastIndex
            val key = key(parts[at], last)
            val made = lane.withLock {
                makingLater = setOf(key)
                try {
                    // Given up for a breath somebody waits for, and begun again after it.
                    wave(parts[at], last, VoiceCost.LIVE_STEPS, measured = true) { needed.let { it != null && it != key } }
                        ?.let { mapOf(key to it) }
                } catch (error: OrtException) {
                    // Ended from outside with the sentence before it, or the engine itself gave up.
                    if (++failures == 3) android.util.Log.w("Fumiha", "Could not make speech ahead", error)
                    null
                } finally {
                    makingLater = emptySet()
                }
            }
            if (made == null) while (needed != null) delay(20)
            else keep(made)
        }
    }

    private fun keep(made: Map<String, ShortArray>) {
        for ((key, sound) in made) {
            recent[key] = sound
            prepared.keep(key, sound, rate, draft = true)
        }
    }

    /** Drops every sentence handed over, and ends the network's run if it was made for one of them. */
    private fun letGo(): List<Entry> {
        val cut = synchronized(entries) { entries.toList().also { entries.clear() } }
        for (entry in cut) entry.dropped = true
        if (cut.isNotEmpty()) synchronized(runs) { if (making?.dropped == true) running?.setTerminate(true) }
        return cut
    }

    private fun finish(entry: Entry, whole: Boolean) {
        entries -= entry
        entry.done.complete(whole)
    }

    /** Makes the sentences one after another, in the order they are read. */
    private suspend fun make() {
        for (entry in waiting) {
            try {
                if (entry.dropped) continue
                making = entry
                val parts = breaths(entry.text, breathLetters(locale))
                var offset = 0
                for ((index, part) in parts.withIndex()) {
                    if (entry.dropped) break
                    val last = index == parts.lastIndex
                    var cost: Making? = null
                    val sound = kept(part, last) ?: made(part, last, { cost = it }) { entry.dropped } ?: break
                    offset = entry.text.indexOf(part, offset)
                    if (!entry.dropped) spoken.send(Sound(entry, sound, offset, part.length, last, cost))
                    offset += part.length
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.w("Fumiha", "Could not make speech", error)
                finish(entry, false)
            } finally {
                making = null
                unmade.decrementAndGet()
            }
        }
    }

    private fun key(part: String, last: Boolean) = prepared.key(voiceName, neuralPrompt(part, locale, continuing = !last), last)

    private fun has(part: String, last: Boolean) = key(part, last).let { recent.containsKey(it) || prepared.has(it) || prepared.has(it, draft = true) }

    /** A breath from memory or from what was kept. */
    private fun kept(part: String, last: Boolean) = key(part, last).let { key -> recent[key] ?: prepared.read(key)?.also { recent[key] = it } }

    /** A breath made now, and kept. What is made for later gives way to it, unless it is this very one. */
    private suspend fun made(part: String, last: Boolean, told: (Making) -> Unit, dropped: () -> Boolean): ShortArray? {
        opening?.await()
        val key = key(part, last)
        val asked = SystemClock.elapsedRealtime()
        needed = key
        try {
            synchronized(runs) { makingLater.let { if (it.isNotEmpty() && key !in it) running?.setTerminate(true) } }
            return lane.withLock {
                val began = SystemClock.elapsedRealtime()
                val ready = recent[key]
                (ready ?: wave(part, last, VoiceCost.LIVE_STEPS, measured = true, dropped = dropped)?.also { keep(mapOf(key to it)) }).also {
                    told(Making(VoiceCost.LIVE_STEPS, SystemClock.elapsedRealtime() - if (ready != null) asked else began))
                }
            }
        } finally {
            needed = null
        }
    }

    /**
     * Makes [texts] ahead of their reading, in as many steps as [VoicePace.preparingSteps] tells. [onMade]
     * hears how many letters are made, step by step, without those kept before; the caller's job ends
     * it between steps.
     */
    suspend fun prepareAll(texts: List<String>, onMade: (Float) -> Unit) {
        val caller = currentCoroutineContext()
        opening?.await()
        // The same for the whole chapter, once the speed is known, so that the voice does not change within it.
        var chosen = pace.preparingSteps
        var made = 0f
        for (text in texts) {
            val parts = breaths(text, breathLetters(locale))
            for ((at, part) in parts.withIndex()) {
                caller.ensureActive()
                while (hot()) delay(COOLING_MS)
                val steps = chosen ?: pace.preparingSteps?.also { chosen = it } ?: VoiceCost.LIVE_STEPS
                val draft = steps < VoiceCost.FULL_STEPS
                scope.async {
                    val last = at == parts.lastIndex
                    val key = key(part, last)
                    if (!prepared.has(key) && !(draft && prepared.has(key, draft = true))) {
                        val before = made
                        lane.withLock { wave(part, last, steps, measured = true, { onMade(before + part.length * it) }) { !caller.isActive } }
                            ?.let { prepared.write(key, it, rate, draft) }
                        made += part.length
                        onMade(made)
                    }
                }.await()
            }
        }
    }

    /**
     * One breath as the networks make it, exactly as long as they say it lasts. Its first and last
     * few thousandths of a second rise from silence and fall back to it, so that no edge is heard.
     * What it cost is told to [pace] when it is [measured], and [onStep] how much of it is done.
     */
    private fun wave(text: String, last: Boolean, steps: Int, measured: Boolean, onStep: (Float) -> Unit = {}, dropped: () -> Boolean): ShortArray? {
        leaveAcceleration()
        val voice = checkNotNull(style)
        val prompt = neuralPrompt(text, locale, continuing = !last)
        val ids = neuralLetters(prompt, letters)
        untaughtLetters(prompt, letters).takeIf { it.isNotEmpty() }?.let { android.util.Log.w("Fumiha", "The voice cannot say: $it") }
        if (ids.isEmpty()) return ShortArray(0)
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
            val seconds = (length[0] as OnnxTensor).floatBuffer.get(0) / NATURAL_PACE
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
                    onStep((step + 1f) / (steps + 1))
                }
                val shaped = System.nanoTime()
                if (dropped()) return null
                return soundNet.run(mapOf("latent" to latent), run).use { result ->
                    val wave = (result[0] as OnnxTensor).floatBuffer
                    val count = minOf(samples, wave.remaining())
                    val pcm = ShortArray(count)
                    for (i in 0 until count) pcm[i] = (wave.get().coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
                    // A word is too short to judge by.
                    if (measured && seconds >= 1f) {
                        val step = (shaped - shaping) / 1e9f / steps / seconds
                        pace.record(VoiceCost((System.nanoTime() - began) / 1e9f / seconds - steps * step, step), accelerated)
                    }
                    softenEdges(pcm, rate)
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

    private data class Cue(val entry: Entry, val frame: Int, val offset: Int?, val first: (() -> Unit)? = null)

    /** Keep writing the next sentence while the speaker drains the previous one. Only the
     * callbacks wait for the playback head, which counts the speech and not the time it is given. */
    private suspend fun play(out: AudioTrack) {
        val cues = Channel<Cue>(Channel.UNLIMITED)
        scope.launch(Dispatchers.IO) {
            for ((entry, frame, offset, first) in cues) {
                while (!entry.dropped) {
                    val remaining = frame - out.playbackHeadPosition
                    if (remaining <= 0) break
                    delay((remaining * 1000L / rate).coerceIn(8L, 50L))
                }
                if (entry.dropped) continue
                first?.invoke()
                if (offset == null) finish(entry, true)
                else main.post {
                    if (!entry.dropped) {
                        if (offset == 0) entry.onStart?.invoke() else entry.onProgress?.invoke(offset)
                    }
                }
            }
        }
        var written = 0
        var count = 0
        var underruns = 0
        // Nothing sounds yet, which whoever started the reading knows.
        var told = true
        fun tell(waits: Boolean) {
            if (told == waits) return
            told = waits
            main.post { onWaiting(waits) }
        }
        fun dry() = out.playState != AudioTrack.PLAYSTATE_PLAYING || written - out.playbackHeadPosition < rate / 20
        while (true) {
            var piece = spoken.tryReceive().getOrNull()
            while (piece == null) {
                if (unmade.get() > 0) {
                    // While sentences are being made the silence is watched for.
                    if (!quiet && dry()) {
                        quiet = true
                        if (out.playState == AudioTrack.PLAYSTATE_PLAYING) underruns++
                    }
                    if (quiet) tell(true)
                    delay(20)
                    piece = spoken.tryReceive().getOrNull()
                } else {
                    // With none there is nothing to watch; what is asked for next may still follow without a gap.
                    piece = kotlinx.coroutines.withTimeoutOrNull(200) { spoken.receive() }
                    if (piece == null && dry()) {
                        quiet = true
                        piece = spoken.receiveCatching().getOrNull() ?: return
                    }
                }
            }
            val entry = piece.entry
            if (entry.dropped) continue
            quiet = false
            tell(false)
            synchronized(out) {
                if (!entry.dropped && out.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    written = 0
                    out.flush()
                    out.play()
                }
            }
            count++
            val samples = if (soft()) softened(piece.samples, rate) else piece.samples
            val asked = askedAt
            askedAt = 0L
            val line = piece.line(count, underruns)
            // Place progress cues on the actual audio clock, between the first and the last word.
            cues.send(Cue(entry, written, piece.start) {
                android.util.Log.i(LOG, line + if (asked > 0) ", first sound after ${SystemClock.elapsedRealtime() - asked} ms" else "")
            })
            if (entry.onProgress != null) {
                val heard = speechWithin(samples, rate)
                // A script without spaces still needs progress within a long sentence.
                var previous = 0
                for (i in 1 until piece.length) {
                    val offset = piece.start + i
                    if (entry.text[offset - 1].isWhitespace() || i - previous >= 12 || i == piece.length - 1) {
                        previous = i
                        cues.send(Cue(entry, written + heard.first + (heard.count().toLong() * i / piece.length).toInt(), offset))
                    }
                }
            }
            written += write(out, entry, samples)
            if (piece.last) written += write(out, entry, ShortArray((rate * PAUSE_SECONDS).toInt()))
            if (piece.last && !entry.dropped) cues.send(Cue(entry, written, null))
        }
    }

    private fun write(out: AudioTrack, entry: Entry, samples: ShortArray): Int {
        var at = 0
        while (at < samples.size && !entry.dropped) {
            val count = out.write(samples, at, minOf(BLOCK, samples.size - at))
            if (count <= 0) {
                entry.dropped = true
                finish(entry, false)
                break
            }
            at += count
        }
        return at
    }

    /** What is told of a breath when it begins to sound; never its words. */
    private fun Sound.line(number: Int, underruns: Int): String {
        val seconds = samples.size / rate.toFloat()
        val cost = making?.let { "steps ${it.steps}, made in ${it.millis} ms, rtf ${"%.2f".format(Locale.ROOT, it.millis / 1000f / seconds.coerceAtLeast(.01f))}" } ?: "kept"
        return "part $number: letters $length, sound ${"%.2f".format(Locale.ROOT, seconds)} s, $cost, speed ${(speed * 100).roundToInt() / 100f}, underruns $underruns"
    }

    override fun interrupt() {
        val cut = letGo()
        track?.let { out ->
            synchronized(out) {
                if (out.state == AudioTrack.STATE_INITIALIZED) {
                    out.pause()
                    out.flush()
                }
            }
        }
        quiet = true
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
            val used = networks.isNotEmpty()
            networks.forEach { it.close() }
            // Nobody waits now: the next opening is spared the work of simplifying the networks.
            if (used) store.optimize(environment)
        }
    }

    private companion object {
        const val LOG = "FumihaSpeech"

        /** A minute and a half of sound. */
        const val RECENT_SAMPLES = 4_000_000
        const val BLOCK = 2_048

        /** How long a device that has grown hot is left alone before it is asked again. */
        const val COOLING_MS = 5_000L

        /** Added after a sentence. The voice itself leaves nearly a second silent between two. */
        const val PAUSE_SECONDS = 0.1f

        /** The pace its makers let the voice speak at; the reader's speed counts from there. */
        const val NATURAL_PACE = 1.05f

        const val WARMING = "1, 2, 3."
    }
}

/** Lets [sound] rise from silence and fall back to it within eight thousandths of a second. */
internal fun softenEdges(sound: ShortArray, rate: Int): ShortArray {
    val edge = minOf(rate * 8 / 1000, sound.size / 2)
    for (i in 0 until edge) {
        val part = i / edge.toFloat()
        sound[i] = (sound[i] * part).toInt().toShort()
        sound[sound.size - 1 - i] = (sound[sound.size - 1 - i] * part).toInt().toShort()
    }
    return sound
}

/** The part of [sound] in which something is said, to tell when; the sound itself is never cut by it. */
internal fun speechWithin(sound: ShortArray, rate: Int): IntRange {
    val step = rate / 100
    val levels = FloatArray(sound.size / step) { at ->
        var sum = 0.0
        for (i in at * step until (at + 1) * step) sum += sound[i].toDouble() * sound[i]
        kotlin.math.sqrt(sum / step).toFloat()
    }
    val silence = (levels.maxOrNull() ?: 0f) * .015f
    val first = levels.indexOfFirst { it > silence }
    if (first < 0) return sound.indices
    return first * step until (levels.indexOfLast { it > silence } + 1) * step
}
