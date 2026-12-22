package io.github.zaryob.fumiha.state

import io.github.zaryob.fumiha.ink.applyEraseInkAtPayload
import io.github.zaryob.fumiha.ink.encodeInkFieldsList
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Handwriting on an EPUB page that says which text it stands by, and is shown by it on other layouts. */
class EpubInkAnchorsTest {
    private val wide = epubInkLayout("fontSize=1.0|1860x2370")
    private val narrow = epubInkLayout("fontSize=1.0|926x2370")

    /** A line head at 201, 597.6 in a view 930 by 1185, type 16, column from 185 to 745. */
    private val anchor = EpubInkAnchor(
        index = 3945, x = 201f, y = 597.6f, width = 8.7f, height = 19f, font = 16f, viewWidth = 930f, viewHeight = 1185f,
        columnLeft = 185f, columnRight = 745f, margin = "", marginEm = 0f, href = "c2.xhtml", snippet = "Sabah, limanın ü",
    )

    private fun stroke(pts: String, kind: String = "pen") = DemoStroke(3f, "#1E1D1B", pts, kind).inkFields()

    private fun anchored(pts: String, id: String, group: String = "g1", at: EpubInkAnchor = anchor): Map<String, Any> =
        stroke(pts) + mapOf(INK_ID to id, INK_GROUP to group, INK_ANCHOR to at.encoded())

    private fun points(stroke: DemoStroke) = parseStrokePoints(stroke.pts)

    private fun near(expected: Float, actual: Float, slack: Float = 1.5f) =
        assertTrue(abs(expected - actual) <= slack, "expected $expected, was $actual")

    @Test fun anAnchorIsReadBackAsItWasWritten() {
        val text = anchor.encoded()
        assertEquals("1|3945|2010,5976,87,190|160|9300,11850|1850,7450||c2.xhtml|Sabah, limanın ü", text)
        assertEquals(anchor, decodeEpubInkAnchor(text))
        val margin = anchor.copy(margin = "l", marginEm = -2.5f, href = "text/a|b%20c.xhtml", snippet = "a|b|c")
        assertEquals(margin, decodeEpubInkAnchor(margin.encoded()))
    }

    @Test fun anAnchorOfAnotherFormIsNoAnchor() {
        assertNull(decodeEpubInkAnchor(null))
        assertNull(decodeEpubInkAnchor(""))
        assertNull(decodeEpubInkAnchor(anchor.encoded().replaceFirst("1|", "2|")))
        assertNull(decodeEpubInkAnchor("1|x|2010,5976,87,190|160|9300,11850|1850,7450||c2.xhtml|Sabah"))
        assertNull(decodeEpubInkAnchor("1|3945|2010,5976,87,190|160|9300,11850|1850,7450||c2.xhtml|"))
    }

    @Test fun aReaderThatDropsUnknownFieldsKeepsTheStrokesAndLosesOnlyTheAnchors() {
        val plain = listOf(stroke("100,100 300,100"), stroke("100,200 300,200", "marker"))
        val saved = listOf(
            plain[0] + mapOf(INK_ID to "a1", INK_GROUP to "a1", INK_ANCHOR to anchor.encoded()),
            plain[1] + mapOf(INK_ID to "a2", INK_GROUP to "a1", INK_ANCHOR to anchor.encoded()),
        )
        // The fields taken away give back the stroke exactly as it is saved today.
        assertEquals(plain, saved.map { it - INK_ID - INK_GROUP - INK_ANCHOR })
        // An older reader reads the strokes into its own form and writes them out from it.
        val older = encodeInkFieldsList(parseInkFieldsList(saved))
        assertEquals(plain, older)
        assertTrue(older.all { inkAnchorFields(it).isEmpty() })
        assertEquals(parseInkFieldsList(plain), parseInkFieldsList(saved))
    }

    @Test fun twoListsThatDifferOnlyInTheirAnchorsAreNotTheSameInk() {
        val plain = listOf(stroke("100,100 300,100"))
        val named = listOf(plain[0] + (INK_ID to "a1"))
        assertTrue(sameInk(plain, listOf(stroke("100,100 300,100"))))
        assertFalse(sameInk(plain, named))
        assertTrue(sameInk(named, listOf(plain[0] + (INK_ID to "a1"))))
    }

    @Test fun strokesCloseInTimeAndPlaceAreOneNote() {
        val word = listOf(
            WrittenInk("a", 440f, 660f, 490f, 705f, 1_000),
            WrittenInk("b", 490f, 660f, 535f, 705f, 1_600),
            WrittenInk("c", 535f, 660f, 580f, 705f, 2_300),
        )
        assertEquals(listOf(listOf("a", "b", "c")), groupWrittenInk(word).map { note -> note.map { it.id } })
    }

