@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)

package io.github.zaryob.fumiha.prototype.reader

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.UIKitInteropInteractionMode
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import io.github.zaryob.fumiha.engine.normalizeInkPressure
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import kotlinx.cinterop.ObjCAction
import platform.Foundation.NSSelectorFromString
import platform.UIKit.UIEvent
import platform.UIKit.UIGestureRecognizerStateCancelled
import platform.UIKit.UIGestureRecognizerStateEnded
import platform.UIKit.UIHoverGestureRecognizer
import platform.UIKit.UITouch
import platform.UIKit.UITouchTypePencil
import platform.UIKit.UIView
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
)

internal enum class InkPhase { BEGIN, MOVE, PREDICT, END, CANCEL }

/** Capture real Pencil samples without the interop delay for scroll views. Compose draws the same strokes as Android. */
@Composable
internal fun PencilInput(
    modifier: Modifier,
    onPoint: (InkPhase, PencilPoint) -> Unit,
    /** Where a Pencil held over the screen would touch it, or null once it is lifted away. */
    onHover: (Offset?) -> Unit = {},
) {
    val density = LocalDensity.current.density
    UIKitView(
        factory = { PencilView() },
        modifier = modifier,
        properties = UIKitInteropProperties(interactionMode = UIKitInteropInteractionMode.NonCooperative),
        update = {
            it.scale = density
            it.onPoint = onPoint
            it.onHover = onHover
        },
    )
}

private class PencilView : UIView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)) {
    var scale = 1f
    var onPoint: (InkPhase, PencilPoint) -> Unit = { _, _ -> }
    var onHover: (Offset?) -> Unit = {}
    private var active: UITouch? = null

    init {
        opaque = false
        multipleTouchEnabled = true
        // An Apple Pencil held just above the screen of an iPad that senses it.
        addGestureRecognizer(UIHoverGestureRecognizer(target = this, action = NSSelectorFromString("hovered:")))
    }

    @ObjCAction
    fun hovered(recognizer: UIHoverGestureRecognizer) {
        // A mouse or trackpad pointer hovers at no height; only the Pencil gets the preview.
        val near = recognizer.zOffset > 0.0 && active == null &&
            recognizer.state != UIGestureRecognizerStateEnded && recognizer.state != UIGestureRecognizerStateCancelled
        onHover(if (near) recognizer.locationInView(this).useContents { Offset(x.toFloat() * scale, y.toFloat() * scale) } else null)
    }

    private fun UITouch.sample(): PencilPoint {
        val position = preciseLocationInView(this@PencilView).useContents { Offset(x.toFloat() * scale, y.toFloat() * scale) }
        if (type != UITouchTypePencil) return PencilPoint(position, false)
        val lean = (PI / 2 - altitudeAngle) * 180 / PI
        val azimuth = azimuthAngleInView(this@PencilView)
        return PencilPoint(position, true, normalizeInkPressure(force.toFloat(), maximumPossibleForce.toFloat()),
            (lean * cos(azimuth)).roundToInt(), (lean * sin(azimuth)).roundToInt())
    }

    override fun touchesBegan(touches: Set<*>, withEvent: UIEvent?) {
        val points = touches.filterIsInstance<UITouch>()
        val touch = points.firstOrNull { it.type == UITouchTypePencil } ?: points.firstOrNull() ?: return
        active?.let {
            if (it.type == UITouchTypePencil || touch.type != UITouchTypePencil) return
            onPoint(InkPhase.CANCEL, it.sample())
        }
        active = touch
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
