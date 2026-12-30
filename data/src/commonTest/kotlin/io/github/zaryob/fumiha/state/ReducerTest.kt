package io.github.zaryob.fumiha.state

import io.github.zaryob.fumiha.engine.DocumentTimeline
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

class ReducerTest {
    @Test
    fun aBookKeepsItsPenNearOnceThePenWasTakenUpOrItWasWrittenIn() {
        val plain = initialCatalogState().update("screen" to "reader", "r.book" to 2, "r.pen.on" to false, "r.ink" to null)
        assertFalse(plain.penUsedInBook())
        for (taken in listOf(plain.reduce("penStart"), plain.reduce("penSphere"), plain.reduce("penPreset:1"))) {
            assertTrue(taken.penUsedInBook())
            val done = taken.reduce("pendone")
            assertFalse(done.b("r.pen.on"))
            assertTrue(done.penUsedInBook())
            // Another book has not been written in for that.
            assertFalse(done.update("r.book" to 1).penUsedInBook())
        }
        val stroke = mapOf("w" to 3, "c" to "#000", "pts" to "0,0 5,5")
        assertTrue(plain.update("r.ink" to mapOf("2:7" to listOf(stroke))).penUsedInBook())
        assertTrue(plain.update("r.inkJoined" to mapOf("2:7" to listOf(stroke))).penUsedInBook())
        assertFalse(plain.update("r.ink" to mapOf("2:7" to emptyList<Any>(), "22:7" to listOf(stroke))).penUsedInBook())
    }

    @Test
    fun thePenOfTheFootLineBringsAClosedOrFoldedBarBack() {
        val open = initialCatalogState().update("screen" to "reader", "r.book" to 2).reduce("penStart")
        for (away in listOf(open.reduce("pendone"), open.reduce("penFoldBar"))) {
            val back = away.reduce("penStart")
            assertTrue(back.b("r.pen.on") && back.penExpanded())
        }
    }

    @Test fun escapeClosesTheMenuThenTheSplitAndNeverTheBook() {
        var state = initialCatalogState().update(
            "screen" to "reader", "r.book" to 2, "r.page" to 7, "r.menu" to true, "r.split" to "ink",
        )
        val menuClosed = state.reduce("escape")
        assertFalse(menuClosed.b("r.menu"))
        assertEquals("ink", menuClosed.s("r.split"))
        assertEquals("reader", menuClosed.s("screen"))
        assertEquals(7, menuClosed.i("r.page"))

        val splitClosed = menuClosed.reduce("escape")
        assertNull(splitClosed.value("r.split"))
        assertEquals("reader", splitClosed.s("screen"))
        assertEquals(7, splitClosed.i("r.page"))

        // Nothing open: Escape leaves the book exactly where it is.
        val still = splitClosed.reduce("escape")
        assertEquals("reader", still.s("screen"))
        assertEquals(7, still.i("r.page"))
    }

    @Test fun theMenuBelongsToThePageThatWasTouched() {
        val beside = initialCatalogState().update("screen" to "reader", "r.book" to 2, "r.split" to "doc")
        // A touch in the middle of the page beside the book opens the menu for that page.
        val onSide = beside.reduce("sideMenu")
        assertTrue(onSide.b("r.menu"))
        assertEquals("side", onSide.s("r.focus"))
        // A second touch there closes it, and the menu is no longer anyone's.
        val closed = onSide.reduce("sideMenu")
        assertFalse(closed.b("r.menu"))
        assertEquals("", closed.s("r.focus"))
        // Opened from the book's own page, it is the book's, whatever it was before.
        val onBook = onSide.reduce("zact:menu").reduce("zact:menu")
        assertTrue(onBook.b("r.menu"))
        assertEquals("", onBook.s("r.focus"))
        // Going to one of the menu's pages keeps it with the page it was opened on.
        assertEquals("side", onSide.reduce("panel:split").s("r.focus"))
        assertEquals("side", onSide.reduce("readerIndex:toc").s("r.focus"))
    }

    @Test fun anOldDrawingSplitOpensTheBookNotebook() {
        val state = initialCatalogState().update("screen" to "reader", "r.book" to 2)
        assertEquals("text", state.reduce("split:ink").s("r.split"))
        assertEquals("text", state.reduce("set:r.split:ink").s("r.split"))
    }

    @Test fun escapeClosesAToolsCardBeforeTheMenu() {
        val state = initialCatalogState().update(
            "screen" to "reader", "r.book" to 2, "r.tool.mode" to "selection", "r.menu" to true,
        )
        val closed = state.reduce("escape")
        assertNull(closed.value("r.tool.mode"))
        assertTrue(closed.b("r.menu"))
        assertEquals("reader", closed.s("screen"))
    }

    @Test fun openingPenModeUsesTheSavedActivePreset() {
        val state = initialCatalogState().update(
            "r.pen.slot" to 2, "r.pen.presets.2.tool" to "marker",
            "r.pen.presets.2.w" to 7, "r.pen.presets.2.color" to "#2E5E8E",
        )
        val drawing = state.reduce("zact:pen")
        assertEquals("marker", drawing.s("r.pen.tool"))
        assertEquals(7, drawing.i("r.pen.w"))
        assertEquals("#2E5E8E", drawing.s("r.pen.color"))
    }

    @Test fun strokeKeepsItsPresetStyleAfterChangingTools() {
        val state = initialCatalogState().update("r.book" to 12, "r.page" to 4)
            .reduce("ink:6:#2E5E8E:100,120 200,300:marker")
            .reduce("penPreset:0")
            .reduce("ink:18:#1E1D1B:90,100 240,300:pen")
        val (marker, fountain) = state.ink()
        assertEquals("#2E5E8E", marker.c)
        assertEquals(1f, inkStrokeOpacity(marker.kind, marker.w))
        assertEquals(0.32f, inkStrokeOpacity("", 12f))
        assertEquals(1f, inkStrokeOpacity(fountain.kind, fountain.w))
    }

    @Test fun oneEraserGestureIsOneUndoOnItsOwnSheet() {
        var state = initialCatalogState().update("r.book" to 3, "r.page" to 2)
        for (command in listOf("ink", "inksplit")) {
            for (x in 1..3) state = state.reduce("$command:3:#1E1D1B:$x,20 $x,60:pen")
        }
        for (split in listOf(false, true)) {
            val sheet = if (split) "split" else "page"
            val erased = state.reduce("eraseInkBatch:$sheet:0,2,0")
            assertEquals(listOf(state.ink(split)[1]), erased.ink(split))
            assertEquals(state.ink(!split), erased.ink(!split))
            val restored = erased.reduce("undo:$sheet")
            assertEquals(state.ink(split), restored.ink(split))
            assertEquals(erased.ink(split), restored.reduce("redo:$sheet").ink(split))
        }
    }

    @Test fun epubInkIsKeptWithTheLayoutItWasWrittenIn() {
        val small = epubInkLayout("fontSize=1.0|1404x1872")
        val large = epubInkLayout("fontSize=1.4|1404x1872")
        assertTrue(small != large)
        val reading = initialCatalogState().update("r.book" to 3, "r.epub" to true, "r.page" to 53)
        val written = reading.update("r.inkSheet" to epubInkSheet(small, 53))
            .reduce("ink:3:#1E1D1B:100,120 200,300:pen")
        assertEquals(1, written.ink().size)
        assertEquals(53, inkSheetPage(written.inkSheet()))
        // The same position laid out larger is another page: the ink stays off it.
        assertTrue(written.update("r.inkSheet" to epubInkSheet(large, 53)).ink().isEmpty())
        assertEquals(1, written.update("r.inkSheet" to epubInkSheet(small, 53)).ink().size)
        // A PDF page is its own sheet.
        val pdf = initialCatalogState().update("r.book" to 3, "r.page" to 7, "r.inkSheet" to epubInkSheet(small, 53))
        assertEquals(7, pdf.inkSheet())
    }