    @Test fun aStrokeWrittenLaterOrElsewhereBeginsAnotherNote() {
        val first = WrittenInk("a", 440f, 660f, 490f, 705f, 1_000)
        val late = WrittenInk("b", 490f, 660f, 535f, 705f, 1_000 + EPUB_INK_NOTE_GAP_MS + 1)
        val far = WrittenInk("c", 490f, 900f, 535f, 940f, 1_500)
        assertEquals(listOf(listOf("a"), listOf("b")), groupWrittenInk(listOf(first, late)).map { note -> note.map { it.id } })
        assertEquals(listOf(listOf("a"), listOf("c")), groupWrittenInk(listOf(first, far)).map { note -> note.map { it.id } })
        // A note takes a stroke that follows it; the box it then has takes the next one further on.
        val box = first.noteBox()
        assertTrue(box.takes(WrittenInk("d", 560f, 660f, 600f, 705f, 2_000)))
        assertFalse(box.takes(WrittenInk("e", 700f, 660f, 740f, 705f, 2_000)))
        assertTrue(box.with(WrittenInk("d", 560f, 660f, 600f, 705f, 2_000)).takes(WrittenInk("e", 680f, 660f, 740f, 705f, 2_500)))
    }

    @Test fun thePagesAnswerBecomesTheAnchorOfTheNote() {
        val answer = "ok\n1\n930\n1185\n3945\n201\n597.6\n8.7\n19\n16\n185\n745\nSabah, limanın ü"
        val body = InkNoteBox(444f, 666f, 577f, 705f, 0)
        val found = assertNotNull(parseEpubInkAnchor(answer, "c2.xhtml", body))
        assertEquals(1, found.screen)
        assertEquals(anchor, found.anchor)
        assertNull(parseEpubInkAnchor("none", "c2.xhtml", body))
        assertNull(parseEpubInkAnchor(null, "c2.xhtml", body))
        assertNull(parseEpubInkAnchor(answer.replace("\n16\n", "\n0\n"), "c2.xhtml", body))
    }

    @Test fun aNoteBesideTheColumnIsAMarginNote() {
        val answer = "ok\n1\n930\n1185\n3945\n201\n597.6\n8.7\n19\n16\n185\n745\nSabah, limanın ü"
        // 60..160 ink units of a view 930 wide is 55.8..148.8: left of the column that begins at 185.
        val left = assertNotNull(parseEpubInkAnchor(answer, "c2.xhtml", InkNoteBox(60f, 650f, 160f, 700f, 0))).anchor
        assertEquals("l", left.margin)
        near((55.8f - 185f) / 16f, left.marginEm, 0.01f)
        val right = assertNotNull(parseEpubInkAnchor(answer, "c2.xhtml", InkNoteBox(850f, 650f, 950f, 700f, 0))).anchor
        assertEquals("r", right.margin)
        near((790.5f - 745f) / 16f, right.marginEm, 0.01f)
    }

    @Test fun thePagesAnswerSaysWhereEachAnchorIsNow() {
        val answer = "2\n463\n1185\n3,15,746.5,8.7,19,16,14,449\n-\n2,15,100,8.7,19,16,14,449"
        val places = assertNotNull(parseEpubInkPlaces(answer))
        assertEquals(2, places.screen)
        assertEquals(463f, places.viewWidth)
        assertEquals(listOf(3, null, 2), places.places.map { it?.screen })
        assertEquals(EpubAnchorPlace(3, 15f, 746.5f, 8.7f, 19f, 16f, 14f, 449f), places.places[0])
        assertNull(parseEpubInkPlaces("-1"))
        assertNull(parseEpubInkPlaces(null))
        assertEquals(emptyList(), parseEpubInkPlaces("0\n930\n1185")?.places)
    }

    private val word = listOf(
        DemoStroke(3f, "#1E1D1B", "444,666 489,705", "pen"),
        DemoStroke(3f, "#1E1D1B", "489,705 533,666", "pen"),
    )

    @Test fun onTheLayoutItWasWrittenInANoteStaysWhereItIs() {
        val same = EpubAnchorPlace(1, anchor.x, anchor.y, anchor.width, anchor.height, anchor.font, anchor.columnLeft, anchor.columnRight)
        assertEquals(word, projectInkNote(word, anchor, same, anchor.viewWidth, anchor.viewHeight))
    }

