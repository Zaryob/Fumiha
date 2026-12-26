package io.github.zaryob.fumiha

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.MlKit
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import io.github.zaryob.fumiha.state.TRANSLATION_LANGUAGES
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

internal fun normalizeTranslationLang(raw: String, fallback: String): String =
    io.github.zaryob.fumiha.state.normalizeTranslationLang(raw, fallback)

private val wordSplitRegex = Regex("""[^\p{L}]+""")

internal val stopwordSets: Map<String, Set<String>> = mapOf(
    "tr" to setOf("bir", "ve", "bu", "için", "ile", "olan", "olarak", "değil", "gibi", "daha", "çok", "ama", "veya", "kadar", "sonra", "ancak", "üzerine", "böyle"),
    "en" to setOf("the", "and", "that", "with", "from", "this", "have", "are", "was", "were", "their", "which", "would", "about", "there", "into", "when"),
    "de" to setOf("der", "die", "das", "und", "nicht", "ist", "mit", "sich", "auf", "für", "von", "dem", "den", "ein", "eine", "auch", "als", "werden"),
    "fr" to setOf("les", "des", "est", "dans", "pour", "pas", "que", "une", "sur", "avec", "sont", "plus", "mais", "comme", "cette", "tout", "aux"),
    "es" to setOf("los", "las", "del", "por", "con", "una", "para", "como", "pero", "sus", "más", "esta", "entre", "cuando", "todo", "también", "sin"),
    "it" to setOf("gli", "della", "nella", "sono", "non", "che", "per", "con", "una", "come", "più", "anche", "questo", "questa", "delle", "degli", "alla"),
)

/**
 * Resolves the source language of a book or passage from explicit publication metadata first, then
 * script and function-word heuristics. Returns ` Pair(supportedCode, unsupportedRawTag) ` so the
 * caller can warn when a publication declares an unsupported language.
 */
internal fun detectTranslationSourceLanguage(
    text: String,
    metadataLang: String? = null,
): Pair<String?, String?> {
    val metaClean = metadataLang?.trim()?.lowercase()?.substringBefore('-')?.substringBefore('_').orEmpty()
    if (metaClean.isNotEmpty() && metaClean != "und") {
        if (TRANSLATION_LANGUAGES.any { it.code == metaClean }) return metaClean to null
    }
    val sample = text.take(2_500)
    if (sample.isBlank()) {
        return if (metaClean.isNotEmpty() && metaClean != "und") null to metaClean else (null to null)
    }
    var kana = 0
    var cjk = 0
    var arabic = 0
    var cyrillic = 0
    var turkishChars = 0
    var germanSharp = 0
    var spanishPunct = 0
    for (ch in sample) {
        when (ch) {
            in '\u3040'..'\u30FF' -> kana++
            in '\u4E00'..'\u9FFF' -> cjk++
            in '\u0600'..'\u06FF' -> arabic++
            in '\u0400'..'\u04FF' -> cyrillic++
            'ğ', 'Ğ', 'ş', 'Ş', 'ı', 'İ' -> turkishChars++
            'ß' -> germanSharp++
            'ñ', 'Ñ', '¿', '¡' -> spanishPunct++
        }
    }
    if (kana >= 2) return "ja" to null
    if (cjk >= 4) return "zh" to null
    if (arabic >= 4) return "ar" to null
    if (cyrillic >= 4) return "ru" to null
    if (turkishChars >= 2) return "tr" to null
    if (germanSharp >= 1) return "de" to null
    if (spanishPunct >= 1) return "es" to null

    val tokens = sample.lowercase().split(wordSplitRegex).filter { it.length >= 2 }
    if (tokens.isNotEmpty()) {
        var bestLang: String? = null
        var bestScore = 0
        for ((lang, words) in stopwordSets) {
            val hits = tokens.count { it in words }
            if (hits > bestScore) {
                bestScore = hits
                bestLang = lang
            }
        }
        if (bestLang != null && bestScore >= 2) return bestLang to null
        if (turkishChars >= 1) return "tr" to null
    }
    if (metaClean.isNotEmpty() && metaClean != "und") return null to metaClean
    return null to null
}

