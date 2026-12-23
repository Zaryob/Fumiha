package io.github.zaryob.fumiha.state

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** An EPUB screen that shows its own sheet and the one its position shared, as one list. */
class JoinedInkSheetsTest {
    private val layout = epubInkLayout("fontSize=1.0|900x2400")
    private val shared = epubInkSheet(layout, 12)
    private val own = epubInkSheet(layout, 12, screen = 0)
    private val joined = inkJoinedSheet(own)

    private fun stroke(pts: String) = DemoStroke(3f, "#1E1D1B", pts, "pen").inkFields()

    private val sharedInk = listOf(stroke("100,100 300,100"), stroke("100,200 300,200"))
    private val ownInk = listOf(stroke("100,600 300,600"))

    /** The screen as the reader holds it once it has put the two sheets together. */
    private fun reading() = initialCatalogState().update(
        "r.book" to 3, "r.epub" to true, "r.page" to 12,
        inkPath(3, shared) to sharedInk, inkPath(3, own) to ownInk,
        inkPath(3, joined) to joinInkSheets(sharedInk, ownInk), "r.inkSheet" to joined,
    )

    private fun UiState.sheets() = splitInkSheets(list(inkPath(3, joined)))

    @Test fun aJoinedSheetIsNeitherSavedNorListed() {
        assertTrue(joined < 0)
        assertEquals(12, inkSheetPage(joined))
        assertEquals("r.inkJoined.3:$own", inkPath(3, joined))
        assertEquals("r.ink.3:$own", inkPath(3, own))
        // The saved sheets are the only ones under the key lists and exports read.
        val listed = (reading().value("r.ink") as Map<*, *>).keys.map(Any?::toString).filter { it.startsWith("3:") }
        assertEquals(setOf("3:$shared", "3:$own"), listed.toSet())
    }

    @Test fun bothSheetsShowTogetherAndSplitBackUnchanged() {
        val state = reading()
        assertEquals(joined, state.inkSheet())
        assertEquals(sharedInk + ownInk, state.list(inkPath(3, joined)).filterNot(::isInkSheetBreak))
        assertEquals(3, state.ink().count { it.pts.isNotEmpty() })
        assertEquals(sharedInk to ownInk, state.sheets())
        assertEquals(emptyList<Any?>() to ownInk, splitInkSheets(ownInk))
    }

    @Test fun aNewStrokeGoesToTheScreensOwnSheet() {
        val written = reading().reduce("ink:3:#1E1D1B:500,500 600,600:pen")
        val (onShared, onOwn) = written.sheets()
        assertEquals(sharedInk, onShared)
        assertEquals(2, onOwn.size)
        assertEquals(ownInk.single(), onOwn.first())
    }

    @Test fun erasingTakesAStrokeFromTheSheetItIsSavedOn() {
        val state = reading()
        // By its place in the list the page shows: the first two are the shared sheet's.
        val first = state.reduce("eraseInkBatch:page:0")
        assertEquals(sharedInk.drop(1) to ownInk, first.sheets())
        // The own stroke lies after the mark between the sheets.
        val last = state.reduce("eraseInkBatch:page:3")
        assertEquals(sharedInk to emptyList<Any?>(), last.sheets())
        // The stroke eraser, by where it rubs.
        val rubbed = state.reduce("eraseInkAt:page:stroke:18:200,200")
        assertEquals(sharedInk.take(1) to ownInk, rubbed.sheets())
        // The partial eraser cuts a shared stroke in two; both pieces stay on the shared sheet.
        val cut = state.reduce("eraseInkAt:page:partial:18:200,100")
        val (onShared, onOwn) = cut.sheets()
        assertEquals(3, onShared.size)
        assertEquals(1, onOwn.size)
        assertEquals("100,600 300,600", (onOwn.single() as Map<*, *>)["pts"])
    }

    @Test fun undoAndRedoPutEachStrokeBackOnItsSheet() {
        val state = reading()
        val erased = state.reduce("eraseInkBatch:page:0,3")
        assertEquals(sharedInk.drop(1) to emptyList<Any?>(), erased.sheets())
        val undone = erased.reduce("undo:page")
        assertEquals(sharedInk to ownInk, undone.sheets())
        assertEquals(erased.sheets(), undone.reduce("redo:page").sheets())
        // Clearing the page empties both sheets, and taking that back fills both again.
        val cleared = state.reduce("clearink:page")
        assertEquals(emptyList<Any?>() to emptyList<Any?>(), cleared.sheets())
        assertEquals(sharedInk to ownInk, cleared.reduce("undo:page").sheets())
        // What is written on a cleared page is the screen's own.
        val rewritten = cleared.reduce("ink:3:#1E1D1B:500,500 600,600:pen")
        assertEquals(0, rewritten.sheets().first.size)
        assertEquals(1, rewritten.sheets().second.size)
    }

