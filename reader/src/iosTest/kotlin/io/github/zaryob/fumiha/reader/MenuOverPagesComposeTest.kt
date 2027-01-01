package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.CurlPageView
import io.github.zaryob.fumiha.core.ui.CurlPart
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.LocalNotebookPane
import io.github.zaryob.fumiha.core.ui.LocalOverlayBounds
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.PageCurl
import io.github.zaryob.fumiha.core.ui.PageCurlHost
import io.github.zaryob.fumiha.core.ui.WindowLayout
import io.github.zaryob.fumiha.core.ui.curlDrags
import io.github.zaryob.fumiha.core.ui.curlPart
import io.github.zaryob.fumiha.core.ui.rememberPageCurl
import io.github.zaryob.fumiha.engine.DocumentChapter
import io.github.zaryob.fumiha.engine.DocumentTimeline
import io.github.zaryob.fumiha.notebook.CustomPaperTemplate
import io.github.zaryob.fumiha.notebook.NotebookHost
import io.github.zaryob.fumiha.notebook.NotebookPreview
import io.github.zaryob.fumiha.notebook.PendingPdfTemplate
import io.github.zaryob.fumiha.notebook.ScrapItem
import io.github.zaryob.fumiha.notebook.ScrapPage
import io.github.zaryob.fumiha.notebook.ScrapbookController
import io.github.zaryob.fumiha.state.CatalogView
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.initialCatalogState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** A menu open over one page, two books, a book with a notebook, or a notebook: what shuts it and what it moves. */
@OptIn(ExperimentalTestApi::class)
class MenuOverPagesComposeTest {
    private val book = DemoBook(
        id = 1, t = "Kış Bahçesi", a = "Suleyman", f = "EPUB", p = 42, series = "", sn = 0,
        tags = emptyList(), mb = 1.0, dir = "", last = 1, added = 1, pages = 300,
        // A page of fixed size whose picture is not there yet: the pen's own native view, which a test has none of, waits for it.
        fixed = true,
    )
    private val otherBook = book.copy(id = 2, t = "Sisli Liman")
    private val tablet = WindowLayout(widthDp = 900, heightDp = 700)
    private val phone = WindowLayout(widthDp = 400, heightDp = 740)

    private fun reading(vararg changes: Pair<String, Any?>): UiState = initialCatalogState()
        .withCatalog(listOf(book, otherBook), CatalogView())
        .update("screen" to "reader", "r.book" to book.id, "r.page" to 30, "r.splitStyle" to "h", "r.splitForm" to "stack", "r.touch" to true,
            "r.inkPage" to 0, "r.quick" to false, "r.menu" to false)
        .withDocument(DocumentTimeline(pages = 300, chapters = listOf(DocumentChapter("Bahar", 1)), passages = emptyList()))
        .update(*changes)

    private class Host : NotebookHost {
        override val scrapbook = ScrapbookController(
            CoroutineScope(Dispatchers.Unconfined), loadPages = { emptyList() }, loadLegacy = { emptyList() },
            savePages = { _, _ -> }, loadPosition = { 0 }, savePosition = { _, _ -> }, onStorageError = { throw it },
        ).also { it.open("n") }
        override val notebookPreviews = emptyMap<String, NotebookPreview>()
        override val customTemplates = emptyList<CustomPaperTemplate>()
        override val recentTemplates = emptyList<String>()
        override val templateBitmapRevision = 0
        override val pendingPdfTemplate: PendingPdfTemplate? = null
        override val pdfNotebookProgress: Pair<Int, Int>? = null
        override fun createNotebook(title: String, paperTemplate: String, cloth: String, firstPages: List<ScrapPage>, landscape: Boolean) = Unit
        override fun applyTemplateToCurrentPage(template: String?) = Unit
        override fun applyTemplateToNotebook(template: String, everyPage: Boolean) = Unit
        override fun deleteCustomTemplate(id: String) = Unit
        override fun customTemplateThumbnail(id: String): ImageBitmap? = null
        override suspend fun renderPdfTemplateThumb(handle: String, pageIndex: Int): ImageBitmap? = null
        override fun confirmPdfTemplatePage(pageIndex: Int) = Unit
        override fun makeNotebookFromPdf(onMade: () -> Unit) = Unit
        override fun dismissPdfTemplateChoice() = Unit
        override fun requestCustomTemplateImport(onImported: (String) -> Unit) = Unit
        override fun currentScrapHighlights() = emptyList<ScrapItem>()
        override suspend fun libraryScrapHighlights() = emptyList<ScrapItem>()
        override fun stageScrapQuote(item: ScrapItem) = Unit
    }