    @Test fun onANarrowerPageANoteMovesWithItsTextAsOneShape() {
        // Beside a notebook the view is 463 wide, and the line head now stands at 15, 746.5.
        val now = EpubAnchorPlace(3, 15f, 746.5f, 8.7f, 19f, 16f, 14f, 449f)
        val shown = projectInkNote(word, anchor, now, 463f, 1185f)
        // 444 ink units of 930 is 412.9: 211.9 right of the line head, and so 226.9 of 463 now.
        val first = points(shown[0]).first()
        near(226.9f / 463f * 1000f, first.first)
        // 666 of 1333 of 1185 is 592.1: 5.5 above the line's top, and so 741 of 1185 now.
        near(741f / 1185f * 1333f, first.second)
        // The strokes keep their places by each other: where one ends the next begins.
        assertEquals(points(shown[0]).last(), points(shown[1]).first())
        assertEquals(3f, shown[0].w)
    }

    @Test fun aNoteGrowsAndShrinksWithTheTypeWithinItsBounds() {
        fun at(font: Float) = EpubAnchorPlace(1, 201f, 400f, 10f, 22f, font, 185f, 745f)
        fun width(shown: List<DemoStroke>) = shown.flatMap(::points).let { all -> all.maxOf { it.first } - all.minOf { it.first } }
        val written = width(word)
        near(written * 1.25f, width(projectInkNote(word, anchor, at(20f), 930f, 1185f)), 2f)
        assertEquals(3.75f, projectInkNote(word, anchor, at(20f), 930f, 1185f)[0].w)
        // Type three times the size makes the note no more than 1.6 times as large; a third, no less than 0.6.
        near(written * EPUB_INK_SCALE_MAX, width(projectInkNote(word, anchor, at(48f), 930f, 1185f)), 2f)
        near(written * EPUB_INK_SCALE_MIN, width(projectInkNote(word, anchor, at(5f), 930f, 1185f)), 2f)
    }

    @Test fun onATurnedTabletANoteKeepsItsSizeOnTheWiderView() {
        // The view lying across is 1240 by 875; the line head stands at 340, 300.
        val now = EpubAnchorPlace(0, 340f, 300f, 8.7f, 19f, 16f, 324f, 916f)
        val shown = projectInkNote(word, anchor, now, 1240f, 875f)
        val all = shown.flatMap(::points)
        // 89 ink units of a view 930 wide were 82.8 across; they are the same 82.8 of 1240 now.
        near(82.8f / 1240f * 1000f, all.maxOf { it.first } - all.minOf { it.first }, 2f)
        near((340f + 211.9f) / 1240f * 1000f, all.minOf { it.first }, 2f)
        // 39 ink units of 1333 of 1185 were 34.7 high; they are 34.7 of 875 now.
        near(34.7f / 875f * 1333f, all.maxOf { it.second } - all.minOf { it.second }, 2f)
    }

    @Test fun aMarginNoteStaysByTheEdgeOfItsColumn() {
        val note = listOf(DemoStroke(3f, "#1E1D1B", "60,650 160,700", "pen"))
        val margin = anchor.copy(margin = "l", marginEm = (55.8f - 185f) / 16f)
        // The column now begins at 240: the note is as far left of it as it was written.
        val now = EpubAnchorPlace(0, 256f, 300f, 8.7f, 19f, 16f, 240f, 800f)
        val shown = projectInkNote(note, margin, now, 1040f, 1185f)
        near((240f - (185f - 55.8f)) / 1040f * 1000f, points(shown[0]).first().first)
        // On a page whose margin is narrower than the note's distance, it is kept inside the view.
        val tight = EpubAnchorPlace(0, 30f, 300f, 8.7f, 19f, 16f, 14f, 449f)
        val kept = points(projectInkNote(note, margin, tight, 463f, 1185f)[0])
        assertTrue(kept.all { it.first >= 0f && it.first <= 1000f })
    }

    @Test fun aNoteThatWouldLeaveTheViewIsPushedBackInsideWhole() {
        // The line head is at the far right of a narrow page: written 212 to its right, the note would hang off.
        val now = EpubAnchorPlace(0, 400f, 1170f, 8.7f, 19f, 16f, 14f, 449f)
        val shown = projectInkNote(word, anchor, now, 463f, 1185f)
        val all = shown.flatMap(::points)
        assertTrue(all.all { it.first in 0f..1000f && it.second in 0f..1333f })
        // It is moved, not bent: it is as wide as it was written.
        near(82.8f / 463f * 1000f, all.maxOf { it.first } - all.minOf { it.first }, 2f)
        assertEquals(points(shown[0]).last(), points(shown[1]).first())
    }