    @Test fun undoWithNoStepTakesTheLastStrokeNotTheMarkBetweenTheSheets() {
        val state = initialCatalogState().update(
            "r.book" to 3, "r.epub" to true, "r.page" to 12,
            inkPath(3, joined) to joinInkSheets(sharedInk, emptyList()), "r.inkSheet" to joined,
        )
        val undone = state.reduce("undo:page")
        assertEquals(sharedInk.take(1) to emptyList<Any?>(), undone.sheets())
    }

    @Test fun theSharedSheetIsKnownFromTheScreensOwnNumber() {
        assertEquals(shared, epubInkSharedSheet(own))
        assertEquals(shared, epubInkSharedSheet(epubInkSheet(layout, 12, screen = 7)))
        assertEquals(epubInkSheet(199, 99_999), epubInkSharedSheet(epubInkSheet(199, 99_999, screen = 96)))
    }

    @Test fun aStrokeInFlightFollowsTheSheetWhenThePageStayed() {
        val waiting = epubInkWaitingSheet(layout, 12)
        val state = reading()
        // The pen came down before the page said which screen it is, or before the sheets were joined.
        assertEquals(joined, state.inkSheetFor(waiting))
        assertEquals(joined, state.inkSheetFor(own))
        assertEquals(joined, state.inkSheetFor(joined))
        // Another position, or the same one laid out differently, is another page: the stroke is not put there.
        assertEquals(null, state.inkSheetFor(epubInkSheet(layout, 13, screen = 0)))
        assertEquals(null, state.inkSheetFor(epubInkSheet(layout + 1, 12, screen = 0)))
        // A PDF page is only ever itself.
        val pdf = initialCatalogState().update("r.book" to 3, "r.page" to 7)
        assertEquals(7, pdf.inkSheetFor(7))
        assertEquals(null, pdf.inkSheetFor(8))
    }

    @Test fun theMarkBetweenTheSheetsIsNotInk() {
        val empty = initialCatalogState().update(
            "r.book" to 3, "r.epub" to true, "r.page" to 12,
            inkPath(3, joined) to joinInkSheets(emptyList(), emptyList()), "r.inkSheet" to joined,
        )
        assertTrue(!empty.hasInk())
        assertTrue(reading().hasInk())
    }

    @Test fun aSheetWrittenOutAnewWithTheSameStrokesIsTheSameInk() {
        // As read from storage, numbers are doubles and nothing more is kept than was saved.
        val stored = listOf(mapOf("w" to 3.0, "c" to "#1E1D1B", "pts" to "100,100 300,100", "kind" to "pen"))
        val rewritten = listOf(DemoStroke(3f, "#1E1D1B", "100,100 300,100", "pen").inkFields())
        assertTrue(stored != rewritten)
        assertTrue(sameInk(stored, rewritten))
        assertTrue(!sameInk(stored, emptyList()))
        // The partial eraser on a joined page leaves the sheet it did not touch the same ink.
        val state = initialCatalogState().update(
            "r.book" to 3, "r.epub" to true, "r.page" to 12,
            inkPath(3, joined) to joinInkSheets(stored, ownInk), "r.inkSheet" to joined,
        )
        val cut = state.reduce("eraseInkAt:page:partial:18:200,600")
        assertTrue(sameInk(stored, cut.sheets().first))
        assertTrue(!sameInk(ownInk, cut.sheets().second))
    }

