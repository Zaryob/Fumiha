package io.github.zaryob.fumiha

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import androidx.window.layout.WindowLayoutInfo
import io.github.zaryob.fumiha.core.ui.FoldBounds
import io.github.zaryob.fumiha.core.ui.FoldLine
import io.github.zaryob.fumiha.core.ui.FoldOrientation
import io.github.zaryob.fumiha.core.ui.WindowPosture
import io.github.zaryob.fumiha.core.ui.foldLineOf
import io.github.zaryob.fumiha.core.ui.foldPosture

/** The fold and posture as the window currently reports them. */
data class WindowFold(
    val fold: FoldLine? = null,
    val posture: WindowPosture = WindowPosture.Flat,
)

/** Whether this activity's window shares the screen with another app: split, freeform or picture in picture. */
fun Activity.sharesScreen(): Boolean = isInMultiWindowMode || isInPictureInPictureMode

/**
 * Keeps whether the activity's window shares the screen with another app readable in composition,
 * so the root can feed it to `ProvideWindowLayout` next to the fold. Half of a phone in split
 * screen is as small and upright as a flip phone's cover, but it is where someone was reading
 * beside another app, so the reader must not take it over. The activity calls [refresh] from its
 * multi-window and picture-in-picture callbacks; `onCreate` refreshes it once the window exists.
 */
class WindowSharing(private val activity: Activity) {
    private val state = mutableStateOf(false)

    val sharesScreen: Boolean get() = state.value

    fun refresh() {
        state.value = activity.sharesScreen()
    }
}

/**
 * Follows the window's fold and posture while [activity] is started, so the root can feed them to
 * `ProvideWindowLayout`. A device without a hinge reports no layout features and stays flat.
 */
@Composable
fun rememberWindowFold(activity: Activity): WindowFold {
    var fold by remember(activity) { mutableStateOf(WindowFold()) }
    val density = LocalDensity.current.density
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(activity, lifecycle, density) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity).collect { info ->
                fold = info.toWindowFold(density)
            }
        }
    }
    return fold
}

/** The fold in this window layout, or a flat window when it has no hinge. */
fun WindowLayoutInfo.toWindowFold(density: Float): WindowFold =
    displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull()?.toWindowFold(density)
        ?: WindowFold()

/**
 * Places a fold in the window. Its bounds are in window pixels; the Compose root measures in dp,
 * so both are divided by [density]. A zero-width fold (the usual separating line) becomes a line,
 * and a full occlusion keeps the whole strip it covers.
 */
fun FoldingFeature.toWindowFold(density: Float): WindowFold {
    if (density <= 0f) return WindowFold()
    val vertical = orientation == FoldingFeature.Orientation.VERTICAL
    val foldOrientation = if (vertical) FoldOrientation.Vertical else FoldOrientation.Horizontal
    val foldBounds = FoldBounds(
        startDp = (if (vertical) bounds.left else bounds.top) / density,
        endDp = (if (vertical) bounds.right else bounds.bottom) / density,
    )
    return WindowFold(
        fold = foldLineOf(
            orientation = foldOrientation,
            bounds = foldBounds,
            separatesWindow = isSeparating,
            occludes = occlusionType == FoldingFeature.OcclusionType.FULL,
        ),
        posture = foldPosture(
            halfOpened = state == FoldingFeature.State.HALF_OPENED,
            orientation = foldOrientation,
        ),
    )
}
