package io.github.zaryob.fumiha.prototype.reader

import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.prototype.data.DemoBook
import io.github.zaryob.fumiha.prototype.data.InkProjection
import io.github.zaryob.fumiha.prototype.data.READER_INK_HEIGHT
import io.github.zaryob.fumiha.prototype.data.READER_INK_WIDTH
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.data.touchZoneIndex
import io.github.zaryob.fumiha.prototype.ui.LocalDispatch
import io.github.zaryob.fumiha.prototype.ui.MirroredRow
import io.github.zaryob.fumiha.prototype.ui.T
import io.github.zaryob.fumiha.prototype.ui.action
import io.github.zaryob.fumiha.prototype.ui.tr
import kotlin.math.roundToInt

private data class StrokeData(val width: Float, val color: String, val points: List<Offset>)

private class PenGesture {
    var pointer = -1
    var fingerStart = Offset.Zero
    var fingerMoved = false
    var activeColor = "#000"
    var activeWidth = 3f
    var eraseArea = false
    var erasing = false
    var penTool = false
    val points = mutableStateListOf<Offset>()
    val erased = mutableStateListOf<Int>()
}

@Composable
fun ReaderSpreadInk(state: UiState, page: Int, projection: InkProjection, modifier: Modifier = Modifier) {
    val drawing = remember(state, page, projection) {
        state.update("r.page" to page, "r.inkProjection" to projection, "r.pen.on" to false)
    }
    if (drawing.ink().isNotEmpty()) InkLayer(drawing, modifier)
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun InkLayer(
    state: UiState,
    modifier: Modifier,
    split: Boolean = false,
    onFingerTap: ((Offset, Int) -> Unit)? = null,
) {
    val dispatch = LocalDispatch.current
    val page = state.i("r.page")
    val book = state.i("r.book")
    val penOn = state.b("r.pen.on")
    val enabled = penOn || (split && state.s("r.split") == "ink")
    val touch = state.b("r.touch")
    val tool = state.s("r.pen.tool")
    val raw = state.ink(split)
    val projection = if (split) null else state.value("r.inkProjection") as? InkProjection
    val strokes = remember(raw) {
        raw.map { stroke ->
            StrokeData(stroke.w, stroke.c, stroke.pts.trim().split(' ').mapNotNull { pair ->
                val x = pair.substringBefore(',').toFloatOrNull()
                val y = pair.substringAfter(',').toFloatOrNull()
                if (x != null && y != null) Offset(x, y) else null
            })
        }
    }
    val gesture = remember(book, if (split) 0 else page, enabled, tool) { PenGesture() }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    fun paperPoint(x: Float, y: Float): Offset {
        val px = (x - (projection?.left ?: 0f)) / (projection?.width ?: canvasSize.width.coerceAtLeast(1).toFloat())
        val py = (y - (projection?.top ?: 0f)) / (projection?.height ?: canvasSize.height.coerceAtLeast(1).toFloat())
        return Offset(px.coerceIn(0f, 1f) * READER_INK_WIDTH, py.coerceIn(0f, 1f) * READER_INK_HEIGHT)
    }

    fun visit(point: Offset) {
        if (gesture.erasing) {
            val visible = strokes.indices.reversed().filter { it !in gesture.erased }
            val radius = if (gesture.eraseArea) 22f else 8f
            visible.firstOrNull { i -> onStroke(strokes[i], point, radius) }?.let { gesture.erased.add(it) }
        } else {
            gesture.points += point
        }
    }

    val pointerInput = if (enabled) Modifier.pointerInteropFilter { event ->
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val type = event.getToolType(0)
                gesture.pointer = event.getPointerId(0)
                gesture.fingerStart = Offset(event.x, event.y)
                gesture.fingerMoved = false
                gesture.penTool = type == MotionEvent.TOOL_TYPE_STYLUS || type == MotionEvent.TOOL_TYPE_ERASER ||
                    type == MotionEvent.TOOL_TYPE_MOUSE
                gesture.erasing = tool == "eraser" || type == MotionEvent.TOOL_TYPE_ERASER
                gesture.eraseArea = state.s("r.pen.erase") == "area"
                gesture.activeColor = state.s("r.pen.color", "#000")
                gesture.activeWidth = state.i("r.pen.w", 3).toFloat() * when (tool) {
                    "brush" -> 2f
                    "marker" -> 5f
                    else -> 1f
                }
                if (gesture.penTool) visit(paperPoint(event.x, event.y))
                true
            }
            MotionEvent.ACTION_MOVE -> {
                val idx = event.findPointerIndex(gesture.pointer)
                if (idx >= 0) {
                    val x = event.getX(idx)
                    val y = event.getY(idx)
                    if (gesture.penTool) {
                        repeat(event.historySize) { h -> visit(paperPoint(event.getHistoricalX(idx, h), event.getHistoricalY(idx, h))) }
                        visit(paperPoint(x, y))
                    } else if ((Offset(x, y) - gesture.fingerStart).getDistance() > 12f) {
                        gesture.fingerMoved = true
                    }
                }
                true
            }
            MotionEvent.ACTION_UP -> {
                if (gesture.penTool) {
                    visit(paperPoint(event.x, event.y))
                    if (gesture.erasing) {
                        if (state.catalog != null) {
                            dispatch("eraseInkBatch:${if (split) "split" else "page"}:${gesture.erased.joinToString(",")}")
                        } else {
                            val key = if (split) "erasesplit" else "eraseink"
                            gesture.erased.sortedDescending().forEach { dispatch("$key:$it") }
                        }
                    } else if (gesture.points.distinct().size > 1) {
                        val key = if (split) "inksplit" else "ink"
                        val points = gesture.points.joinToString(" ") { "${it.x.roundToInt()},${it.y.roundToInt()}" }
                        dispatch("$key:${gesture.activeWidth}:${gesture.activeColor}:$points")
                    }
                } else if (touch && !gesture.fingerMoved && onFingerTap != null) {
                    val zone = touchZoneIndex(event.x / canvasSize.width.coerceAtLeast(1), event.y / canvasSize.height.coerceAtLeast(1))
                    onFingerTap(Offset(event.x, event.y), zone)
                }
                gesture.points.clear()
                gesture.erased.clear()
                gesture.pointer = -1
                true
            }
            MotionEvent.ACTION_CANCEL -> {
                gesture.points.clear()
                gesture.erased.clear()
                gesture.pointer = -1
                true
            }
            else -> true
        }
    } else Modifier

    Canvas(modifier.onSizeChanged { canvasSize = it }.then(pointerInput).testTag(if (split) "reader-split-ink" else "reader-ink")) {
        fun displayPoint(paper: Offset) = Offset(
            (projection?.left ?: 0f) + paper.x / READER_INK_WIDTH * (projection?.width ?: size.width),
            (projection?.top ?: 0f) + paper.y / READER_INK_HEIGHT * (projection?.height ?: size.height),
        )
        val entries = strokes.filterIndexed { index, _ -> index !in gesture.erased } +
            if (gesture.points.isNotEmpty()) listOf(StrokeData(gesture.activeWidth, gesture.activeColor, gesture.points)) else emptyList()
        entries.forEach { entry ->
            if (entry.points.isEmpty()) return@forEach
            val line = Path().apply {
                entry.points.forEachIndexed { idx, p ->
                    val point = displayPoint(p)
                    if (idx == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
                }
            }
            val color = if (state.color || entry.color in listOf("#000", "#777")) swatch(entry.color) else Color.Black
            if (entry.points.size == 1) {
                val p = entry.points.first()
                drawCircle(color, entry.width.dp.toPx() / 2f, displayPoint(p))
            } else {
                drawPath(line, color, style = Stroke(width = entry.width.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

private fun onStroke(stroke: StrokeData, point: Offset, radius: Float): Boolean {
    val maxDistance = radius + stroke.width / 2
    fun isNear(a: Offset, b: Offset): Boolean {
        val line = b - a
        val fromStart = point - a
        val dot = fromStart.x * line.x + fromStart.y * line.y
        val len = line.getDistanceSquared()
        val ratio = if (len == 0f) 0f else (dot / len).coerceIn(0f, 1f)
        return (point - (a + line * ratio)).getDistanceSquared() <= maxDistance * maxDistance
    }
    return stroke.points.zipWithNext().any { (a, b) -> isNear(a, b) }
}

@Composable
internal fun PenBar(state: UiState, modifier: Modifier) {
    val hasInk = state.ink(split = state.catalog != null && state.s("r.split") == "ink").isNotEmpty()
    val tool = state.s("r.pen.tool")
    val colors = listOf("#000" to "Siyah", "#777" to "Gri", "#c0392b" to "Kırmızı",
        "#1f5fbf" to "Mavi", "#1e8449" to "Yeşil", "#d4a017" to "Sarı")
    Column(modifier.fillMaxWidth().background(Color.White).topRule().padding(horizontal = 16.dp, vertical = 10.dp)
        .testTag(if (tool == "eraser") "reader-eraser" else "reader-pen"),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StateSegment(state, "r.pen.tool", "pen" to "Kalem", "brush" to "Fırça", "marker" to "İşaretleyici",
                "eraser" to "Silgi", modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            T("Geri al", "undo", disabled = !hasInk)
            T("Bitti", "pendone")
        }
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (tool == "eraser") {
                StateSegment(state, "r.pen.erase", "stroke" to "Çizgiyi sil", "area" to "Alanı sil", modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                T("Sayfayı temizle", "clearink", disabled = !hasInk)
            } else {
                Strong("Kalınlık")
                T("−", "step:r.pen.w:-1:1:12")
                Text(state.i("r.pen.w").toString(), Modifier.width(28.dp), fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                T("+", "step:r.pen.w:1:1:12")
                Spacer(Modifier.width(8.dp))
                MirroredRow(Modifier.weight(1f)) {
                    colors.take(if (state.color) colors.size else 2).forEach { (color, label) ->
                        val selected = state.s("r.pen.color") == color
                        val ink = if (selected) Color.White else Color.Black
                        MirroredRow(Modifier.weight(1f).heightIn(min = 48.dp)
                            .background(if (selected) Color.Black else Color.White)
                            .drawBehind {
                                val w = 2.dp.toPx()
                                drawRect(Color.Black, Offset(w / 2, w / 2),
                                    androidx.compose.ui.geometry.Size(size.width - w, size.height - w), style = Stroke(w))
                            }.action("set:r.pen.color:$color"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, androidx.compose.ui.Alignment.CenterHorizontally)) {
                            Box(Modifier.size(14.dp).background(swatch(color)))
                            Text(tr(label), color = ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SplitPane(state: UiState, book: DemoBook, modifier: Modifier, horizontal: Boolean) {
    val mode = state.s("r.split")
    val title = when (mode) {
        "doc" -> "${book.t} · " + stringResource(R.string.reader_page_short, state.i("r.page") + 1)
        "other" -> tr("Başka belge seç")
        "text" -> stringResource(R.string.reader_split_text, book.t)
        else -> stringResource(R.string.reader_split_handwriting, book.t)
    }
    val dispatch = LocalDispatch.current
    Column(modifier.background(Color.White).drawBehind {
        val stroke = 2.dp.toPx()
        if (horizontal) drawLine(Color.Black, Offset(stroke / 2, 0f), Offset(stroke / 2, size.height), stroke)
        else drawLine(Color.Black, Offset(0f, stroke / 2), Offset(size.width, stroke / 2), stroke)
    }.padding(horizontal = 16.dp, vertical = 12.dp).clipToBounds().testTag("reader-split-$mode"),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Bold,
                overflow = TextOverflow.Ellipsis, maxLines = 1)
            T("Kapat", "set:r.split:null")
        }
        when (mode) {
            "text" -> ReaderField(state.s("r.splitText.${book.id}"), { dispatch("splittext:$it") },
                "Notunu yaz", Modifier.weight(1f).fillMaxWidth(), singleLine = false)
            "doc" -> {
                val paragraphs = stringArrayResource(R.array.reader_body)
                Text(paragraphs.drop(3).joinToString("\n"), Modifier.weight(1f), style = TextStyle(
                    color = Color.Black, fontFamily = FontFamily.Serif, fontSize = 16.sp, lineHeight = 24.sp,
                    textAlign = TextAlign.Justify, textIndent = TextIndent(19.sp),
                ))
            }
            "other" -> state.recent.filter { it.id != book.id }.take(6).forEach {
                EntryRow(it.t, "%${it.p}", "stub:“${it.t}” yan bölmede açılır", "open")
            }
            else -> {
                val ruled = Modifier.weight(1f).fillMaxWidth().drawBehind {
                    val spacing = 40.dp.toPx()
                    val stroke = 1.dp.toPx()
                    var y = spacing - stroke / 2
                    while (y < size.height) {
                        drawLine(Color.Black, Offset(0f, y), Offset(size.width, y), stroke)
                        y += spacing
                    }
                }
                Box(ruled.clipToBounds()) { InkLayer(state, Modifier.fillMaxSize(), split = true) }
                Caption(tr("Kalemle yaz. Kalem çubuğundaki araçlar bu bölmede de geçerli."))
            }
        }
    }
}
