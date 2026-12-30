package io.github.zaryob.fumiha.reader

import androidx.compose.material3.Typography
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.DrawText
import io.github.zaryob.fumiha.core.ui.lightLook
import io.github.zaryob.fumiha.core.ui.PaperPrinter
import io.github.zaryob.fumiha.core.ui.ScreenText
import io.github.zaryob.fumiha.core.ui.drawIcon
import io.github.zaryob.fumiha.core.ui.prototypeBodyTextStyle
import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.ink.CommonSoftwareInk
import io.github.zaryob.fumiha.ink.StrokeData
import io.github.zaryob.fumiha.ink.drawVectorStrokeEntry
import io.github.zaryob.fumiha.notebook.ScrapItem
import io.github.zaryob.fumiha.notebook.ScrapPage
import io.github.zaryob.fumiha.reader.resources.Res
import io.github.zaryob.fumiha.reader.resources.scrap_page_short
import io.github.zaryob.fumiha.reader.resources.scrap_source
import io.github.zaryob.fumiha.state.inkMultipliesOntoPage
import io.github.zaryob.fumiha.state.inkStrokeOpacity
import io.github.zaryob.fumiha.state.shapeDashIntervals
import org.jetbrains.compose.resources.getString
import kotlin.math.ceil
import kotlin.math.roundToInt

/** The measures of what is placed on a notebook page, in sheet units: the page on screen and in a file share them. */
internal object ScrapMeasures {
    const val TEXT = 30f
    const val TEXT_LINE = 42f
    const val SOURCE = 22f
    // A book's name can take two lines; its lines are spaced with the card, not with the theme, so a
    // card drawn larger than a phone never lays the second line over the first.
    const val SOURCE_LINE = 31f
    const val CARD_CORNER = 14f
    const val CARD_PADDING = 18f
    const val CARD_COLUMN_GAP = 12f
    const val CARD_ROW_GAP = 10f
    const val GRIP = 26f
    const val GRIP_TOP = 6f
    const val SOURCE_PADDING = 6f
    const val SOURCE_GAP = 8f
    const val BOX_PADDING = 8f
}

/**
 * The screen a page is drawn for when it goes into a file: a phone's, its page 400 dp wide with three
 * pixels to the dp. Hairlines, the nib's thickness and the grain are measured in pixels, so the
 * file's page has them as that screen does.
 */
private const val PRINT_PIXELS_TO_UNIT = 1.2f
val NotebookPrintDensity = Density(3f)

/** A page's size in a file, in points: its narrow side as wide as an A4 sheet. */
private const val PRINT_NARROW_POINTS = 595f

fun notebookPrintPixels(page: ScrapPage) = Size(page.width * PRINT_PIXELS_TO_UNIT, page.height * PRINT_PIXELS_TO_UNIT)

/** Points to a pixel of [notebookPrintPixels]. */
fun notebookPrintScale(page: ScrapPage): Float = PRINT_NARROW_POINTS / (minOf(page.width, page.height) * PRINT_PIXELS_TO_UNIT)

/** The page's width and height in a file, in whole points. */
fun notebookPrintPoints(page: ScrapPage): Pair<Int, Int> = notebookPrintPixels(page).let { size ->
    val scale = notebookPrintScale(page)
    (size.width * scale).roundToInt() to (size.height * scale).roundToInt()
}

/** What a page needs beside itself to be drawn away from the screen. */
class NotebookPagePrinter(
    val measurer: TextMeasurer,
    val paper: PaperPrinter,
    private val source: String,
    private val badges: Map<Int, String>,
    val drawText: DrawText,
) {
    internal fun title(item: ScrapItem) = item.bookTitle.ifBlank { source }
    internal fun badge(item: ScrapItem) = item.pageLabel.ifBlank { if (item.page > 0) badges[item.page].orEmpty() else "" }
}

/** Gets the words of [pages] ready, so that drawing them waits for nothing. */
suspend fun notebookPagePrinter(
    pages: List<ScrapPage>,
    measurer: TextMeasurer,
    paper: PaperPrinter,
    drawText: DrawText = ScreenText,
): NotebookPagePrinter {
    val numbers = pages.flatMap { it.items }.filter { it.isQuote && it.pageLabel.isBlank() && it.page > 0 }.map { it.page }.toSet()
    return NotebookPagePrinter(measurer, paper, getString(Res.string.scrap_source),
        numbers.associateWith { getString(Res.string.scrap_page_short, it) }, drawText)
}