    @Test fun twoScreensOfOnePositionKeepTheirInkApart() {
        val layout = epubInkLayout("fontSize=1.0|1080x2400")
        val reading = initialCatalogState().update("r.book" to 3, "r.epub" to true, "r.page" to 228)
        val third = epubInkSheet(layout, 228, screen = 2)
        val fourth = epubInkSheet(layout, 228, screen = 3)
        assertTrue(third != fourth)
        val written = reading.update("r.inkSheet" to fourth).reduce("ink:3:#1E1D1B:100,120 200,300:pen")
        assertEquals(1, written.ink().size)
        assertTrue(written.update("r.inkSheet" to third).ink().isEmpty())
        // Both are listed under the position, and neither is the sheet the position had before or
        // the one that stands in while the page has not answered.
        assertEquals(228, inkSheetPage(third))
        assertEquals(228, inkSheetPage(fourth))
        val before = epubInkSheet(layout, 228)
        val waiting = epubInkWaitingSheet(layout, 228)
        assertEquals(4, setOf(third, fourth, before, waiting).size)
        assertEquals(228, inkSheetPage(waiting))
        // A long chapter's screens stay on their layout, and far screens do not land on the waiting sheet.
        for (screen in listOf(0, 96, 97, 5000)) {
            val sheet = epubInkSheet(199, 99_999, screen)
            assertEquals(199, sheet / EPUB_INK_LAYOUT_STRIDE)
            assertTrue(sheet != epubInkWaitingSheet(199, 99_999))
            assertEquals(99_999, inkSheetPage(sheet))
        }
    }

    @Test fun backClosesOneReaderLayerAtATime() {
        var state = reader(mapOf("sel" to "note", "pen" to mapOf("on" to true), "panel" to "toc", "menu" to true))
        // The menu lies over the page and all that is on it, so it goes first, whichever of its
        // pages is open.
        state = reduce(state, "back")
        assertFalse(state.b("r.menu"))
        assertNull(state.value("r.panel"))
        assertEquals("note", state.s("r.sel"))
        assertTrue(state.b("r.pen.on"))
        state = reduce(state, "back")
        assertNull(state.value("r.sel"))
        assertTrue(state.b("r.pen.on"))
        state = reduce(state, "back")
        assertFalse(state.b("r.pen.on"))
        assertEquals("reader", state.s("screen"))
        assertEquals("library", reduce(state, "back").s("screen"))
    }

    @Test fun backClosesTheMenuThePenThePageBesideAndThenTheBook() {
        val open = reader(mapOf("menu" to true, "split" to "text"))
        assertEquals(BackLayer.Menu, open.backLayer(notebookPen = true))
        val menuShut = reduce(open, "back")
        assertFalse(menuShut.b("r.menu"))
        // The notebook's pen is the platform's to put away; the list only names it.
        assertEquals(BackLayer.NotebookPen, menuShut.backLayer(notebookPen = true))
        assertEquals(BackLayer.SidePage, menuShut.backLayer())
        val alone = reduce(menuShut, "back")
        assertNull(alone.value("r.split"))
        assertEquals("reader", alone.s("screen"))
        assertEquals(BackLayer.Book, alone.backLayer())
        assertEquals("library", reduce(alone, "back").s("screen"))
    }

    @Test fun theScreensTimeIsOneChoiceOfThree() {
        val fresh = reader(emptyMap())
        assertEquals("30", fresh.screenStay())
        val device = fresh.reduce("screenStay:device")
        assertEquals("device", device.screenStay())
        assertFalse(device.b("opt.awake", true))
        // The minutes last picked are kept for when a time is asked for again.
        assertEquals(30, device.screenStayMinutes())
        val always = device.reduce("screenStay:always")
        assertEquals("always", always.screenStay())
        assertTrue(always.b("opt.awake"))
        assertEquals(0, always.i("opt.sleep", 30))
        assertEquals(30, always.screenStayMinutes())
        val timed = always.reduce("screenStay:45")
        assertEquals("45", timed.screenStay())
        assertEquals(45, timed.reduce("screenStay:device").screenStayMinutes())
        assertEquals("45", timed.reduce("screenStay:0").screenStay())
    }

    @Test fun backFromAPageUnderAMenuPageShowsThatPage() {
        val fonts = reader(mapOf("menu" to true, "panel" to "look", "more" to "typography/fonts"))
        val type = fonts.reduce("back")
        assertEquals("typography", type.s("r.more"))
        val look = type.reduce("back")
        assertNull(look.value("r.more"))
        assertEquals("look", look.s("r.panel"))
        assertEquals("typography", menuPageAbove("typography/spacing"))
        assertNull(menuPageAbove("fonts"))
    }

    @Test fun backNamesTheReaderLayersFromTheTopDown() {
        val all = mapOf(
            "exitConfirm" to true, "live" to mapOf("open" to true), "tool" to mapOf("mode" to "dictionary"), "menu" to true,
            "more" to "fonts", "sel" to "note", "pen" to mapOf("on" to true, "textDraft" to mapOf("open" to true)),
            "tts" to true, "split" to "translate",
        )
        fun without(vararg keys: String) = reader(all - keys.toSet())
        assertEquals(BackLayer.ExitQuestion, without().backLayer())
        assertEquals(BackLayer.NoteCard, without("exitConfirm").backLayer())
        assertEquals(BackLayer.ToolCard, without("exitConfirm", "live").backLayer())
        assertEquals(BackLayer.MenuPage, without("exitConfirm", "live", "tool").backLayer())
        assertEquals(BackLayer.Menu, without("exitConfirm", "live", "tool", "more").backLayer())
        assertEquals(BackLayer.Selection, without("exitConfirm", "live", "tool", "more", "menu").backLayer())
        assertEquals(BackLayer.TextDraft, without("exitConfirm", "live", "tool", "more", "menu", "sel").backLayer())
        val penOnly = reader(mapOf("pen" to mapOf("on" to true), "tts" to true, "split" to "translate"))
        assertEquals(BackLayer.Pen, penOnly.backLayer(notebookPen = true))
        assertEquals(BackLayer.Speech, reader(mapOf("tts" to true, "split" to "translate")).backLayer())
        assertEquals(BackLayer.SidePage, reader(mapOf("split" to "translate")).backLayer())
        // A selection of words with its tools lies under the menu, as the page does.
        assertEquals(BackLayer.Menu, reader(mapOf("tool" to mapOf("mode" to "selection"), "menu" to true)).backLayer())
        assertEquals(BackLayer.Selection, reader(mapOf("tool" to mapOf("mode" to "selection"))).backLayer())
    }

    @Test fun backClosesTheTextBoxBeforeThePenIsPutDown() {
        val writing = reader(mapOf("pen" to mapOf("on" to true, "textDraft" to mapOf("open" to true))))
        val closed = reduce(writing, "back")
        assertFalse(closed.b("r.pen.textDraft.open"))
        assertTrue(closed.b("r.pen.on"))
    }

    @Test fun backShutsAnOpenPenPanelBeforeThePenIsPutDown() {
        for (open in listOf(mapOf("sub" to "style", "tool" to "pen"), mapOf("sub" to "more", "tool" to "pen"), mapOf("tool" to "eraser"))) {
            val panel = reader(mapOf("pen" to mapOf("on" to true) + open))
            assertEquals(BackLayer.PenPanel, panel.backLayer(), "$open")
            val shut = reduce(panel, "back")
            assertTrue(shut.b("r.pen.on"), "$open")
            assertNull(shut.penPanel(), "$open")
            assertEquals(open["tool"], shut.s("r.pen.tool"))
            assertEquals(BackLayer.Pen, shut.backLayer(), "$open")
            assertFalse(reduce(shut, "back").b("r.pen.on"), "$open")
        }
    }

