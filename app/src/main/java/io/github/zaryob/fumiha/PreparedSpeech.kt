package io.github.zaryob.fumiha

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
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
 * each found by everything its sound depends on. What was made in a hurry, in few steps, is a draft:
 * it is played as readily, and preparing the chapter replaces it. A changed voice, speed or pronunciation asks for another file, so nothing stale is
 * ever heard. About 30 MB hold an hour.
 */
internal class PreparedSpeech(private val root: File) {
    fun key(voice: String, speed: Float, prompt: String, last: Boolean): String {
        val source = "1|$voice|${(speed * 100).toInt()}|$last|$prompt"
        return MessageDigest.getInstance("SHA-256").digest(source.toByteArray()).take(16).joinToString("") { "%02x".format(it) }
    }

    private fun file(key: String, draft: Boolean = false) = File(root, "${key.take(2)}/$key.${if (draft) "low" else "snd"}")

    /** Whether the breath is kept in full quality. */
    fun has(key: String) = file(key).length() > 0

    /** The breath's samples, or null when it was not made or cannot be read. */
    fun read(key: String): ShortArray? {
        val file = file(key).takeIf { it.length() > 0 } ?: file(key, draft = true)
        if (file.length() == 0L) return null
        return try {
            SpeechCodec.decode(file.readBytes()).also { file.setLastModified(System.currentTimeMillis()) }
        } catch (error: Exception) {
            android.util.Log.w("Fumiha", "Prepared speech could not be read", error)
            file.delete()
            null
        }
    }

    fun write(key: String, samples: ShortArray, rate: Int, draft: Boolean = false) {
        val file = file(key, draft)
        file.parentFile?.mkdirs()
        val partial = File(file.path + ".part")
        partial.writeBytes(SpeechCodec.encode(samples, rate))
        if (!partial.renameTo(file)) throw IOException("Could not keep prepared speech")
        if (!draft) file(key, draft = true).delete()
    }

    /** Keeps a breath that is being heard, behind the reading, which does not wait for it. */
    fun keep(key: String, samples: ShortArray, rate: Int, draft: Boolean) {
        if (samples.isEmpty()) return
        keeper.launch {
            try {
                if (has(key)) return@launch
                write(key, samples, rate, draft)
                if (++kept % TRIM_EVERY == 0) trim()
            } catch (error: Exception) {
                android.util.Log.w("Fumiha", "Speech could not be kept", error)
            }
        }
    }

    val bytes: Long get() = root.walkBottomUp().filter(File::isFile).sumOf(File::length)

    /** Lets go of what was longest unheard until no more than [limit] bytes are left. */
    fun trim(limit: Long = LIMIT) {
        val files = root.walkBottomUp().filter(File::isFile).sortedBy(File::lastModified).toList()
        var left = files.sumOf(File::length)
        for (file in files) {
            if (left <= limit) return
            left -= file.length()
            file.delete()
        }
    }

    fun clear() {
        root.deleteRecursively()
    }

    companion object {
        /** Some ten hours. */
        private const val LIMIT = 300_000_000L
        private const val TRIM_EVERY = 100

        /** One at a time, and beyond the life of the voice that made them. */
        private val keeper = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
        private var kept = 0
    }
}

/** Packs speech as AAC with Android's own coder, and gives back exactly as many samples as it was given. */
internal object SpeechCodec {
    private const val MAGIC = 0x46535031
    private const val TYPE = MediaFormat.MIMETYPE_AUDIO_AAC
    private const val WAIT_US = 10_000L