    @Test fun beforeThePageAnswersItsInkIsShownAndOnlyWritingWaits() {
        val waiting = epubInkWaitingSheet(layout, 12)
        assertTrue(isEpubInkWaitingSheet(waiting))
        assertTrue(isEpubInkWaitingSheet(inkJoinedSheet(waiting)))
        assertTrue(!isEpubInkWaitingSheet(own))
        assertTrue(!isEpubInkWaitingSheet(shared))
        assertEquals(shared, epubInkSharedSheet(waiting))
        val shown = inkJoinedSheet(waiting)
        val state = initialCatalogState().update(
            "r.book" to 3, "r.epub" to true, "r.page" to 12,
            inkPath(3, shown) to epubInkBeforeAnswer(sharedInk, ownInk, emptyList()), "r.inkSheet" to shown,
        )
        // Both saved sheets are on the page at once.
        assertEquals(3, state.ink().count { it.pts.isNotEmpty() })
        assertEquals(Triple(sharedInk, ownInk, emptyList<Any?>()), epubInkAfterEdit(state.list(inkPath(3, shown)), guessShown = true))
        // A new stroke waits; neither saved sheet takes it.
        val written = state.reduce("ink:3:#1E1D1B:500,500 600,600:pen")
        val (onShared, onOwn, waits) = epubInkAfterEdit(written.list(inkPath(3, shown)), guessShown = true)
        assertEquals(sharedInk, onShared)
        assertEquals(ownInk, onOwn)
        assertEquals(1, waits.size)
        // Erasing takes a stroke from the sheet it is saved on, also now.
        val erased = written.reduce("eraseInkBatch:page:0,3")
        assertEquals(
            Triple(sharedInk.drop(1), emptyList<Any?>(), waits),
            epubInkAfterEdit(erased.list(inkPath(3, shown)), guessShown = true),
        )
        // A cleared page has nothing left on any of the three.
        val cleared = written.reduce("clearink:page")
        assertEquals(Triple(emptyList<Any?>(), emptyList<Any?>(), emptyList<Any?>()),
            epubInkAfterEdit(cleared.list(inkPath(3, shown)), guessShown = true))
    }

    @Test fun whereTheScreenCannotBeToldOnlyTheSharedSheetIsShown() {
        val list = epubInkBeforeAnswer(sharedInk, null, emptyList())
        assertEquals(sharedInk, list.filterNot(::isInkSheetBreak))
        val early = stroke("500,500 600,600")
        assertEquals(Triple(sharedInk, null, listOf(early)), epubInkAfterEdit(list + early, guessShown = false))
        assertEquals(Triple(emptyList<Any?>(), null, listOf(early)), epubInkAfterEdit(listOf(early), guessShown = false))
        assertEquals(listOf(sharedInk, ownInk, listOf(early)), splitInkParts(joinInkParts(listOf(sharedInk, ownInk, listOf(early)))))
    }

    @Test fun theSheetNamedAheadOfATurnIsThePagesUntilTheBookSaysWhereItIs() {
        val next = inkJoinedSheet(epubInkWaitingSheet(layout, 13))
        val turning = reading().update("r.inkAhead" to next, inkPath(3, next) to epubInkBeforeAnswer(sharedInk, null, emptyList()))
        // The page is still the old one by its number, but the ink drawn and written on is the coming page's.
        assertEquals(12, turning.i("r.page"))
        assertEquals(next, turning.inkSheet())
        assertEquals(2, turning.ink().count { it.pts.isNotEmpty() })
        assertEquals(joined, turning.update("r.inkAhead" to null).inkSheet())
    }

    @Test fun aStepTakenBeforeThePageAnsweredLeadsBackOnTheSheetItAnsweredWith() {
        val early = stroke("500,500 600,600")
        // The list before the stroke, as the page showed it then, is the step undo takes back to.
        val guessedRight = epubInkBeforeAnswer(sharedInk, ownInk, emptyList())
        assertEquals(
            joinInkSheets(sharedInk, ownInk),
            epubInkStepAfterAnswer(guessedRight, guessShown = true, guessIsOwn = true, guessed = ownInk, own = ownInk, joined = true),
        )
        // And the list with the stroke is the one redo brings: the stroke after the screen's own.
        assertEquals(
            joinInkSheets(sharedInk, ownInk + early),
            epubInkStepAfterAnswer(guessedRight + early, guessShown = true, guessIsOwn = true, guessed = ownInk, own = ownInk, joined = true),
        )
        // A position that shared nothing shows the screen's own sheet alone.
        val alone = epubInkBeforeAnswer(emptyList(), ownInk, emptyList())
        assertEquals(ownInk, epubInkStepAfterAnswer(alone, guessShown = true, guessIsOwn = true, guessed = ownInk, own = ownInk, joined = false))
        // No screen could be guessed: the stroke lands after what the screen's own sheet held.
        val unguessed = epubInkBeforeAnswer(sharedInk, null, emptyList())
        assertEquals(
            joinInkSheets(sharedInk, ownInk + early),
            epubInkStepAfterAnswer(unguessed + early, guessShown = false, guessIsOwn = false, guessed = emptyList(), own = ownInk, joined = true),
        )
        // The page could not say which screen it is: what was written stays with the shared strokes.
        assertEquals(
            sharedInk + early,
            epubInkStepAfterAnswer(unguessed + early, guessShown = false, guessIsOwn = false, guessed = emptyList(), own = null, joined = false),
        )
    }