    @Test fun backPutsThePenDownAtOnceWhereNoPanelShows() {
        // A bar folded into its button shows no panel, whatever was open when it was folded.
        val folded = reader(mapOf("pen" to mapOf("on" to true, "sub" to "style", "tool" to "pen", "expanded" to false)))
        assertEquals(BackLayer.Pen, folded.backLayer())
        assertFalse(reduce(reader(mapOf("pen" to mapOf("on" to true, "tool" to "pen"))), "back").b("r.pen.on"))
    }

    @Test fun backAsksBeforeLeavingABookOnlyAfterEverythingElseIsShut() {
        val beside = initialCatalogState().update("screen" to "reader", "r.book" to 2, "r.split" to "translate", "opt.exitConfirm" to true)
        val alone = beside.reduce("back")
        assertFalse(alone.b("r.exitConfirm"))
        assertNull(alone.value("r.split"))
        assertTrue(alone.reduce("back").b("r.exitConfirm"))
    }

    @Test fun backClosesWhatIsOpenOnTheLibraryBeforeItLeaves() {
        val library = initialCatalogState()
        assertEquals(BackLayer.Leave, library.backLayer())
        assertEquals(BackLayer.SyncOffer, library.backLayer(syncOffer = true))
        assertEquals(BackLayer.NearbyReceive, library.update("receive.host" to "192.168.1.4", "sheet" to "filter").backLayer())
        assertEquals(BackLayer.NearbySend, library.update("share.link" to "http://192.168.1.4/x", "sheet" to "book").backLayer())

        val asked = library.update("folders.askScan" to true)
        assertEquals(BackLayer.FolderQuestion, asked.backLayer())
        assertFalse(asked.reduce("back").b("folders.askScan"))

        var state = library.reduce("set:lib.source:favorites").reduce("filt:fmt:EPUB").reduce("sheet:filter").reduce("sheet:authors")
        // The list of authors goes back to the filters it was opened from.
        state = state.reduce("back")
        assertEquals("filter", state.s("sheet"))
        state = state.reduce("back")
        assertEquals("", state.s("sheet"))
        assertEquals("favorites", state.s("lib.source"))
        state = state.reduce("back")
        assertEquals("all", state.s("lib.source"))
        assertEquals(listOf("EPUB"), state.strings("lib.f.fmt"))
        assertEquals(BackLayer.Filters, state.backLayer())
        state = state.reduce("back")
        assertEquals(emptyList(), state.strings("lib.f.fmt"))
        assertEquals(BackLayer.Leave, state.backLayer())
    }

    @Test fun backNeverClearsFiltersThatAreKept() {
        val kept = initialCatalogState().reduce("filt:fmt:EPUB").update("lib.pinned" to true)
        assertEquals(BackLayer.Leave, kept.backLayer())
        assertEquals(listOf("EPUB"), kept.reduce("back").strings("lib.f.fmt"))
    }

    @Test fun readerMenuReturnsFromSubpanelAndReopensAtThePanelRoot() {
        val fonts = reader(emptyMap()).reduce("zact:look").reduce("set:r.more:fonts")
        assertEquals("fonts", fonts.s("r.more"))

        val appearance = fonts.reduce("back")
        assertEquals("look", appearance.s("r.panel"))
        assertNull(appearance.value("r.more"))

        val reopened = fonts.reduce("zact:display").reduce("zact:look")
        assertEquals("look", reopened.s("r.panel"))
        assertNull(reopened.value("r.more"))
    }

    @Test fun queriesKeepLiteralNumbersAndColons() {
        val state = reduce(reader(emptyMap()), "set:q.text:12:30")
        assertEquals("12:30", state.s("q.text"))
        assertEquals("0042", reduce(state, "set:q.text:0042").s("q.text"))
    }

    @Test fun liveReaderReturnsToItsSearch() {
        val reading = initialCatalogState().reduce("go:search").reduce("set:q.tab:notes")
            .reduce("set:q.text:Field notes").reduce("open:42")
        val search = reading.reduce("back")
        assertEquals("search", search.s("screen"))
        assertEquals("notes", search.s("q.tab"))
        assertEquals("Field notes", search.s("q.text"))
        assertEquals("library", search.reduce("back").s("screen"))
    }

    @Test fun readerQuickToolsMoveInOrderAndReset() {
        val start = initialCatalogState()
        val changed = start.reduce("qbt:find").reduce("qbm:find:-1")
        assertEquals(listOf("pen", "eraser", "touchx", "menu", "toc", "notebook", "bm", "prev", "next", "find", "tts"), changed.strings("r.qb"))
        assertEquals(changed.strings("r.qb"), changed.reduce("qbm:pen:-1").strings("r.qb"))
        assertEquals(start.strings("r.qb"), changed.reduce("qbreset").strings("r.qb"))
    }

    @Test fun quickToolDraggedToAPlaceLandsThere() {
        val start = initialCatalogState()
        assertEquals(listOf("toc", "pen", "eraser", "touchx", "menu", "notebook", "bm", "prev", "next", "tts"),
            start.reduce("qbmove:toc:0").strings("r.qb"))
        assertEquals(start.strings("r.qb"), start.reduce("qbmove:toc:99").strings("r.qb"))
    }

    @Test fun quickToolsStopAtTheLimit() {
        var state = initialCatalogState()
        listOf("find", "backpos", "fplus", "fminus", "progress").forEach { state = state.reduce("qbt:$it") }
        assertEquals(QUICK_TOOL_LIMIT, state.strings("r.qb").size)
    }

    @Test fun penButtonSettlesOnTheNearerEdgeAndTheBarsFollowIt() {
        val start = initialCatalogState()
        assertEquals("right", start.fabSide())
        assertEquals("right", start.penDock())
        val moved = start.reduce("fab:0.3:0.25")
        assertEquals(0.0, moved.fabX(), 0.0)
        assertEquals(0.25, moved.fabY(), 0.0001)
        assertEquals("left", moved.penDock())
        assertEquals("top", moved.reduce("penDock:top").penDock())
        val beside = moved.reduce("penDock:top").reduce("penDock:side")
        assertEquals("left", beside.penDock())
        assertEquals("side", beside.s("r.pen.dock"))
        assertEquals("right", beside.reduce("fab:0.9:0.4").penDock())
        assertEquals("bottom", beside.reduce("penDock:bottom").reduce("fab:0.9:0.4").penDock())
        assertEquals("left", moved.reduce("penDock:right").penDock())
    }

    @Test fun thePenButtonOpensThePenBarAtOnceAndTheBarStaysWhileItIsUsed() {
        val open = initialCatalogState().reduce("penSphere")
        assertTrue(open.b("r.pen.on"))
        assertTrue(open.penExpanded())
        assertFalse(open.b("r.quickOpen"))
        // Picking a pen or a tool, or writing on the page, keeps the bar.
        assertTrue(open.reduce("penPreset:1").penExpanded())
        assertTrue(open.reduce("penTool:lasso").penExpanded())
        assertTrue(open.reduce("penFold").penExpanded())
        val tapped = open.reduce("zone:4")
        assertTrue(tapped.b("r.pen.on"))
        assertTrue(tapped.penExpanded())
        // The button folds the bar and brings it back; the bar's own close button puts the pen down.
        val folded = open.reduce("penSphere")
        assertFalse(folded.penExpanded())
        assertTrue(folded.b("r.pen.on"))
        assertTrue(folded.reduce("penSphere").penExpanded())
        // A pen that nears the page to write folds the bar as the button does, and stays in hand.
        val nearing = open.reduce("penFoldBar")
        assertFalse(nearing.penExpanded())
        assertTrue(nearing.b("r.pen.on"))
        assertTrue(nearing.reduce("penSphere").penExpanded())
        assertFalse(open.reduce("pendone").b("r.pen.on"))
        // A shortcut that takes the pen opens the same bar.
        assertTrue(initialCatalogState().reduce("zact:pen").penExpanded())
        // On a page that takes no ink the button opens the shortcuts, which a touch on the page puts away.
        val shortcuts = initialCatalogState().reduce("fabTap")
        assertTrue(shortcuts.b("r.quickOpen"))
        assertFalse(shortcuts.b("r.pen.on"))
        assertTrue(shortcuts.penToolsOpen())
        assertFalse(shortcuts.reduce("zone:4").b("r.quickOpen"))
    }

