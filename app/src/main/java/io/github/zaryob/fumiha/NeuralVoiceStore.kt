package io.github.zaryob.fumiha

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.os.Build
import android.util.Log
import androidx.core.content.edit
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The files of the natural voice, Supertonic 3 by Supertone (OpenRAIL-M licence). They are fetched
 * once, when the reader asks for them, and each is checked before it is used. Most come from the
 * publisher's own page at one fixed revision; the two heavy networks come from Fumiha's own
 * release, changed to run on all of a phone's cores (see [FAST_SOURCE]). After that the voice
 * needs no network: no text ever leaves the device.
 */
internal class NeuralVoiceStore(context: Context) {
    private val root = File(context.noBackupFilesDir, "voices/supertonic-3")

    private class Part(val path: String, val size: Long, val sha256: String? = null, val url: String = "$SOURCE/$path")

    private val parts = listOf(
        Part("onnx/tts.json", 8_253, "42078d3aef1cd43ab43021f3c54f47d2d75ceb4e75f627f118890128b06a0d09"),
        Part("onnx/unicode_indexer.json", 277_676, "9bf7346e43883a81f8645c81224f786d43c5b57f3641f6e7671a7d6c493cb24f"),
        Part("onnx/duration_predictor.onnx", 3_700_147, "c3eb91414d5ff8a7a239b7fe9e34e7e2bf8a8140d8375ffb14718b1c639325db"),
        Part("onnx/text_encoder.onnx", 36_416_150, "c7befd5ea8c3119769e8a6c1486c4edc6a3bc8365c67621c881bbb774b9902ff"),
        Part(FAST_SHAPING, 80_465_688, "c24ace658cc41b088d05b98b422b89837e78a1e3513b6369218421c5ed8f9533", "$FAST_SOURCE/vector_estimator.int8.onnx"),
        Part(FAST_SOUND, 101_430_711, "ca48c1389aec91bfb2dfe5e320f27bac19521c2760ceed8e6d0a5e4088f25f9d", "$FAST_SOURCE/vocoder.matmul.onnx"),
        Part("voice_styles/F1.json", 292_046, "bbdec6ee00231c2c742ad05483df5334cab3b52fda3ba38e6a07059c4563dbc2"),
        Part("voice_styles/F2.json", 292_423, "7c722c6a72707b1a77f035d67f0d1351ba187738e06f7683e8c72b1df3477fc6"),
        Part("voice_styles/F3.json", 290_794, "12f6ef2573baa2defa1128069cb59f203e3ab67c92af77b42df8a0e3a2f7c6ab"),
        Part("voice_styles/F4.json", 291_808, "c2fa764c1225a76dfc3e2c73e8aa4f70d9ee48793860eb34c295fff01c2e032b"),
        Part("voice_styles/F5.json", 291_479, "45966e73316415626cf41a7d1c6f3b4c70dbc1ba2bee5c1978ef0ce33244fc8d"),
        Part("voice_styles/M1.json", 291_748, "e35604687f5d23694b8e91593a93eec0e4eca6c0b02bb8ed69139ab2ea6b0a5b"),
        Part("voice_styles/M2.json", 292_055, "b76cbf62bac707c710cf0ae5aba5e31eea1a6339a9734bfae33ab98499534a50"),
        Part("voice_styles/M3.json", 290_198, "ea1ac35ccb91b0d7ecad533a2fbd0eec10c91513d8951e3b25fbba99954e159b"),
        Part("voice_styles/M4.json", 291_522, "ca8eefad4fcd989c9379032ff3e50738adc547eeb5e221b82593a6d7b3bac303"),
        Part("voice_styles/M5.json", 291_469, "dd22b92740314321f8ae11c5e87f8dd60d060f15dd3a632b5adf77f471f77af2"),
    )
    /** The networks as the publisher made them, which versions before 0.3.4 fetched; kept until the fast ones are here. */
    private val earlier = listOf(
        Part("onnx/vector_estimator.onnx", 256_534_781),
        Part("onnx/vocoder.onnx", 101_424_195),
    )
    val downloadBytes = parts.sumOf { it.size }

    fun file(path: String) = File(root, path)

    /** A file only takes its name once it is whole and checked, so being there is enough. */
    private fun whole(part: Part) = file(part.path).length() == part.size

    /** Everything this version fetches is here. */
    val current: Boolean get() = supported && parts.all(::whole)

    /** The voice can speak: with the fast networks, or still with the publisher's own. */
    val installed: Boolean get() = current ||
        supported && parts.filter { it.path !in fast }.all(::whole) && earlier.all(::whole)

    /** The file of one of the four networks, the fast one once it is here. */
    fun network(name: String): File {
        val faster = when (name) {
            "vector_estimator" -> FAST_SHAPING
            "vocoder" -> FAST_SOUND
            else -> return file("onnx/$name.onnx")
        }
        return file(faster).takeIf { it.length() > 0 } ?: file("onnx/$name.onnx")
    }