    @Test fun aStepThatChangedWhatIsNoLongerShownLeadsNowhere() {
        val other = listOf(stroke("700,700 800,800"))
        // The sheet shown for the guessed screen was another screen's, and the step erased on it.
        val wrongGuess = epubInkBeforeAnswer(sharedInk, other, emptyList())
        assertEquals(
            null,
            epubInkStepAfterAnswer(wrongGuess, guessShown = true, guessIsOwn = false, guessed = emptyList(), own = ownInk, joined = true),
        )
        // Left as it was, the wrong guess only goes out of view.
        assertEquals(
            joinInkSheets(sharedInk, ownInk),
            epubInkStepAfterAnswer(wrongGuess, guessShown = true, guessIsOwn = false, guessed = other, own = ownInk, joined = true),
        )
        // Shared strokes that the sheet no longer shows cannot come back on it.
        assertEquals(
            null,
            epubInkStepAfterAnswer(epubInkBeforeAnswer(sharedInk, ownInk, emptyList()), guessShown = true, guessIsOwn = true,
                guessed = ownInk, own = ownInk, joined = false),
        )
    }

    @Test fun stepsMovedToAnotherListAreUndoneAndBroughtAgainThere() {
        val early = stroke("500,500 600,600")
        val before = epubInkBeforeAnswer(sharedInk, ownInk, emptyList())
        val history = io.github.zaryob.fumiha.ink.InkEditHistory<Any?>()
        history.record(before)
        val moved = history.rewritten { step ->
            epubInkStepAfterAnswer(step, guessShown = true, guessIsOwn = true, guessed = ownInk, own = ownInk, joined = true)
        }!!
        val written = joinInkSheets(sharedInk, ownInk + early)
        val undone = moved.undo(written)
        assertEquals(joinInkSheets(sharedInk, ownInk), undone)
        assertEquals(written, moved.redo(undone!!))
        assertTrue(moved.canUndo)
        // One step that cannot be told in the new list leaves none of them.
        history.record(before + early)
        assertEquals(null, history.rewritten { step -> step.takeIf { it == before } })
    }

    @Test fun earlyStepsFollowTheStepsTheSheetAlreadyHad() {
        val older = stroke("10,10 20,20")
        val early = stroke("500,500 600,600")
        val own = io.github.zaryob.fumiha.ink.InkEditHistory<Any?>()
        own.record(emptyList())
        val waited = io.github.zaryob.fumiha.ink.InkEditHistory<Any?>()
        waited.record(listOf(older))
        own.append(waited)
        // Undo takes the early stroke first, then the older one; nothing the sheet had is lost.
        val afterFirst = own.undo(listOf(older, early))
        assertEquals(listOf(older), afterFirst)
        assertEquals(emptyList(), own.undo(afterFirst!!))
        assertEquals(listOf(older), own.redo(emptyList()))
    }

    @Test fun aSheetNamesItsScreenOnlyOnTheLayoutItWasWrittenOn() {
        val layout = epubInkLayout("serif|19")
        val sheet = epubInkSheet(layout, position = 7, screen = 4)
        assertEquals(4, inkSheetScreen(sheet, layout))
        assertEquals(4, inkSheetScreen(inkJoinedSheet(sheet), layout))
        assertEquals(-1, inkSheetScreen(sheet, layout % 199 + 1))
        // The sheet every screen shared, the one that stands in, and a plain page name no screen.
        assertEquals(-1, inkSheetScreen(epubInkSheet(layout, position = 7), layout))
        assertEquals(-1, inkSheetScreen(epubInkWaitingSheet(layout, position = 7), layout))
        assertEquals(-1, inkSheetScreen(7, layout))
    }
}
