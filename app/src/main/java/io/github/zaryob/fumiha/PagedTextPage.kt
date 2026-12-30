package io.github.zaryob.fumiha
import io.github.zaryob.fumiha.core.ui.highlightsInGrey
import io.github.zaryob.fumiha.core.ui.boxMarkColour
import io.github.zaryob.fumiha.core.ui.highlightGrey
import io.github.zaryob.fumiha.core.ui.SpokenMark
import io.github.zaryob.fumiha.core.ui.spokenMarkNow
import io.github.zaryob.fumiha.core.ui.spokenWash
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import io.github.zaryob.fumiha.core.ui.litStrength
import io.github.zaryob.fumiha.pdf.TextTarget

import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.LineHeightSpan
import android.text.style.StyleSpan
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.state.PAGE_MARGIN_BOTTOM_DEFAULT
import io.github.zaryob.fumiha.state.PAGE_MARGIN_TOP_DEFAULT
import io.github.zaryob.fumiha.state.PAGE_MARGIN_VERTICAL_MAX
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.Paper
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.roundToInt

internal class PagedTextRenderHandle {
    var pageRange: IntRange = 0..0
    var fullText: String = ""
    var layoutResult: TextLayoutResult? = null
    var padXPx: Float = 0f
    var padYPx: Float = 0f

    fun extractTargetAt(page: Int, x: Float, y: Float): TextTarget? {
        val layout = layoutResult ?: return null
        if (fullText.isEmpty() || pageRange.first > pageRange.last) return null
        val localX = (x - padXPx).coerceIn(0f, layout.size.width.toFloat().coerceAtLeast(1f))
        val localY = (y - padYPx).coerceIn(0f, layout.size.height.toFloat().coerceAtLeast(1f))
        val localOffset = layout.getOffsetForPosition(Offset(localX, localY))
            .coerceIn(0, (pageRange.last - pageRange.first).coerceAtLeast(0))
        val sliceText = layout.layoutInput.text.text
        if (sliceText.isBlank()) return null

        var start = localOffset
        while (start > 0 && !sliceText[start - 1].isWhitespace() && sliceText[start - 1] !in SENTENCE_BREAKS) {
            start--
        }
        var end = localOffset
        while (end < sliceText.length && !sliceText[end].isWhitespace() && sliceText[end] !in SENTENCE_BREAKS) {
            end++
        }
        val quote = sliceText.substring(start, end).trim()
        val finalQuote = if (quote.isNotEmpty()) quote else {
            val wStart = (localOffset - 24).coerceAtLeast(0)
            val wEnd = (localOffset + 24).coerceAtMost(sliceText.length)
            sliceText.substring(wStart, wEnd).trim()
        }
        if (finalQuote.isBlank()) return null
        val globalStart = pageRange.first + start
        return TextTarget(
            page = page,
            text = finalQuote,
            locator = encodePagedLocation(globalStart, page),
        )
    }
}

