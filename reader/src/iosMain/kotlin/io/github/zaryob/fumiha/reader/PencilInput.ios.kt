@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)

package io.github.zaryob.fumiha.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.uikit.LocalUIViewController
import androidx.compose.ui.viewinterop.UIKitInteropInteractionMode
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import io.github.zaryob.fumiha.engine.normalizeInkPressure
import io.github.zaryob.fumiha.ink.pencilActionForPreference
import kotlinx.cinterop.CValue
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGPoint
import platform.CoreGraphics.CGRectMake
import kotlinx.cinterop.ObjCAction
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSSelectorFromString
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIDevice
import platform.UIKit.UIEvent
import platform.UIKit.UIGestureRecognizerStateCancelled
import platform.UIKit.UIGestureRecognizerStateEnded
import platform.UIKit.UIHoverGestureRecognizer
import platform.UIKit.UIPencilInteraction
import platform.UIKit.UIPencilInteractionDelegateProtocol
import platform.UIKit.UIPencilInteractionSqueeze
import platform.UIKit.UIPencilInteractionTap
import platform.UIKit.UITouch
import platform.UIKit.UITouchTypePencil
import platform.UIKit.UIView
import platform.darwin.NSObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class PencilPoint(
    val position: Offset,
    val pencil: Boolean,
    val pressure: Float? = null,
    val tiltX: Int? = null,
    val tiltY: Int? = null,
    /** Pencil Pro barrel roll in degrees; only the calligraphy nibs use it. */
    val roll: Int? = null,
)

internal enum class InkPhase { BEGIN, MOVE, PREDICT, END, CANCEL }

/**
 * Where a Pencil hovers and how it is held: [altitude] is its angle above the glass, [azimuth] its
 * lean. The reader gets [position] in its own surface pixels; [PencilHoverState] keeps it in window
 * pixels, so a page can subtract its own place in the window.
 */
internal data class PencilHover(val position: Offset, val altitude: Double, val azimuth: Double)

/**
 * Where a hovering Pencil is over one window's view, in that window's pixels. A notebook page draws
 * on a plain Compose canvas, which must not have a UIKit view over it, so [PencilInteractionHost]
 * publishes the hover here and the page reads it beside its own pointer samples.
 *
 * One of these belongs to each window, not to the app: two windows on an iPad share this process,
 * and a hover measured in one window's pixels would draw at the wrong place in the other.
 *
 * Only the hover reaches a page this way. UIKit hands a touch's lean and barrel roll to the view
 * that takes the touch, and such a view would have to sit over the page; a notebook therefore keeps
 * its strokes flat and unrolled, as an older Pencil writes them.
 */
class PencilHoverState {
    internal var hover by mutableStateOf<PencilHover?>(null)
}

/**
 * The hover of the window whose Compose tree is being drawn; null outside [PencilInteractionHost].
 * A window root provides one state to both its host and its pages.
 */
val LocalPencilHover = compositionLocalOf<PencilHoverState?> { null }

/** Whether an Apple Pencil has touched a page in this run of the app. */
object PencilUse {
    var seen by mutableStateOf(false)
}

/**
 * Whether only the Pencil draws here: the system's "only draw with Apple Pencil" preference is on,
 * or a Pencil has been used in this run. The book, the notebook and the book beside a notebook all
 * read this one answer. An iPhone has no Pencil, so there a finger always writes.
 */
@Composable
fun rememberPencilOnlyDrawing(): Boolean {
    var system by remember { mutableStateOf(UIPencilInteraction.prefersPencilOnlyDrawing) }
    // The preference is changed in Settings, outside the app: it is read again on coming back.
    DisposableEffect(Unit) {
        val center = NSNotificationCenter.defaultCenter
        val observer = center.addObserverForName(UIApplicationDidBecomeActiveNotification, null, NSOperationQueue.mainQueue) { _ ->
            system = UIPencilInteraction.prefersPencilOnlyDrawing
        }
        onDispose { center.removeObserver(observer) }
    }
    return penOnlyDrawing(systemPenOnly = system, penSeen = PencilUse.seen)
}

