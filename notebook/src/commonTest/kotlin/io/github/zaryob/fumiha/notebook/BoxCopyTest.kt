package io.github.zaryob.fumiha.notebook

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A copy of a picked box: where it lies, what it keeps, and that ink is left alone. */
class BoxCopyTest {
    private val quote = ScrapItem("q-1", "quote", 100f, 200f, 460f, "Gökyüzünü okumayı kitap okumaktan çok önce öğrenmişti", h = 120f, bookKey = "kus", page = 1)
    private val note = ScrapItem("t-2", "text", 60f, 500f, 400f, "not", h = 80f)
    private val pen = ScrapStroke("s-3", 3f, "#1E1D1B", listOf(80f to 700f, 90f to 800f))
    private val page = ScrapPage(items = listOf(quote, note), strokes = listOf(pen))
    private var made = 0
    private val name = { prefix: String -> "$prefix-new-${made++}" }

    @Test fun aCopyLiesAStepFromItsBoxAndKeepsItsWordsAndItsSource() {
        val (after, ids) = page.withCopies(setOf("q-1"), name)
        assertEquals(setOf("q-new-0"), ids)
        val copy = after.items.last()
        assertEquals(quote.copy(id = "q-new-0", x = quote.x + SCRAP_COPY_STEP, y = quote.y + SCRAP_COPY_STEP), copy)
        assertEquals(listOf(quote, note), after.items.dropLast(1))
    }

    @Test fun inkIsNotCopied() {
        val (after, ids) = page.withCopies(setOf("s-3", "t-2"), name)
        assertEquals(setOf("t-new-0"), ids)
        assertEquals(page.strokes, after.strokes)
        assertEquals(3, after.items.size)
    }

    @Test fun nothingPickedLeavesThePageAsItWas() {
        val (after, ids) = page.withCopies(setOf("s-3"), name)
        assertEquals(page, after)
        assertTrue(ids.isEmpty())
    }

    @Test fun aCopyStaysOnTheSheet() {
        val low = note.copy(id = "t-9", y = SCRAP_HEIGHT - 80f)
        val (after, _) = ScrapPage(items = listOf(low)).withCopies(setOf("t-9"), name)
        assertEquals(SCRAP_HEIGHT - 80f, after.items.last().y)
    }
}
