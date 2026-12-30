package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.reader.resources.reader_highlight_tone
import io.github.zaryob.fumiha.reader.resources.Res
import io.github.zaryob.fumiha.reader.resources.*

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.core.ui.Look
import io.github.zaryob.fumiha.core.ui.currentLook
import io.github.zaryob.fumiha.core.ui.highlightsInGrey
import io.github.zaryob.fumiha.core.ui.highlightGrey
import io.github.zaryob.fumiha.core.ui.SpokenMark
import io.github.zaryob.fumiha.core.ui.spokenMarkNow
import io.github.zaryob.fumiha.core.ui.spokenWash
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.parsePaperInkColor
import kotlin.math.roundToInt

/** The highlight colours by the number a mark keeps: yellow, blue, green, pink, as on the page and in the menu for chosen words. */
internal val highlightColors = listOf(
    Triple("Sarı", Color(0xFFFFE066), Color(0xFFB8860B)),
    Triple("Mavi", Color(0xFFA9D3FF), Color(0xFF1F5FBF)),
    Triple("Yeşil", Color(0xFFA8E6A1), Color(0xFF1E8449)),
    Triple("Pembe", Color(0xFFFFB3C7), Color(0xFFC0392B)),
)
/** Whether there are highlight colours to choose from: colours, or the four greys of black-and-white e-ink. */
internal fun UiState.choosesHighlight(): Boolean = color || highlightsInGrey

/** Highlight [index] as this screen shows it, its own [colour] or its grey: the night's grey where the words on it are light. */
internal fun highlightSwatch(index: Int, colour: Color): Color = if (highlightsInGrey) highlightGrey(index, currentLook.dark) else colour

/** The highlighter colours that are a highlight colour too, each with the number of that highlight. */
private val highlighterHighlights = mapOf("#D4A017" to 0, "#2E5E8E" to 1, "#3D7051" to 2, "#B44B7D" to 3, "#B5527A" to 3)

/**
 * The line that tells a saved pen's colour in the pen row, [shown] on a screen with colours. On
 * black-and-white e-ink a highlighter has a grey of its own, or yellow and blue would both be black;
 * every other pen is marked in [shown] there as well.
 */
internal fun penMarkColour(tool: String, hex: String, shown: Color, grey: Boolean = highlightsInGrey): Color {
    return if (grey) highlighterGrey(tool, hex) ?: shown else shown
}

/**
 * The grey a highlighter of the colour [hex] writes in on black-and-white e-ink, the one its line in
 * the pen row has, or on a [night] page one that lights the page up. The four highlights keep their
 * own greys; any other colour takes the grey of its lightness on the same scale, never darker than
 * the darkest of them. Null for every other pen. [hex] may be a notebook's, which says how see-through
 * the ink is as well.
 */
fun highlighterGrey(tool: String, hex: String, night: Boolean = false): Color? {
    if (tool != "marker") return null
    val greys = if (night) HighlighterNightGreys else PenMarkGreys
    val solid = hex.trim().uppercase().let { if (it.length == 9) "#" + it.takeLast(6) else it }
    highlighterHighlights[solid]?.let { return greys.getOrNull(it) }
    val own = parsePaperInkColor(solid, Color.Unspecified)
    if (!own.isSpecified) return null
    val lightness = (0.213f * own.red + 0.715f * own.green + 0.072f * own.blue).coerceIn(0f, 1f)
    val level = greys.last().red + lightness * (greys.first().red - greys.last().red)
    return Color(level, level, level)
}

/**
 * The greys of the highlighters' lines in the pen row, in the order of the highlights' own greys and
 * lighter to darker as they are, but further apart: the line is a few points thick, and two
 * neighbouring greys of an e-ink screen cannot be told apart on it.
 */
internal val PenMarkGreys = listOf(Color(0xFFBBBBBB), Color(0xFF888888), Color(0xFF555555), Color(0xFF333333))

/** The same on a night page, where the ink is laid thinly over the page: from the lightest, and none so dark that it is lost there. */
internal val HighlighterNightGreys = listOf(Color(0xFFE6E6E6), Color(0xFFB7B7B7), Color(0xFF888888), Color(0xFF585858))