/** Whether the layer the pen writes on lets a finger's touch through to the page under it, for that one touch. */
internal class FingerGate {
    var open = false
}

/** Lets the page beside this layer, under it on screen, have a touch while [gate] is open. */
internal fun Modifier.opensFor(gate: FingerGate): Modifier = this then FingerGateElement(gate)

private data class FingerGateElement(val gate: FingerGate) : ModifierNodeElement<FingerGateNode>() {
    override fun create() = FingerGateNode(gate)
    override fun update(node: FingerGateNode) { node.gate = gate }
}

private class FingerGateNode(var gate: FingerGate) : Modifier.Node(), PointerInputModifierNode {
    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) = Unit
    override fun onCancelPointerInput() = Unit
    override fun sharePointerInputWithSiblings() = gate.open
}

/** Capture real Pencil samples without the interop delay for scroll views. Compose draws the same strokes as Android. */
@Composable
internal fun PencilInput(
    modifier: Modifier,
    onPoint: (InkPhase, PencilPoint) -> Unit,
    /** Where a Pencil held over the screen would touch it, or null once it is lifted away. */
    onHover: (PencilHover?) -> Unit = {},
    /**
     * Whether a finger belongs to the page under the pen: then only the Pencil is taken here, and
     * a finger still turns pages, scrolls and selects text while the pen is picked.
     */
    passFingers: Boolean = false,
    /** Stands on the layer this input fills, to open it for such a finger, see [FingerGate]. */
    gate: FingerGate? = null,
) {
    val density = LocalDensity.current.density
    UIKitView(
        factory = { PencilView() },
        modifier = modifier,
        properties = UIKitInteropProperties(interactionMode = UIKitInteropInteractionMode.NonCooperative),
        update = {
            it.scale = density
            it.passFingers = passFingers
            it.gate = gate
            it.onPoint = onPoint
            it.onHover = onHover
        },
    )
}

/**
 * The double tap and squeeze of an Apple Pencil, installed once on the app's view so both the
 * reader's page ink and a notebook receive them. The action comes straight from the system
 * preference; [onAction] receives one of the `PENCIL_ACTION_*` names.
 */
@Composable
fun PencilInteractionHost(
    enabled: Boolean,
    hoverState: PencilHoverState? = null,
    onAction: (String) -> Unit,
) {
    val viewController = LocalUIViewController.current
    val density = LocalDensity.current.density
    val delegate = remember { PencilInteractionDelegate() }
    val hoverTarget = remember { PencilHoverTarget() }
    // Each window's host keeps its own hover; the pages under this provider read this one.
    val localHover = LocalPencilHover.current
    val state = hoverState ?: localHover ?: remember { PencilHoverState() }
    val currentOnAction by rememberUpdatedState(onAction)
    val currentDensity by rememberUpdatedState(density)
    SideEffect {
        delegate.onPreference = { preference -> currentOnAction(pencilActionForPreference(preference)) }
        // The hover recognizer sees where the Pencil is and how it is held above the glass.
        hoverTarget.onHover = { recognizer ->
            val view = viewController.view
            // A mouse or trackpad pointer hovers at no height; only the Pencil gets the preview.
            val near = recognizer.zOffset > 0.0 &&
                recognizer.state != UIGestureRecognizerStateEnded && recognizer.state != UIGestureRecognizerStateCancelled
            state.hover = if (!near) null else recognizer.locationInView(view).useContents {
                PencilHover(
                    Offset(x.toFloat() * currentDensity, y.toFloat() * currentDensity),
                    recognizer.altitudeAngle,
                    recognizer.azimuthAngleInView(view),
                )
            }
        }
    }
    // A recognizer that only watches must not cancel or delay the touches Compose reads.
    DisposableEffect(viewController) {
        val view = viewController.view
        val hover = UIHoverGestureRecognizer(target = hoverTarget, action = NSSelectorFromString("hovered:"))
        hover.cancelsTouchesInView = false
        view.addGestureRecognizer(hover)
        onDispose {
            view.removeGestureRecognizer(hover)
            hoverTarget.onHover = {}
            state.hover = null
        }
    }
    DisposableEffect(viewController, enabled) {
        val interaction = UIPencilInteraction()
        interaction.delegate = delegate
        val view = viewController.view
        // The Kotlin UIKit bindings predate UIView's addInteraction, so the two calls go through
        // the responder's selector. Both methods have existed since iOS 11.
        if (enabled) view.performSelector(NSSelectorFromString("addInteraction:"), withObject = interaction)
        onDispose {
            if (enabled) view.performSelector(NSSelectorFromString("removeInteraction:"), withObject = interaction)
            interaction.delegate = null
        }
    }
}

