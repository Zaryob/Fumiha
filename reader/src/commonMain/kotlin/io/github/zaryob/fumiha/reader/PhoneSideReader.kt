package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.castsShadow
import io.github.zaryob.fumiha.core.ui.paleCloth
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.LocalScreenEdges
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.intoEdges
import io.github.zaryob.fumiha.core.ui.registerOverlayBounds
import io.github.zaryob.fumiha.core.ui.risesFromFoot
import io.github.zaryob.fumiha.core.ui.roundCornerRoom
import io.github.zaryob.fumiha.core.ui.stripTextSize
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.bookmarksHere
import io.github.zaryob.fumiha.state.screenPage
import io.github.zaryob.fumiha.state.screenPages
import org.jetbrains.compose.resources.stringResource

/** The width of the bar down the edge of a phone on its side. */
internal val PhoneSideBarWidth = 68.dp

/** The room under the page's last line on a phone on its side: the line of what is read is drawn in it. */
internal val PhoneSideFoot: Dp @Composable get() = 12.dp + LocalScreenEdges.current.foot

/** How tall one of the menu's pages may be on a phone on its side: lines of the book stay in sight over it. */
internal val PhoneSideSheetHeight = 250.dp

/** A phone lying on its side: the reader keeps one bar down its edge, and the page has the whole height. */
@Composable
internal fun phoneOnSide(): Boolean = phoneReader() && LocalWindowLayout.current.usesSideBar

/** How much of the book lies behind the page being read, from 0 to 1. */
internal fun readFraction(page: Int, pages: Int): Float = if (pages <= 0) 0f else (page.toFloat() / pages).coerceIn(0f, 1f)

/** The bar's edge against the page: a hairline and a soft shadow that falls on the page beside it, or a line of ink on e-ink. */
internal fun Modifier.sideEdge(onLeft: Boolean): Modifier = drawBehind {
    val reach = 24.dp.toPx()
    val hair = 1.dp.toPx()
    if (!castsShadow) return@drawBehind drawRect(Ink, Offset(if (onLeft) size.width else -hair, 0f), Size(hair, size.height))
    val shade = listOf(Color.Transparent, Color(0x0515171C), Color(0x1215171C))
    if (onLeft) {
        drawRect(Brush.horizontalGradient(shade.reversed(), startX = size.width, endX = size.width + reach), Offset(size.width, 0f), Size(reach, size.height))
        drawRect(Color(0x1415171C), Offset(size.width, 0f), Size(hair, size.height))
    } else {
        drawRect(Brush.horizontalGradient(shade, startX = -reach, endX = 0f), Offset(-reach, 0f), Size(reach, size.height))
        drawRect(Color(0x1415171C), Offset(-hair, 0f), Size(hair, size.height))
    }
}

/**
 * The reader's bar on a phone lying on its side: the way to the shelf, listening, the book's
 * notebook, the pen, the menu, and the page at its foot. While the book is read aloud the bar holds
 * the speech's own buttons; the menu, opened by a touch on the page, brings these back.
 */