@Composable
internal fun PagedTextPage(
    document: PagedTextDocument,
    state: UiState,
    marks: List<ReaderAnnotation>,
    focus: TextTarget?,
    /** Words just gone to, and what is told once they have been lit. */
    litPlace: LitPlace? = null,
    onLitOver: (LitPlace) -> Unit = {},
    /** The mark just made, while it is drawn over its words. */
    made: MadeMark? = null,
    renderHandle: PagedTextRenderHandle,
    onMetrics: (PagedTextDocument, List<IntRange>) -> Unit,
    onPageDisplayed: (PagedTextDocument, Int, Int) -> Unit,
    modifier: Modifier = Modifier,
    /**
     * Cuts pages with each line exactly as tall as the page draws it, so a page is filled to the
     * bottom. Off for the reader's own books: their handwriting is kept by page number, and cutting
     * their pages differently would put it over other text. The tour's sample book uses it.
     */
    exactLines: Boolean = false,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val fontKey = state.s("r.f.family", "serif")
    val customPath = state.s("r.f.customPath")
    val encodedFaces = state.s("r.f.customFaces")
    val fontSize = state.n("r.f.size", 19.0).coerceIn(12.0, 36.0).toFloat()
    val weightNum = state.n("r.f.weight", 400.0).roundToInt().coerceIn(300, 800)
    val lineMult = state.n("r.f.line", 1.55).coerceIn(1.0, 2.2).toFloat()
    val marginDpVal = state.n("r.f.margin", 56.0).coerceIn(8.0, 140.0).dp
    // Until a margin is chosen its value is 0: the page keeps the padding it had before these
    // margins existed, so the update moves no text and no page number.
    val legacyVertPadDp = maxOf(22.dp, marginDpVal * 0.55f)
    val topPadDpVal = state.n("r.f.marginTop", PAGE_MARGIN_TOP_DEFAULT)
        .takeIf { it > 0.0 }?.coerceIn(0.0, PAGE_MARGIN_VERTICAL_MAX)?.dp ?: legacyVertPadDp
    val bottomPadDpVal = state.n("r.f.marginBottom", PAGE_MARGIN_BOTTOM_DEFAULT)
        .takeIf { it > 0.0 }?.coerceIn(0.0, PAGE_MARGIN_VERTICAL_MAX)?.dp ?: legacyVertPadDp
    val alignLeft = state.s("r.a.align") == "left"
    val hyphenate = state.b("r.a.hyph")
    val indent = state.b("r.a.indent")
    val letterSpacingEm = (state.n("r.a.letter", 0.0) * 0.5).coerceIn(0.0, 0.25).toFloat()

    val typeface = remember(context, fontKey, customPath, encodedFaces, weightNum) {
        val base = when (fontKey) {
            "sans" -> Typeface.SANS_SERIF
            "mono" -> Typeface.MONOSPACE
            "accessible_dfa" -> runCatching {
                Typeface.createFromAsset(context.assets, "readium/readium-css/fonts/AccessibleDfA.otf")
            }.getOrElse { Typeface.SANS_SERIF }
            "ia_duospace" -> runCatching {
                Typeface.createFromAsset(context.assets, "readium/readium-css/fonts/iAWriterDuospace-Regular.ttf")
            }.getOrElse { Typeface.MONOSPACE }
            "dyslexic" -> runCatching {
                Typeface.createFromAsset(context.assets, "readium/fonts/OpenDyslexic-Regular.otf")
            }.getOrElse { Typeface.SANS_SERIF }
            "custom" -> readCustomFontFaces(encodedFaces, customPath)
                .filterNot { it.italic }
                .minByOrNull { kotlin.math.abs(it.weight - weightNum) }
                ?.let { runCatching { Typeface.createFromFile(it.path) }.getOrNull() } ?: Typeface.SERIF
            else -> Typeface.SERIF
        }
        if (Build.VERSION.SDK_INT >= 28) Typeface.create(base, weightNum, false) else base
    }
    val composeFont = remember(typeface) { FontFamily(typeface) }

    val bgMode = state.readingBackground()
    val pageBackground = when (bgMode) {
        "night" -> Color(0xFF141414)
        "sepia" -> Color(0xFFF6EFE2)
        "light" -> Color.White
        else -> Paper
    }
    val pageTextColor = when (bgMode) {
        "night" -> Color(0xFFE6E4DE)
        "sepia" -> Color(0xFF2B2418)
        else -> Ink
    }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(pageBackground)
            .padding(start = marginDpVal, top = topPadDpVal, end = marginDpVal, bottom = bottomPadDpVal),
    ) {
        val contentWidthPx = with(density) { maxWidth.toPx().roundToInt() }.coerceAtLeast(64)
        val contentHeightPx = with(density) { maxHeight.toPx().roundToInt() }.coerceAtLeast(64)
        val textSizePx = with(density) { fontSize.sp.toPx() }
        val padXPx = with(density) { marginDpVal.toPx() }
        // Hit testing starts at the top margin; the bottom one only takes room from the page.
        val padYPx = with(density) { topPadDpVal.toPx() }

        val pages by produceState<List<IntRange>?>(
            null,
            document,
            contentWidthPx,
            contentHeightPx,
            fontKey,
            customPath,
            fontSize,
            weightNum,
            lineMult,
            alignLeft,
            hyphenate,
            indent,
            letterSpacingEm,
        ) {
            value = withContext(Dispatchers.Default) {
                paginateWithStaticLayout(
                    document = document,
                    typeface = typeface,
                    textSizePx = textSizePx,
                    lineMult = lineMult,
                    letterSpacingEm = letterSpacingEm,
                    widthPx = contentWidthPx,
                    heightPx = contentHeightPx,
                    alignLeft = alignLeft,
                    hyphenate = hyphenate,
                    exactLines = exactLines,
                )
            }
        }

        val visualPages = pages ?: document.canonicalPages
        LaunchedEffect(document, pages) {
            if (pages != null) onMetrics(document, pages!!)
        }

        val currentPage = state.i("r.page", 1).coerceIn(1, visualPages.size.coerceAtLeast(1))
        val range = visualPages.getOrElse(currentPage - 1) { 0..0 }
        val safeStart = range.first.coerceIn(0, document.fullText.length)
        val safeEndExclusive = (range.last + 1).coerceIn(safeStart, document.fullText.length)
        val slice = document.fullText.substring(safeStart, safeEndExclusive)

        LaunchedEffect(document, currentPage, safeStart) {
            renderHandle.pageRange = safeStart until safeEndExclusive
            renderHandle.fullText = document.fullText
            renderHandle.padXPx = padXPx
            renderHandle.padYPx = padYPx
            onPageDisplayed(document, currentPage, safeStart)
        }

        val night = state.readingBackground() == "night"
        val speaking = state.b("r.tts")
        val lit = litPlace?.takeIf { it.fresh }
        // In a few steps: each one sets the page's text anew.
        val litNow = (litStrength(lit) { lit?.let(onLitOver) } * 5).roundToInt() / 5f
        val annotated = remember(document, safeStart, safeEndExclusive, marks, focus, lit, litNow, state.color, highlightsInGrey, spokenMarkNow, night, speaking) {
            buildPagedAnnotatedString(
                document = document,
                slice = slice,
                sliceStart = safeStart,
                sliceEnd = safeEndExclusive,
                marks = marks,
                focus = focus,
                lit = lit?.takeIf { litNow > 0f }?.let { it.target to litNow },
                colorEnabled = state.markColors,
                night = night,
                speaking = speaking,
            )
        }

        // Where a mark has not come yet the page shows itself without it: the same text in the same
        // layout, so that no letter moves and the page's own text is set once.
        val coming = made?.let { fresh -> marks.firstOrNull { it.id == fresh.id } }
        // Where the line under the sentence read aloud has not left the one before, or not come to this one yet, too.
        val spoken = spokenLine(focus, speaking) { page -> page == currentPage && pages != null }
        val under = remember(annotated, coming, spoken) {
            if (coming == null && spoken == null) null else UnderPage(
                buildPagedAnnotatedString(
                    document = document,
                    slice = slice,
                    sliceStart = safeStart,
                    sliceEnd = safeEndExclusive,
                    marks = if (coming == null) marks else marks - coming,
                    focus = if (spoken == null) focus else spoken.before,
                    lit = null,
                    colorEnabled = state.markColors,
                    night = night,
                    speaking = speaking,
                ),
                coming?.let { savedMarkRange(slice, safeStart, it.target.locator, it.target.text.trim()) },
                spoken?.before?.let { focusRange(slice, it.text.trim(), speaking = true) },
                spoken?.let { focusRange(slice, it.now.text.trim(), speaking = true) },
            )
        }
        val measurer = rememberTextMeasurer(cacheSize = 1)
        val frames = remember(slice, safeStart, marks) {
            marks.filter { it.style == "box" }.mapNotNull { mark ->
                savedMarkRange(slice, safeStart, mark.target.locator, mark.target.text.trim())?.let { mark to it }
            }
        }
        // A mark that has a note keeps a small sign of it beside its words.
        val noted = remember(slice, safeStart, marks) {
            marks.filter { it.note.isNotBlank() || it.ink.isNotEmpty() }.mapNotNull { mark ->
                savedMarkRange(slice, safeStart, mark.target.locator, mark.target.text.trim())?.let { mark to it }
            }
        }

        Text(
            text = annotated,
            modifier = Modifier.fillMaxSize().then(
                if (frames.isEmpty()) Modifier else Modifier.drawWithContent {
                    drawContent()
                    val layout = renderHandle.layoutResult?.takeIf { it.layoutInput.text == annotated } ?: return@drawWithContent
                    val thin = 2.dp.toPx()
                    for ((mark, words) in frames) {
                        // As much of it as has been drawn, line after line.
                        val there = Path().apply { addLines(layout.lineBoxes(words), 0f, made?.takeIf { it.id == mark.id }?.share ?: 1f) }
                        clipPath(there) {
                            for (line in layout.lineBoxes(words)) drawRect(
                                boxMarkColour(mark.colorIndex, state.markColors, night),
                                line.rect.topLeft + Offset(thin / 2, thin / 2),
                                Size(line.rect.width - thin, line.rect.height - thin), style = Stroke(thin),
                            )
                        }
                    }
                },
            ).then(
                if (under == null) Modifier else Modifier.drawWithContent {
                    val layout = renderHandle.layoutResult
                    if (layout == null || layout.layoutInput.text != annotated) return@drawWithContent drawContent()
                    val hidden = Path()
                    under.mark?.let { hidden.addLines(layout.lineBoxes(it), made?.share ?: 1f, 1f) }
                    if (spoken != null && spoken.at < 1f) {
                        val ahead = under.before == null || under.now == null || under.before.first <= under.now.first
                        val parts = spoken.parts(ahead)
                        under.before?.let { hidden.addLines(layout.lineBoxes(it), parts.old.start, parts.old.endInclusive) }
                        under.now?.let {
                            if (ahead) hidden.addLines(layout.lineBoxes(it), parts.now.endInclusive, 1f)
                            else hidden.addLines(layout.lineBoxes(it), 0f, parts.now.start)
                        }
                    }
                    if (hidden.isEmpty) return@drawWithContent drawContent()
                    clipPath(hidden, ClipOp.Difference) { this@drawWithContent.drawContent() }
                    clipPath(hidden) { drawText(under.layout(measurer, layout.layoutInput), color = pageTextColor) }
                },
            ).then(
                if (noted.isEmpty()) Modifier else Modifier.drawWithContent {
                    drawContent()
                    val layout = renderHandle.layoutResult?.takeIf { it.layoutInput.text == annotated } ?: return@drawWithContent
                    val dot = 2.5.dp.toPx()
                    // Beside the last words of the mark, so a note is found where its words end.
                    for ((_, words) in noted) {
                        val line = layout.lineBoxes(words).lastOrNull() ?: continue
                        val x = (line.rect.right + dot * 1.6f).coerceIn(dot, size.width - dot)
                        val y = (line.rect.bottom - dot).coerceIn(dot, size.height - dot)
                        drawCircle(pageTextColor, dot, Offset(x, y))
                    }
                },
            ),
            color = pageTextColor,
            fontFamily = composeFont,
            fontSize = fontSize.sp,
            fontWeight = FontWeight(weightNum),
            lineHeight = (fontSize * lineMult).sp,
            letterSpacing = (fontSize * letterSpacingEm).sp,
            textAlign = if (alignLeft) TextAlign.Start else TextAlign.Justify,
            style = androidx.compose.ui.text.TextStyle(
                hyphens = if (hyphenate) Hyphens.Auto else Hyphens.None,
            ),
            onTextLayout = { result ->
                renderHandle.layoutResult = result
                renderHandle.pageRange = safeStart until safeEndExclusive
                renderHandle.fullText = document.fullText
                renderHandle.padXPx = padXPx
                renderHandle.padYPx = padYPx
            },
        )
    }
}

