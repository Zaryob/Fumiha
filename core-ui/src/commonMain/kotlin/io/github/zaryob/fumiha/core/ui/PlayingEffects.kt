package io.github.zaryob.fumiha.core.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The touches that come down while something plays by itself: a cover opening, a card on its way.
 * Such a thing shows its last frame at once when the screen is touched, and the touch goes on to
 * what it was meant for. Whoever sees the touches says so here; what plays waits for them here.
 */
object PlayingEffects {
    /** How many touches have come down so far. */
    var touches by mutableIntStateOf(0)
        private set

    /** A touch has come down somewhere on the screen. */
    fun touched() {
        touches++
    }

    /**
     * Runs [play] until it is done or the screen is touched, whichever is first. Returns whether a
     * touch ended it: then [play] was cut short, and the caller puts the last frame up.
     */
    suspend fun orTouch(play: suspend () -> Unit): Boolean = coroutineScope {
        var cut = false
        val playing = launch { play() }
        val watch = launch {
            snapshotFlow { touches }.drop(1).first()
            cut = playing.isActive
            playing.cancel()
        }
        playing.join()
        watch.cancel()
        cut
    }
}

/**
 * Sees a touch come down on this and calls [onPress], and leaves the touch to whatever lies under
 * it: for a layer drawn over a screen that must go on answering.
 */
fun Modifier.seesPress(onPress: () -> Unit): Modifier = this then SeesPressElement(onPress)

private data class SeesPressElement(val onPress: () -> Unit) : ModifierNodeElement<SeesPressNode>() {
    override fun create() = SeesPressNode(onPress)
    override fun update(node: SeesPressNode) {
        node.onPress = onPress
    }
}

private class SeesPressNode(var onPress: () -> Unit) : Modifier.Node(), PointerInputModifierNode {
    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
        if (pass == PointerEventPass.Initial && pointerEvent.type == PointerEventType.Press) onPress()
    }

    override fun onCancelPointerInput() = Unit

    override fun sharePointerInputWithSiblings() = true
}
