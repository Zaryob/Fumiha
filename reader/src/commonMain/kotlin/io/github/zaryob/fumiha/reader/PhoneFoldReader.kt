package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.FoldHalves
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.isOpenedPhone
import io.github.zaryob.fumiha.core.ui.registerOverlayBounds
import io.github.zaryob.fumiha.core.ui.topRule
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.eInkCells
import io.github.zaryob.fumiha.core.ui.EInkRow
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.bookmarksHere
import org.jetbrains.compose.resources.stringResource

/** The reader on a phone that is opened out: the phone's own forms, with what stood in rows laid on the two sides of the fold. */
@Composable
internal fun phoneOpened(): Boolean = phoneReader() && LocalWindowLayout.current.isOpenedPhone

/** The menu's strip on an opened phone: everything done with one touch and the ways to the menu's pages, in one row. */
@Composable
internal fun PhoneFoldStrip(state: UiState, panel: String, lookOpen: Boolean, penShown: Boolean, ink: Color, ground: Color, corner: Dp) = MirroredRow(
    Modifier.fillMaxWidth().background(ground).eInkCells(EInkRow.Strip, ink, null).padding(start = corner / 2, end = corner / 2, bottom = corner)
        .height(if (LocalDensity.current.fontScale > 1.3f) 80.dp else 62.dp),
) {
    val cell = Modifier.weight(1f)
    PhoneStripButton("toc", tr("İçindekiler"), "readerIndex:toc", panel == "toc", cell, "reader-menu-toc", ink)
    PhoneStripButton("aa", tr("Görünüm"), "panel:look", lookOpen, cell, "reader-menu-look", ink)
    PhoneStripButton("search", tr("Ara"), "find", false, cell, "reader-menu-find", ink)
    PhoneStripButton("bookmark", tr("Yer imi"), "bm", false, cell, "reader-menu-bookmark", ink, marked = state.bookmarksHere.isNotEmpty())
    if (state.b("r.ttsSupported") || state.b("r.tts")) {
        val reading = state.b("r.tts")
        PhoneStripButton(if (reading) "stop" else "speak", stringResource(if (reading) Res.string.tools_speech_finish else Res.string.tools_listen),
            "tts", false, cell, "reader-listen", ink)
    }
    PhoneStripButton("notes", stringResource(Res.string.reader_menu_notebook), "notebookOpen", false, cell, "reader-notebook", ink)
    if (penShown) PhoneStripButton("pen", tr("Kalem"), "penStart", false, cell, "reader-menu-pen", ink)
    PhoneStripButton("menu", stringResource(Res.string.reader_menu_more), "panel:more", panel == "more", cell, "reader-menu-more", ink)
}

/**
 * How a flowing book looks, on an opened phone: the size and the two spacings before the fold, the
 * grounds and the way to the type's own settings after it, so the sheet stays low and the lines over
 * it are seen to change.
 */
@Composable
internal fun PhoneFoldLook(
    size: @Composable () -> Unit, spacing: @Composable () -> Unit, grounds: @Composable () -> Unit,
) = FoldHalves(
    first = {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            size()
            spacing()
        }
    },
    second = {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, top = 14.dp, end = 18.dp, bottom = 6.dp)) {
            grounds()
            MirroredRow(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 50.dp).topRule(1.dp, Hairline).testTag("reader-look-type")
                .action("set:r.more:typography", role = Role.Button)) {
                Text(stringResource(Res.string.reader_look_type_more), Modifier.weight(1f), color = Ink, fontSize = 15.sp, lineHeight = 18.sp,
                    fontWeight = FontWeight.Bold, fontFamily = UiFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("›", color = Ink, fontSize = 18.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, fontFamily = UiFont)
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                MirroredRow(Modifier.height(48.dp).testTag("reader-look-close").action("panel:look", role = Role.Button).padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr("Kapat"), color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont, maxLines = 1)
                    Icon("close", Modifier.size(18.dp), Ink)
                }
            }
        }
    },
)

/**
 * The index standing before the first fold of a phone that folds in three: the phone's own list,
 * with nothing to shut, since choosing from it turns the book beside it and leaves it where it is.
 */
@Composable
internal fun PhoneFoldIndex(state: UiState, book: DemoBook, modifier: Modifier) {
    val rule = Hairline
    Column(
        modifier.fillMaxWidth().fillMaxHeight().registerOverlayBounds("readingPanel").background(Paper).drawBehind {
            val thin = 1.dp.toPx()
            drawRect(rule, Offset(if (layoutDirection == LayoutDirection.Rtl) 0f else size.width - thin, 0f), Size(thin, size.height))
        }.consumeBackgroundTaps().testTag("reader-contents-panel"),
    ) { PhoneIndexPage(state, book, standing = true) }
}
