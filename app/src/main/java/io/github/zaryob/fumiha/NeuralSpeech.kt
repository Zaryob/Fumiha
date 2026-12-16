package io.github.zaryob.fumiha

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

/** How many letters of [texts] are still to be made in full quality; the rest was prepared before. */
internal fun PreparedSpeech.lettersLeft(texts: List<String>, preferred: String, locale: Locale): Int = texts.sumOf { text ->
    val parts = breaths(text)
    parts.withIndex().sumOf { (index, part) ->
        val last = index == parts.lastIndex
        if (has(key(neuralVoice(preferred), neuralPrompt(part, locale, continuing = !last), last))) 0 else part.length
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
    if (plain.isEmpty()) return ""
    if (continuing && plain.last().isLetterOrDigit()) plain += ","
    if (plain.last() !in ".!?;:,'\")}…。」』】〉》") plain += "."
    val language = locale.language.let { if (it in neuralLanguages) it else "na" }
    return "<$language>$plain</$language>"
}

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
 * [soft] whether sharp hissing is to be taken back a little; [behind] whether the device makes
 * speech so slowly that short sentences are made together.
 */
internal class NeuralSpeech(
    private val store: NeuralVoiceStore,
    private val pace: VoicePace,
    private val prepared: PreparedSpeech,
    private val soft: () -> Boolean = { false },
    private val behind: () -> Boolean = { pace.behind },
    private val onWaiting: (Boolean) -> Unit = {},
) : SpeechEngine {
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
    private val lying = AtomicInteger()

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

    /** How many sentences are made in one go: fewer once they were not told apart, with a voice that hardly rests between them. */
    @Volatile private var most = MOST_TOGETHER

    /** Sentences that could not be told apart once they were spoken together, and are made alone. */
    private val apart: MutableSet<String> = Collections.synchronizedSet(HashSet())
    @Volatile private var track: AudioTrack? = null
    private var speed = 1f

    /** Whether nothing is to be heard now, so that whoever asks for a sentence waits for its first sound. */
    @Volatile private var quiet = true
    /** When a sentence was asked for in silence; 0 once it is heard. */
    @Volatile private var askedAt = 0L

    /** When all that was made so far will have been heard, as the clock goes. */
    @Volatile private var heardBy = 0L

    /**
     * How long the next sentence's first breath may be: short when somebody waits in silence, and
     * otherwise as long as can be made before what was made ahead of it has been heard; 0 for any.
     */
    private fun firstLetters(): Int {
        if (quiet && lying.get() == 0) return URGENT_LETTERS
        val ratio = pace.cost?.ratio ?: return 0
        val ahead = (heardBy - SystemClock.elapsedRealtime()).coerceAtLeast(0L) / 1000f
        return (ahead * speed * ratio * LETTERS_PER_SECOND * .7f).toInt().coerceIn(GROWN_LETTERS, 10_000)
    }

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
        threads = pace.threads
        accelerated = pace.accelerated
        val lean = store.optimized()
        fun open(fast: Boolean) = OrtSession.SessionOptions().use { options ->
            options.setIntraOpNumThreads(threads)
            // Threads without work sleep. Spinning, they kept twice the cores busy for no more speed.
            options.addConfigEntry("session.intra_op.allow_spinning", "0")
            if (fast) options.addXnnpack(mapOf("intra_op_num_threads" to "$threads"))
            if (lean != null) options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.NO_OPT)
            fun one(name: String) = environment.createSession(lean?.resolve("$name.onnx")?.path ?: store.file("onnx/$name.onnx").path, options).also { networks += it }
            durationNet = one("duration_predictor")
            textNet = one("text_encoder")
            shapingNet = one("vector_estimator")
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
        android.util.Log.i(LOG, "opened in ${SystemClock.elapsedRealtime() - began} ms, ${if (accelerated) "xnnpack" else "cpu"}, $threads threads, ${if (lean != null) "optimized" else "original"} model")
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
            val parts = partsOf(text, first = 0)
            val at = parts.indices.firstOrNull { !has(parts[it], it == parts.lastIndex) }
            if (at == null || !wanted() || failures == 3) {
                queue.removeFirst()
                failures = 0
                continue
            }
            opening?.await()
            val last = at == parts.lastIndex
            val group = if (parts.size > 1) listOf(parts[at])
                else together(text, queue.asSequence().drop(1).takeWhile { it.second() }.map { it.first }, TOGETHER_AHEAD) { has(it, last = true) }
            val keys = group.mapTo(HashSet()) { key(it, last) }
            val made = lane.withLock {
                makingLater = keys
                try {
                    // Given up for a breath somebody waits for, and begun again after it.
                    waves(group, last, VoiceCost.LIVE_STEPS) { needed.let { it != null && it !in keys } }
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

    /**
     * [first] and as many of the sentences [after] it as are made in one go with it. Every run of the
     * networks costs the same second or so however little is said, so that on a device that cannot
     * keep up a talk in short sentences is what it falls behind with most.
     */
    private fun together(first: String, after: Sequence<String>, letters: Int, kept: (String) -> Boolean): List<String> {
        fun fits(text: String) = text.trimEnd().lastOrNull().let { it != null && it in SENTENCE_ENDS } && key(text, last = true) !in apart
        if (!behind() || !fits(first)) return listOf(first)
        var left = letters - first.length
        return listOf(first) + after.take(most - 1).takeWhile { text ->
            left -= text.length
            left >= 0 && fits(text) && !kept(text) && breaths(text).size == 1
        }
    }

    /**
     * The breaths [texts], by the keys they are kept by, spoken in one go and parted again where the
     * voice falls silent between them. Where such a place is not certain, those before it are all
     * that is made, and when there are none, the first one alone.
     */
    private fun waves(texts: List<String>, last: Boolean, steps: Int, dropped: () -> Boolean): Map<String, ShortArray>? {
        if (texts.size > 1) {
            val whole = wave(texts.joinToString(" ") { it.trim() }, last = true, steps, measured = true, dropped) ?: return null
            val cuts = sentenceCuts(whole, rate, texts.map { text -> text.count(Char::isLetterOrDigit) + 2 })
            android.util.Log.i(LOG, "made ${texts.size} sentences together, told ${if (cuts.size == texts.size - 1) "all" else "${cuts.size}"} apart")
            most = if (cuts.size == texts.size - 1) minOf(most + 1, MOST_TOGETHER) else maxOf(2, most / 2)
            if (cuts.isNotEmpty()) {
                val edges = if (cuts.size == texts.size - 1) listOf(0) + cuts + whole.size else listOf(0) + cuts
                return edges.zipWithNext().withIndex().associate { (index, edge) ->
                    key(texts[index], last = true) to softenEdges(whole.copyOfRange(edge.first, edge.second), rate)
                }
            }
            apart += key(texts[0], last = true)
        }
        return mapOf(key(texts[0], last) to (wave(texts[0], last, steps, measured = true, dropped) ?: return null))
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
                val parts = partsOf(entry.text, firstLetters())
                var offset = 0
                for ((index, part) in parts.withIndex()) {
                    if (entry.dropped) break
                    val last = index == parts.lastIndex
                    var cost: Making? = null
                    val sound = kept(part, last) ?: run {
                        // The very first sentence is waited for in silence and made alone, to be heard sooner.
                        val group = if (parts.size > 1 || askedAt > 0) listOf(part)
                            else together(part, followers(entry), TOGETHER_LIVE) { has(it, last = true) }
                        made(group, last, { cost = it }) { entry.dropped }
                    } ?: break
                    offset = entry.text.indexOf(part, offset)
                    if (!entry.dropped) {
                        lying.incrementAndGet()
                        spoken.send(Sound(entry, sound, offset, part.length, last, cost))
                        val now = SystemClock.elapsedRealtime()
                        val lasts = (sound.size.toFloat() / rate + if (last) PAUSE_SECONDS else 0f) / speed
                        heardBy = maxOf(heardBy, now) + (lasts * 1000).toLong()
                    }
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

    /** The sentences handed over after [entry]. */
    private fun followers(entry: Entry) = synchronized(entries) { entries.toList() }.asSequence()
        .dropWhile { it !== entry }.drop(1).takeWhile { !it.dropped }.map { it.text }

    /**
     * The breaths [text] is spoken in. One asked for in silence, when [urgent], begins with a short
     * one so that it is soon heard, and the rest in breaths that are each made while the one before
     * sounds; so does one that would not be ready before what sounds now ends, its first breath no
     * longer than [first] letters. As it was kept once it is taken again, however it was cut.
     */
    private fun partsOf(text: String, first: Int): List<String> {
        val whole = breaths(text)
        // With some room to spare: the measure is an average, and a breath of few words costs more.
        val quick = breaths(text, growth = (pace.cost?.ratio ?: 0f) * .7f, first = first.takeIf { it > 0 } ?: URGENT_LETTERS)
        if (quick == whole) return whole
        fun at(parts: List<String>) = parts.withIndex().all { (index, part) -> has(part, index == parts.lastIndex) }
        return if (at(whole)) whole else if (first > 0 || at(quick)) quick else whole
    }

    private fun key(part: String, last: Boolean) = prepared.key(voiceName, neuralPrompt(part, locale, continuing = !last), last)

    private fun has(part: String, last: Boolean) = key(part, last).let { recent.containsKey(it) || prepared.has(it) || prepared.has(it, draft = true) }

    /** A breath from memory or from what was kept. */
    private fun kept(part: String, last: Boolean) = key(part, last).let { key -> recent[key] ?: prepared.read(key)?.also { recent[key] = it } }

    /**
     * The first breath of [group], made now with the others and kept. What is made for later gives
     * way to it, unless this very one is among it.
     */
    private suspend fun made(group: List<String>, last: Boolean, told: (Making) -> Unit, dropped: () -> Boolean): ShortArray? {
        opening?.await()
        val key = key(group[0], last)
        val asked = SystemClock.elapsedRealtime()
        needed = key
        try {
            synchronized(runs) { makingLater.let { if (it.isNotEmpty() && key !in it) running?.setTerminate(true) } }
            return lane.withLock {
                val began = SystemClock.elapsedRealtime()
                val ready = recent[key]
                (ready ?: waves(group, last, VoiceCost.LIVE_STEPS, dropped)?.also(::keep)?.get(key)).also {
                    told(Making(VoiceCost.LIVE_STEPS, SystemClock.elapsedRealtime() - if (ready != null) asked else began))
                }
            }
        } finally {
            needed = null
        }
    }

    /**
     * Makes [texts] ahead of their reading, in as many steps as make the voice better. [onMade] hears
     * how many are done; the caller's job ends it between steps.
     */
    suspend fun prepareAll(texts: List<String>, onMade: (Int) -> Unit) {
        val caller = currentCoroutineContext()
        opening?.await()
        for ((index, text) in texts.withIndex()) {
            val parts = breaths(text)
            for ((at, part) in parts.withIndex()) {
                caller.ensureActive()
                scope.async {
                    val last = at == parts.lastIndex
                    val key = key(part, last)
                    if (!prepared.has(key)) {
                        val group = if (parts.size > 1) listOf(part)
                            else together(part, texts.asSequence().drop(index + 1), TOGETHER_AHEAD) { prepared.has(key(it, last = true)) }
                        lane.withLock { waves(group, last, VoiceCost.FULL_STEPS) { !caller.isActive } }?.forEach { (key, sound) -> prepared.write(key, sound, rate) }
                    }
                }.await()
            }
            onMade(index + 1)
        }
    }

    /**
     * One breath as the networks make it, exactly as long as they say it lasts. Its first and last
     * few thousandths of a second rise from silence and fall back to it, so that no edge is heard.
     * What it cost is told to [pace] when it is [measured].
     */
    private fun wave(text: String, last: Boolean, steps: Int, measured: Boolean, dropped: () -> Boolean): ShortArray? {
        val voice = checkNotNull(style)
        val ids = neuralPrompt(text, locale, continuing = !last).codePoints().toArray()
            .map { letters.getOrElse(it) { -1L } }.filter { it >= 0 }.toLongArray()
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
            lying.decrementAndGet()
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
        heardBy = 0L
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

        /** Added after a sentence. The voice itself leaves nearly a second silent between two. */
        const val PAUSE_SECONDS = 0.1f

        /** How many letters the voice says in a second, on the whole, at its own pace. */
        const val LETTERS_PER_SECOND = 13f

        /** The pace its makers let the voice speak at; the reader's speed counts from there. */
        const val NATURAL_PACE = 1.05f

        const val WARMING = "1, 2, 3."

        /** Letters made in one go, while the sentences are waited for and while they are not. */
        const val TOGETHER_LIVE = 120
        const val TOGETHER_AHEAD = 200
        const val MOST_TOGETHER = 8
        const val SENTENCE_ENDS = ".!?…\"'”’»)。！？」』"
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

/**
 * Where sentences of so many [letters], spoken in one go, are parted: in the middle of the silences
 * between them. A voice also rests within a sentence, so those silences are taken that leave every
 * sentence the time its letters need, the silences themselves left out. Fewer places are told when
 * one is not found, as what follows it is not certain either.
 */
internal fun sentenceCuts(sound: ShortArray, rate: Int, letters: List<Int>): List<Int> {
    val step = rate / 100
    val levels = FloatArray(sound.size / step) { at ->
        var sum = 0.0
        for (i in at * step until (at + 1) * step) sum += sound[i].toDouble() * sound[i]
        kotlin.math.sqrt(sum / step).toFloat()
    }
    val silence = (levels.maxOrNull() ?: 0f) * .04f
    val first = levels.indexOfFirst { it > silence }
    val end = levels.indexOfLast { it > silence } + 1
    if (first < 0) return emptyList()
    class Gap(val from: Int, val to: Int, val said: Int) {
        val length get() = minOf(to - from, 40)
    }
    val gaps = ArrayList<Gap>()
    var said = 0
    var at = first
    while (at < end) {
        var to = at
        while (to < end && levels[to] <= silence) to++
        if (to - at >= CUT_SILENCE) gaps += Gap(at, to, said) else said += maxOf(to - at, 1)
        at = maxOf(to, at + 1)
    }
    val pace = said / letters.sum().coerceAtLeast(1).toFloat()
    val needed = minOf(letters.size - 1, gaps.size)
    // How badly the first sentences fit when the last of them ends at a silence, and where the one before it ends.
    fun off(sentence: Int, from: Int, to: Int) = kotlin.math.abs(to - from - letters[sentence] * pace)
    var fits = FloatArray(gaps.size) { off(0, 0, gaps[it].said) - gaps[it].length }
    val backs = ArrayList<IntArray>()
    for (sentence in 1 until needed) {
        val back = IntArray(gaps.size) { -1 }
        fits = FloatArray(gaps.size) { end ->
            var best = Float.MAX_VALUE
            for (start in sentence - 1 until end) {
                val fit = fits[start] + off(sentence, gaps[start].said, gaps[end].said) - gaps[end].length
                if (fit < best) {
                    best = fit
                    back[end] = start
                }
            }
            best
        }
        backs += back
    }
    val whole = needed == letters.size - 1
    var place = (needed - 1 until gaps.size).filter { it >= 0 }.minByOrNull { fits[it] + if (whole) off(needed, gaps[it].said, said) else 0f } ?: return emptyList()
    val taken = ArrayDeque(listOf(place))
    for (back in backs.asReversed()) {
        place = back[place]
        taken.addFirst(place)
    }
    val ends = taken.map { gaps[it].said } + if (whole) listOf(said) else emptyList()
    val certain = ends.indices.firstOrNull { off(it, if (it == 0) 0 else ends[it - 1], ends[it]) > maxOf(CUT_REACH, letters[it] * pace * .4f) } ?: needed
    return taken.take(minOf(certain, needed)).map { (gaps[it].from + gaps[it].to) / 2 * step }
}

/** In hundredths of a second: the shortest silence between two sentences, and how much longer or shorter than its letters a sentence may be. */
private const val CUT_SILENCE = 15
private const val CUT_REACH = 45f