/**
 * A whole notebook page as the page's own screen shows it, over a canvas of [notebookPrintPixels]:
 * the paper, the ink over it, then the quotes and the text boxes in the order they were placed.
 * [template] is the notebook's paper, for a page that has none of its own; [image] the picture of a
 * paper the reader brought in. Every colour is kept, whatever the screen it was written on could show,
 * and the paper is the light one, on whatever ground a book is read meanwhile.
 */
fun DrawScope.drawNotebookPage(page: ScrapPage, template: String, image: ImageBitmap?, printer: NotebookPagePrinter) {
    val scale = size.width / page.width
    clipRect {
        with(printer.paper) { drawPaper(page.template ?: template, image, scale) }
        page.strokes.forEach { stroke ->
            drawScrapStroke(stroke, scale, colorScreen = true, page, asKept = true, drawNativeStroke = { kind, color, width, samples, colorScreen, sheetWidth, sheetHeight, dash ->
                drawNotebookStroke(kind, color, width, samples, colorScreen, sheetWidth, sheetHeight, dash, compact = true)
            })
        }
        page.items.forEach { item -> if (item.isQuote) drawQuoteCard(item, scale, printer) else drawTextBox(item, scale, printer) }
    }
}

private fun DrawScope.measured(
    printer: NotebookPagePrinter, text: String, style: TextStyle, width: Int, maxLines: Int = Int.MAX_VALUE, wrap: Boolean = true,
    overflow: TextOverflow = TextOverflow.Clip,
): TextLayoutResult = printer.measurer.measure(
    text, style, overflow = overflow, softWrap = wrap, maxLines = maxLines,
    constraints = Constraints(maxWidth = width.coerceAtLeast(0)), density = this,
)

private fun DrawScope.drawTextBox(item: ScrapItem, scale: Float, printer: NotebookPagePrinter) {
    fun unit(value: Float) = (value * scale).roundToInt()
    val style = TextStyle(color = lightLook.ink, fontSize = (ScrapMeasures.TEXT * item.textScale * scale).toSp(),
        lineHeight = (ScrapMeasures.TEXT_LINE * item.textScale * scale).toSp())
    val padding = unit(ScrapMeasures.BOX_PADDING)
    val text = measured(printer, item.text, style, unit(item.w) - 2 * padding)
    printer.drawText(this, text, Offset((unit(item.x) + padding).toFloat(), (unit(item.y) + padding).toFloat()))
}

private fun DrawScope.drawQuoteCard(item: ScrapItem, scale: Float, printer: NotebookPagePrinter) {
    val look = lightLook
    fun unit(value: Float) = (value * scale).roundToInt()
    val left = unit(item.x)
    val top = unit(item.y)
    val width = unit(item.w)
    val padding = unit(ScrapMeasures.CARD_PADDING)
    val grip = unit(ScrapMeasures.GRIP)
    val textLeft = left + padding + grip + unit(ScrapMeasures.CARD_COLUMN_GAP)
    val textWidth = (left + width - padding - textLeft).coerceAtLeast(0)
    val rule = 1.dp.roundToPx()
    val rowGap = unit(ScrapMeasures.CARD_ROW_GAP)

    // What the card's words inherit on screen: the theme's body text over Material's own.
    val base = Typography().bodyLarge.merge(prototypeBodyTextStyle())
    val quote = measured(printer, item.text, base.copy(
        color = look.ink, fontFamily = FontFamily.Serif,
        fontSize = (ScrapMeasures.TEXT * scale).toSp(), lineHeight = (ScrapMeasures.TEXT_LINE * scale).toSp(),
    ), textWidth)
    val sourceStyle = base.copy(color = look.secondary, fontSize = (ScrapMeasures.SOURCE * scale).toSp(),
        lineHeight = (ScrapMeasures.SOURCE_LINE * scale).toSp())
    val sourceGap = unit(ScrapMeasures.SOURCE_GAP)
    val arrow = measured(printer, "↗", sourceStyle, textWidth, maxLines = 1, wrap = false)
    val badge = printer.badge(item).takeIf { it.isNotEmpty() }?.let { measured(printer, it, sourceStyle, textWidth, maxLines = 1, wrap = false) }
    val taken = arrow.size.width + sourceGap + (badge?.let { it.size.width + sourceGap } ?: 0)
    val title = measured(printer, printer.title(item), sourceStyle, textWidth - taken, maxLines = 2, overflow = TextOverflow.Ellipsis)

    val quoteTop = top + padding
    val ruleTop = quoteTop + quote.size.height + rowGap
    val sourceTop = ruleTop + rule + rowGap + unit(ScrapMeasures.SOURCE_PADDING)
    val sourceHeight = maxOf(title.size.height, arrow.size.height, badge?.size?.height ?: 0)
    val height = sourceTop + sourceHeight + unit(ScrapMeasures.SOURCE_PADDING) + padding - top

    val corner = ScrapMeasures.CARD_CORNER * scale
    val at = Offset(left.toFloat(), top.toFloat())
    drawRoundRect(look.lift, at, Size(width.toFloat(), height.toFloat()), CornerRadius(corner))
    drawIcon("drag", Offset((left + padding).toFloat(), (quoteTop + unit(ScrapMeasures.GRIP_TOP)).toFloat()), grip.toFloat(), look.secondary)
    printer.drawText(this, quote, Offset(textLeft.toFloat(), quoteTop.toFloat()))
    drawRect(look.hairline, Offset(textLeft.toFloat(), ruleTop.toFloat()), Size(textWidth.toFloat(), rule.toFloat()))
    printer.drawText(this, title, Offset(textLeft.toFloat(), sourceTop.toFloat()))
    val arrowLeft = textLeft + textWidth - arrow.size.width
    if (badge != null) printer.drawText(this, badge, Offset((arrowLeft - sourceGap - badge.size.width).toFloat(), sourceTop.toFloat()))
    printer.drawText(this, arrow, Offset(arrowLeft.toFloat(), sourceTop.toFloat()))
    // The frame lies inside the card's edge, as a border does.
    val line = ceil(1.dp.toPx())
    drawRoundRect(look.hairlineStrong, at + Offset(line / 2f, line / 2f), Size(width - line, height - line),
        CornerRadius((corner - line / 2f).coerceAtLeast(0f)), style = Stroke(line))
}

