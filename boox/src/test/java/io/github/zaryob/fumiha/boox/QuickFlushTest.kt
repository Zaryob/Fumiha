package io.github.zaryob.fumiha.boox

import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.state.InkProjection
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickFlushTest {
    @Test
    fun requestQuickFlushSpeedsUpTransformedPenStrokeFlushWithoutAffectingNormalStrokes() {
        val fake = FakeQuickFlushOps()
        lateinit var controller: OnyxPenController
        var transformNext = false
        controller = OnyxPenController(
            ops = fake,
            onStroke = { _, _, _ -> if (transformNext) controller.requestQuickFlush() },
            onAvailabilityChanged = {},
        )
        val target = OnyxPenTarget(
            book = 1, page = 1, projection = InkProjection(0f, 0f, 1000f, 1333f),
            bounds = BooxRect(0, 0, 1000, 1333), tool = "pen", shape = "line",
            color = "#1E1D1B", colorArgb = 0xFF1E1D1B.toInt(), widthDp = 3f, widthPx = 6f,
            palmLock = false,
        )
        controller.attach()
        controller.setForeground(true)
        controller.configure(target, emptyList())
        fake.advanceBy(OnyxPenController.HARDWARE_UI_SETTLE_MS)

        // Normal stroke does NOT flush at ERASER_FLUSH_DELAY_MS; it waits PEN_FLUSH_IDLE_MS.
        fake.ops.clear()
        transformNext = false
        controller.callbacks.onBeginRawDrawing(false, InkSample(100f, 100f))
        controller.callbacks.onRawDrawingTouchPointListReceived(listOf(InkSample(100f, 100f), InkSample(200f, 100f)), false)
        controller.callbacks.onEndRawDrawing(false)
        fake.advanceBy(OnyxPenController.ERASER_FLUSH_DELAY_MS + 10L)
        assertFalse("Normal pen stroke should wait for PEN_FLUSH_IDLE_MS", fake.ops.contains("invalidatePanel"))
        fake.advanceBy(OnyxPenController.PEN_FLUSH_IDLE_MS)
        assertTrue(fake.ops.contains("invalidatePanel"))
        fake.advanceBy(OnyxPenController.PANEL_FLUSH_REARM_MS + 10L)

        // Transformed stroke (scribble-erase or circle-highlight) flushes at ERASER_FLUSH_DELAY_MS.
        fake.ops.clear()
        transformNext = true
        controller.callbacks.onBeginRawDrawing(false, InkSample(100f, 100f))
        controller.callbacks.onRawDrawingTouchPointListReceived(listOf(InkSample(100f, 100f), InkSample(200f, 100f)), false)
        controller.callbacks.onEndRawDrawing(false)
        fake.advanceBy(OnyxPenController.ERASER_FLUSH_DELAY_MS + 10L)
        assertTrue("Transformed stroke should flush promptly: ${fake.ops}", fake.ops.contains("invalidatePanel"))
    }
}

internal class FakeQuickFlushOps : PenSessionOps {
    val ops = mutableListOf<String>()
    private var now = 0L
    private var rawCreated = false
    private var rawInputEnabled = false
    private val tasks = linkedMapOf<Any, Pair<Long, () -> Unit>>()

    fun advanceBy(ms: Long) {
        now += ms
        while (true) {
            val due = tasks.entries.filter { it.value.first <= now }.minByOrNull { it.value.first } ?: break
            tasks.remove(due.key)
            due.value.second()
        }
    }

    override fun uptimeMillis() = now
    override fun isSurfaceReady() = true
    override fun surfaceSize() = 1000 to 1333
    override fun surfaceScreenOrigin() = 0 to 0
    override fun isRawDrawingCreated() = rawCreated
    override fun isRawDrawingInputEnabled() = rawInputEnabled
    override fun openRawDrawing() { rawCreated = true; ops += "openRawDrawing" }
    override fun closeRawDrawing() { rawCreated = false; rawInputEnabled = false; ops += "closeRawDrawing" }
    override fun setLimitRect(limit: BooxRect, excludes: List<BooxRect>) { ops += "setLimitRect" }
    override fun setRawDrawingEnabled(enabled: Boolean) { rawInputEnabled = enabled; ops += "setRawDrawingEnabled($enabled)" }
    override fun setRawDrawingRenderEnabled(enabled: Boolean) { ops += "setRawDrawingRenderEnabled($enabled)" }
    override fun enableFingerTouch(enabled: Boolean) { ops += "enableFingerTouch($enabled)" }
    override fun setPenUpRefreshEnabled(enabled: Boolean) { ops += "setPenUpRefreshEnabled($enabled)" }
    override fun enableSideBtnErase(enabled: Boolean) { ops += "enableSideBtnErase($enabled)" }
    override fun setStrokeStyle(style: Int) { ops += "setStrokeStyle($style)" }
    override fun setStrokeWidth(widthPx: Float) { ops += "setStrokeWidth($widthPx)" }
    override fun setStrokeColor(colorArgb: Int) { ops += "setStrokeColor($colorArgb)" }
    override fun enableUiPost() { ops += "enableUiPost" }
    override fun disableUiPost() { ops += "disableUiPost" }
    override fun invalidatePanel() { ops += "invalidatePanel" }
    override fun refreshPanel() { ops += "refreshPanel" }
    override fun applyPalmLock(canvasScreenBounds: BooxRect, excludes: List<BooxRect>) = true
    override fun releasePalmLock() {}
    override fun postDelayed(token: Any, delayMs: Long, block: () -> Unit) { tasks[token] = (now + delayMs) to block }
    override fun cancelPosted(token: Any) { tasks.remove(token) }
    override fun logInfo(message: String) {}
}
