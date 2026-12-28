package io.github.zaryob.fumiha

import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import io.github.zaryob.fumiha.core.ui.LineFlow
import io.github.zaryob.fumiha.core.ui.LocalMotion
import io.github.zaryob.fumiha.core.ui.PageSweeps
import io.github.zaryob.fumiha.core.ui.lineFlow
import io.github.zaryob.fumiha.pdf.TextTarget
import io.github.zaryob.fumiha.reader.LocalPageCurl
import io.github.zaryob.fumiha.state.LINE_FLOW_MS
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** The line under the sentence read aloud on its way from [before], when that is on the same page, to [now]. */
internal class SpokenLine(val before: TextTarget?, val now: TextTarget) {
    var at by mutableFloatStateOf(0f)

    fun parts(ahead: Boolean): LineFlow = lineFlow(at, both = before != null, ahead = ahead)
}

/** How the line passes from [before] to [now]: not at all where nothing may move, or for the first sentence read. */
internal fun spokenLineBetween(before: TextTarget?, now: TextTarget?, moves: Boolean): SpokenLine? =
    if (!moves || before == null || now == null || before == now) null
    else SpokenLine(before.takeIf { it.page == now.page }, now)

/**
 * Leads the line from sentence to sentence on the pages the app draws itself. [line] is what is read
 * now, and [shown] says whether a page is drawn: a page that has to turn turns first.
 */
@Composable
internal fun spokenLine(line: TextTarget?, speaking: Boolean, shown: (page: Int) -> Boolean): SpokenLine? {
    val moves = LocalMotion.current
    val curl = LocalPageCurl.current
    val drawn by rememberUpdatedState(shown)
    val last = remember { arrayOfNulls<TextTarget>(1) }
    val now = line.takeIf { speaking }
    val passing = remember(now, moves) { spokenLineBetween(last[0], now, moves).also { last[0] = now } }
    LaunchedEffect(passing) {
        if (passing == null) return@LaunchedEffect
        try {
            withTimeoutOrNull(PAGE_WAIT_MS) { snapshotFlow { drawn(passing.now.page) && curl?.turning != true }.first { it } }
            PageSweeps.run(LINE_FLOW_MS) { passing.at = it }
        } finally {
            passing.at = 1f
        }
    }
    return passing
}

/** Whether the words in [now] come after those in [before] on a page: further down, or in a column to the right. */
internal fun comesAfter(before: List<RectF>, now: List<RectF>): Boolean {
    val a = before.firstOrNull() ?: return true
    val b = now.firstOrNull() ?: return true
    return comesAfter(a.left, a.top, a.bottom, before.maxOf { it.right }, b.left, b.top, b.bottom)
}

internal fun comesAfter(left: Float, top: Float, bottom: Float, reach: Float, nowLeft: Float, nowTop: Float, nowBottom: Float): Boolean {
    val middle = (nowTop + nowBottom) / 2
    return if (middle in top..bottom) nowLeft >= left else middle > bottom || nowLeft >= reach
}

/** A page that cannot be drawn does not keep the line back for ever. */
private const val PAGE_WAIT_MS = 2_000L
