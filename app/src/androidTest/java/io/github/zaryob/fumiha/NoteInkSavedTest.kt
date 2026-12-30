package io.github.zaryob.fumiha

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.zaryob.fumiha.state.initialCatalogState
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NoteInkSavedTest {
    private val before = """{"page":3,"text":"Words","note":"","underline":false,"boxes":[],""" +
        """"ink":[{"w":3,"c":"#1E1D1B","pts":"11,22,500 33,1300,612,-3,14","paperAspect":1.8181818},{"w":2.5,"c":"#B84336","pts":"900,40 990,1290"}]}"""

    @Test
    fun aNoteSavedByAnOlderVersionReadsBackPointForPoint() {
        val mark = ReaderAnnotation.decode("m1", before)!!
        val points = listOf("11,22,500 33,1300,612,-3,14", "900,40 990,1290")
        assertEquals(points, mark.ink.map { it["pts"] })
        assertEquals(points, mark.inkStrokes().map { it.pts })
        val again = ReaderAnnotation.decode("m1", mark.encode())!!
        assertEquals(mark.ink, again.ink)
        assertFalse(JSONObject(mark.encode()).getJSONArray("ink").getJSONObject(0).has("own"))
    }

    @Test
    fun aTallNoteIsSavedWithASmallerOneForOlderVersionsAndReadsBackWhole() {
        val mark = ReaderAnnotation.decode("m1", before)!!
        val state = initialCatalogState().update("r.tool.ink" to mark.ink).reduce("noteInk:3:#1E1D1B:100,900,400 500,1200,500:0.72727275:1.8181818")
        val grown = mark.copy(ink = noteCardInk(state.list("r.tool.ink")))
        val again = ReaderAnnotation.decode("m1", grown.encode())!!
        assertEquals(grown.ink.map { it["pts"] }, again.ink.map { it["pts"] })
        assertEquals(mark.ink.map { it["pts"] }, again.ink.take(2).map { it["pts"] })
        assertEquals(grown.inkStrokes().map { it.pts }, again.inkStrokes().map { it.pts })
        val saved = JSONObject(grown.encode()).getJSONArray("ink")
        for (index in 0 until saved.length()) {
            assertEquals(1.8181818, saved.getJSONObject(index).getDouble("paperAspect"), 0.0001)
            assertTrue(saved.getJSONObject(index).has("own"))
        }
    }
}
