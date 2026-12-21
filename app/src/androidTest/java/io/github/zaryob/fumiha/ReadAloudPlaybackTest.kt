package io.github.zaryob.fumiha
import io.github.zaryob.fumiha.engine.breaths
import io.github.zaryob.fumiha.engine.speechSentences
import io.github.zaryob.fumiha.engine.spokenText

import android.content.Context
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument as AndroidPdfDocument
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.SystemClock
import android.util.Log
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import java.io.File
import java.util.Locale
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class ReadAloudPlaybackTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun androidSentenceIteratorKeepsTurkishTitlesAndAttributionsTogether() {
        val tr = Locale.forLanguageTag("tr")
        val text = "Prof. Dr. A. Kaya oku-\nmaya başladı. “Bitti mi?” diye sordu. Eve döndü."
        assertEquals(
            listOf("Profesör Doktor A. Kaya okumaya başladı.", "“Bitti mi?” diye sordu.", "Eve döndü."),
            speechSentences(text, tr).map { spokenText(it, tr) }.toList(),
        )
    }

    @Test fun deviceVoicePlaysTwoQueuedSentences() = runBlocking {
        OfflineSpeech(context).use { engine ->
            assumeTrue(engine.prepare(Locale.US, ""))
            val first = engine.enqueue("A book on the desk.", 1f)
            val next = engine.enqueue("The story continues.", 1f)
            withTimeout(30_000) { assertTrue(first.await() && next.await()) }
        }
    }

    @Test fun naturalVoicePlaysQueuedSentencesInOrder(): Unit = runBlocking {
        val store = NeuralVoiceStore(context)
        assumeTrue(store.installed)
        val pace = VoicePace(context.getSharedPreferences("pace-test", 0))
        NeuralSpeech(store, pace, PreparedSpeech(File(context.cacheDir, "speech-test"))).use { engine ->
            assertTrue(engine.prepare(Locale.forLanguageTag("tr"), NEURAL_VOICE + "F1"))
            val started = mutableListOf<Int>()
            val time = SystemClock.elapsedRealtime()
            val sentences = listOf("Sokağın sonunda durdu.", "Yeni bir kitap aldı.", "Sonra eve doğru yürüdü.")
            val queued = sentences.mapIndexed { i, text ->
                engine.enqueue(text, 1f) {
                    started.add(i)
                    Log.i("FumihaSpeechTest", "sentence $i at ${SystemClock.elapsedRealtime() - time} ms")
                }
            }
            withTimeout(90_000) { queued.forEach { assertTrue(it.await()) } }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            assertEquals(sentences.indices.toList(), started)
            assertTrue("The device's speed was not measured", pace.cost != null)
            Log.i("FumihaSpeechTest", "cost ${pace.cost} ratio ${pace.cost?.ratio}")
        }
    }

    @Test fun aPreparedSentenceIsHeardBeforeTheNetworksAreOpen(): Unit = runBlocking {
        val store = NeuralVoiceStore(context)
        assumeTrue(store.installed)
        val prepared = PreparedSpeech(File(context.cacheDir, "speech-test")).apply { clear() }
        val pace = VoicePace(context.getSharedPreferences("pace-test", 0))
        val text = "Sabah, limanın üstüne ince bir sis inmişti ve kimse konuşmuyordu."
        val tr = Locale.forLanguageTag("tr")
        NeuralSpeech(store, pace, prepared).use { engine ->
            assertTrue(engine.prepare(tr, NEURAL_VOICE + "F1"))
            engine.prepareAll(listOf(text)) {}
        }
        assertTrue(prepared.has(prepared.key("F1", neuralPrompt(text, tr), true)))
        NeuralSpeech(store, pace, prepared).use { engine ->
            assertTrue(engine.prepare(tr, NEURAL_VOICE + "F1"))
            val asked = SystemClock.elapsedRealtime()
            var heard = 0L
            val done = engine.enqueue(text, 1f) { heard = SystemClock.elapsedRealtime() - asked }
            withTimeout(30_000) { assertTrue(done.await()) }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            Log.i("FumihaSpeechTest", "prepared sentence heard after $heard ms")
            assertTrue("$heard ms", heard in 1..400)
        }
        prepared.clear()
    }

    /** The sentences heard are those asked for, in that order, a long first one whole. */
    @Test fun sentencesAreHeardInTheOrderTheyAreRead(): Unit = runBlocking {
        val store = NeuralVoiceStore(context)
        assumeTrue(store.installed)
        val kept = PreparedSpeech(File(context.cacheDir, "speech-test")).apply { clear() }
        NeuralSpeech(store, VoicePace(context.getSharedPreferences("pace-test", 0)), kept).use { engine ->
            assertTrue(engine.prepare(Locale.forLanguageTag("tr"), NEURAL_VOICE + "M4"))
            val long = "Yaşlı adam cebinden küçük bir defter çıkardı, sayfaları sararmış, kenarları kıvrılmıştı ve içinde yıllar boyunca gördüğü rüzgârların adları yazılıydı."
            assertTrue(breaths(long).size == 1)
            val texts = listOf(long, "Hayır.", "Sonra eve doğru yürüdü.", "Kapı açıktı.")
            val events = java.util.Collections.synchronizedList(mutableListOf<Pair<Int, Int>>())
            val queued = texts.mapIndexed { i, text -> engine.enqueue(text, 1.5f, { events += i to it }) { events += i to 0 } }
            withTimeout(90_000) { queued.forEach { assertTrue(it.await()) } }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            assertEquals(events.sortedWith(compareBy({ it.first }, { it.second })), events.toList())
            assertEquals(texts.indices.toList(), events.map { it.first }.distinct())
        }
        kept.clear()
    }

    /** Speech an earlier version kept among the cache, which the system may empty, is moved to stay. */
    @Test fun preparedSpeechLeavesTheCacheForGood() {
        val kept = File(context.noBackupFilesDir, "speech")
        val earlier = File(context.cacheDir, "speech")
        val before = kept.takeIf { it.exists() }?.let { File(context.noBackupFilesDir, "speech-before-test").also { b -> b.deleteRecursively(); it.renameTo(b) } }
        try {
            File(earlier, "ab/abcdef.pcm").apply { parentFile!!.mkdirs(); writeText("kept") }
            val prepared = preparedSpeech(context)
            assertTrue(!earlier.exists())
            assertEquals("kept", File(kept, "ab/abcdef.pcm").readText())
            assertTrue(prepared.bytes > 0)
        } finally {
            kept.deleteRecursively()
            earlier.deleteRecursively()
            before?.renameTo(kept)
        }
    }

    /** What was heard at one speed was made again for another, and going back a sentence waited for it. */
    @Test fun anotherSpeedNeedsNothingMadeAgain(): Unit = runBlocking {
        val store = NeuralVoiceStore(context)
        assumeTrue(store.installed)
        val folder = File(context.cacheDir, "speech-test")
        val kept = PreparedSpeech(folder).apply { clear() }
        val text = "Balıkçılar ağlarını topluyor, martılar iskelenin ucunda sessizce bekliyordu."
        NeuralSpeech(store, VoicePace(context.getSharedPreferences("pace-test", 0)), kept).use { engine ->
            assertTrue(engine.prepare(Locale.forLanguageTag("tr"), NEURAL_VOICE + "F1"))
            suspend fun hear(speed: Float, during: () -> Unit = {}): Pair<Long, Long> {
                var began = 0L
                val asked = SystemClock.elapsedRealtime()
                val done = engine.enqueue(text, speed) { began = SystemClock.elapsedRealtime(); during() }
                withTimeout(60_000) { assertTrue(done.await()) }
                val ended = SystemClock.elapsedRealtime()
                return began - asked to ended - began
            }
            val (_, usual) = hear(1f)
            await("It was not kept") { folder.walk().count(File::isFile) == 1 }
            val file = folder.walk().single(File::isFile).name
            val (wait, fast) = hear(2f)
            val (_, slow) = hear(.8f)
            // Changed while it sounds, without an interruption.
            val (_, turned) = hear(1f) { assertTrue(engine.changeSpeed(2f)) }
            Log.i("FumihaSpeechTest", "1.0 took $usual ms, 2.0 $fast ms after $wait ms, 0.8 $slow ms, turned to 2.0 $turned ms")
            assertTrue("$wait ms", wait < 400)
            assertTrue("$fast of $usual", fast in (usual * .4).toLong()..(usual * .65).toLong())
            assertTrue("$slow of $usual", slow in (usual * 1.1).toLong()..(usual * 1.45).toLong())
            assertTrue("$turned of $usual", turned < usual * .75)
            assertEquals(listOf(file), folder.walk().filter(File::isFile).map { it.name }.toList())
        }
        kept.clear()
    }

    /** While the reading is paused the next sentences are made in silence, and give way to what is asked for. */
    @Test fun sentencesAreMadeAheadInSilence(): Unit = runBlocking {
        val store = NeuralVoiceStore(context)
        assumeTrue(store.installed)
        val kept = PreparedSpeech(File(context.cacheDir, "speech-test")).apply { clear() }
        val pace = VoicePace(context.getSharedPreferences("pace-test", 0))
        val tr = Locale.forLanguageTag("tr")
        val texts = listOf("Sokağın sonunda durdu.", "Yeni bir kitap aldı.", "Sonra eve doğru yürüdü.", "Kapıyı açınca içerisi karanlıktı.")
        fun made(text: String) = kept.read(kept.key("F1", neuralPrompt(text, tr), true)) != null
        NeuralSpeech(store, pace, kept).use { engine ->
            assertTrue(engine.prepare(tr, NEURAL_VOICE + "F1"))
            texts.forEach { engine.makeAhead(it) }
            await("They were not made") { texts.all(::made) }
            val passed = "Bu cümle artık istenmiyor."
            engine.makeAhead(passed) { false }
            val waiting = List(6) { "Bu cümle henüz istenmedi ve sırada bekliyor, sayısı da $it." }
            waiting.forEach { engine.makeAhead(it) }
            // One that is kept sounds at once, and one that is not goes before all that wait.
            val asked = SystemClock.elapsedRealtime()
            var heard = 0L
            val urgent = "Pencereyi açtı."
            val done = listOf(texts[2], urgent).map { text -> engine.enqueue(text, 1f) { if (text == texts[2]) heard = SystemClock.elapsedRealtime() - asked } }
            withTimeout(30_000) { done.forEach { assertTrue(it.await()) } }
            assertTrue(made(urgent))
            // What gave way is begun again, and nothing of it is lost.
            await("What waited was not made") { waiting.all(::made) }
            assertTrue(!made(passed))
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            Log.i("FumihaSpeechTest", "heard after $heard ms with more being made")
            assertTrue("$heard ms", heard in 1..400)
        }
        kept.clear()
    }

    /** As in other readers, a speech engine installed from another app can be picked, and its voice reads. */
    @Test fun anotherEnginesVoiceReadsTheBook() {
        val engine = context.packageName + ".test"
        assertTrue("${deviceEngines(context)}", deviceEngines(context).any { it.id == engine })
        val preferences = context.getSharedPreferences("reading", Context.MODE_PRIVATE)
        val before = preferences.getString(SPEECH_VOICE, null)
        val file = File.createTempFile("read-aloud-", ".txt", context.filesDir.resolve("opened-books").apply { mkdirs() })
        try {
            preferences.edit().putString(SPEECH_VOICE, DEVICE_VOICE).commit()
            file.writeText("Sokağın sonunda durdu ve bir süre bekledi. Yeni bir kitap aldı. Sonra eve doğru yürüdü. ".repeat(12))
            val uri = FileProvider.getUriForFile(context, context.packageName + ".opened-books", file)
            val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "text/plain")
                .setClass(context, ReadingActivity::class.java).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ActivityScenario.launch<ReadingActivity>(intent).use { scenario ->
                lateinit var model: ReadingModel
                scenario.onActivity { model = ViewModelProvider(it)[ReadingModel::class.java] }
                await("Book was not opened") { model.state.b("r.ttsSupported") }
                scenario.onActivity { model.dispatch("ttsVoices") }
                await("Engines were not listed") { (model.state.value("r.voice.engines") as? List<*>)?.contains(DeviceEngine(engine, "Second engine")) == true }
                scenario.onActivity { model.dispatch("ttsEngine:$engine") }
                await("Its voice was not listed") {
                    (model.state.value("r.tool.voices") as? List<*>)?.filterIsInstance<OfflineVoice>()?.map { it.id } == listOf(SecondSpeechEngine.VOICE)
                }
                scenario.onActivity {
                    model.dispatch("ttsVoice:${SecondSpeechEngine.VOICE}")
                    model.dispatch("dismissTool")
                    model.dispatch("tts")
                }
                await("Nothing was read") { model.state.s("r.ttsSentence").isNotBlank() }
                val first = model.state.s("r.ttsSentence")
                await("Reading did not go on") { model.state.s("r.ttsSentence") != first && model.state.b("r.tts") }
                assertTrue("Another voice stood in", !model.state.b("r.ttsWaiting") && model.state.s("msg").isEmpty())
                scenario.onActivity { model.dispatch("tts") }
            }
        } finally {
            preferences.edit().putString(SPEECH_VOICE, before).remove(SPEECH_ENGINE).commit()
            file.delete()
        }
    }

    /** Going back a sentence, or starting again, made its sound anew once the last ones had left the memory. */
    @Test fun whatWasHeardIsNotMadeAgain(): Unit = runBlocking {
        val store = NeuralVoiceStore(context)
        assumeTrue(store.installed)
        val kept = PreparedSpeech(File(context.cacheDir, "speech-test")).apply { clear() }
        val pace = VoicePace(context.getSharedPreferences("pace-test", 0))
        val text = "Balıkçılar ağlarını topluyor, martılar iskelenin ucunda sessizce bekliyordu."
        repeat(2) { round ->
            NeuralSpeech(store, pace, kept).use { engine ->
                assertTrue(engine.prepare(Locale.forLanguageTag("tr"), NEURAL_VOICE + "F1"))
                val asked = SystemClock.elapsedRealtime()
                var heard = 0L
                val done = engine.enqueue(text, 1.2f) { heard = SystemClock.elapsedRealtime() - asked }
                withTimeout(60_000) { assertTrue(done.await()) }
                InstrumentationRegistry.getInstrumentation().waitForIdleSync()
                Log.i("FumihaSpeechTest", "round $round heard after $heard ms, ${kept.bytes} bytes kept")
                if (round == 0) await("Nothing was kept") { kept.bytes > 0 } else assertTrue("It was made again: $heard ms", heard in 1..400)
            }
        }
        kept.clear()
    }

    private fun await(message: String, millis: Long = 20_000, ready: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + millis
        while (SystemClock.elapsedRealtime() < end) {
            if (ready()) return
            SystemClock.sleep(80)
        }
        throw AssertionError(message)
    }

    @Test fun pdfTurnsDuringASentenceWithoutBreakingPlayback() {
        assumeTrue(NeuralVoiceStore(context).installed)
        val file = File.createTempFile("speech-turn-", ".pdf", context.filesDir.resolve("opened-books").apply { mkdirs() })
        try {
            val pdf = AndroidPdfDocument()
            try {
                val lines = listOf("The reader opened the book", "and read the story to the end.", "One more page to read.")
                lines.forEachIndexed { index, text ->
                    val page = pdf.startPage(AndroidPdfDocument.PageInfo.Builder(600, 800, index + 1).create())
                    page.canvas.drawText(text, 32f, 185f, Paint().apply { textSize = 28f })
                    pdf.finishPage(page)
                }
                file.outputStream().use(pdf::writeTo)
            } finally {
                pdf.close()
            }
            val uri = FileProvider.getUriForFile(context, context.packageName + ".opened-books", file)
            val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf")
                .setClass(context, ReadingActivity::class.java).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ActivityScenario.launch<ReadingActivity>(intent).use { scenario ->
                lateinit var model: ReadingModel
                scenario.onActivity { model = ViewModelProvider(it)[ReadingModel::class.java] }
                await("PDF did not open") { model.state.b("r.ttsSupported") }
                scenario.onActivity { model.dispatch("tts") }
                await("First page did not start") { model.state.s("r.ttsSentence").contains("opened") }
                val sentence = model.state.s("r.ttsSentence")
                assertTrue(sentence, sentence.contains("story"))
                assertEquals(1, model.state.i("r.page"))
                await("Did not turn to the continuation") { model.state.i("r.page") == 2 && model.textFocus?.page == 2 }
                assertEquals(sentence, model.state.s("r.ttsSentence"))
                assertTrue(model.state.b("r.tts"))
                await("Did not reach the following page") { model.state.i("r.page") == 3 }
                assertTrue(model.state.s("r.ttsSentence").contains("more"))
                assertTrue(!model.state.b("r.canReturn"))
                scenario.onActivity { model.dispatch("tts") }
            }
        } finally {
            file.delete()
        }
    }

    /** Run with the phone in English: the book's own words say that it is Turkish. */
    @Test fun aTurkishPdfIsReadInTurkishWhateverThePhoneSpeaks() {
        assumeTrue(NeuralVoiceStore(context).installed)
        val file = File.createTempFile("speech-tr-", ".pdf", context.filesDir.resolve("opened-books").apply { mkdirs() })
        try {
            val pdf = AndroidPdfDocument()
            try {
                val page = pdf.startPage(AndroidPdfDocument.PageInfo.Builder(600, 800, 1).create())
                listOf(
                    "Yaşlı adam cebinden küçük bir defter çıkardı.", "İçinde yıllar boyunca gördüğü rüzgârların", "adları yazılıydı, ama çocuk bunu anlamadı",
                    "ve denize baktı. Sonra lambayı yaktı, kendine", "yeni bir sayfa açtı ve uzun uzun bekledi.", "Kimse bu kadar sessiz bir gece görmemişti.",
                ).forEachIndexed { i, text -> page.canvas.drawText(text, 32f, 120f + i * 34, Paint().apply { textSize = 24f }) }
                pdf.finishPage(page)
                file.outputStream().use(pdf::writeTo)
            } finally {
                pdf.close()
            }
            val uri = FileProvider.getUriForFile(context, context.packageName + ".opened-books", file)
            val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf")
                .setClass(context, ReadingActivity::class.java).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ActivityScenario.launch<ReadingActivity>(intent).use { scenario ->
                lateinit var model: ReadingModel
                scenario.onActivity { model = ViewModelProvider(it)[ReadingModel::class.java] }
                await("PDF did not open") { model.state.b("r.ttsSupported") }
                scenario.onActivity { model.dispatch("tts") }
                await("Nothing was read") { model.state.s("r.ttsSentence").isNotBlank() }
                Log.i("FumihaSpeechTest", "phone ${context.resources.configuration.locales[0]}, read in ${model.state.s("r.ttsLanguage")}")
                assertEquals("tr", model.state.s("r.ttsLanguage"))
                scenario.onActivity { model.dispatch("tts") }
            }
        } finally {
            file.delete()
        }
    }

    /** With a voice of the device chosen and none there for the book, reading ended before it began. */
    @Test fun theNaturalVoiceReadsWhatTheDeviceHasNoVoiceFor() {
        assumeTrue(NeuralVoiceStore(context).installed)
        assumeTrue(runBlocking { OfflineSpeech(context).use { !it.speaks(Locale.forLanguageTag("tr")) } })
        val preferences = context.getSharedPreferences("reading", Context.MODE_PRIVATE)
        val before = preferences.getString(SPEECH_VOICE, null)
        val file = File.createTempFile("read-aloud-", ".txt", context.filesDir.resolve("opened-books").apply { mkdirs() })
        try {
            preferences.edit().putString(SPEECH_VOICE, DEVICE_VOICE).commit()
            file.writeText("Sokağın sonunda durdu ve bir süre bekledi. Yeni bir kitap aldı. Sonra eve doğru yürüdü. ".repeat(12))
            val uri = FileProvider.getUriForFile(context, context.packageName + ".opened-books", file)
            val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "text/plain")
                .setClass(context, ReadingActivity::class.java).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ActivityScenario.launch<ReadingActivity>(intent).use { scenario ->
                lateinit var model: ReadingModel
                scenario.onActivity { model = ViewModelProvider(it)[ReadingModel::class.java] }
                await("Book was not opened") { model.state.b("r.ttsSupported") }
                scenario.onActivity { model.dispatch("tts") }
                await("Nothing was read") { model.state.s("r.ttsSentence").isNotBlank() }
                scenario.onActivity { model.dispatch("tts") }
            }
        } finally {
            preferences.edit().putString(SPEECH_VOICE, before).commit()
            file.delete()
        }
    }

    @Test fun readerPublishesMediaControlsAndContinuesWhenHidden() {
        if (!NeuralVoiceStore(context).installed) {
            // The book below is Turkish, whatever language the device speaks.
            assumeTrue(runBlocking { OfflineSpeech(context).use { it.prepare(Locale.forLanguageTag("tr"), "") } })
        }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        // A fresh install may not show notifications yet; the reader asks for it, the test does not wait for a person.
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        }
        val device = UiDevice.getInstance(instrumentation)
        val screenOff = InstrumentationRegistry.getArguments().getString("screenOff") == "true"
        val file = File.createTempFile("read-aloud-", ".txt", context.filesDir.resolve("opened-books").apply { mkdirs() })
        val notifications = context.getSystemService(NotificationManager::class.java)
        fun card() = notifications.activeNotifications.map { it.notification }.firstOrNull {
            it.category == Notification.CATEGORY_TRANSPORT
        }
        try {
            file.writeText("Sokağın sonunda durdu. Yeni bir kitap aldı. Sonra eve doğru yürüdü. ".repeat(12))
            val uri = FileProvider.getUriForFile(context, context.packageName + ".opened-books", file)
            val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "text/plain")
                .setClass(context, ReadingActivity::class.java).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ActivityScenario.launch<ReadingActivity>(intent).use { scenario ->
                lateinit var model: ReadingModel
                scenario.onActivity { model = ViewModelProvider(it)[ReadingModel::class.java] }
                await("Book was not opened") { model.state.b("r.ttsSupported") }
                scenario.onActivity { model.dispatch("tts") }
                await("Media notification did not appear") { card() != null }
                val notification = checkNotNull(card())
                assertEquals(4, notification.actions.size)
                @Suppress("DEPRECATION")
                val token = checkNotNull(notification.extras.getParcelable<MediaSession.Token>(Notification.EXTRA_MEDIA_SESSION))
                val controller = MediaController(context, token)
                assertTrue(!controller.metadata?.description?.title.isNullOrBlank())
                assertNull(notification.getLargeIcon())
                assertNull(controller.metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART))
                assertEquals(PlaybackState.STATE_PLAYING, controller.playbackState?.state)
                if (screenOff) device.sleep() else device.pressHome()
                await("First sentence was not started") { model.state.s("r.ttsSentence").isNotBlank() }
                val first = model.state.s("r.ttsSentence")
                await("Speech stopped behind the reader") { model.state.s("r.ttsSentence") != first && model.state.b("r.tts") }
                controller.transportControls.pause()
                await("Pause was not applied") { model.state.b("r.ttsPaused") && controller.playbackState?.state == PlaybackState.STATE_PAUSED }
                controller.transportControls.play()
                await("Play was not applied") { !model.state.b("r.ttsPaused") && controller.playbackState?.state == PlaybackState.STATE_PLAYING }
                controller.transportControls.skipToPrevious()
                await("Previous sentence was not replayed") { model.state.s("r.ttsSentence") == first }
                controller.transportControls.skipToNext()
                await("Next sentence was not played") { model.state.s("r.ttsSentence") != first && model.state.b("r.tts") }
                if (screenOff) {
                    assertTrue(!device.isScreenOn)
                    device.wakeUp()
                }
                controller.transportControls.stop()
                await("Media notification was not removed") { !model.state.b("r.tts") && card() == null }
                instrumentation.waitForIdleSync()
            }
        } finally {
            if (screenOff && !device.isScreenOn) device.wakeUp()
            file.delete()
        }
    }

    @Test fun readAloudNotificationShowsBookCoverWhenAvailable() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        }
        val preferences = context.getSharedPreferences("reading", Context.MODE_PRIVATE)
        val beforeVoice = preferences.getString(SPEECH_VOICE, null)
        val beforeEngine = preferences.getString(SPEECH_ENGINE, null)
        val file = File.createTempFile("read-aloud-cover-", ".pdf", context.filesDir.resolve("opened-books").apply { mkdirs() })
        val notifications = context.getSystemService(NotificationManager::class.java)
        fun card() = notifications.activeNotifications.map { it.notification }.firstOrNull {
            it.category == Notification.CATEGORY_TRANSPORT
        }
        try {
            preferences.edit()
                .putString(SPEECH_VOICE, SecondSpeechEngine.VOICE)
                .putString(SPEECH_ENGINE, context.packageName + ".test")
                .commit()
            val pdf = AndroidPdfDocument()
            try {
                val page = pdf.startPage(AndroidPdfDocument.PageInfo.Builder(600, 800, 1).create())
                page.canvas.drawText("Sokağın sonunda durdu. Yeni bir kitap aldı. Sonra eve doğru yürüdü.", 32f, 185f, Paint().apply { textSize = 24f })
                pdf.finishPage(page)
                file.outputStream().use(pdf::writeTo)
            } finally {
                pdf.close()
            }
            val uri = FileProvider.getUriForFile(context, context.packageName + ".opened-books", file)
            val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf")
                .setClass(context, ReadingActivity::class.java).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ActivityScenario.launch<ReadingActivity>(intent).use { scenario ->
                lateinit var model: ReadingModel
                scenario.onActivity { model = ViewModelProvider(it)[ReadingModel::class.java] }
                await("PDF did not open") { model.state.b("r.ttsSupported") }
                scenario.onActivity { model.dispatch("tts") }
                await("Media notification cover did not appear") { card()?.getLargeIcon() != null }
                val notification = checkNotNull(card())
                assertNotNull(notification.getLargeIcon())
                @Suppress("DEPRECATION")
                val token = checkNotNull(notification.extras.getParcelable<MediaSession.Token>(Notification.EXTRA_MEDIA_SESSION))
                val controller = MediaController(context, token)
                await("Media session artwork did not appear") {
                    controller.metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) != null
                }
                assertNotNull(controller.metadata?.description?.iconBitmap)
                controller.transportControls.stop()
                await("Media notification was not removed") { !model.state.b("r.tts") && card() == null }
                instrumentation.waitForIdleSync()
            }
        } finally {
            preferences.edit()
                .putString(SPEECH_VOICE, beforeVoice)
                .putString(SPEECH_ENGINE, beforeEngine)
                .commit()
            file.delete()
        }
    }
}
