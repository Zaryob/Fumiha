package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The line drawing paths come from the standalone Fumiha prototype.
internal val iconPaths = mapOf(
    "back" to "M11 6l-6 6 6 6M5 12h15",
    "left" to "M15 5l-7 7 7 7",
    "right" to "M9 5l7 7-7 7",
    // Menu, contents and notebook sit side by side on the quick bar, so each has its own outline:
    // a ring of dots, a bulleted list with no frame, and a spiral-bound notebook.
    "menu" to "M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18zM8 12a1.2 1.2 0 1 0 0 .1M12 12a1.2 1.2 0 1 0 0 .1M16 12a1.2 1.2 0 1 0 0 .1",
    "collapse" to "M12 4v16M4 7l5 5-5 5M20 7l-5 5 5 5",
    "up" to "M5 15l7-7 7 7",
    "down" to "M5 9l7 7 7-7",
    "search" to "M10.5 4a6.5 6.5 0 1 0 0 13a6.5 6.5 0 0 0 0-13zM15.5 15.5L21 21",
    "books" to "M3 4h4v16H3zM9 7h4v13H9zM15.5 7l3.5-1 3 13.5-3.5 1z",
    "folder" to "M3 19V5h6l2 3h10v11z",
    "shelf" to "M3 4h18v16H3zM3 12h18M7 7v5M11 8v4M15 15v5",
    "grid" to "M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z",
    "list" to "M4 6h3M10 6h10M4 12h3M10 12h10M4 18h3M10 18h10",
    "sort" to "M6 4v16M6 20l-3-3M6 20l3-3M12 6h9M12 12h6M12 18h3",
    "filter" to "M3 5h18l-7 8v6l-4 2v-8z",
    "select" to "M4 4h16v16H4zM8 12l3 3 5-6",
    "stats" to "M4 20V10M10 20V4M16 20v-8M22 20H2",
    "settings" to "M4 6h16M4 12h16M4 18h16M9 3v6M15 9v6M8 15v6",
    "profile" to "M12 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM4 21c0-4 3.6-6 8-6s8 2 8 6",
    "bookmark" to "M6 3h12v18l-6-5-6 5z",
    // The same sign, solid: the page has a bookmark, so the button takes one off.
    "bookmarkFilled" to "M6 3h12v18l-6-5-6 5z",
    "toc" to "M4 6a1 1 0 1 0 0 .1M4 12a1 1 0 1 0 0 .1M4 18a1 1 0 1 0 0 .1M9 6h11M9 12h11M9 18h7",
    "layout" to "M4 4h16v16H4zM12 4v16M4 12h8",
    "more" to "M4 11h2v2H4zM11 11h2v2h-2zM18 11h2v2h-2z",
    "light" to "M12 8a4 4 0 1 0 0 8a4 4 0 0 0 0-8zM12 2v3M12 19v3M2 12h3M19 12h3M5 5l2 2M17 17l2 2M19 5l-2 2M7 17l-2 2",
    "minus" to "M5 12h14",
    "plus" to "M5 12h14M12 5v14",
    "refresh" to "M20 12a8 8 0 1 1-2.3-5.7M20 4v5h-5",
    "rotate" to "M4 9h11v11H4zM9 4h11v11M20 4l-4 0M20 4l0 4",
    "speak" to "M4 9h4l5-4v14l-5-4H4zM16 9a4 4 0 0 1 0 6M18.5 6.5a8 8 0 0 1 0 11",
    "touch" to "M3 3h18v18H3zM9 3v18M15 3v18M3 9h18M3 15h18",
    "status" to "M3 5h18v14H3zM3 15h18",
    // Another device close by, for what is sent to it.
    "device" to "M3 5h18v14H3zM3 15h18",
    "quick" to "M15 3h6v18h-6zM3 3h8v18H3z",
    "open" to "M5 4h14v16H5zM9 4v16",
    "share" to "M12 15V3M8 7l4-4 4 4M5 11v9h14v-9",
    "trash" to "M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13",
    "edit" to "M4 20h4L20 8l-4-4L4 16zM14 6l4 4",
    "move" to "M3 19V5h6l2 3h10v11zM9 13h7M13 10l3 3-3 3",
    "done" to "M4 12l6 6L20 6",
    "close" to "M6 6l12 12M18 6L6 18",
    "clock" to "M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18zM12 7v5l3 2",
    "goto" to "M4 12h13M13 7l5 5-5 5M21 5v14",
    "undo" to "M8 6L3 11l5 5M3 11h11a5 5 0 0 1 0 9h-3",
    "highlight" to "M4 21h16M7 16l-1-4L15 3l4 4-9 9z",
    "underline" to "M7 4v7a5 5 0 0 0 10 0V4M5 20h14",
    "strikethrough" to "M16 6c-1-2-3-3-5-2s-3 4 0 5l3 1c4 2 3 7-1 8-3 1-5 0-6-2M4 12h16",
    "charcoal" to "M4 15L14 5l5 5L9 20H4zM11 8l5 5M3 22h18",
    // A flat calligraphy nib, slanted for the right hand and for the left.
    "calligraphy" to "M3 21l5-5M8 16l1-5 8-8 4 4-8 8zM13 7l4 4",
    "calligraphyLeft" to "M21 21l-5-5M16 16l-1-5-8-8-4 4 8 8zM11 7l-4 4",
    "note" to "M6 3h13v18H6zM9 1v5M15 1v5M9 10h7M9 14h7M9 18h4",
    "dict" to "M3 5h5c2 0 3 1 4 3 1-2 2-3 4-3h5v13h-5c-2 0-3 1-4 2-1-1-2-2-4-2H3zM12 8v12M6 9h3M6 13h3M15 9h3M15 13h3",
    "copy" to "M8 8h12v12H8zM16 8V4H4v12h4",
    "prevch" to "M18 5l-8 7 8 7zM7 5v14",
    "nextch" to "M6 5l8 7-8 7zM17 5v14",
    "pin" to "M9 3h6l-1 6 4 4H6l4-4zM12 13v8",
    "crop" to "M7 2v15h15M2 7h15v15",
    "columns" to "M4 4h7v16H4zM13 4h7v16h-7z",
    "comic" to "M4 4h10v8H4zM16 4h4v8h-4zM4 14h6v6H4zM12 14h8v6h-8z",
    "reflow" to "M4 6h16M4 11h12a3 3 0 0 1 0 6h-4M14 14l-3 3 3 3M4 17h3",
    "page" to "M6 3h12v18H6z",
    "custom" to "M4 4h9v7H4zM11 13h9v7h-9z",
    "stop" to "M6 6h12v12H6z",
    "pause" to "M9 5v14M15 5v14",
    "play" to "M8 5l11 7-11 7z",
    "sleep" to "M20 14A8 8 0 1 1 10 4a6 6 0 0 0 10 10z",
    "fminus" to "M3 19l5-13 5 13M5 14h6M16 10h6",
    "fplus" to "M3 19l5-13 5 13M5 14h6M16 10h6M19 7v6",
    "zin" to "M10.5 4a6.5 6.5 0 1 0 0 13a6.5 6.5 0 0 0 0-13zM15.5 15.5L21 21M7.5 10.5h6M10.5 7.5v6",
    "zout" to "M10.5 4a6.5 6.5 0 1 0 0 13a6.5 6.5 0 0 0 0-13zM15.5 15.5L21 21M7.5 10.5h6",
    "dim" to "M12 9a3 3 0 1 0 0 6a3 3 0 0 0 0-6zM12 4v1M12 19v1M4 12h1M19 12h1",
    "pen" to "M5 19l1-4L16 5l3 3L9 18zM4 22h13",
    "ballpoint" to "M7 17l-2 4 4-2L19 9l-2-2zM15 9l2 2M17 7l2-2 2 2-2 2M12 22h8",
    "eraser" to "M4 15l9-9 7 7-6 6H8zM9 10l6 6M3 21h18",
    "drag" to "M9 6.5a1.2 1.2 0 1 0 0 .1M9 12a1.2 1.2 0 1 0 0 .1M9 17.5a1.2 1.2 0 1 0 0 .1M15 6.5a1.2 1.2 0 1 0 0 .1M15 12a1.2 1.2 0 1 0 0 .1M15 17.5a1.2 1.2 0 1 0 0 .1",
    // Pen tips stand upright on their barrels, each with its own outline, so they tell apart at a glance.
    "tipPen" to "M12 2L7 10l2 5h6l2-5zM12 2v7M12 9a1 1 0 1 0 0 2a1 1 0 0 0 0-2M8 15h8v7H8z",
    "tipBallpoint" to "M12 2a1 1 0 1 0 0 2a1 1 0 0 0 0-2M11 4L8 13M13 4l3 9M8 13h8v9H8z",
    "tipPencil" to "M12 2L6 14v8h12v-8zM10.2 6h3.6M6 14l2-1.6 2 1.6 2-1.6 2 1.6 2-1.6 2 1.6",
    "tipBrush" to "M12 2c5 4 4 8 2 11h-4c-2-3-3-7 2-11zM8 13h8v9H8zM8 16h8",
    "tipMarker" to "M9 8l6-4v6H9zM9 10l-4 4v8h14v-8l-4-4",
    "tipCharcoal" to "M8 22V7l3-3 2 2 3-1v17zM8 12h8",
    "tipCalligraphy" to "M9 7l6-5v8l2 4H7l2-4zM8 14h8v8H8z",
    "tipCalligraphyLeft" to "M15 7L9 2v8l-2 4h10l-2-4zM8 14h8v8H8z",
    "pencil" to "M4 20l1.5-4.5L16.5 4.5a1.5 1.5 0 0 1 2.1 0l.9.9a1.5 1.5 0 0 1 0 2.1L8.5 18.5zM14 7l3 3",
    "brush" to "M18.5 3.5a2.1 2.1 0 0 1 3 3L11 17l-4 1 1-4zM6.5 17.5c-1.5 0-2.5 1-2.5 2.5 1.8 0 3-.8 3.5-2",
    "highlighter" to "M9 13l7.5-7.5 3 3L12 16zM8 14l-3 4 4 2 2-3M4 21h9",
    "shapes" to "M4 16l4.5-8 4.5 8zM15.5 6.5a3.5 3.5 0 1 0 0 7a3.5 3.5 0 0 0 0-7zM13 15h6v5h-6z",
    "lasso" to "M6 9c0-3 3-5 6.5-5S19 6 19 9.5 15.5 15 12 15s-6-2.5-6-6zm3.5 6l-1.5 3.5a2 2 0 0 0 2.5 2.5L13 19",
    // The undo arrow mirrored, so the two read as a pair.
    "redo" to "M16 6l5 5-5 5M21 11H10a5 5 0 0 0 0 9h3",
    "expand" to "M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5",
    "keyboard" to "M3 6h18v12H3zM6.5 10h.5M9.5 10h.5M12.5 10h.5M15.5 10h.5M6.5 13h.5M9.5 13h.5M12.5 13h.5M15.5 13h.5M8 16h8",
    "dotgrid" to "M6 6h.2M12 6h.2M18 6h.2M6 12h.2M12 12h.2M18 12h.2M6 18h.2M12 18h.2M18 18h.2",
    "ruled" to "M4 7h16M4 12h16M4 17h16M7 4v16",
    "notes" to "M8 3h11v18H8zM5 7h5M5 12h5M5 17h5M12 3v18",
    "split" to "M3 4h18v16H3zM12 4v16M6 9h3M15 9h3",
    "swap" to "M7 7h12M15 3l4 4-4 4M17 17H5M9 13l-4 4 4 4",
    "palette" to "M12 3a9 9 0 0 0 0 18c1.1 0 2-.9 2-2 0-.5-.2-1-.5-1.3-.3-.3-.5-.8-.5-1.3 0-1.1.9-2 2-2h2.3A3.7 3.7 0 0 0 21 10.7C21 6.4 17 3 12 3z",
    "lock" to "M7 11V8a5 5 0 0 1 10 0v3M5 11h14v9H5z",
    "fold" to "M3 4h18v16H3zM16 4v16M7 12h6M10 9l3 3-3 3",
    "screen" to "M3 5h18v12H3zM8 21h8M12 9v4M10 11h4",
    "auto" to "M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18zM10 8l6 4-6 4z",
    "addpage" to "M6 3h12v18H6zM12 9v6M9 12h6",
    "nohand" to "M8 21V9a2 2 0 0 1 4 0v-5a2 2 0 0 1 4 0v9l3-2v6l-4 4zM3 3l18 18",
    "hand" to "M8 21V9a2 2 0 0 1 4 0v-5a2 2 0 0 1 4 0v9l3-2v6l-4 4z",
    "info" to "M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18zM12 11v6M12 7v1",
    "progress" to "M3 12h18M3 9v6M21 9v6M14 8h3v8h-3z",
    "contrast" to "M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18zM12 3v18M12 7h4M12 11h5M12 15h4",
    "fill" to "M19 11l-8-8l-8 8l8 8l8-8zM5 11h14M20 14c1.2 1.8 2 3 2 4a2 2 0 0 1-4 0c0-1 0.8-2.2 2-4z",
    "textbox" to "M4 5h16v14H4zM8 9h8M12 9v7",
    "translate" to "M4 5h9M8.5 3v2M5 5c0 4 2.5 7 6 8.5M12 5c-1 3.5-3.5 6.5-7 8.5M13 19l4-10l4 10M14.5 16h5",
)
/** The square the icons are drawn on, and how thick their lines are on it. */
internal const val ICON_GRID = 24f
internal const val ICON_LINE = 1.7f

