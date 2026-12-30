package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.state.notebookInkColor
import io.github.zaryob.fumiha.core.ui.parsePaperInkColor
import io.github.zaryob.fumiha.core.ui.NightLook
import androidx.compose.ui.graphics.luminance
import io.github.zaryob.fumiha.reader.resources.*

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
import io.github.zaryob.fumiha.ink.StrokeData
import io.github.zaryob.fumiha.engine.usesPressureWidth
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.InkProjection
import io.github.zaryob.fumiha.state.READER_INK_WIDTH
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.inkMultipliesOntoPage
import io.github.zaryob.fumiha.state.inkStrokeOpacity
import io.github.zaryob.fumiha.state.shapeDashIntervals
import io.github.zaryob.fumiha.core.ui.B
import io.github.zaryob.fumiha.core.ui.CardShape
import io.github.zaryob.fumiha.core.ui.CitationPill
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.greyFor
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.NoteTemplateChoices
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperInkPreview
import io.github.zaryob.fumiha.core.ui.PaperInkStroke
import io.github.zaryob.fumiha.core.ui.PaperLift
import io.github.zaryob.fumiha.core.ui.PaperTemplateSurface
import io.github.zaryob.fumiha.core.ui.percent
import io.github.zaryob.fumiha.core.ui.PillShape
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.ink.pressureOutline
import io.github.zaryob.fumiha.core.ui.registerOverlayBounds
import io.github.zaryob.fumiha.core.ui.tr
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource


val LocalNativeStylusInput = staticCompositionLocalOf { false }

/** Whether the page is a view of the system's that moves by itself when it is turned, as on iPhone: it cannot be pictured from here. */
val LocalPageTurnsItself = staticCompositionLocalOf { false }

/**
 * Whether a finger writes beside a pen the device draws itself: on a BOOX, while the pen bar is open
 * and the touch lock is off. The bar folds as the pen nears the page, so a hand resting on the page
 * while the pen writes leaves nothing.
 */
val LocalFingerBesidePen = androidx.compose.runtime.compositionLocalOf { false }

/** Whether the device has a pen of its own: then only the pen draws, and a hand only taps. */
val LocalPenOnlyDrawing get() = io.github.zaryob.fumiha.ink.LocalPenOnlyDrawing

/**
 * The live note's writing pad: where it sits in the window, so the device's pen engine can write
 * into it, and whether the engine is doing so (then the pad leaves the pen to it).
 */
class LiveNotePad {
    var bounds by mutableStateOf<Rect?>(null)
    /** The whole pad, of which [bounds] is what can be seen: its ink is laid out over all of it. */
    var place by mutableStateOf<Rect?>(null)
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
    onFingerTap: ((Offset, Int) -> Unit)? = null,
    /**
     * A notebook beside the book has its pen picked: the shared pen writes on this page too, from
     * the stylus alone, while a finger keeps turning pages and selecting text.
     */
    sharedPen: Boolean = false,
    /**
     * Whether the book's own pen is the one in force. False beside a notebook, where the notebook's
     * bar decides; the page still shows the ink it holds, but takes no new strokes.
     */
    bookPen: Boolean = state.b("r.pen.on"),
)

/** Whether text typed on a book's page is drawn below the point it was put at, and not standing on it. */
internal expect val pageTextHangs: Boolean

@Composable
internal expect fun LiveNoteInkSurface(
    tool: String,
    color: Color,
    widthDp: Float,
    /** The pad is dark, and the line the eraser leaves while it moves is a light one. */
    dark: Boolean,
    onCommit: (samples: List<InkSample>, erasing: Boolean) -> Unit,
)

@Composable
internal expect fun NotebookInkSurface(
    tool: String,
    color: Color,
    widthDp: Float,
    /** The sheet is dark, and the line the eraser leaves while it moves is a light one. */
    dark: Boolean,
    /** The device's own pen engine takes the stylus here, and this surface only the finger. */
    fingerOnly: Boolean,
    /** The pen bar is folded: the stylus writes on, and a finger is the page's under this surface. */
    passFingers: Boolean,
    onStart: () -> Unit,
    onStroke: (samples: List<InkSample>, erasing: Boolean) -> Unit,
)

@Composable
internal expect fun rememberNotebookStrokeDrawer(
    /** The strokes lie on a dark page. */
    dark: Boolean,
): DrawScope.(
    kind: String,
    color: String,
    width: Float,
    samples: List<InkSample>,
    colorScreen: Boolean,
    sheetWidth: Float,
    sheetHeight: Float,
    dash: String,
) -> Unit


internal val monochromeInkWhitelist = setOf(
    "#000", "#000000", "#1E1D1B",
    "#555", "#555555",
    "#777", "#8C867C",
    "#FFF", "#FFFFFF", "#F2EFE9",
)

/** Ink this close to a dark paper is lost on it: black and what is nearly black, but none of the pens' other colours. */
private const val LOST_INK_CONTRAST = 2f

/** How much of its colour a marker has on a dark page, where it is laid over the page and does not darken it. */
internal const val DARK_PAPER_MARKER_OPACITY = 0.36f

/**
 * The colour a notebook's ink is drawn from on a dark page: black for ink that would be lost there,
 * which [resolveDisplayInkColor] shows light as it does on a book's night page; its own for any other.
 */
