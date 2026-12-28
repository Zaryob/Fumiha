package io.github.zaryob.fumiha.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.engine.DatedPlanner
import io.github.zaryob.fumiha.engine.datedTemplate
import io.github.zaryob.fumiha.engine.isCustomTemplateId
import io.github.zaryob.fumiha.engine.normalizePaperTemplateId
import io.github.zaryob.fumiha.core.ui.resources.Res
import io.github.zaryob.fumiha.core.ui.resources.paper_words_academic
import io.github.zaryob.fumiha.core.ui.resources.paper_words_five_w
import io.github.zaryob.fumiha.core.ui.resources.paper_words_notes
import io.github.zaryob.fumiha.core.ui.resources.paper_words_todo
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

private const val LOGICAL_WIDTH = 1000f
private const val LOGICAL_HEIGHT = 1333f

/** The tones the rules of a paper are drawn in, for a paper of this colour. */
private open class PaperRules(surfaceColor: Color) {
    private val dark = isDarkPaper(surfaceColor)
    val COLOR_FINE = paperRule(Color(0x291E1D1B), dark)
    val COLOR_SHADE = paperRule(Color(0x141E1D1B), dark)
    val COLOR_SUBTLE = paperRule(Color(0x0C1E1D1B), dark)
    val COLOR_BAND_FILL = paperRule(Color(0x591E1D1B), dark)
    val COLOR_SECONDARY = paperRule(Color(0x4D1E1D1B), dark)
    val COLOR_DOT = paperRule(Color(0x661E1D1B), dark)
    val COLOR_PRIMARY = paperRule(Color(0x801E1D1B), dark)
    val COLOR_ACCENT = paperRule(Color(0xA69E4740), dark)
}

private const val PAGE_SHAPE_TOLERANCE = 0.01f

private val TILED_STEPS = mapOf(
    "dot" to 48f, "dot-tight" to 30f, "ruled" to 44f, "ruled-wide" to 70f, "ruled-narrow" to 43.5f,
    "grid" to 50f, "grid-small" to 30f, "vertical" to 55f, "isometric" to 40f, "hexagon" to 30f,
)

private val SQUARE_LAYOUTS = setOf("mm-paper", "char-grid", "semi-log", "log-log")

private const val TAN_30 = 0.57735026f
private const val SQRT_3 = 1.7320508f

private val SWOT_LABELS = arrayOf("S", "W", "O", "T")
private val SEMI_LOG_HALVES = intArrayOf(15, 25, 35, 45)
private val LOG_LOG_HALVES = intArrayOf(15, 25, 35)

/** Pre-resolved localized paper template strings and planner headers for Compose DrawScope rendering. */
internal data class CommonTemplateWords(
    val fiveW: List<String>,
    val academic: List<String>,
    val todo: String,
    val notes: String,
    val dayTitle: String = "",
    val weekTitle: String = "",
    val weekDayNames: List<String> = emptyList(),
)

@Composable
internal fun rememberCommonTemplateWords(templateId: String): CommonTemplateWords {
    val fiveW = stringArrayResource(Res.array.paper_words_five_w)
    val academic = stringArrayResource(Res.array.paper_words_academic)
    val todo = stringResource(Res.string.paper_words_todo)
    val notes = stringResource(Res.string.paper_words_notes)
    val dated = datedTemplate(templateId)
    val dayTitle = if (dated?.kind == DatedPlanner.DAY) formatDatedTemplateFullDate(dated.start) else ""
    val weekTitle = if (dated?.kind == DatedPlanner.WEEK) {
        "${formatDatedTemplateDate(dated.start)} – ${formatDatedTemplateDate(dated.start.plusDays(6))}"
    } else ""
    val weekDayNames = if (dated?.kind == DatedPlanner.WEEK) {
        (0 until 7).map { offset -> formatDatedTemplateWeekday(dated.start.plusDays(offset.toLong())) }
    } else emptyList()
    return remember(fiveW, academic, todo, notes, dayTitle, weekTitle, weekDayNames) {
        CommonTemplateWords(
            fiveW = fiveW.toList(),
            academic = academic.toList(),
            todo = todo,
            notes = notes,
            dayTitle = dayTitle,
            weekTitle = weekTitle,
            weekDayNames = weekDayNames,
        )
    }
}

/** Returns the tiled pixel spacing for tiled templates (`dot`, `grid`, `isometric`, `hexagon`, etc.), or null for layouts. */
internal fun tiledPaperGapPx(templateId: String, width: Float, tileUnitPx: Float?): Float? {
    if (width <= 0f) return null
    val resolvedId = if (isCustomTemplateId(templateId)) "dot" else normalizePaperTemplateId(templateId)
    val step = TILED_STEPS[resolvedId] ?: return null
    val unit = tileUnitPx ?: (width / LOGICAL_WIDTH)
    return max(4f, step * unit)
}

internal fun DrawScope.drawPaperTemplateCompose(
    templateId: String,
    surfaceColor: Color,
    tileUnitPx: Float?,
    words: CommonTemplateWords,
    textMeasurer: TextMeasurer,
    drawText: DrawText = ScreenText,
) {
    val width = size.width
    val height = size.height
    if (width <= 0f || height <= 0f) return

    clipRect(0f, 0f, width, height) {
        drawRect(color = surfaceColor, size = size)

        val resolvedId = if (isCustomTemplateId(templateId)) {
            "dot"
        } else {
            normalizePaperTemplateId(templateId)
        }
        if (resolvedId == "blank") return@clipRect

        val pageShaped = abs(width / height - LOGICAL_WIDTH / LOGICAL_HEIGHT) <= PAGE_SHAPE_TOLERANCE
        val sidewaysPage = abs(width / height - LOGICAL_HEIGHT / LOGICAL_WIDTH) <= PAGE_SHAPE_TOLERANCE
        val step = TILED_STEPS[resolvedId]
        when {
            pageShaped -> ComposeTemplateViewport(this, width, height, surfaceColor, words, textMeasurer, drawText).drawBuiltIn(resolvedId)
            sidewaysPage && step == null && resolvedId !in SQUARE_LAYOUTS ->
                ComposeTemplateViewport(this, width, height, surfaceColor, words, textMeasurer, drawText).drawBuiltIn(resolvedId)
            step != null -> drawTiledCompose(width, height, resolvedId, step, tileUnitPx ?: (width / LOGICAL_WIDTH), PaperRules(surfaceColor))
            else -> {
                val fit = min(width / LOGICAL_WIDTH, height / LOGICAL_HEIGHT)
                translate((width - LOGICAL_WIDTH * fit) / 2f, (height - LOGICAL_HEIGHT * fit) / 2f) {
                    ComposeTemplateViewport(
                        this,
                        LOGICAL_WIDTH * fit,
                        LOGICAL_HEIGHT * fit,
                        surfaceColor,
                        words,
                        textMeasurer,
                        drawText,
                    ).drawBuiltIn(resolvedId)
                }
            }
        }
    }
}

