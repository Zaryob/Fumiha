package io.github.zaryob.fumiha

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.RandomAccessFile
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** A voice fetched by an earlier version keeps speaking until the fast networks are here. */
@RunWith(AndroidJUnit4::class)
class NeuralVoiceStoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val root = File(context.noBackupFilesDir, "voices/supertonic-3")
    private val aside = File(context.noBackupFilesDir, "voices/supertonic-3.aside")

    @Before
    fun setAside() {
        assumeTrue(NeuralVoiceStore.supported)
        aside.deleteRecursively()
        if (root.exists()) assertTrue(root.renameTo(aside))
    }

    @After
    fun bringBack() {
        root.deleteRecursively()
        if (aside.exists()) aside.renameTo(root)
    }

    /** Files of the sizes the store expects; their contents are never read here. */
    private fun lay(path: String, size: Long) {
        val file = File(root, path)
        file.parentFile?.mkdirs()
        RandomAccessFile(file, "rw").use { it.setLength(size) }
    }

    private fun layShared() {
        lay("onnx/tts.json", 8_253)
        lay("onnx/unicode_indexer.json", 277_676)
        lay("onnx/duration_predictor.onnx", 3_700_147)
        lay("onnx/text_encoder.onnx", 36_416_150)
        mapOf(
            "F1" to 292_046L, "F2" to 292_423L, "F3" to 290_794L, "F4" to 291_808L, "F5" to 291_479L,
            "M1" to 291_748L, "M2" to 292_055L, "M3" to 290_198L, "M4" to 291_522L, "M5" to 291_469L,
        ).forEach { (name, size) -> lay("voice_styles/$name.json", size) }
    }

    @Test
    fun theEarlierNetworksSpeakUntilTheFastOnesArrive() {
        layShared()
        lay("onnx/vector_estimator.onnx", 256_534_781)
        lay("onnx/vocoder.onnx", 101_424_195)
        val store = NeuralVoiceStore(context)
        assertTrue(store.installed)
        assertFalse(store.current)
        assertEquals(File(root, "onnx/vector_estimator.onnx"), store.network("vector_estimator"))
        assertEquals(File(root, "onnx/vocoder.onnx"), store.network("vocoder"))

        lay("onnx/vector_estimator.int8.onnx", 80_465_688)
        lay("onnx/vocoder.matmul.onnx", 101_430_711)
        assertTrue(store.current)
        assertEquals(File(root, "onnx/vector_estimator.int8.onnx"), store.network("vector_estimator"))
        assertEquals(File(root, "onnx/vocoder.matmul.onnx"), store.network("vocoder"))
        assertEquals(File(root, "onnx/text_encoder.onnx"), store.network("text_encoder"))
    }

    @Test
    fun aVoiceHalfFetchedDoesNotSpeak() {
        layShared()
        lay("onnx/vector_estimator.int8.onnx", 80_465_688)
        val store = NeuralVoiceStore(context)
        assertFalse(store.installed)
        assertEquals(store.downloadBytes - 101_430_711, store.arrivedBytes)
    }
}