    @Test fun bookmarkIsDeletedFromItsRow() {
        val marked = initialCatalogState().update("r.bms" to listOf(3, 9, 12))
        assertEquals(listOf(3, 12), marked.reduce("bmdel:9").ints("r.bms"))
    }

    @Test fun inkIsScopedToBookAndPage() {
        val first = reduce(reader(mapOf("book" to 0, "page" to 8)), "ink:3:#000:1,2 3,4")
        val second = reduce(first, "turn:1")
        assertEquals(emptyList<DemoStroke>(), second.ink())
        val previous = reduce(second, "turn:-1")
        assertEquals(listOf(DemoStroke(3f, "#000", "1,2 3,4")), previous.ink())
        assertEquals(emptyList<DemoStroke>(), reduce(previous, "eraseink:0").ink())
    }

    @Test fun undoAndRedoMoveStrokesBetweenStacksAndClearOnNewStroke() {
        val drawn = reduce(reader(mapOf("book" to 0, "page" to 4)), "ink:3:#1E1D1B:1,2 3,4")
        val undone = reduce(drawn, "undo")
        assertEquals(emptyList<DemoStroke>(), undone.ink())
        assertEquals(1, undone.redoInk().size)

        val redone = reduce(undone, "redo")
        assertEquals(listOf(DemoStroke(3f, "#1E1D1B", "1,2 3,4")), redone.ink())
        assertTrue(redone.redoInk().isEmpty())

        val clearedRedo = reduce(reduce(drawn, "undo"), "ink:2:#000:5,6 7,8")
        assertTrue(clearedRedo.redoInk().isEmpty())
        assertEquals(1, clearedRedo.ink().size)
    }

    @Test fun liveNoteCardSavesCitedEntryAndSupportsBidirectionalReturn() {
        val base = initialCatalogState().let { s ->
            s.copy(fixture = s.fixture.copy(sampleDocument = DocumentTimeline(120, emptyList(), emptyList())))
        }
        val start = base.reduce("open:4").reduce("jump:14")
        val cardOpen = start.reduce("liveOpen:Sayfa başı alıntısı")
        assertTrue(cardOpen.liveNoteOpen())
        val saved = cardOpen.reduce("liveText:Önemli tanım").reduce("liveSave")
        assertFalse(saved.liveNoteOpen())
        assertEquals(1, saved.studyNotebooks().single().count)
        val entry = saved.studyEntries().single()
        assertEquals("Sayfa başı alıntısı", entry.quote)
        assertEquals("Önemli tanım", entry.body)
        assertEquals(14, entry.page)

        val jumped = saved.reduce("noteCiteJump:${entry.noteId}:4:14:${entry.id}")
        assertEquals("reader", jumped.s("screen"))
        assertEquals(14, jumped.i("r.page"))
        assertEquals(entry.noteId, jumped.s("r.returnNote.noteId"))

        val returned = jumped.reduce("noteReturn")
        assertEquals("notes", returned.s("screen"))
        assertEquals(entry.noteId, returned.s("notes.active"))
        assertEquals(entry.id, returned.s("notes.focusEntry"))
        assertNull(returned.value("r.returnNote"))
    }

    @Test fun floatingPenBarControlsDockPalmLockAndTemplates() {
        val initial = initialCatalogState()
        assertEquals("right", initial.penDock())
        assertEquals("left", initial.reduce("set:hand:left").penDock())
        assertEquals("bottom", initial.reduce("set:hand:left").reduce("penDock:bottom").penDock())
        val state = initial
            .reduce("penSphere")
            .reduce("penDock:right")
            .reduce("penTool:pencil")
            .reduce("penPalm")
            .reduce("noteTemplate:grid")
        assertTrue(state.b("r.pen.on"))
        // Picking a tool leaves the bar where it is.
        assertTrue(state.penExpanded())
        assertEquals("right", state.penDock())
        assertEquals("pencil", state.s("r.pen.tool"))
        assertTrue(state.penPalmLock())
        assertTrue(state.b("r.touch"))
        assertFalse(state.readerTouchEnabled())
        assertEquals("grid", state.noteTemplate())
    }

    @Test fun penExitPreservesTheUsersTouchPreference() {
        for (fingerEnabled in listOf(true, false)) {
            val drawing = initialCatalogState()
                .update("screen" to "reader", "r.menu" to false, "r.touch" to fingerEnabled)
                .reduce("penSphere")
                .reduce("penPalm")
            val collapsed = drawing.reduce("penSphere")
            assertTrue(collapsed.b("r.pen.on"))
            assertFalse(collapsed.readerTouchEnabled())

            for (exit in listOf("pendone", "back")) {
                val exited = collapsed.reduce(exit)
                assertFalse(exited.b("r.pen.on"))
                assertEquals(fingerEnabled, exited.readerTouchEnabled())
            }
            assertEquals(fingerEnabled, drawing.reduce("penPalm").readerTouchEnabled())
        }
    }

    @Test fun studyPadKeepsItsAspectWhenSaved() {
        val note = initialCatalogState()
            .reduce("liveOpen:Sample")
            .reduce("liveMode:ink")
            .reduce("liveInk:3:#1E1D1B:100,200 400,600:4.5")
            .reduce("liveToSplit")
        assertEquals(4.5f, note.studyEntries().first().inkStrokes.single().paperAspect)
    }

    @Test fun thicknessRailCoversTheWholeStoredRange() {
        assertEquals(1, penWidthAtFraction(0f))
        assertEquals(18, penWidthAtFraction(1f))
        assertEquals(1, penWidthAtFraction(-0.4f))
        assertEquals(18, penWidthAtFraction(1.7f))
        assertEquals(1, penWidthAtFraction(Float.NaN))
        for (width in 1..18) assertEquals(width, penWidthAtFraction(penWidthFraction(width)))
        assertEquals(0f, penWidthFraction(-3))
        assertEquals(1f, penWidthFraction(40))
    }

    @Test fun thicknessIsWrittenToTheSelectedSlotAndFeedsTheStrokeWidth() {
        var state = initialCatalogState().reduce("penPreset:1").reduce("penPresetTip:brush").reduce("set:r.pen.w:18")
        assertEquals(18, state.penPreset(1).width)
        assertEquals(3, state.penPreset(0).width)
        assertEquals(3, state.penPreset(2).width)
        assertEquals(18f * 1.1f, penToolWidth(state.s("r.pen.tool"), state.i("r.pen.w").toFloat()))
        state = state.reduce("penPreset:0").reduce("set:r.pen.w:1")
        assertEquals(1, state.penPreset(0).width)
        assertEquals(18, state.reduce("penPreset:1").i("r.pen.w"))
    }

    @Test fun theWritingPensAreAsThickAsEachOtherAtTheSameNumber() {
        // How wide each comes out under an ordinary hand, for a width of one: the app's own drawing
        // at a pressure of 0.6, and a pen engine as measured on the device.
        val software = mapOf("pen" to 0.99f, "ballpoint" to 1f, "pencil" to 0.99f, "charcoal" to 0.99f, "brush" to 0.9f)
        val engine = mapOf("pen" to 0.89f, "ballpoint" to 1.23f, "pencil" to 0.94f, "charcoal" to 1.23f)
        for ((drawn, native) in listOf(software to false, engine to true)) {
            val widths = drawn.map { (tool, gain) -> io.github.zaryob.fumiha.ink.penToolWidth(tool, 6f, native) * gain }
            assertTrue(widths.max() < widths.min() * 1.45f, "$widths")
        }
        for (tool in listOf("pen", "ballpoint", "pencil", "charcoal")) assertEquals(6f, penShownWidth(tool, 6f))
        // The engine's brush is broader on purpose: at the others' width it was one more pencil.
        assertEquals(6f * 1.9f, io.github.zaryob.fumiha.ink.penToolWidth("brush", 6f, engine = true))
    }

