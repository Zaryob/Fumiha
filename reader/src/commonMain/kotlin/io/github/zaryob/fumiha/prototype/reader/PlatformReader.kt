package io.github.zaryob.fumiha.prototype.reader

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

internal expect fun createGrainImageBitmap(size: Int, alphas: ByteArray): ImageBitmap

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

@Composable
internal expect fun PlatformBackHandler(onBack: () -> Unit)

@Composable
internal expect fun NotebookPopup(
    alignment: Alignment = Alignment.TopStart,
    offset: IntOffset,
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
)