internal fun inkForDarkPaper(hex: String): String {
    val ink = parsePaperInkColor(hex, Color.Black).copy(alpha = 1f)
    return if ((ink.luminance() + 0.05f) / (NightLook.lift.luminance() + 0.05f) < LOST_INK_CONTRAST) "#1E1D1B" else hex
}

/** The least each of its three parts must have for an ink to count as white, which light paper swallows. */
private const val WHITE_INK_PART = 0.86f

/**
 * The colour the ink of [tool] is drawn from on a light page: black for white ink, which would be
 * lost there, as [inkForDarkPaper] has it the other way round; its own for any other. A highlighter
 * keeps its colour: it is a veil over the page and not writing.
 */
fun inkForLightPaper(tool: String, hex: String): String {
    if (tool == "marker") return hex
    val ink = parsePaperInkColor(hex, Color.Black)
    return if (minOf(ink.red, ink.green, ink.blue) >= WHITE_INK_PART) "#1E1D1B" else hex
}

/**
 * The colour a notebook's ink kept as [hex] has on a page, [dark] or light. Only what is shown
 * changes; the stroke keeps its own colour, and a file is written in it.
 */
fun notebookInkShown(
    hex: String, colorScreen: Boolean, dark: Boolean,
    /** Black-and-white e-ink shows it, where a highlighter's ink, kept see-through, has its grey. */
    mono: Boolean = false,
    /** For a file: on its light paper every ink has the colour it is kept in. */
    asKept: Boolean = false,
): Color {
    val own = parsePaperInkColor(hex)
    if (mono && own.alpha < 1f) highlighterGrey("marker", hex, dark)?.let { return it.copy(alpha = own.alpha) }
    // Kept see-through, it is a highlighter's.
    if (!dark) return if (asKept || own.alpha < 1f) own else parsePaperInkColor(inkForLightPaper("", hex))
    val solid = hex.trim().removePrefix("#").let { if (it.length == 8) it.takeLast(6) else it }
    return resolveDisplayInkColor(inkForDarkPaper("#$solid"), colorScreen, nightMode = true).copy(alpha = own.alpha)
}

/** The colour the stroke being written on a notebook's page has under the pen. */
internal fun notebookLiveInk(tool: String, hex: String, colorScreen: Boolean, dark: Boolean, mono: Boolean = false): Color {
    val shown = notebookInkShown(notebookInkColor(tool, hex), colorScreen, dark, mono)
    return if (dark && tool == "marker") shown.copy(alpha = DARK_PAPER_MARKER_OPACITY) else shown
}

/**
 * The colour the device's pen engine writes [tool] with on a book's page, the same one the app draws
 * the kept stroke in: a stroke given another colour at the engine darkened as the pen lifted.
 */
fun penEngineInk(tool: String, hex: String, colorScreen: Boolean, night: Boolean, mono: Boolean): Color =
    strokeInkShown(tool, hex, colorScreen, night, mono)

internal fun isWhiteInkHex(hex: String): Boolean = hex.uppercase() in setOf("#FFF", "#FFFFFF", "#F2EFE9")

internal fun isWhiteInkColor(color: Color): Boolean =
    color == Color.White || color == Color(0xFFF2EFE9)

/** Whether a stroke of [tool] kept as [hex] is shown white on a light page, where multiplying it onto the page would lose it. */
internal fun staysWhiteOnLightPaper(tool: String, hex: String): Boolean = isWhiteInkHex(inkForLightPaper(tool, hex))

internal fun bakedInkCount(strokes: List<StrokeData>, nightMode: Boolean): Int =
    if (nightMode) strokes.size else strokes.indexOfFirst { staysWhiteOnLightPaper(it.kind, it.color) }.takeIf { it >= 0 } ?: strokes.size

/**
 * The colour a stroke of [tool] kept as [hex] is drawn in. On black-and-white e-ink ([mono]) each
 * highlighter has a grey of its own; everything else is as [resolveDisplayInkColor] has it, with
 * white writing dark on a light page. Only what is shown changes: the stroke keeps its colour for
 * a screen that has colours, for a night page, and for a file, which is drawn [asKept].
 */
internal fun strokeInkShown(
    tool: String, hex: String, colorScreen: Boolean, nightMode: Boolean, mono: Boolean, asKept: Boolean = false,
): Color = (if (mono) highlighterGrey(tool, hex, nightMode) else null)
    ?: resolveDisplayInkColor(if (nightMode || asKept) hex else inkForLightPaper(tool, hex), colorScreen, nightMode)

internal fun resolveDisplayInkColor(hex: String, colorScreen: Boolean, nightMode: Boolean): Color {
    val upper = hex.trim().uppercase()
    // A black-and-white panel shows an ink as the grey it is to the eye, never as its warm cast.
    fun shown(color: Color) = if (colorScreen) color else greyFor(color)
    val allowed = if (colorScreen || upper in monochromeInkWhitelist) swatch(hex) else Ink
    if (!nightMode) return shown(allowed)
    return when (upper) {
        "#000", "#000000", "#1E1D1B" -> shown(Color(0xFFECEAE4))
        "#555", "#555555" -> shown(Color(0xFFB8B5AE))
        else -> if (!colorScreen && upper !in monochromeInkWhitelist) shown(Color(0xFFECEAE4)) else shown(allowed)
    }
}