    @Test fun penSlotSelectsFirstThenTogglesItsSettingsPanel() {
        val selected = initialCatalogState().reduce("penSphere").reduce("penPreset:1")
        assertNull(selected.penPanel())
        assertTrue(selected.penExpanded())
        val open = selected.reduce("penPreset:1")
        assertEquals("style", open.penPanel())
        assertNull(open.reduce("penPreset:1").penPanel())
        assertNull(open.reduce("penPreset:2").penPanel())
        assertNull(open.reduce("penSphere").reduce("penSphere").penPanel())
    }

    @Test fun aPickedToolKeepsTheBarAndItsPanelOpensOnASecondTap() {
        val erasing = initialCatalogState().update("r.quick" to false).reduce("penSphere").reduce("penTool:eraser")
        assertNull(erasing.penPanel())
        assertTrue(erasing.penExpanded())
        val reopened = erasing.reduce("penTool:eraser")
        assertTrue(reopened.penExpanded())
        assertEquals("eraser", reopened.penPanel())
        assertEquals("eraser", reopened.reduce("set:r.pen.erase:area").penPanel())
        val hidden = reopened.reduce("penTool:eraser")
        assertNull(hidden.penPanel())
        assertEquals("eraser", hidden.reduce("penTool:eraser").penPanel())
        // Shapes are chosen from their list, which shuts once one is picked.
        val shapes = hidden.reduce("penTool:shapes")
        assertEquals("shapes", shapes.penPanel())
        assertTrue(shapes.penExpanded())
        val circle = shapes.reduce("penShape:circle")
        assertEquals("circle", circle.penShape())
        assertNull(circle.penPanel())
        assertTrue(circle.penExpanded())
        val more = hidden.reduce("penSub:more")
        assertEquals("more", more.penPanel())
        assertEquals("dock", more.reduce("penSub:dock").penPanel())
        assertNull(more.reduce("penTool:underline").penPanel())
        assertEquals("more", more.reduce("penPalm").penPanel())
        assertNull(more.reduce("pendone").reduce("zact:pen").penPanel())
    }

    @Test fun penPresetsKeepIndependentSettings() {
        var state = initialCatalogState()
        val colors = listOf("#B84336", "#D4A017", "#2E5E8E")
        for ((index, color) in colors.withIndex()) {
            state = state.reduce("penPreset:$index")
                .reduce("penPresetTip:marker")
                .reduce("set:r.pen.color:$color")
                .reduce("set:r.pen.w:${index + 2}")
        }
        for ((index, color) in colors.withIndex()) {
            state = state.reduce("penPreset:$index")
            assertEquals("marker", state.s("r.pen.tool"))
            assertEquals(color, state.s("r.pen.color"))
            assertEquals(index + 2, state.i("r.pen.w"))
        }
    }

    @Test fun folderNavigationFromRailAndFormatTabsWorkCleanly() {
        val fromNotes = initialCatalogState()
            .reduce("go:notes")
            .reduce("set:lib.source:folders")
        assertEquals("library", fromNotes.s("screen"))
        assertEquals("folders", fromNotes.s("lib.source"))

        val safFolderKey = "content://com.android.externalstorage.documents/tree/primary%3APDFs\nprimary:PDFs"
        val entered = fromNotes.reduce("dir:$safFolderKey")
        assertEquals(safFolderKey, entered.s("lib.dir"))

        val pdfTab = entered.reduce("tabFmt:EPUB").reduce("tabFmt:PDF")
        assertEquals(listOf("PDF"), pdfTab.strings("lib.f.fmt"))
    }

    @Test fun everyShapeOfTheDevicesPickerIsDrawnAndKeepsItsLineStyle() {
        assertEquals(9, penShapes.size)
        for (shape in listOf("triangle", "trapezoid", "pentagon", "hexagon", "rect", "circle")) {
            val points = buildShapeStrokePoints(shape, 100f to 100f, 300f to 260f)
            // A closed shape ends where it starts and stays inside the dragged box.
            assertEquals(points.first().first, points.last().first, 0.5f, shape)
            assertEquals(points.first().second, points.last().second, 0.5f, shape)
            assertTrue(points.all { (x, y) -> x in 99f..301f && y in 99f..261f }, shape)
        }
        assertEquals(6, buildShapeStrokePoints("pentagon", 0f to 0f, 100f to 100f).size)
        assertEquals(7, buildShapeStrokePoints("hexagon", 0f to 0f, 100f to 100f).size)
        // The arrow ends on its tip's barbs, the wave reaches from start to end.
        assertEquals(5, buildShapeStrokePoints("arrow", 0f to 0f, 200f to 0f).size)
        val wave = buildShapeStrokePoints("wave", 0f to 50f, 300f to 50f)
        assertEquals(0f, wave.first().first, 0.01f)
        assertEquals(300f, wave.last().first, 0.01f)
        assertTrue(wave.any { it.second != 50f })

        assertNull(shapeDashIntervals("solid", 3f))
        assertTrue(shapeLineStyles.drop(1).all { shapeDashIntervals(it, 3f) != null })

        val drawn = initialCatalogState().reduce("open:0").reduce("penShape:hexagon").reduce("penDash:dashdot")
            .reduce("ink:3:#1E1D1B:100,100 300,100 300,300:shapes:0:dashdot")
        assertEquals("hexagon", drawn.penShape())
        assertEquals("dashdot", drawn.penDash())
        assertEquals("dashdot", drawn.ink().single().dash)
        // A partly erased dashed shape keeps its style on what is left.
        val erased = drawn.reduce("eraseInkAt:page:partial:10:200,95 200,105")
        assertTrue(erased.ink().isNotEmpty())
        assertTrue(erased.ink().all { it.dash == "dashdot" })
    }

    @Test fun shapesGeometricEraseAndLassoRectWorkCleanly() {
        val shapePts = buildShapeStrokePoints("rect", 100f to 200f, 300f to 400f)
        assertEquals(5, shapePts.size)
        val circlePts = buildShapeStrokePoints("circle", 100f to 100f, 200f to 200f)
        assertEquals(33, circlePts.size)

        val drawn = initialCatalogState()
            .reduce("open:0")
            .reduce("penShape:rect")
            .reduce("ink:3:#1E1D1B:100,100 300,100 300,300 100,300 100,100")
            .reduce("ink:3:#B84336:700,700 800,800")
        assertEquals("shapes", drawn.s("r.pen.tool"))
        assertEquals("rect", drawn.penShape())
        assertEquals(2, drawn.ink().size)

        val erased = drawn.reduce("eraseInkAt:page:25:150,100 155,102")
        assertEquals(1, erased.ink().size)
        assertEquals("#B84336", erased.ink().single().c)

        val lassoed = erased.reduce("lassoRect:100:120:420:280:Seçili kement metni")
        assertTrue(lassoed.liveNoteOpen())
        assertEquals("Seçili kement metni", lassoed.s("r.live.quote"))
        assertEquals("text", lassoed.s("r.live.mode"))
    }