internal fun splitTranslationChunks(text: String, maxChunkChars: Int = 1200): List<String> {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return emptyList()
    if (trimmed.length <= maxChunkChars) return listOf(trimmed)
    val chunks = mutableListOf<String>()
    val paragraphs = trimmed.split(Regex("""\n{2,}"""))
    val current = StringBuilder()
    fun flush() {
        val piece = current.toString().trim()
        if (piece.isNotEmpty()) chunks += piece
        current.setLength(0)
    }
    for (para in paragraphs) {
        val cleanPara = para.trim()
        if (cleanPara.isEmpty()) continue
        if (cleanPara.length > maxChunkChars) {
            flush()
            var start = 0
            while (start < cleanPara.length) {
                var end = (start + maxChunkChars).coerceAtMost(cleanPara.length)
                if (end < cleanPara.length) {
                    val cut = cleanPara.lastIndexOf(' ', end).takeIf { it > start + maxChunkChars / 2 }
                    if (cut != null) end = cut
                }
                chunks += cleanPara.substring(start, end).trim()
                start = end
                while (start < cleanPara.length && cleanPara[start].isWhitespace()) start++
            }
        } else {
            if (current.isNotEmpty() && current.length + 2 + cleanPara.length > maxChunkChars) flush()
            if (current.isNotEmpty()) current.append("\n\n")
            current.append(cleanPara)
        }
    }
    flush()
    return chunks
}

internal sealed interface TranslationOutcome {
    data class Success(val translated: String) : TranslationOutcome
    data class ModelRequired(val missingCodes: List<String>) : TranslationOutcome
    data object SameLanguage : TranslationOutcome
    data class Failure(val reason: String) : TranslationOutcome
}

internal class OfflineTranslator(private val context: Context) {
    private val clients = HashMap<Pair<String, String>, Translator>()
    private var initialized = false

    private fun ensureMlKitInitialized() {
        if (!initialized) {
            runCatching { MlKit.initialize(context.applicationContext) }
            initialized = true
        }
    }

    private fun mlKitCode(code: String): String? = when (code) {
        "en" -> TranslateLanguage.ENGLISH
        "tr" -> TranslateLanguage.TURKISH
        "de" -> TranslateLanguage.GERMAN
        "fr" -> TranslateLanguage.FRENCH
        "es" -> TranslateLanguage.SPANISH
        "it" -> TranslateLanguage.ITALIAN
        "ja" -> TranslateLanguage.JAPANESE
        "ru" -> TranslateLanguage.RUSSIAN
        "ar" -> TranslateLanguage.ARABIC
        "zh" -> TranslateLanguage.CHINESE
        else -> TranslateLanguage.fromLanguageTag(code)
    }

    @Synchronized
    private fun clientFor(source: String, target: String): Translator? {
        ensureMlKitInitialized()
        val src = mlKitCode(source) ?: return null
        val dst = mlKitCode(target) ?: return null
        return clients.getOrPut(src to dst) {
            Translation.getClient(
                TranslatorOptions.Builder()
                    .setSourceLanguage(src)
                    .setTargetLanguage(dst)
                    .build(),
            )
        }
    }

    private suspend fun missingModelCodes(srcCode: String, dstCode: String): List<String> {
        ensureMlKitInitialized()
        val manager = RemoteModelManager.getInstance()
        val missing = ArrayList<String>(2)
        for (code in listOf(srcCode, dstCode).distinct()) {
            // English is bundled as ML Kit's pivot model in some configurations, but checking
            // RemoteModelManager accurately reports whether download is still needed.
            val mlCode = mlKitCode(code) ?: continue
            val downloaded = runCatching {
                manager.isModelDownloaded(TranslateRemoteModel.Builder(mlCode).build()).awaitResult()
            }.getOrDefault(false)
            if (!downloaded) missing += code.uppercase()
        }
        return missing
    }

