package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.core.ui.tabletLayout

/** How the panels of the pen and the window of its text box are drawn. */
internal enum class PenPanelLook {
    /** In a frame of ink, with what is chosen framed heavily: a phone, and every e-ink screen. */
    Framed,
    /** Raised over the page by a shadow, with what is chosen on pale cloth over a line: a colour tablet. */
    Raised,
}

internal fun penPanelLook(tablet: Boolean, eInk: Boolean): PenPanelLook =
    if (tablet && !eInk) PenPanelLook.Raised else PenPanelLook.Framed

/** Whether the pen's panels are the raised ones here. */
@Composable
internal fun penPanelsRaised(): Boolean = penPanelLook(tabletLayout(), LocalEInk.current) == PenPanelLook.Raised

/**
 * The room between a pen panel's edge and what is in it. A tablet's is wider, and the panel of a
 * pen's own settings, which begins with a line drawn by that pen, begins a little higher.
 */
internal fun penPanelInset(kind: String, tablet: Boolean): PaddingValues = when {
    !tablet -> PaddingValues(14.dp)
    kind == "style" -> PaddingValues(horizontal = 15.6.dp, vertical = 14.7.dp)
    else -> PaddingValues(15.6.dp)
}
