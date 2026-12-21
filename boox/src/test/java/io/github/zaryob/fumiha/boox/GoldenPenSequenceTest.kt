package io.github.zaryob.fumiha.boox

import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.state.InkProjection
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The calls the pen session makes to the device's pen engine, recorded on a fake, for the flows
 * with a single target. This is the book's pen when the book is alone, and the notebook's when it
 * is alone: the owner's reference. The list is kept so a change made for two targets can prove it
 * left the one-target path exactly as it was.
 */
class GoldenPenSequenceTest {
    @Test
    fun singleTargetFlowsCallThePenEngineAsTheOwnerKnowsThem() {
        val steps = recordSingleTargetFlows()
        assertEquals(SINGLE_TARGET_GOLDEN, steps)
    }

    companion object {
        /** Filled from the recorded run before the two-target change. */
        val SINGLE_TARGET_GOLDEN: Map<String, List<String>> = linkedMapOf(
            "attach" to listOf(
                "setRawDrawingEnabled(false)", "enableUiPost",
            ),
            "foreground" to listOf(
                "setRawDrawingEnabled(false)", "enableUiPost",
            ),
            "configure" to listOf(
                "enableUiPost",
                "openRawDrawing",
                "setPenUpRefreshEnabled(false)",
                "enableSideBtnErase(true)",
                "enableFingerTouch(false)",
                "setLimitRect(BooxRect(left=100, top=50, right=900, bottom=1250), [])",
                "setStrokeStyle(1)",
                "setStrokeParams(1, null)",
                "setStrokeWidth(7.2)",
                "setStrokeColor(-14803685)",
                "setRawDrawingEnabled(true)",
                "setRawDrawingRenderEnabled(true)",
                "setStrokeStyle(1)",
                "setStrokeParams(1, null)",
                "setStrokeWidth(7.2)",
                "setStrokeColor(-14803685)",
                "applyPalmLock(BooxRect(left=100, top=50, right=900, bottom=1250), [])",
            ),
            "configureAgain" to emptyList(),
            "strokeAndFlush" to listOf(
                "setRawDrawingRenderEnabled(false)",
                "enableUiPost",
                "invalidatePanel",
                "setRawDrawingRenderEnabled(true)",
                "setStrokeStyle(1)",
                "setStrokeParams(1, null)",
                "setStrokeWidth(7.2)",
                "setStrokeColor(-14803685)",
            ),
            "toolChange" to listOf(
                "setRawDrawingEnabled(false)",
                "enableUiPost",
                "enableFingerTouch(false)",
                "setLimitRect(BooxRect(left=100, top=50, right=900, bottom=1250), [])",
                "setStrokeStyle(2)",
                "setStrokeParams(2, null)",
                "setStrokeWidth(33.6)",
                "setStrokeColor(-2842601)",
                "setRawDrawingEnabled(true)",
                "setRawDrawingRenderEnabled(true)",
                "setStrokeStyle(2)",
                "setStrokeParams(2, null)",
                "setStrokeWidth(33.6)",
                "setStrokeColor(-2842601)",
            ),
            "pageTurn" to listOf(
                "setRawDrawingEnabled(false)",
                "enableUiPost",
                "refreshPanel",
                "enableFingerTouch(false)",
                "setLimitRect(BooxRect(left=100, top=50, right=900, bottom=1250), [])",
                "setStrokeStyle(2)",
                "setStrokeParams(2, null)",
                "setStrokeWidth(33.6)",
                "setStrokeColor(-2842601)",
                "setRawDrawingEnabled(true)",
                "setRawDrawingRenderEnabled(true)",
                "setStrokeStyle(2)",
                "setStrokeParams(2, null)",
                "setStrokeWidth(33.6)",
                "setStrokeColor(-2842601)",
            ),
            "foldAwayTheBar" to listOf(
                "setRawDrawingEnabled(false)",
                "setLimitRect(BooxRect(left=0, top=0, right=1404, bottom=1400), [])",
                "setRawDrawingEnabled(true)",
                "setRawDrawingRenderEnabled(true)",
                "setStrokeStyle(2)",
                "setStrokeParams(2, null)",
                "setStrokeWidth(33.6)",
                "setStrokeColor(-2842601)",
                "enableUiPost",
                "applyPalmLock(BooxRect(left=0, top=0, right=1404, bottom=1400), [])",
            ),
            "foregroundOff" to listOf(
                "setRawDrawingEnabled(false)", "enableUiPost", "releasePalmLock",
            ),
            "foregroundOn" to listOf(
                "enableFingerTouch(false)",
                "setLimitRect(BooxRect(left=0, top=0, right=1404, bottom=1400), [])",
                "setStrokeStyle(2)",
                "setStrokeParams(2, null)",
                "setStrokeWidth(33.6)",
                "setStrokeColor(-2842601)",
                "setRawDrawingEnabled(true)",
                "setRawDrawingRenderEnabled(true)",
                "setStrokeStyle(2)",
                "setStrokeParams(2, null)",
                "setStrokeWidth(33.6)",
                "setStrokeColor(-2842601)",
                "applyPalmLock(BooxRect(left=0, top=0, right=1404, bottom=1400), [])",
            ),
            "detach" to listOf(
                "setRawDrawingEnabled(false)", "enableUiPost", "releasePalmLock",
                "closeRawDrawing", "enableUiPost",
            ),
        )

        fun recordSingleTargetFlows(): Map<String, List<String>> {
            val fake = RecordingPenOps()
            val delivered = mutableListOf<Pair<Int, Int>>()
            val availability = mutableListOf<Boolean>()
            val controller = OnyxPenController(
                ops = fake,
                onStroke = { target, points, _ -> delivered += target.book to points.size },
                onAvailabilityChanged = { availability += it },
                onLivePreview = {},
            )
            val target = OnyxPenTarget(
                book = 7, page = 12, projection = InkProjection(100f, 50f, 800f, 1200f),
                bounds = BooxRect(100, 50, 900, 1250), tool = "pen", shape = "line",
                color = "#1E1D1B", colorArgb = 0xFF1E1D1B.toInt(), widthDp = 3f, widthPx = 7.2f,
                palmLock = true,
            )
            val bar = BooxRect(0, 1300, 1404, 1400)
            val steps = linkedMapOf<String, List<String>>()

            fun step(name: String, block: () -> Unit) {
                fake.ops.clear()
                block()
                steps[name] = fake.ops.toList()
            }

            step("attach") { controller.attach() }
            step("foreground") { controller.setForeground(true) }
            step("configure") {
                controller.configure(target, listOf(bar), uiRevision = "pen", inkRevision = 0)
                fake.advanceBy(OnyxPenController.HARDWARE_UI_SETTLE_MS + 1L)
            }
            step("configureAgain") { controller.configure(target, listOf(bar), uiRevision = "pen", inkRevision = 0) }

            step("strokeAndFlush") {
                controller.callbacks.onBeginRawDrawing(false, InkSample(200f, 200f))
                controller.callbacks.onRawDrawingTouchPointMove(InkSample(210f, 205f))
                controller.callbacks.onRawDrawingTouchPointListReceived(
                    listOf(InkSample(200f, 200f), InkSample(260f, 240f)), isErasing = false,
                )
                controller.callbacks.onEndRawDrawing(false)
                fake.advanceBy(OnyxPenController.PEN_FLUSH_IDLE_MS + 1L)
                fake.advanceBy(OnyxPenController.PANEL_FLUSH_REARM_MS + 1L)
            }

            step("toolChange") {
                controller.configure(
                    target.copy(tool = "marker", colorArgb = 0xFFD4A017.toInt(), color = "#D4A017", widthPx = 33.6f),
                    listOf(bar), uiRevision = "marker", inkRevision = 0,
                )
                fake.advanceBy(OnyxPenController.HARDWARE_UI_SETTLE_MS + 1L)
            }

            step("pageTurn") {
                controller.configure(
                    target.copy(page = 13, tool = "marker", colorArgb = 0xFFD4A017.toInt(), color = "#D4A017", widthPx = 33.6f),
                    listOf(bar), uiRevision = "marker", inkRevision = 0,
                )
                fake.advanceBy(OnyxPenController.INK_REPAINT_DELAY_MS + 1L)
                fake.advanceBy(OnyxPenController.INK_REPAINT_SETTLE_MS + 1L)
            }

            step("foldAwayTheBar") {
                controller.penHovered()
                controller.expectFold()
                controller.configure(
                    target.copy(
                        page = 13, tool = "marker", colorArgb = 0xFFD4A017.toInt(), color = "#D4A017",
                        widthPx = 33.6f, bounds = BooxRect(0, 0, 1404, 1400),
                    ),
                    emptyList(), uiRevision = "marker", inkRevision = 0,
                )
            }

            step("foregroundOff") { controller.setForeground(false) }
            step("foregroundOn") { controller.setForeground(true) }
            step("detach") { controller.detach() }

            return steps
        }
    }
}