    @Test fun aNoteLargerThanTheViewIsMadeToFitNotCut() {
        val banner = listOf(DemoStroke(4f, "#1E1D1B", "20,600 980,640", "pen"), DemoStroke(4f, "#1E1D1B", "20,640 980,600", "pen"))
        val now = EpubAnchorPlace(0, 15f, 500f, 8.7f, 19f, 16f, 14f, 449f)
        val shown = projectInkNote(banner, anchor, now, 463f, 1185f)
        assertEquals(2, shown.size)
        val all = shown.flatMap(::points)
        assertTrue(all.all { it.first in 0f..1000f })
        assertTrue(shown[0].w < 4f)
    }

    private fun place(screen: Int) = EpubAnchorPlace(screen, 15f, 746.5f, 8.7f, 19f, 16f, 14f, 449f)

    @Test fun aNoteIsShownWholeOnTheScreenThatHoldsItsAnchor() {
        val found = anchoredInkElsewhere(
            mapOf(epubInkSheet(wide, 3, 1) to listOf(anchored("444,666 489,705", "a"), anchored("489,705 533,666", "b"))),
            narrow, "c2.xhtml", 3,
        )
        val screens = carriedInkByScreen(found, mapOf(anchor.encoded() to place(3)), 463f, 1185f)
        assertEquals(setOf(3), screens.keys)
        assertEquals(listOf("a", "b"), screens.getValue(3).map { it.id })
        assertTrue(screens.getValue(3).all { it.sheet == epubInkSheet(wide, 3, 1) })
        // An anchor the page could not find is on no screen.
        assertEquals(emptyMap(), carriedInkByScreen(found, emptyMap(), 463f, 1185f))
    }

    @Test fun onlyAnchoredInkOfOtherLayoutsInTheChapterIsCarried() {
        val other = anchor.copy(href = "c5.xhtml")
        val sheets = mapOf(
            epubInkSheet(wide, 3, 1) to listOf(anchored("444,666 489,705", "a"), stroke("10,10 20,20"), stroke("30,30 40,40") + (INK_ID to "n")),
            epubInkSheet(wide, 5, 0) to listOf(anchored("444,666 489,705", "c", "g5", other)),
            epubInkSheet(narrow, 3, 3) to listOf(anchored("100,100 200,200", "d", "g3")),
            // A PDF-like page number is no EPUB sheet.
            3 to listOf(anchored("100,100 200,200", "e", "g4")),
        )
        assertEquals(listOf("a"), anchoredInkElsewhere(sheets, narrow, "c2.xhtml", 3).map { it.id })
        assertEquals(listOf("c"), anchoredInkElsewhere(sheets, narrow, "c5.xhtml", 5).map { it.id })
        assertEquals(listOf("d"), anchoredInkElsewhere(sheets, wide, "c2.xhtml", 3).map { it.id })
    }

    @Test fun twoLayoutsOnOneNumberNeverShowAStrokeTwice() {
        // Layout numbers are few: two different pages can fall on the same one. The sheet is then
        // the page's own, drawn as it always was, and is not carried on top of itself.
        val collided = listOf(anchored("444,666 489,705", "a", at = anchor.copy(viewWidth = 463f)))
        val sheets = mapOf(epubInkSheet(wide, 3, 1) to collided)
        assertEquals(emptyList(), anchoredInkElsewhere(sheets, wide, "c2.xhtml", 3))
        // The same name on two sheets is still one stroke.
        val twice = mapOf(epubInkSheet(wide, 3, 1) to collided, epubInkSheet(wide, 3) to collided)
        assertEquals(1, anchoredInkElsewhere(twice, narrow, "c2.xhtml", 3).size)
    }

    @Test fun aChapterFullOfNotesIsAskedAboutTheOnesNearestThePage() {
        val sheets = (1..9).associate { position ->
            epubInkSheet(wide, position, 0) to listOf(anchored("1,1 2,2", "s$position", "g$position", anchor.copy(index = position)))
        }
        assertEquals(setOf("s4", "s5", "s6"), anchoredInkElsewhere(sheets, narrow, "c2.xhtml", 5, limit = 3).map { it.id }.toSet())
        assertEquals(9, anchoredInkElsewhere(sheets, narrow, "c2.xhtml", 5).size)
        assertEquals(9, anchorsAsked(anchoredInkElsewhere(sheets, narrow, "c2.xhtml", 5)).size)
    }

    @Test fun strokesOfOneNoteAreAskedAboutOnce() {
        val found = anchoredInkElsewhere(
            mapOf(epubInkSheet(wide, 3, 1) to listOf(anchored("444,666 489,705", "a"), anchored("489,705 533,666", "b"))),
            narrow, "c2.xhtml", 3,
        )
        assertEquals(listOf(anchor.encoded()), anchorsAsked(found))
    }

