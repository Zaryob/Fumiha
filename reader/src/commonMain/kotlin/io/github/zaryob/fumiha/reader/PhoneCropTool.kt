package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.castsShadow
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.risenEdge
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.UiState
import org.jetbrains.compose.resources.stringResource

/** The least a crop may leave of the page, along either side. */
private const val CROP_LEAST = 0.2f

/** The room the crop's sheet takes above the page's own foot, kept clear of the page while it is cropped. */
internal val CROP_SHEET_ROOM = 112.dp

/** The frame being set, as parts of the page: held apart from the page so the sheet at the foot can take it. */
internal class CropFrame {
    var left by mutableStateOf(0.07f)
    var top by mutableStateOf(0.06f)
    var right by mutableStateOf(0.93f)
    var bottom by mutableStateOf(0.94f)

    /** Starts from the crop the book has, or from a frame a little inside the page. */
    fun start(kept: String) {
        val at = kept.split(',').mapNotNull { it.toFloatOrNull() }
        val whole = at.size == 4 && at[2] - at[0] >= CROP_LEAST && at[3] - at[1] >= CROP_LEAST
        left = if (whole) at[0] else 0.07f
        top = if (whole) at[1] else 0.06f
        right = if (whole) at[2] else 0.93f
        bottom = if (whole) at[3] else 0.94f
    }
}

internal val phoneCropFrame = CropFrame()

/**
 * Cropping a PDF's page by hand, on a phone: a frame lies on the page with a grip at each corner
 * and what it leaves out is dimmed. The frame is laid over [surface], the page as it is shown;
 * [PhoneCropSheet] at the foot takes it or gives it up.
 */
@Composable
internal fun PhoneCropTool(state: UiState, surface: Modifier) {
    val box = phoneCropFrame
    androidx.compose.runtime.LaunchedEffect(Unit) { box.start(state.s("r.pdf.cropRect")) }
    var left by box::left
    var top by box::top
    var right by box::right
    var bottom by box::bottom
    val frame = stringResource(Res.string.reader_crop_frame)
    run {
        Canvas(
            surface.testTag("crop-tool").semantics { contentDescription = frame }.pointerInput(Unit) {
                // Which side of the frame the finger has hold of: -1 its near side, 1 its far side, 0 neither, so the frame is moved whole.
                var holdX = 0
                var holdY = 0
                detectDragGestures(
                    onDragStart = { at ->
                        val reach = 44.dp.toPx()
                        val l = left * size.width
                        val r = right * size.width
                        val t = top * size.height
                        val b = bottom * size.height
                        holdX = when {
                            kotlin.math.abs(at.x - l) <= reach && kotlin.math.abs(at.x - l) <= kotlin.math.abs(at.x - r) -> -1
                            kotlin.math.abs(at.x - r) <= reach -> 1
                            else -> 0
                        }
                        holdY = when {
                            kotlin.math.abs(at.y - t) <= reach && kotlin.math.abs(at.y - t) <= kotlin.math.abs(at.y - b) -> -1
                            kotlin.math.abs(at.y - b) <= reach -> 1
                            else -> 0
                        }
                    },
                ) { change, amount ->
                    change.consume()
                    val dx = amount.x / size.width.coerceAtLeast(1)
                    val dy = amount.y / size.height.coerceAtLeast(1)
                    if (holdX == 0 && holdY == 0) {
                        val mx = dx.coerceIn(-left, 1f - right)
                        val my = dy.coerceIn(-top, 1f - bottom)
                        left += mx; right += mx; top += my; bottom += my
                    } else {
                        if (holdX < 0) left = (left + dx).coerceIn(0f, right - CROP_LEAST)
                        if (holdX > 0) right = (right + dx).coerceIn(left + CROP_LEAST, 1f)
                        if (holdY < 0) top = (top + dy).coerceIn(0f, bottom - CROP_LEAST)
                        if (holdY > 0) bottom = (bottom + dy).coerceIn(top + CROP_LEAST, 1f)
                    }
                }
            },
        ) {
            val l = left * size.width
            val t = top * size.height
            val w = (right - left) * size.width
            val h = (bottom - top) * size.height
            // What the frame leaves out is dimmed, as four bands around it. On e-ink a veil is a muddy dither: the frame tells it alone.
            val shade = if (castsShadow) Color(0x6615171C) else Color.Transparent
            drawRect(shade, Offset.Zero, Size(size.width, t))
            drawRect(shade, Offset(0f, t + h), Size(size.width, size.height - t - h))
            drawRect(shade, Offset(0f, t), Size(l, h))
            drawRect(shade, Offset(l + w, t), Size(size.width - l - w, h))
            drawRect(Color(0xFF15171C), Offset(l, t), Size(w, h), style = Stroke(2.dp.toPx()))
            val grip = 14.dp.toPx()
            listOf(Offset(l, t), Offset(l + w, t), Offset(l, t + h), Offset(l + w, t + h)).forEach { corner ->
                drawRect(Color(0xFF15171C), Offset(corner.x - grip / 2, corner.y - grip / 2), Size(grip, grip))
            }
        }
    }
}

/** The sheet under a page being cropped: whether odd and even pages are cropped apart, and the two ways out. */
@Composable
internal fun PhoneCropSheet(state: UiState, modifier: Modifier) {
    val dispatch = LocalDispatch.current
    val box = phoneCropFrame
    run {
        Column(modifier.fillMaxWidth().risenEdge().background(Paper).pointerInput(Unit) { detectDragGestures { change, _ -> change.consume() } }
            .navigationBarsPadding().padding(start = 20.dp, top = 6.dp, end = 20.dp, bottom = 16.dp).testTag("crop-sheet")) {
            val apart = state.b("r.pdf.odd")
            val fill = if (apart) Accent else HairlineStrong
            val label = stringResource(Res.string.reader_crop_odd_even)
            MirroredRow(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("crop-odd-even")
                    .semantics { contentDescription = label; role = Role.Switch; stateDescription = if (apart) "on" else "off" }
                    .clickable { dispatch("tog:r.pdf.odd") },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(label, Modifier.weight(1f), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
                Canvas(Modifier.size(width = 50.dp, height = 30.dp)) {
                    drawRoundRect(fill, cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2))
                    drawCircle(Color.White, size.height / 2 - 4.dp.toPx(), Offset(if (apart) size.width - size.height / 2 else size.height / 2, size.height / 2))
                }
            }
            MirroredRow(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f).height(52.dp).background(PaperTint).testTag("crop-cancel").semantics { role = Role.Button }
                    .clickable { dispatch("back") }, contentAlignment = Alignment.Center) {
                    Text(stringResource(Res.string.reader_exit_confirm_cancel), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont)
                }
                Box(Modifier.weight(1f).height(52.dp).background(Ink).testTag("crop-done").semantics { role = Role.Button }
                    .clickable { dispatch("reader:cropRect:${box.left}:${box.top}:${box.right}:${box.bottom}") }, contentAlignment = Alignment.Center) {
                    Text(stringResource(Res.string.reader_note_done), color = Paper, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, fontFamily = UiFont)
                }
            }
        }
    }
}