private fun paginateWithStaticLayout(
    document: PagedTextDocument,
    typeface: Typeface,
    textSizePx: Float,
    lineMult: Float,
    letterSpacingEm: Float,
    widthPx: Int,
    heightPx: Int,
    alignLeft: Boolean,
    hyphenate: Boolean,
    exactLines: Boolean,
): List<IntRange> {
    val full = document.fullText
    if (full.isEmpty()) return listOf(0..0)

    val paint = TextPaint().apply {
        isAntiAlias = true
        this.typeface = typeface
        this.textSize = textSizePx
        this.letterSpacing = letterSpacingEm
    }
    val headingSet = HashSet<Int>()
    document.blocks.forEachIndexed { idx, block -> if (block.isHeading) headingSet.add(idx) }

    val spannable = SpannableStringBuilder(full)
    // Every line as tall as the page draws it: the page's text sets each line to exactly the type
    // size times the line spacing, so the pages are cut with the same measure. Measured with the
    // spacing multiplied onto the font's own height instead, each line came out taller here than
    // on the page, and every page ended with several lines of paper left empty.
    if (exactLines) {
        spannable.setSpan(ExactLineHeight(ceil(textSizePx * lineMult).toInt()), 0, full.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
    }
    document.blockOffsets.forEachIndexed { idx, r ->
        if (idx in headingSet && r.first < r.last) {
            spannable.setSpan(StyleSpan(Typeface.BOLD), r.first, r.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    val pages = mutableListOf<IntRange>()
    var cursor = 0
    val len = full.length
    val maxWindowChars = 6000
    while (cursor < len) {
        while (cursor < len && full[cursor].isWhitespace()) cursor++
        if (cursor >= len) break
        val windowEnd = (cursor + maxWindowChars).coerceAtMost(len)
        val layout = StaticLayout.Builder.obtain(spannable, cursor, windowEnd, paint, widthPx)
            .setLineSpacing(0f, if (exactLines) 1f else lineMult)
            .setIncludePad(false)
            .setAlignment(
                if (alignLeft) Layout.Alignment.ALIGN_NORMAL
                else if (Build.VERSION.SDK_INT >= 26) Layout.Alignment.ALIGN_NORMAL
                else Layout.Alignment.ALIGN_NORMAL,
            )
            .setHyphenationFrequency(
                if (hyphenate) Layout.HYPHENATION_FREQUENCY_NORMAL else Layout.HYPHENATION_FREQUENCY_NONE,
            )
            .build()

        var lastLine = 0
        for (line in 0 until layout.lineCount) {
            if (layout.getLineBottom(line) <= heightPx) lastLine = line else break
        }
        var endExclusive = layout.getLineEnd(lastLine).coerceIn(cursor + 1, windowEnd)
        while (endExclusive > cursor + 1 && full[endExclusive - 1].isWhitespace()) endExclusive--
        pages += cursor until endExclusive
        cursor = endExclusive
    }
    return pages.ifEmpty { listOf(0 until len) }
}

/** Sets each line to [height] pixels, keeping the font's balance of room above and below. */
private class ExactLineHeight(private val height: Int) : LineHeightSpan {
    override fun chooseHeight(
        text: CharSequence,
        start: Int,
        end: Int,
        spanstartv: Int,
        lineHeight: Int,
        fm: Paint.FontMetricsInt,
    ) {
        val natural = fm.descent - fm.ascent
        if (natural <= 0 || height <= 0) return
        fm.descent = ceil(fm.descent * height.toDouble() / natural).toInt()
        fm.ascent = fm.descent - height
    }
}

/**
 * The part of [slice] a saved mark paints: its own locator range, so the same words standing
 * elsewhere on the page stay plain; an old mark with no locator falls back to its first match.
 */
internal fun savedMarkRange(slice: String, sliceStart: Int, locator: String?, quote: String): IntRange? {
    val saved = decodePagedOffset(locator)?.first
    val hit = saved ?: slice.indexOf(quote, 0, ignoreCase = true).takeIf { it >= 0 }?.plus(sliceStart)
        ?: return null
    val start = (hit - sliceStart).coerceIn(0, slice.length)
    val end = (hit + quote.length - sliceStart).coerceIn(0, slice.length)
    return if (end > start) start until end else null
}

/** Washes the words at [target] grey, as [strongly] as asked from 0 to 1. The marks they have stay under it. */
internal fun AnnotatedString.Builder.lightUp(slice: String, sliceStart: Int, target: TextTarget, strongly: Float) {
    val range = savedMarkRange(slice, sliceStart, target.locator, target.text.trim()) ?: return
    addStyle(SpanStyle(background = Color.Gray.copy(alpha = .5f * strongly)), range.first, range.last + 1)
}

/**
 * The page without the mark that is coming and with the line still under the sentence read before:
 * the letters [mark] covers, those of the sentence [before] and those of the one read [now].
 */
private class UnderPage(private val text: AnnotatedString, val mark: IntRange?, val before: IntRange?, val now: IntRange?) {
    private var laid: TextLayoutResult? = null

    /** Laid out just as the page itself is. */
    fun layout(measurer: TextMeasurer, page: TextLayoutInput): TextLayoutResult = laid ?: measurer.measure(
        text = text,
        style = page.style,
        overflow = page.overflow,
        softWrap = page.softWrap,
        maxLines = page.maxLines,
        placeholders = page.placeholders,
        constraints = page.constraints,
        layoutDirection = page.layoutDirection,
        density = page.density,
        fontFamilyResolver = page.fontFamilyResolver,
    ).also { laid = it }
}

private fun buildPagedAnnotatedString(
    document: PagedTextDocument,
    slice: String,
    sliceStart: Int,
    sliceEnd: Int,
    marks: List<ReaderAnnotation>,
    focus: TextTarget?,
    lit: Pair<TextTarget, Float>?,
    colorEnabled: Boolean,
    night: Boolean,
    speaking: Boolean,
): AnnotatedString = buildAnnotatedString {
    append(slice)
    document.blocks.forEachIndexed { index, block ->
        if (!block.isHeading) return@forEachIndexed
        val range = document.blockOffsets.getOrNull(index) ?: return@forEachIndexed
        val localStart = (range.first - sliceStart).coerceIn(0, slice.length)
        val localEnd = ((range.last + 1) - sliceStart).coerceIn(0, slice.length)
        if (localEnd > localStart) {
            addStyle(SpanStyle(fontWeight = FontWeight.Bold), localStart, localEnd)
        }
    }
    // A frame is no look of the letters: the page draws it round them.
    for (mark in marks) if (mark.style != "box") {
        val quote = mark.target.text.trim()
        if (quote.isEmpty()) continue
        // Only the saved range is painted. The same words can stand elsewhere on the page, and
        // an old mark with no range falls back to its first match here, never to every match.
        val range = savedMarkRange(slice, sliceStart, mark.target.locator, quote) ?: continue
        val style = if (mark.style == "strike") {
            SpanStyle(textDecoration = TextDecoration.LineThrough)
        } else if (mark.underline) {
            SpanStyle(textDecoration = TextDecoration.Underline)
        } else {
            val bg = if (highlightsInGrey) highlightGrey(mark.colorIndex) else if (colorEnabled && mark.colorIndex in 0..3) {
                when (mark.colorIndex) {
                    1 -> Color(0xFFB8CFE6)
                    3 -> Color(0xFFE6BFD0)
                    2 -> Color(0xFFBBD7C5)
                    else -> Color(0xFFF2DE9B)
                }
            } else {
                Color(0xFFD6D2C9)
            }
            // The light letters of a night page are lost on a light ground; there they turn dark.
            SpanStyle(background = bg, color = if (night) NIGHT_MARK_INK else Color.Unspecified)
        }
        addStyle(style, range.first, range.last + 1)
    }
    if (lit != null) lightUp(slice, sliceStart, lit.first, lit.second)
    val needle = focus?.text?.trim().orEmpty()
    if (needle.isNotEmpty() && (speaking || needle.length <= 200)) {
        val reach = focusRange(slice, needle, speaking)
        // Read aloud, the sentence is washed behind its words where colours show, and underlined on black-and-white e-ink.
        val style = if (speaking) {
            if (spokenMarkNow == SpokenMark.Line) SpanStyle(textDecoration = TextDecoration.Underline)
            else SpanStyle(background = spokenWash(night))
        }
        else SpanStyle(background = Color(0xFFCBC6BC), color = if (night) NIGHT_MARK_INK else Color.Unspecified, textDecoration = TextDecoration.Underline)
        if (reach != null) addStyle(style, reach.first, reach.last + 1)
    }
}

/** Where [needle] stands on the page. A sentence read aloud may run over the page's end; what is on this page of it counts. */
private fun focusRange(slice: String, needle: String, speaking: Boolean): IntRange? {
    if (needle.isEmpty()) return null
    val whole = slice.indexOf(needle, ignoreCase = true)
    return if (whole >= 0) whole until whole + needle.length else if (speaking) pagePart(slice, needle) else null
}

/** The part of [sentence] on a page: the page ends with its beginning, or begins with its end. */
internal fun pagePart(page: String, sentence: String): IntRange? {
    val end = page.trimEnd().length
    for (length in minOf(sentence.length, end) downTo 12) {
        if (page.regionMatches(end - length, sentence, 0, length)) return end - length until end
    }
    val start = page.length - page.trimStart().length
    for (length in minOf(sentence.length, page.length - start) downTo 12) {
        if (page.regionMatches(start, sentence, sentence.length - length, length)) return start until start + length
    }
    return null
}

private val NIGHT_MARK_INK = Color(0xFF1E1D1B)
private val SENTENCE_BREAKS = setOf('.', ',', ';', ':', '!', '?', '(', ')', '"', '\'', '“', '”')