/** A fake pen engine that writes down every call the session makes to it. */
internal class RecordingPenOps : PenSessionOps {
    val ops = mutableListOf<String>()
    val strokeLog = mutableListOf<String>()
    var surface = 1404 to 1872
    private data class Scheduled(val token: Any, val runAt: Long, val block: () -> Unit)
    private val scheduled = mutableListOf<Scheduled>()
    private var now = 1000L
    private var created = false
    private var input = false

    fun advanceBy(ms: Long) {
        val until = now + ms
        while (true) {
            val next = scheduled.filter { it.runAt <= until }.minByOrNull { it.runAt } ?: break
            scheduled.remove(next)
            now = next.runAt
            next.block()
        }
        now = until
    }

    override fun uptimeMillis() = now
    override fun isSurfaceReady() = true
    override fun surfaceSize() = surface
    override fun surfaceScreenOrigin() = 0 to 0
    override fun isRawDrawingCreated() = created
    override fun isRawDrawingInputEnabled() = input
    override fun openRawDrawing() {
        created = true
        ops += "openRawDrawing"
    }

    override fun closeRawDrawing() {
        created = false
        input = false
        ops += "closeRawDrawing"
    }

    override fun setLimitRect(limit: BooxRect, excludes: List<BooxRect>) {
        ops += "setLimitRect($limit, $excludes)"
    }