private class PencilHoverTarget : NSObject() {
    var onHover: (UIHoverGestureRecognizer) -> Unit = {}

    @ObjCAction
    fun hovered(recognizer: UIHoverGestureRecognizer) {
        onHover(recognizer)
    }
}

private class PencilInteractionDelegate : NSObject(), UIPencilInteractionDelegateProtocol {
    var onPreference: (Int) -> Unit = {}

    override fun pencilInteraction(interaction: UIPencilInteraction, didReceiveTap: UIPencilInteractionTap) {
        onPreference(preferredAction(squeeze = false))
    }

    override fun pencilInteraction(interaction: UIPencilInteraction, didReceiveSqueeze: UIPencilInteractionSqueeze) {
        onPreference(preferredAction(squeeze = true))
    }
}

/** The reader's system setting, in the raw numbers [pencilActionForPreference] understands. */
private fun preferredAction(squeeze: Boolean): Int {
    // A squeeze only exists on iOS 17.5 and later; an older system reports the tap preference.
    val action = if (squeeze && osAtLeast(17, 5)) {
        UIPencilInteraction.preferredSqueezeAction
    } else {
        UIPencilInteraction.preferredTapAction
    }
    return action.toInt()
}

private fun osAtLeast(major: Int, minor: Int): Boolean {
    val parts = UIDevice.currentDevice.systemVersion.split('.')
    val majorVersion = parts.getOrNull(0)?.toIntOrNull() ?: 0
    val minorVersion = parts.getOrNull(1)?.toIntOrNull() ?: 0
    return majorVersion > major || (majorVersion == major && minorVersion >= minor)
}

private class PencilView : UIView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)) {
    var scale = 1f
    var onPoint: (InkPhase, PencilPoint) -> Unit = { _, _ -> }
    var onHover: (PencilHover?) -> Unit = {}
    /** A finger is the page's, not the pen's: the view steps aside so the page keeps its gestures. */
    var passFingers = false
    var gate: FingerGate? = null
    private var active: UITouch? = null

    init {
        opaque = false
        multipleTouchEnabled = true
        // An Apple Pencil held just above the screen of an iPad that senses it.
        addGestureRecognizer(UIHoverGestureRecognizer(target = this, action = NSSelectorFromString("hovered:")))
    }

    override fun hitTest(point: CValue<CGPoint>, withEvent: UIEvent?): UIView? {
        if (passFingers) {
            val touches = withEvent?.allTouches
            val pencilDown = touches?.any { (it as? UITouch)?.type == UITouchTypePencil } == true
            // A hover (no touch at all) still comes here, so the preview keeps its place.
            if (touches != null && !pencilDown) return under(point, withEvent)
        }
        return super.hitTest(point, withEvent = withEvent)
    }

