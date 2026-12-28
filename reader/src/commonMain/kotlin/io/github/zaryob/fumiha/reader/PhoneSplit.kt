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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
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
import androidx.compose.ui.platform.LocalDensity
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
import io.github.zaryob.fumiha.core.ui.notebookCloth
import io.github.zaryob.fumiha.core.ui.onThisScreen
import io.github.zaryob.fumiha.core.ui.paleCloth
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Cloth
import io.github.zaryob.fumiha.core.ui.ClothBrick
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalCloth
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.core.ui.LocalNotebookPane
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.SlidingMark
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.footLine
import io.github.zaryob.fumiha.core.ui.isOpenedPhone
import io.github.zaryob.fumiha.core.ui.registerOverlayBounds
import io.github.zaryob.fumiha.core.ui.rememberSlidingMark
import io.github.zaryob.fumiha.core.ui.risenEdge
import io.github.zaryob.fumiha.core.ui.roundCornerRoom
import io.github.zaryob.fumiha.core.ui.slidingMark
import io.github.zaryob.fumiha.core.ui.slidingMarkRow
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.reader.resources.Res
import io.github.zaryob.fumiha.reader.resources.reader_split_close_notebook
import io.github.zaryob.fumiha.reader.resources.reader_split_close_tab
import io.github.zaryob.fumiha.state.SPLIT_TAB_FORGET
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.notebookCover
import io.github.zaryob.fumiha.state.notebookTabActions
import io.github.zaryob.fumiha.state.notebookTabChosen
import io.github.zaryob.fumiha.state.splitInTabs
import io.github.zaryob.fumiha.state.splitTabAction
import io.github.zaryob.fumiha.state.splitTabbedAction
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
    /** The page beside the book is its notebook, which stands on its page as if it were alone. */
    val notebook: Boolean = false,
    val show: (side: Boolean) -> Unit,
)

/**
 * What the notebook's page behind a tab and the tabs tell each other. The notebook's own line stands
 * under the tabs, so its page keeps their room free over that line and says how high it is.
 */
internal class NotebookTabRoom(
    /** The tabs once more, still and without a touch of their own: seen under a sheet that rises over the page. */
    val picture: @Composable () -> Unit,
) {
    /** The height of the notebook's own line, in pixels; null until it has been laid out. */
    var foot by mutableStateOf<Int?>(null)

    /** The tabs have their place: no keyboard, pen bar, sheet or page of its own lies there. */
    var stands by mutableStateOf(true)
}

/** Set around a notebook's page that has a tab beside its book's; null everywhere else. */
internal val LocalNotebookTabRoom = staticCompositionLocalOf<NotebookTabRoom?> { null }

/** Whether the notebook beside a book has a tab of its own on this screen, and does not share the screen with the book. */
@Composable
internal fun notebookTakesTab(state: UiState): Boolean {
    val window = LocalWindowLayout.current
    return state.catalog != null && LocalNotebookPane.current != null && phoneReader() && selectionMenuIsSheet() &&
        !window.isOpenedPhone && !window.threePanels && state.splitInTabs(LocalEInk.current)
}

/** The notebook is open beside the book, behind a tab of its own. */
@Composable
private fun notebookHasTab(state: UiState): Boolean = state.sideKind() == "text" && !state.b("notes.elsewhere") && notebookTakesTab(state)

/** Tells Back, the hardware pen and the keys whether the notebook has a tab here; a notebook opened later is in front again. */
@Composable
internal fun NotebookTabTold(state: UiState) {
    val dispatch = LocalDispatch.current
    val tabbed = notebookHasTab(state)
    val open = state.sideKind() == "text"
    LaunchedEffect(tabbed) { if (state.b("r.splitTabbed") != tabbed) dispatch(splitTabbedAction(tabbed)) }
    LaunchedEffect(open) { if (!open && !state.notebookTabChosen()) dispatch(SPLIT_TAB_FORGET) }
}

/** What the reader's notebook button does where the notebook has a tab of its own; every other action is passed on as it is. */
@Composable
internal fun notebookTabDispatch(state: UiState, onward: (String) -> Unit): (String) -> Unit {
    if (!notebookTakesTab(state)) return onward
    val now by rememberUpdatedState(state)
    val next by rememberUpdatedState(onward)
    return remember { { action: String -> if (action == "notebookOpen") now.notebookTabActions().forEach(next) else next(action) } }
}

/** The colour of the notebook that is open, which its tab is marked in. */
@Composable
internal fun notebookTabCloth(state: UiState): Cloth {
    val notebook = state.studyNotebooks().firstOrNull { it.id == state.s("notes.active") }
    return notebookCloth(notebook?.let { notebookCover(it.cover, it.id)?.color } ?: "#1E1D1B")
}