@Composable
internal fun PhoneSideBar(
    state: UiState, menu: Boolean, speaking: Boolean,
    /** Whether the page can be written on now, with this reader's own pen. */
    penShown: Boolean,
    /** The page's number at the bar's foot; empty where it is said elsewhere. */
    place: String,
    /** The pen of the notebook standing beside the book, in the pen's place; null where there is none. */
    notebookPen: (@Composable (Modifier) -> Unit)? = null,
) {
    val onLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    Column(
        Modifier.fillMaxHeight().width(PhoneSideBarWidth).registerOverlayBounds("readerSideBar")
            .sideEdge(onLeft).intoEdges(Paper).background(Paper).consumeBackgroundTaps().testTag("phone-side-bar"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (speaking) {
            SpeechCells(state)
            return@Column
        }
        SideCell(tr("Kitaplık"), "lib", icon = "back")
        if ((state.b("r.ttsSupported") || state.b("r.tts")) && !state.menuOnSide()) {
            val reading = state.b("r.tts")
            SideCell(stringResource(if (reading) Res.string.tools_speech_finish else Res.string.tools_listen), "tts",
                icon = if (reading) "stop" else "speak", tag = "reader-listen")
        }
        // The notebook standing beside the book is marked here, and a touch takes it away again.
        val beside = notebookPen != null
        SideCell(stringResource(Res.string.reader_menu_notebook), if (beside) sideCloseAction(state) else "notebookOpen", icon = "notes", tag = "reader-notebook",
            active = beside && !menu, said = stringResource(if (beside) Res.string.reader_split_close_notebook else Res.string.reader_menu_notebook))
        notebookPen?.invoke(Modifier.weight(1f).fillMaxWidth())
        if (penShown) SideCell(tr("Kalem"), "penStart", icon = "pen", tag = "reader-menu-pen", active = state.b("r.pen.on") && !menu)
        SideCell(tr("Menü"), "zact:menu", tag = "reader-side-menu", active = menu) { MenuLines() }
        if (place.isNotEmpty()) Box(Modifier.fillMaxWidth().heightIn(min = 30.dp).padding(bottom = 2.dp), contentAlignment = Alignment.Center) {
            // A long number takes two lines: the bar is no wider for a book of a thousand pages.
            val long = place.length > 9
            Text(if (long) place.replace(" / ", " /\n") else place, Modifier.testTag("reader-page-indicator"), color = Ink,
                fontSize = stripTextSize(if (long) 11 else 13), lineHeight = stripTextSize(if (long) 13 else 18),
                fontWeight = FontWeight.SemiBold, fontFamily = UiFont, textAlign = TextAlign.Center, maxLines = 2, softWrap = false)
        }
    }
}

/** What is done while the book is read aloud, in the bar's own cells. */
@Composable
private fun ColumnScope.SpeechCells(state: UiState) {
    val paused = state.b("r.ttsPaused")
    val single = state.b("r.ttsSingle")
    SideCell(stringResource(Res.string.tools_speech_finish), "tts", icon = "stop")
    SideCell(stringResource(Res.string.reader_speech_back), "ttsSkip:-1", icon = "prevch", said = stringResource(Res.string.tools_speech_previous))
    SideCell(
        stringResource(if (paused) Res.string.tools_speech_resume else if (state.b("r.ttsWaiting")) Res.string.tools_speech_making else Res.string.tools_speech_pause),
        "ttsPause", tag = "tts-play-pause",
    ) {
        Box(Modifier.size(50.dp, 38.dp).background(Ink), contentAlignment = Alignment.Center) { Icon(if (paused) "play" else "pause", Modifier.size(22.dp), Paper) }
    }
    SideCell(stringResource(Res.string.reader_speech_ahead), "ttsSkip:1", icon = "nextch", said = stringResource(Res.string.tools_speech_next))
    // One sentence alone on the screen, or back to the page with it underlined.
    SideCell(stringResource(if (single) Res.string.tools_speech_page else Res.string.tools_speech_single_short), "tog:r.ttsSingle",
        said = stringResource(if (single) Res.string.tools_speech_page else Res.string.tools_speech_single)) {
        if (single) Icon("page", Modifier.size(22.dp), Ink) else LookLetters(Ink)
    }
    SideCell(stringResource(Res.string.tools_speech_speed), "tog:r.ttsOptions", active = state.b("r.ttsOptions"),
        said = stringResource(Res.string.tools_speech_options) + ", " + speedText(state.n("r.speed", 1.0))) {
        Text(speedText(state.n("r.speed", 1.0)), color = Ink, fontSize = stripTextSize(16), lineHeight = stripTextSize(22),
            fontWeight = FontWeight.Bold, fontFamily = UiFont, maxLines = 1, softWrap = false)
    }
}

/** The look's own sign: two letters in the menu's heavy type. */
@Composable
private fun LookLetters(ink: Color) = Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
    Text("Aa", color = ink, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = UiFont,
        letterSpacing = (-0.2).sp, maxLines = 1, softWrap = false)
}

/** Three short lines: the menu's sign, as in the foot line of an upright phone. */
@Composable
private fun MenuLines() {
    val ink = Ink
    Canvas(Modifier.size(22.dp)) {
        for (y in listOf(6f, 11f, 16f)) drawLine(ink, Offset(3.dp.toPx(), y.dp.toPx()), Offset(19.dp.toPx(), y.dp.toPx()), 1.7.dp.toPx(), StrokeCap.Round)
    }
}

/** The pen's cell where the pen is not this reader's own, but the notebook's beside it. */
@Composable
internal fun PhoneSidePenCell(modifier: Modifier, active: Boolean, onTouch: () -> Unit) = CellBody(
    modifier.testTag("reader-menu-pen"), tr("Kalem"), active, tr("Kalem"),
    Modifier.clickable(role = Role.Button, onClick = onTouch),
) { Icon("pen", Modifier.size(20.dp), Ink) }

@Composable
private fun ColumnScope.SideCell(
    label: String, action: String, icon: String? = null, tag: String = "", active: Boolean = false,
    /** What is read out, where the word under the sign is a short one. */
    said: String = label,
    sign: @Composable () -> Unit = { if (icon != null) Icon(icon, Modifier.size(20.dp), Ink) },
) = CellBody(
    Modifier.weight(1f).fillMaxWidth().then(if (tag.isEmpty()) Modifier else Modifier.testTag(tag)), label, active, said,
    Modifier.action(action, role = Role.Button), sign,
)