    /** How much of it is on the device, with what a broken download left behind. */
    val arrivedBytes: Long get() = parts.sumOf { part ->
        file(part.path).length().takeIf { it == part.size } ?: File(file(part.path).path + ".part").length().coerceAtMost(part.size)
    }

    /** Fetches what is missing, going on from where a broken download stopped. */
    suspend fun download(onProgress: (bytes: Long) -> Unit) = withContext(Dispatchers.IO) {
        var done = 0L
        var told = -downloadBytes
        fun tell(extra: Long) {
            // E Ink: a number that changes every few seconds, not every block.
            if (done + extra >= told + downloadBytes / 50 || done + extra == downloadBytes) { told = done + extra; onProgress(told) }
        }
        for (part in parts) {
            val target = file(part.path)
            if (target.length() != part.size) fetch(part, target, ::tell)
            done += part.size
            tell(0)
        }
        // What an earlier version fetched in their place is not needed any more.
        if (current) earlier.forEach { file(it.path).delete() }
    }

    private suspend fun fetch(part: Part, target: File, tell: (Long) -> Unit) {
        target.parentFile?.mkdirs()
        val partial = File(target.path + ".part")
        if (partial.length() >= part.size) partial.delete()
        val from = partial.length()
        val connection = URL(part.url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 20_000
            connection.readTimeout = 30_000
            if (from > 0) connection.setRequestProperty("Range", "bytes=$from-")
            val resumed = connection.responseCode == HttpURLConnection.HTTP_PARTIAL
            if (!resumed && connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
            var written = if (resumed) from else 0L
            connection.inputStream.use { input ->
                java.io.FileOutputStream(partial, resumed).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        written += read
                        if (written > part.size) throw IOException("${part.path} is longer than expected")
                        output.write(buffer, 0, read)
                        tell(written)
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
        if (partial.length() != part.size || part.sha256 != null && digest(partial) != part.sha256) {
            partial.delete()
            throw IOException("${part.path} did not arrive whole")
        }
        if (!partial.renameTo(target)) throw IOException("Could not keep ${part.path}")
    }

    private fun digest(file: File): String {
        val sha = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                sha.update(buffer, 0, read)
            }
        }
        return sha.digest().joinToString("") { "%02x".format(it) }
    }

    fun remove() {
        root.deleteRecursively()
    }

    /** Simplified apart for the fast networks and the publisher's, which an earlier version fetched. */
    private val simplified get() = File(root, "optimized-$ENGINE" + if (current) "-fast" else "")

    /** What the voice takes up, with the networks as they were simplified for this device. */
    val keptBytes: Long get() = arrivedBytes + earlier.sumOf { file(it.path).length() } +
        simplified.walkBottomUp().filter(File::isFile).sumOf(File::length)

    /** The folder of the simplified networks, which open in half the time; null while there are none. */
    fun optimized(): File? = simplified.takeIf { folder -> networks.all { File(folder, "$it.onnx").length() > 0 } }

    /**
     * Simplifies the networks and keeps the result, once for each version of the engine. It takes as
     * much room again as the networks themselves, so it is left alone where room is short.
     */
    @Synchronized
    fun optimize(environment: OrtEnvironment) {
        if (!installed || optimized() != null || root.usableSpace < NEEDED) return
        try {
            root.listFiles { file -> file.name.startsWith("optimized-") && file != simplified }?.forEach(File::deleteRecursively)
            simplified.mkdirs()
            for (name in networks) {
                val partial = File(simplified, "$name.part")
                OrtSession.SessionOptions().use { options ->
                    options.setIntraOpNumThreads(1)
                    options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.EXTENDED_OPT)
                    options.setOptimizedModelFilePath(partial.path)
                    environment.createSession(network(name).path, options).close()
                }
                if (!partial.renameTo(File(simplified, "$name.onnx"))) throw IOException("Could not keep $name")
            }
        } catch (error: Exception) {
            android.util.Log.w("Fumiha", "The voice's networks could not be simplified", error)
            simplified.deleteRecursively()
        }
    }

    companion object {
        private val networks = listOf("duration_predictor", "text_encoder", "vector_estimator", "vocoder")

        /**
         * The two heaviest networks, from Fumiha's own release: their 1×1 convolutions are matrix
         * products there, which ONNX Runtime spreads over every core, and the vector estimator's are
         * in 8 bits. A phone made a second of speech in 1.85 s with the publisher's and in 0.6 s with
         * these. How they were made is told in the release, with the script that made them.
         */
        private const val FAST_SOURCE = "https://github.com/Zaryob/Fumiha/releases/download/voice-supertonic3-1"
        private const val FAST_SHAPING = "onnx/vector_estimator.int8.onnx"
        private const val FAST_SOUND = "onnx/vocoder.matmul.onnx"
        private val fast = setOf(FAST_SHAPING, FAST_SOUND)

        /** The version of ONNX Runtime; what one simplified is not for another. */
        private const val ENGINE = "1.32.0"
        private const val NEEDED = 1_500_000_000L

        /** The engine is packed for 64-bit ARM alone, which every tablet that can run it in time has. */
        val supported: Boolean get() = "arm64-v8a" in Build.SUPPORTED_ABIS
        private const val SOURCE = "https://huggingface.co/Supertone/supertonic-3/resolve/3cadd1ee6394adea1bd021217a0e650ede09a323"
    }
}

