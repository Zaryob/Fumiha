package io.github.zaryob.fumiha.core.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PageCurlPreviewTest {
    @Test
    fun aHeldSheetCanWaitForItsPreviewAndReverseWithoutTurningTheBook() = runComposeUiTest {
        val size = Size(400f, 600f)
        fun image(draw: DrawScope.() -> Unit): ImageBitmap {
            val bitmap = ImageBitmap(400, 600)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), size, draw)
            return bitmap
        }
        val old = image { drawRect(Color.White) }
        val next = CompletableDeferred<ImageBitmap>()
        val view = CurlPageView(picture = { old }, drawn = {}, keepsForBack = { false }, preview = { next.await() })
        var page by mutableStateOf(1)
        val turns = mutableListOf<Int>()
        val host = PageCurlHost(
            mayTake = { true }, turn = { turns += it; page += it },
            undo = { _, _ -> error("An uncommitted preview cannot need undo") }, drawn = { true },
        )
        lateinit var curl: PageCurl
        setContent {
            curl = checkNotNull(rememberPageCurl(1, page, true, false, host))
            curl.viewport = size
            curl.pageView = view
        }
        waitForIdle()
        curl.prepareNativeTurn { null }
        fun frame() = image { with(curl) { drawCurl() } }.toPixelMap()
        val start = Offset(350f, 100f)
        val near = Offset(270f, 100f)
        val far = Offset(80f, 100f)
        assertTrue(curl.grab(start, near, 10, size.height))
        // The fold is visible before the neighbour has rendered, and cannot creep forward by itself.
        val first = frame()
        assertTrue((0..399).any { first[it, 100].red < .9f })
        mainClock.advanceTimeBy(800)
        val held = frame()
        for (x in 0..399) assertEquals(first[x, 100], held[x, 100])
        next.complete(image { drawRect(Color.Blue) })
        waitForIdle()
        curl.move(far, 900)
        assertEquals(Color.Blue, frame()[260, 100])
        curl.move(near, 1000)
        assertTrue(frame()[260, 100].red > .5f)
        curl.release(1200)
        waitForIdle()
        assertFalse(curl.turning)
        assertTrue(turns.isEmpty())

        assertTrue(curl.grab(start, far, 1300, size.height))
        waitForIdle()
        assertEquals(1, page)
        curl.release(1500)
        waitForIdle()
        assertEquals(listOf(1), turns)
        assertEquals(2, page)
        assertFalse(curl.turning)
    }
}
