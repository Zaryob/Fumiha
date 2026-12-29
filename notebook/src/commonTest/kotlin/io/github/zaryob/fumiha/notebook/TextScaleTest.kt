package io.github.zaryob.fumiha.notebook

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The size typed text is given: kept with its box, and unknown to every record written without one. */
class TextScaleTest {
    private val old = """{"v":1,"items":[{"id":"t-1","kind":"text","x":60.0,"y":80.0,"w":520.0,"h":130.0,"text":"Mara","bookKey":"","bookTitle":"","page":0,"location":"","pageLabel":""}],"strokes":[]}"""
    private val box = ScrapItem("t-1", "text", 60f, 80f, 520f, "Mara", h = 130f)

    @Test fun anOldRecordReadsAsBefore() {
        assertEquals(ScrapPage(items = listOf(box)), decodeScrapPage(old))
        assertEquals(1f, decodeScrapPage(old).items.single().textScale)
    }

    @Test fun aBoxOfTheUsualSizeIsWrittenAsBefore() {
        assertTrue("textScale" !in ScrapPage(items = listOf(box)).encode())
        assertEquals(decodeScrapPage(old).encode(), ScrapPage(items = listOf(box)).encode())
    }

    @Test fun aChosenSizeIsKept() {
        val page = ScrapPage(items = listOf(box.copy(textScale = 1.5f)))
        assertEquals(page, decodeScrapPage(page.encode()))
    }

    @Test fun aSizeThatMakesNoSenseLosesNoWords() {
        for ((said, read) in listOf("0" to 1f, "-2" to 1f, "\"big\"" to 1f, "null" to 1f, "90" to 2.5f)) {
            val item = decodeScrapPage(old.replace("\"text\":\"Mara\"", "\"text\":\"Mara\",\"textScale\":$said")).items.single()
            assertEquals("Mara", item.text)
            assertEquals(read, item.textScale)
        }
    }

    @Test fun theSizesGoOneByOneAndStopAtTheirEnds() {
        assertEquals(1.25f, nextTextScale(1f, larger = true))
        assertEquals(0.75f, nextTextScale(1f, larger = false))
        assertEquals(0.75f, nextTextScale(0.75f, larger = false))
        assertEquals(2.5f, nextTextScale(2.5f, larger = true))
    }

    @Test fun onlyTheBoxTypedInChangesAndItsWordsStay() {
        val rows = mutableMapOf(0 to ScrapPage(items = listOf(box, box.copy(id = "t-2", y = 400f))).encode())
        val controller = ScrapbookController(
            CoroutineScope(Dispatchers.Unconfined), loadPages = { rows.toList() }, loadLegacy = { emptyList() },
            savePages = { _, pages -> rows.putAll(pages) },
            loadPosition = { 0 }, savePosition = { _, _ -> }, onStorageError = { },
        )
        controller.open("n")
        controller.resizeTyping(larger = true)
        assertEquals(listOf(1f, 1f), controller.page.items.map { it.textScale })
        controller.checkpoint()
        controller.editing = "t-1"
        controller.resizeTyping(larger = true)
        controller.finishEditing()
        controller.flush()
        val stored = decodeScrapPage(rows.getValue(0)).items
        assertEquals(listOf(1.25f, 1f), stored.map { it.textScale })
        assertEquals(listOf("Mara", "Mara"), stored.map { it.text })
        controller.undo()
        assertEquals(listOf(1f, 1f), controller.page.items.map { it.textScale })
    }
}