/** Whether this screen is one where the two ways of laying out two pages can be chosen between. */
@Composable
internal fun splitFormIsAsked(): Boolean {
    val window = LocalWindowLayout.current
    return phoneReader() && selectionMenuIsSheet() && !window.isOpenedPhone && !window.threePanels
}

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
    val upright = live && selectionMenuIsSheet() && !LocalWindowLayout.current.threePanels &&
        (kind == "other" || state.splitInTabs(LocalEInk.current))
    val dispatch = LocalDispatch.current
    LaunchedEffect(opened, upright, other != null) {
        if (opened == "doc" && other == null) return@LaunchedEffect
        if (opened == known) return@LaunchedEffect
        known = opened
        translation = true
        if (opened == "doc" && upright && !state.readsBeside()) other?.dispatch(TAB_TAKEN)
    }
    if (notebookHasTab(state)) return PhoneSplitTabs(state.notebookTabChosen(), choosing = false, penAway = state.notebookTabChosen(), notebook = true) { side ->
        if (side != state.notebookTabChosen()) {
            if (state.s("r.tool.mode").isNotEmpty()) dispatch("dismissTool")
            dispatch(splitTabAction(side))
        }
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
 * With a notebook as the second page each of the two brings its own line, which goes and comes with it.
 */
@Composable
internal fun PhoneTabbedPages(
    tabs: PhoneSplitTabs, names: Pair<String, String>, foot: Dp, onClose: () -> Unit,
    first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit,
    /** The colour the second page's tab is marked in, where it is not the book's. */
    sideCloth: Cloth? = null,
) = Box(Modifier.fillMaxSize().padding(bottom = if (tabs.notebook) 0.dp else foot).testTag("phone-split-tabbed")) {
    val moves = LocalMotion.current
    val layer = rememberGraphicsLayer()
    val pictured = !LocalPageTurnsItself.current
    val push = remember(pictured) { PagePush(tabs.sideFront, layer, pictured) }
    LaunchedEffect(push, tabs.sideFront, moves) { if (moves) push.goTo(tabs.sideFront) else push.settle(tabs.sideFront) }
    val sideFront = if (moves) push.side else tabs.sideFront
    val around = Modifier.fillMaxSize().padding(bottom = if (tabs.choosing || tabs.notebook) 0.dp else PhoneSplitTabsHeight).clipToBounds()
    val latest by rememberUpdatedState(names)
    val room = remember(tabs.notebook) {
        if (!tabs.notebook) null else NotebookTabRoom {
            Box(Modifier.fillMaxWidth().height(PhoneSplitTabsHeight).clearAndSetSemantics { }) { SplitTabRow(latest, STILL_NOTEBOOK_TABS, onClose = {}) }
        }
    }
    Box(if (moves) push.both(around.settlesForPen(inHand = false) { push.settle() }) else around) {
        first(Modifier.fillMaxSize().inView(!sideFront, 0, push.takeIf { moves }))
        CompositionLocalProvider(LocalNotebookTabRoom provides room) { second(Modifier.fillMaxSize().inView(sideFront, 1, push.takeIf { moves })) }
        if (moves) push.Leaving()
    }
    if (tabs.choosing) return@Box
    if (room == null) return@Box SplitTabRow(names, tabs, onClose)
    // Over the line of the page that is in view.
    val line = if (!sideFront) foot else room.foot?.let { with(LocalDensity.current) { it.toDp() } } ?: (NotebookFootHeight + roundCornerRoom())
    if (!sideFront || room.stands) CompositionLocalProvider(LocalCloth provides (sideCloth.takeIf { tabs.sideFront } ?: LocalCloth.current)) {
        SplitTabRow(names, tabs, onClose, Modifier.padding(bottom = line))
    }
}

/** The line under a notebook's page on a phone, before it has been measured. */
private val NotebookFootHeight = 60.dp

private val STILL_NOTEBOOK_TABS = PhoneSplitTabs(sideFront = true, choosing = false, penAway = true, notebook = true) { }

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
    names: Pair<String, String>, tabs: PhoneSplitTabs, onClose: () -> Unit, place: Modifier = Modifier, mark: SlidingMark = rememberSlidingMark(tabs.sideFront),
) = Row(
    place.align(Alignment.BottomCenter).fillMaxWidth().height(PhoneSplitTabsHeight)
        // The still picture of the tabs is no place to touch, and the pen engine is not told of it.
        .then(if (tabs === STILL_NOTEBOOK_TABS) Modifier else Modifier.registerOverlayBounds("splitTabs"))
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