    @Test fun erasingByNameWritesBackOnlyTheSheetTheStrokeIsOn() {
        val kept = anchored("489,705 533,666", "b")
        val plain = stroke("10,10 20,20")
        val sheets = mapOf(
            epubInkSheet(wide, 3, 1) to listOf(anchored("444,666 489,705", "a"), kept, plain),
            epubInkSheet(wide, 4, 0) to listOf(anchored("1,1 2,2", "c", "g2")),
            epubInkSheet(narrow, 3, 3) to listOf(stroke("5,5 6,6")),
        )
        val changed = eraseInkById(sheets, setOf("a"))
        assertEquals(setOf(epubInkSheet(wide, 3, 1)), changed.keys)
        val left = changed.getValue(epubInkSheet(wide, 3, 1))
        assertEquals(2, left.size)
        // What stays is the very strokes that were there, not copies written anew.
        assertSame(kept, left[0])
        assertSame(plain, left[1])
        assertEquals(emptyMap(), eraseInkById(sheets, setOf("nobody")))
        assertEquals(emptyMap(), eraseInkById(sheets, emptySet()))
    }

    @Test fun theRubbingEraserLeavesUntouchedStrokesAsTheyAreAndKeepsACutNoteTogether() {
        val far = anchored("100,900 300,900", "far")
        val cut = anchored("100,100 500,100", "cut")
        val before = listOf(far, cut)
        val (after, changed) = applyEraseInkAtPayload(before, "page:partial:18:300,80 300,120", "partial")
        assertTrue(changed)
        assertSame(far, after[0])
        val pieces = after.drop(1)
        assertEquals(2, pieces.size)
        assertEquals(listOf("cut.0", "cut.1"), pieces.map(::inkId))
        assertTrue(pieces.all { inkAnchorFields(it)[INK_GROUP] == "g1" && inkAnchorFields(it)[INK_ANCHOR] == anchor.encoded() })
        // A list no stroke of which says anything more is rubbed exactly as it always was.
        val plain = listOf(stroke("100,900 300,900"), stroke("100,100 500,100"))
        val (plainAfter, _) = applyEraseInkAtPayload(plain, "page:partial:18:300,80 300,120", "partial")
        assertEquals(3, plainAfter.size)
        assertTrue(plainAfter.all { inkAnchorFields(it).isEmpty() })
    }

    @Test fun carriedInkIsNeitherSavedNorCountedWithThePagesOwn() {
        val own = epubInkSheet(narrow, 3, 3)
        val elsewhere = epubInkSheet(wide, 3, 1)
        val saved = listOf(anchored("444,666 489,705", "a"))
        val found = anchoredInkElsewhere(mapOf(elsewhere to saved), narrow, "c2.xhtml", 3)
        val carried = encodeCarriedInk(carriedInkByScreen(found, mapOf(anchor.encoded() to place(3)), 463f, 1185f).getValue(3))
        val state = initialCatalogState().update(
            "r.book" to 3, "r.epub" to true, "r.page" to 3, "r.inkSheet" to own,
            inkPath(3, own) to listOf(stroke("5,5 6,6")), inkPath(3, elsewhere) to saved, CARRIED_INK_PATH to carried,
        )
        // Lists, exports and backups read the saved sheets: each stroke is there once, where it was written.
        assertEquals(mapOf(own to listOf(stroke("5,5 6,6")), elsewhere to saved), state.savedInkSheets(3))
        assertEquals(1, state.savedInkSheets(3).values.flatten().count { inkId(it) == "a" })
        // The page's own list does not hold what it carries.
        assertEquals(1, state.ink().size)
        assertEquals(1, state.carriedInk().size)
        assertEquals(elsewhere, carried.single()[CARRIED_INK_SHEET])
        // A page of a book that is not an EPUB carries nothing.
        assertEquals(emptyList(), state.update("r.epub" to false).carriedInk())
    }

    @Test fun writingTheAnchorOnAStrokeLeavesTheOthersAlone() {
        val plain = stroke("10,10 20,20")
        val named = stroke("444,666 489,705") + (INK_ID to "a")
        val after = withInkAnchor(listOf(plain, named), setOf("a"), "a", anchor.encoded())
        assertSame(plain, after[0])
        assertEquals(named + mapOf(INK_GROUP to "a", INK_ANCHOR to anchor.encoded()), after[1])
        assertEquals(anchor, decodeEpubInkAnchor(inkAnchorFields(after[1])[INK_ANCHOR]))
    }
}