    /** The screen with everything it keeps from the pen engine, as the platform is told of it. */
    private inner class Screen(first: UiState, val window: WindowLayout) {
        var state by mutableStateOf(first)
        var secondState by mutableStateOf<UiState?>(null)
        val sent = mutableListOf<String>()
        val areas = mutableMapOf<String, Rect>()
        val host = Host()
        val link = NotebookPenLink()
        val dispatch: (String) -> Unit = { sent += it; state = state.reduce(it) }

        fun ComposeUiTest.show(content: @androidx.compose.runtime.Composable () -> Unit) = setContent {
            CompositionLocalProvider(
                LocalWindowLayout provides window,
                LocalDispatch provides dispatch,
                LocalNotebookPen provides link,
                LocalOverlayBounds provides { key, rect -> if (rect == null) areas.remove(key) else areas[key] = rect },
                LocalNotebookPane provides { modifier, placement -> ScrapbookPane(host, state, placement, modifier, dispatch) },
            ) { Box(Modifier.size(window.widthDp.dp, window.heightDp.dp)) { content() } }
        }

        fun ComposeUiTest.showReader() = show {
            PrototypeReader(
                state,
                pageContent = { modifier -> Text("page", modifier.testTag("book-page")) },
                companion = secondState?.let { ReaderCompanion(it, { sent += "second:$it" }, { modifier -> Text("side", modifier) }) },
            )
        }
    }

    private fun screen(first: UiState, window: WindowLayout = tablet, block: ComposeUiTest.(Screen) -> Unit) =
        runComposeUiTest { block(Screen(first, window)) }

    private fun ComposeUiTest.touch(x: Float, y: Float) {
        onNodeWithTag("reader").performTouchInput { click(Offset(width * x, height * y)) }
        waitForIdle()
    }

    private fun ComposeUiTest.shown(tag: String) = onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun theOpenPenBarAndItsRoundButtonAreBothKeptFromThePen() =
        screen(reading("r.pen.on" to true, "r.pen.expanded" to true, "r.pen.tool" to "pen")) { s ->
            with(s) { showReader() }
            waitForIdle()
            val button = s.areas.getValue("penButton")
            val bar = s.areas.getValue("penBar")
            assertTrue(button.width > 0f && bar.height > button.height)
            // The bar opens beside the button; neither rectangle stands for the other.
            assertFalse(bar.contains(button.center))
            s.state = s.state.update("r.pen.expanded" to false)
            waitForIdle()
            assertEquals(button, s.areas["penButton"])
            assertFalse("penBar" in s.areas)
        }

    @Test
    fun aPageThatOnlyShowsItsHandwritingLeavesEveryTouchToThePageUnderIt() = screen(reading()) { s ->
        val touched = mutableListOf<Offset>()
        with(s) {
            show {
                Box(Modifier.fillMaxSize().testTag("under").pointerInput(Unit) { detectTapGestures { touched += it } })
                // The pen is away; the layer stands there for the strokes already written.
                InkLayer(state, Modifier.fillMaxSize(), bookPen = false)
            }
        }
        waitForIdle()
        onNodeWithTag("under").performTouchInput { click(Offset(width * .5f, height * .5f)) }
        waitForIdle()
        assertEquals(1, touched.size)
    }

    @Test
    fun theNotebooksButtonBesideABookIsKeptFromThePenWithItsBarOpenAndShut() = screen(reading("r.split" to "text")) { s ->
        with(s) { showReader() }
        waitForIdle()
        val button = s.areas.getValue("penButton")
        s.host.scrapbook.takePen()
        waitForIdle()
        assertEquals(button, s.areas["penButton"])
        assertTrue("notePenBar" in s.areas)
    }

