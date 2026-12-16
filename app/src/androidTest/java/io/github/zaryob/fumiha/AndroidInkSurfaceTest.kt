package io.github.zaryob.fumiha

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.prototype.data.FakePrototypeRepository
import io.github.zaryob.fumiha.prototype.data.InkProjection
import io.github.zaryob.fumiha.prototype.data.READER_INK_WIDTH
import io.github.zaryob.fumiha.prototype.reader.AndroidInkSurface
import io.github.zaryob.fumiha.prototype.reader.LiveNotePad
import io.github.zaryob.fumiha.prototype.reader.LocalLiveNotePad
import io.github.zaryob.fumiha.prototype.reader.NoteInkPad
import io.github.zaryob.fumiha.prototype.ui.PrototypeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AndroidInkSurfaceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun previewAppearsBeforeLiftAndCancellationDiscardsIt() {
        val saved = mutableListOf<List<InkSample>>()
        compose.setContent {
            Box(Modifier.size(240.dp).background(Color.White).testTag("sheet")) {
                AndroidInkSurface("pen", Color.Black, 12f) { points, _ -> saved.add(points) }
            }
        }
        val sheet = compose.onNodeWithTag("sheet")
        fun middle() = sheet.captureToImage().toPixelMap().let { it[it.width / 2, it.height / 2].red }
        sheet.performTouchInput {
            down(Offset(width * .2f, center.y))
            moveTo(center)
            moveTo(Offset(width * .8f, center.y))
        }
        assertTrue(middle() < .5f)
        assertTrue(saved.isEmpty())
        sheet.performTouchInput { cancel() }
        assertTrue(middle() > .9f)
        assertTrue(saved.isEmpty())
    }

    @Test fun readerTapAndSuccessiveFingerStrokesStaySeparate() {
        val taps = mutableListOf<Offset>()
        val strokes = mutableListOf<List<InkSample>>()
        compose.setContent {
            Box(Modifier.size(260.dp).testTag("sheet")) {
                AndroidInkSurface("pen", Color.Black, 3f, onFingerTap = { taps.add(it) }) { points, _ ->
                    strokes.add(points)
                }
            }
        }
        val sheet = compose.onNodeWithTag("sheet")
        sheet.performTouchInput { click(Offset(65f, 70f)) }
        for (y in listOf(.25f, .75f)) {
            sheet.performTouchInput { swipe(Offset(width * .1f, height * y), Offset(width * .8f, height * y)) }
        }
        compose.runOnIdle {
            assertEquals(listOf(Offset(65f, 70f)), taps)
            assertEquals(2, strokes.size)
            assertTrue(strokes.first().last().y < strokes.last().first().y)
            assertTrue(strokes.all { points -> points.all { it.pressure == null } })
        }
    }

    @Test fun penOnlyKeepsStylusHistoryAndClipsAtFirstExitAndRecognizesEraser() {
        val saved = mutableListOf<Pair<List<InkSample>, Boolean>>()
        var origin = Offset.Zero
        compose.setContent {
            Box(Modifier.size(260.dp).testTag("sheet").onGloballyPositioned { origin = it.boundsInWindow().topLeft }) {
                AndroidInkSurface("pen", Color.Black, 4f, InkProjection(10f, 10f, 160f, 160f), penOnly = true) { points, erasing ->
                    saved.add(points to erasing)
                }
            }
        }
        compose.onNodeWithTag("sheet").performTouchInput { swipe(Offset(30f, 60f), Offset(120f, 60f)) }
        compose.runOnIdle {
            assertTrue(saved.isEmpty())
            fun write(tool: Int) {
                val start = SystemClock.uptimeMillis()
                val pointer = MotionEvent.PointerProperties().apply { id = 0; toolType = tool }
                fun at(x: Float, force: Float) = MotionEvent.PointerCoords().apply {
                    this.x = origin.x + x
                    y = origin.y + 90f
                    pressure = force
                }
                fun send(action: Int, time: Long, x: Float, force: Float) {
                    val event = MotionEvent.obtain(start, start + time, action, 1, arrayOf(pointer), arrayOf(at(x, force)),
                        0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_STYLUS, 0)
                    try {
                        if (action == MotionEvent.ACTION_MOVE) event.addBatch(start + time + 5, arrayOf(at(185f, .9f)), 0)
                        compose.activity.dispatchTouchEvent(event)
                    } finally {
                        event.recycle()
                    }
                }
                send(MotionEvent.ACTION_DOWN, 0, 30f, .25f)
                send(MotionEvent.ACTION_MOVE, 10, 90f, .7f)
                send(MotionEvent.ACTION_UP, 20, 40f, 0f)
            }
            write(MotionEvent.TOOL_TYPE_STYLUS)
            write(MotionEvent.TOOL_TYPE_ERASER)
            assertEquals(2, saved.size)
            val (points, erasing) = saved.first()
            assertFalse(erasing)
            assertEquals(listOf(.25f, .7f, .9f), points.map { it.pressure })
            assertEquals(READER_INK_WIDTH.toFloat(), points.last().x, .01f)
            assertTrue(saved.last().second)
            assertTrue(saved.last().first.all { it.pressure == null })
        }
    }

    @Test fun padYieldsToNativePenAndResumesWithOneUndoableStroke() {
        val pad = LiveNotePad().apply { nativePen = true }
        var state = FakePrototypeRepository(compose.activity).initial().update("r.pen.tool" to "pen")
        val before = state.liveNoteInk()
        compose.setContent {
            PrototypeTheme(labels = false, leftHand = false, dispatch = { state = state.reduce(it) }) {
                CompositionLocalProvider(LocalLiveNotePad provides pad) {
                    NoteInkPad(state, "live", before, Modifier.testTag("pad"))
                }
            }
        }
        fun write() = compose.onNodeWithTag("pad").performTouchInput {
            swipe(Offset(width * .25f, height * .7f), Offset(width * .65f, height * .7f))
        }
        write()
        compose.runOnIdle {
            assertEquals(before, state.liveNoteInk())
            pad.nativePen = false
        }
        write()
        compose.runOnIdle {
            assertEquals(before.size + 1, state.liveNoteInk().size)
            assertEquals(before, state.reduce("liveUndoInk").liveNoteInk())
        }
    }
}