    fun encode(samples: ShortArray, rate: Int): ByteArray {
        val format = MediaFormat.createAudioFormat(TYPE, rate, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 64_000)
        }
        val codec = MediaCodec.createEncoderByType(TYPE)
        val frames = ArrayList<ByteArray>()
        var setup = ByteArray(0)
        // What Android's coder puts before the sound; most devices keep it to themselves.
        var delay = 2_048
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            run(codec, samples.size * 2, { buffer, at, count ->
                val shorts = buffer.order(ByteOrder.nativeOrder()).asShortBuffer()
                shorts.put(samples, at / 2, count / 2)
                at / 2 * 1_000_000L / rate
            }, { info, buffer ->
                val bytes = ByteArray(info.size).also(buffer::get)
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) setup = bytes else if (bytes.isNotEmpty()) frames += bytes
            }) { output ->
                output.getByteBuffer("csd-0")?.let { setup = ByteArray(it.remaining()).also(it::get) }
                if (output.containsKey("encoder-delay")) delay = output.getInteger("encoder-delay")
            }
        } finally {
            codec.release()
        }
        val packed = ByteArrayOutputStream()
        DataOutputStream(packed).use { out ->
            out.writeInt(MAGIC)
            out.writeInt(rate)
            out.writeInt(samples.size)
            out.writeInt(delay)
            out.writeShort(setup.size)
            out.write(setup)
            out.writeInt(frames.size)
            for (frame in frames) {
                out.writeShort(frame.size)
                out.write(frame)
            }
        }
        return packed.toByteArray()
    }

    fun decode(packed: ByteArray): ShortArray {
        val input = DataInputStream(packed.inputStream())
        if (input.readInt() != MAGIC) throw IOException("Not prepared speech")
        val rate = input.readInt()
        val size = input.readInt()
        val delay = input.readInt()
        val setup = ByteArray(input.readUnsignedShort()).also(input::readFully)
        val frames = List(input.readInt()) { ByteArray(input.readUnsignedShort()).also(input::readFully) }
        val sound = ShortArray(size)
        var skipped = 0
        var filled = 0
        val codec = MediaCodec.createDecoderByType(TYPE)
        try {
            codec.configure(MediaFormat.createAudioFormat(TYPE, rate, 1).apply { setByteBuffer("csd-0", ByteBuffer.wrap(setup)) }, null, null, 0)
            codec.start()
            var next = 0
            run(codec, frames.size, { buffer, _, _ ->
                buffer.put(frames[next])
                next++ * 1024L * 1_000_000L / rate
            }, { info, buffer ->
                val shorts = buffer.order(ByteOrder.nativeOrder()).asShortBuffer()
                while (shorts.hasRemaining()) {
                    val sample = shorts.get()
                    if (skipped < delay) skipped++ else if (filled < size) sound[filled++] = sample
                }
                info.size
            }, whole = true) {}
        } finally {
            codec.release()
        }
        return sound
    }

    /**
     * Drives [codec] from its first input to its last output. [fill] writes the part of the input
     * from a place on into a buffer and returns its time; with [whole] each input is one frame.
     */
    private fun run(
        codec: MediaCodec, size: Int, fill: (ByteBuffer, Int, Int) -> Long, take: (MediaCodec.BufferInfo, ByteBuffer) -> Any?,
        whole: Boolean = false, formatted: (MediaFormat) -> Unit,
    ) {
        val info = MediaCodec.BufferInfo()
        var at = 0
        var fed = false
        while (true) {
            if (!fed) {
                val index = codec.dequeueInputBuffer(WAIT_US)
                if (index >= 0) {
                    val buffer = checkNotNull(codec.getInputBuffer(index)).apply { clear() }
                    if (at >= size) {
                        codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        fed = true
                    } else if (whole) {
                        val time = fill(buffer, at, 1)
                        codec.queueInputBuffer(index, 0, buffer.position(), time, 0)
                        at++
                    } else {
                        val count = minOf(buffer.capacity() and 1.inv(), size - at)
                        val time = fill(buffer, at, count)
                        codec.queueInputBuffer(index, 0, count, time, 0)
                        at += count
                    }
                }
            }
            val index = codec.dequeueOutputBuffer(info, WAIT_US)
            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) formatted(codec.outputFormat)
            if (index < 0) continue
            checkNotNull(codec.getOutputBuffer(index)).let { buffer ->
                buffer.position(info.offset).limit(info.offset + info.size)
                take(info, buffer)
            }
            codec.releaseOutputBuffer(index, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
        }
    }
}