    @Test
    fun studyNotebookAcceptsSketchEntriesAndSplitNotebookTargetedNotes() {
        val strokes = listOf(DemoStroke(3.5f, "#1E1D1B", "100,120 240,180 320,210"))
        val encoded = encodeStudyInk(strokes)
        assertEquals(strokes, decodeStudyInk(encoded))

        val base = initialCatalogState().reduce("go:notes").reduce("noteCreate:Optik")
        val nbId = base.s("notes.active")
        assertEquals("Optik", base.studyNotebooks().first { it.id == nbId }.title)

        val sketched = base.reduce("noteAddSketch:$encoded")
        val sketchEntry = sketched.studyEntries().first { it.noteId == nbId }
        assertEquals("ink", sketchEntry.kind)
        assertEquals(1, sketchEntry.inkStrokes.size)
        val wideStroke = sketchEntry.inkStrokes.single().copy(paperAspect = 2f)
        val wideNote = base.reduce("noteAddSketch:${encodeStudyInk(listOf(wideStroke))}")
        assertEquals(2f, wideNote.studyEntries().first().inkStrokes.single().paperAspect)

        val noted = sketched.reduce("noteAddEntry:$nbId:Snell kırılma formülü")
        val textEntry = noted.studyEntries().first { it.noteId == nbId && it.kind == "text" }
        assertEquals("Snell kırılma formülü", textEntry.body)

        val returned = initialCatalogState().reduce("set:lib.source:folders").reduce("dir:Roman").reduce("lib")
        assertEquals("library", returned.s("screen"))
        assertEquals("all", returned.s("lib.source"))
        assertEquals("", returned.s("lib.dir"))
    }

    @Test
    fun studyNotebookSupportsRenameEntryEditReorderDeleteAndInkLiveToSplit() {
        val base = initialCatalogState().reduce("go:notes").reduce("noteCreate:İlk Adım")
        val nbId = base.s("notes.active")
        val renamed = base.reduce("noteRename:$nbId:Tez Notları")
        assertEquals("Tez Notları", renamed.studyNotebooks().first { it.id == nbId }.title)

        val withEntries = renamed
            .reduce("noteAddEntry:$nbId:Birinci madde")
            .reduce("noteAddEntry:$nbId:İkinci madde")
        val firstId = withEntries.studyEntries().first { it.body == "İkinci madde" }.id
        val secondId = withEntries.studyEntries().first { it.body == "Birinci madde" }.id

        val edited = withEntries.reduce("noteEntryEdit:$firstId:Güncel: ikinci madde")
        assertEquals("Güncel: ikinci madde", edited.studyEntries().first { it.id == firstId }.body)

        val moved = edited.reduce("noteEntryMove:$firstId:1")
        val orderedIds = moved.studyEntries().filter { it.noteId == nbId }.map { it.id }
        assertEquals(listOf(secondId, firstId), orderedIds)

        val entryDeleted = moved.reduce("noteEntryDelete:$firstId")
        assertEquals(listOf(secondId), entryDeleted.studyEntries().filter { it.noteId == nbId }.map { it.id })

        val inkLiveSplit = reader(emptyMap())
            .reduce("noteCreate:Çizim Defteri")
            .reduce("lassoNote:Alıntı")
            .reduce("liveInk:3:#1E1D1B:10,10 100,100")
            .reduce("liveToSplit")
        assertEquals("text", inkLiveSplit.s("r.split"))
        assertFalse(inkLiveSplit.b("r.pen.on"))

        val notebookDeleted = entryDeleted.reduce("noteDelete:$nbId")
        assertFalse(notebookDeleted.studyNotebooks().any { it.id == nbId })
    }

    @Test
    fun eraserDetectsFastCrossSwipesSinglePointsAndWidePageMarkers() {
        val horizontalLine = DemoStroke(3f, "#1E1D1B", "100,200 500,200", kind = "pen")
        val dotStroke = DemoStroke(4f, "#1E1D1B", "300,200", kind = "pen")
        val wideMarker = DemoStroke(5f, "#E4C680", "100,200 500,200", kind = "marker", pageWidth = 48f)

        // Fast vertical swipe whose endpoints are far from y=200 must still intersect y=200.
        assertEquals(
            setOf(0),
            findErasedStrokeIndices(listOf(horizontalLine), listOf(300f to 100f, 300f to 300f), radius = 18f),
        )
        // Single-point stroke hit by passing eraser segment.
        assertEquals(
            setOf(0),
            findErasedStrokeIndices(listOf(dotStroke), listOf(250f to 200f, 350f to 200f), radius = 18f),
        )
        // Marker width uses pageWidth (48f -> half 24f; + 18f radius = 42f >= 38f).
        assertEquals(
            setOf(0),
            findErasedStrokeIndices(listOf(wideMarker), listOf(200f to 238f, 400f to 238f), radius = 18f),
        )
    }

    @Test
    fun underlineAndStrikeStraightenFreehandSamplesIntoCleanLines() {
        val wobbly = listOf(100f to 200f, 160f to 209f, 230f to 192f, 320f to 201f)
        val underline = snapLinearMarkPoints(wobbly, "underline")
        val strike = snapLinearMarkPoints(wobbly, "strike")

        assertEquals(2, underline.size)
        assertEquals(underline[0].second, underline[1].second, 0.01f)
        assertEquals(100f, underline[0].first, 0.01f)
        assertEquals(320f, underline[1].first, 0.01f)

        assertEquals(2, strike.size)
        assertEquals(strike[0].second, strike[1].second, 0.01f)

        // Even moderately sloped drags with underline/strike snap horizontally; only steep vertical drags don't.
        val slopedUnderline = snapLinearMarkPoints(listOf(100f to 100f, 180f to 135f, 260f to 150f), "underline")
        assertEquals(slopedUnderline[0].second, slopedUnderline[1].second, 0.01f)

        val steepVertical = snapLinearMarkPoints(listOf(100f to 100f, 108f to 185f, 112f to 260f), "underline")
        assertEquals(listOf(100f to 100f, 112f to 260f), steepVertical)

        assertEquals(wobbly, snapLinearMarkPoints(wobbly, "pen"))
    }

    @Test
    fun lassoCancelRestoresActivePresetInsteadOfResettingToFountainPen() {
        val ballpointSelected = reduce(
            reduce(reader(emptyMap()), "penPreset:2"),
            "penPresetTip:ballpoint",
        ).let { reduce(it, "penTool:lasso") }
        assertEquals("lasso", ballpointSelected.s("r.pen.tool"))

        val cancelled = reduce(ballpointSelected, "lassoCancel")
        assertEquals("ballpoint", cancelled.s("r.pen.tool"))
        assertEquals("#2E5E8E", cancelled.s("r.pen.color"))
        assertNull(cancelled.value("r.pen.sub"))
    }

    @Test
    fun areaEraserSplitsTouchedStrokesAndPreservesStrokeMetadata() {
        val drawn = DemoStroke(6f, "#2E5E8E", "100,200 400,200", kind = "pen", pageWidth = 12f, paperAspect = 1.4f)
        val split = eraseStrokesWithMode(
            strokes = listOf(drawn),
            eraserPoints = listOf(250f to 160f, 250f to 240f),
            radius = 20f,
            areaMode = true,
        )
        assertEquals(2, split.size)
        assertTrue(split.all { it.kind == "pen" && it.c == "#2E5E8E" && it.pageWidth == 12f && it.paperAspect == 1.4f })
        val xs = split.flatMap { parseStrokePoints(it.pts).map { p -> p.first } }
        assertTrue(xs.min() <= 100.5f && xs.max() >= 399.5f)
        assertTrue(split.none { s -> parseStrokePoints(s.pts).any { (x, _) -> x in 232f..268f } })
    }