    /** Whether a model could come now: over any connection, or with [wifiOnly] over Wi-Fi or a cable. */
    private fun connected(wifiOnly: Boolean): Boolean {
        val connectivity = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val network = connectivity.activeNetwork ?: return false
        if (!wifiOnly) return true
        val carries = connectivity.getNetworkCapabilities(network) ?: return false
        return carries.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || carries.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    /**
     * Waits for [download] as long as there is something for it to come over. ML Kit itself never
     * gives up without a connection, so the page would say it is downloading for good.
     */
    private suspend fun whileConnected(wifiOnly: Boolean, download: suspend () -> Unit) =
        failWhenGone({ connected(wifiOnly) }, download)

    /** The models being fetched, by their two languages, and whether only over Wi-Fi. */
    private val fetching = java.util.concurrent.ConcurrentHashMap<Pair<String, String>, Boolean>()

    suspend fun translate(
        text: String,
        sourceCode: String,
        targetCode: String,
        allowDownload: Boolean = false,
        wifiOnly: Boolean = true,
        onStatus: (String) -> Unit = {},
    ): TranslationOutcome = withContext(Dispatchers.Default) {
        val src = normalizeTranslationLang(sourceCode, "en")
        val dst = normalizeTranslationLang(targetCode, "tr")
        val chunks = splitTranslationChunks(text)
        if (chunks.isEmpty()) return@withContext TranslationOutcome.Success("")
        if (src == dst) return@withContext TranslationOutcome.SameLanguage
        try {
            val translator = clientFor(src, dst) ?: return@withContext TranslationOutcome.Failure("unsupported")
            val missing = missingModelCodes(src, dst)
            if (missing.isNotEmpty()) {
                // Asked for once, a model is fetched to the end: a card closed meanwhile and opened
                // again shows the download going on instead of asking for it a second time.
                if (allowDownload) fetching[src to dst] = wifiOnly
                val onWifiOnly = fetching[src to dst] ?: return@withContext TranslationOutcome.ModelRequired(missing)
                onStatus("downloading")
                val conditions = DownloadConditions.Builder().apply {
                    if (onWifiOnly) requireWifi()
                }.build()
                whileConnected(onWifiOnly) { translator.downloadModelIfNeeded(conditions).awaitResult() }
                fetching.remove(src to dst)
            }
            onStatus("translating")
            // ML Kit collapses newlines inside a single call, so translate paragraph by paragraph.
            val paragraphs = chunks.flatMap { it.split(Regex("""\n{2,}""")) }.map(String::trim).filter(String::isNotEmpty)
            val translated = paragraphs.map { paragraph ->
                translator.translate(paragraph).awaitResult().trim()
            }.joinToString("\n\n")
            TranslationOutcome.Success(translated)
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Throwable) {
            fetching.remove(src to dst)
            TranslationOutcome.Failure(error.message ?: error.javaClass.simpleName)
        }
    }

    @Synchronized
    fun close() {
        clients.values.forEach { runCatching { it.close() } }
        clients.clear()
    }
}

/** Runs [work], and fails once [present] has answered no for [patience] looks in a row, [pause] ms apart. */
internal suspend fun failWhenGone(present: () -> Boolean, work: suspend () -> Unit, patience: Int = 5, pause: Long = 1_000L) = coroutineScope {
    val watch = launch {
        var missed = 0
        while (missed < patience) {
            missed = if (present()) 0 else missed + 1
            delay(pause)
        }
        throw IOException("No connection")
    }
    work()
    watch.cancel()
}

private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result)
    }
    addOnFailureListener { error ->
        if (cont.isActive) cont.resumeWithException(error)
    }
    addOnCanceledListener {
        cont.cancel()
    }
}
