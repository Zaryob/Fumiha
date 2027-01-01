package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.drawRisenLine
import io.github.zaryob.fumiha.core.ui.castsShadow
import io.github.zaryob.fumiha.core.ui.motionSpec
import io.github.zaryob.fumiha.core.ui.TitleFont
import io.github.zaryob.fumiha.core.ui.drawIntoEdges
import io.github.zaryob.fumiha.core.ui.drawRisen
import io.github.zaryob.fumiha.reader.resources.*

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.animation.core.animate
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.chapterHeading
import io.github.zaryob.fumiha.core.ui.B
import io.github.zaryob.fumiha.core.ui.Choice
import io.github.zaryob.fumiha.core.ui.Control
import io.github.zaryob.fumiha.core.ui.ControlShape
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkTertiary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperLift
import io.github.zaryob.fumiha.core.ui.Segment
import io.github.zaryob.fumiha.core.ui.SheetTopShape
import io.github.zaryob.fumiha.core.ui.parsePaperInkColor
import io.github.zaryob.fumiha.core.ui.plane
import io.github.zaryob.fumiha.core.ui.ruleColour
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.uppercaseLocalized
import kotlinx.coroutines.launch

internal const val PageCount = 312
@Composable
internal fun chapterLabel(state: UiState, page: Int): String {
    val heading = chapterHeading(state.document.chapters, page) ?: return ""
    return if (heading.title.isEmpty()) stringResource(Res.string.reader_chapter_number, heading.number)
    else stringResource(Res.string.reader_chapter, heading.number, heading.title)
}

/**
 * How far a sheet has been pulled down by its head, in pixels. A sheet that stands where this is
 * given follows the finger; one that is not given it keeps the pull to its head alone.
 */
@Stable
internal class SheetPull {
    var pulled by mutableFloatStateOf(0f)
        internal set
}

internal val LocalSheetPull = compositionLocalOf<SheetPull?> { null }

/** The sheet itself, moving down as its head is pulled; see [pulledDownTo]. */
internal fun Modifier.followsPull(): Modifier = composed {
    val pull = LocalSheetPull.current
    graphicsLayer { translationY = pull?.pulled ?: 0f }
}

/**
 * A page of a phone's menu put away by its head: held and pulled down, the page follows the finger,
 * and past a finger's reach it is shut, as a sheet is. Pulled less than that, it goes back up. The
 * list under it keeps its own scrolling.
 */
internal fun Modifier.pulledDownTo(close: String?): Modifier = if (close == null) this else composed {
    val dispatch = LocalDispatch.current
    val pull = LocalSheetPull.current
    val scope = rememberCoroutineScope()
    val spec = motionSpec<Float>()
    var local by remember { mutableStateOf(0f) }
    val reach = with(LocalDensity.current) { 96.dp.toPx() }
    fun offset() = pull?.pulled ?: local
    fun put(value: Float) {
        local = value
        if (pull != null) pull.pulled = value
    }
    fun backUp() {
        if (offset() <= 0f) return
        scope.launch { animate(offset(), 0f, animationSpec = spec) { value, _ -> put(value) } }
    }
    pointerInput(close) {
        detectVerticalDragGestures(
            onDragStart = { put(0f) },
            onDragEnd = { if (offset() > reach) dispatch(close) else backUp() },
            onDragCancel = { backUp() },
        ) { change, by -> change.consume(); put((offset() + by).coerceAtLeast(0f)) }
    }
}
internal data class Tool(val key: String, val icon: String, val label: String)
internal val quickTools = listOf(
    Tool("pen", "pen", "El yazısı"), Tool("eraser", "eraser", "Silgi"),
    Tool("gest", "hand", "Hareketler"), Tool("touchx", "nohand", "Dokunma"),
    Tool("menu", "menu", "Menü"), Tool("bm", "bookmark", "Yer imi"),
    Tool("toc", "toc", "İçindekiler"), Tool("prev", "left", "Önceki sayfa"),
    Tool("next", "right", "Sonraki sayfa"), Tool("zoomsel", "zin", "Seçimi yakınlaştır"),
    Tool("zoomreset", "layout", "Sığdır"), Tool("refresh", "refresh", "Tam yenileme"),
    Tool("tts", "speak", "Sesli oku"), Tool("rotate", "rotate", "Döndür"),
    Tool("backpos", "undo", "Geri dön"), Tool("find", "search", "Kitapta ara"),
    Tool("fminus", "fminus", "Yazı küçült"), Tool("fplus", "fplus", "Yazı büyüt"),
    Tool("auto", "auto", "Otomatik çevir"),
    Tool("shot", "crop", "Ekran görüntüsü"),
    Tool("prevch", "prevch", "Önceki bölüm"), Tool("nextch", "nextch", "Sonraki bölüm"),
    Tool("progress", "progress", "İlerleme"), Tool("look", "aa", "Görünüm"),
    Tool("notebook", "notes", "Çalışma defteri"),
    Tool("display", "contrast", "Ekran"), Tool("refreshpanel", "refresh", "Yenileme modu"),
    Tool("night", "sleep", "Gece modu"),
)
internal val zoneActions = linkedMapOf(
    "next" to "Sonraki sayfa", "prev" to "Önceki sayfa", "nextch" to "Sonraki bölüm",
    "prevch" to "Önceki bölüm", "menu" to "Menü", "bm" to "Yer imi",
    "toc" to "İçindekiler", "goto" to "Sayfaya git", "backpos" to "Önceki konum",
    "fplus" to "Yazı büyüt", "fminus" to "Yazı küçült", "tts" to "Sesli okuma",
    "refresh" to "Tam yenileme", "notebook" to "Çalışma defteri", "none" to "Hiçbiri",
)