private fun DrawScope.drawIsometricLines(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    gap: Float,
    color: Color,
    strokeWidth: Float,
) {
    clipRect(left, top, right, bottom) {
        var x = left
        while (x <= right) {
            drawLine(color, Offset(x, top), Offset(x, bottom), strokeWidth)
            x += gap
        }
        val rise = (right - left) * TAN_30
        val step = gap * 2f * TAN_30
        var y = top - rise
        while (y <= bottom + rise) {
            drawLine(color, Offset(left, y), Offset(right, y + rise), strokeWidth)
            drawLine(color, Offset(left, y), Offset(right, y - rise), strokeWidth)
            y += step
        }
    }
}

private fun DrawScope.drawHexagons(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    side: Float,
    color: Color,
    strokeWidth: Float,
) {
    clipRect(left, top, right, bottom) {
        val rowHeight = side * SQRT_3
        val path = Path()
        var column = 0
        var cx = left + side / 2f
        while (cx - side <= right) {
            var cy = top + (if (column % 2 == 1) rowHeight / 2f else 0f)
            while (cy - rowHeight / 2f <= bottom) {
                path.moveTo(cx + side, cy)
                path.lineTo(cx + side / 2f, cy + rowHeight / 2f)
                path.lineTo(cx - side / 2f, cy + rowHeight / 2f)
                path.lineTo(cx - side, cy)
                path.lineTo(cx - side / 2f, cy - rowHeight / 2f)
                path.lineTo(cx + side / 2f, cy - rowHeight / 2f)
                path.close()
                cy += rowHeight
            }
            cx += side * 1.5f
            column++
        }
        drawPath(path, color = color, style = Stroke(width = strokeWidth))
    }
}

private fun DrawScope.drawTiledCompose(
    width: Float,
    height: Float,
    id: String,
    step: Float,
    unit: Float,
    rules: PaperRules,
) {
    val gap = max(4f, step * unit)
    val first = gap / 2f
    fun snap(value: Float) = floor(value) + 0.5f
    if (id.startsWith("dot")) {
        val radius = max(1.1f, (if (id == "dot") 2.2f else 1.8f) * unit)
        var y = first
        while (y < height) {
            var x = first
            while (x < width) {
                drawCircle(rules.COLOR_DOT, radius, Offset(snap(x), snap(y)))
                x += gap
            }
            y += gap
        }
        return
    }
    val lineStroke = max(1f, 1.4f * unit)
    if (id == "isometric") {
        drawIsometricLines(0f, 0f, width, height, gap, rules.COLOR_SECONDARY, lineStroke)
        return
    }
    if (id == "hexagon") {
        drawHexagons(0f, 0f, width, height, gap, rules.COLOR_SECONDARY, lineStroke)
        return
    }
    if (id != "vertical") {
        var y = first
        while (y < height) {
            drawLine(rules.COLOR_SECONDARY, Offset(0f, snap(y)), Offset(width, snap(y)), lineStroke)
            y += gap
        }
    }
    if (id == "vertical" || id.startsWith("grid")) {
        var x = first
        while (x < width) {
            drawLine(rules.COLOR_SECONDARY, Offset(snap(x), 0f), Offset(snap(x), height), lineStroke)
            x += gap
        }
    }
    if (id == "ruled") {
        val marginStroke = max(1.1f, 1.8f * unit)
        val margin = snap(min(138f * unit, width))
        drawLine(rules.COLOR_ACCENT, Offset(margin, 0f), Offset(margin, height), marginStroke)
    }
}

