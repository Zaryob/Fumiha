package io.github.zaryob.fumiha.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal object BooxColors {
    val Paper = Color(0xFFFAF9F6)
    val White = Color(0xFFFFFFFF)
    val Ink = Color(0xFF1E1F1D)
    val SoftInk = Color(0xFF53554E)
    val Pine = Color(0xFF303833)
    val Wash = Color(0xFFEEEFE9)
    val Rule = Color(0xFFD1D2C9)
    val CoverPaper = Color(0xFFE9E7DF)
    val Error = Color(0xFF8B2C27)
}

internal object BooxTypography {
    val Display = TextStyle(fontFamily = FontFamily.Serif, fontSize = 37.sp, lineHeight = 44.sp, letterSpacing = (-0.65).sp)
    val Heading = TextStyle(fontFamily = FontFamily.Serif, fontSize = 24.sp, lineHeight = 30.sp)
    val Title = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
    val Body = TextStyle(fontSize = 15.sp, lineHeight = 22.sp)
    val Label = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
    val Small = TextStyle(fontSize = 12.sp, lineHeight = 16.sp)
}

internal object BooxDimensions {
    val Touch = 48.dp
    val PageMargin = 36.dp
    val CompactMargin = 18.dp
    val GridGap = 20.dp
    const val CoverRatio = 0.72f
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BooxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = BooxColors.Pine, onPrimary = BooxColors.White,
            background = BooxColors.Paper, onBackground = BooxColors.Ink,
            surface = BooxColors.White, onSurface = BooxColors.Ink,
            onSurfaceVariant = BooxColors.SoftInk, outline = BooxColors.Rule,
            error = BooxColors.Error,
        ),
    ) { CompositionLocalProvider(LocalRippleConfiguration provides null, content = content) }
}

internal enum class BooxIcons {
    LIBRARY, SHELVES, CLOCK, STAR, SETTINGS, SEARCH, PLUS, FILTER, SORT, FOLDER,
    LEFT, RIGHT, BACK, CLOSE, MORE, CHECK, REFRESH, BOOK, INFO, OPEN, SHARE, REMOVE, EDIT,
}

internal object BooxComponents {
    @Composable
    fun IconButton(icon: BooxIcons, label: String, enabled: Boolean = true, active: Boolean = false, onClick: () -> Unit) {
        val shape = RoundedCornerShape(8.dp)
        Box(
            Modifier.size(BooxDimensions.Touch)
                .semantics { contentDescription = label }
                .clip(shape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            val background = if (active) Modifier.size(32.dp).background(BooxColors.Pine, shape) else Modifier
            Box(background, contentAlignment = Alignment.Center) {
                Glyph(icon, color = when {
                    !enabled -> BooxColors.Rule
                    active -> BooxColors.White
                    else -> BooxColors.Ink
                })
            }
        }
    }

    @Composable
    fun Button(
        label: String,
        onClick: () -> Unit,
        modifier: Modifier = Modifier,
        icon: BooxIcons? = null,
        filled: Boolean = false,
        enabled: Boolean = true,
        quiet: Boolean = false,
    ) {
        val shape = RoundedCornerShape(8.dp)
        val background = if (filled && enabled) BooxColors.Pine else BooxColors.Wash
        val ink = when {
            !enabled -> BooxColors.SoftInk
            filled -> BooxColors.White
            else -> BooxColors.Ink
        }
        Row(
            modifier.defaultMinSize(minWidth = BooxDimensions.Touch, minHeight = BooxDimensions.Touch)
                .clip(shape)
                .then(if (quiet) Modifier else Modifier.background(background))
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) Glyph(icon, color = ink, modifier = Modifier.size(17.dp))
            Text(label, color = ink, style = BooxTypography.Label)
        }
    }
}

