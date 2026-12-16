package io.github.zaryob.fumiha

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.content.SharedPreferences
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
 * once, when the reader asks for them, from the publisher's own page at one fixed revision, and
 * each is checked before it is used. After that the voice needs no network: no text ever leaves
 * the device.
 */
internal class NeuralVoiceStore(context: Context) {
    private val root = File(context.noBackupFilesDir, "voices/supertonic-3")

    private class Part(val path: String, val size: Long, val sha256: String? = null)

    private val parts = listOf(
        Part("onnx/tts.json", 8_253),
        Part("onnx/unicode_indexer.json", 277_676),
        Part("onnx/duration_predictor.onnx", 3_700_147, "c3eb91414d5ff8a7a239b7fe9e34e7e2bf8a8140d8375ffb14718b1c639325db"),
        Part("onnx/text_encoder.onnx", 36_416_150, "c7befd5ea8c3119769e8a6c1486c4edc6a3bc8365c67621c881bbb774b9902ff"),
        Part("onnx/vocoder.onnx", 101_424_195, "085de76dd8e8d5836d6ca66826601f615939218f90e519f70ee8a36ed2a4c4ba"),
        Part("onnx/vector_estimator.onnx", 256_534_781, "883ac868ea0275ef0e991524dc64f16b3c0376efd7c320af6b53f5b780d7c61c"),
        Part("voice_styles/F1.json", 292_046), Part("voice_styles/F2.json", 292_423), Part("voice_styles/F3.json", 290_794),
        Part("voice_styles/F4.json", 291_808), Part("voice_styles/F5.json", 291_479), Part("voice_styles/M1.json", 291_748),
        Part("voice_styles/M2.json", 292_055), Part("voice_styles/M3.json", 290_198), Part("voice_styles/M4.json", 291_522),
        Part("voice_styles/M5.json", 291_469),
    )
    val downloadBytes = parts.sumOf { it.size }

    fun file(path: String) = File(root, path)

    /** A file only takes its name once it is whole and checked, so being there is enough. */
    val installed: Boolean get() = supported && parts.all { file(it.path).length() == it.size }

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
    }

    private suspend fun fetch(part: Part, target: File, tell: (Long) -> Unit) {
        target.parentFile?.mkdirs()
        val partial = File(target.path + ".part")
        if (partial.length() >= part.size) partial.delete()
        val from = partial.length()
        val connection = URL("$SOURCE/${part.path}").openConnection() as HttpURLConnection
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

    private val simplified get() = File(root, "optimized-$ENGINE")

    /** What the voice takes up, with the networks as they were simplified for this device. */
    val keptBytes: Long get() = arrivedBytes + simplified.walkBottomUp().filter(File::isFile).sumOf(File::length)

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
                    environment.createSession(file("onnx/$name.onnx").path, options).close()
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

        /** The version of ONNX Runtime; what one simplified is not for another. */
        private const val ENGINE = "1.32.0"
        private const val NEEDED = 1_500_000_000L

        /** The engine is packed for 64-bit ARM alone, which every tablet that can run it in time has. */
        val supported: Boolean get() = "arm64-v8a" in Build.SUPPORTED_ABIS
        private const val SOURCE = "https://huggingface.co/Supertone/supertonic-3/resolve/3cadd1ee6394adea1bd021217a0e650ede09a323"
    }
}

/** Where the fetching of the natural voice stands: [bytes] here while it runs, null while it does not. */
internal data class VoiceFetch(val bytes: Long? = null, val failed: Boolean = false, val finished: Boolean = false)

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
