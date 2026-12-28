package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import io.github.zaryob.fumiha.core.ui.BackPlace
import io.github.zaryob.fumiha.core.ui.BackStage
import io.github.zaryob.fumiha.core.ui.KeptPicture
import io.github.zaryob.fumiha.core.ui.LocalMotion
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.PageTouch
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.keptIn
import io.github.zaryob.fumiha.core.ui.openBackSwipe

/** The notebook's sheet as it was last seen. What takes its place lies over it only to the eye: the sheet itself is gone, so that no pen writes on it. */
internal class SheetPicture {
    /** Something stands in the sheet's place. */
    var covered = false
    val picture = KeptPicture { covered }
    val touch = PageTouch()
}

internal val LocalSheetPicture = staticCompositionLocalOf<SheetPicture?> { null }

/** Keeps a picture of the notebook's sheet, without its menu, for when something takes its place. None is taken while a finger or the pen is down. */
@Composable
internal fun Modifier.keptAsSheet(): Modifier {
    val kept = LocalSheetPicture.current
    if (kept == null || !LocalMotion.current) return this
    return pointerInput(kept) {
        awaitPointerEventScope {
            while (true) kept.touch.touched(down = awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed })
        }
    }.keptIn(kept.picture, aside = true, busy = kept.touch::writing)
}

/** What stands in the place of the sheet of a notebook alone on the screen: its papers, a new notebook or, where there is no room beside it, the highlights. */
internal fun inSheetsPlace(asked: String, highlights: Boolean, widthDp: Int): String = when {
    asked == "new" || asked == "template" -> asked
    highlights && widthDp < 560 -> "highlights"
    else -> ""
}

private val SheetPlace = BackPlace("sheet", page = false)

/** A notebook alone on the screen, drawn by [content]: what takes its sheet's place is drawn aside by a Back gesture, and goes out over the sheet. */
@Composable
internal fun NotebookSheetStage(frame: NotebookFrameState, modifier: Modifier, content: @Composable () -> Unit) {
    val over = inSheetsPlace(frame.asked, frame.highlights, LocalWindowLayout.current.widthDp)
    val sheet = remember { SheetPicture() }
    sheet.covered = over.isNotEmpty()
    DisposableEffect(sheet) {
        onDispose {
            sheet.covered = false
            sheet.picture.letGo()
        }
    }
    val swipe = openBackSwipe(over.isNotEmpty())
    val paper = Paper
    CompositionLocalProvider(LocalSheetPicture provides sheet) {
        BackStage(
            place = if (over.isEmpty()) SheetPlace else BackPlace(over),
            under = { SheetPlace.takeIf { over.isNotEmpty() } },
            swipe = swipe,
            modifier = modifier,
            beneath = {
                val here = remember { arrayOf(Offset.Zero) }
                Spacer(Modifier.fillMaxSize().onGloballyPositioned { here[0] = it.positionInWindow() }.drawBehind {
                    drawRect(paper)
                    val page = sheet.picture.drawn ?: return@drawBehind
                    translate(page.at.x - here[0].x, page.at.y - here[0].y) { drawLayer(page.layer) }
                })
            },
            content = content,
        )
    }
}
