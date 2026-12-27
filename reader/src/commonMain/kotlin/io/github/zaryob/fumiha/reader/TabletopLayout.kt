package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.FoldLine
import io.github.zaryob.fumiha.core.ui.FoldOrientation
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.WindowPosture
import io.github.zaryob.fumiha.state.UiState

/**
 * One band of the tabletop reader, measured from the window's top edge, as tall as [height] and
 * running the window's whole width. [bottom] is where the next band starts.
 */
@Immutable
data class TabletopBand(val top: Dp, val height: Dp) {
    val bottom: Dp get() = top + height
}

/**
 * The reader's three bands while the device lies half-folded on a table: [upper] holds the page or
 * the one-sentence view, [hinge] is the strip the hinge hides and [lower] holds the read-aloud
 * controls. The bands meet edge to edge, so nothing is ever laid on the hinge.
 */
@Immutable
data class TabletopSplit(val upper: TabletopBand, val hinge: TabletopBand, val lower: TabletopBand)

/**
 * Where a tabletop reader splits, or null when it keeps its usual layout: the device has to lie
 * half-folded on a horizontal fold with [readAloud] true, which the reader passes when the book is
 * being read aloud or the one-sentence view is open. A vertical fold is a book, not a tabletop, and
 * no fold at all is every other device.
 *
 * The middle of the hinge is [FoldLine.position]; the strip it hides runs from [FoldLine.start] to
 * [FoldLine.end]. A fold with no thickness leaves two bands that meet on its line. Bands that would
 * fall outside a window shorter than the fold are clamped, so neither side goes negative.
 */
fun tabletopSplit(
    posture: WindowPosture,
    fold: FoldLine?,
    readAloud: Boolean,
    windowHeight: Dp,
): TabletopSplit? {
    if (!readAloud || posture != WindowPosture.Tabletop) return null
    if (fold == null || fold.orientation != FoldOrientation.Horizontal) return null
    val height = windowHeight.coerceAtLeast(0.dp)
    val hingeTop = fold.start.coerceIn(0.dp, height)
    val hingeBottom = fold.end.coerceIn(hingeTop, height)
    return TabletopSplit(
        upper = TabletopBand(0.dp, hingeTop),
        hinge = TabletopBand(hingeTop, hingeBottom - hingeTop),
        lower = TabletopBand(hingeBottom, height - hingeBottom),
    )
}

/** The lower band from which the tabletop's controls are drawn larger and centred, not a thin row. */
val TabletopCentredControlsFrom = 200.dp

/**
 * Whether the tabletop's lower band is tall enough for the larger controls, centred in the half
 * below the hinge. A low half keeps the thin row it has always had.
 */
fun tabletopCentresSpeech(lowerHeight: Dp): Boolean = lowerHeight >= TabletopCentredControlsFrom

/**
 * The reader half-folded on a table, its page and its read-aloud controls on the two sides of the
 * hinge. [page] draws the book in the upper band, or the one-sentence view takes its place when it
 * is open; the speech bar, with its speed, sleep timer and voice options, fills the top of the
 * lower band. The hinge strip stays empty. Draws nothing when [tabletopSplit] finds no split.
 */
@Composable
fun TabletopReader(
    state: UiState,
    modifier: Modifier = Modifier,
    page: @Composable (Modifier) -> Unit,
) {
    val window = LocalWindowLayout.current
    BoxWithConstraints(modifier.fillMaxSize()) {
        val split = tabletopSplit(
            posture = window.posture,
            fold = window.fold,
            readAloud = state.b("r.tts") || state.b("r.ttsSingle"),
            windowHeight = maxHeight,
        ) ?: return@BoxWithConstraints
        Column(Modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxWidth().height(split.upper.height).testTag("tabletop-upper"),
            ) {
                if (state.b("r.tts") && state.b("r.ttsSingle")) {
                    SingleSentenceView(state, Modifier.fillMaxSize())
                } else {
                    page(Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.fillMaxWidth().height(split.hinge.height).testTag("tabletop-hinge"))
            Box(Modifier.fillMaxWidth().weight(1f).testTag("tabletop-lower")) {
                if (tabletopCentresSpeech(split.lower.height) && foldSpeechForm()) {
                    PhoneFoldSpeechKeys(state, Modifier)
                } else if (tabletopCentresSpeech(split.lower.height)) {
                    // The whole lower half is the controls' room now: they stand larger, in its middle.
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        TtsBar(state, Modifier.fillMaxWidth(), large = true)
                    }
                } else {
                    TtsBar(state, Modifier.align(Alignment.TopCenter))
                }
            }
        }
    }
}
