package io.github.zaryob.fumiha.reader

import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntOffset
import io.github.zaryob.fumiha.engine.CalendarDate

@Composable
internal expect fun deviceStatusText(): String

/** Where the way the screen is held for a flowing book is kept: "portrait", "landscape", or as the device turns. */
const val FLOW_SCREEN_DIRECTION = "r.direction"

/** Whether the screen can be held one way for a flowing book, as it is for a book of fixed pages. */
internal expect val holdsFlowingScreen: Boolean

/** Whether the reader can put the screen to sleep on a timer of its own; a phone or tablet that sleeps by its own settings cannot. */
internal expect val readerSleepTimer: Boolean

/**
 * The label the panel gives "automatic" columns. Android lets the window decide: two pages across
 * when it is wide enough to hold them, one otherwise. The iOS reader always lays one page for it,
 * and its label says so.
 */
@Composable
internal expect fun epubAutoColumnsLabel(): String

@Composable
internal expect fun rememberReaderPreviewFont(
    assetPath: String? = null,
    customFilePath: String? = null,
): FontFamily?

@Composable
internal expect fun usesSoftwareSampleStroke(tool: String): Boolean

internal expect fun DrawScope.drawSoftwareSampleStroke(
    tool: String,
    packed: FloatArray,
    strokeWidth: Float,
    color: Color,
): Boolean


expect fun currentUptimeMillis(): Long

expect fun currentEpochMillis(): Long

expect class PlatformLock()

expect fun <T> withPlatformLock(lock: PlatformLock, block: () -> T): T

expect fun currentCalendarDate(): CalendarDate

/** First day of week in ISO-8601 numbering: 1 = Monday .. 7 = Sunday. */
expect fun currentFirstDayOfWeekIso(): Int

expect fun formatRelativeDayTime(epochMillis: Long): String

@Composable
internal expect fun windowHeightPx(): Int

/**
 * The narrowest page, in dp, that this platform sets in two columns while it stands taller than
 * wide, or null where an upright page is always one column.
 */
internal expect val flowUprightTwoColumnsMinDp: Int?

/** Whether "automatic" columns set a wide flowing page in two on this platform. */
internal expect val flowAutoSetsTwoColumns: Boolean

/** Whether the words of a PDF page can be set anew here; where they cannot, the choice is not offered. */
internal expect val pdfReflows: Boolean

/** Whether the file of a book can be handed to another app from the reader. */
internal expect val sharesBookFile: Boolean

/**
 * Answers the system's Back with [onBack]. With [showsBeneath] a gesture is followed while the finger
 * is down, by what was opened last over the screens (see [io.github.zaryob.fumiha.core.ui.openBackSwipe]):
 * for a page or a sheet that is such a one, and for one whose [onBack] leads where the app's own Back would.
 * What does not lie over the page that is written on is not [overPage]: where a finger may write from
 * the very edge, a swipe from there does not close it while a pen is out.
 */
@Composable
internal expect fun PlatformBackHandler(showsBeneath: Boolean = false, overPage: Boolean = true, onBack: () -> Unit)

@Composable
internal expect fun NotebookPopup(
    alignment: Alignment = Alignment.TopStart,
    offset: IntOffset,
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
)