    @Test
    fun aTouchOnEitherPageShutsTheBooksMenuBesideANotebook() {
        for (x in listOf(.2f, .8f)) screen(reading("r.split" to "text", "r.menu" to true)) { s ->
            with(s) { showReader() }
            // With the pen taken the notebook's sheet answered no touch, and the menu stayed.
            s.host.scrapbook.takePen()
            waitForIdle()
            touch(x, .3f)
            assertFalse(s.state.b("r.menu"))
            assertFalse(s.link.frame.menu, "the notebook opened its own menu instead")
            assertEquals(listOf("zact:menu"), s.sent)
        }
    }

    @Test
    fun aTouchOnEitherPageShutsTheNotebooksMenuBesideABook() {
        for (x in listOf(.2f, .8f)) screen(reading("r.split" to "text")) { s ->
            with(s) { showReader() }
            s.link.frame.open()
            waitForIdle()
            assertTrue(shown("notebook-menu"))
            touch(x, .3f)
            assertFalse(s.link.frame.menu)
            assertFalse(s.state.b("r.menu"), "the book opened its own menu instead")
            assertEquals(emptyList(), s.sent)
        }
    }

    @Test
    fun aTouchOnTheOtherBookOnlyShutsTheMenuEvenWhileThatBookLoads() {
        for (loading in listOf(false, true)) for (x in listOf(.2f, .8f)) {
            screen(reading("r.split" to "doc", "r.compare.reader" to true, "r.menu" to true)) { s ->
                s.secondState = reading("r.book" to otherBook.id, "r.loading" to loading)
                with(s) { showReader() }
                waitForIdle()
                touch(x, .3f)
                assertFalse(s.state.b("r.menu"))
                assertEquals(listOf("zact:menu"), s.sent)
            }
        }
    }

    @Test
    fun theGroundOfTheBookListShutsTheMenu() = screen(reading("r.split" to "other", "r.menu" to true)) { s ->
        with(s) { showReader() }
        waitForIdle()
        touch(.99f, .3f)
        assertFalse(s.state.b("r.menu"))
    }

    @Test
    fun theRoundButtonOverAMenuShutsItAndOpensThePenBarAtOnce() {
        screen(reading("r.menu" to true)) { s ->
            with(s) { showReader() }
            waitForIdle()
            onNodeWithTag("reader-pen", useUnmergedTree = true).performTouchInput { click() }
            waitForIdle()
            assertFalse(s.state.b("r.menu"))
            assertTrue(s.state.b("r.pen.on") && s.state.penExpanded())
        }
        for (notebooks in listOf(true, false)) screen(reading("r.split" to "text", "r.menu" to !notebooks)) { s ->
            with(s) { showReader() }
            if (notebooks) s.link.frame.open()
            waitForIdle()
            onNodeWithTag("reader-pen", useUnmergedTree = true).performTouchInput { click() }
            waitForIdle()
            assertFalse(s.state.b("r.menu") || s.link.frame.menu)
            assertTrue(s.host.scrapbook.penBarOpen)
            assertTrue(shown("note-pen-bar"))
        }
    }

    @Test
    fun aTouchOnTheNotebookBesideABookOnAPhoneOpensTheSheetOfItsOwnPage() = screen(reading("r.split" to "text"), phone) { s ->
        with(s) { showReader() }
        waitForIdle()
        touch(.5f, .75f)
        assertTrue(shown("notebook-more") && shown("notebook-menu-pages"))
        for (old in listOf("notebook-menu", "notebook-top-bar", "reader-pen", "notebook-menu-split")) assertFalse(shown(old), old)
        onNodeWithTag("notebook-menu-pages", useUnmergedTree = true).performClick()
        waitForIdle()
        assertTrue(shown("notebook-pages"))
    }

    @Test
    fun thePenOfAPhonesMenuBesideANotebookIsTheNotebooks() = screen(reading("r.split" to "text", "r.menu" to true), phone) { s ->
        with(s) { showReader() }
        waitForIdle()
        assertFalse(shown("reader-pen"))
        onNodeWithTag("reader-menu-pen", useUnmergedTree = true).performClick()
        waitForIdle()
        assertFalse(s.state.b("r.menu") || s.state.b("r.pen.on"))
        assertTrue(s.host.scrapbook.penBarOpen)
    }

