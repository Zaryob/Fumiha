package io.github.zaryob.fumiha

import android.graphics.Bitmap
import android.graphics.Typeface
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.prototype.data.PAGE_MARGIN_BOTTOM_DEFAULT
import io.github.zaryob.fumiha.prototype.data.PAGE_MARGIN_TOP_DEFAULT
import io.github.zaryob.fumiha.prototype.data.PAGE_MARGIN_VERTICAL_MAX
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.data.touchZoneIndex
import io.github.zaryob.fumiha.prototype.reader.PdfFigureBox
import io.github.zaryob.fumiha.prototype.ui.Ink
import io.github.zaryob.fumiha.prototype.ui.InkSecondary
import io.github.zaryob.fumiha.prototype.ui.MirroredRow
import io.github.zaryob.fumiha.prototype.ui.Paper
import io.github.zaryob.fumiha.prototype.ui.T
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class PdfReflowState(
    val page: Int,
    val pages: Int,
    val loading: Boolean = true,
    val ocrRunning: Boolean = false,
    val content: ReflowPage? = null,
    val failed: Boolean = false,
)

@Composable
internal fun PdfReflowPage(
    document: PdfDocument,
    reflow: PdfReflowState?,
    state: UiState,
    dispatch: (String) -> Unit,
    onPageDisplayed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val fontKey = state.s("r.f.family", "serif")
    val customPath = state.s("r.f.customPath")
    val encodedFaces = state.s("r.f.customFaces")
    val fontSize = state.n("r.f.size", 19.0).coerceIn(12.0, 36.0).toFloat()
    val weightNum = state.n("r.f.weight", 400.0).roundToInt().coerceIn(300, 800)
    val lineMult = state.n("r.f.line", 1.55).coerceIn(1.0, 2.2).toFloat()
    val marginDp = state.n("r.f.margin", PHONE_MARGIN_DEFAULT).coerceIn(8.0, 140.0).dp
    // Until a margin is chosen its value is 0: the page keeps the padding it had before these
    // margins existed, so the update moves no text.
    val legacyVertPadDp = maxOf(22.dp, marginDp * 0.65f)
    val topPadDp = state.n("r.f.marginTop", PAGE_MARGIN_TOP_DEFAULT)
        .takeIf { it > 0.0 }?.coerceIn(0.0, PAGE_MARGIN_VERTICAL_MAX)?.dp ?: legacyVertPadDp
    val bottomPadDp = state.n("r.f.marginBottom", PAGE_MARGIN_BOTTOM_DEFAULT)
        .takeIf { it > 0.0 }?.coerceIn(0.0, PAGE_MARGIN_VERTICAL_MAX)?.dp ?: legacyVertPadDp
    val hyphenate = state.b("r.a.hyph", true)
    val alignSetting = state.s("r.a.align", EpubAutoAlignment.AUTO)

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

    val activePage = state.i("r.page", 1)
    LaunchedEffect(document, reflow?.page, reflow?.loading) {
        if (reflow != null && !reflow.loading && reflow.page == activePage) {
            onPageDisplayed()
        }
    }

    val currentTouch by rememberUpdatedState(state.readerTouchEnabled())
    val currentZones by rememberUpdatedState(state.strings("zones"))
    val currentMenu by rememberUpdatedState(state.b("r.menu"))

    BoxWithConstraints(modifier.fillMaxSize().background(pageBackground), contentAlignment = Alignment.TopCenter) {
        val viewportHeightPx = with(density) { maxHeight.toPx() }
        val pageContent = reflow?.content
        val isWide = maxWidth >= 520.dp
        val hasTurkish = remember(pageContent) {
            pageContent?.items?.any { item ->
                when (item) {
                    is ReflowItem.Heading -> PdfReflow.looksTurkish(item.text)
                    is ReflowItem.Paragraph -> PdfReflow.looksTurkish(item.text)
                    is ReflowItem.Figure -> false
                }
            } == true
        }
        val textAlign = when (alignSetting) {
            EpubAutoAlignment.LEFT -> TextAlign.Left
            EpubAutoAlignment.JUSTIFY -> TextAlign.Justify
            else -> if (hyphenate && (hasTurkish || isWide)) TextAlign.Justify else TextAlign.Left
        }
        val textHyphens = if (hyphenate) Hyphens.Auto else Hyphens.None

        val emptyTapModifier = Modifier.pointerInput(Unit) {
            detectTapGestures { at ->
                if (!currentTouch) return@detectTapGestures
                if (currentMenu) dispatch("menu:false")
                else dispatch("zone:${touchZoneIndex(at.x / size.width, at.y / size.height)}")
            }
        }

        when {
            reflow == null || (reflow.loading && pageContent == null) -> {
                Box(Modifier.fillMaxSize().then(emptyTapModifier).padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.tools_pdf_text_working), color = pageTextColor, fontSize = 16.sp)
                }
            }
            reflow.ocrRunning -> {
                Box(Modifier.fillMaxSize().then(emptyTapModifier).padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.tools_reflow_ocr_running), color = pageTextColor, fontSize = 16.sp)
                }
            }
            reflow.failed -> {
                ReflowEmptyCard(
                    title = stringResource(R.string.tools_pdf_text_error),
                    body = null,
                    primaryLabel = stringResource(R.string.tools_pdf_text_retry),
                    primaryAction = "pdfReflowRetry",
                    secondaryLabel = stringResource(R.string.tools_reflow_back_original),
                    secondaryAction = "pdfReflowBack",
                    textColor = pageTextColor,
                    background = pageBackground,
                    modifier = emptyTapModifier,
                    dispatch = dispatch,
                )
            }
            pageContent == null || pageContent.emptyNeedsOcr -> {
                val alreadyOcred = pageContent?.recognized == true
                ReflowEmptyCard(
                    title = if (alreadyOcred) stringResource(R.string.tools_reflow_empty_after_ocr)
                    else stringResource(R.string.tools_reflow_needs_ocr_title),
                    body = if (alreadyOcred) null else stringResource(R.string.tools_reflow_needs_ocr_body),
                    primaryLabel = if (alreadyOcred) null else stringResource(R.string.tools_reflow_ocr_button),
                    primaryAction = "pdfReflowOcr",
                    secondaryLabel = stringResource(R.string.tools_reflow_back_original),
                    secondaryAction = "pdfReflowBack",
                    textColor = pageTextColor,
                    background = pageBackground,
                    modifier = emptyTapModifier,
                    dispatch = dispatch,
                )
            }
            else -> {
                val scrollState = remember(reflow.page) { androidx.compose.foundation.ScrollState(0) }
                Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(reflow.page) {
                            detectTapGestures { at ->
                                if (!currentTouch) return@detectTapGestures
                                if (currentMenu) {
                                    dispatch("menu:false")
                                    return@detectTapGestures
                                }
                                val zone = touchZoneIndex(at.x / size.width, at.y / size.height)
                                val action = currentZones.getOrNull(zone).orEmpty()
                                val step = (viewportHeightPx * 0.88f).coerceAtLeast(120f)
                                when (action) {
                                    "next", "turn:1" -> {
                                        if (scrollState.canScrollForward) scope.launch { scrollState.animateScrollBy(step) }
                                        else dispatch("turn:1")
                                    }
                                    "prev", "turn:-1" -> {
                                        if (scrollState.canScrollBackward) scope.launch { scrollState.animateScrollBy(-step) }
                                        else dispatch("turn:-1")
                                    }
                                    else -> dispatch("zone:$zone")
                                }
                            }
                        }
                        .verticalScroll(scrollState),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    SelectionContainer {
                        Column(
                            Modifier
                                .widthIn(max = 720.dp)
                                .fillMaxWidth()
                                .padding(start = marginDp, top = topPadDp, end = marginDp, bottom = bottomPadDp),
                            verticalArrangement = Arrangement.spacedBy((fontSize * 0.72f).dp),
                        ) {
                            pageContent.items.forEach { item ->
                                when (item) {
                                    is ReflowItem.Heading -> {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = PdfReflow.displayText(item.text, hyphenate),
                                            color = pageTextColor,
                                            style = TextStyle(
                                                fontFamily = composeFont,
                                                fontSize = (fontSize * 1.25f).sp,
                                                lineHeight = (fontSize * 1.25f * lineMult).sp,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = TextAlign.Start,
                                                hyphens = textHyphens,
                                            ),
                                        )
                                    }
                                    is ReflowItem.Paragraph -> {
                                        Text(
                                            text = PdfReflow.displayText(item.text, hyphenate),
                                            color = pageTextColor,
                                            style = TextStyle(
                                                fontFamily = composeFont,
                                                fontSize = fontSize.sp,
                                                lineHeight = (fontSize * lineMult).sp,
                                                fontWeight = FontWeight(weightNum),
                                                textAlign = textAlign,
                                                hyphens = textHyphens,
                                            ),
                                        )
                                    }
                                    is ReflowItem.Figure -> {
                                        ReflowFigure(page = reflow.page, bounds = item.bounds) { bounds ->
                                            document.renderFigure(reflow.page, bounds)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReflowEmptyCard(
    title: String,
    body: String?,
    primaryLabel: String?,
    primaryAction: String,
    secondaryLabel: String,
    secondaryAction: String,
    textColor: Color,
    background: Color,
    modifier: Modifier = Modifier,
    dispatch: (String) -> Unit,
) {
    val cardBg = if (background == Color(0xFF141414)) Color(0xFF1E1E1E) else Paper
    val cardInk = if (background == Color(0xFF141414)) textColor else Ink
    val cardSecondary = if (background == Color(0xFF141414)) textColor.copy(alpha = 0.78f) else InkSecondary
    Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .background(cardBg)
                .border(1.5.dp, cardInk)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, color = cardInk, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (body != null) {
                Text(body, color = cardSecondary, fontSize = 14.sp, lineHeight = 20.sp)
            }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (primaryLabel != null) {
                    T(primaryLabel, primaryAction, Modifier.fillMaxWidth(), selected = true)
                }
                T(secondaryLabel, secondaryAction, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun ReflowFigure(page: Int, bounds: PageBox, render: suspend (PageBox) -> Bitmap?) {
    val bitmap by produceState<Bitmap?>(null, page, bounds) {
        value = withContext(Dispatchers.IO) {
            try {
                render(bounds)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
        }
    }
    val ratio = if (bounds.height > 0f) bounds.width / bounds.height else 1.5f
    PdfFigureBox(ratio, bitmap?.asImageBitmap())
}