/**
 * A stroke of a notebook sheet that fills this canvas, drawn by the app's own tips. [width] and
 * [samples] are in sheet units. [compact] is for a file: the same shape in as few points as show it.
 */
internal fun DrawScope.drawNotebookStroke(
    kind: String,
    color: String,
    width: Float,
    samples: List<InkSample>,
    colorScreen: Boolean,
    sheetWidth: Float,
    sheetHeight: Float,
    dash: String = "",
    compact: Boolean = false,
    /** The sheet is a dark page: ink that would be lost on it is light. */
    dark: Boolean = false,
    /** Black-and-white e-ink shows it, and not a file: the highlighters are greys. */
    mono: Boolean = false,
) {
    if (samples.isEmpty()) return
    val safeW = sheetWidth.coerceAtLeast(1f)
    val safeH = sheetHeight.coerceAtLeast(1f)
    val rawColor: Color = strokeInkShown(kind, if (dark) inkForDarkPaper(color) else color, colorScreen, nightMode = dark, mono = mono, asKept = compact)
    val displayWidth = (width / safeW * size.width).coerceAtLeast(1f)
    val widthDp = displayWidth / density
    val drawColor = rawColor.copy(alpha = if (dark && kind == "marker") DARK_PAPER_MARKER_OPACITY else inkStrokeOpacity(kind, widthDp))
    val multiplyStroke = !dark && !(if (compact) isWhiteInkHex(color) else staysWhiteOnLightPaper(kind, color)) && inkMultipliesOntoPage(kind)
    val displayed = samples.map { sample ->
        Offset(sample.x / safeW * size.width, sample.y / safeH * size.height) to sample.pressure
    }
    if (CommonSoftwareInk.draws(kind) && displayed.size > 1) {
        val packed = FloatArray(displayed.size * CommonSoftwareInk.SAMPLE_STRIDE)
        displayed.forEachIndexed { index, (point, pressure) ->
            val at = index * CommonSoftwareInk.SAMPLE_STRIDE
            val sample = samples[index]
            packed[at] = point.x
            packed[at + 1] = point.y
            packed[at + 2] = pressure ?: -1f
            packed[at + 3] = sample.tiltX?.toFloat() ?: Float.NaN
            packed[at + 4] = sample.tiltY?.toFloat() ?: Float.NaN
        }
        val engineColor = if (kind == "pencil" || kind == "charcoal") rawColor else drawColor
        val rolls = FloatArray(samples.size) { samples[it].roll?.toFloat() ?: Float.NaN }
        if (CommonSoftwareInk.draw(this, kind, packed, displayWidth, engineColor, multiply = multiplyStroke, rolls = rolls, compact = compact)) return
    }
    drawVectorStrokeEntry(
        entry = StrokeData(widthDp, color, samples, kind),
        displayed = displayed,
        displayWidth = displayWidth,
        color = drawColor,
        multiplyStroke = multiplyStroke,
        effect = null,
        shapeDash = shapeDashIntervals(dash, displayWidth)?.let { PathEffect.dashPathEffect(it) },
        isLassoPreview = false,
        compact = compact,
    )
}