    @Test
    fun theSheetStaysOnTheSamePixelsWhenTheMenuOpens() {
        for (window in listOf(tablet, phone)) {
            screen(reading("screen" to "notes"), window) { s ->
                with(s) { show { ScrapbookPane(host, state, "full", Modifier.fillMaxSize(), dispatch) } }
                sheetStays(s, window) { s.link.frame.open(it) }
                // The pen bar along a phone's foot goes with the menu; the sheet waits for it as it was.
                s.link.frame.close()
                s.host.scrapbook.takePen()
                sheetStays(s, window) { s.link.frame.open(it) }
            }
            screen(reading("r.split" to "text"), window) { s ->
                with(s) { showReader() }
                sheetStays(s, window) { s.link.frame.open(it) }
                s.link.frame.close()
                sheetStays(s, window) { s.state = s.state.update("r.menu" to true) }
            }
        }
    }

    private fun ComposeUiTest.sheetStays(s: Screen, window: WindowLayout, open: (String) -> Unit) {
        waitForIdle()
        val before = checkNotNull(s.host.scrapbook.sheetBounds)
        assertTrue(before.height > 0f)
        open("")
        waitForIdle()
        assertEquals(before, s.host.scrapbook.sheetBounds, "$window")
        open("more")
        waitForIdle()
        assertEquals(before, s.host.scrapbook.sheetBounds, "$window")
        assertEquals(null, s.host.scrapbook.penSheet, "nothing is written under an open menu")
    }

    @Test
    fun theSheetLeavesTheBarsHeightAboveAndAsMuchBelow() = screen(reading("screen" to "notes")) { s ->
        with(s) { show { ScrapbookPane(host, state, "full", Modifier.fillMaxSize(), dispatch) } }
        waitForIdle()
        val sheet = checkNotNull(s.host.scrapbook.sheetBounds)
        s.link.frame.open()
        waitForIdle()
        val bar = s.areas.getValue("notebookTopBar")
        assertTrue(sheet.top >= bar.bottom, "$sheet under $bar")
    }

    @Test
    fun theNotebooksMoreHoldsTheSettingsABooksDoes() = screen(reading("r.split" to "text")) { s ->
        with(s) { showReader() }
        s.link.frame.open("more")
        waitForIdle()
        onNodeWithTag("notebook-settings").performScrollTo().performClick()
        waitForIdle()
        assertTrue(shown("notebook-all-settings"))
        assertEquals(emptyList(), s.sent)
        onNodeWithTag("notebook-rotate").performClick()
        waitForIdle()
        assertEquals(listOf("rotateScreen"), s.sent)
        assertFalse(s.link.frame.menu)
    }

    @Test
    fun twoNotebooksShareOneMenuAndATouchOnEitherShutsIt() {
        for (x in listOf(.2f, .8f)) screen(reading("screen" to "notes")) { s ->
            val second = Host()
            var secondFront by mutableStateOf(false)
            with(s) {
                show {
                    Box(Modifier.fillMaxSize().testTag("reader")) {
                        NotebookPair(NotebookSide(host, state, dispatch), NotebookSide(second, state, dispatch), secondFront, { secondFront = it })
                    }
                }
            }
            waitForIdle()
            val sheets = listOf(s.host.scrapbook.sheetBounds, second.scrapbook.sheetBounds)
            assertNotEquals(sheets[0], sheets[1])
            touch(.2f, .3f)
            assertTrue(shown("notebook-menu"))
            assertEquals(sheets, listOf(s.host.scrapbook.sheetBounds, second.scrapbook.sheetBounds))
            touch(x, .3f)
            assertFalse(shown("notebook-menu"))
        }
    }