/** One cell of the bar: a sign over its word; the one that is open lies on a wash of the book's colour. */
@Composable
private fun CellBody(modifier: Modifier, label: String, active: Boolean, said: String, touch: Modifier, sign: @Composable () -> Unit) {
    val line = Accent
    Column(
        modifier
            .semantics { selected = active; contentDescription = said }
            .then(if (active) Modifier.background(paleCloth(line)).drawBehind { drawRect(line, Offset.Zero, Size(4.dp.toPx(), size.height)) } else Modifier)
            .then(touch),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        sign()
        Text(label, color = Ink, fontSize = stripTextSize(25) * 0.5f, lineHeight = stripTextSize(15), fontFamily = UiFont,
            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1, softWrap = false, textAlign = TextAlign.Center)
    }
}

/** How far the book is read, as a line along the very foot of the page. */
@Composable
internal fun PhoneSideProgress(state: UiState, modifier: Modifier) {
    val line = Accent
    val share = readFraction(state.screenPage, state.screenPages)
    val fromRight = state.rightToLeft
    // A flowing book's own night and sepia grounds are a shade off the paper the reader draws under
    // the page; the room at its foot takes the book's, so no strip shows there.
    val ground = when {
        !state.b("r.epub") || !LocalScreenEdges.current.none -> Color.Transparent
        state.isNightMode() -> Color.Black
        state.readingBackground() == "sepia" -> Color(0xFFFAF4E8)
        else -> Color.Transparent
    }
    Canvas(modifier.fillMaxWidth().height(PhoneSideFoot).testTag("phone-side-progress")) {
        val wide = size.width * share
        val thick = 4.dp.toPx()
        drawRect(ground)
        drawRect(line, Offset(if (fromRight) size.width - wide else 0f, size.height - thick), Size(wide, thick))
    }
}

/** The contents on a phone on its side: a page of its own over the book and the bar alike. */
@Composable
internal fun PhoneSideContents(state: UiState, book: DemoBook) = Column(
    Modifier.risesFromFoot().fillMaxSize().imePadding().registerOverlayBounds("readingPanel").intoEdges(Paper).background(Paper).consumeBackgroundTaps()
        .padding(bottom = roundCornerRoom()).testTag("reader-menu"),
) { PhoneIndexPage(state, book) }

/**
 * The strip under the menu on a phone on its side: everything the menu leads to stands in one row,
 * since the bar beside it already has what is done with one touch.
 */
@Composable
internal fun PhoneSideStrip(state: UiState, ink: Color, ground: Color?) {
    val dispatch = LocalDispatch.current
    val panel = state.s("r.panel")
    // The page beside the book has no bookmarks of this book's and nothing of its own to send out.
    val onBook = !state.menuOnSide()
    val corner = roundCornerRoom()
    MirroredRow(
        Modifier.fillMaxWidth().intoEdges(ground ?: PaperTint).background(ground ?: PaperTint).padding(start = corner / 2, bottom = corner)
            .height(if (LocalDensity.current.fontScale > 1.3f) 72.dp else 62.dp),
    ) {
        StripCell("toc", tr("İçindekiler"), "reader-menu-toc", ink, panel == "toc") { dispatch("readerIndex:toc") }
        StripCell("aa", tr("Görünüm"), "reader-menu-look", ink, panel in lookPanels) { dispatch("panel:look") }
        StripCell("search", tr("Ara"), "reader-menu-find", ink) { dispatch("find") }
        if (onBook) StripCell("bookmark", tr("Yer imi"), "reader-menu-bookmark", ink, state.bookmarksHere.isNotEmpty()) { dispatch("bm") }
        StripCell("split", tr("Yan yana"), "reader-menu-split", ink, panel == "split") { dispatch("panel:split") }
        if (onBook) StripCell("share", tr("Paylaş"), "reader-menu-share", ink) {
            dispatch("panel:more")
            dispatch("set:r.more:export")
        }
        StripCell("menu", stringResource(Res.string.reader_menu_more), "reader-menu-more", ink, panel == "more") { dispatch("panel:more") }
    }
}

@Composable
private fun RowScope.StripCell(icon: String, label: String, tag: String, ink: Color, chosen: Boolean = false, onTouch: () -> Unit) {
    val line = Accent
    Column(
        Modifier.weight(1f).fillMaxHeight().testTag(tag)
            .semantics { role = Role.Button; selected = chosen; contentDescription = label }
            .clickable(onClick = onTouch)
            .then(if (chosen) Modifier.drawBehind { drawRect(line, Offset(0f, size.height - 4.dp.toPx()), Size(size.width, 4.dp.toPx())) } else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
    ) {
        if (icon == "aa") LookLetters(ink) else Icon(icon, Modifier.size(22.dp), ink)
        Text(label, color = ink, fontSize = stripTextSize(13), lineHeight = stripTextSize(16), fontFamily = UiFont,
            fontWeight = if (chosen) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1, softWrap = false, textAlign = TextAlign.Center)
    }
}
