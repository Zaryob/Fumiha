package io.github.zaryob.fumiha.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalGraphicsContext

/** A screen as it was last drawn, which outlives it while a cover opens over it or closes on it. */
class ShelfPicture(private val graphics: GraphicsContext) {
    val layer: GraphicsLayer = graphics.createGraphicsLayer()
    var at = Offset.Zero
    var drawn = false
    /** What it is a picture of has left the screen. */
    var left = false

    fun release() = graphics.releaseGraphicsLayer(layer)
}

/** The one [ShelfPicture] of its kind, let go once its screen has left, unless a cover that moves still has it [wanted]. */
class KeptPicture(private val wanted: () -> Boolean) {
    private var picture: ShelfPicture? = null

    /** The picture, where there is one fit to be drawn. */
    val drawn: ShelfPicture? get() = picture?.takeIf { it.drawn && !it.layer.isReleased }

    fun take(next: ShelfPicture) {
        picture?.takeIf { it.left && it !== next }?.release()
        picture = next
    }

    fun leave(gone: ShelfPicture) {
        gone.left = true
        if (picture !== gone) gone.release() else letGo()
    }

    fun letGo() {
        if (wanted()) return
        picture?.takeIf { it.left }?.let {
            it.release()
            picture = null
        }
    }
}

/** Whether a finger or the pen is down on a kept page: what it draws goes straight to the screen, and no picture is taken meanwhile. */
class PageTouch {
    private var held = false
    private var missed = false
    private var retaken by mutableIntStateOf(0)

    fun touched(down: Boolean) {
        held = down
        if (!down && missed) {
            missed = false
            retaken++
        }
    }

    /** Whether the page is to be drawn without a picture taken of it now. */
    fun writing(): Boolean {
        // Read either way, so the picture that was missed is taken when the touch is over.
        retaken
        if (held) missed = true
        return held
    }
}

/**
 * Keeps in [slot] what this last drew; while [busy] it is drawn straight to the screen and the picture
 * waits. With [aside] the screen is always drawn as if no picture were taken.
 */
@Composable
fun Modifier.keptIn(slot: KeptPicture, aside: Boolean = false, busy: () -> Boolean = { false }): Modifier {
    if (!LocalMotion.current) return this
    val graphics = LocalGraphicsContext.current
    val picture = remember(graphics) { ShelfPicture(graphics) }
    DisposableEffect(picture) {
        slot.take(picture)
        onDispose { slot.leave(picture) }
    }
    return onGloballyPositioned { picture.at = it.positionInWindow() }.drawWithContent {
        // While its picture is carried over it the page is not seen, and the picture stays as it was taken.
        if (aside && LeftPage.carried) return@drawWithContent
        if (busy()) return@drawWithContent drawContent()
        picture.layer.record { this@drawWithContent.drawContent() }
        picture.drawn = true
        if (aside) drawContent() else drawLayer(picture.layer)
    }
}

/**
 * The pages of the book that is open, as they were last seen: its cover closes over them when the
 * book is left. A page that is a view of the system's is not in the [picture]; the app that shows
 * it takes its picture as the book is left.
 */
object LeftPage {
    /** A view's picture and where the view stood in the window. */
    class Shot(val picture: ImageBitmap, val at: Rect)

    /** A cover is closing over the pages. */
    var closing = false

    /** A finger draws the picture of the pages aside. */
    var carried by mutableStateOf(false)
        private set

    val picture = KeptPicture { closing || carried }

    /** The colour of the paper around the pages. */
    var ground = Color.White

    internal val touch = PageTouch()

    /** Pictures of views the kept [picture] has holes for. */
    var shots: List<Shot> = emptyList()

    /** Takes the pictures of the system's views, while they are still there. */
    var picturing: (() -> Unit)? = null

    /** Takes them away again from a book that was not left after all. */
    var clearing: (() -> Unit)? = null

    /** Called when the book has been left and its views have not gone yet. */
    fun leave() {
        closing = true
        if (shots.isEmpty()) picturing?.invoke()
    }

    /** Takes the pictures for a finger to carry over the pages, which stay as they are underneath. */
    fun carry() {
        if (shots.isEmpty()) picturing?.invoke()
        carried = true
    }

    /** The pages are to be seen again themselves, if the book is still open. */
    fun putDown() {
        carried = false
        clearing?.invoke()
        forget()
    }

    fun forget() {
        closing = false
        shots = emptyList()
        picture.letGo()
    }
}

/** Keeps the open book's pages, without what opens over them, for the book's cover to close over, with the [ground] around them. */
@Composable
fun Modifier.keptForLeaving(ground: Color): Modifier = if (!LocalMotion.current) this else pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) LeftPage.touch.touched(down = awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed })
    }
}.also { LeftPage.ground = ground }.keptIn(LeftPage.picture, aside = true, busy = LeftPage.touch::writing)
