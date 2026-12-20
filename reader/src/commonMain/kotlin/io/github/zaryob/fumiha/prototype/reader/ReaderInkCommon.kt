package io.github.zaryob.fumiha.prototype.reader

import io.github.zaryob.fumiha.prototype.reader.resources.*

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.engine.InkSample
import io.github.zaryob.fumiha.engine.usesPressureWidth
import io.github.zaryob.fumiha.prototype.data.DemoBook
import io.github.zaryob.fumiha.prototype.data.InkProjection
import io.github.zaryob.fumiha.prototype.data.READER_INK_WIDTH
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.data.inkMultipliesOntoPage
import io.github.zaryob.fumiha.prototype.data.inkStrokeOpacity
import io.github.zaryob.fumiha.prototype.data.shapeDashIntervals
import io.github.zaryob.fumiha.prototype.ui.B
import io.github.zaryob.fumiha.prototype.ui.CardShape
import io.github.zaryob.fumiha.prototype.ui.CitationPill
import io.github.zaryob.fumiha.prototype.ui.HairlineStrong
import io.github.zaryob.fumiha.prototype.ui.Ink
import io.github.zaryob.fumiha.prototype.ui.InkSecondary
import io.github.zaryob.fumiha.prototype.ui.LocalDispatch
import io.github.zaryob.fumiha.prototype.ui.MirroredRow
import io.github.zaryob.fumiha.prototype.ui.NoteTemplateChoices
import io.github.zaryob.fumiha.prototype.ui.Paper
import io.github.zaryob.fumiha.prototype.ui.PaperInkPreview
import io.github.zaryob.fumiha.prototype.ui.PaperInkStroke
import io.github.zaryob.fumiha.prototype.ui.PaperLift
import io.github.zaryob.fumiha.prototype.ui.PaperTemplateSurface
import io.github.zaryob.fumiha.prototype.ui.percent
import io.github.zaryob.fumiha.prototype.ui.PillShape
import io.github.zaryob.fumiha.prototype.ui.T
import io.github.zaryob.fumiha.prototype.ui.action
import io.github.zaryob.fumiha.prototype.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.prototype.ui.pressureOutline
import io.github.zaryob.fumiha.prototype.ui.registerOverlayBounds
import io.github.zaryob.fumiha.prototype.ui.tr
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

internal data class StrokeData(
    val width: Float,
    val color: String,
    val points: List<InkSample>,
    val kind: String,
    val pageWidth: Float = 0f,
    val dash: String = "",
    val text: String = "",
)

val LocalNativeStylusInput = staticCompositionLocalOf { false }

/** Whether the device has a pen of its own: then only the pen draws, and a hand only taps. */
val LocalPenOnlyDrawing = staticCompositionLocalOf { false }

/**
 * The live note's writing pad: where it sits in the window, so the device's pen engine can write
 * into it, and whether the engine is doing so (then the pad leaves the pen to it).
 */
class LiveNotePad {
    var bounds by mutableStateOf<Rect?>(null)
    var nativePen by mutableStateOf(false)
    /** Which pad it is: "live" for the live note, "note" for a highlight's note card. */
    var prefix by mutableStateOf("live")
}

val LocalLiveNotePad = staticCompositionLocalOf<LiveNotePad?> { null }

/** Live hardware-stylus stroke preview rendered in Compose when native EPD overlay preview is disabled. */
data class NativeInkPreview(
    val tool: String,
    val shape: String,
    val width: Float,
    val color: String,
    val points: List<InkSample>,
)

val LocalNativeLiveInkPreview = staticCompositionLocalOf<State<NativeInkPreview?>?> { null }
val LocalMarkSnapper = staticCompositionLocalOf<((List<InkSample>, String) -> List<List<InkSample>>)? > { null }

@Composable
internal expect fun InkLayer(
    state: UiState,
    modifier: Modifier,
    split: Boolean = false,
    onFingerTap: ((Offset, Int) -> Unit)? = null,
)

@Composable
internal expect fun LiveNoteInkSurface(
    tool: String,
    color: Color,
    widthDp: Float,
    onCommit: (samples: List<InkSample>, erasing: Boolean) -> Unit,
)

@Composable
internal expect fun NotebookInkSurface(
    tool: String,
    color: Color,
    widthDp: Float,
    onStart: () -> Unit,
    onStroke: (samples: List<InkSample>, erasing: Boolean) -> Unit,
)

