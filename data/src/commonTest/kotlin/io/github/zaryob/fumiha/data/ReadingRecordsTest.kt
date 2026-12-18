package io.github.zaryob.fumiha.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReadingRecordsTest {
    @Test
    fun aMarkWrittenBeforeFormsWereNumberedReadsAsFormZero() {
        // As Android wrote marks before "v" and "style": only whether it was underlined.
        val mark = readMarkRecord("""{"page":12,"text":"İstanbul \"ışığı\"","locator":"","note":"","underline":true,"boxes":[[1,2,3,4]]}""")!!
        assertEquals(0, mark.format)
        assertEquals("underline", mark.style)
        assertEquals(12, mark.page)
        assertEquals("İstanbul \"ışığı\"", mark.text)
        assertNull(mark.locator)
        assertEquals(-1, mark.colorIndex)
        assertEquals(listOf(listOf(1.0, 2.0, 3.0, 4.0)), mark.boxes)
    }

    @Test
    fun androidAndIosMarksOfTheCurrentFormReadAlike() {
        val android = """{"v":1,"page":3,"text":"ay ışığı","locator":"{\"href\":\"c1.xhtml\"}","note":"bak","underline":true,"style":"wavy","hlc":2,"ink":[{"w":3,"c":"#1E1D1B","pts":"1,2 3,4"}],"createdAt":1766000000000,"boxes":[]}"""
        // iOS writes the same fields from a dictionary: the order differs and booleans may be numbers.
        val ios = """{"createdAt":1766000000000,"style":"wavy","boxes":[],"text":"ay ışığı","hlc":2,"underline":1,"note":"bak","page":3,"locator":"{\"href\":\"c1.xhtml\"}","v":1,"ink":[{"pts":"1,2 3,4","w":3,"c":"#1E1D1B"}]}"""
        val a = readMarkRecord(android)!!
        val b = readMarkRecord(ios)!!
        assertEquals(a, b)
        assertEquals(READING_RECORD_FORMAT, a.format)
        assertEquals("wavy", a.style)
        assertEquals(2, a.colorIndex)
        assertEquals(1, a.inkStrokes)
        assertEquals("""{"href":"c1.xhtml"}""", a.locator)
    }

    @Test
    fun aMarkFromALaterFormKeepsTheFieldsThisOneKnows() {
        val mark = readMarkRecord("""{"v":7,"page":5,"text":"söz","style":"glow","hlc":9,"shade":"blue","createdAt":42}""")!!
        assertEquals(7, mark.format)
        assertEquals("highlight", mark.style)
        assertEquals(-1, mark.colorIndex)
        assertEquals(42L, mark.createdAt)
    }

    @Test
    fun whatIsNotAMarkIsLeftOut() {
        assertNull(readMarkRecord("not json"))
        assertNull(readMarkRecord("""{"text":"no page"}"""))
        assertNull(readMarkRecord("""[1,2]"""))
        assertNull(readMarkRecord("""{"page":1,"text":"x"} trailing"""))
    }

    @Test
    fun aNotebookPageAndABackupSayWhichFormTheyHold() {
        assertEquals(0, recordFormat("""{"items":[],"strokes":[]}"""))
        assertEquals(1, recordFormat("""{"v":1,"items":[],"strokes":[]}"""))
        val backup = LibraryBackup(shelves = emptyList(), books = emptyList()).toJson()
        assertEquals(READING_RECORD_FORMAT.toLong(), (parseRecord(backup) as Map<*, *>)["recordFormat"])
        // A backup from before the record form was named still restores.
        assertEquals(emptyList(), LibraryBackup.fromJson("""{"version":2,"shelves":[],"books":[]}""").books)
    }
}
