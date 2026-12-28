package io.github.zaryob.fumiha.reader

import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.rememberGraphicsLayer
import io.github.zaryob.fumiha.core.ui.LocalMotion
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.castsShadow
import io.github.zaryob.fumiha.core.ui.onThisScreen
import io.github.zaryob.fumiha.core.ui.paleCloth
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.ClothBrick
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.SlidingMark
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.footLine
import io.github.zaryob.fumiha.core.ui.registerOverlayBounds
import io.github.zaryob.fumiha.core.ui.rememberSlidingMark
import io.github.zaryob.fumiha.core.ui.risenEdge
import io.github.zaryob.fumiha.core.ui.slidingMark
import io.github.zaryob.fumiha.core.ui.slidingMarkRow
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.reader.resources.Res
import io.github.zaryob.fumiha.reader.resources.reader_split_close_notebook
import io.github.zaryob.fumiha.reader.resources.reader_split_close_tab
import io.github.zaryob.fumiha.state.UiState
import kotlin.math.ceil
import org.jetbrains.compose.resources.stringResource

/** The two tabs over the foot line of an upright phone. */
internal val PhoneSplitTabsHeight = 50.dp

/** The band of cloth between two pages one above the other on an upright phone. */
internal val PhoneBindingStacked = 8.dp

/** The band of cloth between two pages beside each other on a phone on its side; it takes its width from the second page. */
internal val PhoneBindingUpright = 12.dp

/** A phone with a notebook beside the book: the notebook is a bare sheet, and what its own line said is in its menu. */
@Composable
internal fun phoneSplit(): Boolean = phoneReader() && !LocalWindowLayout.current.threePanels

/** Which of two tabs is in view on an upright phone, where a second book or a translation takes the whole page. */
internal class PhoneSplitTabs(
    /** The page beside the book is in view, and not the book. */
    val sideFront: Boolean,
    /** Nothing stands beside the book yet: its other half is still being chosen, and there are no tabs. */
    val choosing: Boolean,
    /** The page in view is a translation or a list, which no pen writes on. */
    val penAway: Boolean,
    val show: (side: Boolean) -> Unit,
)

/**
 * The tabs of the reader, or null where two pages are laid out together. What is opened beside the
 * book comes to the front once; after that the tab last touched stays, through a turn of the phone too.
 * Of two books the front one is the reader the menu belongs to, so [other] is told when it is chosen.
 */
@Composable
internal fun phoneSplitTabs(state: UiState, live: Boolean, other: ReaderCompanion?): PhoneSplitTabs? {
    val kind = state.sideKind()
    val opened = when {
        kind == "translate" -> kind
        kind == "doc" && state.besideReader() -> "doc"
        else -> ""
    }
    var known by rememberSaveable { mutableStateOf("") }
    var translation by rememberSaveable { mutableStateOf(true) }
    val upright = live && selectionMenuIsSheet() && !LocalWindowLayout.current.threePanels
    LaunchedEffect(opened, upright, other != null) {
        if (opened == "doc" && other == null) return@LaunchedEffect
        if (opened == known) return@LaunchedEffect
        known = opened
        translation = true
        if (opened == "doc" && upright && !state.readsBeside()) other?.dispatch(TAB_TAKEN)
    }
    if (!upright || (opened.isEmpty() && kind != "other")) return null
    val books = kind == "doc"
    val sideFront = if (books) state.readsBeside() else kind == "translate" && translation
    return PhoneSplitTabs(sideFront, choosing = kind == "other", penAway = !books && (sideFront || kind == "other")) { side ->
        if (!books) translation = side
        else if (side != state.readsBeside()) other?.dispatch(TAB_TAKEN)
    }
}

/** Says a reader is the one in hand: anything asked of it does, and this changes nothing else. */
private const val TAB_TAKEN = "set:r.menu:false"

/**
 * The two pages behind the tabs. Both stay laid out, so neither loses its place or is made again
 * when the other is in view; the one that is not lies outside the window. [foot] is the room of the line under the tabs.
 */
@Composable
internal fun PhoneTabbedPages(
    tabs: PhoneSplitTabs, names: Pair<String, String>, foot: Dp, onClose: () -> Unit,
    first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit,
) = Box(Modifier.fillMaxSize().padding(bottom = foot).testTag("phone-split-tabbed")) {
    val moves = LocalMotion.current
    val layer = rememberGraphicsLayer()
    val pictured = !LocalPageTurnsItself.current
    val push = remember(pictured) { PagePush(tabs.sideFront, layer, pictured) }
    LaunchedEffect(push, tabs.sideFront, moves) { if (moves) push.goTo(tabs.sideFront) else push.settle(tabs.sideFront) }
    val sideFront = if (moves) push.side else tabs.sideFront
    val around = Modifier.fillMaxSize().padding(bottom = if (tabs.choosing) 0.dp else PhoneSplitTabsHeight).clipToBounds()
    Box(if (moves) push.both(around.settlesForPen(inHand = false) { push.settle() }) else around) {
        first(Modifier.fillMaxSize().inView(!sideFront, 0, push.takeIf { moves }))
        second(Modifier.fillMaxSize().inView(sideFront, 1, push.takeIf { moves }))
        if (moves) push.Leaving()
    }
    if (!tabs.choosing) SplitTabRow(names, tabs, onClose)
}