    @Test
    fun twoFingersMoveAPhonesPagesAndOneWritesOnWhicheverIsUnderIt() = screen(reading("screen" to "notes", "r.pen.tool" to "pen"), phone) { s ->
        with(s) { show { ScrapbookPane(host, state, "full", Modifier.fillMaxSize(), dispatch) } }
        val book = s.host.scrapbook
        book.addPage()
        book.goTo(0)
        book.takePen()
        waitForIdle()
        val stack = onNodeWithTag("notebook-page-stack")
        val before = checkNotNull(book.sheetBounds).top
        fun written() = book.pages.map { it.strokes.size }
        // One finger writes, with a hand resting still beside it.
        stack.performTouchInput {
            down(0, Offset(width * .3f, height * .2f))
            down(1, Offset(width * .8f, height * .4f))
            repeat(8) { moveBy(0, Offset(12f, 6f)) }
            up(0)
            up(1)
        }
        waitForIdle()
        assertEquals(listOf(1, 0), written())
        assertEquals(before, checkNotNull(book.sheetBounds).top)
        // The next page is written on where it shows, and becomes the open one without moving.
        stack.performTouchInput {
            down(Offset(width * .3f, height * .8f))
            repeat(8) { moveBy(Offset(12f, 1f)) }
            up()
        }
        waitForIdle()
        assertEquals(listOf(1, 1), written())
        assertEquals(1, book.pageIndex)
        val second = checkNotNull(book.sheetBounds).top
        assertTrue(second > before)
        // Two fingers going the same way move the pages and leave no line.
        stack.performTouchInput {
            down(0, Offset(width * .3f, height * .6f))
            down(1, Offset(width * .6f, height * .6f))
            repeat(8) {
                updatePointerBy(0, Offset(0f, -20f))
                updatePointerBy(1, Offset(0f, -20f))
                move()
            }
            up(0)
            up(1)
        }
        waitForIdle()
        assertEquals(listOf(1, 1), written())
        assertTrue(checkNotNull(book.sheetBounds).top < second)
    }