    override fun setLimitRects(limits: List<BooxRect>, excludes: List<BooxRect>) {
        ops += "setLimitRects($limits, $excludes)"
    }

    override fun setRawDrawingEnabled(enabled: Boolean) {
        input = enabled
        ops += "setRawDrawingEnabled($enabled)"
    }

    override fun setRawDrawingRenderEnabled(enabled: Boolean) { ops += "setRawDrawingRenderEnabled($enabled)" }
    override fun enableFingerTouch(enabled: Boolean) { ops += "enableFingerTouch($enabled)" }
    override fun setPenUpRefreshEnabled(enabled: Boolean) { ops += "setPenUpRefreshEnabled($enabled)" }
    override fun enableSideBtnErase(enabled: Boolean) { ops += "enableSideBtnErase($enabled)" }
    override fun setStrokeStyle(style: Int) { ops += "setStrokeStyle($style)" }
    override fun setStrokeWidth(widthPx: Float) { ops += "setStrokeWidth($widthPx)" }
    override fun setStrokeColor(colorArgb: Int) { ops += "setStrokeColor($colorArgb)" }
    override fun setStrokeParams(style: Int, params: Pair<Float, Float>?) {
        ops += "setStrokeParams($style, $params)"
    }
    override fun enableUiPost() { ops += "enableUiPost" }
    override fun disableUiPost() { ops += "disableUiPost" }
    override fun invalidatePanel() { ops += "invalidatePanel" }
    override fun refreshPanel() { ops += "refreshPanel" }
    override fun applyPalmLock(canvasScreenBounds: BooxRect, excludes: List<BooxRect>): Boolean {
        ops += "applyPalmLock($canvasScreenBounds, $excludes)"
        return true
    }
    override fun releasePalmLock() { ops += "releasePalmLock" }
    override fun postDelayed(token: Any, delayMs: Long, block: () -> Unit) {
        scheduled.removeAll { it.token == token }
        scheduled += Scheduled(token, now + delayMs.coerceAtLeast(0L), block)
    }
    override fun cancelPosted(token: Any) { scheduled.removeAll { it.token == token } }
    override fun logInfo(message: String) = Unit
    override fun logPenStroke(message: String) { strokeLog += message }
}