@Composable
internal expect fun rememberNotebookStrokeDrawer(): DrawScope.(
    kind: String,
    color: String,
    width: Float,
    samples: List<InkSample>,
    colorScreen: Boolean,
    sheetWidth: Float,
    sheetHeight: Float,
) -> Unit

internal fun DrawScope.displayPoint(paper: InkSample, projection: InkProjection?) = Offset(
    (projection?.left ?: 0f) + paper.x / READER_INK_WIDTH * (projection?.width ?: size.width),
    (projection?.top ?: 0f) + paper.y / io.github.zaryob.fumiha.prototype.data.READER_INK_HEIGHT * (projection?.height ?: size.height),
)

internal val monochromeInkWhitelist = setOf(
    "#000", "#000000", "#1E1D1B",
    "#555", "#555555",
    "#777", "#8C867C",
    "#FFF", "#FFFFFF", "#F2EFE9",
)

internal fun isWhiteInkHex(hex: String): Boolean = hex.uppercase() in setOf("#FFF", "#FFFFFF", "#F2EFE9")

internal fun isWhiteInkColor(color: Color): Boolean =
    color == Color.White || color == Color(0xFFF2EFE9)

internal fun bakedInkCount(strokes: List<StrokeData>, nightMode: Boolean): Int =
    if (nightMode) strokes.size else strokes.indexOfFirst { isWhiteInkHex(it.color) }.takeIf { it >= 0 } ?: strokes.size

internal fun resolveDisplayInkColor(hex: String, colorScreen: Boolean, nightMode: Boolean): Color {
    val upper = hex.trim().uppercase()
    val allowed = if (colorScreen || upper in monochromeInkWhitelist) swatch(hex) else Ink
    if (!nightMode) return allowed
    return when (upper) {
        "#000", "#000000", "#1E1D1B" -> Color(0xFFECEAE4)
        "#555", "#555555" -> Color(0xFFB8B5AE)
        else -> if (!colorScreen && upper !in monochromeInkWhitelist) Color(0xFFECEAE4) else allowed
    }
}