    @Test
    fun thePhoneMenuTrailBackButtonStandsLevelWithThePageNumber() =
        screen(reading("r.menu" to true, "r.canReturn" to true), phone) { s ->
            with(s) { showReader() }
            waitForIdle()
            val chip = onNodeWithTag("reader-trail-back-chip", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val positionText = onNodeWithTag("reader-position", useUnmergedTree = true).fetchSemanticsNode().children.single().boundsInRoot
            assertTrue(kotlin.math.abs(chip.center.y - positionText.center.y) <= 1.5f,
                "Expected trail back chip center (${chip.center.y}) to align with page position center (${positionText.center.y})")
            onNodeWithTag("reader-trail-back").performClick()
            waitForIdle()
            assertTrue("backpos" in s.sent)
        }

    @Test
    fun tappingSecondPenShortcutWhileSettingsOpenSwitchesSlotAndUpdatesTip() =
        screen(reading("r.pen.on" to true, "r.pen.sub" to "style", "r.pen.slot" to 0, "r.pen.tool" to "pen"), phone) { s ->
            with(s) { showReader() }
            waitForIdle()
            assertEquals("marker", s.state.penPreset(1).tool)
            val beforeDesc = onNodeWithTag("phone-pen-marker", useUnmergedTree = true)
                .fetchSemanticsNode().config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription) { emptyList() }
                .joinToString()
            onNodeWithTag("phone-pen-marker").performClick()
            waitForIdle()
            assertTrue(shown("reader-pen-panel-style"))
            assertEquals(1, s.state.i("r.pen.slot"))
            onNodeWithTag("pen-tip-pencil").performClick()
            waitForIdle()
            assertEquals("pencil", s.state.penPreset(1).tool)
            val afterDesc = onNodeWithTag("phone-pen-marker", useUnmergedTree = true)
                .fetchSemanticsNode().config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription) { emptyList() }
                .joinToString()
            assertNotEquals(beforeDesc, afterDesc)
        }

    @Test
    fun penStripTextSizeStaysConstantAcrossAllNibChanges() =
        screen(reading("r.pen.on" to true, "r.pen.sub" to "style", "r.pen.slot" to 1, "r.pen.tool" to "pen"), phone) { s ->
            with(s) { showReader() }
            waitForIdle()
            fun eraserTextBounds() = onNodeWithTag("phone-pen-eraser", useUnmergedTree = true)
                .fetchSemanticsNode().children.first { it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Text) }
                .boundsInRoot
            val before = eraserTextBounds()
            for (tip in listOf("marker", "calligraphy", "calligraphyLeft", "brush", "pen")) {
                onNodeWithTag("pen-tip-$tip").performClick()
                waitForIdle()
                val after = eraserTextBounds()
                assertTrue(
                    kotlin.math.abs(after.width - before.width) <= 0.5f &&
                        kotlin.math.abs(after.height - before.height) <= 0.5f,
                    "Expected strip label size to stay ${before.width}x${before.height} for $tip, got ${after.width}x${after.height}",
                )
            }
        }

    @Test
    fun curlDragsStartsAtTenDpAndKeepsTrackingAcrossPageTurn() = runComposeUiTest {
        var page by mutableStateOf(1)
        val turns = mutableListOf<Int>()
        val undos = mutableListOf<Pair<Int, Int>>()
        var captures = 0
        var curlRef: PageCurl? = null
        setContent {
            val density = androidx.compose.ui.platform.LocalDensity.current
            val snapshot = androidx.compose.runtime.remember(density) {
                with(density) { ImageBitmap(400.dp.roundToPx(), 600.dp.roundToPx()) }
            }
            val host = androidx.compose.runtime.remember {
                PageCurlHost(
                    mayTake = { true },
                    turn = { delta ->
                        turns += delta
                        page += delta
                    },
                    undo = { to, delta ->
                        undos += to to delta
                        page = to
                    },
                    drawn = { true },
                )
            }
            val curl = rememberPageCurl(book = 1, page = page, on = true, rightToLeft = false, host = host)
            androidx.compose.runtime.SideEffect {
                curlRef = curl
                curl?.pageView = CurlPageView(
                    picture = {
                        captures++
                        snapshot
                    },
                    drawn = {},
                    keepsForBack = { false },
                )
            }
            Box(
                Modifier
                    .size(400.dp, 600.dp)
                    .curlPart(curl, CurlPart.PAGE)
                    .testTag("curl-zone")
                    .then(if (curl != null) Modifier.curlDrags(curl) else Modifier),
            )
        }
        waitForIdle()
        // Pre-warm cached picture so grab() can start immediately without stalling on take().
        curlRef?.prepareNativeTurn { null }
        waitForIdle()
        val beforeCaptures = captures
        val zone = onNodeWithTag("curl-zone")
        zone.performTouchInput {
            down(Offset(width * .8f, height * .5f))
            // 12dp is above EPUB's 10pt threshold and below Compose's default 18dp touchSlop.
            moveBy(Offset(-12.dp.toPx(), 0f))
        }
        waitForIdle()
        assertEquals(listOf(1), turns, "Drag should grab at 10dp and turn while finger is still down")
        assertEquals(beforeCaptures, captures, "Cached valid picture must be reused without stalling on capture")
        assertTrue(curlRef?.turning == true, "Sheet should stay in turning state while finger is held")
        zone.performTouchInput { up() }
        waitForIdle()
        assertEquals(listOf(1 to 1), undos, "Releasing before halfway should fall back to page 1")
        assertEquals(1, page)
    }

    @Test
    fun curlDragsBeforeTapSuppressesTapOnDragsAndAllowsGenuineTap() = runComposeUiTest {
        var page by mutableStateOf(1)
        val turns = mutableListOf<Int>()
        val taps = mutableListOf<Offset>()
        var curlRef: PageCurl? = null
        setContent {
            val density = androidx.compose.ui.platform.LocalDensity.current
            val snapshot = androidx.compose.runtime.remember(density) {
                with(density) { ImageBitmap(400.dp.roundToPx(), 600.dp.roundToPx()) }
            }
            val host = androidx.compose.runtime.remember {
                PageCurlHost(
                    mayTake = { true },
                    turn = { delta ->
                        turns += delta
                        page += delta
                    },
                    undo = { to, _ -> page = to },
                    drawn = { true },
                )
            }
            val curl = rememberPageCurl(book = 1, page = page, on = true, rightToLeft = false, host = host)
            androidx.compose.runtime.SideEffect {
                curlRef = curl
                curl?.pageView = CurlPageView(
                    picture = { snapshot },
                    drawn = {},
                    keepsForBack = { false },
                )
            }
            Box(
                Modifier
                    .size(400.dp, 600.dp)
                    .curlPart(curl, CurlPart.PAGE)
                    .testTag("curl-tap-zone")
                    .then(if (curl != null) Modifier.curlDrags(curl) else Modifier)
                    .pointerInput(Unit) {
                        var downAt = Offset.Zero
                        detectTapGestures(
                            onPress = { downAt = it },
                            onTap = { at ->
                                if ((at - downAt).getDistance() <= viewConfiguration.touchSlop) {
                                    taps += at
                                }
                            },
                        )
                    }
                    .pointerInput(Unit) {
                        detectDragGesturesAfterLongPress(onDragStart = {}) { change, _ -> change.consume() }
                    },
            )
        }
        waitForIdle()
        curlRef?.prepareNativeTurn { null }
        waitForIdle()
        val zone = onNodeWithTag("curl-tap-zone")

        // 1. Horizontal drag >= 10dp grabs, turns while held, and does NOT trigger onTap.
        zone.performTouchInput {
            down(Offset(width * .8f, height * .5f))
            moveBy(Offset(-12.dp.toPx(), 0f))
        }
        waitForIdle()
        assertEquals(listOf(1), turns, "Horizontal drag should turn immediately while held")
        assertTrue(curlRef?.turning == true)
        zone.performTouchInput { up() }
        waitForIdle()
        assertTrue(taps.isEmpty(), "Horizontal drag must not trigger onTap on release")

        // 2. Diagonal/vertical drag (> touchSlop, |dy| >= |dx|) does NOT trigger onTap.
        zone.performTouchInput {
            down(Offset(width * .5f, height * .5f))
            moveBy(Offset(10.dp.toPx(), 30.dp.toPx()))
            up()
        }
        waitForIdle()
        assertTrue(taps.isEmpty(), "Diagonal/vertical drag must not trigger onTap on release")

        // 3. Genuine tap (< touchSlop) DOES trigger onTap.
        zone.performTouchInput {
            click(Offset(width * .5f, height * .5f))
        }
        waitForIdle()
        assertEquals(1, taps.size, "Genuine tap must trigger onTap")
    }

    @Test
    fun curlDragsScrollsVerticallyLiveDuringDragWithoutTurningOrTapping() = runComposeUiTest {
        var page by mutableStateOf(1)
        val turns = mutableListOf<Int>()
        val taps = mutableListOf<Offset>()
        val pans = mutableListOf<Float>()
        var curlRef: PageCurl? = null
        setContent {
            val density = androidx.compose.ui.platform.LocalDensity.current
            val snapshot = androidx.compose.runtime.remember(density) {
                with(density) { ImageBitmap(400.dp.roundToPx(), 600.dp.roundToPx()) }
            }
            val host = androidx.compose.runtime.remember {
                PageCurlHost(
                    mayTake = { true },
                    turn = { delta ->
                        turns += delta
                        page += delta
                    },
                    undo = { to, _ -> page = to },
                    drawn = { true },
                )
            }
            val curl = rememberPageCurl(book = 1, page = page, on = true, rightToLeft = false, host = host)
            androidx.compose.runtime.SideEffect {
                curlRef = curl
                curl?.pageView = CurlPageView(
                    picture = { snapshot },
                    drawn = {},
                    keepsForBack = { false },
                )
            }
            Box(
                Modifier
                    .size(400.dp, 600.dp)
                    .curlPart(curl, CurlPart.PAGE)
                    .testTag("curl-scroll-zone")
                    .then(if (curl != null) Modifier.curlDrags(curl, panVertically = { pans += it }) else Modifier)
                    .pointerInput(Unit) {
                        var downAt = Offset.Zero
                        detectTapGestures(
                            onPress = { downAt = it },
                            onTap = { at ->
                                if ((at - downAt).getDistance() <= viewConfiguration.touchSlop) {
                                    taps += at
                                }
                            },
                        )
                    },
            )
        }
        waitForIdle()
        val zone = onNodeWithTag("curl-scroll-zone")
        zone.performTouchInput {
            down(Offset(width * .5f, height * .6f))
            moveBy(Offset(0f, -24.dp.toPx()))
        }
        waitForIdle()
        assertTrue(pans.isNotEmpty() && pans.first() < 0f, "Vertical drag must pan immediately while finger is down (pans=$pans)")
        assertTrue(turns.isEmpty(), "Vertical drag must not turn the page")
        assertFalse(curlRef?.turning == true, "Vertical drag must not start a curl")
        val firstCount = pans.size
        zone.performTouchInput {
            moveBy(Offset(0f, -20.dp.toPx()))
        }
        waitForIdle()
        assertTrue(pans.size > firstCount, "Vertical drag must keep panning incrementally while finger moves (pans=$pans)")
        zone.performTouchInput { up() }
        waitForIdle()
        assertTrue(taps.isEmpty(), "Vertical drag must not trigger onTap on release")
        assertTrue(turns.isEmpty(), "Vertical drag must not turn on release")
    }
}