/**
 * What lies behind the words of a mark in a list, in [look]. A light ground takes the highlight as it
 * is; on a dark one the words are light, so the highlight is darkened as it is on a night page.
 */
internal fun highlightBehindWords(index: Int, colour: Boolean, look: Look = currentLook, grey: Boolean = highlightsInGrey): Color = when {
    grey -> highlightGrey(index, look.dark)
    colour && index in highlightColors.indices -> highlightColors[index].second.let { if (look.dark) nightHighlight(it) else it }
    else -> look.deep
}

/** A highlight colour as a night page has it: less than half as bright, and stronger so that it is still told from the others. */
internal fun nightHighlight(colour: Color): Color {
    val (red, green, blue) = listOf(colour.red, colour.green, colour.blue).map { it * NIGHT_HIGHLIGHT_BRIGHTNESS }
    val grey = 0.213f * red + 0.715f * green + 0.072f * blue
    fun strong(part: Float) = (grey + (part - grey) * NIGHT_HIGHLIGHT_STRENGTH).coerceIn(0f, 1f)
    return Color(strong(red), strong(green), strong(blue))
}

private const val NIGHT_HIGHLIGHT_BRIGHTNESS = 0.45f
private const val NIGHT_HIGHLIGHT_STRENGTH = 1.6f

/** What a screen reader says of highlight [index]: the colour's [name], or which of the four greys it is. */
@androidx.compose.runtime.Composable
internal fun highlightSpoken(index: Int, name: String): String =
    if (highlightsInGrey) org.jetbrains.compose.resources.stringResource(Res.string.reader_highlight_tone, index + 1) else name

internal fun UiState.highlightColors() = highlightColors[i("r.hlc").coerceIn(highlightColors.indices)]
internal fun UiState.flow(book: DemoBook) = !book.fixed || s("r.pdf.layout") == "reflow"
internal fun UiState.zoom(): Float = when (s("r.pdf.zoom")) {
    "width" -> 1.18f
    "orig" -> 1.35f
    "manual" -> n("r.pdf.manual").toFloat() / 100f
    else -> 1f
}
private fun family(key: String): FontFamily = when (key) {
    "mono" -> FontFamily.Monospace
    "sans" -> FontFamily.SansSerif
    else -> FontFamily.Serif
}

internal val SelectionTop = HorizontalAlignmentLine { first, second -> minOf(first, second) }
internal val SelectionBottom = HorizontalAlignmentLine { first, second -> maxOf(first, second) }

internal data class MarkBounds(val footnote: Rect)
private class ParagraphLayout(var result: TextLayoutResult? = null)