/** Where the fetching of the natural voice stands: [bytes] here while it runs, null while it does not. */
internal data class VoiceFetch(
    val bytes: Long? = null, val failed: Boolean = false, val finished: Boolean = false,
    /** What is fetched is the faster networks for a voice already here. */
    val faster: Boolean = false,
)

/**
 * Fetches the natural voice for the whole app, not for the page it was asked on: closing that page
 * or the book leaves it running. One that was cut off with the app goes on when the app is opened
 * again, until it is whole or the reader stops it.
 */
internal object VoiceDownload {
    val now = MutableStateFlow(VoiceFetch())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    fun start(store: NeuralVoiceStore, preferences: SharedPreferences) {
        if (job?.isActive == true || !NeuralVoiceStore.supported || store.installed) return
        preferences.edit { putBoolean(WANTED, true) }
        now.value = VoiceFetch(bytes = store.arrivedBytes)
        val before = job
        job = scope.launch {
            // One just stopped may still be writing its last block to the same file.
            before?.join()
            var broken = 0
            while (true) {
                try {
                    store.download { bytes -> now.update { if (it.bytes == null) it else it.copy(bytes = bytes) } }
                    // Whoever fetched it wants to be read to by it.
                    preferences.edit { remove(WANTED).putString(SPEECH_VOICE, NEURAL_VOICE + neuralVoices.first()) }
                    now.value = VoiceFetch(finished = true)
                    return@launch
                } catch (error: IOException) {
                    Log.w("Fumiha", "The natural voice's download broke off", error)
                    val wait = RETRY_SECONDS.getOrNull(broken++)
                    if (wait == null) {
                        now.value = VoiceFetch(failed = true)
                        return@launch
                    }
                    delay(wait * 1_000L)
                }
            }
        }
    }

    /** Goes on with a download the app was closed on. */
    fun resume(store: NeuralVoiceStore, preferences: SharedPreferences) {
        if (preferences.getBoolean(WANTED, false)) start(store, preferences)
    }

    /**
     * Fetches the fast networks for a voice an earlier version fetched: the voice speaks with the
     * old ones meanwhile, and the one chosen stays chosen. Unless the reader [asked] for them, it
     * starts only over a network not paid for by the megabyte; on another one the reader is told
     * what it would cost and decides. It shows how far it is, as a download does.
     */
    fun upgrade(store: NeuralVoiceStore, context: Context, asked: Boolean = false) {
        if (job?.isActive == true || !store.installed || store.current) return
        if (!asked && paidByTheMegabyte(context)) return
        now.value = VoiceFetch(bytes = store.arrivedBytes, faster = true)
        job = scope.launch {
            try {
                store.download { bytes -> now.update { if (it.bytes == null) it else it.copy(bytes = bytes) } }
                now.value = VoiceFetch(finished = true, faster = true)
            } catch (error: IOException) {
                Log.w("Fumiha", "The faster voice could not be fetched yet", error)
                now.value = VoiceFetch(failed = true, faster = true)
            }
        }
    }

    /** Whether there is no connection at all, which nobody can be asked to fetch anything over. */
    fun offline(context: Context) = context.getSystemService(ConnectivityManager::class.java)?.activeNetwork == null

    /** Whether the connection is mobile data, or Wi-Fi marked as paid for by the megabyte, or none. */
    fun paidByTheMegabyte(context: Context): Boolean {
        val connectivity = context.getSystemService(ConnectivityManager::class.java) ?: return true
        return connectivity.activeNetwork == null || connectivity.isActiveNetworkMetered
    }

    fun stop(preferences: SharedPreferences) {
        job?.cancel()
        preferences.edit { remove(WANTED) }
        now.value = VoiceFetch()
    }

    private const val WANTED = "speech.download"
    private val RETRY_SECONDS = listOf(3, 10, 30)
}

internal const val SPEECH_VOICE = "speech.voice"

/** Whether sharp hissing in the natural voice is taken back. */
internal const val SOFT_VOICE = "speech.soft"

/** The device's speech engine picked here, by its package. */
internal const val SPEECH_ENGINE = "speech.engine"

/** The natural voice last chosen, kept while one of the device's is chosen instead. */
internal const val NATURAL_VOICE = "speech.voice.natural"
