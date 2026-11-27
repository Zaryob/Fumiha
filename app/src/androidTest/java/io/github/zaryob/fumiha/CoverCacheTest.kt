package io.github.zaryob.fumiha

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zaryob.fumiha.data.Book
import io.github.zaryob.fumiha.engine.BookFormat
import io.github.zaryob.fumiha.data.BookLocation
import io.github.zaryob.fumiha.data.CoverCache
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class CoverCacheTest {
    @get:Rule val temp = TemporaryFolder(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir)

    private val book = Book(
        id = "fixture", filename = "guide.epub", format = BookFormat.EPUB, title = "Guide", modified = 10,
        locations = listOf(BookLocation("first", "root", "content://fixture/first")),
    )

    @Test fun refreshRetriesMissingCoverAndBumpsObservableRevision() = runBlocking {
        var reads = 0
        val cache = CoverCache(temp.root) { _, _ -> if (++reads == 1) null else cover(Color.BLUE) }

        assertNull(cache.get(book))
        assertNull(cache.get(book))
        assertEquals(1, reads)
        val before = cache.updates.value
        cache.refresh()

        assertEquals(before + 1, cache.updates.value)
        assertEquals(Color.BLUE, cache.get(book)?.getPixel(0, 0))
        assertEquals(2, reads)
    }

    @Test fun unknownTimestampsAreCachedUntilRefreshAndNeverPersisted() = runBlocking {
        var reads = 0
        val cache = CoverCache(temp.root) { _, _ -> cover(if (++reads == 1) Color.RED else Color.BLUE) }
        val untimed = book.copy(modified = 0)

        assertEquals(Color.RED, cache.get(untimed)?.getPixel(0, 0))
        assertEquals(Color.RED, cache.get(untimed)?.getPixel(0, 0))
        assertEquals(1, reads)
        cache.refresh()

        assertEquals(Color.BLUE, cache.get(untimed)?.getPixel(0, 0))
        assertEquals(2, reads)
        assertTrue(temp.root.listFiles().orEmpty().isEmpty())
    }

    @Test fun providerFailureIsRetriedAndTimestampedCoversArePersisted() = runBlocking {
        var reads = 0
        val cache = CoverCache(temp.root) { _, _ ->
            if (++reads == 1) throw IOException("Provider unavailable")
            cover(Color.BLUE)
        }

        assertNull(cache.get(book))
        assertEquals(Color.BLUE, cache.get(book)?.getPixel(0, 0))
        cache.refresh()
        assertEquals(Color.BLUE, cache.get(book)?.getPixel(0, 0))
        assertEquals(2, reads)
        assertEquals("jpg", temp.root.listFiles()?.single()?.extension)
    }

    private fun cover(color: Int): Bitmap =
        Bitmap.createBitmap(12, 16, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
}