private val vectors by lazy { iconVectors(ICON_LINE) }

/** The same signs in a heavier line, for e-ink. */
private val eInkVectors by lazy { iconVectors(EINK_ICON_LINE) }

/** The signs drawn as a solid shape rather than a line, so that a chosen one tells at a glance. */
private val filledIcons = setOf("bookmarkFilled")

private fun iconVectors(line: Float): Map<String, ImageVector> =
    iconPaths.mapValues { (name, path) ->
        val builder = ImageVector.Builder(name, 24.dp, 24.dp, ICON_GRID, ICON_GRID)
        val nodes = PathParser().parsePathString(path).toNodes()
        if (name in filledIcons) {
            builder.addPath(pathData = nodes, fill = SolidColor(Ink))
        } else {
            builder.addPath(
                pathData = nodes,
                stroke = SolidColor(Ink),
                strokeLineWidth = line,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        builder.build()
    }

@Composable
fun Icon(
    name: String,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
) {
    val iconSpace = modifier.size(24.dp)
    if (name == "aa") {
        Box(iconSpace, contentAlignment = Alignment.Center) {
            Text(
                text = "Aa",
                color = color,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 16.sp,
                // In a smaller space the letters pass its edge: broken in two, only the "A" was left.
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
            )
        }
        return
    }
    // A missing icon leaves its space empty instead of taking the app down with it.
    val eInk = LocalEInk.current
    val vector = (if (eInk) eInkVectors else vectors)[name] ?: run {
        logWarning("Unknown prototype icon: $name")
        Box(iconSpace)
        return
    }
    Image(
        painter = rememberVectorPainter(vector),
        contentDescription = null,
        modifier = if (name == "fold" && LocalLeftHand.current) {
            iconSpace.graphicsLayer { scaleX = -1f }
        } else {
            iconSpace
        }.then(if (eInk) Modifier.eInkMarkSize(name) else Modifier),
        colorFilter = ColorFilter.tint(color),
    )
}
