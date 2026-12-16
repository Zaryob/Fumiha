package io.github.zaryob.fumiha.prototype.ui

import android.os.Build
import android.view.RoundedCorner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * How far a bar along the bottom edge keeps its words from that edge, so that a phone's round
 * corners cut none of them. Nothing on a screen with square corners.
 */
@Composable
fun roundCornerRoom(): Dp {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return 0.dp
    val view = LocalView.current
    val screen = LocalConfiguration.current
    val radius = remember(view, screen) {
        view.rootWindowInsets?.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius ?: 0
    }
    // Where the arc is deepest it takes this much of its radius from both edges.
    return with(LocalDensity.current) { (radius * .3f).toDp() }.coerceAtMost(16.dp)
}
