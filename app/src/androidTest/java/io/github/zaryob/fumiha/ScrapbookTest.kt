package io.github.zaryob.fumiha
import io.github.zaryob.fumiha.pdf.PdfDocument
import io.github.zaryob.fumiha.pdf.PdfViewport

import io.github.zaryob.fumiha.reader.R as ReaderR
import android.app.Application
import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.pdf.PdfDocument as AndroidPdfDocument
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zaryob.fumiha.data.LibraryDatabase
import io.github.zaryob.fumiha.data.LibraryRepository
import io.github.zaryob.fumiha.data.NotePaperTemplate
import io.github.zaryob.fumiha.data.StudyNoteEntry
import io.github.zaryob.fumiha.engine.DatedPlanner
import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.engine.datedTemplate
import io.github.zaryob.fumiha.engine.toLocalDate
import io.github.zaryob.fumiha.state.DemoStroke
import io.github.zaryob.fumiha.state.encodeStudyInk
import io.github.zaryob.fumiha.core.ui.LocalCustomTemplateBitmap
import io.github.zaryob.fumiha.core.ui.PrototypeTheme
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScrapbookTest {
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    @get:Rule val compose = createComposeRule()
    @get:Rule val files = TemporaryFolder(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir)

    @Test fun migratesLegacyHandwritingFromBothJsonAndPipeFormats() {
        val jsonInk = JSONArray().put(
            JSONObject()
                .put("w", 3.0)
                .put("c", JSONObject.NULL)
                .put("pts", "100,100 900,1333")
                .put("paperAspect", 4.5),
        ).toString()
        val pipeInk = encodeStudyInk(
            listOf(DemoStroke(w = 4f, c = "#2E5E8E", pts = "50,200 450,800", paperAspect = 1.5f)),
        )
        val entries = listOf(
            StudyNoteEntry(
                id = "e1",
                notebookId = "nb-1",
                kind = "sketch",
                quote = "İlk alıntı",
                body = "Kenar notu",
                bookId = "b1",
                bookTitle = "Deneme",
                page = 12,
                inkPayload = jsonInk,
                createdAt = 100L,
            ),
            StudyNoteEntry(
                id = "e2",
                notebookId = "nb-1",
                kind = "ink",
                inkPayload = pipeInk,
                createdAt = 90L,
            ),
        )

        val pages = pagesFromEntries(entries)
        val strokes = pages.flatMap { it.strokes }
        assertEquals(2, strokes.size)
        assertEquals("#1E1D1B", strokes[0].color)
        assertEquals("#2E5E8E", strokes[1].color)
        assertTrue(strokes.all { s -> s.width >= 2f && s.points.all { (x, y) -> x in 0f..SCRAP_WIDTH && y in 0f..SCRAP_HEIGHT } })
        val quoteBottom = pages.first().items.first { it.isQuote }.bottom
        val textItem = pages.first().items.first { !it.isQuote }
        assertTrue(textItem.y > quoteBottom)
        assertTrue(strokes[0].top > textItem.bottom)
    }

    @Test fun deletedMovedAndCopiedPagesSurviveReopeningAndUndo() = runBlocking(Dispatchers.Main) {
        val job = SupervisorJob()
        val scope = CoroutineScope(Dispatchers.Main.immediate + job)
        // Behaves as the database does: an empty payload deletes the page's row.
        val storage = sortedMapOf<Int, String>()
        var rearranged = 0
        fun controller() = ScrapbookController(
            scope = scope,
            loadPages = { storage.map { it.key to it.value } },
            loadLegacy = { emptyList() },
            savePages = { _, pages -> for ((page, payload) in pages) if (payload.isEmpty()) storage.remove(page) else storage[page] = payload },
            loadPosition = { 0 },
            savePosition = { _, _ -> },
            onStorageError = { throw it },
            onPagesRearranged = { rearranged++ },
        )
        suspend fun ScrapbookController.openLoaded() {
            open("nb-1", reload = true)
            withTimeout(2_000) { while (!loaded) delay(10) }
        }
        fun ScrapbookController.names() = pages.map { page -> page.items.joinToString { it.text } }

        try {
            val book = controller()
            book.openLoaded()
            book.edit { it.placed(ScrapItem("q-a", "quote", 0f, 0f, 400f, "A"), 60f, 60f) }
            book.addPage()
            book.edit { it.placed(ScrapItem("q-b", "quote", 0f, 0f, 400f, "B"), 60f, 60f) }
            book.addPage()
            book.edit { it.placed(ScrapItem("q-c", "quote", 0f, 0f, 400f, "C"), 60f, 60f) }
            book.awaitWrites()
            assertEquals(listOf(0, 1, 2), storage.keys.toList())

            book.deletePage(1)
            assertEquals(listOf("A", "C"), book.names())
            assertEquals(1, book.pageIndex)
            book.awaitWrites()
            assertEquals("The last page's row is gone", listOf(0, 1), storage.keys.toList())

            book.movePage(1, 0)
            book.duplicatePage(0)
            assertEquals(listOf("C", "C", "A"), book.names())
            assertEquals(1, book.pageIndex)
            assertTrue(book.pages[0].items.single().id != book.pages[1].items.single().id)
            book.awaitWrites()

            val reopened = controller()
            reopened.openLoaded()
            assertEquals(listOf("C", "C", "A"), reopened.names())

            book.undo()
            assertEquals(listOf("C", "A"), book.names())
            book.undo()
            assertEquals(listOf("A", "C"), book.names())
            book.undo()
            assertEquals(listOf("A", "B", "C"), book.names())
            book.awaitWrites()
            assertEquals(listOf(0, 1, 2), storage.keys.toList())
            assertTrue(rearranged >= 6)

            // The only page left is never deleted.
            book.deletePage(0); book.deletePage(0); book.deletePage(0)
            assertEquals(1, book.pages.size)
        } finally {
            scope.cancel()
        }
    }

    @Test fun rapidEditsNeverCancelInFlightWrites() = runBlocking(Dispatchers.Main) {
        val job = SupervisorJob()
        val scope = CoroutineScope(Dispatchers.Main.immediate + job)
        val storage = linkedMapOf<String, MutableMap<Int, String>>()
        val firstWriteStarted = CompletableDeferred<Unit>()
        val allowFirstWriteToFinish = CompletableDeferred<Unit>()
        var writeCount = 0
        var cancelled = false
        val controller = ScrapbookController(
            scope = scope,
            loadPages = { id -> storage[id].orEmpty().entries.sortedBy { it.key }.map { it.key to it.value } },
            loadLegacy = { emptyList() },
            savePages = { id, pages ->
                writeCount++
                if (writeCount == 1) {
                    firstWriteStarted.complete(Unit)
                    try {
                        allowFirstWriteToFinish.await()
                    } catch (e: Throwable) {
                        cancelled = true
                        throw e
                    }
                }
                val map = storage.getOrPut(id) { linkedMapOf() }
                for ((page, payload) in pages) map[page] = payload
            },
            loadPosition = { 0 },
            savePosition = { _, _ -> },
            onStorageError = { throw it },
        )

        try {
            controller.open("nb-1")
            withTimeout(2_000) {
                while (!controller.loaded) delay(10)
            }
            controller.edit { it.placed(ScrapItem("q1", "quote", 0f, 0f, 400f, "First"), 60f, 60f) }
            controller.flush()
            firstWriteStarted.await()

            val textId = controller.addText(60f, 220f)
            controller.edit(remember = false) { page ->
                page.copy(items = page.items.map { if (it.id == textId) it.copy(text = "Hızlı") else it })
            }
            controller.edit(remember = false) { page ->
                page.copy(items = page.items.map { if (it.id == textId) it.copy(text = "Hızlı düzenleme") else it })
            }
            controller.finishEditing()
            controller.flush()

            allowFirstWriteToFinish.complete(Unit)
            controller.awaitWrites()

            assertFalse("In-flight write was cancelled", cancelled)
            val saved = decodeScrapPage(storage["nb-1"]!![0]!!)
            assertEquals(listOf("First", "Hızlı düzenleme"), saved.items.map { it.text })
        } finally {
            scope.cancel()
        }
    }

    @Test fun aPageStillWaitingWhenTheScreenGoesIsSaved() = runBlocking(Dispatchers.Main) {
        val screen = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
        val saving = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
        val storage = sortedMapOf<Int, String>()
        val controller = ScrapbookController(
            scope = screen,
            savingScope = saving,
            loadPages = { storage.map { it.key to it.value } },
            loadLegacy = { emptyList() },
            // Slow enough that the screen is gone before the page is written.
            savePages = { _, pages -> delay(150); for ((page, payload) in pages) storage[page] = payload },
            loadPosition = { 0 },
            savePosition = { _, _ -> },
            onStorageError = { throw it },
        )
        try {
            controller.open("nb-leaving", reload = true)
            withTimeout(2_000) { while (!controller.loaded) delay(10) }
            controller.edit { it.placed(ScrapItem("q-last", "quote", 0f, 0f, 400f, "Son satır"), 60f, 60f) }
            // Leaving the notebook: what waits is handed over, and the screen's own scope ends at once.
            controller.flush()
            screen.cancel()
            withTimeout(2_000) { while (storage.isEmpty()) delay(10) }
            assertTrue(storage.values.single().contains("Son satır"))
        } finally {
            screen.cancel()
            saving.cancel()
        }
    }

    @Test fun deletingEditedNotebookBeforeSaveDropsPendingWrites(): Unit = runBlocking(Dispatchers.Main) {
        val model = ReadingModel(context.applicationContext as Application, SavedStateHandle())
        withTimeout(5_000) {
            while (!model.scrapbook.loaded) delay(25)
        }
        val title = "Silinecek-${UUID.randomUUID()}"
        model.dispatch("noteCreate:$title")
        withTimeout(5_000) {
            while (true) {
                val id = model.state.studyNotebooks().firstOrNull { it.title == title }?.id
                if (id != null && model.scrapbook.notebookId == id && model.scrapbook.loaded) break
                delay(25)
            }
        }
        val createdId = model.state.studyNotebooks().first { it.title == title }.id
        model.scrapbook.edit { it.placed(ScrapItem("q-del", "quote", 0f, 0f, 400f, "Temp"), 60f, 60f) }
        // Immediately delete before the 400ms debounce timer fires.
        model.dispatch("noteDelete:$createdId")
        withTimeout(5_000) {
            while (model.state.studyNotebooks().any { it.id == createdId } || !model.scrapbook.loaded) delay(25)
        }
        delay(500)
        model.scrapbook.awaitWrites()
        assertFalse(model.state.s("msg") == context.getString(R.string.scrap_storage_error))
    }

    @Test fun aWaitingQuoteFollowsTheReaderToAnotherNotebookAndIsPlacedOnlyThere() = runBlocking(Dispatchers.Main) {
        val job = SupervisorJob()
        val scope = CoroutineScope(Dispatchers.Main.immediate + job)
        val storage = mutableMapOf<String, MutableMap<Int, String>>()
        val placedIn = mutableListOf<String>()
        val controller = ScrapbookController(
            scope = scope,
            loadPages = { id -> storage[id].orEmpty().entries.sortedBy { it.key }.map { it.key to it.value } },
            loadLegacy = { emptyList() },
            savePages = { id, pages -> storage.getOrPut(id) { mutableMapOf() }.putAll(pages) },
            loadPosition = { 0 },
            savePosition = { _, _ -> },
            onStorageError = { throw it },
            onPlaced = { id, _, _ -> placedIn += id },
        )
        try {
            controller.open("nb-first")
            withTimeout(2_000) { while (!controller.loaded) delay(10) }
            val quote = ScrapItem("q-wait", "quote", 0f, 0f, 400f, "A quote waiting for its notebook")
            controller.pending = quote

            // Choosing another notebook keeps the quote waiting, and a touch right then places nothing.
            controller.open("nb-second")
            assertEquals(quote, controller.pending)
            withTimeout(2_000) { while (!controller.loaded) delay(10) }
            assertFalse(controller.acceptsPlacementTap(android.os.SystemClock.uptimeMillis()))
            assertTrue(controller.acceptsPlacementTap(android.os.SystemClock.uptimeMillis() + ScrapbookController.PLACEMENT_HOLD_MS))

            controller.placeAuto()
            assertNull(controller.pending)
            assertEquals(listOf("nb-second"), placedIn)
            assertTrue(controller.page.items.any { it.id == "q-wait" })
            controller.flush()
            controller.open("nb-first")
            withTimeout(2_000) { while (!controller.loaded) delay(10) }
            assertTrue("the first notebook stays without the quote", controller.page.items.none { it.id == "q-wait" })
        } finally {
            job.cancel()
        }
    }

    @Test fun redoBringsBackWhatWasUndoneUntilSomethingNewIsDone() = runBlocking(Dispatchers.Main) {
        val job = SupervisorJob()
        val scope = CoroutineScope(Dispatchers.Main.immediate + job)
        val controller = ScrapbookController(
            scope = scope,
            loadPages = { emptyList() },
            loadLegacy = { emptyList() },
            savePages = { _, _ -> },
            loadPosition = { 0 },
            savePosition = { _, _ -> },
            onStorageError = { throw it },
        )
        try {
            controller.open("nb-redo")
            withTimeout(2_000) { while (!controller.loaded) delay(10) }
            controller.edit { it.placed(ScrapItem("q1", "quote", 0f, 0f, 400f, "One"), 60f, 60f) }
            controller.edit { it.placed(ScrapItem("q2", "quote", 0f, 0f, 400f, "Two"), 60f, 400f) }
            assertFalse(controller.canRedo)

            controller.undo()
            controller.undo()
            assertTrue(controller.page.items.isEmpty())
            assertTrue(controller.canRedo)
            controller.redo()
            assertEquals(listOf("q1"), controller.page.items.map { it.id })
            controller.redo()
            assertEquals(listOf("q1", "q2"), controller.page.items.map { it.id })
            assertFalse(controller.canRedo)
            assertTrue(controller.canUndo)

            // A page taken out comes back with undo and goes again with redo.
            controller.addPage()
            controller.deletePage()
            assertEquals(1, controller.pages.size)
            controller.undo()
            assertEquals(2, controller.pages.size)
            controller.redo()
            assertEquals(1, controller.pages.size)

            // Something new after an undo ends the way forward.
            controller.undo()
            controller.goTo(0)
            controller.edit { it.placed(ScrapItem("q3", "quote", 0f, 0f, 400f, "Three"), 60f, 700f) }
            assertFalse(controller.canRedo)
            controller.redo()
            assertEquals(2, controller.pages.size)
        } finally {
            scope.cancel()
        }
    }

    @Test fun undoSkipsUntouchedCheckpointAndCancelledBlankBox() = runBlocking(Dispatchers.Main) {
        val job = SupervisorJob()
        val scope = CoroutineScope(Dispatchers.Main.immediate + job)
        val controller = ScrapbookController(
            scope = scope,
            loadPages = { emptyList() },
            loadLegacy = { emptyList() },
            savePages = { _, _ -> },
            loadPosition = { 0 },
            savePosition = { _, _ -> },
            onStorageError = { throw it },
        )
        try {
            controller.open("nb-undo")
            withTimeout(2_000) {
                while (!controller.loaded) delay(10)
            }
            controller.edit { it.placed(ScrapItem("q1", "quote", 0f, 0f, 400f, "Quote"), 60f, 60f) }
            controller.checkpoint()
            controller.addText(60f, 240f)
            controller.finishEditing()

            assertTrue(controller.canUndo)
            controller.undo()
            assertTrue(controller.page.items.isEmpty())
            assertFalse(controller.canUndo)
        } finally {
            scope.cancel()
        }
    }

    @Test fun databaseStudyNotebookEntryCountCountsFreeFormPageItems() {
        val name = "scrap-count-${UUID.randomUUID()}.db"
        try {
            LibraryDatabase(context, name).use { db ->
                val nb = db.createStudyNotebook("nb-free", "Serbest", NotePaperTemplate.DOT, null, 10L)
                val page = ScrapPage(
                    items = listOf(
                        ScrapItem("q1", "quote", 60f, 60f, 460f, "Birinci alıntı"),
                        ScrapItem("t1", "text", 60f, 240f, 460f, "Kısa not"),
                    ),
                    strokes = listOf(ScrapStroke("s1", 3f, "#1E1D1B", listOf(500f to 100f, 600f to 150f))),
                )
                db.saveStudyPages(nb.id, listOf(0 to page.encode()), 20L)
                assertEquals(3, db.studyNotebooks().single().entryCount)
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test fun notebookInkCanBeUndoneAfterTheNativePenLetsGo(): Unit = runBlocking {
        val model = withContext(Dispatchers.Main) {
            ReadingModel(context.applicationContext as Application, SavedStateHandle()).also { m ->
                withTimeout(5_000) { while (!m.scrapbook.loaded) delay(25) }
                m.scrapbook.mode = "pen"
                m.scrapbook.nativePen = true
            }
        }
        val book = model.scrapbook
        val before = book.page.strokes
        compose.setContent {
            PrototypeTheme(labels = false, leftHand = false, dispatch = model::dispatch) {
                ScrapbookPane(model, model.state.update("r.pen.tool" to "pen"), "split", Modifier.fillMaxSize(), model::dispatch)
            }
        }
        fun draw() = compose.onNodeWithTag("scrapbook-sheet").performTouchInput {
            swipe(Offset(width * .25f, height * .35f), Offset(width * .7f, height * .45f))
        }
        draw()
        compose.runOnIdle {
            assertEquals(before, book.page.strokes)
            book.nativePen = false
        }
        draw()
        compose.runOnIdle {
            val after = book.page.strokes
            assertEquals(before.size + 1, after.size)
            assertEquals("pen", after.last().kind)
            assertEquals(250f, after.last().left, 2f)
            book.undo()
            assertEquals(before, book.page.strokes)
            book.redo()
            assertEquals(after, book.page.strokes)
            book.undo()
        }
    }

    @Test fun horizontalDragFromHighlightsShowsDashedPreviewAndDropsAtTargetPoint(): Unit = runBlocking {
        val model = withContext(Dispatchers.Main) {
            ReadingModel(context.applicationContext as Application, SavedStateHandle()).also { m ->
                withTimeout(5_000) {
                    while (!m.scrapbook.loaded) delay(25)
                }
            }
        }
        val quote = ScrapItem("hl-1", "quote", 0f, 0f, 460f, "Sürüklenen pasaj", bookKey = "b1", bookTitle = "Atlas", page = 14)

        compose.setContent {
            PrototypeTheme(labels = false, leftHand = false, dispatch = model::dispatch) {
                Row(Modifier.size(960.dp, 620.dp)) {
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        ScrapbookDragHandle(model.scrapbook, quote, onClick = {})
                    }
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        ScrapbookPane(model, model.state, "split", Modifier.fillMaxSize(), model::dispatch)
                    }
                }
            }
        }

        compose.onNodeWithTag("scrapbook-sheet").assertIsDisplayed()
        val sheetBounds = compose.onNodeWithTag("scrapbook-sheet").fetchSemanticsNode().boundsInRoot
        val gripNode = compose.onNodeWithTag("scrapbook-drag-grip").fetchSemanticsNode()
        val gripCenter = gripNode.boundsInRoot.center
        val targetX = sheetBounds.left + sheetBounds.width * 0.45f
        val targetY = sheetBounds.top + sheetBounds.height * 0.60f

        compose.onNodeWithTag("scrapbook-drag-grip").performTouchInput {
            down(Offset(width / 2f, height / 2f))
            moveBy(Offset(20f, 0f))
            moveBy(Offset(targetX - gripCenter.x - 20f, targetY - gripCenter.y))
        }
        compose.waitForIdle()
        compose.onNodeWithTag("scrapbook-drop-preview").assertIsDisplayed()

        // Dragging back off the sheet must dismiss the preview; dragging back and releasing drops it.
        compose.onNodeWithTag("scrapbook-drag-grip").performTouchInput {
            moveBy(Offset(-(targetX - gripCenter.x), 0f))
        }
        compose.waitForIdle()
        assertTrue(compose.onAllNodes(hasTestTag("scrapbook-drop-preview")).fetchSemanticsNodes().isEmpty())

        compose.onNodeWithTag("scrapbook-drag-grip").performTouchInput {
            moveBy(Offset(targetX - gripCenter.x, 0f))
            up()
        }
        compose.waitForIdle()

        withContext(Dispatchers.Main) {
            val placed = model.scrapbook.page.items.last { it.text == "Sürüklenen pasaj" }
            assertTrue("Expected x away from default margin, was ${placed.x}", placed.x > 200f)
            assertTrue("Expected y near drop point, was ${placed.y}", placed.y > 400f)
            model.scrapbook.edit { it.without(setOf(placed.id)) }
            model.scrapbook.awaitWrites()
        }
    }

    @Test fun activeSelectionDragQuoteLiveNoteSyncAndScrapbookExportWork(): Unit = runBlocking(Dispatchers.Main) {
        val dir = context.filesDir.resolve("opened-books/scrap-model-${UUID.randomUUID()}").apply { mkdirs() }
        val pdfFile = dir.resolve("atlas.pdf")
        val doc = AndroidPdfDocument()
        try {
            val page = doc.startPage(AndroidPdfDocument.PageInfo.Builder(600, 800, 1).create())
            page.canvas.drawColor(AndroidColor.WHITE)
            page.canvas.drawText("Venediklilere", 60f, 120f, Paint().apply { color = AndroidColor.BLACK; textSize = 32f })
            doc.finishPage(page)
            pdfFile.outputStream().use(doc::writeTo)
        } finally {
            doc.close()
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.opened-books", pdfFile)
        val repository = LibraryRepository.get(context)
        val book = repository.openFile(uri, "application/pdf")
        val exportFile = files.newFile("export.md")
        val model = ReadingModel(context.applicationContext as Application, SavedStateHandle())
        var createdNbId: String? = null
        try {
            withTimeout(5_000) {
                while (model.state.books.none { it.t == book.title } || !model.scrapbook.loaded) delay(25)
            }
            val nbTitle = "ExportTest-${UUID.randomUUID()}"
            model.dispatch("noteCreate:$nbTitle")
            withTimeout(5_000) {
                while (true) {
                    val id = model.state.studyNotebooks().firstOrNull { it.title == nbTitle }?.id
                    if (id != null && model.scrapbook.notebookId == id && model.scrapbook.loaded) break
                    delay(25)
                }
            }
            createdNbId = model.state.studyNotebooks().first { it.title == nbTitle }.id

            val uiId = model.state.books.first { it.t == book.title }.id
            model.dispatch("open:$uiId")
            withTimeout(5_000) {
                while (model.document == null || model.state.b("r.loading")) delay(25)
            }
            val pdf = model.document as PdfDocument
            val viewport = PdfViewport(1, 600, 800, "fit", 1f, 0, 0)
            val frame = checkNotNull(pdf.render(viewport))
            model.onPdfPageRendered(pdf, viewport, frame, 1)

            // Active selection in split mode must expose a drag quote.
            model.dispatch("reader:select:60:100:240:140")
            withTimeout(5_000) {
                while (model.state.s("r.tool.mode") != "selection") delay(25)
            }
            model.dispatch("split:text")
            assertNotNull("Active selection should be draggable in split notebook mode", model.activeScrapDragQuote())

            // Stage via Add to notebook, place it, add text + ink, and verify LiveNoteCard save syncs too.
            model.dispatch("scrapAdd:split")
            assertNotNull(model.scrapbook.pending)
            model.scrapbook.placeAuto()
            val textId = model.scrapbook.addText(60f, 320f)
            model.scrapbook.edit(remember = false) { page ->
                page.copy(items = page.items.map { if (it.id == textId) it.copy(text = "Kısa değerlendirme") else it })
            }
            model.scrapbook.finishEditing()
            model.scrapbook.edit {
                it.copy(strokes = it.strokes + ScrapStroke("s-exp", 3f, "#1E1D1B", listOf(100f to 500f, 300f to 540f)))
            }

            // LiveNoteCard save into the open scrapbook notebook must place into scrapbook directly.
            model.dispatch("liveOpen:Canlı alıntı")
            model.dispatch("liveText:Canlı yorum")
            model.dispatch("liveSave")
            assertTrue(model.scrapbook.page.items.any { it.text == "Canlı alıntı" })
            assertTrue(model.scrapbook.page.items.any { it.text == "Canlı yorum" })

            // A notebook exports as PDF unless another format was chosen.
            val pdfExport = files.newFile("export.pdf")
            assertNotNull("Export should succeed for free-form scrapbook pages", model.beginStudyExport())
            model.finishStudyExport(Uri.fromFile(pdfExport))
            withTimeout(5_000) {
                while (pdfExport.length() == 0L) delay(25)
            }
            assertTrue(pdfExport.readBytes().decodeToString(0, 5) == "%PDF-")
            android.graphics.pdf.PdfRenderer(
                android.os.ParcelFileDescriptor.open(pdfExport, android.os.ParcelFileDescriptor.MODE_READ_ONLY),
            ).use { assertEquals("A page of the PDF for each page of the notebook", model.scrapbook.pages.size, it.pageCount) }

            model.dispatch("set:opt.exp:md")
            assertNotNull(model.beginStudyExport())
            model.finishStudyExport(Uri.fromFile(exportFile))
            withTimeout(5_000) {
                while (exportFile.length() == 0L) delay(25)
            }
            val markdown = exportFile.readText()
            assertTrue(markdown, markdown.contains("Venediklilere"))
            assertTrue(markdown, markdown.contains("Kısa değerlendirme"))
            assertTrue(markdown, markdown.contains("Canlı alıntı"))
            assertTrue(markdown, markdown.contains("<svg"))
        } finally {
            model.dispatch("set:opt.exp:pdf")
            createdNbId?.let { model.dispatch("noteDelete:$it") }
            repository.hide(setOf(book.id))
            dir.deleteRecursively()
        }
    }

    @Test fun aPensNibPressureAndTiltSurviveSaving() {
        val written = penStroke("s", 6f, "#1E1D1B", "pencil", listOf(
            InkSample(10f, 20f, 0.25f, 12, -7), InkSample(30f, 40f, null), InkSample(50f, 60f, 1f)))
        val plain = ScrapStroke("old", 3f, "#1E1D1B", listOf(1f to 2f, 3f to 4f))

        val read = decodeScrapPage(ScrapPage(strokes = listOf(written, plain)).encode()).strokes

        assertEquals(listOf(written, plain), read)
    }

    @Test fun templatePickerAppliesPerPageWithUndoAndWholeNotebookDefault(): Unit = runBlocking {
        val model = withContext(Dispatchers.Main) {
            ReadingModel(context.applicationContext as Application, SavedStateHandle()).also { m ->
                withTimeout(5_000) { while (!m.scrapbook.loaded) delay(25) }
            }
        }
        val title = "Kagit-${UUID.randomUUID()}"
        var createdId: String? = null
        try {
            withContext(Dispatchers.Main) {
                model.dispatch("noteCreate:$title")
                withTimeout(5_000) {
                    while (true) {
                        val id = model.state.studyNotebooks().firstOrNull { it.title == title }?.id
                        if (id != null && model.scrapbook.notebookId == id && model.scrapbook.loaded) break
                        delay(25)
                    }
                }
                createdId = model.state.studyNotebooks().first { it.title == title }.id
            }
            compose.setContent {
                PrototypeTheme(labels = false, leftHand = false, dispatch = model::dispatch) {
                    ScrapbookPane(model, model.state, "full", Modifier.size(800.dp, 1000.dp), model::dispatch)
                }
            }
            // The papers are on the look page of the notebook's menu, which the status line opens.
            compose.onNodeWithTag("scrapbook-status-menu").performClick()
            compose.onNodeWithTag("notebook-menu-look").performClick()
            compose.onNodeWithTag("scrapbook-template-button").performClick()
            compose.onNodeWithTag("template-scope-page").assertIsDisplayed()
            compose.onNodeWithTag("scrapbook-template-cornell").performClick()
            compose.waitForIdle()
            assertEquals("cornell", model.scrapbook.page.template)
            assertEquals("dot", model.state.noteTemplate())

            compose.onNodeWithContentDescription(context.getString(ReaderR.string.scrap_undo)).performClick()
            compose.waitForIdle()
            assertNull(model.scrapbook.page.template)

            // The papers are on the look page of the notebook's menu, which the status line opens.
            compose.onNodeWithTag("scrapbook-status-menu").performClick()
            compose.onNodeWithTag("notebook-menu-look").performClick()
            compose.onNodeWithTag("scrapbook-template-button").performClick()
            compose.onNodeWithTag("template-scope-notebook").performClick()
            compose.onNodeWithTag("scrapbook-template-ruled").performClick()
            compose.waitForIdle()
            withContext(Dispatchers.Main) {
                withTimeout(5_000) { while (model.state.noteTemplate() != "ruled") delay(25) }
                assertEquals("ruled", model.state.noteTemplate())
            }

            // A page with a paper of its own keeps it, unless every page is asked to change.
            // The papers are on the look page of the notebook's menu, which the status line opens.
            compose.onNodeWithTag("scrapbook-status-menu").performClick()
            compose.onNodeWithTag("notebook-menu-look").performClick()
            compose.onNodeWithTag("scrapbook-template-button").performClick()
            compose.onNodeWithTag("template-scope-page").performClick()
            compose.onNodeWithTag("scrapbook-template-cornell").performClick()
            compose.waitForIdle()
            assertEquals("cornell", model.scrapbook.page.template)
            // The papers are on the look page of the notebook's menu, which the status line opens.
            compose.onNodeWithTag("scrapbook-status-menu").performClick()
            compose.onNodeWithTag("notebook-menu-look").performClick()
            compose.onNodeWithTag("scrapbook-template-button").performClick()
            compose.onNodeWithTag("template-scope-notebook").performClick()
            compose.onNodeWithTag("template-scope-every-page").performClick()
            compose.onNodeWithTag("scrapbook-template-grid").performClick()
            compose.waitForIdle()
            withContext(Dispatchers.Main) {
                withTimeout(5_000) { while (model.state.noteTemplate() != "grid") delay(25) }
                assertNull(model.scrapbook.page.template)
                model.scrapbook.undo()
                assertEquals("cornell", model.scrapbook.page.template)
            }
        } finally {
            createdId?.let { id -> withContext(Dispatchers.Main) { model.dispatch("noteDelete:$id"); model.dispatch("notePurge:$id"); delay(100) } }
        }
    }

    @Test fun aNewNotebookWearsTheClothAndHoldsThePaperChosenForIt(): Unit = runBlocking {
        val model = withContext(Dispatchers.Main) {
            ReadingModel(context.applicationContext as Application, SavedStateHandle()).also { m ->
                withTimeout(5_000) { while (!m.scrapbook.loaded) delay(25) }
                m.dispatch("notesIndex")
            }
        }
        val title = "Kapakli-${UUID.randomUUID()}"
        var createdId: String? = null
        try {
            compose.setContent {
                PrototypeTheme(labels = false, leftHand = false, dispatch = model::dispatch) {
                    ScrapbookPane(model, model.state, "full", Modifier.size(900.dp, 1100.dp), model::dispatch)
                }
            }
            compose.onNodeWithTag("notebook-index-new").performClick()
            compose.onNodeWithTag("notebook-create-title").performTextInput(title)
            compose.onNodeWithTag("scrapbook-template-cornell")
                .performScrollTo().assertIsDisplayed().performClick().assertIsSelected()
            compose.onNodeWithTag("cover-pattern-leaf").performClick()
            compose.onNodeWithTag("cover-color-3D7051").performClick()
            compose.onNodeWithTag("notebook-create-confirm").performClick()
            compose.waitForIdle()

            withContext(Dispatchers.Main) {
                withTimeout(5_000) {
                    while (true) {
                        val id = model.state.studyNotebooks().firstOrNull { it.title == title }?.id
                        if (id != null && model.scrapbook.notebookId == id && model.scrapbook.loaded) break
                        delay(25)
                    }
                }
                createdId = model.state.studyNotebooks().first { it.title == title }.id
                assertEquals("cornell", model.state.noteTemplate())
                assertEquals("leaf:#3D7051", model.state.studyNotebooks().first { it.title == title }.cover)
                // The cloth is the notebook's, not its first page: writing starts on paper at once.
                assertNull(model.scrapbook.page.template)
                val id = createdId!!
                model.dispatch("noteDelete:$id")
                withTimeout(5_000) { while (model.state.deletedNotebooks().none { it.id == id }) delay(25) }
                assertTrue(model.state.studyNotebooks().none { it.id == id })
                model.dispatch("noteRestore:$id")
                withTimeout(5_000) { while (model.state.studyNotebooks().none { it.id == id }) delay(25) }
                assertEquals("leaf:#3D7051", model.state.studyNotebooks().first { it.id == id }.cover)
            }
        } finally {
            createdId?.let { id -> withContext(Dispatchers.Main) { model.dispatch("noteDelete:$id"); model.dispatch("notePurge:$id"); delay(100) } }
        }
    }

    @Test fun aNotebookOnItsSideHasWidePagesAndThePenFillsThem(): Unit = runBlocking {
        val model = withContext(Dispatchers.Main) {
            ReadingModel(context.applicationContext as Application, SavedStateHandle()).also { m ->
                withTimeout(5_000) { while (!m.scrapbook.loaded) delay(25) }
                m.dispatch("notesIndex")
            }
        }
        val title = "Yatay-${UUID.randomUUID()}"
        var createdId: String? = null
        try {
            compose.setContent {
                PrototypeTheme(labels = false, leftHand = false, dispatch = model::dispatch) {
                    ScrapbookPane(model, model.state, "full", Modifier.size(900.dp, 1100.dp), model::dispatch)
                }
            }
            compose.onNodeWithTag("notebook-index-new").performClick()
            compose.onNodeWithTag("notebook-create-title").performTextInput(title)
            compose.onNodeWithTag("notebook-orientation-landscape").performClick()
            // The papers to choose from are shown the way round the notebook will be.
            val card = compose.onNodeWithTag("scrapbook-template-dot").fetchSemanticsNode().boundsInRoot
            assertTrue("A paper for a sideways notebook lies on its side: $card", card.width > card.height)
            compose.onNodeWithTag("notebook-create-confirm").performClick()
            compose.waitForIdle()
            withContext(Dispatchers.Main) {
                withTimeout(5_000) {
                    while (true) {
                        val id = model.state.studyNotebooks().firstOrNull { it.title == title }?.id
                        if (id != null && model.scrapbook.notebookId == id && model.scrapbook.loaded && model.scrapbook.page.landscape) break
                        delay(25)
                    }
                }
                createdId = model.scrapbook.notebookId
            }
            compose.waitForIdle()
            val sheet = compose.onNodeWithTag("scrapbook-sheet").fetchSemanticsNode().boundsInRoot
            assertTrue("A page on its side is wider than tall: $sheet", sheet.width > sheet.height)
            withContext(Dispatchers.Main) {
                val book = model.scrapbook
                // The pens measure an upright sheet; their far corner is the wide sheet's far corner.
                book.commitPenStroke(
                    listOf(InkSample(0f, 0f), InkSample(1000f, 1333f)), "pen", 3f, "#1E1D1B",
                    eraseMode = null, scribbleErase = false,
                )
                assertEquals(SCRAP_HEIGHT to SCRAP_WIDTH, book.page.strokes.single().points.last())
                book.addPage()
                assertTrue(book.page.landscape)
                book.setPageLandscape(false)
                assertFalse(book.page.landscape)
            }
        } finally {
            createdId?.let { id -> withContext(Dispatchers.Main) { model.dispatch("noteDelete:$id"); model.dispatch("notePurge:$id"); delay(100) } }
        }
    }

    @Test fun aWeeklyPlannerHasAPageForEachWeekAndGoesOn(): Unit = runBlocking {
        val model = withContext(Dispatchers.Main) {
            ReadingModel(context.applicationContext as Application, SavedStateHandle()).also { m ->
                withTimeout(5_000) { while (!m.scrapbook.loaded) delay(25) }
                m.dispatch("notesIndex")
            }
        }
        val title = "Ajanda-${UUID.randomUUID()}"
        var createdId: String? = null
        try {
            compose.setContent {
                PrototypeTheme(labels = false, leftHand = false, dispatch = model::dispatch) {
                    ScrapbookPane(model, model.state, "full", Modifier.size(900.dp, 1100.dp), model::dispatch)
                }
            }
            compose.onNodeWithTag("notebook-index-new").performClick()
            compose.onNodeWithTag("notebook-create-title").performTextInput(title)
            compose.onNodeWithTag("notebook-dated-week").performClick()
            compose.onNodeWithTag("notebook-create-confirm").performClick()
            compose.waitForIdle()
            withContext(Dispatchers.Main) {
                withTimeout(5_000) {
                    while (true) {
                        val id = model.state.studyNotebooks().firstOrNull { it.title == title }?.id
                        if (id != null && model.scrapbook.notebookId == id && model.scrapbook.loaded && model.scrapbook.pages.size == 52) break
                        delay(25)
                    }
                }
                createdId = model.scrapbook.notebookId
                val weeks = model.scrapbook.pages.map { checkNotNull(datedTemplate(it.template)) }
                assertTrue(weeks.all { it.kind == DatedPlanner.WEEK })
                val weekStart = weeks.first().start.toLocalDate()
                assertTrue(java.time.LocalDate.now() in weekStart..weekStart.plusDays(6))
                model.scrapbook.addPage()
                assertEquals(weeks.last().next().id, model.scrapbook.pages.last().template)
            }
        } finally {
            createdId?.let { id -> withContext(Dispatchers.Main) { model.dispatch("noteDelete:$id"); model.dispatch("notePurge:$id"); delay(100) } }
        }
    }

    @Test fun customTemplatePdfPageChoiceResetDefaultAndCoverScopeVisibilityWork(): Unit = runBlocking {
        val pdfFile = files.newFile("custom-multi.pdf")
        val doc = AndroidPdfDocument()
        try {
            repeat(2) { idx ->
                val p = doc.startPage(AndroidPdfDocument.PageInfo.Builder(300, 400, idx + 1).create())
                p.canvas.drawColor(if (idx == 0) AndroidColor.WHITE else AndroidColor.LTGRAY)
                p.canvas.drawRect(30f, 30f, 150f, 90f, Paint().apply { color = AndroidColor.BLACK })
                doc.finishPage(p)
            }
            pdfFile.outputStream().use(doc::writeTo)
        } finally {
            doc.close()
        }

        val model = withContext(Dispatchers.Main) {
            ReadingModel(context.applicationContext as Application, SavedStateHandle()).also { m ->
                withTimeout(5_000) { while (!m.scrapbook.loaded) delay(25) }
            }
        }
        val title = "Ozel-${UUID.randomUUID()}"
        var createdId: String? = null
        var importedTemplate: String? = null
        try {
            withContext(Dispatchers.Main) {
                model.dispatch("noteCreate:$title")
                withTimeout(5_000) {
                    while (true) {
                        val id = model.state.studyNotebooks().firstOrNull { it.title == title }?.id
                        if (id != null && model.scrapbook.notebookId == id && model.scrapbook.loaded) break
                        delay(25)
                    }
                }
                createdId = model.state.studyNotebooks().first { it.title == title }.id
            }

            compose.setContent {
                PrototypeTheme(labels = false, leftHand = false, dispatch = model::dispatch) {
                    CompositionLocalProvider(
                        LocalCustomTemplateBitmap provides { id ->
                            model.templateBitmapRevision
                            model.customTemplateBitmap(id)
                        },
                        LocalPickCustomTemplateFile provides { onImported ->
                            model.importCustomTemplate(Uri.fromFile(pdfFile), onImported)
                        },
                    ) {
                        ScrapbookPane(model, model.state, "full", Modifier.size(800.dp, 1000.dp), model::dispatch)
                    }
                }
            }

            // The papers are on the look page of the notebook's menu, which the status line opens.
            compose.onNodeWithTag("scrapbook-status-menu").performClick()
            compose.onNodeWithTag("notebook-menu-look").performClick()
            compose.onNodeWithTag("scrapbook-template-button").performClick()
            compose.onNodeWithTag("template-tab-cover").assertIsDisplayed()
            compose.onNodeWithTag("template-scope-notebook").performClick()
            assertTrue(compose.onAllNodes(hasTestTag("template-tab-cover")).fetchSemanticsNodes().isEmpty())
            compose.onNodeWithTag("template-scope-page").performClick()
            compose.onNodeWithTag("template-tab-cover").assertIsDisplayed()

            compose.onNodeWithTag("template-tab-custom").performClick()
            compose.onNodeWithTag("template-custom-add").performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodes(hasTestTag("template-pdf-page-1")).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("template-pdf-page-1").performClick()
            compose.waitUntil(5_000) { model.scrapbook.page.template?.startsWith("custom:") == true }
            val importedId = checkNotNull(model.scrapbook.page.template)
            importedTemplate = importedId

            // The papers are on the look page of the notebook's menu, which the status line opens.
            compose.onNodeWithTag("scrapbook-status-menu").performClick()
            compose.onNodeWithTag("notebook-menu-look").performClick()
            compose.onNodeWithTag("scrapbook-template-button").performClick()
            compose.onNodeWithTag("template-reset-page").assertIsDisplayed().performClick()
            compose.waitForIdle()
            assertNull(model.scrapbook.page.template)

            // The papers are on the look page of the notebook's menu, which the status line opens.
            compose.onNodeWithTag("scrapbook-status-menu").performClick()
            compose.onNodeWithTag("notebook-menu-look").performClick()
            compose.onNodeWithTag("scrapbook-template-button").performClick()
            compose.onNodeWithTag("template-tab-custom").performClick()
            compose.onNodeWithTag("template-custom-delete-$importedId").performClick()
            compose.onNodeWithTag("template-custom-delete-confirm").performClick()
            withContext(Dispatchers.Main) {
                withTimeout(5_000) { while (model.customTemplates.any { it.id == importedId }) delay(25) }
            }
        } finally {
            withContext(Dispatchers.Main) {
                // Only what this test added: a real device may hold the user's own templates.
                importedTemplate?.let(model::deleteCustomTemplate)
                createdId?.let { id -> model.dispatch("noteDelete:$id"); model.dispatch("notePurge:$id"); delay(100) }
            }
        }
    }

    @Test fun aPdfBecomesANotebookOfItsPagesAndTheyGoWithIt(): Unit = runBlocking {
        val name = "Planlayici-${UUID.randomUUID()}"
        val pdfFile = files.newFile("$name.pdf")
        val doc = AndroidPdfDocument()
        try {
            repeat(3) { idx ->
                // The last page lies on its side.
                val info = if (idx == 2) AndroidPdfDocument.PageInfo.Builder(400, 300, idx + 1) else AndroidPdfDocument.PageInfo.Builder(300, 400, idx + 1)
                val p = doc.startPage(info.create())
                p.canvas.drawRect(30f, 30f + idx * 60f, 150f, 90f + idx * 60f, Paint().apply { color = AndroidColor.BLACK })
                doc.finishPage(p)
            }
            pdfFile.outputStream().use(doc::writeTo)
        } finally {
            doc.close()
        }
        val model = withContext(Dispatchers.Main) {
            ReadingModel(context.applicationContext as Application, SavedStateHandle()).also { m ->
                withTimeout(5_000) { while (!m.scrapbook.loaded) delay(25) }
            }
        }
        var createdId: String? = null
        try {
            compose.setContent {
                PrototypeTheme(labels = false, leftHand = false, dispatch = model::dispatch) {
                    CompositionLocalProvider(
                        LocalPickCustomTemplateFile provides { onImported ->
                            model.importCustomTemplate(Uri.fromFile(pdfFile), onImported)
                        },
                    ) {
                        ScrapbookPane(model, model.state, "full", Modifier.size(800.dp, 1000.dp), model::dispatch)
                    }
                }
            }
            // The papers are on the look page of the notebook's menu, which the status line opens.
            compose.onNodeWithTag("scrapbook-status-menu").performClick()
            compose.onNodeWithTag("notebook-menu-look").performClick()
            compose.onNodeWithTag("scrapbook-template-button").performClick()
            compose.onNodeWithTag("template-tab-custom").performClick()
            compose.onNodeWithTag("template-custom-add").performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodes(hasTestTag("template-pdf-as-notebook")).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("template-pdf-as-notebook").performClick()
            val papers = withContext(Dispatchers.Main) {
                withTimeout(15_000) {
                    while (true) {
                        val id = model.state.studyNotebooks().firstOrNull { it.title == name }?.id
                        if (id != null && model.scrapbook.notebookId == id && model.scrapbook.loaded && model.scrapbook.pages.size == 3) break
                        delay(25)
                    }
                }
                createdId = model.scrapbook.notebookId
                val papers = model.scrapbook.pages.map { checkNotNull(it.template) }
                assertTrue(papers.all { it.startsWith("custom:") })
                assertEquals(3, papers.toSet().size)
                assertEquals(listOf(false, false, true), model.scrapbook.pages.map { it.landscape })
                // The pages are the notebook's, not papers to pick from.
                assertTrue(model.customTemplates.none { it.id in papers })
                papers
            }
            val pngs = papers.map { File(context.filesDir, "templates/${it.removePrefix("custom:")}.png") }
            assertTrue(pngs.all(File::isFile))

            // A page given other paper lets its PDF page go, once nothing can bring it back.
            withContext(Dispatchers.Main) {
                model.scrapbook.goTo(0)
                model.applyTemplateToCurrentPage("dot")
                model.scrapbook.awaitWrites()
                model.sweepPagePapers(System.currentTimeMillis() + 60_000L)
            }
            assertFalse(pngs[0].exists())
            assertTrue(pngs[1].isFile && pngs[2].isFile)

            withContext(Dispatchers.Main) {
                val id = checkNotNull(createdId)
                model.dispatch("noteDelete:$id")
                model.dispatch("notePurge:$id")
                createdId = null
                withTimeout(5_000) { while (pngs.drop(1).any(File::exists)) delay(25) }
            }
        } finally {
            createdId?.let { id -> withContext(Dispatchers.Main) { model.dispatch("noteDelete:$id"); model.dispatch("notePurge:$id"); delay(100) } }
        }
    }

    @Test fun pageTemplateRoundTripsThroughJsonAndUndo(): Unit = runBlocking(Dispatchers.Main) {
        // A page on its side stays on its side once stored; an upright one stores nothing for it.
        assertTrue(decodeScrapPage(ScrapPage(landscape = true).encode()).landscape)
        assertFalse(ScrapPage(template = "dot").encode().contains("landscape"))
        val encoded = listOf(ScrapPage(template = "cover-minimal"), ScrapPage()).encodeNonEmptyPages()
        assertEquals(1, encoded.size)
        assertEquals("cover-minimal", decodeScrapPage(encoded.single().second).template)
        assertEquals(null, decodeScrapPage("""{"items":[],"strokes":[]}""").template)
        assertEquals(null, decodeScrapPage("""{"items":[],"strokes":[],"template":"invalid-id"}""").template)

        val job = SupervisorJob()
        val scope = CoroutineScope(Dispatchers.Main + job)
        val storage = linkedMapOf<Int, String>()
        val controller = ScrapbookController(
            scope = scope,
            loadPages = { storage.entries.sortedBy { it.key }.map { it.key to it.value } },
            loadLegacy = { emptyList() },
            savePages = { _, pages ->
                storage.clear()
                for ((page, payload) in pages) storage[page] = payload
            },
            loadPosition = { 0 },
            savePosition = { _, _ -> },
            onStorageError = { throw it },
        )
        try {
            controller.open("nb-template")
            withTimeout(2_000) {
                while (!controller.loaded) delay(10)
            }
            controller.setPageTemplate("cornell")
            assertEquals("cornell", controller.page.template)
            assertTrue(controller.canUndo)
            controller.awaitWrites()
            assertEquals("cornell", decodeScrapPage(storage[0]!!).template)

            controller.undo()
            assertEquals(null, controller.page.template)
            assertFalse(controller.canUndo)
        } finally {
            scope.cancel()
        }
    }
}