internal fun DrawScope.drawVectorStrokeEntry(
    entry: StrokeData,
    displayed: List<Pair<Offset, Float?>>,
    displayWidth: Float,
    color: Color,
    multiplyStroke: Boolean,
    effect: PathEffect?,
    shapeDash: PathEffect?,
    isLassoPreview: Boolean,
) {
    if (entry.kind == "fill" && displayed.size >= 3) {
        val fillPath = Path().apply {
            displayed.forEachIndexed { index, (point, _) ->
                if (index == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
            }
            close()
        }
        drawPath(
            fillPath,
            color,
            blendMode = if (multiplyStroke) BlendMode.Multiply else BlendMode.SrcOver,
        )
        return
    }
    val blendMode = if (multiplyStroke) BlendMode.Multiply else BlendMode.SrcOver
    if (usesPressureWidth(entry.kind) && displayed.any { it.second != null }) {
        drawPath(pressureOutline(displayed, displayWidth), color, blendMode = blendMode)
    } else if (displayed.size == 1) {
        drawCircle(color, displayWidth / 2f, displayed.first().first, blendMode = blendMode)
    } else {
        val line = Path().apply {
            displayed.forEachIndexed { index, (point, _) ->
                if (index == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
            }
        }
        drawPath(
            line,
            color,
            style = Stroke(
                width = displayWidth,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
                pathEffect = effect ?: shapeDash,
            ),
            blendMode = blendMode,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SplitPane(
    state: UiState, book: DemoBook, modifier: Modifier, horizontal: Boolean,
    comparisonContent: (@Composable (Modifier) -> Unit)? = null,
) {
    val mode = state.s("r.split")
    val template = state.noteTemplate()
    val notebooks = state.studyNotebooks()
    val activeNb = notebooks.firstOrNull { it.id == state.s("notes.active") } ?: notebooks.firstOrNull()
    val activeNbId = activeNb?.id.orEmpty()
    val title = when (mode) {
        "doc" -> if (state.catalog != null) state.s("r.compare.title")
            else "${book.t} · " + stringResource(Res.string.reader_page_short, state.i("r.page"))
        "other" -> tr("Başka belge seç")
        "translate" -> stringResource(Res.string.reader_split_translate)
        "text" -> activeNb?.title ?: stringResource(Res.string.reader_split_text, book.t)
        else -> activeNb?.title ?: stringResource(Res.string.reader_split_handwriting, book.t)
    }
    val dispatch = LocalDispatch.current
    val activeEntries = state.studyEntries().filter { it.noteId == activeNbId }
    val splitRatio = if (state.s("r.splitRatio") == "40") "40" else "50"
    val nextRatio = if (splitRatio == "40") "50" else "40"
    val draft = state.s("r.splitText.${book.id}")
    var addingNotebook by remember { mutableStateOf(false) }
    var newNotebookTitle by remember { mutableStateOf("") }
    LaunchedEffect(notebooks.size) {
        addingNotebook = false
        newNotebookTitle = ""
    }
    Column(
        modifier
            .registerOverlayBounds("splitPane")
            .background(PaperLift)
            .consumeBackgroundTaps()
            .drawBehind {
                val stroke = 1.5.dp.toPx()
                if (horizontal) drawLine(Ink, Offset(stroke / 2, 0f), Offset(stroke / 2, size.height), stroke)
                else drawLine(Ink, Offset(0f, stroke / 2), Offset(size.width, stroke / 2), stroke)
            }
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .clipToBounds()
            .testTag("reader-split-$mode"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    color = Ink,
                    fontFamily = if (mode == "text" || mode == "ink") FontFamily.Serif else FontFamily.SansSerif,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                )
                if (mode == "text" || mode == "ink") {
                    Text(
                        "${book.t} · " + stringResource(Res.string.reader_page_short, state.i("r.page")),
                        color = InkSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (mode == "text" || mode == "ink") {
                T(
                    stringResource(if (splitRatio == "40") Res.string.reader_split_ratio_60_40 else Res.string.reader_split_ratio_50_50),
                    "set:r.splitRatio:$nextRatio",
                    horizontalPadding = 10.dp,
                    fontSize = 14,
                )
                // Two plain buttons; the chosen one carries the frame. A rounded grey case around them
                // drew over the inner frame and left half a curve beside "Metin".
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    T("Metin", "set:r.split:text", selected = mode == "text", horizontalPadding = 10.dp, fontSize = 14)
                    T("Çizim", "set:r.split:ink", selected = mode == "ink", horizontalPadding = 10.dp, fontSize = 14)
                }
                T("Tam Not", "go:notes", horizontalPadding = 10.dp, fontSize = 14)
            }
            val close = if (state.catalog != null && mode in listOf("doc", "other")) "compare:close" else "set:r.split:null"
            T("Kapat", close, horizontalPadding = 10.dp, fontSize = 14)
        }
        if (mode == "text" || mode == "ink") {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (notebooks.isNotEmpty()) {
                    io.github.zaryob.fumiha.prototype.ui.NotebookPicker(
                        notebooks.map { it.id to it.title }, activeNbId, { dispatch("noteSelect:$it") }, fontSize = 13,
                    )
                }
                Row(
                    Modifier
                        .clip(PillShape)
                        .background(if (addingNotebook) Ink else Paper)
                        .border(1.dp, if (addingNotebook) Ink else HairlineStrong, PillShape)
                        .clickable(role = Role.Button) { addingNotebook = !addingNotebook }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        stringResource(Res.string.reader_split_new_notebook),
                        color = if (addingNotebook) Paper else InkSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Box(Modifier.width(1.dp).height(18.dp).background(HairlineStrong))
                NoteTemplateChoices.forEach { (id, label) ->
                    val selected = id == template
                    Row(
                        Modifier
                            .clip(PillShape)
                            .background(if (selected) Ink else Paper)
                            .border(1.dp, if (selected) Ink else HairlineStrong, PillShape)
                            .action("noteTemplate:$id")
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                    ) {
                        Text(tr(label), color = if (selected) Paper else InkSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (addingNotebook) {
                MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReaderField(
                        value = newNotebookTitle,
                        onChange = { newNotebookTitle = it.take(60) },
                        label = stringResource(Res.string.reader_split_notebook_hint),
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                    T(
                        stringResource(Res.string.reader_split_notebook_add),
                        action = "noteCreate:$newNotebookTitle",
                        disabled = newNotebookTitle.isBlank(),
                        selected = newNotebookTitle.isNotBlank(),
                        horizontalPadding = 10.dp,
                        fontSize = 12,
                    )
                }
            }
        }
        when (mode) {
            "text" -> {
                PaperTemplateSurface(
                    template = template,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                ) {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (activeEntries.isNotEmpty()) {
                            activeEntries.forEach { entry ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(Modifier.width(2.5.dp).heightIn(min = 34.dp).background(Ink))
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (entry.quote.isNotBlank()) {
                                            Text(
                                                "“${entry.quote}”",
                                                color = Ink,
                                                fontFamily = FontFamily.Serif,
                                                fontSize = 14.sp,
                                                lineHeight = 20.sp,
                                            )
                                        }
                                        if (entry.bookTitle.isNotBlank() || entry.page > 0) {
                                            val targetBook = entry.bookKey ?: entry.bookId?.toString() ?: book.id.toString()
                                            val citeBook = entry.bookTitle.takeIf { it.isNotBlank() }?.let { "$it · " }.orEmpty()
                                            CitationPill(
                                                label = "↳ $citeBook${entry.citation.ifEmpty { "S. ${entry.page.coerceAtLeast(1)}" }}",
                                                action = "noteCiteJump:${entry.noteId}:$targetBook:${entry.page.coerceAtLeast(1)}:${entry.id}",
                                                emphasized = false,
                                            )
                                        }
                                        if (entry.body.isNotBlank()) {
                                            Text(entry.body, color = InkSecondary, fontSize = 14.sp, lineHeight = 20.sp)
                                        }
                                        if (entry.inkStrokes.isNotEmpty()) {
                                            PaperTemplateSurface(
                                                template = template,
                                                surfaceColor = Paper,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(110.dp)
                                                    .clip(CardShape)
                                                    .border(0.75.dp, HairlineStrong, CardShape),
                                            ) {
                                                PaperInkPreview(
                                                    strokes = entry.inkStrokes.map { PaperInkStroke(it.w, it.c, it.pts, it.paperAspect) },
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Column(
                            Modifier.fillMaxWidth().padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ReaderField(
                                value = draft,
                                onChange = { dispatch("splittext:$it") },
                                label = stringResource(Res.string.reader_split_note_hint, state.i("r.page")),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                                singleLine = false,
                            )
                            if (draft.isNotBlank() && activeNbId.isNotEmpty()) {
                                MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    T(
                                        "Deftere ekle", "noteAddEntry:$activeNbId:$draft", selected = true,
                                        disabled = state.b("r.splitSaving.${book.id}"), horizontalPadding = 12.dp, fontSize = 13,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            "translate" -> {
                val langs = listOf("en", "tr", "de", "fr", "es", "it", "ja", "ru", "ar", "zh")
                val src = state.s("r.translate.src", "en").ifBlank { "en" }
                val dst = state.s("r.translate.dst", "tr").ifBlank { "tr" }
                val status = state.s("r.translate.status")
                val result = state.s("r.translate.text")
                val missingModels = state.s("r.translate.missing")
                val unsupportedLang = state.s("r.translate.unsupportedLang")
                var pickingSide by remember { mutableStateOf<String?>(null) }
                MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    T(
                        "${src.uppercase()} ▾",
                        action = "",
                        selected = pickingSide == "src",
                        horizontalPadding = 12.dp,
                        fontSize = 13,
                        modifier = Modifier.clickable(role = Role.Button) {
                            pickingSide = if (pickingSide == "src") null else "src"
                        },
                    )
                    T("⇄", "translateSwap", horizontalPadding = 10.dp, fontSize = 13)
                    T(
                        "${dst.uppercase()} ▾",
                        action = "",
                        selected = pickingSide == "dst",
                        horizontalPadding = 12.dp,
                        fontSize = 13,
                        modifier = Modifier.clickable(role = Role.Button) {
                            pickingSide = if (pickingSide == "dst") null else "dst"
                        },
                    )
                    Spacer(Modifier.weight(1f))
                    B("refresh", stringResource(Res.string.reader_translate_refresh), "translatePage", io = true)
                }
                val side = pickingSide
                if (side != null) {
                    val activeCode = if (side == "src") src else dst
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        langs.forEach { code ->
                            Box(
                                Modifier
                                    .border(if (activeCode == code) 1.5.dp else 1.dp, if (activeCode == code) Ink else HairlineStrong, CardShape)
                                    .background(if (activeCode == code) Ink else Paper, CardShape)
                                    .clickable(role = Role.Button) {
                                        pickingSide = null
                                        dispatch("translateLang:$side:$code")
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    code.uppercase(),
                                    color = if (activeCode == code) Paper else Ink,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
                if (unsupportedLang.isNotBlank()) {
                    Caption(stringResource(Res.string.reader_translate_unsupported_lang, unsupportedLang.uppercase()))
                }
                val statusMessage = when (status) {
                    "need_model" -> stringResource(Res.string.reader_translate_need_model, missingModels.ifBlank { "${src.uppercase()} / ${dst.uppercase()}" })
                    "same_lang" -> stringResource(Res.string.reader_translate_same_lang, src.uppercase())
                    "downloading" -> stringResource(Res.string.reader_translate_downloading)
                    "translating" -> stringResource(Res.string.reader_translate_working)
                    "empty" -> stringResource(Res.string.reader_translate_empty)
                    "error" -> state.s("r.translate.error").ifBlank { stringResource(Res.string.reader_translate_error) }
                    else -> ""
                }
                if (statusMessage.isNotEmpty()) {
                    Caption(statusMessage)
                }
                if (status == "need_model") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        T(stringResource(Res.string.reader_translate_download_wifi), "translateDownload:wifi", selected = true, horizontalPadding = 12.dp, fontSize = 13)
                        T(stringResource(Res.string.reader_translate_download_any), "translateDownload:any", horizontalPadding = 12.dp, fontSize = 13)
                    }
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                    if (result.isNotBlank()) {
                        Text(
                            result,
                            color = Ink,
                            fontFamily = FontFamily.Serif,
                            fontSize = 16.sp,
                            lineHeight = 25.sp,
                        )
                    }
                }
            }
            "doc" -> if (state.catalog != null) {
                val page = state.i("r.compare.page", 1)
                val total = state.i("r.compare.total")
                if (total > 0) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        B("left", stringResource(Res.string.reader_compare_previous), "compareTurn:-1", disabled = page == 1, io = true)
                        PageNumber(page, total, stringResource(Res.string.reader_compare_page), "compareJump")
                        Caption("/ $total")
                        B("right", stringResource(Res.string.reader_compare_next), "compareTurn:1", disabled = page == total, io = true)
                        B("bookmark", stringResource(Res.string.reader_compare_bookmark), "compareBookmark",
                            selected = page in state.ints("r.compare.bookmarks"), io = true)
                        T(stringResource(Res.string.reader_previous_position), "compareReturn", disabled = state.i("r.compare.previous") <= 0)
                    }
                    comparisonContent?.invoke(Modifier.weight(1f).fillMaxWidth())
                } else if (state.b("r.compare.error")) {
                    Caption(stringResource(Res.string.reader_compare_error))
                } else if (state.b("r.compare.loading")) {
                    Caption(stringResource(Res.string.reader_opening))
                }
            } else {
                val paragraphs = stringArrayResource(Res.array.reader_body)
                Text(paragraphs.drop(3).joinToString("\n"), Modifier.weight(1f), style = TextStyle(
                    color = Ink, fontFamily = FontFamily.Serif, fontSize = 16.sp, lineHeight = 24.sp,
                    textAlign = TextAlign.Justify, textIndent = TextIndent(19.sp),
                ))
            }
            "other" -> if (state.catalog != null) {
                val candidates = state.books.filter { it.f == "PDF" && it.id != book.id }
                if (candidates.isEmpty()) Caption(stringResource(Res.string.reader_compare_no_pdf))
                LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("comparison-catalog")) {
                    items(candidates, key = { it.id }) { candidate ->
                        EntryRow(candidate.t, candidate.a, "compare:${candidate.id}", "open")
                    }
                }
            } else state.recent.filter { it.id != book.id }.take(6).forEach {
                EntryRow(
                    it.t,
                    percent(it.p),
                    if (state.catalog != null) "open:${it.id}" else "stub:“${it.t}” yan bölmede açılır",
                    "open",
                )
            }
            else -> {
                PaperTemplateSurface(
                    template = template,
                    modifier = Modifier.weight(1f).fillMaxWidth().clip(CardShape).border(1.dp, HairlineStrong, CardShape).clipToBounds(),
                ) {
                    InkLayer(state, Modifier.fillMaxSize(), split = true)
                }
                Caption(tr("Kalemle yaz. Kalem çubuğundaki araçlar bu bölmede de geçerli."))
            }
        }
    }
}