/**
 * Keeps a page its size and takes it out of sight, of touch and of what is read out, while [shown] is
 * false. With a [push] the page in place [index] comes in from its own side.
 */
private fun Modifier.inView(shown: Boolean, index: Int, push: PagePush?): Modifier = layout { page, room ->
    val placed = page.measure(room)
    layout(placed.width, placed.height) { placed.place(push?.place(index, placed.width) ?: if (shown) 0 else placed.width * 2, 0) }
}.then(if (shown) Modifier else Modifier.clearAndSetSemantics { }).let { push?.page(it, index) ?: it }

@Composable
private fun BoxScope.SplitTabRow(
    names: Pair<String, String>, tabs: PhoneSplitTabs, onClose: () -> Unit, mark: SlidingMark = rememberSlidingMark(tabs.sideFront),
) = Row(
    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(PhoneSplitTabsHeight).registerOverlayBounds("splitTabs")
        .risenEdge(1.dp).background(Paper).slidingMarkRow(mark).consumeBackgroundTaps().testTag("phone-split-tabs"),
) {
    val line = Accent

    @Composable
    fun tab(name: String, front: Boolean, tag: String, side: Boolean) = Row(
        Modifier.weight(1f).fillMaxHeight()
            .slidingMark(mark, side, front) {
                drawRect(paleCloth(line))
                footLine(line, 4.dp)
            },
    ) {
        Box(
            Modifier.weight(1f).fillMaxHeight().testTag(tag).semantics { selected = front }
                .clickable(role = Role.Tab) { tabs.show(side) }.padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(name, color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = if (front) FontWeight.Bold else FontWeight.Medium,
                fontFamily = UiFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (side) {
            val shut = stringResource(Res.string.reader_split_close_tab, name)
            Box(Modifier.width(44.dp).fillMaxHeight().testTag("phone-split-close").semantics { contentDescription = shut }
                .clickable(role = Role.Button, onClick = onClose), contentAlignment = Alignment.Center) { Icon("close", Modifier.size(18.dp), Ink) }
        }
    }
    tab(names.first, !tabs.sideFront, "phone-split-first", side = false)
    tab(names.second, tabs.sideFront, "phone-split-second", side = true)
}

/** The mark that takes the notebook away from under the book, at the corner of its sheet. */
@Composable
internal fun PhoneSplitClose(modifier: Modifier, onClose: () -> Unit) {
    val shut = stringResource(Res.string.reader_split_close_notebook)
    Box(
        modifier.padding(top = 4.dp, end = 6.dp).size(48.dp).registerOverlayBounds("splitClose").testTag("phone-split-close")
            .semantics { contentDescription = shut }.eInkAlone().clickable(role = Role.Button, onClick = onClose),
        contentAlignment = Alignment.Center,
    ) { Icon("close", Modifier.size(20.dp), Ink) }
}

/** The translation of a page on a phone, set to be read as a page of its own. */
@Composable
internal fun PhoneTranslationText(paragraphs: List<String>, ink: Color, modifier: Modifier) = Column(
    modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, top = 28.dp, end = 20.dp, bottom = 20.dp).testTag("side-translate-text"),
    verticalArrangement = Arrangement.spacedBy(14.dp),
) {
    paragraphs.forEach { Text(it, style = TextStyle(color = ink, fontFamily = FontFamily.Serif, fontSize = 17.sp, lineHeight = 27.sp, textAlign = TextAlign.Start,
        // Each paragraph keeps the whole height of its first and last line, so the space between two is the same as drawn.
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))) }
}

/** The band of cloth two pages are bound with, one above the other: its middle lies at [at]. */
internal fun DrawScope.stackedBinding(at: Float) {
    val thick = PhoneBindingStacked.toPx()
    drawRect(ClothBrick.onThisScreen().color, Offset(0f, at - thick / 2f), Size(size.width, thick))
}

/** The band between two pages side by side, from [at] on: cloth woven in waves, and its shadow on the page after it. */
internal fun DrawScope.uprightBinding(at: Float) {
    val wide = PhoneBindingUpright.toPx()
    drawRect(ClothBrick.onThisScreen().color, Offset(at, 0f), Size(wide, size.height))
    clipRect(at, 0f, at + wide, size.height) {
        // Rows of nested circles, each laid over the one above, so only the arcs stay in view.
        val radius = 8.dp.toPx()
        val thread = 0.48.dp.toPx()
        for (row in 0..ceil(size.height / (radius / 2f)).toInt() + 2) {
            val shift = if (row % 2 == 0) 0f else radius
            for (column in 0..1) {
                val center = Offset(at + column * radius * 2f - shift, row * radius / 2f)
                drawCircle(ClothBrick.onThisScreen().color, radius, center)
                for (ring in listOf(1f, 0.68f, 0.36f)) drawCircle(Color.White.copy(alpha = 0.5f), radius * ring, center, style = Stroke(thread))
            }
        }
    }
    if (castsShadow) drawRect(Brush.horizontalGradient(listOf(Color(0x3315171C), Color(0x0015171C)), startX = at + wide, endX = at + wide * 2f),
        Offset(at + wide, 0f), Size(wide, size.height))
}