    @Test
    fun areaEraserClearsWhatALoopEnclosesAndLeavesInkOutsideIt() {
        val inside = DemoStroke(6f, "#2E5E8E", "300,300 340,310 380,300", kind = "pen")
        val crossing = DemoStroke(6f, "#2E5E8E", "100,330 600,330", kind = "pen")
        val outside = DemoStroke(6f, "#2E5E8E", "700,700 760,700", kind = "pen")
        val loop = (0..24).map { step ->
            val angle = step * 2 * kotlin.math.PI / 24
            (340f + 120f * kotlin.math.cos(angle).toFloat()) to (310f + 120f * kotlin.math.sin(angle).toFloat())
        }
        assertTrue(eraserLoop(loop) != null)

        val erased = eraseStrokesWithMode(listOf(inside, crossing, outside), loop, radius = 10f, areaMode = true)

        assertTrue(inside !in erased)
        assertTrue(outside in erased)
        val kept = erased.filter { it != outside }.flatMap { parseStrokePoints(it.pts).map { p -> p.first } }
        assertTrue(kept.isNotEmpty() && kept.none { it in 215f..465f })
        assertTrue(kept.min() <= 100.5f && kept.max() >= 599.5f)
    }

    @Test
    fun rubbingBackAndForthIsNotTreatedAsALoop() {
        val rub = listOf(100f to 200f, 300f to 204f, 110f to 208f, 300f to 212f, 105f to 216f, 290f to 220f, 108f to 206f)
        assertNull(eraserLoop(rub))
        val below = DemoStroke(6f, "#2E5E8E", "150,400 250,400", kind = "pen")
        assertEquals(listOf(below), eraseStrokesWithMode(listOf(below), rub, radius = 20f, areaMode = true))
    }

    @Test
    fun theNotebooksEntryListsNotebooksAndPickingOneOpensItsPage() {
        val listing = reader(emptyMap()).reduce("lib").reduce("notesIndex")
        assertEquals("notes", listing.s("screen"))
        assertTrue(listing.b("notes.browse"))

        val opened = listing.reduce("noteOpen:nb-1")
        assertEquals("notes", opened.s("screen"))
        assertFalse(opened.b("notes.browse"))
        assertEquals("nb-1", opened.s("notes.active"))

        assertFalse(listing.reduce("noteCreate:Yeni").b("notes.browse"))
    }

    @Test fun openingBooksKeepsThemAsTabs() {
        val state = initialCatalogState().reduce("open:3").reduce("lib").reduce("open:7").reduce("open:3")
        assertEquals(listOf(3, 7), state.readerTabs())
        assertEquals(3, state.i("r.book"))
        assertEquals("reader", state.s("screen"))
    }

    @Test fun sixthTabClosesTheLeastRecentlyUsedOne() {
        var state = initialCatalogState()
        (1..5).forEach { state = state.reduce("open:$it") }
        state = state.reduce("open:1").reduce("open:6")
        assertEquals(listOf(1, 3, 4, 5, 6), state.readerTabs())
        assertEquals(6, state.i("r.book"))
    }

    @Test fun closingTheActiveTabMovesToItsNeighbour() {
        var state = initialCatalogState().reduce("open:1").reduce("open:2").reduce("open:3").reduce("open:2")
        state = state.reduce("tabclose:2")
        assertEquals(listOf(1, 3), state.readerTabs())
        assertEquals(3, state.i("r.book"))
        state = state.reduce("tabclose:3")
        assertEquals(1, state.i("r.book"))
        assertEquals("reader", state.s("screen"))
    }

    @Test fun closingTheLastTabReturnsToTheLibrary() {
        val state = initialCatalogState().reduce("open:4").reduce("tabclose:4")
        assertTrue(state.readerTabs().isEmpty())
        assertEquals("library", state.s("screen"))
    }
    /** The button over a page that leads back to the note it was opened from goes with that book, not the next. */
    @Test fun theWayBackToANoteGoesWithTheBookItCameFrom() {
        val marked = initialCatalogState().reduce("open:3")
            .update("r.returnNote" to mapOf("noteId" to "nb-1", "noteTitle" to "Notlar", "page" to 4))
        assertEquals("nb-1", marked.s("r.returnNote.noteId"))
        assertNull(marked.reduce("open:7").value("r.returnNote"))
        assertNull(marked.reduce("tabclose:3").value("r.returnNote"))
    }

    @Test fun theWayBackToANoteGoesWhenThePageTurns() {
        val marked = initialCatalogState().reduce("open:3")
            .update("r.returnNote" to mapOf("noteId" to "nb-1", "noteTitle" to "Notlar", "page" to 4))
        assertNull(marked.reduce("turn:1").value("r.returnNote"))
        assertNull(marked.reduce("zact:prev").value("r.returnNote"))
        // With the notebook in a tab of its own that tab is the way back, so a turn keeps the hint.
        val tabbed = marked.update("r.split" to "text", "r.splitTabbed" to true, "r.scrap.full" to false)
        assertTrue(tabbed.notebookInTab())
        assertEquals("nb-1", tabbed.reduce("turn:1").s("r.returnNote.noteId"))
    }

    @Test fun theWayBackToANoteGoesWhenTheReaderIsLeft() {
        val marked = initialCatalogState().reduce("open:3")
            .update("r.returnNote" to mapOf("noteId" to "nb-1", "noteTitle" to "Notlar", "page" to 4))
        val left = marked.reduce("libDirect")
        assertEquals("library", left.s("screen"))
        assertNull(left.value("r.returnNote"))
        // And the book comes back with nothing hanging over its first line.
        assertNull(left.reduce("open:3").value("r.returnNote"))
    }

    @Test fun closingABackgroundTabKeepsTheOpenBook() {
        val state = initialCatalogState().reduce("open:1").reduce("open:2").update("r.menu" to true).reduce("tabclose:1")
        assertEquals(listOf(2), state.readerTabs())
        assertEquals(2, state.i("r.book"))
        assertTrue(state.b("r.menu"))
    }

    /** Three books begun, the first of them read last. */
    private fun shelfOfThree(): UiState {
        val books = (1..3).map { DemoBook(it, "Kitap $it", "Yazar", "EPUB", 40, "", 0, emptyList(), 1.0, "", it, 0, 10, false) }
        return initialCatalogState().withCatalog(books, CatalogView(recent = books))
    }

    @Test fun openBooksStandFromTheOneReadLast() {
        val state = shelfOfThree().reduce("open:1").reduce("open:2").reduce("open:3").reduce("open:1").reduce("lib")
        assertEquals(listOf(1, 3, 2), state.openBooks().map { it.id })
        assertEquals(listOf(1, 3, 2), state.stripBooks().map { it.id })
        assertEquals(listOf(1, 2), state.reduce("tabclose:3").stripBooks().map { it.id })
    }

    @Test fun theStripHasOneBookWhileNoOtherIsOpen() {
        val state = shelfOfThree()
        val last = state.recent.first()
        assertEquals(listOf(last.id), state.stripBooks().map { it.id })
        // Once the other is closed, the book still open stands there, not the one that was read last.
        val other = state.recent.last()
        val left = state.reduce("open:${other.id}").reduce("open:${last.id}").reduce("lib").reduce("tabclose:${last.id}")
        assertEquals(listOf(other.id), left.stripBooks().map { it.id })
    }

    @Test fun aFinishedBookIsNotOneToGoOnWith() {
        val three = shelfOfThree().reduce("open:1").reduce("open:2").reduce("open:3").reduce("lib")
        fun finished(vararg ids: Int): UiState {
            val books = three.books.map { if (it.id in ids) it.copy(p = 100) else it }
            return three.withCatalog(books, CatalogView(recent = books.filter { it.p < 100 }))
        }
        // It stays open, and leaves the strip to the others.
        assertEquals(listOf(3, 2, 1), finished(3).openBooks().map { it.id })
        assertEquals(listOf(2, 1), finished(3).stripBooks().map { it.id })
        assertEquals(listOf(1), finished(2, 3).stripBooks().map { it.id })
        assertEquals(emptyList(), finished(1, 2, 3).stripBooks().map { it.id })
    }