    /**
     * What a finger at [point] touches under this view. Stepping aside alone is not enough: the touch
     * then goes to Compose, which stops at this layer again. The window is asked once more with the
     * layer opened, which finds a native page under it or leaves the touch to Compose's own page.
     */
    private fun under(point: CValue<CGPoint>, event: UIEvent?): UIView? {
        val gate = gate ?: return null
        val window = window ?: return null
        if (gate.open) return null
        gate.open = true
        // Compose looks for the page's own handlers when the touch begins, right after this.
        NSOperationQueue.mainQueue.addOperationWithBlock { gate.open = false }
        return window.hitTest(convertPoint(point, toView = window), withEvent = event)
    }

    @ObjCAction
    fun hovered(recognizer: UIHoverGestureRecognizer) {
        // A mouse or trackpad pointer hovers at no height; only the Pencil gets the preview.
        val near = recognizer.zOffset > 0.0 && active == null &&
            recognizer.state != UIGestureRecognizerStateEnded && recognizer.state != UIGestureRecognizerStateCancelled
        onHover(
            if (!near) null else recognizer.locationInView(this).useContents {
                // Altitude and azimuth let the preview show how the Pencil is held, not only where.
                PencilHover(
                    Offset(x.toFloat() * scale, y.toFloat() * scale),
                    recognizer.altitudeAngle,
                    recognizer.azimuthAngleInView(this@PencilView),
                )
            },
        )
    }

    private fun UITouch.sample(): PencilPoint {
        val position = preciseLocationInView(this@PencilView).useContents { Offset(x.toFloat() * scale, y.toFloat() * scale) }
        if (type != UITouchTypePencil) return PencilPoint(position, false)
        val lean = (PI / 2 - altitudeAngle) * 180 / PI
        val azimuth = azimuthAngleInView(this@PencilView)
        return PencilPoint(
            position,
            true,
            normalizeInkPressure(force.toFloat(), maximumPossibleForce.toFloat()),
            (lean * cos(azimuth)).roundToInt(),
            (lean * sin(azimuth)).roundToInt(),
            rollDegrees(),
        )
    }

    /** A Pencil Pro reports how far it is rolled around its own axis; older Pencils report none. */
    private fun UITouch.rollDegrees(): Int? {
        if (!osAtLeast(17, 5)) return null
        val degrees = (rollAngle * 180.0 / PI).roundToInt()
        return ((degrees + 180) % 360 + 360) % 360 - 180
    }

    override fun touchesBegan(touches: Set<*>, withEvent: UIEvent?) {
        val points = touches.filterIsInstance<UITouch>()
        val touch = points.firstOrNull { it.type == UITouchTypePencil } ?: points.firstOrNull() ?: return
        active?.let {
            if (it.type == UITouchTypePencil || touch.type != UITouchTypePencil) return
            onPoint(InkPhase.CANCEL, it.sample())
        }
        active = touch
        if (touch.type == UITouchTypePencil) PencilUse.seen = true
        onHover(null)
        onPoint(InkPhase.BEGIN, touch.sample())
    }

    override fun touchesMoved(touches: Set<*>, withEvent: UIEvent?) {
        val touch = active?.takeIf { it in touches } ?: return
        val actual = withEvent?.coalescedTouchesForTouch(touch)?.filterIsInstance<UITouch>().orEmpty()
        for (sample in actual.ifEmpty { listOf(touch) }) onPoint(InkPhase.MOVE, sample.sample())
        if (touch.type == UITouchTypePencil) {
            withEvent?.predictedTouchesForTouch(touch)?.filterIsInstance<UITouch>()?.forEach {
                onPoint(InkPhase.PREDICT, it.sample())
            }
        }
    }

    override fun touchesEnded(touches: Set<*>, withEvent: UIEvent?) {
        val touch = active?.takeIf { it in touches } ?: return
        active = null
        onPoint(InkPhase.END, touch.sample())
    }

    override fun touchesCancelled(touches: Set<*>, withEvent: UIEvent?) {
        val touch = active?.takeIf { it in touches } ?: return
        active = null
        onPoint(InkPhase.CANCEL, touch.sample())
    }
}
