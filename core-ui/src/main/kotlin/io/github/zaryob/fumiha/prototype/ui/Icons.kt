package io.github.zaryob.fumiha.prototype.ui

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
private val iconPaths = mapOf(
    "back" to "M11 6l-6 6 6 6M5 12h15",
    "left" to "M15 5l-7 7 7 7",
    "right" to "M9 5l7 7-7 7",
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
    "bookmark" to "M6 3h12v18l-6-5-6 5z",
    "toc" to "M5 4h14v16H5zM9 8h6M9 12h6M9 16h4",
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
    "eraser" to "M4 15l9-9 7 7-6 6H8zM9 10l6 6M3 21h18",
    "fold" to "M3 4h18v16H3zM16 4v16M7 12h6M10 9l3 3-3 3",
    "screen" to "M3 5h18v12H3zM8 21h8M12 9v4M10 11h4",
    "auto" to "M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18zM10 8l6 4-6 4z",
    "addpage" to "M6 3h12v18H6zM12 9v6M9 12h6",
    "nohand" to "M8 21V9a2 2 0 0 1 4 0v-5a2 2 0 0 1 4 0v9l3-2v6l-4 4zM3 3l18 18",
    "hand" to "M8 21V9a2 2 0 0 1 4 0v-5a2 2 0 0 1 4 0v9l3-2v6l-4 4z",
    "info" to "M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18zM12 11v6M12 7v1",
)
private val vectors by lazy {
    iconPaths.mapValues { (name, path) ->
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
            .addPath(
                pathData = PathParser().parsePathString(path).toNodes(),
                stroke = SolidColor(Ink),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Square,
                strokeLineJoin = StrokeJoin.Miter,
            )
            .build()
    }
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
            )
        }
        return
    }
    val vector = requireNotNull(vectors[name]) { "Unknown prototype icon: $name" }
    Image(
        painter = rememberVectorPainter(vector),
        contentDescription = null,
        modifier = if (name == "fold" && LocalLeftHand.current) {
            iconSpace.graphicsLayer { scaleX = -1f }
        } else {
            iconSpace
        },
        colorFilter = ColorFilter.tint(color),
    )
}