private class ComposeTemplateViewport(
    private val scope: DrawScope,
    private val width: Float,
    private val height: Float,
    private val surfaceColor: Color,
    private val words: CommonTemplateWords,
    private val textMeasurer: TextMeasurer,
    private val drawText: DrawText,
) : PaperRules(surfaceColor) {
    val sx: Float = width / LOGICAL_WIDTH
    val sy: Float = height / LOGICAL_HEIGHT
    val scale: Float = min(sx, sy)

    val secondaryStroke: Float = max(1f, 1.4f * scale)
    val primaryStroke: Float = max(1.2f, 2.2f * scale)
    val boldStroke: Float = max(1.5f, 2.8f * scale)
    val accentStroke: Float = max(1.1f, 1.8f * scale)
    val dotRadius: Float = max(1.1f, 2.2f * scale)

    fun x(lx: Float): Float = lx * sx
    fun y(ly: Float): Float = ly * sy

    fun snapX(lx: Float): Float = (floor(lx * sx) + 0.5f).coerceIn(0.5f, max(0.5f, width - 0.5f))
    fun snapY(ly: Float): Float = (floor(ly * sy) + 0.5f).coerceIn(0.5f, max(0.5f, height - 0.5f))

    fun hLine(lx1: Float, lx2: Float, ly: Float, color: Color = COLOR_SECONDARY, strokeWidth: Float = secondaryStroke) {
        val py = snapY(ly)
        scope.drawLine(color, Offset(x(lx1), py), Offset(x(lx2), py), strokeWidth)
    }

    fun vLine(lx: Float, ly1: Float, ly2: Float, color: Color = COLOR_SECONDARY, strokeWidth: Float = secondaryStroke) {
        val px = snapX(lx)
        scope.drawLine(color, Offset(px, y(ly1)), Offset(px, y(ly2)), strokeWidth)
    }

    fun box(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        color: Color = COLOR_PRIMARY,
        strokeWidth: Float = primaryStroke,
    ) {
        val l = snapX(left)
        val t = snapY(top)
        val r = snapX(right)
        val b = snapY(bottom)
        scope.drawRect(
            color = color,
            topLeft = Offset(l, t),
            size = Size((r - l).coerceAtLeast(0f), (b - t).coerceAtLeast(0f)),
            style = Stroke(width = strokeWidth),
        )
    }

    fun fillBox(left: Float, top: Float, right: Float, bottom: Float, color: Color = COLOR_SHADE) {
        val l = x(left)
        val t = y(top)
        val r = x(right)
        val b = y(bottom)
        scope.drawRect(
            color = color,
            topLeft = Offset(l, t),
            size = Size((r - l).coerceAtLeast(0f), (b - t).coerceAtLeast(0f)),
            style = Fill,
        )
    }

    fun drawLabel(text: String, lx: Float, ly: Float, logicalSize: Float, color: Color = COLOR_PRIMARY) {
        if (text.isEmpty()) return
        val pxSize = logicalSize * scale
        if (pxSize < 2.5f) return
        val style = TextStyle(
            color = color,
            fontSize = with(scope) { pxSize.toSp() },
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
        )
        val measured = textMeasurer.measure(text, style = style, maxLines = 1)
        scope.drawText(measured, Offset(x(lx), y(ly) - measured.firstBaseline))
    }

    fun drawBuiltIn(id: String) {
        when (id) {
            "dot" -> drawDots(step = 48f, startX = 68f, endX = 932f, startY = 66.5f, endY = 1266.5f, radius = dotRadius)
            "dot-tight" -> drawDots(
                step = 30f, startX = 50f, endX = 950f, startY = 66.5f, endY = 1266.5f,
                radius = max(1.1f, 1.8f * scale),
            )
            "ruled" -> drawRuled()
            "ruled-wide" -> drawRuledWide()
            "ruled-narrow" -> drawRuledNarrow()
            "grid" -> drawSquareGrid(step = 50f, cols = 18, rows = 24)
            "grid-small" -> drawSquareGrid(step = 30f, cols = 30, rows = 40)
            "isometric" -> scope.drawIsometricLines(x(48f), y(60f), x(952f), y(1273f), 40f * scale, COLOR_SECONDARY, secondaryStroke)
            "hexagon" -> scope.drawHexagons(x(48f), y(60f), x(952f), y(1273f), 30f * scale, COLOR_SECONDARY, secondaryStroke)
            "vertical" -> drawVertical()
            "cornell" -> drawCornell()
            "planner" -> drawPlanner()
            "schedule" -> drawSchedule()
            "todo" -> drawTodo()
            "mckinsey" -> drawMcKinsey()
            "swot" -> drawSwot()
            "five-w" -> drawFiveW()
            "english-4line" -> drawEnglishFourLine()
            "char-grid" -> drawCharGrid()
            "music-staff" -> drawMusicStaff()
            "funnel" -> drawFunnel()
            "pyramid" -> drawPyramid()
            "mm-paper" -> drawMillimeterPaper()
            "semi-log" -> drawSemiLog()
            "log-log" -> drawLogLog()
            "storyboard-4" -> drawStoryboardFour()
            "cover-minimal" -> drawCoverMinimal()
            "cover-band" -> drawCoverBand()
            "cover-spiral" -> drawCoverSpiral()
            "cover-geometric" -> drawCoverGeometric()
            "cover-academic" -> drawCoverAcademic()
            else -> datedTemplate(id)?.let { dated ->
                when (dated.kind) {
                    DatedPlanner.DAY -> drawDay()
                    DatedPlanner.WEEK -> drawWeek(dated.start)
                }
            } ?: drawDots(step = 48f, startX = 68f, endX = 932f, startY = 66.5f, endY = 1266.5f, radius = dotRadius)
        }
    }

    private fun drawDots(step: Float, startX: Float, endX: Float, startY: Float, endY: Float, radius: Float) {
        var ly = startY
        while (ly <= endY + 0.5f) {
            val py = snapY(ly)
            var lx = startX
            while (lx <= endX + 0.5f) {
                scope.drawCircle(COLOR_DOT, radius, Offset(snapX(lx), py))
                lx += step
            }
            ly += step
        }
    }

    private fun drawRuled() {
        var ly = 116f
        while (ly <= 1260f) {
            hLine(48f, 952f, ly)
            ly += 44f
        }
        vLine(138f, 48f, 1285f, COLOR_ACCENT, accentStroke)
    }

    private fun drawRuledWide() {
        hLine(56f, 944f, 110f, COLOR_ACCENT, accentStroke)
        hLine(56f, 944f, 118f, COLOR_ACCENT, accentStroke)
        val rowHeight = (1238f - 118f) / 16f
        for (i in 1 until 16) hLine(56f, 944f, 118f + i * rowHeight)
        hLine(56f, 944f, 1238f, COLOR_ACCENT, accentStroke)
        hLine(56f, 944f, 1246f, COLOR_ACCENT, accentStroke)
    }

    private fun drawRuledNarrow() {
        hLine(700f, 944f, 78f)
        hLine(56f, 944f, 104f, COLOR_PRIMARY, primaryStroke)
        hLine(56f, 944f, 111f, COLOR_PRIMARY, secondaryStroke)
        val rowHeight = (1255f - 111f) / 26f
        for (i in 1 until 26) hLine(56f, 944f, 111f + i * rowHeight)
        hLine(56f, 944f, 1255f, COLOR_PRIMARY, primaryStroke)
    }

    private fun drawSquareGrid(step: Float, cols: Int, rows: Int) {
        val left = (LOGICAL_WIDTH - cols * step) / 2f
        val right = left + cols * step
        val top = (LOGICAL_HEIGHT - rows * step) / 2f
        val bottom = top + rows * step
        for (c in 0..cols) vLine(left + c * step, top, bottom)
        for (r in 0..rows) hLine(left, right, top + r * step)
    }

    private fun drawVertical() {
        val cols = 16
        val left = 60f
        val right = 940f
        val top = 86f
        val bottom = 1247f
        val step = (right - left) / cols
        for (c in 1 until cols) vLine(left + c * step, top, bottom)
        box(left, top, right, bottom, COLOR_PRIMARY, primaryStroke)
    }

    private fun drawCornell() {
        box(52f, 60f, 948f, 1273f, COLOR_PRIMARY, primaryStroke)
        hLine(52f, 948f, 156f, COLOR_PRIMARY, primaryStroke)
        hLine(52f, 948f, 1040f, COLOR_PRIMARY, primaryStroke)
        vLine(296f, 156f, 1040f, COLOR_ACCENT, accentStroke)
        var ly = 202f
        while (ly <= 1002f) {
            hLine(296f, 948f, ly)
            ly += 44f
        }
    }

    private fun drawPlanner() {
        fillBox(52f, 60f, 948f, 134f, COLOR_SHADE)
        fillBox(52f, 134f, 268f, 1273f, COLOR_SUBTLE)
        box(52f, 60f, 948f, 1273f, COLOR_PRIMARY, primaryStroke)
        hLine(52f, 948f, 134f, COLOR_PRIMARY, primaryStroke)
        vLine(700f, 60f, 134f, COLOR_PRIMARY, primaryStroke)
        vLine(268f, 134f, 1273f, COLOR_PRIMARY, primaryStroke)
        val sections = 7
        val blockH = (1273f - 134f) / sections
        for (i in 0 until sections) {
            val blockTop = 134f + i * blockH
            if (i > 0) hLine(52f, 948f, blockTop, COLOR_PRIMARY, primaryStroke)
            hLine(268f, 948f, blockTop + blockH / 3f)
            hLine(268f, 948f, blockTop + (2f * blockH) / 3f)
        }
    }

    private fun drawSchedule() {
        fillBox(52f, 126f, 948f, 180f, COLOR_SHADE)
        fillBox(52f, 180f, 182f, 1273f, COLOR_SUBTLE)
        val cols = 5
        val colW = (948f - 182f) / cols
        for (c in 1 until cols) vLine(182f + c * colW, 126f, 1273f)
        val rows = 16
        val rowH = (1273f - 180f) / rows
        for (r in 1 until rows) hLine(52f, 948f, 180f + r * rowH)
        box(52f, 60f, 948f, 1273f, COLOR_PRIMARY, primaryStroke)
        hLine(52f, 948f, 126f, COLOR_PRIMARY, primaryStroke)
        hLine(52f, 948f, 180f, COLOR_PRIMARY, primaryStroke)
        vLine(182f, 126f, 1273f, COLOR_ACCENT, accentStroke)
    }

    private fun drawTodo() {
        hLine(56f, 944f, 122f, COLOR_PRIMARY, primaryStroke)
        hLine(56f, 944f, 130f, COLOR_ACCENT, accentStroke)
        vLine(820f, 152f, 1234f, COLOR_FINE, 1f)
        for (i in 0 until 18) {
            val rowY = 192f + i * 60f
            box(66f, rowY - 30f, 94f, rowY - 2f, COLOR_PRIMARY, primaryStroke)
            hLine(118f, 944f, rowY)
        }
    }

    private fun drawMcKinsey() {
        fillBox(52f, 60f, 64f, 236f, COLOR_ACCENT)
        hLine(84f, 924f, 132f)
        hLine(84f, 924f, 188f)
        box(52f, 60f, 948f, 236f, COLOR_PRIMARY, primaryStroke)
        val colStarts = floatArrayOf(52f, 358f, 664f)
        val colWidth = 284f
        for (cL in colStarts) {
            val cR = cL + colWidth
            fillBox(cL, 266f, cR, 334f, COLOR_SHADE)
            var ly = 392f
            while (ly <= 1228f) {
                hLine(cL + 16f, cR - 16f, ly)
                ly += 52f
            }
            box(cL, 266f, cR, 1273f, COLOR_PRIMARY, primaryStroke)
            hLine(cL, cR, 334f, COLOR_PRIMARY, primaryStroke)
        }
    }

    private fun drawSwot() {
        hLine(52f, 948f, 104f, COLOR_PRIMARY, primaryStroke)
        val qLefts = floatArrayOf(52f, 510f, 52f, 510f)
        val qRights = floatArrayOf(490f, 948f, 490f, 948f)
        val qTops = floatArrayOf(132f, 132f, 712f, 712f)
        val qBottoms = floatArrayOf(692f, 692f, 1273f, 1273f)
        for (i in 0 until 4) {
            val l = qLefts[i]
            val r = qRights[i]
            val t = qTops[i]
            val b = qBottoms[i]
            fillBox(l, t, r, t + 58f, COLOR_SHADE)
            var ly = t + 114f
            while (ly <= b - 34f) {
                hLine(l + 18f, r - 18f, ly)
                ly += 52f
            }
            box(l, t, r, b, COLOR_PRIMARY, primaryStroke)
            hLine(l, r, t + 58f, COLOR_PRIMARY, primaryStroke)
            drawLabel(SWOT_LABELS[i], l + 20f, t + 42f, 34f, if (i % 2 == 1) COLOR_ACCENT else COLOR_PRIMARY)
        }
    }

    private fun drawFiveW() {
        fillBox(52f, 56f, 948f, 126f, COLOR_SHADE)
        box(52f, 56f, 948f, 126f, COLOR_PRIMARY, primaryStroke)
        val colL = floatArrayOf(52f, 510f)
        val colR = floatArrayOf(490f, 948f)
        val rowT = floatArrayOf(150f, 531f, 912f)
        val boxH = 361f
        var idx = 0
        for (row in 0 until 3) {
            for (col in 0 until 2) {
                val l = colL[col]
                val r = colR[col]
                val t = rowT[row]
                val b = t + boxH
                fillBox(l, t, r, t + 50f, COLOR_SHADE)
                fillBox(l, t, l + 10f, t + 50f, COLOR_ACCENT)
                var ly = t + 104f
                while (ly <= b - 32f) {
                    hLine(l + 18f, r - 18f, ly)
                    ly += 50f
                }
                box(l, t, r, b, COLOR_PRIMARY, primaryStroke)
                hLine(l, r, t + 50f, COLOR_PRIMARY, primaryStroke)
                drawLabel(words.fiveW.getOrElse(idx) { "" }, l + 24f, t + 35f, 24f)
                idx++
            }
        }
    }

    private fun drawEnglishFourLine() {
        val dash = max(2f, 5f * scale)
        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash), 0f)
        for (i in 0 until 9) {
            val y0 = 96f + i * 132f
            hLine(56f, 944f, y0)
            val pyMid = snapY(y0 + 26f)
            scope.drawLine(
                color = COLOR_SECONDARY,
                start = Offset(x(56f), pyMid),
                end = Offset(x(944f), pyMid),
                strokeWidth = secondaryStroke,
                pathEffect = dashEffect,
            )
            hLine(56f, 944f, y0 + 52f, COLOR_ACCENT, accentStroke)
            hLine(56f, 944f, y0 + 78f)
        }
    }

    private fun drawCharGrid() {
        val cols = 8
        val rows = 11
        val cell = 108f
        val left = (LOGICAL_WIDTH - cols * cell) / 2f
        val top = (LOGICAL_HEIGHT - rows * cell) / 2f
        val right = left + cols * cell
        val bottom = top + rows * cell

        val crossDash = if (scale >= 0.22f) max(2f, 4f * scale) else 0f
        val crossEffect = if (crossDash > 0f) PathEffect.dashPathEffect(floatArrayOf(crossDash, crossDash), 0f) else null
        val crossStroke = max(1f, 1.0f * scale)
        for (r in 0 until rows) {
            val cy0 = top + r * cell
            val cy1 = cy0 + cell
            val midY = cy0 + cell / 2f
            for (c in 0 until cols) {
                val cx0 = left + c * cell
                val cx1 = cx0 + cell
                val midX = cx0 + cell / 2f
                scope.drawLine(COLOR_FINE, Offset(x(cx0), snapY(midY)), Offset(x(cx1), snapY(midY)), crossStroke, pathEffect = crossEffect)
                scope.drawLine(COLOR_FINE, Offset(snapX(midX), y(cy0)), Offset(snapX(midX), y(cy1)), crossStroke, pathEffect = crossEffect)
                if (scale >= 0.22f) {
                    scope.drawLine(COLOR_FINE, Offset(x(cx0), y(cy0)), Offset(x(cx1), y(cy1)), crossStroke, pathEffect = crossEffect)
                    scope.drawLine(COLOR_FINE, Offset(x(cx1), y(cy0)), Offset(x(cx0), y(cy1)), crossStroke, pathEffect = crossEffect)
                }
            }
        }
        for (c in 0..cols) vLine(left + c * cell, top, bottom, COLOR_PRIMARY, primaryStroke)
        for (r in 0..rows) hLine(left, right, top + r * cell, COLOR_PRIMARY, primaryStroke)
    }

    private fun drawMusicStaff() {
        hLine(330f, 670f, 84f, COLOR_PRIMARY, primaryStroke)
        hLine(410f, 590f, 108f)
        val staffStroke = max(1f, 1.5f * scale)
        for (i in 0 until 9) {
            val y0 = 152f + i * 124f
            for (line in 0 until 5) hLine(64f, 936f, y0 + line * 14f, COLOR_PRIMARY, staffStroke)
            vLine(64f, y0, y0 + 56f, COLOR_PRIMARY, primaryStroke)
            vLine(72f, y0, y0 + 56f)
            vLine(936f, y0, y0 + 56f, COLOR_PRIMARY, primaryStroke)
        }
    }

    private fun drawFunnel() {
        hLine(60f, 940f, 96f, COLOR_PRIMARY, primaryStroke)
        val topY = 170f
        val neckY = 1010f
        val spoutBottom = 1170f
        val topHalf = 410f
        val neckHalf = 120f
        fun halfWidthAt(ly: Float): Float {
            val t = ((ly - topY) / (neckY - topY)).coerceIn(0f, 1f)
            return topHalf + (neckHalf - topHalf) * t
        }
        val h1 = halfWidthAt(380f)
        val shade = Path().apply {
            moveTo(x(500f - topHalf), y(topY))
            lineTo(x(500f + topHalf), y(topY))
            lineTo(x(500f + h1), y(380f))
            lineTo(x(500f - h1), y(380f))
            close()
        }
        scope.drawPath(shade, COLOR_SHADE, style = Fill)

        val stages = floatArrayOf(170f, 380f, 590f, 800f, 1010f)
        for (i in 0 until 4) {
            val sy0 = stages[i]
            val sy1 = stages[i + 1]
            for (lineIdx in 1..2) {
                val ly = sy0 + (sy1 - sy0) * (lineIdx / 3f)
                val hw = halfWidthAt(ly) - 24f
                if (hw > 30f) hLine(500f - hw, 500f + hw, ly)
            }
            if (i > 0) {
                val hw = halfWidthAt(sy0)
                hLine(500f - hw, 500f + hw, sy0, COLOR_PRIMARY, primaryStroke)
            }
        }
        hLine(500f - neckHalf, 500f + neckHalf, neckY, COLOR_PRIMARY, primaryStroke)

        val outline = Path().apply {
            moveTo(x(500f - topHalf), y(topY))
            lineTo(x(500f + topHalf), y(topY))
            lineTo(x(500f + neckHalf), y(neckY))
            lineTo(x(500f + 100f), y(spoutBottom))
            lineTo(x(500f - 100f), y(spoutBottom))
            lineTo(x(500f - neckHalf), y(neckY))
            close()
        }
        scope.drawPath(outline, COLOR_PRIMARY, style = Stroke(width = boldStroke))
        hLine(500f - topHalf, 500f + topHalf, topY, COLOR_ACCENT, accentStroke)
    }

    private fun drawPyramid() {
        hLine(60f, 940f, 96f, COLOR_PRIMARY, primaryStroke)
        val apexY = 175f
        val baseY = 1185f
        val baseHalf = 420f
        fun halfWidthAt(ly: Float): Float = baseHalf * ((ly - apexY) / (baseY - apexY)).coerceIn(0f, 1f)

        val tier1Y = apexY + (baseY - apexY) * 0.2f
        val hw1 = halfWidthAt(tier1Y)
        val topTri = Path().apply {
            moveTo(x(500f), y(apexY))
            lineTo(x(500f + hw1), y(tier1Y))
            lineTo(x(500f - hw1), y(tier1Y))
            close()
        }
        scope.drawPath(topTri, COLOR_SHADE, style = Fill)

        val tiers = 5
        val tierH = (baseY - apexY) / tiers
        for (i in 1 until tiers) {
            val ty = apexY + i * tierH
            val hw = halfWidthAt(ty)
            hLine(500f - hw, 500f + hw, ty, COLOR_PRIMARY, primaryStroke)
            val midY = ty + tierH * 0.55f
            val midHw = halfWidthAt(midY) - 28f
            if (midHw > 40f) hLine(500f - midHw, 500f + midHw, midY)
        }
        val outline = Path().apply {
            moveTo(x(500f), y(apexY))
            lineTo(x(500f + baseHalf), y(baseY))
            lineTo(x(500f - baseHalf), y(baseY))
            close()
        }
        scope.drawPath(outline, COLOR_PRIMARY, style = Stroke(width = boldStroke))
    }

    private fun drawMillimeterPaper() {
        val left = 50f
        val right = 950f
        val top = 66.5f
        val bottom = 1266.5f
        if (10f * sx >= 3f) {
            for (i in 1 until 90) if (i % 5 != 0) vLine(left + i * 10f, top, bottom, COLOR_FINE, 1f)
            for (j in 1 until 120) if (j % 5 != 0) hLine(left, right, top + j * 10f, COLOR_FINE, 1f)
        } else {
            for (i in 1 until 36) if (i % 2 != 0) vLine(left + i * 25f, top, bottom, COLOR_FINE, 1f)
            for (j in 1 until 48) if (j % 2 != 0) hLine(left, right, top + j * 25f, COLOR_FINE, 1f)
        }
        for (i in 1 until 18) if (i % 2 != 0) vLine(left + i * 50f, top, bottom)
        for (j in 1 until 24) if (j % 2 != 0) hLine(left, right, top + j * 50f)
        for (i in 1 until 9) vLine(left + i * 100f, top, bottom, COLOR_PRIMARY, primaryStroke)
        for (j in 1 until 12) hLine(left, right, top + j * 100f, COLOR_PRIMARY, primaryStroke)
        box(left, top, right, bottom, COLOR_ACCENT, accentStroke)
    }

    private fun drawSemiLog() {
        val left = 60f
        val right = 940f
        val top = 66.5f
        val bottom = 1266.5f
        for (i in 1 until 20) {
            val lx = left + i * 44f
            if (i % 4 == 0) vLine(lx, top, bottom, COLOR_PRIMARY, primaryStroke) else vLine(lx, top, bottom)
        }
        val decades = 3
        val decadeH = (bottom - top) / decades
        val showHalves = decadeH * sy >= 140f
        for (d in 0 until decades) {
            val yBase = bottom - d * decadeH
            if (showHalves) {
                for (half in SEMI_LOG_HALVES) {
                    val pos = log10(half / 10.0).toFloat()
                    hLine(left, right, yBase - pos * decadeH, COLOR_FINE, 1f)
                }
            }
            for (k in 2..9) {
                val pos = log10(k.toDouble()).toFloat()
                hLine(left, right, yBase - pos * decadeH)
            }
            if (d > 0) hLine(left, right, yBase, COLOR_PRIMARY, primaryStroke)
        }
        box(left, top, right, bottom, COLOR_PRIMARY, primaryStroke)
        vLine(left, top, bottom, COLOR_ACCENT, accentStroke)
    }

    private fun drawLogLog() {
        val left = 60f
        val right = 940f
        val top = 66.5f
        val bottom = 1266.5f
        val xDecades = 3
        val decadeW = (right - left) / xDecades
        val showXHalves = decadeW * sx >= 120f
        for (d in 0 until xDecades) {
            val xBase = left + d * decadeW
            if (showXHalves) {
                for (half in LOG_LOG_HALVES) {
                    val pos = log10(half / 10.0).toFloat()
                    vLine(xBase + pos * decadeW, top, bottom, COLOR_FINE, 1f)
                }
            }
            for (k in 2..9) {
                val pos = log10(k.toDouble()).toFloat()
                vLine(xBase + pos * decadeW, top, bottom)
            }
            if (d > 0) vLine(xBase, top, bottom, COLOR_PRIMARY, primaryStroke)
        }
        val yDecades = 4
        val decadeH = (bottom - top) / yDecades
        val showYHalves = decadeH * sy >= 120f
        for (d in 0 until yDecades) {
            val yBase = bottom - d * decadeH
            if (showYHalves) {
                for (half in LOG_LOG_HALVES) {
                    val pos = log10(half / 10.0).toFloat()
                    hLine(left, right, yBase - pos * decadeH, COLOR_FINE, 1f)
                }
            }
            for (k in 2..9) {
                val pos = log10(k.toDouble()).toFloat()
                hLine(left, right, yBase - pos * decadeH)
            }
            if (d > 0) hLine(left, right, yBase, COLOR_PRIMARY, primaryStroke)
        }
        box(left, top, right, bottom, COLOR_PRIMARY, primaryStroke)
        vLine(left, top, bottom, COLOR_ACCENT, accentStroke)
        hLine(left, right, bottom, COLOR_ACCENT, accentStroke)
    }

    private fun drawStoryboardFour() {
        hLine(60f, 940f, 88f)
        val pLefts = floatArrayOf(60f, 520f)
        val pRights = floatArrayOf(480f, 940f)
        val pTops = floatArrayOf(120f, 716f)
        val panelH = 548f
        for (r in 0 until 2) {
            for (c in 0 until 2) {
                val l = pLefts[c]
                val right = pRights[c]
                val t = pTops[r]
                val b = t + panelH
                box(l, t, right, t + 426f, COLOR_PRIMARY, boldStroke)
                box(l, t + 442f, right, b, COLOR_SECONDARY, secondaryStroke)
                hLine(l + 16f, right - 16f, t + 495f, COLOR_FINE, 1f)
            }
        }
    }

    private fun drawCoverMinimal() {
        box(60f, 64f, 940f, 1269f, COLOR_PRIMARY, boldStroke)
        box(82f, 86f, 918f, 1247f, COLOR_SECONDARY, secondaryStroke)
        box(82f, 86f, 108f, 112f, COLOR_PRIMARY, secondaryStroke)
        box(892f, 86f, 918f, 112f, COLOR_PRIMARY, secondaryStroke)
        box(82f, 1221f, 108f, 1247f, COLOR_PRIMARY, secondaryStroke)
        box(892f, 1221f, 918f, 1247f, COLOR_PRIMARY, secondaryStroke)

        fillBox(164f, 300f, 836f, 560f, COLOR_SHADE)
        box(164f, 300f, 836f, 560f, COLOR_PRIMARY, primaryStroke)
        box(180f, 316f, 820f, 544f, COLOR_SECONDARY, secondaryStroke)
        hLine(240f, 760f, 405f)
        hLine(330f, 670f, 470f, COLOR_ACCENT, accentStroke)
        scope.drawCircle(COLOR_ACCENT, max(1.8f, 6f * scale), Offset(x(500f), y(470f)))
        hLine(420f, 580f, 1140f, COLOR_ACCENT, accentStroke)
    }

    private fun drawCoverBand() {
        val radius = 26f * scale
        fillBox(44f, 44f, 122f, 1289f, COLOR_SHADE)
        vLine(122f, 44f, 1289f, COLOR_PRIMARY, primaryStroke)
        vLine(132f, 44f, 1289f)

        fillBox(784f, 44f, 844f, 1289f, COLOR_BAND_FILL)
        vLine(784f, 44f, 1289f, COLOR_PRIMARY, primaryStroke)
        vLine(844f, 44f, 1289f, COLOR_PRIMARY, primaryStroke)
        vLine(814f, 44f, 1289f, COLOR_ACCENT, accentStroke)

        val cardRadius = 10f * scale
        val cl = x(190f)
        val ct = y(310f)
        val cr = x(710f)
        val cb = y(530f)
        val cardSize = Size((cr - cl).coerceAtLeast(0f), (cb - ct).coerceAtLeast(0f))
        scope.drawRoundRect(surfaceColor, Offset(cl, ct), cardSize, CornerRadius(cardRadius, cardRadius), style = Fill)
        scope.drawRoundRect(COLOR_PRIMARY, Offset(cl, ct), cardSize, CornerRadius(cardRadius, cardRadius), style = Stroke(primaryStroke))
        hLine(226f, 674f, 344f, COLOR_ACCENT, accentStroke)
        hLine(226f, 674f, 412f)
        hLine(226f, 674f, 474f)

        val ol = snapX(44f)
        val ot = snapY(44f)
        val or = snapX(956f)
        val ob = snapY(1289f)
        scope.drawRoundRect(
            color = COLOR_PRIMARY,
            topLeft = Offset(ol, ot),
            size = Size((or - ol).coerceAtLeast(0f), (ob - ot).coerceAtLeast(0f)),
            cornerRadius = CornerRadius(radius, radius),
            style = Stroke(boldStroke),
        )
    }

    private fun drawCoverSpiral() {
        fillBox(56f, 112f, 944f, 196f, COLOR_SHADE)
        box(56f, 112f, 944f, 1277f, COLOR_PRIMARY, boldStroke)
        hLine(56f, 944f, 196f, COLOR_PRIMARY, primaryStroke)

        val rings = 13
        val startX = 112f
        val step = (888f - startX) / (rings - 1)
        val holeRadius = max(1.4f, 7.5f * scale)
        val wireStroke = max(1.2f, 2.4f * scale)
        for (i in 0 until rings) {
            val rx = startX + i * step
            scope.drawCircle(COLOR_PRIMARY, holeRadius, Offset(x(rx), y(154f)))
            vLine(rx - 5f, 54f, 154f, COLOR_PRIMARY, wireStroke)
            vLine(rx + 5f, 54f, 154f, COLOR_PRIMARY, wireStroke)
            hLine(rx - 5f, rx + 5f, 54f, COLOR_PRIMARY, wireStroke)
        }
        box(160f, 380f, 840f, 620f, COLOR_PRIMARY, primaryStroke)
        hLine(210f, 790f, 462f)
        hLine(210f, 790f, 532f)
        hLine(340f, 660f, 582f, COLOR_ACCENT, accentStroke)
    }

    private fun drawCoverGeometric() {
        fillBox(500f, 56f, 944f, 438f, COLOR_SHADE)
        vLine(500f, 56f, 820f)
        hLine(56f, 944f, 438f)

        val cx = x(500f)
        val cy = y(438f)
        val outerR = 230f * scale
        val innerR = 125f * scale
        scope.drawArc(
            color = COLOR_SHADE,
            startAngle = 90f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(cx - outerR, cy - outerR),
            size = Size(outerR * 2f, outerR * 2f),
        )
        scope.drawCircle(COLOR_PRIMARY, outerR, Offset(cx, cy), style = Stroke(primaryStroke))
        scope.drawCircle(COLOR_ACCENT, innerR, Offset(cx, cy), style = Stroke(accentStroke))
        scope.drawLine(COLOR_PRIMARY, Offset(x(56f), y(820f)), Offset(cx, cy), primaryStroke)

        hLine(56f, 944f, 820f, COLOR_PRIMARY, boldStroke)
        hLine(56f, 944f, 832f, COLOR_ACCENT, accentStroke)
        hLine(120f, 880f, 955f, COLOR_PRIMARY, primaryStroke)
        hLine(120f, 880f, 1045f)
        hLine(120f, 620f, 1135f)
        box(56f, 56f, 944f, 1277f, COLOR_PRIMARY, boldStroke)
    }

    private fun drawCoverAcademic() {
        box(56f, 56f, 944f, 1277f, COLOR_PRIMARY, boldStroke)
        box(74f, 74f, 926f, 1259f, COLOR_SECONDARY, secondaryStroke)

        fillBox(124f, 146f, 876f, 256f, COLOR_SHADE)
        box(124f, 146f, 876f, 256f, COLOR_PRIMARY, primaryStroke)
        hLine(124f, 876f, 158f, COLOR_ACCENT, accentStroke)

        fillBox(124f, 330f, 316f, 730f, COLOR_SHADE)
        box(124f, 330f, 876f, 730f, COLOR_PRIMARY, primaryStroke)
        vLine(316f, 330f, 730f, COLOR_PRIMARY, primaryStroke)
        for (i in 0 until 4) {
            val rowTop = 330f + i * 100f
            if (i > 0) hLine(124f, 876f, rowTop, COLOR_PRIMARY, primaryStroke)
            drawLabel(words.academic.getOrElse(i) { "" }, 148f, rowTop + 60f, 24f)
        }

        box(124f, 810f, 876f, 1175f, COLOR_SECONDARY, secondaryStroke)
        var ly = 875f
        while (ly <= 1125f) {
            hLine(156f, 844f, ly)
            ly += 60f
        }
    }

    private fun drawDay() {
        fillBox(52f, 60f, 948f, 150f, COLOR_SHADE)
        box(52f, 60f, 948f, 150f, COLOR_PRIMARY, primaryStroke)
        drawLabel(words.dayTitle, 80f, 118f, 34f)

        val top = 180f
        val bottom = 1273f
        val hours = 7..22
        val rowH = (bottom - top) / hours.count()
        box(52f, top, 600f, bottom, COLOR_PRIMARY, primaryStroke)
        vLine(140f, top, bottom, COLOR_ACCENT, accentStroke)
        hours.forEachIndexed { i, hour ->
            val rowTop = top + i * rowH
            if (i > 0) hLine(52f, 600f, rowTop)
            hLine(140f, 600f, rowTop + rowH / 2f, COLOR_FINE, 1f)
            drawLabel(hour.toString().padStart(2, '0'), 70f, rowTop + 34f, 24f, COLOR_SECONDARY)
        }

        box(630f, top, 948f, bottom, COLOR_PRIMARY, primaryStroke)
        drawLabel(words.todo, 652f, top + 44f, 24f)
        for (i in 0 until 10) {
            val rowY = top + 110f + i * 54f
            box(652f, rowY - 28f, 678f, rowY - 2f, COLOR_PRIMARY, secondaryStroke)
            hLine(694f, 926f, rowY)
        }
        val notesTop = top + 110f + 10 * 54f + 20f
        hLine(630f, 948f, notesTop, COLOR_PRIMARY, primaryStroke)
        drawLabel(words.notes, 652f, notesTop + 44f, 24f)
        var ly = notesTop + 104f
        while (ly <= bottom - 30f) {
            hLine(652f, 926f, ly)
            ly += 50f
        }
    }

    private fun drawWeek(start: io.github.zaryob.fumiha.engine.CalendarDate) {
        fillBox(52f, 60f, 948f, 150f, COLOR_SHADE)
        box(52f, 60f, 948f, 150f, COLOR_PRIMARY, primaryStroke)
        drawLabel(words.weekTitle, 80f, 118f, 34f)

        val top = 170f
        val bottom = 1273f
        val blockH = (bottom - top) / 7f
        for (i in 0 until 7) {
            val day = start.plusDays(i.toLong())
            val blockTop = top + i * blockH
            val isoDow = day.dayOfWeekIso()
            val weekend = isoDow == 6 || isoDow == 7
            fillBox(52f, blockTop, 250f, blockTop + blockH, if (weekend) COLOR_SHADE else COLOR_SUBTLE)
            drawLabel(
                words.weekDayNames.getOrElse(i) { "" },
                70f,
                blockTop + 40f,
                24f,
                if (weekend) COLOR_ACCENT else COLOR_PRIMARY,
            )
            drawLabel(day.day.toString(), 70f, blockTop + 104f, 52f)
            hLine(250f, 948f, blockTop + blockH / 3f)
            hLine(250f, 948f, blockTop + 2f * blockH / 3f)
            if (i > 0) hLine(52f, 948f, blockTop, COLOR_PRIMARY, primaryStroke)
        }
        box(52f, top, 948f, bottom, COLOR_PRIMARY, primaryStroke)
        vLine(250f, top, bottom, COLOR_PRIMARY, primaryStroke)
    }
}