@Composable
internal fun Glyph(icon: BooxIcons, modifier: Modifier = Modifier.size(21.dp), color: Color = BooxColors.Ink) {
    Canvas(modifier) {
        scale(size.width / 24f, size.height / 24f, Offset.Zero) {
            when (icon) {
                BooxIcons.LIBRARY -> {
                    outline(color, 3f, 4f, 4f, 16f)
                    outline(color, 10f, 7f, 4f, 13f)
                    poly(color, 16f, 6f, 19f, 5f, 23f, 19f, 20f, 20f, 16f, 6f)
                }
                BooxIcons.SHELVES -> {
                    outline(color, 3f, 4f, 18f, 15f)
                    line(color, 3f, 11f, 21f, 11f)
                    line(color, 7f, 19f, 7f, 22f)
                    line(color, 17f, 19f, 17f, 22f)
                    line(color, 8f, 7f, 8f, 11f)
                    line(color, 14f, 15f, 17f, 19f)
                }
                BooxIcons.CLOCK -> {
                    drawCircle(color, 8f, Offset(12f, 12f), style = Stroke(1.6f))
                    poly(color, 12f, 7f, 12f, 12f, 15f, 14f)
                }
                BooxIcons.STAR -> poly(color, 12f, 2.8f, 14.7f, 8.9f, 21.3f, 9.5f, 16.4f, 14f,
                    17.8f, 20.6f, 12f, 17.2f, 6.2f, 20.6f, 7.6f, 14f, 2.7f, 9.5f, 9.3f, 8.9f, 12f, 2.8f)
                BooxIcons.SETTINGS -> {
                    line(color, 4f, 6f, 20f, 6f)
                    line(color, 4f, 12f, 20f, 12f)
                    line(color, 4f, 18f, 20f, 18f)
                    line(color, 9f, 3f, 9f, 9f)
                    line(color, 15f, 9f, 15f, 15f)
                    line(color, 8f, 15f, 8f, 21f)
                }
                BooxIcons.SEARCH -> {
                    drawCircle(color, 5.7f, Offset(10f, 10f), style = Stroke(1.7f))
                    line(color, 14.5f, 14.5f, 20.5f, 20.5f)
                }
                BooxIcons.PLUS -> {
                    line(color, 5f, 12f, 19f, 12f)
                    line(color, 12f, 5f, 12f, 19f)
                }
                BooxIcons.FILTER -> poly(color, 3f, 5f, 21f, 5f, 14f, 13f, 14f, 19f, 10f, 21f, 10f, 13f, 3f, 5f)
                BooxIcons.SORT -> {
                    poly(color, 5f, 5f, 5f, 19f, 2f, 16f)
                    line(color, 5f, 19f, 8f, 16f)
                    for ((y, x) in listOf(6f to 21f, 12f to 18f, 18f to 15f)) line(color, 12f, y, x, y)
                }
                BooxIcons.FOLDER -> poly(color, 3f, 19f, 3f, 5f, 9f, 5f, 11f, 8f, 21f, 8f, 21f, 19f, 3f, 19f)
                BooxIcons.LEFT -> poly(color, 15f, 6f, 9f, 12f, 15f, 18f)
                BooxIcons.RIGHT -> poly(color, 9f, 6f, 15f, 12f, 9f, 18f)
                BooxIcons.BACK -> {
                    poly(color, 11f, 6f, 5f, 12f, 11f, 18f)
                    line(color, 5f, 12f, 20f, 12f)
                }
                BooxIcons.CLOSE -> {
                    line(color, 6f, 6f, 18f, 18f)
                    line(color, 18f, 6f, 6f, 18f)
                }
                BooxIcons.MORE -> for (x in listOf(5f, 12f, 19f)) drawCircle(color, 1.5f, Offset(x, 12f))
                BooxIcons.CHECK -> poly(color, 4f, 12f, 10f, 18f, 20f, 6f)
                BooxIcons.REFRESH -> {
                    drawArc(color, 45f, 285f, false, Offset(4f, 4f), Size(16f, 16f), style = Stroke(1.6f, cap = StrokeCap.Round))
                    poly(color, 20f, 4f, 20f, 10f, 14f, 10f)
                }
                BooxIcons.BOOK -> {
                    outline(color, 5f, 3f, 14f, 18f)
                    line(color, 8f, 3f, 8f, 21f)
                    line(color, 11f, 8f, 16f, 8f)
                }
                BooxIcons.INFO -> {
                    drawCircle(color, 8.5f, Offset(12f, 12f), style = Stroke(1.6f))
                    drawCircle(color, 1f, Offset(12f, 8f))
                    line(color, 12f, 11.5f, 12f, 16.5f)
                }
                BooxIcons.OPEN -> {
                    poly(color, 10f, 5f, 4f, 5f, 4f, 20f, 19f, 20f, 19f, 14f)
                    poly(color, 13f, 4f, 20f, 4f, 20f, 11f)
                    line(color, 20f, 4f, 10f, 14f)
                }
                BooxIcons.SHARE -> {
                    poly(color, 5f, 12f, 18f, 5f)
                    poly(color, 5f, 12f, 18f, 19f)
                    for ((x, y) in listOf(5f to 12f, 18f to 5f, 18f to 19f)) {
                        drawCircle(BooxColors.Paper, 2.6f, Offset(x, y))
                        drawCircle(color, 2.6f, Offset(x, y), style = Stroke(1.5f))
                    }
                }
                BooxIcons.REMOVE -> {
                    line(color, 4f, 6f, 20f, 6f)
                    poly(color, 6f, 6f, 7f, 20f, 17f, 20f, 18f, 6f)
                    line(color, 9f, 3f, 15f, 3f)
                }
                BooxIcons.EDIT -> poly(color, 4f, 20f, 5f, 15f, 16f, 4f, 20f, 8f, 9f, 19f, 4f, 20f)
            }
        }
    }
}

private fun DrawScope.line(color: Color, x1: Float, y1: Float, x2: Float, y2: Float) =
    drawLine(color, Offset(x1, y1), Offset(x2, y2), strokeWidth = 1.6f, cap = StrokeCap.Round)

private fun DrawScope.outline(color: Color, x: Float, y: Float, width: Float, height: Float) =
    drawRect(color, Offset(x, y), Size(width, height), style = Stroke(1.6f))

private fun DrawScope.poly(color: Color, vararg points: Float) {
    val path = Path().apply {
        moveTo(points[0], points[1])
        for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
    }
    drawPath(path, color, style = Stroke(1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