/** The upper edge of a menu, a panel or a card that rises over the page; see [drawRisen]. */
internal fun Modifier.risenEdge(thickness: Dp = 1.dp): Modifier = drawIntoEdges { reach ->
    if (castsShadow) drawRisen(reach) else drawRisenLine(thickness)
}

/** The rule at the head of a part of the reader: thin grey on a tablet, ink elsewhere. */
@Composable
internal fun Modifier.topRule(thickness: Dp = 1.dp, color: Color = ruleColour()): Modifier = drawBehind {
    val line = thickness.toPx()
    drawLine(color, Offset(0f, line / 2), Offset(size.width, line / 2), line)
}

/** The rule at the foot of a part of the reader: thin grey on a tablet, ink elsewhere. */
@Composable
internal fun Modifier.bottomRule(thickness: Dp = 1.dp, color: Color = ruleColour()): Modifier = drawWithContent {
    drawContent()
    val line = thickness.toPx()
    drawLine(color, Offset(0f, size.height - line / 2), Offset(size.width, size.height - line / 2), line)
}

@Composable
internal fun ReaderHeading(
    title: String,
    modifier: Modifier = Modifier,
    backLabel: String = "Geri",
    action: String = "back",
    detail: String = "",
    right: String = "",
) {
    MirroredRow(
        modifier.fillMaxWidth().height(64.dp).background(Paper).bottomRule().padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        B("back", backLabel, action, io = true)
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = Ink,
                fontFamily = TitleFont,
                fontWeight = FontWeight.Bold,
                fontSize = if (detail.isEmpty()) 26.sp else 19.sp,
                lineHeight = if (detail.isEmpty()) 32.sp else 24.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (detail.isNotEmpty()) Caption(detail)
        }
        if (right.isNotEmpty()) Caption(right)
    }
}

@Composable
internal fun Caption(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, fontSize = 14.sp, fontWeight = FontWeight.Medium)
}

@Composable
internal fun SmallHeading(label: String, modifier: Modifier = Modifier) {
    Text(uppercaseLocalized(tr(label)), modifier, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.7.sp)
}

@Composable
internal fun ReaderCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .background(Paper)
            .risenEdge(1.5.dp)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
internal fun StateSegment(
    path: String,
    current: String,
    vararg options: Pair<String, String>,
    modifier: Modifier = Modifier,
    equalWidths: Boolean = true,
) {
    Segment(options.map { (value, label) -> Choice(label, "set:$path:$value", value == current) }, modifier, equalWidths)
}

@Composable
internal fun StateSegment(
    state: UiState,
    path: String,
    vararg options: Pair<String, String>,
    modifier: Modifier = Modifier,
    equalWidths: Boolean = true,
) = StateSegment(path, state.s(path), *options, modifier = modifier, equalWidths = equalWidths)

@Composable
internal fun ReaderControl(
    state: UiState,
    path: String,
    label: String,
    min: Double,
    max: Double,
    step: Double,
    unit: String = "",
) {
    val dispatch = LocalDispatch.current
    val tone = path.substringAfterLast('.').takeIf { path in listOf("r.pdf.contrast", "r.pdf.enh", "r.pdf.bleach", "r.pdf.sharpen", "r.pdf.watermark") }
    // The weight of type is told in words: 400 says nothing to a reader.
    val weights = if (path == "r.f.weight") listOf("İnce", "Normal", "Orta", "Yarı kalın", "Kalın", "Çok kalın").map { tr(it) } else null
    Control(path, label, state.n(path), min, max, step, unit = unit, modifier = Modifier.fillMaxWidth(),
        valueWords = weights?.let { names -> { value -> names[((value - 300.0) / 100.0).toInt().coerceIn(0, names.lastIndex)] } },
        onPreview = tone?.let { key -> { value -> dispatch("pdfTonePreview:$key:${value?.toInt()?.toString().orEmpty()}") } })
}


@Composable
internal fun ReaderField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    number: Boolean = false,
    /** The field's ground where it is not the usual one: see [plane]. */
    ground: Modifier? = null,
    onDone: () -> Unit = {},
) {
    val localLabel = tr(label)
    val focus = LocalFocusManager.current
    val style = TextStyle(color = Ink, fontSize = 16.sp, lineHeight = 22.sp)
    var input by remember { mutableStateOf(TextFieldValue(value)) }
    if (input.text != value) SideEffect { input = input.copy(text = value) }
    BasicTextField(
        input,
        { next ->
            val changed = next.text != input.text
            input = next
            if (changed) onChange(next.text)
        },
        modifier
            .heightIn(min = 48.dp)
            .then(ground ?: Modifier.plane())
            .semantics { contentDescription = localLabel },
        textStyle = style,
        cursorBrush = SolidColor(Ink),
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (number) KeyboardType.Number else KeyboardType.Text,
            imeAction = if (singleLine) ImeAction.Done else ImeAction.Default,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone(); focus.clearFocus() }),
        decorationBox = { inner ->
            Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart) {
                if (value.isEmpty() && !number) Text(localLabel, style = style.copy(color = InkTertiary))
                inner()
            }
        },
    )
}

@Composable
internal fun PageNumber(page: Int, maxPage: Int = PageCount, label: String = "Sayfa", command: String = "set:r.page") {
    val dispatch = LocalDispatch.current
    var value by remember(page) { mutableStateOf(page.toString()) }
    ReaderField(value, { value = it.filter(Char::isDigit).take(maxPage.toString().length) }, label, Modifier.width(76.dp), number = true) {
        value.toIntOrNull()?.let { dispatch("$command:${it.coerceIn(1, maxPage)}") }
    }
}

internal fun swatch(value: String): Color = parsePaperInkColor(value, Ink)
