package io.github.zaryob.fumiha.library

import io.github.zaryob.fumiha.library.resources.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.CloudPicture
import io.github.zaryob.fumiha.core.ui.EmptyState
import io.github.zaryob.fumiha.core.ui.EmptyStateButton
import io.github.zaryob.fumiha.core.ui.EmptyStateWidth
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import org.jetbrains.compose.resources.stringResource

/** The room kept free around what an empty page of the statistics says: the larger part under the words lifts them above the middle. */
private val StatsEmptyRoom = PaddingValues(start = 40.dp, top = 20.dp, end = 40.dp, bottom = 150.dp)

/** The statistics before anything was read: the week's columns still to be filled, one of them full. */
@Composable
internal fun StatsNothingRead(modifier: Modifier = Modifier) = EmptyState(
    stringResource(Res.string.lib_stats_none_title),
    modifier.fillMaxSize(),
    line = stringResource(Res.string.lib_stats_none_note),
    headingWidth = EmptyStateWidth,
    room = StatsEmptyRoom,
    picture = { EmptyWeekPicture() },
)

/** The statistics that could not be read, and the way to read them again. */
@Composable
internal fun StatsNotRead(modifier: Modifier = Modifier) = EmptyState(
    stringResource(Res.string.lib_stats_failed_title),
    modifier.fillMaxSize(),
    line = stringResource(Res.string.lib_stats_failed_note),
    headingWidth = EmptyStateWidth,
    room = StatsEmptyRoom,
    picture = { CloudPicture(line = HairlineStrong) },
    buttons = { EmptyStateButton(stringResource(Res.string.lib_stats_retry), "statsRetry") },
)

/** The columns of a week in dashes, by their left edge and height, on a sheet 240 wide and 150 high; the sixth is filled. */
private val emptyWeekColumns = listOf(17.25f to 34f, 49.25f to 58f, 81.25f to 20f, 113.25f to 82f, 145.25f to 48f, 176f to 104f, 209.25f to 70f)

@Composable
private fun EmptyWeekPicture() {
    val dashes = HairlineStrong
    val ground = Hairline
    val full = Accent
    Canvas(Modifier.size(208.7.dp, 130.4.dp)) {
        scale(size.width / 240f, size.height / 150f, pivot = Offset.Zero) {
            emptyWeekColumns.forEachIndexed { index, (left, height) ->
                if (index == 5) {
                    drawRect(full, Offset(left, 145f - height), Size(22f, height))
                } else {
                    drawRect(
                        dashes, Offset(left, 145f - height), Size(19.5f, height),
                        style = Stroke(2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f))),
                    )
                }
            }
            drawRect(ground, Offset(0f, 145f), Size(240f, 5f))
        }
    }
}
