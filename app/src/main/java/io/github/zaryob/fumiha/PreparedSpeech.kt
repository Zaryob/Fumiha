package io.github.zaryob.fumiha

import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Speech kept once it is made, ahead of its reading or while it was read, one file to a breath,
 * sample for sample as the voice made it. Each is found by the voice, the words and nothing else:
 * how fast it is read does not change it. A changed voice or pronunciation asks for another file, so
 * nothing stale is ever heard. What was made in a hurry, in few steps, is a draft: it is played as
 * readily, and preparing the chapter replaces it. A minute takes about 5 MB.
 */
internal class PreparedSpeech(private val root: File) {
    fun key(voice: String, prompt: String, last: Boolean): String {
        val source = "3|$voice|$last|$prompt"
        return MessageDigest.getInstance("SHA-256").digest(source.toByteArray()).take(16).joinToString("") { "%02x".format(it) }
    }

    private fun file(key: String, draft: Boolean = false) = File(root, "${key.take(2)}/$key.${if (draft) DRAFT else WHOLE}")

    /** Whether the breath is kept in full quality, or as a [draft]. */
    fun has(key: String, draft: Boolean = false) = file(key, draft).length() > 0

    /** The breath's samples, or null when it was not made or cannot be read. */
    fun read(key: String): ShortArray? {
        val file = file(key).takeIf { it.length() > 0 } ?: file(key, draft = true)
        if (file.length() == 0L) return null
        return try {
            val bytes = ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
            if (bytes.int != MAGIC) throw IOException("Not kept speech")
            bytes.int
            val count = bytes.int
            if (count < 0 || bytes.remaining() != count * 2) throw IOException("Cut off")
            ShortArray(count).also { bytes.asShortBuffer().get(it) }.also { file.setLastModified(System.currentTimeMillis()) }
        } catch (_: Exception) {
            // It is made again.
            file.delete()
            null
        }
    }

    fun write(key: String, samples: ShortArray, rate: Int, draft: Boolean = false) {
        val file = file(key, draft)
        file.parentFile?.mkdirs()
        val bytes = ByteBuffer.allocate(12 + samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        bytes.putInt(MAGIC).putInt(rate).putInt(samples.size)
        bytes.asShortBuffer().put(samples)
        val partial = File(file.path + ".part")
        partial.writeBytes(bytes.array())
        if (!partial.renameTo(file)) throw IOException("Could not keep speech")
        if (!draft) file(key, draft = true).delete()
    }

    /** Keeps a breath that is being heard, behind the reading, which does not wait for it. */
    fun keep(key: String, samples: ShortArray, rate: Int, draft: Boolean) {
        if (samples.isEmpty()) return
        keeper.launch {
            try {
                if (has(key)) return@launch
                write(key, samples, rate, draft)
                if (kept++ % TRIM_EVERY == 0) trim()
            } catch (error: Exception) {
                android.util.Log.w("Fumiha", "Speech could not be kept", error)
            }
        }
    }

    val bytes: Long get() = root.walkBottomUp().filter(File::isFile).sumOf(File::length)

    /** Lets go of what was longest unheard until no more than [limit] bytes are left, and of what earlier versions kept. */
    fun trim(limit: Long = LIMIT) {
        val (files, old) = root.walkBottomUp().filter(File::isFile).partition { it.extension == WHOLE || it.extension == DRAFT }
        old.filter { it.extension != "part" }.forEach(File::delete)
        var left = files.sumOf(File::length)
        for (file in files.sortedBy(File::lastModified)) {
            if (left <= limit) return
            left -= file.length()
            file.delete()
        }
    }

    fun clear() {
        root.deleteRecursively()
    }

    companion object {
        private const val MAGIC = 0x50535046
        private const val WHOLE = "pcm"
        private const val DRAFT = "draft"

        /** Nearly three hours. */
        private const val LIMIT = 800_000_000L
        private const val TRIM_EVERY = 50

        /** One at a time, and beyond the life of the voice that made them. */
        private val keeper = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
        private var kept = 0
    }
}