    @Test fun closingABookInTheLibrarysListKeepsItInTheLibrary() {
        var state = shelfOfThree().reduce("open:1").reduce("open:2").reduce("lib").reduce("sheet:open")
        state = state.reduce("tabclose:2")
        assertEquals("library", state.s("screen"))
        assertEquals("open", state.s("sheet"))
        assertTrue(state.books.any { it.id == 2 })
        // The list goes away with its last book.
        state = state.reduce("tabclose:1")
        assertEquals("", state.s("sheet"))
        assertEquals("library", state.s("screen"))
    }

    @Test fun backFromTheListOfOpenBooksShutsTheMenu() {
        val listed = initialCatalogState().reduce("open:1").reduce("open:2").reduce("zact:menu").reduce("panel:books")
        assertEquals("books", listed.s("r.panel"))
        val shut = listed.reduce("back")
        assertFalse(shut.b("r.menu"))
        assertEquals("reader", shut.s("screen"))
        assertEquals("", shut.reduce("zact:menu").s("r.panel"))
    }

    @Test fun whatIsLeftIsKnownForEveryOpenBook() {
        val state = initialCatalogState().update(
            "lib.openLeft" to listOf(BookLeft(1, 12, false), BookLeft(2, 0, true)),
            "lib.leftBook" to 3, "lib.leftMin" to 40, "lib.leftGuess" to true,
        )
        assertEquals(BookLeft(1, 12, false), state.leftInBook(1))
        assertEquals(null, state.leftInBook(2))
        assertEquals(BookLeft(3, 40, true), state.leftInBook(3))
        assertEquals(null, state.leftInBook(4))
    }

    @Test fun openingTheMenuOncePutsItsHintAway() {
        val hinted = initialCatalogState().reduce("open:1").update("r.menuHint" to true)
        // Turning a page is not finding the menu: the hint stays.
        assertTrue(hinted.reduce("turn:1").b("r.menuHint"))
        val opened = hinted.reduce("zact:menu")
        assertTrue(opened.b("r.menu"))
        assertFalse(opened.b("r.menuHint"))
        // Shut again, the menu has still been found.
        assertFalse(opened.reduce("zact:menu").b("r.menuHint"))
    }

    @Test fun savedTabsAreRestoredWithoutMissingBooks() {
        val (tabs, used) = restoreReaderTabs(
            saved = listOf(1, 2, 3), savedUsed = listOf(3, 1, 2),
            current = listOf(9), currentUsed = listOf(9), known = setOf(1, 3, 9),
        )
        assertEquals(listOf(1, 3, 9), tabs)
        assertEquals(listOf(3, 1, 9), used)
    }

    @Test fun restoredTabsStayWithinTheLimit() {
        val (tabs, used) = restoreReaderTabs(
            saved = listOf(1, 2, 3, 4, 5), savedUsed = listOf(5, 4, 3, 2, 1),
            current = listOf(6), currentUsed = listOf(6), known = (1..6).toSet(),
        )
        assertEquals(listOf(1, 2, 3, 4, 6), tabs)
        assertEquals(listOf(4, 3, 2, 1, 6), used)
    }

    private fun reader(fields: Map<String, Any?>): UiState {
        val data = mapOf("screen" to "reader", "r" to fields)
        return UiState(
            data,
            Fixture(data, emptyList(), emptyList(), emptyList(), DocumentTimeline(312, emptyList(), emptyList())),
            emptyList(),
        )
    }

    private fun reduce(state: UiState, action: String) = Reducer(state).dispatch(action)

    @Test fun thePartialEraserRubsOnlyWhatItCrossesAndLeavesALoopsInsideAlone() {
        fun line(y: Float) = mapOf("w" to 3f, "c" to "#1E1D1B", "pts" to "100,$y 500,$y")
        val inside = line(300f)
        val crossed = line(100f)
        // A closed loop around the first line that also cuts across the second one.
        val loop = "page:partial:10:50,250 550,250 550,350 50,350 50,250 300,40 300,160"
        val (after, changed) = applyEraseInkAtPayload(listOf(inside, crossed), loop, "stroke")
        assertTrue(changed)
        val strokes = after.map { parseDemoStroke(it as Map<*, *>) }
        // The enclosed line survives untouched; the crossed one is cut in two places, into three.
        assertEquals(inside["pts"], strokes.first().pts)
        assertEquals(4, strokes.size)
        assertEquals("partial", penEraseMode("partial"))
        assertEquals("stroke", penEraseMode(""))
    }

    @Test fun aPenPickedBesideThePageLeavesThePageOutOfPenMode() {
        val picked = initialCatalogState().reduce("penPick:1")
        assertFalse(picked.b("r.pen.on"))
        assertEquals(1, picked.i("r.pen.slot"))
        assertEquals(picked.penPreset(1).tool, picked.s("r.pen.tool"))
    }

    @Test fun aHighlightNotesHandwritingIsKeptApartFromTheLiveNote() {
        val written = initialCatalogState()
            .reduce("liveInk:3:#1E1D1B:100,300 500,300:4")
            .reduce("noteInk:3:#1E1D1B:100,900 500,900:4")
        assertEquals("100,300 500,300", written.liveNoteInk().single().pts)
        assertEquals("100,900 500,900", written.noteCardInk().single().pts)
        assertTrue(written.reduce("noteErase:stroke:18:300,850 300,950").noteCardInk().isEmpty())
        assertTrue(written.reduce("noteUndoInk").noteCardInk().isEmpty())
        assertEquals(1, written.reduce("noteClearInk").liveNoteInk().size)
    }

    @Test fun aTouchOnThePageShutsThePanelBesideThePenBar() {
        val open = initialCatalogState().update("screen" to "reader", "r.pen.on" to true, "r.pen.expanded" to true,
            "r.pen.tool" to "pen", "r.pen.sub" to "style")
        assertTrue(open.penToolsOpen())
        val folded = open.reduce("zone:4")
        assertFalse(folded.penToolsOpen())
        // The pen stays in hand and its bar stays open; only the panel goes.
        assertTrue(folded.b("r.pen.on"))
        assertTrue(folded.penExpanded())
        // An eraser's panel is hidden, and opens again only when the eraser is tapped.
        val eraser = open.update("r.pen.tool" to "eraser", "r.pen.sub" to null).reduce("penFold")
        assertEquals("hide", eraser.s("r.pen.sub"))
        assertFalse(eraser.penToolsOpen())
    }

    @Test fun physicalEraserDoesNotInheritTheLastSelectedAreaMode() {
        val state = initialCatalogState().update("r.pen.erase" to "area")
        assertEquals("stroke", state.eraseModeFor("pen"))
        assertEquals("area", state.eraseModeFor("eraser"))
        assertEquals("pen", state.update("r.pen.tool" to "lasso").notePenTool())
        assertEquals("marker", state.update("r.pen.tool" to "marker").notePenTool())
    }

    @Test fun theLiveNoteEraserTakesTheStrokeItCrosses() {
        val written = initialCatalogState()
            .reduce("liveInk:3:#1E1D1B:100,300 500,300:4")
            .reduce("liveInk:3:#1E1D1B:100,900 500,900:4")
        val erased = written.reduce("liveErase:stroke:18:300,250 300,350")
        assertEquals(1, erased.liveNoteInk().size)
        assertEquals("100,900 500,900", erased.liveNoteInk().single().pts)
    }

    @Test
    fun backLeavesAPhonesPageOfSettingsForTheListItWasOpenedFrom() {
        var state = reduce(reduce(reader(mapOf("menu" to false)).update("screen" to "library"), "go:settings"), "set:set.page:library/folders")
        state = reduce(state, "back")
        assertEquals("library", state.s("set.page"))
        state = reduce(state, "back")
        assertEquals("", state.s("set.page"))
        assertEquals("settings", state.s("screen"))
        assertEquals("library", reduce(state, "back").s("screen"))
        // Opened anew, the settings begin at their list.
        assertEquals("", reduce(reduce(state, "set:set.page:about"), "go:settings").s("set.page"))
    }
}