@Composable
internal fun FlowPage(
    state: UiState,
    modifier: Modifier = Modifier,
    preview: Boolean = false,
    onMarks: (MarkBounds) -> Unit = {},
) {
    val page = state.i("r.page")
    val fontPoints = state.n("r.f.size", 19.0).toFloat().coerceAtLeast(14f)
    val family = family(state.s("r.f.family"))
    val margin = state.i("r.f.margin")
    val body = stringArrayResource(Res.array.reader_body)
    val paragraphs = body.indices.toList().let { if (page % 2 == 0) it else it.drop(1) + it.take(1) }
    val bgMode = state.readingBackground()
    val pageBg = when (bgMode) {
        "night" -> Color(0xFF141414)
        "sepia" -> Color(0xFFF6EFE2)
        "light" -> Color.White
        else -> Color.Transparent
    }
    val textColor = when (bgMode) {
        "night" -> Color(0xFFE6E4DE)
        "sepia" -> Color(0xFF2B2418)
        else -> Color.Black
    }
    val style = TextStyle(
        color = textColor,
        fontFamily = family,
        fontSize = fontPoints.sp,
        lineHeight = (fontPoints * state.n("r.f.line")).sp,
        fontWeight = FontWeight(state.i("r.f.weight", 400)),
        textAlign = if (state.s("r.a.align") != "left") TextAlign.Justify else TextAlign.Left,
        textDirection = if (state.s("r.a.dir") == "rtl") TextDirection.Rtl else TextDirection.Ltr,
        hyphens = if (state.b("r.a.hyph")) Hyphens.Auto else Hyphens.None,
        letterSpacing = state.n("r.a.letter").sp,
        textIndent = TextIndent(firstLine = if (state.b("r.a.indent")) (fontPoints * 1.4f).sp else 0.sp),
    )
    val sectionTitle = state.document.chapters.firstOrNull { it.page == page }?.title
    Box(modifier.background(pageBg).clipToBounds()) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = margin.dp).padding(top = 44.dp, bottom = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(40.dp),
        ) {
            val cols = state.i("r.a.cols", 1).coerceIn(1, 2)
            val parts = if (cols == 1) listOf(paragraphs) else listOf(paragraphs.take(4), paragraphs.drop(4))
            parts.forEachIndexed { idx, part ->
                Column(Modifier.weight(1f).clipToBounds()) {
                    if (idx == 0 && sectionTitle != null) {
                        Text(sectionTitle, Modifier.fillMaxWidth().padding(bottom = (fontPoints * 1.5f).dp),
                            fontSize = (fontPoints * 1.25f).sp, fontFamily = family(state.s("r.a.head")),
                            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    }
                    part.forEach { p ->
                        if (p == 1) CalloutParagraph(state, body[p], style, preview, onMarks, night = bgMode == "night")
                        else Text(body[p], style = style)
                        Spacer(Modifier.height(state.i("r.a.para").dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CalloutParagraph(
    state: UiState,
    paragraph: String,
    style: TextStyle,
    preview: Boolean,
    onMarks: (MarkBounds) -> Unit,
    night: Boolean,
) {
    val (before, callout, after) = paragraph.split('|')
    val hl = state.s("r.hl")
    val speaking = state.b("r.tts")
    // Read aloud, the sentence takes a light ground wherever colours show, and a line under it on black-and-white e-ink.
    val wash = if (speaking && spokenMarkNow == SpokenMark.Wash) spokenWash(night) else null
    val selected = !preview && state.s("r.sel").isNotEmpty()
    val fill = if (highlightsInGrey) highlightGrey(state.i("r.hlc")) else if (state.color) state.highlightColors().second else paperHighlight
    val outline = if (state.color && !highlightsInGrey) state.highlightColors().third else Color.Black
    val paragraphLayout = remember { ParagraphLayout() }
    val selectedStart = before.length
    val selectedEnd = selectedStart + callout.length
    val footnoteStart = selectedEnd + 1
    val annotated = buildAnnotatedString {
        append(before)
        withStyle(SpanStyle(
            color = if (selected && hl != "fill") Color.White else Color.Black,
            background = when {
                hl == "fill" -> fill
                selected -> Color.Black
                else -> Color.Unspecified
            },
        )) { append(callout) }
        append(" ")
        withStyle(SpanStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.ExtraBold,
            fontSize = 14.sp, baselineShift = BaselineShift.Superscript, textDecoration = TextDecoration.Underline)) { append("1") }
        append(" ")
        append(after)
    }
    Text(
        annotated,
        Modifier.drawWithContent {
            val result = paragraphLayout.result
            if (result != null && wash != null) {
                for (line in result.getLineForOffset(selectedStart)..result.getLineForOffset(selectedEnd - 1)) {
                    val first = result.getBoundingBox(maxOf(selectedStart, result.getLineStart(line)))
                    val last = result.getBoundingBox(minOf(selectedEnd, result.getLineEnd(line)) - 1)
                    val l = minOf(first.left, last.left)
                    val r = maxOf(first.right, last.right)
                    drawRect(wash, Offset(l, first.top), Size(r - l, last.height))
                }
            }
            drawContent()
            if (result == null) return@drawWithContent
            if (hl.isEmpty() && !speaking) return@drawWithContent
            for (line in result.getLineForOffset(selectedStart)..result.getLineForOffset(selectedEnd - 1)) {
                val first = result.getBoundingBox(maxOf(selectedStart, result.getLineStart(line)))
                val last = result.getBoundingBox(minOf(selectedEnd, result.getLineEnd(line)) - 1)
                val l = minOf(first.left, last.left)
                val r = maxOf(first.right, last.right)
                val y = last.bottom - 1.dp.toPx()
                when {
                    hl == "box" ->
                        drawRect(outline, Offset(l, first.top), Size(r - l, last.height), style = Stroke(2.dp.toPx()))
                    hl == "wave" -> {
                        val wave = Path().apply {
                            moveTo(l, y)
                            val step = 4.dp.toPx()
                            var x = l
                            while (x < r) {
                                quadraticTo(x + step / 2, y - step, x + step, y)
                                quadraticTo(x + step * 1.5f, y + step, minOf(r, x + step * 2), y)
                                x += step * 2
                            }
                        }
                        drawPath(wave, outline, style = Stroke(2.dp.toPx()))
                    }
                    speaking && spokenMarkNow == SpokenMark.Line ->
                        drawLine(outline, Offset(l, y), Offset(r, y), 3.dp.toPx())
                    hl == "line" ->
                        drawLine(outline, Offset(l, y), Offset(r, y), 2.dp.toPx())
                }
            }
        }.layout { measurable, constraints ->
            val paragraph = measurable.measure(constraints)
            val bounds = paragraphLayout.result?.getPathForRange(selectedStart, selectedEnd)?.getBounds()
            val lines: Map<AlignmentLine, Int> = if (bounds == null) emptyMap() else mapOf(
                SelectionTop to bounds.top.roundToInt(),
                SelectionBottom to bounds.bottom.roundToInt(),
            )
            layout(paragraph.width, paragraph.height, lines) { paragraph.place(0, 0) }
        }.onGloballyPositioned { coords ->
            val pos = coords.positionInRoot()
            paragraphLayout.result?.let {
                onMarks(MarkBounds(it.getBoundingBox(footnoteStart).translate(pos)))
            }
        },
        style = style,
        onTextLayout = { paragraphLayout.result = it },
    )
}

@Composable
internal fun FixedPage(state: UiState, book: DemoBook, pan: Offset, modifier: Modifier = Modifier) {
    val page = state.i("r.page")
    val grid = state.i("r.pdf.grid", 1)
    Box(modifier.clipToBounds()) {
        Row(
            Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 44.dp)
                .graphicsLayer {
                    translationX = pan.x.dp.toPx()
                    translationY = pan.y.dp.toPx()
                    scaleX = state.zoom()
                    scaleY = state.zoom()
                    transformOrigin = TransformOrigin(0f, 0f)
                },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FixedSheet(state, book, page, Modifier.weight(1f))
            if (state.s("r.pdf.theme") == "two") FixedSheet(state, book, page + 1, Modifier.weight(1f))
        }
        if (grid > 1) {
            val cols = if (grid == 4) 2 else 3
            Column(Modifier.fillMaxSize().padding(bottom = 32.dp).background(Color.White).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                repeat(cols) { row ->
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        repeat(cols) { col ->
                            val index = row * cols + col
                            Box(
                                Modifier.weight(1f).fillMaxHeight().border(2.dp, Color.Black)
                                    .then(if (index == 0) Modifier.drawWithContent {
                                        drawContent()
                                        val d = 5.dp.toPx()
                                        drawRect(Color.Black, Offset(-d, -d), Size(size.width + d * 2, size.height + d * 2), style = Stroke(4.dp.toPx()))
                                    } else Modifier)
                                    .action("jump:${page + index}").padding(bottom = 6.dp),
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                                Text(stringResource(Res.string.reader_page_number, page + index),
                                    fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FixedSheet(state: UiState, book: DemoBook, page: Int, modifier: Modifier) {
    val style = state.s("r.pdf.layout")
    val doc = stringArrayResource(Res.array.reader_body).map { it.replaceFirst("|", "").replace("|", "1 ") }
    BoxWithConstraints(modifier.fillMaxHeight().background(Color.White).border(1.dp, Color.Black).clipToBounds()) {
        val width = maxWidth
        val height = maxHeight
        val net = state.s("r.pdf.theme") == "net"
        val horizontalPadding = width * (if (net) .03f else .07f)
        Column(Modifier.fillMaxSize().padding(horizontal = horizontalPadding,
            vertical = width * (if (net) .02f else .06f))) {
            if (style == "comic" || book.f == "CBZ") {
                val panelNumbers = if (style == "comic") listOf(2, 1, 4, 3, 6, 5) else (1..6).toList()
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    panelNumbers.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            pair.forEach { panel ->
                                Box(Modifier.fillMaxHeight().weight(1f).border(3.dp, Color.Black).padding(6.dp),
                                    contentAlignment = Alignment.TopEnd) {
                                    Text(panel.toString(), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }
                }
            } else {
                Text(book.t, Modifier.fillMaxWidth().padding(bottom = 4.dp), fontSize = 20.sp,
                    lineHeight = 24.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center)
                Text(book.a, Modifier.fillMaxWidth().padding(bottom = 14.dp), fontSize = 12.sp, lineHeight = 17.4.sp,
                    fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic, textAlign = TextAlign.Center)
                val textStyle = TextStyle(fontFamily = FontFamily.Serif, fontSize = 12.sp,
                    lineHeight = 17.4.sp, textIndent = TextIndent(16.8.sp), textAlign = TextAlign.Justify,
                    fontWeight = FontWeight((500 + state.i("r.pdf.enh") / 25 * 100).coerceAtMost(900)))
                FixedColumns(doc, page, textStyle, width - horizontalPadding * 2f)
            }
        }
        @Composable
        fun region(x: Float, y: Float, w: Float, h: Float, tag: String) =
            PdfRegion(Modifier.offset(width * x, height * y).requiredSize(width * w, height * h), tag)
        when (style) {
            "cols" -> {
                region(.05f, .12f, .44f, .42f, "1")
                region(.05f, .55f, .44f, .40f, "2")
                region(.51f, .12f, .44f, .42f, "3")
                region(.51f, .55f, .44f, .40f, "4")
            }
            "crop" -> {
                val mark = when {
                    state.s("r.pdf.crop") == "auto" -> Res.string.reader_crop_auto
                    state.b("r.pdf.odd") -> Res.string.reader_crop_manual_odd
                    else -> Res.string.reader_crop_manual
                }
                region(.06f, .05f, .88f, .90f, stringResource(mark))
            }
            "custom" -> {
                region(.05f, .04f, .90f, .12f, "1")
                region(.05f, .18f, .44f, .76f, "2")
                region(.51f, .18f, .44f, .40f, "3")
            }
        }
        Text(page.toString(), Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 6.dp)
            .background(Color.White), fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

@Composable
private fun FixedColumns(passages: List<String>, page: Int, style: TextStyle, width: Dp) {
    val gap = width * .05f
    val columnWidth = with(LocalDensity.current) { ((width - gap) / 2f).roundToPx().coerceAtLeast(1) }
    val measurer = rememberTextMeasurer()
    // The reference balances the sample across two columns, breaking the fifth paragraph in two.
    val centerParagraph = passages[4]
    val layout = measurer.measure(centerParagraph, style, constraints = Constraints(maxWidth = columnWidth))
    val breakOffset = if (layout.lineCount >= 2) {
        layout.getLineEnd(layout.lineCount / 2 - 1, visibleEnd = true)
    } else centerParagraph.length
    val left = passages.take(3) + listOf<String?>(null) + passages.take(4) + centerParagraph.take(breakOffset)
    val continuation = centerParagraph.drop(breakOffset).trimStart()
    val right = listOf(continuation).filter { it.isNotEmpty() } + passages.drop(5) + passages

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
        listOf(left, right).forEachIndexed { column, paragraphs ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                paragraphs.forEachIndexed { index, paragraph ->
                    if (paragraph == null) {
                        Box(Modifier.fillMaxWidth().height(110.dp).border(2.dp, Color.Black),
                            contentAlignment = Alignment.Center) {
                            Text(stringResource(Res.string.reader_figure, page % 9 + 1),
                                fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        val continues = column == 1 && index == 0 && continuation.isNotEmpty()
                        Text(paragraph, style = if (continues) style.copy(textIndent = TextIndent.None) else style)
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfRegion(modifier: Modifier, tag: String) {
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 2.dp.toPx()
            drawRect(Color.Black, Offset(stroke / 2, stroke / 2), Size(size.width - stroke, size.height - stroke),
                style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))))
        }
        Text(tag, Modifier.background(Color.Black).padding(horizontal = 9.dp, vertical = 2.dp),
            color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
    }
}
