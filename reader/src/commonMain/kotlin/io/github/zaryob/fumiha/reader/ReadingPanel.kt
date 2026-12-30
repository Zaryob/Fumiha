package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.castsShadow
import io.github.zaryob.fumiha.core.ui.onThisScreen
import io.github.zaryob.fumiha.core.ui.drawGreyHighlightEdge
import io.github.zaryob.fumiha.core.ui.highlightsInGrey
import io.github.zaryob.fumiha.core.ui.highlightGrey
import io.github.zaryob.fumiha.core.ui.phoneLayout
import io.github.zaryob.fumiha.core.ui.TitleFont
import androidx.compose.ui.graphics.drawscope.Stroke
import io.github.zaryob.fumiha.reader.resources.*

import io.github.zaryob.fumiha.core.ui.stripTextSize
import io.github.zaryob.fumiha.core.ui.drawSliderThumb
import io.github.zaryob.fumiha.core.ui.percent
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.SliderThumbRadius
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import io.github.zaryob.fumiha.data.wordsUnderTitle
import io.github.zaryob.fumiha.state.bookmarkWords
import io.github.zaryob.fumiha.state.quoteNoteId
import io.github.zaryob.fumiha.state.quotePasses
import io.github.zaryob.fumiha.state.bookmarksHere
import io.github.zaryob.fumiha.state.chapterHeading
import io.github.zaryob.fumiha.state.readerTabs
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.testTag
import io.github.zaryob.fumiha.core.ui.InkTertiary
import androidx.compose.ui.semantics.contentDescription
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import io.github.zaryob.fumiha.state.minutesLeftInBook
import io.github.zaryob.fumiha.state.PAGE_MARGIN_VERTICAL_MAX
import io.github.zaryob.fumiha.state.screenSleepMinutes
import io.github.zaryob.fumiha.state.screenStay
import io.github.zaryob.fumiha.state.screenStayMinutes
import io.github.zaryob.fumiha.state.inkMarkGroups
import io.github.zaryob.fumiha.state.inkSheetPage
import io.github.zaryob.fumiha.state.InkSnippet
import io.github.zaryob.fumiha.state.inkSnippet
import io.github.zaryob.fumiha.state.parseInkFieldsList
import io.github.zaryob.fumiha.state.DemoBook
import io.github.zaryob.fumiha.state.NoteFilter
import io.github.zaryob.fumiha.state.noteChapter
import io.github.zaryob.fumiha.state.noteFilter
import io.github.zaryob.fumiha.state.ReaderResult
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.pageAtShown
import io.github.zaryob.fumiha.state.screenPage
import io.github.zaryob.fumiha.state.screenPageOf
import io.github.zaryob.fumiha.state.screenPages
import io.github.zaryob.fumiha.state.shownPage
import io.github.zaryob.fumiha.state.shownPageOf
import io.github.zaryob.fumiha.state.shownPages
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.B
import io.github.zaryob.fumiha.core.ui.plane
import io.github.zaryob.fumiha.core.ui.ClothEdge
import io.github.zaryob.fumiha.core.ui.ChosenClothLine
import io.github.zaryob.fumiha.core.ui.SliderLine
import io.github.zaryob.fumiha.core.ui.tabletNight
import io.github.zaryob.fumiha.core.ui.chosenCloth
import io.github.zaryob.fumiha.core.ui.tabletLayout
import io.github.zaryob.fumiha.core.ui.ruleColour
import io.github.zaryob.fumiha.core.ui.BlackSlider
import io.github.zaryob.fumiha.core.ui.CardShape
import io.github.zaryob.fumiha.core.ui.Choice
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Pager
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.currentLook
import io.github.zaryob.fumiha.core.ui.PaperLift
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.PillShape
import io.github.zaryob.fumiha.core.ui.Segment
import io.github.zaryob.fumiha.core.ui.SheetTopShape
import io.github.zaryob.fumiha.core.ui.SlidingMark
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.Toggle
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.registerOverlayBounds
import io.github.zaryob.fumiha.core.ui.rememberSlidingMark
import io.github.zaryob.fumiha.core.ui.roundCornerRoom
import io.github.zaryob.fumiha.core.ui.settlesInPlace
import io.github.zaryob.fumiha.core.ui.slidingMark
import io.github.zaryob.fumiha.core.ui.slidingMarkRow
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.core.ui.eInkCell
import io.github.zaryob.fumiha.core.ui.buttonWeight
import io.github.zaryob.fumiha.core.ui.eInkPress
import io.github.zaryob.fumiha.core.ui.LocalEInk
import androidx.compose.foundation.layout.wrapContentHeight
import kotlin.math.ceil
import kotlin.math.roundToInt

@Composable
internal fun ReadingPanel(
    state: UiState, book: DemoBook, flow: Boolean, viewportHeight: Dp, modifier: Modifier,
) {
    val panel = state.s("r.panel")
    val live = state.catalog != null
    if (live) {
        ReadingMenuStrip(state, book, flow, viewportHeight, modifier)
        return
    }
    val maxHeight = viewportHeight * .45f
    val compact = maxHeight < 360.dp
    val height = (viewportHeight * .4f).coerceIn(minOf(360.dp, maxHeight), maxHeight)
    Column(
        modifier
            .fillMaxWidth()
            .height(height)
            .registerOverlayBounds("readingPanel")
            .background(Paper)
            .risenEdge(1.5.dp)
            .consumeBackgroundTaps()
            .clipToBounds(),
    ) {
        MirroredRow(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .bottomRule(1.dp)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val tabs = if (live) listOf(
                Tool("page", "open", stringResource(Res.string.reader_navigation)) to "set:r.panel:null",
                Tool("look", "aa", "Görünüm") to "panel:look",
                Tool("notes", "note", stringResource(Res.string.reader_note_index)) to "readerIndex:notes",
                Tool("display", "light", stringResource(Res.string.reader_display)) to "panel:display",
                Tool("more", "more", "Daha fazla") to "panel:more",
            ) else listOf(
                Tool("page", "open", "Sayfa") to "set:r.panel:null",
                Tool("toc", "toc", "İçindekiler") to "panel:toc",
                Tool("look", "aa", "Görünüm") to "panel:look",
            ) + (if (book.fixed) listOf(Tool("layout", "layout", "Yerleşim") to "panel:layout") else emptyList()) +
                (Tool("more", "more", "Daha fazla") to "panel:more")

            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEach { (tab, action) ->
                    val notes = panel == "toc" && state.s("r.toc") in listOf("notes", "ink")
                    val active = tab.key == panel ||
                        (tab.key == "page" && (panel.isEmpty() || live && panel == "toc" && !notes)) ||
                        (tab.key == "notes" && notes) ||
                        (tab.key == "look" && panel == "layout")
                    Column(
                        Modifier
                            .fillMaxHeight()
                            .widthIn(min = 48.dp)
                            .semantics { this.selected = active }
                            .action(action)
                            .padding(horizontal = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Row(
                            Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(tab.icon, Modifier.size(16.dp), if (active) Ink else InkSecondary)
                            Text(
                                tr(tab.label),
                                color = if (active) Ink else InkSecondary,
                                fontSize = 14.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                        Box(
                            Modifier
                                .width(28.dp)
                                .height(2.5.dp)
                                .background(if (active) Ink else Color.Transparent),
                        )
                    }
                }
            }
            T("Masam", "split:text", icon = "split", selected = state.s("r.split").isNotEmpty(), horizontalPadding = 10.dp, fontSize = 13)
        }
        val scroll = if (panel in listOf("look", "layout", "display", "more") || (compact && panel != "toc")) {
            Modifier.verticalScroll(key(panel) { rememberScrollState() })
        } else Modifier
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).clipToBounds().then(scroll),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PanelBody(state, book, flow, viewportHeight, panel, live)
        }
    }
}

/**
 * The reader's menu: where the reader is in the book, and under it the four pages every book and
 * notebook has in the same places: where to go, how it looks, what stands beside it, and the rest.
 * A page opens in the place of the position line, so one thing is asked at a time.
 */
@Composable
private fun ReadingMenuStrip(state: UiState, book: DemoBook, flow: Boolean, viewportHeight: Dp, modifier: Modifier) {
    val panel = state.s("r.panel")
    val moreSub = state.s("r.more")
    // A low screen shows either the page or the panel: half of each was too little of both.
    val low = LocalWindowLayout.current.isShortWindow
    // Beside the reader's one bar there is no top bar over the page to keep clear of: the menu
    // may take the page's whole height, so a short list is whole and a long one shows the most of itself.
    val topBar = if (LocalWindowLayout.current.usesSideBar) 0.dp else 56.dp
    val bodyMax = (if (low) viewportHeight - topBar - 70.dp else viewportHeight * .55f - 64.dp).coerceAtLeast(110.dp)
    // Over the keyboard a list has what is left under the top bar, and the menu's own buttons make
    // room for it: the search box slid under the bar with what was being typed in it.
    val keyboard = with(LocalDensity.current) { WindowInsets.ime.getBottom(this).toDp() }
    val typing = keyboard > 0.dp && panel == "toc"
    val tocHeight = menuListHeight(viewportHeight, bodyMax, low).let { height ->
        if (typing) minOf(height, (viewportHeight - keyboard - topBar).coerceAtLeast(110.dp)) else height
    }
    Column(
        modifier
            .fillMaxWidth()
            // A page number typed into the position line stays in sight above the keyboard.
            .imePadding()
            .registerOverlayBounds("readingPanel")
            .background(Paper)
            .risenEdge(1.dp)
            .consumeBackgroundTaps()
            .testTag("reader-menu"),
    ) {
        // Two different things on screen: the menu says under which of them it stands, as the
        // status line under the pages does while the menu is shut.
        if (panel.isEmpty() && state.sideKind().isNotEmpty() && !state.sideAcross() && state.catalog != null) {
            MenuPageHalves(state, book)
        }
        run {
            val list = panel == "more" || panel == "split" || panel == "notebook"
            val panelBox = when {
                // Whatever the keyboard leaves, the strip under the list keeps its own height.
                panel == "toc" -> Modifier.weight(1f, fill = false).fillMaxWidth().height(tocHeight)
                else -> Modifier.fillMaxWidth().heightIn(max = bodyMax)
                    .verticalScroll(key(panel, moreSub) { rememberScrollState() })
            }
            Column(
                panelBox
                    .padding(horizontal = 22.dp, vertical = if (list) 6.dp else 12.dp)
                    .clipToBounds()
                    .testTag("reader-menu-panel"),
                verticalArrangement = Arrangement.spacedBy(if (panel == "more" || panel == "notebook") 0.dp else if (panel.isEmpty()) 2.dp else 10.dp),
            ) {
                PanelBody(state, book, flow, viewportHeight, panel, live = true)
            }
        }
        val fontScale = LocalDensity.current.fontScale
        val corner = roundCornerRoom()
        if (!typing) MirroredRow(
            // The rule belongs to the strip: drawn under the panel it scrolled out of sight with a long one.
            // On a tablet the strip lies over the page above it, and casts a soft shadow on it.
            Modifier.fillMaxWidth().then(if (tabletLayout()) Modifier.risenEdge(1.dp) else Modifier.topRule(1.dp)).padding(start = corner / 2, end = corner / 2, bottom = corner)
                .height(if (fontScale > 1.3f) 84.dp else 66.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            val cell = Modifier.weight(1f)
            MenuStripButton("toc", tr("İçindekiler"), "readerIndex:toc", panel == "toc", cell, tag = "reader-menu-toc")
            MenuStripButton("aa", tr("Görünüm"), "panel:look", panel in lookPanels, cell, tag = "reader-menu-look")
            MenuStripButton("split", stringResource(Res.string.reader_menu_split), "panel:split", panel == "split", cell, tag = "reader-menu-split")
            MenuStripButton("more", stringResource(Res.string.reader_menu_more), "panel:more", panel == "more", cell, tag = "reader-menu-more")
        }
    }
}

/**
 * How tall the menu's lists are: chapters, bookmarks, notes and the search. On a phone the search box
 * and the filters over the notes left one row of the notes in sight, so a list takes most of the
 * screen there; on a tablet half of it holds enough rows. [bodyMax] is what any other page may take.
 */
internal fun menuListHeight(viewportHeight: Dp, bodyMax: Dp, low: Boolean): Dp = when {
    low -> (viewportHeight * .44f - 64.dp).coerceIn(minOf(300.dp, bodyMax), bodyMax)
    viewportHeight < 1000.dp -> (viewportHeight * .72f - 66.dp).coerceAtLeast(minOf(300.dp, bodyMax))
    else -> viewportHeight * .5f - 64.dp
}

/**
 * The two halves of the status line, repeated at the menu's head while it covers the real ones:
 * the page the menu belongs to is under a heavy rule, the other under a hairline. Side by side
 * they keep the order of the pages; one above the other, only the menu's own page is named.
 * The notebook beside a book has a menu of its own, which marks the notebook's half.
 */
@Composable
internal fun MenuPageHalves(
    state: UiState, book: DemoBook,
    /** The menu is the notebook's, standing beside the book: the notebook's half is the marked one. */
    onNotebook: Boolean = false,
) {
    val onSide = onNotebook || state.menuOnSide()
    val sideName = when (state.sideKind()) {
        "text" -> (state.studyNotebooks().firstOrNull { it.id == state.s("notes.active") } ?: state.studyNotebooks().firstOrNull())?.title
            ?: stringResource(Res.string.reader_menu_notebook)
        "translate" -> stringResource(Res.string.reader_side_translation)
        "other" -> stringResource(Res.string.reader_side_other)
        else -> state.s("r.compare.title")
    }
    val bookPlace = "${state.screenPage} / ${state.screenPages}"
    val sidePlace = if (state.sideHasPages()) "${state.i("r.compare.page", 1)} / ${state.i("r.compare.total")}" else state.s("r.compare.place")
    // Of two books side by side, the one the menu is open on may be the one in the side page's place.
    val here = state.readsBeside()
    val stacked = state.s("r.splitStyle") != "h" || pagesStackOnly()
    @Composable fun half(name: String, place: String, marked: Boolean, modifier: Modifier) {
        PaneStatus(state, modifier.testTag(if (marked) "menu-half-marked" else "menu-half"), marked = marked) {
            PaneStatusText(state, name, fill = true)
            if (place.isNotEmpty()) PaneStatusText(state, place, fill = false)
        }
    }
    if (stacked) {
        // One above the other, the upper page keeps its own half in sight; only the lower page's,
        // which the menu covers, is said again here.
        val sideIsLower = !sidesSwapped(phoneLayout(), state.b("r.splitSwap"))
        if (here) {
            if (sideIsLower) half(book.t, bookPlace, true, Modifier)
        } else if (onSide && sideIsLower) half(sideName, sidePlace, true, Modifier)
        else if (!onSide && !sideIsLower) half(book.t, bookPlace, true, Modifier)
        return
    }
    val share = splitStopOf(state.s("r.splitRatio")).bookShare
    Row(Modifier.fillMaxWidth()) {
        // The share is the first page's; this state's book stands in the other place when it reads beside.
        val bookHalf: @Composable () -> Unit = { half(book.t, bookPlace, !onSide, Modifier.weight(if (here) 1f - share else share)) }
        val sideHalf: @Composable () -> Unit = { half(sideName, sidePlace, onSide, Modifier.weight(if (here) share else 1f - share)) }
        if (sidesSwapped(phoneLayout(), state.b("r.splitSwap")) != here) { sideHalf(); bookHalf() } else { bookHalf(); sideHalf() }
    }
}

/** The page's number on e-ink stands in a frame, since a touch on it asks for another. */
@Composable
internal fun Modifier.eInkPlace(): Modifier =
    if (LocalEInk.current) eInkAlone().height(44.dp).wrapContentHeight().padding(horizontal = 12.dp) else this

/** The panels that are the look page or one of its own sub-pages. */
internal val lookPanels = setOf("look", "layout", "display", "refresh")

@Composable
internal fun MenuStripButton(icon: String, label: String, action: String, active: Boolean, modifier: Modifier, tag: String) {
    Column(
        modifier
            .fillMaxHeight()
            .testTag(tag)
            .semantics { selected = active; contentDescription = label }
            .eInkCell(active, paper = null)
            .action(action)
            // The open page's button is framed, so which one is open does not rest on a bolder word. On a
            // colour tablet it lies on the book's pale cloth.
            .then(if (LocalEInk.current) Modifier else if (active && tabletLayout()) Modifier.chosenCloth(Accent) else if (active) Modifier.drawBehind {
                val stroke = 2.dp.toPx()
                val inset = 3.dp.toPx() + stroke / 2
                drawRect(Ink, Offset(inset, inset), Size(size.width - inset * 2, size.height - inset * 2), style = Stroke(stroke))
            } else Modifier)
            .padding(start = 6.dp, end = 6.dp, top = 9.dp, bottom = 7.dp)
            .settlesInPlace(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
    ) {
        // The look's own sign is two letters; a tablet sets them in the menu's heavy type, in the same box.
        if (icon == "aa" && tabletLayout()) Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            Text("Aa", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, fontFamily = UiFont, letterSpacing = (-0.2).sp,
                maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
        } else Icon(icon, Modifier.size(24.dp), Ink)
        // Four words share the width, so each stands whole on one line on the narrowest phone.
        Text(
            label,
            color = Ink,
            fontSize = stripTextSize(if (LocalWindowLayout.current.widthDp < 400) 12 else 13),
            lineHeight = stripTextSize(15),
            fontWeight = if (active) FontWeight.Bold else buttonWeight(FontWeight.Medium),
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun MenuListRow(
    label: String,
    action: String,
    modifier: Modifier = Modifier,
    trailing: String = "›",
    lastRow: Boolean = false,
    icon: String? = null,
) {
    MirroredRow(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            // The rows are parted by a thin grey rule.
            .let { if (lastRow) it else it.bottomRule(1.dp, Hairline) }
            .action(action)
            .semantics { contentDescription = label },
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (icon != null) Icon(icon, Modifier.padding(end = 14.dp).size(24.dp), Ink)
        // On a phone a row's name is a little heavier, as the rows of its other lists are.
        Text(label, Modifier.weight(1f).padding(end = 12.dp, top = 6.dp, bottom = 6.dp), color = Ink, fontSize = 15.sp,
            fontWeight = if (phoneLayout()) FontWeight.SemiBold
            else if (tabletLayout()) FontWeight.Medium else null)
        // The mark that the row leads on is a drawn arrow on e-ink, after what the row is set to.
        val arrow = LocalEInk.current && trailing.endsWith("›")
        Text(if (arrow) trailing.dropLast(1).trimEnd() else trailing, Modifier.widthIn(max = 180.dp), color = InkSecondary, fontSize = 14.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (arrow) Icon("right", Modifier.padding(start = 8.dp).size(22.dp), Ink)
    }
}

@Composable
internal fun SubListBackRow(title: String, action: String = "set:r.more:null") {
    val backLabel = tr("Geri")
    MirroredRow(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .bottomRule(1.dp)
            .action(action)
            .semantics { contentDescription = backLabel },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("‹", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Text(title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.PanelBody(state: UiState, book: DemoBook, flow: Boolean, viewportHeight: Dp, panel: String, live: Boolean) {
    when (panel) {
        "toc" -> if (state.menuOnSide()) SideContents(state) else Contents(state, book)
        "look" -> if (live) LookPage(state, book, flow) else if (flow && !book.fixed) LookFlow(state) else LookFixed(state, isPdf = book.f == "PDF")
        "layout" -> LayoutPanel(state)
        "notebook" -> {
            val activeNb = state.studyNotebooks().firstOrNull { it.id == state.s("notes.active") }
                ?: state.studyNotebooks().firstOrNull()
            Text(
                activeNb?.title ?: stringResource(Res.string.reader_menu_notebook),
                Modifier.padding(bottom = 8.dp),
                color = Ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            MenuListRow(
                label = stringResource(Res.string.reader_open_split_desk),
                action = "split:text",
                trailing = if (state.s("r.split") == "text") "${tr("Açık")} ›" else "›",
            )
            MenuListRow(label = stringResource(Res.string.reader_open_full_notebook), action = "notebookOpen")
            MenuListRow(label = stringResource(Res.string.reader_notes_and_highlights), action = "readerIndex:notes")
            MenuListRow(label = stringResource(Res.string.reader_export_notebook), action = "exportStudyNote", lastRow = true)
        }
        // The screen's settings were a page of their own once; a shortcut that still names it lands here.
        "display" -> if (live) LookPage(state, book, flow) else DisplayPanel(state)
        "refresh" -> {
            SubListBackRow(stringResource(Res.string.reader_menu_refresh), action = "panel:look")
            RefreshControls(state)
        }
        "split" -> if (live) SplitControls(state, book) else MorePanel(state)
        "more" -> if (live) LiveMorePanel(state, book) else MorePanel(state)
        else -> ReadingControls(state, book, flow)
    }
}

/**
 * What is used seldom: the other open books, exports, the book's own tools, settings, and the way
 * out of the book. The pen is not here; its one place is the button on the page.
 */
@Composable
private fun LiveMorePanel(state: UiState, book: DemoBook) {
    val fixed = book.fixed
    val sub = state.s("r.more")
    val open = state.readerTabs().mapNotNull { id -> state.books.firstOrNull { it.id == id } }
    when (sub) {
        "books" -> {
            SubListBackRow(stringResource(Res.string.reader_frame_open_books))
            val reading = stringResource(Res.string.reader_frame_reading_now)
            open.forEachIndexed { index, other ->
                MenuListRow(
                    label = other.t,
                    action = "open:${other.id}",
                    trailing = if (other.id == book.id) reading else "›",
                    lastRow = index == open.lastIndex,
                )
            }
        }
        "export" -> {
            SubListBackRow(stringResource(Res.string.reader_export))
            MenuListRow(label = stringResource(Res.string.tools_notes_export), action = "exportNotes")
            if (fixed) {
                MenuListRow(label = stringResource(Res.string.tools_ink_pdf_export), action = "exportInkPdf")
            }
            MenuListRow(label = stringResource(Res.string.reader_export_notebook), action = "exportStudyNote", lastRow = true)
        }
        "settings" -> {
            SubListBackRow(tr("Ayarlar"))
            if (fixed && state.b("r.searchSupported")) {
                MenuListRow(label = stringResource(Res.string.tools_select_text), action = "pdfSelect")
            }
            if (fixed) {
                MenuListRow(label = stringResource(Res.string.reader_pen_marks), action = "inkMarks")
            }
            MenuListRow(label = tr("Döndür"), action = "rotateScreen")
            MenuListRow(
                label = tr("Durum çubuğu"),
                action = "tog:r.status",
                trailing = tr(if (state.b("r.status")) "Açık" else "Kapalı"),
            )
            // A phone's foot line leaves the clock and the battery out until they are asked for.
            if (phoneReader() && !LocalWindowLayout.current.usesSideBar) {
                MenuListRow(
                    label = stringResource(Res.string.reader_status_clock),
                    action = "tog:r.statusClock",
                    trailing = tr(if (state.b("r.statusClock")) "Açık" else "Kapalı"),
                    modifier = Modifier.testTag("reader-status-clock"),
                )
            }
            MenuListRow(label = tr("Dokunma bölgeleri"), action = "go:zones")
            MenuListRow(
                label = stringResource(Res.string.reader_quick_title),
                action = "go:qbset",
                trailing = "${tr(if (state.b("r.quick")) "Açık" else "Kapalı")} ›",
            )
            MenuListRow(label = tr("Tüm ayarlar"), action = "go:settings", lastRow = true)
        }
        else -> {
            if (open.size > 1) {
                MenuListRow(label = stringResource(Res.string.reader_frame_open_books), action = "set:r.more:books", trailing = "${open.size} ›")
            }
            MenuListRow(label = stringResource(Res.string.reader_export), action = "set:r.more:export")
            if (state.b("r.ttsSupported") && state.b("r.prep.offered")) {
                val making = state.b("r.prep.running")
                val minutes = state.i("r.prep.minutes")
                MenuListRow(
                    label = stringResource(if (making) Res.string.tools_prepare_stop else Res.string.tools_prepare_chapter), action = "ttsPrepare",
                    trailing = when {
                        !making -> "›"
                        minutes > 0 -> "${percent(state.i("r.prep.percent"))} · ${stringResource(Res.string.tools_prepare_left, minutes)}"
                        else -> percent(state.i("r.prep.percent"))
                    },
                )
            }
            if (book.f == "PDF") {
                MenuListRow(label = stringResource(Res.string.tools_pdf_text_view), action = "pdfText")
                MenuListRow(label = stringResource(Res.string.tools_pdf_ocr), action = "pdfOcr")
            }
            MenuListRow(label = tr("Ayarlar"), action = "set:r.more:settings")
            MenuListRow(label = stringResource(Res.string.reader_frame_close_book), action = "tabclose:${book.id}", trailing = "✕", lastRow = true)
        }
    }
}

private fun hasFrontLight(state: UiState) = state.i("r.light.cold.max") > 0 || state.i("r.light.warm.max") > 0

/** The screen's settings as the sample reader shows them. */
@Composable
private fun DisplayPanel(state: UiState) {
    Option(stringResource(Res.string.reader_night_mode), Modifier.fillMaxWidth()) {
        Toggle("r.night", state.isNightMode(), label = stringResource(Res.string.reader_night_mode))
    }
    DisplayControls(state)
}

/**
 * How the book looks, for every kind of book: first the type, then the page, and under a heading of
 * its own what belongs to the screen. A sub-page stands alone while it is open.
 */
@Composable
private fun LookPage(state: UiState, book: DemoBook, flow: Boolean) {
    val fixed = book.fixed
    when (state.s("r.more")) {
        "light" -> {
            SubListBackRow(stringResource(Res.string.reader_menu_light))
            DisplayControls(state)
            return
        }
        "refresh" -> {
            SubListBackRow(stringResource(Res.string.reader_menu_refresh))
            RefreshControls(state)
            return
        }
        // A phone's menu has its own page for these, drawn with the rest of a fixed book's look.
        "pdfTone" -> if (fixed && !phoneMenuForm()) {
            SubListBackRow(stringResource(Res.string.reader_image_adjustments))
            ReaderControl(state, "r.pdf.enh", "Koyu güçlendirme", 0.0, 100.0, 5.0, "%")
            ReaderControl(state, "r.pdf.bleach", "Açık renk ağartma", 0.0, 100.0, 5.0, "%")
            ReaderControl(state, "r.pdf.sharpen", stringResource(Res.string.reader_pdf_sharpen), 0.0, 100.0, 5.0, "%")
            ReaderControl(state, "r.pdf.watermark", stringResource(Res.string.reader_pdf_watermark_fade), 0.0, 100.0, 5.0, "%")
            return
        }
    }
    val whole = if (flow && !fixed) LookFlow(state) else LookFixed(state, isPdf = book.f == "PDF")
    if (whole) ScreenSection(state)
}

/** What belongs to the screen and not to the book, each row only where the device has it. */
@Composable
internal fun ScreenSection(state: UiState) {
    val epd = state.b("r.epd")
    val light = hasFrontLight(state)
    // A phone has the time its screen goes dark among the settings of reading, not in the book's look.
    val sleep = readerSleepTimer && !phoneReader()
    if (!epd && !light && !sleep) return
    Text(
        stringResource(Res.string.reader_display),
        Modifier.fillMaxWidth().padding(top = 6.dp).testTag("reader-look-screen"),
        color = InkSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold,
    )
    if (epd) {
        LabeledSegment(
            state, stringResource(Res.string.reader_frame_refresh), "r.rf.mode",
            "regal" to stringResource(Res.string.reader_frame_refresh_clear),
            "normal" to stringResource(Res.string.reader_frame_refresh_balanced),
            "fast" to stringResource(Res.string.reader_frame_refresh_fast),
        )
        MenuListRow(stringResource(Res.string.reader_refresh_every), "set:r.more:refresh")
    }
    if (light) MenuListRow(stringResource(Res.string.reader_menu_light), "set:r.more:light", lastRow = !sleep)
    if (sleep) SleepControls(state)
}

@Composable
internal fun DisplayControls(state: UiState) {
    if (!hasFrontLight(state)) return
    FrontLightSlider(state, "cold", stringResource(Res.string.reader_front_light))
    FrontLightSlider(state, "warm", stringResource(
        if (state.b("r.light.temperature")) Res.string.reader_front_light_temperature
        else Res.string.reader_front_light_warm,
    ))
}

/** At bedtime, from the book itself: how long the reader may be left untouched before the screen sleeps. */
@Composable
private fun SleepControls(state: UiState) {
    LabeledSegment(
        state, tr("Uyku zamanlayıcısı"), "opt.sleep",
        *screenSleepMinutes.map { "$it" to tr(if (it == 0) "Kapalı" else "$it dk") }.toTypedArray(),
    )
    // The time is the limit of keeping the screen on: with that off it does nothing, and the row says so.
    Caption(tr(if (state.b("opt.awake", true)) "Bu süre boyunca dokunulmazsa ışık söner ve cihaz uykuya bırakılır"
        else "“Okurken ekranı açık tut” kapalıyken bu süre işlemez; ekran cihazın kendi süresinde kapanır"))
}

/** How the panel redraws: the update mode, and how many page turns pass between full refreshes. */
@Composable
internal fun RefreshControls(state: UiState) {
    LabeledSegment(
        state, tr("Yenileme modu"), "r.rf.mode",
        "regal" to stringResource(Res.string.reader_frame_refresh_clear),
        "normal" to stringResource(Res.string.reader_frame_refresh_balanced),
        "fast" to stringResource(Res.string.reader_frame_refresh_fast),
    )
    LabeledSegment(
        state,
        stringResource(Res.string.reader_refresh_every),
        "r.rf.every",
        "1" to "1", "3" to "3", "5" to "5", "10" to "10", "30" to "30", "50" to "50",
        "0" to stringResource(Res.string.reader_refresh_never),
    )
    Caption(stringResource(Res.string.reader_refresh_every_hint))
    T(stringResource(Res.string.reader_full_refresh), "boox:refresh", icon = "refresh")
}

/**
 * What stands beside the book, chosen on one row, and how the two pages are arranged: side by side
 * or one above the other, which of them comes first, and the way to close the page beside the book.
 * The divider between the pages is dragged to make one larger; let go at an edge, it closes too.
 */
@Composable
internal fun SplitControls(state: UiState, book: DemoBook) {
    val kind = state.sideKind()
    val dispatch = LocalDispatch.current
    // The choice already in force is not asked for again: taking it twice would close it.
    val stackOnly = pagesStackOnly()
    val choose: (String) -> Unit = { action ->
        if (action == FACING_ON) {
            // Whatever stands beside the book makes way for its own second page.
            if (kind.isNotEmpty()) dispatch(sideCloseAction(state))
            dispatch("set:r.pdf.spread:true")
        } else if (action.isNotEmpty()) dispatch(action)
        // One above the other, the menu covers the page the books are listed on: it makes way for the list.
        if (action == "compare:choose" && stackOnly) dispatch("set:r.menu:false")
    }
    fun pick(wanted: String, action: String) = if (kind == wanted || (wanted == "other" && kind == "doc" && !state.sideSameBook())) "" else action
    // A book whose text is laid out for the page shows its second page as the second column of
    // the same layout: the two are one setting, here and in the look page.
    // A book of fixed pages lying across shows its two pages as one spread, kept with the book in
    // "r.pdf.spread": the value the old "facing pages in landscape" setting saved, so a book set that
    // way opens as it always did. This choice is the one place that turns it on and off. Upright, or
    // where the page is not shown whole, the second page stands beside the first as a side page does.
    val canFace = state.catalog != null && book.fixed && state.b("r.landscape") && state.s("r.pdf.layout", "page") == "page" &&
        state.s("r.pdf.zoom") == "fit" && state.i("r.pdf.grid", 1) == 1
    val facing = kind.isEmpty() && canFace && state.b("r.pdf.spread")
    val twoPagesFit = flowTwoPagesFit(LocalWindowLayout.current)
    val spread = (state.flowSpread(book) && twoPagesFit) || facing
    val same = (kind == "doc" && state.sideSameBook()) || spread
    val other = kind == "other" || (kind == "doc" && !state.sideSameBook())
    CompositionLocalProvider(LocalDispatch provides choose) {
        LabeledChoices(stringResource(Res.string.reader_side_beside)) { modifier ->
            Segment(buildList {
                add(Choice(stringResource(Res.string.reader_menu_notebook), pick("text", "split:text"), kind == "text"))
                // Two columns want a window wide enough for two pages, lying or upright; a narrow one cannot show them.
                if (book.fixed || (state.flowTakesSpread() && twoPagesFit)) {
                    add(Choice(stringResource(Res.string.reader_side_same),
                        if (same) "" else if (canFace) FACING_ON else "compare:same", same))
                }
                // With a book already beside, the same choice opens the list again to put another in its place.
                add(Choice(stringResource(Res.string.reader_side_other), if (kind == "other") "" else "compare:choose", other))
                add(Choice(stringResource(Res.string.reader_side_translation), pick("translate", "split:translate"), kind == "translate"))
            }, modifier.testTag("reader-side-choices"))
        }
    }
    // On an upright phone the pages can only stand one above the other, so the question is not put;
    // nor for the two pages of one book lying across, which are always side by side.
    if (!pagesStackOnly() && !facing && !(state.sideAcross() && state.b("r.landscape"))) {
        LabeledSegment(state, stringResource(Res.string.reader_side_direction), "r.splitStyle",
            "h" to stringResource(Res.string.reader_split_side_by_side), "v" to stringResource(Res.string.reader_split_stacked))
    }
    if (spread) {
        MenuListRow(label = stringResource(Res.string.reader_side_close),
            action = if (facing) "set:r.pdf.spread:false" else "compare:close", trailing = "✕",
            lastRow = true, modifier = Modifier.testTag("reader-side-close"))
        return
    }
    if (kind.isEmpty()) return
    Column {
        // Two pages that turn together keep the order they are read in.
        if (!state.sideAcross()) {
            MenuListRow(label = stringResource(Res.string.reader_side_swap), action = "tog:r.splitSwap", trailing = "⇄",
                modifier = Modifier.testTag("reader-side-swap"))
        }
        if (kind == "doc" && state.sideSameBook() && state.sideHasPages()) {
            // Two pages of one book turn as one; turned apart, each keeps its own place.
            MenuListRow(label = stringResource(Res.string.reader_side_together), action = "compareLink",
                trailing = tr(if (state.b("r.compare.linked")) "Açık" else "Kapalı"), modifier = Modifier.testTag("reader-side-together"))
        }
        if (kind == "doc" && state.sideHasPages()) {
            val marked = state.i("r.compare.page", 1) in state.ints("r.compare.bookmarks")
            MenuListRow(label = stringResource(Res.string.reader_side_bookmark), action = "compareBookmark",
                trailing = tr(if (marked) "Açık" else "Kapalı"))
        }
        MenuListRow(label = stringResource(Res.string.reader_side_close), action = sideCloseAction(state), trailing = "✕",
            lastRow = true, modifier = Modifier.testTag("reader-side-close"))
    }
}

/** Asks for the two facing pages of a book of fixed pages; not an action of the reader's own. */
private const val FACING_ON = "facing:on"

private const val FRONT_LIGHT_DRAG_INTERVAL_MS = 200L
private const val RAIL_FOLLOW_DELAY_MS = 350L
private const val RAIL_MAX_CHAPTER_TICKS = 40

@Composable
private fun FrontLightSlider(state: UiState, channel: String, label: String) {
    val max = state.i("r.light.$channel.max")
    if (max <= 0) return
    val value = state.i("r.light.$channel.step").coerceIn(0, max)
    val dispatch = LocalDispatch.current
    var pending by remember(channel) { mutableStateOf<Double?>(null) }
    val shown = pending ?: value.toDouble()
    // The light follows the thumb while it is dragged, a few steps a second so the panel is not
    // flooded with changes; the release below settles the final step.
    LaunchedEffect(channel) {
        snapshotFlow { pending?.roundToInt() }.filterNotNull().distinctUntilChanged().collect { step ->
            dispatch("boox:setLight:$channel:$step")
            delay(FRONT_LIGHT_DRAG_INTERVAL_MS)
        }
    }
    // Laid out like the page-tone controls above it: label, step down, slider, value, step up.
    MirroredRow(Modifier.fillMaxWidth().height(52.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Strong(label, Modifier.width(128.dp))
        T("−", "boox:setLight:$channel:${(value - 1).coerceAtLeast(0)}", Modifier.width(52.dp), horizontalPadding = 0.dp,
            disabled = value <= 0)
        BlackSlider(shown, 0.0, max.toDouble(), 1.0, label, Modifier.weight(1f),
            onValueChange = { pending = it },
            onValueCommit = {
                pending = null
                if (it != null) dispatch("boox:setLight:$channel:${it.toInt()}")
            })
        Box(Modifier.width(76.dp).height(48.dp).then(if (tabletLayout()) Modifier.plane() else Modifier.border(1.dp, Ink)), contentAlignment = Alignment.Center) {
            Text(percent((shown * 100 / max).roundToInt()), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        T("+", "boox:setLight:$channel:${(value + 1).coerceAtMost(max)}", Modifier.width(52.dp), horizontalPadding = 0.dp,
            disabled = value >= max)
    }
}

/** The chapters of the book beside this one, when the menu was opened on it; a touch turns that page to one. */
@Composable
private fun ColumnScope.SideContents(state: UiState) {
    val chapters = state.list("r.compare.chapters").mapNotNull { entry ->
        (entry as? Map<*, *>)?.let { (it["title"] as? String).orEmpty() to ((it["page"] as? Number)?.toInt() ?: 0) }
    }.filter { it.second > 0 }
    if (chapters.isEmpty()) {
        Text(stringResource(Res.string.reader_side_no_contents), color = Ink, fontSize = 15.sp, lineHeight = 21.sp)
        return
    }
    val current = state.i("r.compare.page", 1)
    val here = chapters.indexOfLast { it.second <= current }
    androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("side-contents")) {
        items(chapters.size) { index ->
            val (title, page) = chapters[index]
            MenuListRow(label = title.ifBlank { "$page" }, action = "compareJump:$page",
                trailing = if (index == here) "● $page" else "$page", lastRow = index == chapters.lastIndex)
        }
    }
}

/**
 * Where the reader is on the page beside the book, when the menu was opened there: that page's
 * name and place on one line, and its own slider under it. Nothing here moves the book.
 */
@Composable
private fun SideReadingControls(state: UiState) {
    val dispatch = LocalDispatch.current
    val page = state.i("r.compare.page", 1)
    val count = state.i("r.compare.total").coerceAtLeast(1)
    var preview by remember(page) { mutableStateOf<Double?>(null) }
    var typing by remember(state.s("r.compare.title")) { mutableStateOf(false) }
    val shown = (preview ?: page.toDouble()).roundToInt().coerceIn(1, count)
    val typeHint = stringResource(Res.string.reader_frame_type_page)
    MirroredRow(Modifier.fillMaxWidth().heightIn(min = 44.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (typing) {
            InlinePageBox(page = page, maxPage = count, epub = false, label = tr("Sayfa"),
                go = { dispatch("compareJump:$it") }, onDone = { typing = false })
        } else {
            Row(
                Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .testTag("reader-position")
                    .semantics(mergeDescendants = true) { stateDescription = typeHint }
                    .clickable(role = Role.Button, interactionSource = null, indication = eInkPress()) { typing = true },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${state.s("r.compare.title")} · ", Modifier.weight(1f, fill = false), color = Ink, fontSize = 16.sp,
                    fontWeight = FontWeight.Bold, fontFamily = TitleFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$shown / $count", Modifier.eInkPlace(), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = TitleFont,
                    maxLines = 1, softWrap = false)
            }
        }
    }
    LaunchedEffect(preview) {
        val target = preview ?: return@LaunchedEffect
        delay(RAIL_FOLLOW_DELAY_MS)
        dispatch("compareJump:${target.roundToInt()}")
    }
    MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) {
            ChapterProgressRail(
                value = preview ?: page.toDouble(),
                min = 1.0,
                max = count.toDouble(),
                ticks = listOf(1.0, count.toDouble()).distinct(),
                reversed = state.rightToLeft,
                onValueChange = { preview = it },
                onValueCommit = { next ->
                    preview = null
                    if (next != null) dispatch("compareJump:${next.roundToInt()}")
                },
            )
        }
        val previous = state.i("r.compare.previous")
        if (previous > 0 && previous != page) T(stringResource(Res.string.reader_trail_back), "compareReturn", horizontalPadding = 12.dp)
    }
}

@Composable
private fun ReadingControls(state: UiState, book: DemoBook, flow: Boolean) {
    if (state.menuOnSide()) {
        SideReadingControls(state)
        return
    }
    val live = state.catalog != null
    val epub = live && state.b("r.epub")
    val page = state.screenPage
    val count = state.screenPages.coerceAtLeast(1)
    val progress = if (epub) state.i("r.progress") else (page * 100f / count).roundToInt()
    val dispatch = LocalDispatch.current
    val position = if (epub) progress.toDouble() else page.toDouble()
    var preview by remember(position) { mutableStateOf<Double?>(null) }

    if (live) {
        val chapters = state.document.chapters
        val shownValue = (preview ?: position).roundToInt()
        val shownPage = if (epub) page else shownValue.coerceIn(1, count)
        val shownProgress = if (epub) shownValue.coerceIn(0, 100) else (shownPage * 100f / count).roundToInt()
        val chTicks = buildList {
            add(if (epub) 0.0 else 1.0)
            // A book of very many short chapters would rule the rail from end to end; its marks then say nothing.
            if (chapters.size <= RAIL_MAX_CHAPTER_TICKS) chapters.forEach { ch ->
                add(if (epub) (state.shownPageOf(ch.page) - 1) * 100.0 / state.shownPages.coerceAtLeast(1) else ch.page.toDouble())
            }
            add(if (epub) 100.0 else count.toDouble())
        }.distinct()
        // Under the thumb while it is dragged, so the line says where the reader is heading.
        val heading = if (epub && preview != null) (shownProgress * count / 100f).roundToInt().coerceIn(1, count) else shownPage
        // One line says where the reader is: the chapter and the page of the book. A phone has room
        // for the chapter's number only.
        val chapter = chapterHeading(chapters, if (epub && preview == null) state.i("r.page") else if (epub) state.pageAtShown(
            (shownProgress * state.shownPages / 100f).roundToInt().coerceIn(1, state.shownPages.coerceAtLeast(1))) else heading)
        val numbered = chapter?.let { stringResource(Res.string.reader_chapter_number, it.number) }.orEmpty()
        val chapterText = when {
            chapter == null -> ""
            // A chapter called no more than its number was named twice over.
            LocalWindowLayout.current.isPhoneWidth || chapter.title.isEmpty() || chapter.title == numbered -> numbered
            else -> stringResource(Res.string.reader_chapter, chapter.number, chapter.title)
        }
        val place = "$heading / $count"
        var typing by remember(state.i("r.book")) { mutableStateOf(false) }
        val typeHint = stringResource(Res.string.reader_frame_type_page)
        val named: @Composable androidx.compose.foundation.layout.RowScope.(Modifier) -> Unit = { room ->
            if (typing) {
                InlinePageBox(page = shownPage, maxPage = count, epub = epub,
                    label = if (epub) stringResource(Res.string.reader_epub_position) else tr("Sayfa"), onDone = { typing = false })
            } else {
                // The line is also the way to a page by its number: a touch turns it into a box to type in.
                Row(
                    room
                        .heightIn(min = 44.dp)
                        .testTag("reader-position")
                        .semantics(mergeDescendants = true) { stateDescription = typeHint }
                        .clickable(role = Role.Button, interactionSource = null, indication = eInkPress()) { typing = true },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (chapterText.isNotEmpty()) Text("$chapterText · ", Modifier.weight(1f, fill = false), color = Ink, fontSize = 16.sp,
                        fontWeight = FontWeight.Bold, fontFamily = TitleFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(place, Modifier.eInkPlace(), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = TitleFont, maxLines = 1,
                        softWrap = false)
                }
            }
        }
        // The page follows the thumb once it rests for a moment, so the reader sees where they
        // are heading without the page being redrawn for every step of the drag.
        LaunchedEffect(preview) {
            val target = preview ?: return@LaunchedEffect
            delay(RAIL_FOLLOW_DELAY_MS)
            dispatch(if (epub) "epubSeek:${target.roundToInt()}" else "set:r.page:${target.roundToInt()}")
        }
        // Beside the bar of a wide, low window the name and the rail share one line: the page keeps the rest.
        val oneLine = LocalWindowLayout.current.usesSideBar
        if (!oneLine) MirroredRow(Modifier.fillMaxWidth().heightIn(min = 44.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            named(Modifier.weight(1f))
        }
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (oneLine) 16.dp else 8.dp)) {
            if (oneLine) named(Modifier.widthIn(max = 260.dp))
            Box(Modifier.weight(1f)) {
                ChapterProgressRail(
                    value = preview ?: position,
                    min = if (epub) 0.0 else 1.0,
                    max = if (epub) 100.0 else count.toDouble(),
                    ticks = chTicks,
                    // A right-to-left book begins at the right end of the rail.
                    reversed = state.rightToLeft,
                    onValueChange = { preview = it },
                    onValueCommit = { next ->
                        preview = null
                        if (next != null) {
                            dispatch(if (epub) "epubSeek:${next.roundToInt()}" else "set:r.page:${next.roundToInt()}")
                        }
                    },
                )
            }
            // The way back from a jump, and forward again, stands beside the rail only once there is one.
            if (state.b("r.canReturn")) T(stringResource(Res.string.reader_trail_back), "backpos", horizontalPadding = 12.dp)
            if (state.b("r.canForward")) T(stringResource(Res.string.reader_trail_forward), "forwardpos", horizontalPadding = 12.dp)
        }
        return
    }

    MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        B("prevch", "Önceki bölüm", "ch:-1", io = true)
        BlackSlider(preview ?: position, 1.0, count.toDouble(), 1.0,
            "İlerleme", Modifier.weight(1f),
            ticks = state.document.chapters.map { it.page.toDouble() },
            onValueChange = { preview = it },
            onValueCommit = { new ->
                preview = null
                if (new != null) dispatch("set:r.page:${new.roundToInt()}")
            })
        B("nextch", "Sonraki bölüm", "ch:1", io = true)
    }
    val recent = state.recent.filter { it.id != book.id }.take(3)
    if (recent.isNotEmpty()) MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Strong("Son okunanlar")
        recent.forEach { b ->
            T("${b.t} · ${percent(b.p)}", "open:${b.id}", Modifier.weight(1f))
        }
    }
    MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Strong("Sayfaya git")
        PageNumber(page, count)
        Text("/ $count · ${percent(progress)}", Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        T(stringResource(Res.string.reader_return_position, state.i("r.prev")), "backpos")
    }
    MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (flow) {
            B("fminus", "Yazı küçült", "step:r.f.size:-1:12:36", Modifier.weight(1f), io = true)
            B("fplus", "Yazı büyüt", "step:r.f.size:1:12:36", Modifier.weight(1f), io = true, sub = "${state.i("r.f.size")} pt")
        } else {
            B("zout", "Uzaklaştır", "step:r.pdf.manual:-10:50:400", Modifier.weight(1f), io = true)
            B("zin", "Yakınlaştır", "step:r.pdf.manual:10:50:400", Modifier.weight(1f), io = true, sub = percent((state.zoom() * 100).roundToInt()))
        }
        B("dim", "Işık azalt", "step:r.light:-10:0:100", Modifier.weight(1f), io = true)
        B("light", "Işık artır", "step:r.light:10:0:100", Modifier.weight(1f), io = true, sub = percent(state.i("r.light")))
        B("bookmark", "Yer imi", "bm", Modifier.weight(1f), io = true, selected = state.bookmarksHere.isNotEmpty())
        B("search", "Kitapta ara", "find", Modifier.weight(1f), io = true)
    }
}

@Composable
internal fun ChapterProgressRail(
    value: Double,
    min: Double,
    max: Double,
    ticks: List<Double>,
    reversed: Boolean = false,
    onValueChange: (Double) -> Unit,
    onValueCommit: (Double?) -> Unit,
    /** What the line and its marks are drawn in: the menu's ink, which a phone's menu takes from a night page. */
    ink: Color = Ink,
    /** The reader's own marks, drawn over the line where they stand in the book. A touch on one is [onMark]'s; a drag is the line's as ever. */
    marks: List<RailMark> = emptyList(),
    onMark: (RailMark) -> Unit = {},
    /** A phone's own form: a thick grey rail filled in the book's colour up to a ringed thumb, with no chapter ticks on it. */
    plain: Boolean = false,
) {
    val thumb = if (plain) 12.dp else 8.5.dp
    val update by rememberUpdatedState(onValueChange)
    val commit by rememberUpdatedState(onValueCommit)
    val markTouched by rememberUpdatedState(onMark)
    val description = tr("İlerleme")
    val span = (max - min).coerceAtLeast(1.0)
    val clamped = value.coerceIn(min, max)
    val fraction = ((clamped - min) / span).toFloat().coerceIn(0f, 1f)
    // On a phone and a tablet the part that is read is drawn over the line in the book's colour.
    val readColor = Accent
    // A tablet's line is grey under a thumb ringed in the book's colour, as its other sliders are.
    val tablet = !plain && tabletLayout()
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = clamped.toFloat(),
                    range = min.toFloat()..max.toFloat(),
                    steps = (span.roundToInt() - 1).coerceAtLeast(0),
                )
                setProgress { target ->
                    if (target.isFinite()) {
                        commit(target.toDouble().coerceIn(min, max))
                        true
                    } else false
                }
            }
            .pointerInput(min, max, reversed, marks, plain) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val inset = thumb.toPx()
                    val travel = (size.width - 2 * inset).coerceAtLeast(1f)
                    fun placeAt(x: Float): Double {
                        val across = ((x - inset) / travel).coerceIn(0f, 1f)
                        val p = if (reversed) 1f - across else across
                        return min + p * span
                    }
                    fun valueAt(x: Float): Double = placeAt(x).roundToInt().toDouble().coerceIn(min, max)
                    // A finger that comes down on a mark and leaves without moving means the mark, not the line.
                    val mark = nearestRailMark(marks, placeAt(down.position.x), span * RAIL_MARK_REACH.toPx() / travel)
                    var dragged = mark == null
                    var next = valueAt(down.position.x)
                    var finished = false
                    down.consume()
                    if (dragged) update(next)
                    try {
                        while (true) {
                            val pointer = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (pointer.isConsumed) break
                            if (!dragged && kotlin.math.abs(pointer.position.x - down.position.x) > viewConfiguration.touchSlop) dragged = true
                            next = valueAt(pointer.position.x)
                            pointer.consume()
                            if (!pointer.pressed) {
                                finished = true
                                break
                            }
                            if (dragged) update(next)
                        }
                    } finally {
                        if (mark != null && !dragged) {
                            commit(null)
                            if (finished) markTouched(mark)
                        } else commit(next.takeIf { finished })
                    }
                }
            },
    ) {
        val radius = thumb.toPx()
        val travel = (size.width - 2 * radius).coerceAtLeast(0f)
        val y = size.height / 2f
        val lineStroke = if (plain || tablet) 6.dp.toPx() else 1.5.dp.toPx()
        val tickWidth = if (tablet) 2.dp.toPx() else 1.5.dp.toPx()
        val tickHeight = if (tablet) 16.dp.toPx() else 11.dp.toPx()
        fun across(f: Float) = radius + (if (reversed) 1f - f else f) * travel
        // The plain rail is grey under a white page's menu, and a faint ink under a night page's.
        drawRect(if (plain) ink.copy(alpha = if (castsShadow) 0.16f else 0.34f) else if (tablet && tabletNight) NightRail else if (tablet && castsShadow) ink.copy(alpha = 0.16f) else if (tablet) SliderLine else ink, Offset(radius, y - lineStroke / 2f), Size(travel, lineStroke))
        if (readColor != null) {
            val thick = if (plain || tablet) 6.dp.toPx() else 4.dp.toPx()
            val read = travel * fraction
            drawRect(readColor, Offset(if (reversed) radius + travel - read else radius, y - thick / 2f), Size(read, thick))
        }
        if (!plain) ticks.forEach { tick ->
            val x = across(((tick - min) / span).coerceIn(0.0, 1.0).toFloat())
            drawRect(if (tablet && tabletNight) NightRailTick else if (tablet) InkSecondary else ink, Offset(x - tickWidth / 2f, y - tickHeight / 2f), Size(tickWidth, tickHeight))
        }
        if (marks.isNotEmpty()) {
            // Over the line, clear of the chapters' ticks: a bar for a highlight, a dot for a note, a ribbon for a bookmark.
            val top = y - (if (tablet) 18.5.dp else 16.dp).toPx()
            marks.forEach { mark ->
                val x = across(((mark.at - min) / span).coerceIn(0.0, 1.0).toFloat())
                // On a phone and a tablet the marks are the drawn ones: a yellow dot for a highlight, an open square for a note, a diamond for a bookmark.
                if (readColor != null) {
                    val middle = Offset(x, top + 4.5.dp.toPx())
                    val half = 4.dp.toPx()
                    when (mark.kind) {
                        RailMarkKind.Highlight -> {
                            drawCircle(RailHighlight, half, middle)
                            drawCircle(ink, half, middle, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                        }
                        RailMarkKind.Note -> {
                            drawRect(Paper, Offset(middle.x - half, middle.y - half), Size(half * 2, half * 2))
                            drawRect(ink, Offset(middle.x - half, middle.y - half), Size(half * 2, half * 2), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
                        }
                        RailMarkKind.Bookmark -> drawPath(androidx.compose.ui.graphics.Path().apply {
                            moveTo(middle.x, middle.y - half * 1.2f); lineTo(middle.x + half * 1.2f, middle.y); lineTo(middle.x, middle.y + half * 1.2f); lineTo(middle.x - half * 1.2f, middle.y); close()
                        }, ink)
                    }
                    return@forEach
                }
                when (mark.kind) {
                    RailMarkKind.Highlight -> drawRect(readColor ?: ink, Offset(x - 3.dp.toPx(), top + 2.dp.toPx()), Size(6.dp.toPx(), 4.dp.toPx()))
                    RailMarkKind.Note -> drawCircle(ink, 3.dp.toPx(), Offset(x, top + 4.dp.toPx()))
                    RailMarkKind.Bookmark -> {
                        val half = 3.dp.toPx()
                        val ribbon = androidx.compose.ui.graphics.Path().apply {
                            moveTo(x - half, top)
                            lineTo(x + half, top)
                            lineTo(x + half, top + 9.dp.toPx())
                            lineTo(x, top + 6.dp.toPx())
                            lineTo(x - half, top + 9.dp.toPx())
                            close()
                        }
                        drawPath(ribbon, ink)
                    }
                }
            }
        }
        if (plain) {
            val centre = Offset(across(fraction), y)
            if (castsShadow) drawCircle(Color(0x2615171C), radius + 2.dp.toPx(), Offset(centre.x, centre.y + 2.dp.toPx()))
            // Where the ring is ink on a night page, a white middle would leave no ring.
            drawCircle(if (currentLook.dark && !castsShadow) Paper else Color.White, radius, centre)
            drawCircle(readColor ?: ink, radius - 3.25.dp.toPx(), centre, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 6.5.dp.toPx()))
        } else if (tablet) drawSliderThumb(Offset(across(fraction), y), RailThumbReach.toPx(), readColor ?: ink, RailThumbRing)
        else drawSliderThumb(Offset(across(fraction), y), radius)
    }
}

/** The page rail and the chapters' ticks on it on a tablet under a night page: the rail is light there, and the ticks dark on it. */
private val NightRail = Color(0xFFDADCE1)
private val NightRailTick = Color(0xFF575B65)

/** The radius given for the thumb of a tablet's page rail, whose ring reaches one further: 24 across, larger than on the other sliders. */
private val RailThumbReach = 11.dp

/** How thick the ring of that thumb is. */
private val RailThumbRing = 5.65.dp

/** The colour of a highlight's mark on the book's line. */
internal val RailHighlight: Color get() = Color(0xFFE2B11B).onThisScreen()

/** How far to either side of a mark on the book's line a touch still means the mark. */
private val RAIL_MARK_REACH = 12.dp

/** The box a page number is typed in. It takes the keyboard as it appears and gives way again once it is left. */
@Composable
internal fun RowScope.InlinePageBox(
    page: Int, maxPage: Int, epub: Boolean, label: String,
    /** Where the number goes, when it is not the book's own page. */
    go: ((Int) -> Unit)? = null,
    onDone: () -> Unit,
) {
    val dispatch = LocalDispatch.current
    val focus = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    // The number is selected whole, so the first key typed replaces it.
    var text by remember { mutableStateOf(TextFieldValue(page.toString(), TextRange(0, page.toString().length))) }
    LaunchedEffect(Unit) { requester.requestFocus() }
    val submit = {
        // The page the reader is already on is no jump: nothing moves, and there is no way back to offer.
        text.text.toIntOrNull()?.coerceIn(1, maxPage)?.takeIf { it != page }?.let { target ->
            if (go != null) go(target) else dispatch(typedPageAction(target, flowing = epub))
        }
        focus.clearFocus()
        onDone()
    }
    BasicTextField(
        value = text,
        onValueChange = { next ->
            val filtered = next.text.filter(Char::isDigit).take(maxPage.toString().length.coerceAtLeast(4))
            text = next.copy(text = filtered)
        },
        modifier = Modifier
            .width(88.dp)
            .heightIn(min = 48.dp)
            .plane(1.5.dp)
            .focusRequester(requester)
            .onFocusChanged {
                if (it.isFocused) focused = true else if (focused) onDone()
            }
            .testTag("reader-page-box")
            .semantics { contentDescription = label },
        singleLine = true,
        textStyle = TextStyle(color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
        cursorBrush = SolidColor(Ink),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { submit() }),
        decorationBox = { inner ->
            Box(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                inner()
            }
        },
    )
    Text("/ $maxPage", Modifier.weight(1f), color = Ink, fontSize = 15.sp, maxLines = 1)
    // A number pad has no key that says "go", so the line has its own.
    CompositionLocalProvider(LocalDispatch provides { submit() }) {
        T(stringResource(Res.string.reader_goto_go), "submit", primary = true, horizontalPadding = 14.dp, fontSize = 15)
    }
}

internal data class Entry(
    val page: Int, val label: String, val detail: String, val icon: String? = null, val selected: Boolean = false,
    val action: String? = null, val deleteAction: String? = null, val indent: Int = 0,
    val snippet: InkSnippet? = null,
    /** The hand's own lines of the note kept with the mark, drawn small beside its words. */
    val noteSnippet: InkSnippet? = null,
    val annotationId: String? = null, val noteType: String = "", val colorIndex: Int = -1, val chapter: String = "",
    /** Where the note stands in the book's list of chapters, and whether words were written to it: what its list is narrowed by. */
    val chapterIndex: Int = -1, val hasNote: Boolean = false,
    /** For the phone's own rows: the place's bare name, the words written to a mark or first on a bookmark's page, and the page as it is shown. */
    val title: String = "", val note: String = "",
    /** The marked words alone, for a note whose own words stand beside them. */
    val quote: String = "", val pageText: String = "",
    /** Whether the narrowed list shows it, where that is not told by what stands above. */
    val passes: Boolean? = null,
)

/** What the lists of a book's places hold now: the one that is open, and what the notes are narrowed to. */
internal class IndexLists(
    val bookmarks: List<Int>,
    /** The pages written on by hand, and the demo book's notes: only their numbers are shown. */
    val inkPages: Int, val demoNotes: Int,
    val marks: Int,
    val allNotes: List<Entry>, val shownNotes: List<Entry>, val filter: NoteFilter,
    val selectMode: Boolean, val selectableIds: List<String>, val selectedIds: Set<String>,
    /** The rows of the list that is open. */
    val entries: List<Entry>,
)

/**
 * Makes the rows of the list [toc] names, and of the notes whichever list is open, since their
 * number stands on the notes' tab. Every form of the contents is drawn from this one list.
 */
@Composable
internal fun indexLists(
    state: UiState, book: DemoBook, toc: String,
    /** On a phone a quote in a notebook names that notebook where a note stands, and can be chosen with the notes. */
    phone: Boolean = false,
): IndexLists {
    val p = state.i("r.page")
    val chapters = state.document.chapters
    val bookmarks = state.ints("r.bms")
    val live = state.catalog != null
    val allInk = state.value("r.ink") as? Map<*, *> ?: emptyMap<Any, Any>()
    val inkForBook = remember(allInk, book.id) {
        allInk.entries.mapNotNull { (key, contents) ->
            if (!key.toString().startsWith("${book.id}:")) return@mapNotNull null
            val page = key.toString().substringAfter(':').toIntOrNull() ?: return@mapNotNull null
            val strokes = contents as? List<*> ?: return@mapNotNull null
            if (strokes.isEmpty()) null else page to strokes.size
        }.sortedBy { it.first }
    }
    val notes = if (live) emptyList() else bookNotes(book.id, state.s("r.hl"), p)
    val annotations = state.list("r.annotations").filterIsInstance<ReaderResult>()
    val filter = state.noteFilter()
    val notesSelectMode = live && toc == "notes" && state.b("r.notes.select")
    val rawNotesSelectedIds = if (notesSelectMode) state.strings("r.notes.selected").toSet() else emptySet()
    if (live && toc == "notes") {
        val dispatch = LocalDispatch.current
        LaunchedEffect(allInk) { dispatch("inkMarkTexts") }
    }
    val allNoteEntries = if (live) buildList {
        annotations.forEach { item ->
            val style = item.style.ifEmpty { "highlight" }
            val pageStr = stringResource(Res.string.reader_page_short, state.screenPageOf(state.shownPageOf(item, "marks")))
            val detail = listOfNotNull(item.chapter.takeIf { it.isNotBlank() }, pageStr).joinToString(" · ")
            add(Entry(
                page = item.page,
                label = listOf(item.note.trim(), item.text).filter(String::isNotBlank).joinToString(" · "),
                detail = detail,
                icon = "note",
                selected = item.id in rawNotesSelectedIds,
                action = if (notesSelectMode) "notesSelectItem:${item.id}" else "annotationGo:${item.id}",
                deleteAction = if (notesSelectMode) null else "annotationDelete:${item.id}",
                annotationId = item.id,
                noteType = style,
                colorIndex = item.colorIndex,
                chapter = chapterLabel(state, item.page).ifEmpty { item.chapter },
                chapterIndex = state.noteChapter(item.page),
                hasNote = item.note.isNotBlank() || item.ink.isNotEmpty(),
                // The hand's own lines of the note, drawn small beside its words.
                noteSnippet = remember(item.ink) { item.ink.takeIf { it.isNotEmpty() }?.let { inkSnippet(parseInkFieldsList(it)) } },
                note = item.note.trim(),
                quote = if (item.note.isBlank()) "" else item.quote.trim(),
                title = chapterHeading(chapters, item.page)?.title.orEmpty(),
            ))
        }
        // A passage marked line by line is one entry, titled with the words it starts with.
        val markTexts = state.value("r.inkMarkText") as? Map<*, *>
        for ((page, _) in inkForBook) {
            val pageInk = state.pageInk(page)
            inkMarkGroups(pageInk).forEach { group ->
                val index = group.first()
                val kind = pageInk[index].kind
                val label = stringResource(when (kind) {
                    "underline" -> Res.string.reader_underline_pen
                    "strike" -> Res.string.reader_strike_pen
                    else -> Res.string.reader_marker_pen
                })
                val displayPage = inkSheetPage(page)
                val pageLabel = stringResource(Res.string.reader_page_short, state.screenPageOf(state.shownPageOf(displayPage)))
                val words = markTexts?.get("$page:$index")?.toString().orEmpty()
                add(Entry(
                    page = displayPage,
                    label = words.ifEmpty { label },
                    detail = if (words.isEmpty()) pageLabel else "$label · $pageLabel",
                    icon = "highlighter",
                    action = "inkMarkAt:$page:$index",
                    noteType = "ink",
                    chapter = chapterLabel(state, displayPage),
                    chapterIndex = state.noteChapter(displayPage),
                ))
            }
        }
        // A page written on by hand is one entry, shown by a piece of what was written.
        if (book.fixed) for ((page, count) in inkForBook) {
            val pageInk = state.pageInk(page)
            val marked = inkMarkGroups(pageInk).sumOf { it.size }
            if (count <= marked) continue
            val displayPage = inkSheetPage(page)
            add(Entry(
                page = displayPage,
                label = stringResource(Res.string.reader_page_short, displayPage),
                detail = pluralStringResource(Res.plurals.tools_ink_strokes, count - marked, count - marked),
                icon = "pen",
                action = "inkGo:$page",
                snippet = inkSnippet(pageInk),
                noteType = "ink",
                chapter = chapterLabel(state, displayPage),
                chapterIndex = state.noteChapter(displayPage),
            ))
        }
        state.list("r.bookScrapQuotes").forEach { raw ->
            val map = raw as? Map<*, *> ?: return@forEach
            val noteId = map["noteId"]?.toString().orEmpty()
            val noteTitle = map["noteTitle"]?.toString().orEmpty().ifEmpty { "Defter" }
            val scrapPage = (map["scrapPage"] as? Number)?.toInt() ?: 0
            val itemId = map["itemId"]?.toString().orEmpty()
            val quoteText = map["text"]?.toString().orEmpty()
            val bookPage = (map["page"] as? Number)?.toInt() ?: 1
            if (phone && noteId.isNotEmpty() && quoteText.isNotEmpty()) {
                val id = quoteNoteId(noteId, itemId)
                add(Entry(
                    page = bookPage,
                    label = quoteText,
                    detail = stringResource(Res.string.reader_notebook_quote_short),
                    icon = "notes",
                    selected = id in rawNotesSelectedIds,
                    action = if (notesSelectMode) "notesSelectItem:$id" else "scrapToastOpen:$noteId:$scrapPage:$itemId",
                    annotationId = id,
                    noteType = "highlight",
                    chapter = chapterLabel(state, bookPage),
                    chapterIndex = state.noteChapter(bookPage),
                    note = stringResource(Res.string.reader_quote_added, noteTitle),
                    passes = state.quotePasses(filter, map),
                ))
            } else if (noteId.isNotEmpty() && quoteText.isNotEmpty()) {
                add(Entry(
                    page = bookPage,
                    label = quoteText,
                    detail = stringResource(Res.string.reader_notebook_quote, noteTitle, scrapPage + 1),
                    icon = "notes",
                    action = "scrapToastOpen:$noteId:$scrapPage:$itemId",
                    noteType = "highlight",
                    chapter = chapterLabel(state, bookPage),
                    chapterIndex = state.noteChapter(bookPage),
                ))
            }
        }
    }.sortedBy(Entry::page) else emptyList()
    val filteredNoteEntries = if (toc == "notes" && live) allNoteEntries.filter { entry ->
        entry.passes ?: filter.passes(entry.label, entry.detail, entry.noteType, entry.colorIndex, entry.chapterIndex, entry.hasNote)
    } else emptyList()
    val selectableIds = remember(filteredNoteEntries) { filteredNoteEntries.mapNotNull(Entry::annotationId) }
    val notesSelectedIds = remember(rawNotesSelectedIds, selectableIds) {
        val visibleSet = selectableIds.toSet()
        rawNotesSelectedIds.filter { it in visibleSet }.toSet()
    }
    val entries = when (toc) {
        "ink" -> inkForBook.map { (page, count) ->
            // The page's opening words beside its number: what was written says more than how many strokes it took.
            if (live) Entry(inkSheetPage(page), stringResource(Res.string.reader_page_short, state.screenPageOf(state.shownPageOf(inkSheetPage(page)))), pluralStringResource(Res.plurals.tools_ink_strokes, count, count), "pen",
                action = "inkGo:$page", snippet = remember(allInk["${book.id}:$page"]) { inkSnippet(state.pageInk(page)) })
            else Entry(page, chapterLabel(state, page), pluralStringResource(Res.plurals.reader_strokes, count, count, page), "pen")
        }
        // A bookmark is kept by the number shown for its place.
        "bm" -> bookmarks.map { number ->
            val label = stringResource(Res.string.reader_page_short, state.screenPageOf(number))
            val title = chapterHeading(chapters, state.pageAtShown(number))?.title.orEmpty()
            Entry(number, chapterLabel(state, state.pageAtShown(number)).ifEmpty { label },
                label, "bookmark", deleteAction = "bmdel:$number".takeIf { live },
                title = title, note = wordsUnderTitle(state.bookmarkWords(number), title), pageText = label)
        }
        "notes" -> if (!live) notes else filteredNoteEntries
        "find" -> stringArrayResource(Res.array.reader_hits).zip(listOf(28, 31, 77, 158, 259)).map { (hit, page) ->
            Entry(page, hit, stringResource(Res.string.reader_page_short, page))
        }
        else -> {
            // The fuller list when the book has headings under its chapters; a chapter keeps its number there.
            val sections = state.document.sections
            val listed = sections.ifEmpty { chapters }
            val here = listed.indexOfLast { it.page <= p }
            listed.mapIndexed { i, heading ->
                val selected = i == here
                // A flowing book's headings are numbered as its pages are under the text.
                val page = if (live && state.b("r.epub")) state.screenPageOf(state.shownPageOf(heading.page)) else heading.page
                val detail = when {
                    selected -> stringResource(Res.string.reader_you_are_here, page)
                    else -> stringResource(Res.string.reader_page_short, page)
                }
                val label = if (sections.isEmpty() || (heading.level == 0 && chapters.any { it.page == heading.page && it.title == heading.title })) {
                    chapterLabel(state, heading.page)
                } else heading.title
                Entry(heading.page, label, detail, selected = selected, indent = heading.level,
                    title = heading.title, pageText = stringResource(Res.string.reader_page_short, page))
            }
        }
    }
    return IndexLists(
        bookmarks = bookmarks, inkPages = inkForBook.size, demoNotes = notes.size, marks = annotations.size,
        allNotes = allNoteEntries, shownNotes = filteredNoteEntries, filter = filter,
        selectMode = notesSelectMode, selectableIds = selectableIds, selectedIds = notesSelectedIds, entries = entries,
    )
}

/** Which empty-state explanation an index tab shows when no rows match. */
internal enum class IndexEmptyKind { BOOKMARKS, NOTES_FILTERED, NOTES_EMPTY, FIXED_NO_TOC, GENERIC }

internal fun indexEmptyKind(toc: String, fixed: Boolean, hasAnyNotes: Boolean, filterActive: Boolean): IndexEmptyKind = when {
    toc == "bm" -> IndexEmptyKind.BOOKMARKS
    toc == "notes" && (hasAnyNotes || filterActive) -> IndexEmptyKind.NOTES_FILTERED
    toc == "notes" -> IndexEmptyKind.NOTES_EMPTY
    fixed -> IndexEmptyKind.FIXED_NO_TOC
    else -> IndexEmptyKind.GENERIC
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.Contents(state: UiState, book: DemoBook, sheet: Boolean = false) {
    // Handwriting is listed with the notes; a state that still names its old list opens them.
    val toc = state.s("r.toc").let { if (state.catalog != null && it == "ink") "notes" else it }
    if (state.catalog != null && toc == "find") {
        LiveSearch(state)
        return
    }
    val lists = indexLists(state, book, toc)
    val chapters = state.document.chapters
    val bookmarks = lists.bookmarks
    val live = state.catalog != null
    val inkEntries = lists.inkPages
    val notesType = lists.filter.type
    val notesColor = lists.filter.color
    val notesChapter = state.s("r.notes.chapter").ifEmpty { "all" }
    val notesSelectMode = lists.selectMode
    val allNoteEntries = lists.allNotes
    val filteredNoteEntries = lists.shownNotes
    val notesFiltersActive = lists.filter.active
    val selectableIds = lists.selectableIds
    val notesSelectedIds = lists.selectedIds
    val entries = lists.entries
    if (sheet) Unit else if (live) MirroredRow(Modifier.fillMaxWidth().heightIn(min = 44.dp).bottomRule(1.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        // Three lists in one place, each a way to somewhere in the book.
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            // The two short names stand whole on a line each; the long one takes what is left of
            // the row, on as many lines as it needs, so its count is never cut off.
            IndexTab(stringResource(Res.string.reader_frame_chapters), "toc", toc, whole = true)
            IndexTab(stringResource(Res.string.reader_bookmarks, bookmarks.size), "bm", toc, whole = true)
            IndexTab(stringResource(Res.string.reader_frame_notes, allNoteEntries.size), "notes", toc)
        }
        if (state.b("r.searchSupported")) B("search", "Kitapta ara", "set:r.toc:find", io = true)
    } else StateSegment(
        state, "r.toc", "toc" to "İçindekiler", "bm" to stringResource(Res.string.reader_bookmarks, bookmarks.size),
        "notes" to stringResource(Res.string.reader_notes, lists.demoNotes),
        "ink" to stringResource(Res.string.reader_handwriting, lists.inkPages), "find" to "Arama",
        modifier = Modifier.fillMaxWidth(),
    )
    // The row that offers to put back what was just deleted stands where the deleted entry was.
    val removedText = if (live && toc in listOf("notes", "bm")) removedSummary(state) else null
    // Every row is in one list that scrolls to its end: a long contents was once cut at the panel's
    // edge with no way down, its pager below the fold.
    val entryScroll = key(toc) { rememberScrollState() }
    // The list of chapters opens on the one being read, with the one before it still in sight.
    if (live && !sheet && toc !in listOf("bm", "notes", "find")) {
        val here = entries.indexOfFirst { it.selected }
        val row = with(LocalDensity.current) { 50.dp.roundToPx() }
        LaunchedEffect(book.id) { if (here > 1) entryScroll.scrollTo((here - 1) * row) }
    }
    if (live && toc == "notes") {
        val dispatch = LocalDispatch.current
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ReaderField(
                value = state.s("r.notes.q"),
                onChange = { dispatch("set:r.notes.q:$it") },
                label = stringResource(Res.string.reader_notes_search_hint),
                modifier = Modifier.weight(1f),
            )
            if (lists.marks > 0) {
                T(
                    stringResource(if (notesSelectMode) Res.string.reader_notes_bulk_done else Res.string.reader_notes_bulk_select),
                    "notesSelectToggle",
                    selected = notesSelectMode,
                    horizontalPadding = 10.dp,
                    fontSize = 13,
                )
            }
        }
        val countText = if (notesFiltersActive) {
            stringResource(Res.string.reader_notes_filtered_count, filteredNoteEntries.size, allNoteEntries.size)
        } else {
            stringResource(Res.string.reader_notes_count, allNoteEntries.size)
        }
        // On a phone on its side a row of its own for this left the notes none.
        val exports: @Composable () -> Unit = {
            T(stringResource(Res.string.tools_notes_export), "exportNotes", horizontalPadding = 8.dp, fontSize = 12)
            if (book.fixed) T(stringResource(Res.string.reader_pen_marks), "inkMarks", horizontalPadding = 8.dp, fontSize = 12)
            if (book.fixed && inkEntries > 0) T(stringResource(Res.string.tools_ink_pdf_export), "exportInkPdf", horizontalPadding = 8.dp, fontSize = 12)
        }
        if (tabletLayout()) TabletNoteFilters(
            countText, notesType, notesColor, notesChapter, hasChapters = chapters.isNotEmpty(),
            hasColours = state.choosesHighlight(), active = notesFiltersActive,
            extra = exports.takeIf { LocalWindowLayout.current.isShortWindow && !notesSelectMode },
        ) else Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Caption(countText)
            noteKinds.forEach { (key, res) ->
                T(stringResource(res), "set:r.notes.type:$key", selected = notesType == key, horizontalPadding = 8.dp, fontSize = 12)
            }
            if (chapters.isNotEmpty()) {
                val chapterAction = if (notesChapter == "current") "set:r.notes.chapter:all" else "set:r.notes.chapter:current"
                T(
                    stringResource(if (notesChapter == "current") Res.string.reader_notes_filter_chapter_current else Res.string.reader_notes_filter_chapter_all),
                    chapterAction,
                    selected = notesChapter == "current",
                    horizontalPadding = 8.dp,
                    fontSize = 12,
                )
            }
            if (state.choosesHighlight()) {
                noteColours.forEach { (idx, res) ->
                    if (idx >= 0 && highlightsInGrey) {
                        // Without colours the four have no names: each is its own grey, as on the page.
                        val spoken = highlightSpoken(idx, "")
                        Box(
                            Modifier.size(48.dp).semantics { contentDescription = spoken; selected = notesColor == idx }
                                .action("set:r.notes.color:$idx"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier.size(32.dp, 24.dp)
                                    .background(highlightGrey(idx))
                                    .drawBehind { drawGreyHighlightEdge(idx, Ink) }
                                    .border(if (notesColor == idx) 3.dp else 1.dp, Ink),
                            )
                        }
                    } else T(stringResource(res), "set:r.notes.color:$idx", selected = notesColor == idx, horizontalPadding = 8.dp, fontSize = 12)
                }
            }
            if (notesFiltersActive) {
                T(stringResource(Res.string.reader_notes_reset_filters), "notesFilterReset", horizontalPadding = 8.dp, fontSize = 12)
            }
            if (LocalWindowLayout.current.isShortWindow && !notesSelectMode) exports()
        }
        if (notesSelectMode && state.b("r.notes.confirmDelete") && notesSelectedIds.isNotEmpty()) {
            MirroredRow(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(Res.string.reader_notes_delete_confirm, notesSelectedIds.size),
                    Modifier.weight(1f),
                    color = Ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                T(stringResource(Res.string.reader_exit_confirm_cancel), "set:r.notes.confirmDelete:false", horizontalPadding = 10.dp, fontSize = 12)
                T(stringResource(Res.string.reader_notes_delete_selected, notesSelectedIds.size), "annotationDeleteBatch", primary = true, horizontalPadding = 10.dp, fontSize = 12)
            }
        }
    }
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(entryScroll)) {
        if (removedText != null) RemovedRow(removedText, Modifier.fillMaxWidth().height(50.dp).bottomRule(1.dp).padding(horizontal = 10.dp))
        if (entries.isEmpty()) {
            val emptyKind = indexEmptyKind(toc, book.fixed && live && toc != "ink" && toc != "find", allNoteEntries.isNotEmpty(), notesFiltersActive)
            Column(
                Modifier.fillMaxWidth().padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (emptyKind) {
                    IndexEmptyKind.BOOKMARKS -> {
                        Text(stringResource(Res.string.reader_bookmarks_none), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Caption(stringResource(Res.string.reader_bookmarks_none_hint))
                    }
                    IndexEmptyKind.NOTES_FILTERED -> {
                        Text(stringResource(Res.string.reader_notes_none_match), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        T(stringResource(Res.string.reader_notes_reset_filters), "notesFilterReset", primary = true)
                    }
                    IndexEmptyKind.NOTES_EMPTY -> {
                        Text(stringResource(Res.string.reader_notes_none), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Caption(stringResource(Res.string.reader_notes_none_hint))
                    }
                    IndexEmptyKind.FIXED_NO_TOC -> {
                        Caption(stringResource(Res.string.reader_empty_toc_explanation))
                        T(stringResource(Res.string.reader_browse_pages), "pdfPreview:4", icon = "grid", primary = true)
                    }
                    IndexEmptyKind.GENERIC -> Text(tr("Henüz kayıt yok."), fontSize = 17.sp)
                }
            }
        }
        entries.forEach { entry ->
            val action = entry.action ?: when {
                live && toc == "bm" -> "bookmarkGo:${entry.page}"
                live && toc == "ink" -> "inkGo:${entry.page}"
                else -> "jump:${entry.page}"
            }
            if (entry.deleteAction != null) {
                MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    EntryRow(entry.label.take(90), entry.detail, action, entry.icon, modifier = Modifier.weight(1f),
                        handwriting = entry.snippet ?: entry.noteSnippet)
                    B("trash", "Sil", entry.deleteAction, io = true)
                }
            } else {
                EntryRow(entry.label, entry.detail, action, entry.icon, entry.selected, indent = entry.indent,
                    handwriting = entry.snippet ?: entry.noteSnippet)
            }
        }
    }
    if (live && toc == "notes" && !notesSelectMode && LocalWindowLayout.current.isShortWindow) return
    MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when (toc) {
            "toc" -> if (live) {
                T(stringResource(Res.string.tools_book_map), "bookMap")
                if (book.fixed && entries.isNotEmpty()) T(stringResource(Res.string.tools_page_browser), "pdfPreview:4")
            }
            "bm" -> if (live) {
                val bookmarked = state.bookmarksHere.isNotEmpty()
                T(stringResource(if (bookmarked) Res.string.reader_bookmark_remove else Res.string.reader_bookmark_add), "bm", selected = bookmarked)
            }
            "find" -> {
                val dispatch = LocalDispatch.current
                ReaderField(state.s("r.find"), { dispatch("set:r.find:$it") }, "Kitapta ara", Modifier.weight(1f))
            }
            "ink" -> if (live) T(stringResource(Res.string.tools_ink_pdf_export), "exportInkPdf", Modifier.weight(2f, fill = false))
                else T("PNG / PDF olarak dışa aktar", "stub:El yazısı PNG veya PDF olarak kaydedildi")
            "notes" -> if (live) {
                if (notesSelectMode) {
                    if (selectableIds.isNotEmpty()) {
                        T(stringResource(Res.string.reader_notes_select_all), "notesSelectAll:${selectableIds.joinToString(",")}", horizontalPadding = 10.dp, fontSize = 13)
                    }
                    if (notesSelectedIds.isNotEmpty()) {
                        T(stringResource(Res.string.reader_notes_export_selected, notesSelectedIds.size), "exportSelectedNotes", primary = true, horizontalPadding = 10.dp, fontSize = 13)
                        T(stringResource(Res.string.reader_notes_delete_selected, notesSelectedIds.size), "set:r.notes.confirmDelete:true", horizontalPadding = 10.dp, fontSize = 13)
                    }
                } else {
                    T(stringResource(Res.string.tools_notes_export), "exportNotes")
                    if (book.fixed) T(stringResource(Res.string.reader_pen_marks), "inkMarks")
                    if (book.fixed && inkEntries > 0) T(stringResource(Res.string.tools_ink_pdf_export), "exportInkPdf", Modifier.weight(2f, fill = false))
                }
            } else T("Markdown olarak dışa aktar", "stub:Vurgu ve notlar Markdown olarak kaydedildi")
        }
        if (toc != "find") Spacer(Modifier.weight(1f))
        if (sheet) Caption(stringResource(Res.string.reader_total, entries.size))
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.LiveSearch(state: UiState) {
    val dispatch = LocalDispatch.current
    val focus = LocalFocusManager.current
    val query = state.s("r.find")
    val marks = state.s("r.search.scope") == "marks"
    val items = state.list("r.search.results").filterIsInstance<ReaderResult>()
    val pdf = state.catalog != null && state.books.firstOrNull { it.id == state.i("r.book") }?.f == "PDF"
    CompositionLocalProvider(LocalDispatch provides { action ->
        focus.clearFocus()
        dispatch(action)
    }) {
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            T("İçindekiler", "set:r.toc:toc")
            ReaderField(query, { dispatch("set:r.find:$it") }, "Kitapta ara", Modifier.weight(1f), onDone = { dispatch("searchBook") })
            T("Ara", "searchBook", disabled = query.isBlank() && !marks)
        }
        StateSegment(
            "r.search.scope", if (marks) "marks" else "content",
            "content" to stringResource(Res.string.reader_search_content),
            "marks" to stringResource(Res.string.reader_search_marks),
            modifier = Modifier.fillMaxWidth(),
        )
        if (pdf && !marks) T(stringResource(Res.string.tools_pdf_ocr), "pdfOcr")
    }
    if (state.s("r.search.status") == "ready") Strong(stringResource(Res.string.reader_search_count, items.size))
    // As many results as the room left under the controls holds, which the keyboard changes.
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val perPage = ((maxHeight.value - RESULT_PAGER) / RESULT_ROW).toInt().coerceAtLeast(1)
        val pages = ceil(items.size.toDouble() / perPage).toInt()
        val current = state.i("r.tocPage").coerceIn(0, (pages - 1).coerceAtLeast(0))
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                when (state.s("r.search.status")) {
                    "busy" -> Caption(stringResource(Res.string.tools_searching))
                    "empty" -> Caption(stringResource(Res.string.tools_no_results))
                    "error" -> Caption(stringResource(Res.string.tools_search_error))
                    else -> items.drop(current * perPage).take(perPage).forEach { result ->
                        EntryRow(result.text, searchPlaceLabel(state, result, marks),
                            "searchHit:${result.id}", match = state.s("r.search.query"))
                    }
                }
            }
            if (pages > 1) Pager("tpage", current, pages)
        }
    }
}

@Composable
private fun bookNotes(id: Int, hl: String, page: Int): List<Entry> {
    val catalog = stringArrayResource(Res.array.reader_demo_notes)
    val items = listOf(
        Triple(0, 28, "Gri dolgu" to true),
        Triple(0, 104, "Düz çizgi" to false),
        Triple(9, 61, "Çerçeve" to true),
        Triple(24, 12, "Dalgalı çizgi" to false),
        Triple(17, 3, "Düz çizgi" to true),
    ).mapIndexedNotNull { i, (book, atPage, style) ->
        if (book != id) return@mapIndexedNotNull null
        val details = tr(style.first) + if (style.second) " · " + tr("notlu") else ""
        Entry(atPage, "“${catalog[i]}”", "$details · " + stringResource(Res.string.reader_page_short, atPage))
    }
    if (hl.isEmpty()) return items
    val style = when (hl) {
        "fill" -> "Gri dolgu"
        "wave" -> "Dalgalı çizgi"
        "box" -> "Çerçeve"
        else -> "Düz çizgi"
    }
    return items + Entry(page, "“${stringResource(Res.string.reader_sample_mark)}”",
        tr(style) + " · " + stringResource(Res.string.reader_page_short, page))
}

@Composable
internal fun EntryRow(
    label: String, detail: String, action: String, icon: String? = null, selected: Boolean = false, match: String = "",
    modifier: Modifier = Modifier.fillMaxWidth(), indent: Int = 0, handwriting: InkSnippet? = null,
) {
    MirroredRow(
        modifier
            .then(if (match.isEmpty()) Modifier.heightIn(min = 50.dp) else Modifier.height(50.dp))
            .background(Paper)
            .then(
                if (selected && tabletLayout()) Modifier.chosenCloth(Accent, ClothEdge.Beside) else if (selected) Modifier.drawBehind {
                    drawRect(Ink, Offset.Zero, Size(3.dp.toPx(), size.height))
                } else Modifier
            )
            .bottomRule(1.dp)
            .action(action)
            .padding(start = 10.dp + 20.dp * indent, end = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) Icon(icon, color = Ink)
        // A line break in the text would end the one line shown, often before the word looked for,
        // and so would a long run of words ahead of it.
        val whole = label.replace(Regex("\\s+"), " ").trim()
        val found = if (match.isEmpty()) -1 else whole.indexOf(match, ignoreCase = true)
        val shown = if (found > MATCH_LEAD) "…" + whole.substring(found - MATCH_LEAD) else whole
        val snippet = buildAnnotatedString {
            append(shown)
            if (match.isNotEmpty()) {
                val position = shown.indexOf(match, ignoreCase = true)
                if (position >= 0) addStyle(
                    SpanStyle(fontWeight = FontWeight.ExtraBold, textDecoration = TextDecoration.Underline),
                    position,
                    position + match.length,
                )
            }
        }
        // A name too long for the line goes on to a second one; a search result keeps to one,
        // cut so that the word found is in it.
        // On a phone a long note of where the words come from stands under them: beside them it left
        // so little room that the words were broken in two.
        val under = match.isEmpty() && detail.length > 16 && LocalWindowLayout.current.isPhoneWidth
        Column(Modifier.weight(1f).padding(vertical = if (under) 5.dp else 0.dp)) {
            Text(snippet, color = Ink, fontSize = 15.sp, lineHeight = 19.sp,
                fontWeight = if (selected) FontWeight.Bold else if (indent > 0) FontWeight.Normal else FontWeight.Medium,
                maxLines = if (match.isEmpty()) 2 else 1, overflow = TextOverflow.Ellipsis)
            if (under) Text(detail, color = InkSecondary, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (handwriting != null) InkSnippetView(handwriting)
        // What stands at the end may not crowd out the words it belongs to.
        if (!under) Text(detail, Modifier.widthIn(max = 190.dp), color = InkSecondary, fontSize = 14.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The height of one search result and of the row that turns their pages. */
private const val RESULT_ROW = 50f
private const val RESULT_PAGER = 56f

/** How many characters are kept ahead of the word a search found. */
private const val MATCH_LEAD = 24

/** A piece of handwriting drawn small in black, kept in proportion and set against the end of its box. */
@Composable
internal fun InkSnippetView(snippet: InkSnippet) {
    Canvas(Modifier.size(width = 132.dp, height = 38.dp)) {
        val scale = minOf(size.width / snippet.width, size.height / snippet.height)
        val width = snippet.width * scale
        val height = snippet.height * scale
        val left = size.width - width
        val top = (size.height - height) / 2f
        val pen = 1.5.dp.toPx()
        snippet.lines.forEach { line ->
            val points = line.map { (x, y) -> Offset(left + x * width, top + y * height) }
            if (points.size == 1) drawCircle(Ink, pen, points[0])
            else for (index in 1 until points.size) {
                drawLine(Ink, points[index - 1], points[index], pen, androidx.compose.ui.graphics.StrokeCap.Round)
            }
        }
    }
}

@Composable
internal fun Strong(label: String, modifier: Modifier = Modifier) =
    Text(tr(label), modifier, fontSize = 15.sp, fontWeight = FontWeight.Bold)

@Composable
internal fun themePresets(state: UiState): List<Pair<String, String>> {
    val custom0 = state.customTheme(0)
    val custom1 = state.customTheme(1)
    val custom0Label = if (custom0.name == "Özel 1") stringResource(Res.string.reader_theme_custom_1) else custom0.name
    val custom1Label = if (custom1.name == "Özel 2") stringResource(Res.string.reader_theme_custom_2) else custom1.name
    return listOf(
        "Varsayılan" to tr("Varsayılan"),
        "Sıkı" to tr("Sıkı"),
        "Ferah" to tr("Ferah"),
        "Büyük punto" to tr("Büyük punto"),
        "Kalın" to stringResource(Res.string.reader_theme_bold),
        "Gece" to stringResource(Res.string.reader_theme_night),
        "custom:0" to custom0Label,
        "custom:1" to custom1Label,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ThemePresetSection(state: UiState, presets: List<Pair<String, String>> = themePresets(state), showHeading: Boolean = true) {
    val dispatch = LocalDispatch.current
    val active = state.s("r.theme")
    val editingSlot = when (active) {
        "custom:0" -> 0
        "custom:1" -> 1
        else -> null
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (showHeading) Strong("Tema")
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            presets.forEach { (key, label) ->
                // Without frames of their own, the chosen theme of a tablet still lies on the pale cloth.
                val onCloth = active == key && !showHeading && tabletLayout()
                T(label, "theme:$key", if (onCloth) Modifier.chosenCloth(Accent) else Modifier, selected = active == key,
                    horizontalPadding = 10.dp, fontSize = 13, outlined = showHeading)
            }
        }
        if (editingSlot != null) {
            val slotTheme = state.customTheme(editingSlot)
            val fallbackName = if (editingSlot == 0) stringResource(Res.string.reader_theme_custom_1) else stringResource(Res.string.reader_theme_custom_2)
            var nameDraft by remember(editingSlot, slotTheme.name) {
                mutableStateOf(if (slotTheme.name == "Özel 1" || slotTheme.name == "Özel 2") fallbackName else slotTheme.name)
            }
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ReaderField(
                    value = nameDraft,
                    onChange = { nameDraft = it },
                    label = stringResource(Res.string.reader_theme_name_hint),
                    modifier = Modifier.weight(1f),
                    onDone = { dispatch("themeSave:$editingSlot:${nameDraft.trim()}") },
                )
                T(
                    stringResource(Res.string.reader_theme_save),
                    "themeSave:$editingSlot:${nameDraft.trim()}",
                    primary = true,
                    horizontalPadding = 10.dp,
                    fontSize = 13,
                )
                if (slotTheme.saved) {
                    T(
                        stringResource(Res.string.reader_theme_reset),
                        "themeReset:$editingSlot",
                        horizontalPadding = 10.dp,
                        fontSize = 13,
                    )
                }
            }
        } else {
            for (slot in 0..1) {
                val label = presets.first { it.first == "custom:$slot" }.second
                MenuListRow(
                    label = stringResource(Res.string.reader_theme_save_as, label),
                    action = "themeSave:$slot:${state.customTheme(slot).name}",
                    trailing = "",
                    lastRow = slot == 1,
                )
            }
        }
    }
}

/** Reading background keys offered on this screen; monochrome e-ink hides sepia. */
internal fun availableReadingGrounds(drawsColour: Boolean): List<String> =
    if (drawsColour) listOf(io.github.zaryob.fumiha.state.READING_BACKGROUND_DEVICE, "doc", "light", "sepia", "night")
    else listOf(io.github.zaryob.fumiha.state.READING_BACKGROUND_DEVICE, "doc", "light", "night")

@Composable
private fun BackgroundColorRow(state: UiState) {
    val activeBg = state.s("r.bg", io.github.zaryob.fumiha.state.READING_BACKGROUND_DEVICE)
    val allowed = availableReadingGrounds(io.github.zaryob.fumiha.core.ui.drawsColour)
    LabeledChoices(stringResource(Res.string.reader_bg_color)) { modifier ->
        Segment(
            listOf(
                Choice(stringResource(Res.string.reader_bg_device), "set:r.bg:device", activeBg == "device"),
                Choice(stringResource(Res.string.reader_bg_document), "set:r.bg:doc", activeBg == "doc"),
                Choice(stringResource(Res.string.reader_bg_light), "set:r.bg:light", activeBg == "light"),
                Choice(stringResource(Res.string.reader_bg_sepia), "set:r.bg:sepia", activeBg == "sepia"),
                Choice(stringResource(Res.string.reader_bg_night), "set:r.bg:night", activeBg == "night"),
            ).filter { it.action.substringAfter("set:r.bg:") in allowed },
            modifier,
        )
    }
}

/** Draws the look of a flowing book; says whether it drew the whole page rather than one of its sub-pages. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LookFlow(state: UiState): Boolean {
    if (state.catalog != null) {
        // A phone's menu has these pages in a form of its own; what each control does is the same.
        if (phoneMenuForm()) return PhoneLookFlow(state)
        when (state.s("r.more")) {
            "themes" -> {
                SubListBackRow(tr("Tema"))
                ThemePresetSection(state, showHeading = false)
                AppearanceScope(state)
            }
            "fonts" -> {
                SubListBackRow(tr("Yazı tipi"))
                FontPreviewCards(state, includeDyslexic = true)
            }
            "spacing" -> {
                SubListBackRow(stringResource(Res.string.reader_look_spacing))
                LiveSpacingControls(state)
            }
            "typography" -> {
                SubListBackRow(stringResource(Res.string.reader_look_text_layout))
                LiveTextLayoutControls(state)
            }
            else -> {
                // Which books these settings are for is said here; it is chosen with the themes.
                Text(
                    stringResource(if (state.s("r.scope") == "book") Res.string.reader_look_scope_book else Res.string.reader_look_scope_all),
                    color = InkSecondary, fontSize = 13.sp,
                )
                // The type first, then the page it stands on.
                ReaderControl(state, "r.f.size", "Yazı boyutu", 12.0, 36.0, 1.0, "pt")
                MenuListRow(tr("Yazı tipi"), "set:r.more:fonts", trailing = "${fontLabel(state, state.s("r.f.family"))} ›")
                MenuListRow(stringResource(Res.string.reader_look_spacing), "set:r.more:spacing")
                MenuListRow(stringResource(Res.string.reader_look_text_layout), "set:r.more:typography")
                val theme = themePresets(state).firstOrNull { it.first == state.s("r.theme") }?.second ?: tr("Özel")
                MenuListRow(tr("Tema"), "set:r.more:themes", trailing = "$theme ›", lastRow = true)
                BackgroundColorRow(state)
                return true
            }
        }
        return false
    }
    val advanced = state.b("r.adv")
    ThemePresetSection(state)
    BackgroundColorRow(state)
    MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StateSegment(state, "r.scope", "all" to "Tüm kitaplar", "book" to "Bu kitap", modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        StateSegment(state, "r.adv", "false" to "Temel", "true" to "Gelişmiş", modifier = Modifier.weight(1f))
    }
    if (advanced) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Option("Başlık yazı tipi", Modifier.weight(1f)) { StateSegment(state, "r.a.head", "serif" to "Serif", "sans" to "Sans") }
                Option("Hizalama", Modifier.weight(1f)) { StateSegment(state, "r.a.align", "auto" to "Otomatik", "left" to "Sola", "justify" to "İki yana") }
            }
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Option("Heceleme", Modifier.weight(1f)) { Toggle("r.a.hyph", state.b("r.a.hyph"), label = "Heceleme") }
                Option("Paragraf girintisi", Modifier.weight(1f)) { Toggle("r.a.indent", state.b("r.a.indent"), label = "Paragraf girintisi") }
            }
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Option("Sütun", Modifier.weight(1f)) { StateSegment(state, "r.a.cols", "1" to "Tek", "2" to "Çift") }
                Option("Akış", Modifier.weight(1f)) { StateSegment(state, "r.a.mode", "page" to "Sayfa", "scroll" to "Kaydırma") }
            }
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Option("Metin yönü", Modifier.weight(1f)) { StateSegment(state, "r.a.dir", "ltr" to "Soldan", "rtl" to "Sağdan") }
                Option("Yayıncı stilini yok say", Modifier.weight(1f)) { Toggle("r.a.nopub", state.b("r.a.nopub"), label = "Yayıncı stilini yok say") }
            }
        }
        ReaderControl(state, "r.a.para", "Paragraf aralığı", 0.0, 24.0, 2.0, "dp")
        ReaderControl(state, "r.a.letter", "Karakter aralığı", 0.0, 3.0, .5, "dp")
        ReaderControl(state, "r.a.dark", "Koyu güçlendirme", 0.0, 100.0, 5.0)
        ReaderControl(state, "r.a.light", "Açık renk ağartma", 0.0, 100.0, 5.0)
        Option("Karakter kodlaması", Modifier.fillMaxWidth()) {
            StateSegment(state, "r.a.enc", "UTF-8" to "UTF-8", "Windows-1254" to "Windows-1254", "ISO-8859-9" to "ISO-8859-9")
        }
    } else {
        ReaderControl(state, "r.f.size", "Yazı boyutu", 12.0, 36.0, 1.0, "pt")
        FontPreviewCards(state, includeDyslexic = false)
        ReaderControl(state, "r.f.weight", "Kalınlık", 300.0, 800.0, 100.0)
        ReaderControl(state, "r.f.line", "Satır aralığı", 1.0, 2.2, .05)
        MarginPresetRow(state)
        ReaderControl(state, "r.f.margin", "Kenar boşluğu", 8.0, 140.0, 4.0, "dp")
        ReaderControl(state, "r.f.marginTop", stringResource(Res.string.reader_margin_top), 0.0, PAGE_MARGIN_VERTICAL_MAX, 4.0, "dp")
        ReaderControl(state, "r.f.marginBottom", stringResource(Res.string.reader_margin_bottom), 0.0, PAGE_MARGIN_VERTICAL_MAX, 4.0, "dp")
    }
    return true
}

/** Every sub-page of the look panel is short enough to show whole: a list cut off at the panel's edge reads as finished. */
@Composable
private fun LiveSpacingControls(state: UiState) {
    ReaderControl(state, "r.f.line", "Satır aralığı", 1.0, 2.2, .05)
    ReaderControl(state, "r.a.para", "Paragraf aralığı", 0.0, 1.5, .1, "rem")
    ReaderControl(state, "r.a.letter", "Karakter aralığı", 0.0, .15, .01, "rem")
    MarginPresetRow(state)
    ReaderControl(state, "r.f.margin", "Kenar boşluğu", 8.0, 140.0, 4.0, "dp")
    ReaderControl(state, "r.f.marginTop", stringResource(Res.string.reader_margin_top), 0.0, PAGE_MARGIN_VERTICAL_MAX, 4.0, "dp")
    ReaderControl(state, "r.f.marginBottom", stringResource(Res.string.reader_margin_bottom), 0.0, PAGE_MARGIN_VERTICAL_MAX, 4.0, "dp")
}

@Composable
internal fun LiveTextLayoutControls(state: UiState, weight: Boolean = true) {
    if (weight) ReaderControl(state, "r.f.weight", "Kalınlık", 300.0, 800.0, 100.0)
    LabeledSegment(state, "Hizalama", "r.a.align", "auto" to "Otomatik", "left" to "Sola", "justify" to "İki yana")
    LabeledSegment(state, "Sütun", "r.a.cols", "auto" to epubAutoColumnsLabel(), "1" to "Tek", "2" to "Çift")
    // Two columns need a page that is wide enough and wider than it is tall. The choice is kept
    // for when it is; chosen where the page is not, it changes nothing yet, and says so instead
    // of seeming broken.
    val window = LocalWindowLayout.current
    val wideEnough = state.s("r.split").isEmpty() && (
        (window.widthDp > window.heightDp && window.widthDp >= io.github.zaryob.fumiha.core.ui.TWO_PAGE_MIN_WIDTH_DP &&
            window.smallestWidthDp >= TWO_COLUMN_SCREEN_DP) ||
            flowUprightTwoColumnsFit(window.exactWidthDp)
        )
    if (state.catalog != null && state.s("r.a.cols") == "2" && !wideEnough) {
        Caption(stringResource(Res.string.reader_columns_when_wide))
    }
    if (state.b("r.flowChoice")) {
        LabeledSegment(state, "Metin yönü", "r.flow", "auto" to "Otomatik", "vertical" to "Dikey", "horizontal" to "Yatay")
        Option("Furigana'yı gizle", Modifier.fillMaxWidth()) { Toggle("r.a.noruby", state.b("r.a.noruby"), label = "Furigana'yı gizle") }
    }
    Option("Heceleme", Modifier.fillMaxWidth()) { Toggle("r.a.hyph", state.b("r.a.hyph"), label = "Heceleme") }
    Option("Paragraf girintisi", Modifier.fillMaxWidth()) { Toggle("r.a.indent", state.b("r.a.indent"), label = "Paragraf girintisi") }
    Option("Yayıncı stilini yok say", Modifier.fillMaxWidth()) { Toggle("r.a.nopub", state.b("r.a.nopub"), label = "Yayıncı stilini yok say") }
    // A Japanese text file is read as a book, whose letters were told apart without the reader's help.
    if (state.books.firstOrNull { it.id == state.i("r.book") }?.f == "TXT" && !state.b("r.epub")) {
        LabeledSegment(state, "Karakter kodlaması", "r.a.enc",
            "UTF-8" to "UTF-8", "Windows-1254" to "Windows-1254", "ISO-8859-9" to "ISO-8859-9")
    }
}

/** The narrow side of the smallest screen that sets a flowing book in two columns when it lies wide. */
private const val TWO_COLUMN_SCREEN_DP = 600

/** Which books the look applies to, kept with the themes: a theme is what gets made the default or reset. */
@Composable
internal fun AppearanceScope(state: UiState) {
    Scope(state)
    MenuListRow(stringResource(Res.string.reader_make_default), "saveDefaultAppearance", trailing = "", lastRow = state.s("r.scope") != "book")
    if (state.s("r.scope") == "book") {
        MenuListRow(stringResource(Res.string.tools_reset_book_appearance), "resetBookAppearance", trailing = "", lastRow = true)
    }
}

internal fun fontLabel(state: UiState, key: String): String = when (key) {
    "sans" -> "Sans"
    "mono" -> "Mono"
    "accessible_dfa" -> "AccessibleDfA"
    "ia_duospace" -> "iA Duospace"
    "dyslexic" -> "OpenDyslexic"
    "custom" -> state.s("r.f.customName").ifEmpty { "Serif" }
    else -> "Serif"
}

/** The faces a book can be set in, each with the font its name is shown in. */
@Composable
internal fun readerFontFaces(state: UiState, includeDyslexic: Boolean): List<Pair<String, FontFamily>> {
    val live = state.catalog != null
    val customPath = state.s("r.f.customPath")
    val accessibleDfa = rememberReaderPreviewFont(assetPath = "readium/readium-css/fonts/AccessibleDfA.otf")
    val iaDuospace = rememberReaderPreviewFont(assetPath = "readium/readium-css/fonts/iAWriterDuospace-Regular.ttf")
    val openDyslexic = rememberReaderPreviewFont(assetPath = "readium/fonts/OpenDyslexic-Regular.otf")
    val customFont = rememberReaderPreviewFont(customFilePath = customPath)
    val cards = buildList {
        add("serif" to FontFamily.Serif)
        add("sans" to FontFamily.SansSerif)
        add("mono" to FontFamily.Monospace)
        if (accessibleDfa != null) add("accessible_dfa" to accessibleDfa)
        if (iaDuospace != null) add("ia_duospace" to iaDuospace)
        if (includeDyslexic && (openDyslexic != null || !live)) {
            add("dyslexic" to (openDyslexic ?: FontFamily.SansSerif))
        }
        if (state.s("r.f.customName").isNotEmpty() && (customFont != null || !live)) {
            add("custom" to (customFont ?: FontFamily.Serif))
        }
    }
    return cards
}

@Composable
private fun FontPreviewCards(state: UiState, includeDyslexic: Boolean) {
    val live = state.catalog != null
    val active = state.s("r.f.family")
    val cards = readerFontFaces(state, includeDyslexic)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!live) {
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Strong("Yazı tipi")
                T(stringResource(Res.string.reader_import_font_faces), "stub:Klasörden TTF/OTF seçilir", horizontalPadding = 10.dp, fontSize = 13)
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = if (maxWidth < 490.dp || LocalDensity.current.fontScale > 1.3f) 2 else 3
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                cards.chunked(columns).forEach { rowCards ->
                    MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowCards.forEach { (key, family) ->
                            val selected = active == key
                            Column(
                                Modifier
                                    .weight(1f)
                                    .heightIn(min = 62.dp)
                                    // The chosen face is told by a line of the book's cloth on a tablet.
                                    .then(
                                        if (selected && tabletLayout()) Modifier.bottomRule(ChosenClothLine, Accent)
                                        else Modifier.bottomRule(if (selected) 2.dp else 1.dp),
                                    )
                                    .semantics { this.selected = selected }
                                    .action("set:r.f.family:$key")
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Aa", color = Ink, fontFamily = family, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    fontLabel(state, key),
                                    color = if (selected) Ink else InkSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 2,
                                    textAlign = TextAlign.Center,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        repeat(columns - rowCards.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        if (live) MenuListRow(stringResource(Res.string.reader_import_font_faces), "importFont", lastRow = true)
    }
}

/** The margin in three named steps, drawn as every other choice in the panel is; the slider under it sets it finely. */
@Composable
private fun MarginPresetRow(state: UiState) {
    val currentMargin = state.n("r.f.margin").roundToInt()
    LabeledChoices(stringResource(Res.string.reader_margin)) { modifier ->
        Segment(
            listOf(
                Res.string.reader_margin_narrow to 24,
                Res.string.reader_margin_balanced to 56,
                Res.string.reader_margin_wide to 96,
            ).map { (label, dpVal) ->
                Choice(stringResource(label), "set:r.f.margin:$dpVal", kotlin.math.abs(currentMargin - dpVal) <= 10)
            },
            modifier,
        )
    }
}

@Composable
private fun Option(label: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    MirroredRow(modifier.heightIn(min = 48.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Strong(label, Modifier.padding(end = 8.dp))
        content()
    }
}

@Composable
private fun Scope(state: UiState) = LabeledSegment(
    state, "Geçerli olduğu yer", "r.scope", "all" to "Tüm kitaplar", "book" to "Bu kitap",
)

@Composable
internal fun LabeledSegment(state: UiState, label: String, path: String, vararg options: Pair<String, String>) {
    LabeledChoices(label) { modifier ->
        StateSegment(state, path, *options, modifier = modifier)
    }
}

@Composable
internal fun LabeledChoices(label: String, content: @Composable (Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 500.dp || LocalDensity.current.fontScale > 1.3f) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Strong(label)
                content(Modifier.fillMaxWidth())
            }
        } else {
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Strong(label, Modifier.width(128.dp))
                content(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun PdfLayoutChoices(mode: String, includeReflow: Boolean) {
    val splitLabel = stringResource(Res.string.reader_pdf_layout_split)
    val choices = buildList {
        add(Choice("Orijinal", "set:r.pdf.layout:page", mode == "page"))
        add(Choice("Kenar kırpma", "set:r.pdf.layout:crop", mode == "crop"))
        if (includeReflow) add(Choice("Yeniden akıt", "set:r.pdf.layout:reflow", mode == "reflow"))
        add(Choice(splitLabel, "set:r.pdf.layout:split", mode == "split"))
        add(Choice("Sütun", "set:r.pdf.layout:columns", mode == "columns"))
        add(Choice("Çizgi roman", "set:r.pdf.layout:comic", mode == "comic"))
        add(Choice("Özel bölgeler", "set:r.pdf.layout:custom", mode == "custom"))
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 500.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Segment(choices.subList(0, 3), Modifier.fillMaxWidth())
                Segment(choices.subList(3, choices.size), Modifier.fillMaxWidth())
            }
        } else {
            Segment(choices, Modifier.fillMaxWidth())
        }
    }
}

/** Draws the look of a book of fixed pages; says whether it drew the whole page rather than a sub-page. */
@Composable
private fun LookFixed(state: UiState, isPdf: Boolean = true): Boolean {
    if (state.catalog != null) {
        if (phoneMenuForm()) return PhoneLookFixed(state, isPdf)
        val mode = state.s("r.pdf.layout", "page")
        if (mode == "reflow" && isPdf && state.s("r.more") == "fonts") {
            SubListBackRow(tr("Yazı tipi"))
            FontPreviewCards(state, includeDyslexic = true)
            return false
        }
        PdfLayoutChoices(mode, includeReflow = isPdf && pdfReflows)
        if (mode == "reflow" && isPdf) {
            ReaderControl(state, "r.f.size", "Yazı boyutu", 12.0, 36.0, 1.0, "pt")
            BackgroundColorRow(state)
            MenuListRow(tr("Yazı tipi"), "set:r.more:fonts", trailing = "${fontLabel(state, state.s("r.f.family"))} ›")
            ReaderControl(state, "r.f.line", "Satır aralığı", 1.1, 2.2, 0.05)
            MarginPresetRow(state)
            ReaderControl(state, "r.f.marginTop", stringResource(Res.string.reader_margin_top), 0.0, PAGE_MARGIN_VERTICAL_MAX, 4.0, "dp")
            ReaderControl(state, "r.f.marginBottom", stringResource(Res.string.reader_margin_bottom), 0.0, PAGE_MARGIN_VERTICAL_MAX, 4.0, "dp")
            LabeledSegment(state, "Hizalama", "r.a.align", "auto" to "Otomatik", "left" to "Sola", "justify" to "İki yana")
            Option("Heceleme", Modifier.fillMaxWidth()) { Toggle("r.a.hyph", state.b("r.a.hyph"), label = "Heceleme") }
            FixedPageTone(state)
            MenuListRow(label = stringResource(Res.string.reader_layout_options), action = "panel:layout", lastRow = true)
            return true
        }
        LayoutModeOptions(state, mode)
        LabeledSegment(state, "Yakınlaştırma", "r.pdf.zoom", "fit" to "Ekrana sığdır", "width" to "Genişliğe sığdır", "manual" to "Elle")
        if (state.s("r.pdf.zoom") == "manual") {
            ReaderControl(state, "r.pdf.manual", "Elle (%)", 100.0, 250.0, 10.0, "%")
        }
        BackgroundColorRow(state)
        FixedPageTone(state)
        MenuListRow(label = stringResource(Res.string.reader_layout_options), action = "panel:layout", lastRow = true)
        return true
    }
    LabeledSegment(state, "Okuma teması", "r.pdf.theme", "orig" to "Orijinal", "net" to "Net görünüm",
        "scroll" to "Kaydırmalı", "two" to "Çift sayfa", "custom" to "Özel")
    LabeledSegment(state, "Yakınlaştırma", "r.pdf.zoom", "fit" to "Ekrana sığdır", "width" to "Genişliğe sığdır",
        "orig" to "Orijinal", "manual" to "Elle")
    ReaderControl(state, "r.pdf.manual", "Elle (%)", 50.0, 400.0, 10.0, "%")
    ReaderControl(state, "r.pdf.enh", "Güçlendirme", 0.0, 100.0, 25.0)
    Scope(state)
    Caption(tr("Yakınlaştırılmışken sürükleme sayfayı kaydırır, kenar dokunuşu sayfa çevirir. Ayrı kaydırma modu yoktur."))
    return true
}

/** How dark and how sharp a page of fixed layout is drawn. */
@Composable
private fun FixedPageTone(state: UiState) {
    ReaderControl(state, "r.pdf.contrast", "Kontrast", 0.0, 100.0, 5.0, "%")
    MenuListRow(label = stringResource(Res.string.reader_image_adjustments), action = "set:r.more:pdfTone")
}

/** The settings that belong to the chosen page layout; nothing for layouts that have none. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LayoutModeOptions(state: UiState, mode: String) {
    when (mode) {
        "crop" -> {
            MirroredRow(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StateSegment(state, "r.pdf.crop", "auto" to "Otomatik", "manual" to "Elle", modifier = Modifier.weight(1f))
            }
            if (state.s("r.pdf.crop") == "manual") {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Only a crop drawn by hand can differ between odd and even pages; the automatic one measures each page.
                    T("Tek ve çift sayfa ayrı", "tog:r.pdf.odd", selected = state.b("r.pdf.odd"))
                    T(stringResource(Res.string.tools_pdf_draw_crop), "pdfCropSelect", selected = state.b("r.pdf.cropSelect"))
                    T(stringResource(Res.string.tools_pdf_clear_crop), "pdfManualCropReset",
                        disabled = state.s("r.pdf.cropRect").isEmpty() && state.s("r.pdf.cropRectOdd").isEmpty())
                }
            }
        }
        "comic" -> Caption(tr("Paneller ve sayfa çevirme sağdan sola sıralanır."))
        "split" -> {
            MirroredRow(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Caption(stringResource(Res.string.reader_pdf_split_hint), Modifier.weight(1f))
                T(stringResource(Res.string.reader_pdf_split_rtl), "tog:r.pdf.splitRtl", selected = state.b("r.pdf.splitRtl"))
            }
        }
        "custom" -> {
            val regionCount = state.strings("r.pdf.regions").size
            MirroredRow(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Caption(stringResource(Res.string.tools_pdf_regions_count, regionCount), Modifier.weight(1f))
                T("Bölge çiz", "pdfRegionSelect", selected = state.b("r.pdf.regionSelect"))
                T(stringResource(Res.string.tools_pdf_clear_regions), "pdfRegionClear", disabled = regionCount == 0)
            }
        }
        else -> Unit
    }
}

@Composable
private fun LayoutPanel(state: UiState) {
    if (state.catalog != null) {
        SubListBackRow(stringResource(Res.string.reader_layout_options), action = "panel:look")
        LayoutOptions(state)
        return
    }
    DemoLayoutPanel(state)
}

/** Which way a book of fixed pages is held and turned, the way back to how it first looked, and its pages laid out small. */
@Composable
internal fun LayoutOptions(state: UiState) {
    run {
        LabeledSegment(state, stringResource(Res.string.tools_pdf_direction), "r.pdf.direction",
            "system" to stringResource(Res.string.tools_device_default), "portrait" to stringResource(Res.string.tools_pdf_portrait),
            "landscape" to stringResource(Res.string.tools_pdf_landscape))
        LabeledSegment(state, "Sayfa yönü", "r.pdf.turn", "auto" to "Otomatik", "ltr" to "Soldan", "rtl" to "Sağdan")
        // Resetting also throws away crop boxes and regions drawn by hand, so it asks first; the
        // question takes the buttons' place and is forgotten when the panel is left.
        val resetting = state.s("r.pdf.confirmReset")
        val dispatch = LocalDispatch.current
        androidx.compose.runtime.DisposableEffect(Unit) { onDispose { dispatch("set:r.pdf.confirmReset:null") } }
        if (resetting == "book" || resetting == "folder") {
            MirroredRow(Modifier.fillMaxWidth().testTag("pdf-reset-confirm"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(if (resetting == "book") Res.string.reader_pdf_reset_confirm else Res.string.reader_pdf_reset_folder_confirm),
                    Modifier.weight(1f), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                )
                T(stringResource(Res.string.reader_exit_confirm_cancel), "set:r.pdf.confirmReset:null")
                T(stringResource(Res.string.reader_pdf_reset_do),
                    if (resetting == "book") "resetPdfAppearance" else "resetPdfFolderAppearance", primary = true)
            }
        } else {
            T(stringResource(Res.string.tools_pdf_reset_appearance), "set:r.pdf.confirmReset:book")
            if (state.b("r.pdf.folderAvailable")) {
                T(stringResource(Res.string.tools_pdf_save_folder), "savePdfFolderAppearance")
                if (state.b("r.pdf.folderProfile")) T(stringResource(Res.string.tools_pdf_reset_folder), "set:r.pdf.confirmReset:folder")
            }
        }
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Strong("Önizleme ızgarası", Modifier.weight(1f))
            T("4 sayfa", "pdfPreview:4", selected = state.i("r.pdf.grid", 1) == 4)
            T("9 sayfa", "pdfPreview:9", selected = state.i("r.pdf.grid", 1) == 9)
        }
    }
}

@Composable
private fun DemoLayoutPanel(state: UiState) {
    val mode = state.s("r.pdf.layout")
    val layouts = listOf(Tool("orig", "page", "Orijinal"), Tool("crop", "crop", "Kenar kırpma"),
        Tool("cols", "columns", "Sütun"), Tool("comic", "comic", "Çizgi roman"),
        Tool("custom", "custom", "Özel bölgeler"), Tool("reflow", "reflow", "Yeniden akıt"))
    ToolGrid(layouts, 6) { tool, m ->
        B(tool.icon, tool.label, "set:r.pdf.layout:${tool.key}", m, selected = mode == tool.key, boxed = true)
    }
    MirroredRow(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when (mode) {
            "crop" -> {
                StateSegment(state, "r.pdf.crop", "auto" to "Otomatik", "manual" to "Elle", modifier = Modifier.weight(1f))
                T("Tek ve çift sayfa ayrı", "tog:r.pdf.odd", selected = state.b("r.pdf.odd"))
            }
            "cols" -> {
                Caption(tr("2×2 bölge · sayfa çevirme bölgeleri sırayla izler"), Modifier.weight(1f))
                T("Bölgeleri düzenle", "stub:Bölge sayısı ve okuma sırası seçilir")
            }
            "comic" -> Caption(tr("Paneller ve sayfa çevirme sağdan sola sıralanır."))
        "split" -> {
            MirroredRow(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Caption(stringResource(Res.string.reader_pdf_split_hint), Modifier.weight(1f))
                T(stringResource(Res.string.reader_pdf_split_rtl), "tog:r.pdf.splitRtl", selected = state.b("r.pdf.splitRtl"))
            }
        }
            "custom" -> {
                Caption(tr("3 bölge tanımlı"), Modifier.weight(1f))
                T("Bölge çiz", "stub:Sayfa üstünde dikdörtgen çizilir")
                T("Sırala", "stub:Bölgelere dokunarak sıra verilir")
            }
            "reflow" -> {
                StateSegment(state, "r.pdf.reflowKind", "text" to "Metin tabanlı PDF", modifier = Modifier.weight(1f))
                T("Taranmış (sonraki sürüm)", "", disabled = true)
            }
            else -> Caption(tr("Dosyadaki düzen olduğu gibi gösterilir."))
        }
    }
    LabeledSegment(state, "Önizleme ızgarası", "r.pdf.grid", "1" to "1 sayfa", "4" to "4 sayfa", "9" to "9 sayfa")
    Scope(state)
}

@Composable
private fun MorePanel(state: UiState) {
    val more = state.s("r.more")
    when (more) {
        "split" -> {
            SubHeading("Bölünmüş görünüm")
            val modes = listOf(Tool("doc", "columns", "Aynı belge"), Tool("other", "books", "Başka belge"),
                Tool("text", "note", "Metin notu"))
            ToolGrid(modes, 3) { tool, m ->
                B(tool.icon, tool.label, "split:${tool.key}", m, selected = state.s("r.split") == tool.key, boxed = true)
            }
            LabeledSegment(state, "Bölme yönü", "r.splitStyle", "h" to "Yan yana", "v" to "Alt alta")
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Caption(tr("Not belgeye bağlanır ve onun adını alır."), Modifier.weight(1f))
                T("Bölmeyi kapat", "set:r.split:null", disabled = state.s("r.split").isEmpty())
            }
        }
        "screen" -> {
            SubHeading("Ekran")
            ReaderControl(state, "r.scr.contrast", "Kontrast", 0.0, 100.0, 5.0)
            if (state.color) {
                ReaderControl(state, "r.scr.sat", "Doygunluk", 0.0, 100.0, 5.0)
                ReaderControl(state, "r.scr.bright", "Renk parlaklığı", 0.0, 100.0, 5.0)
                Option("Resim sadeleştirme", Modifier.fillMaxWidth()) { Toggle("r.scr.simplify", state.b("r.scr.simplify"), label = "Resim sadeleştirme") }
            } else {
                Caption(tr("Doygunluk, renk parlaklığı ve resim sadeleştirme yalnız renkli e-ink ekranda görünür."))
            }
            Scope(state)
        }
        else -> {
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Strong("Yenileme modu", Modifier.width(128.dp))
                StateSegment(state, "r.rf.mode", "regal" to "Kalite (Regal)", "fast" to "Hızlı", modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                StateSegment(state, "r.rf.depth", "normal" to "Normal", "deep" to "Yoğun", modifier = Modifier.weight(1f))
            }
            LabeledSegment(state, "Tam yenileme (sayfada bir)", "r.rf.every",
                "1" to "1", "3" to "3", "5" to "5", "10" to "10", "30" to "30", "50" to "50", "0" to "Kapalı")
            val live = state.catalog != null
            val tools = listOf(
                Tool("zact:pen", "pen", "El yazısı"), Tool("set:r.more:split", "columns", "Bölünmüş görünüm"),
                Tool("set:r.more:screen", "screen", "Ekran"), Tool("tts", "speak", "Sesli okuma"),
                Tool(if (live) "boox:refresh" else "stub:Tam yenileme yapıldı", "refresh", "Şimdi tam yenile"),
                Tool(if (live) "rotateScreen" else "stub:Ekran yönü: yatay", "rotate", "Döndür"), Tool("go:zones", "touch", "Dokunma bölgeleri"),
                Tool("go:qbset", "quick", "Hızlı çubuk"), Tool("tog:r.status", "status", "Durum çubuğu"),
                Tool(if (live) "noteNewPage" else "stub:Not için boş sayfa eklendi", "addpage", "Boş sayfa ekle"),
                Tool(if (live) "exportNotes" else "stub:Vurgu ve notlar Markdown olarak kaydedildi", "share", "Notları dışa aktar"),
                Tool("go:settings", "settings", "Tüm ayarlar"),
            )
            ToolGrid(tools, 4) { tool, m ->
                val selected = when (tool.icon) {
                    "pen" -> state.b("r.pen.on")
                    "columns" -> state.s("r.split").isNotEmpty()
                    "speak" -> state.b("r.tts")
                    "status" -> state.b("r.status")
                    else -> false
                }
                val sub = when (tool.icon) {
                    "quick" -> tr(if (state.b("r.quick")) "Açık" else "Kapalı")
                    "status" -> tr(if (state.b("r.status")) "Açık" else "Kapalı")
                    else -> null
                }
                B(tool.icon, tool.label, tool.key, m, selected = selected, boxed = true, sub = sub)
            }
        }
    }
}

@Composable
private fun SubHeading(label: String) {
    MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        SmallHeading(label)
        T("Geri", "set:r.more:null")
    }
}

@Composable
internal fun ToolGrid(
    tools: List<Tool>,
    columns: Int,
    content: @Composable (Tool, Modifier) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tools.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { content(it, Modifier.weight(1f)) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * The book's index as a sheet down the left side, as the device's reader shows it: contents,
 * bookmarks, notes and handwriting under one header, one page of entries at a time.
 *
 * [embedded] is the same list standing as the left panel of a phone that folds in three. It keeps
 * the whole panel's width and leaves the divider to the fold beside it, and it has nothing to
 * close: choosing a chapter turns the book in the middle panel and leaves the list where it is.
 */
@Composable
internal fun ContentsSheet(state: UiState, book: DemoBook, modifier: Modifier, embedded: Boolean = false) {
    val toc = state.s("r.toc").ifEmpty { "toc" }.let { if (it == "ink") "notes" else it }
    val wide = LocalWindowLayout.current.isTabletWidth
    val title = when (toc) {
        "bm" -> stringResource(Res.string.reader_bookmarks_plain)
        "notes" -> stringResource(Res.string.tools_annotations)
        "ink" -> tr("El yazısı")
        "find" -> tr("Kitapta ara")
        else -> tr("İçindekiler")
    }
    val edge = ruleColour()
    Column(
        modifier
            .then(if (!embedded && wide) Modifier.fillMaxWidth(.5f) else Modifier.fillMaxWidth())
            .fillMaxHeight()
            // Register the panel whatever its place: the device's own pen must not draw over it.
            .registerOverlayBounds("readingPanel")
            .background(Paper)
            .drawBehind {
                // The fold beside an embedded panel is the divider; a sheet draws its own edge.
                if (embedded) return@drawBehind
                val line = 1.5.dp.toPx()
                drawRect(edge, Offset(size.width - line, 0f), Size(line, size.height))
            }
            .consumeBackgroundTaps()
            .testTag(if (embedded) "reader-contents-panel" else "reader-contents"),
    ) {
        MirroredRow(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (!embedded) B("back", "Kapat", "zact:menu", io = true)
            Text(title, Modifier.weight(1f), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (state.b("r.searchSupported")) B("search", "Kitapta ara", "set:r.toc:find", io = true, selected = toc == "find")
            if (toc == "bm") B("bookmark", stringResource(
                if (state.bookmarksHere.isNotEmpty()) Res.string.reader_bookmark_remove else Res.string.reader_bookmark_add,
            ), "bm", io = true, selected = state.bookmarksHere.isNotEmpty())
        }
        val mark = rememberSlidingMark(toc.takeIf { it in listOf("toc", "bm", "notes") })
        MirroredRow(Modifier.fillMaxWidth().height(52.dp).bottomRule(1.5.dp).slidingMarkRow(mark), horizontalArrangement = Arrangement.SpaceEvenly) {
            ContentsTab("toc", tr("İçindekiler"), "toc", toc, mark)
            ContentsTab("bookmark", stringResource(Res.string.reader_bookmarks_plain), "bm", toc, mark)
            ContentsTab("note", stringResource(Res.string.tools_annotations), "notes", toc, mark)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).clipToBounds(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Contents(state, book, sheet = true)
        }
    }
}

/** One of the index's lists by name; the open one is underlined. */
@Composable
private fun RowScope.IndexTab(
    label: String, key: String, current: String,
    /** A short name that keeps its own width and one line; the others share what is left. */
    whole: Boolean = false,
) {
    val active = key == current || (key == "toc" && current.isEmpty())
    Box(
        Modifier
            .then(if (whole) Modifier else Modifier.weight(1f, fill = false))
            .heightIn(min = 44.dp)
            .semantics { selected = active }
            .action("set:r.toc:$key", role = Role.Tab)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = Ink,
            fontSize = 14.sp,
            lineHeight = 17.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
            textDecoration = if (active) TextDecoration.Underline else null,
            maxLines = if (whole) 1 else 3,
            softWrap = !whole,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun RowScope.ContentsTab(icon: String, label: String, key: String, current: String, mark: SlidingMark) {
    val active = key == current
    val line = if (tabletLayout()) Accent else Ink
    Box(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .semantics { selected = active; contentDescription = label }
            .action("set:r.toc:$key", role = Role.Tab)
            .slidingMark(mark, key, active) {
                drawRect(line, Offset(size.width * .3f, size.height - 3.dp.toPx()), Size(size.width * .4f, 3.dp.toPx()))
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, Modifier.size(26.dp), if (active) Ink else InkSecondary)
    }
}

/** What was deleted last from the open book's marks, bookmarks and quotes, in words; null when nothing is waiting. */
@Composable
internal fun removedSummary(state: UiState): String? {
    val marks = state.i("r.removed.marks")
    val bookmarks = state.i("r.removed.bookmarks")
    val quotes = state.i("r.removed.quotes")
    return when {
        marks > 0 && quotes > 0 -> pluralStringResource(Res.plurals.reader_removed_notes, marks + quotes, marks + quotes)
        quotes > 0 -> pluralStringResource(Res.plurals.reader_removed_quotes, quotes, quotes)
        marks > 0 -> pluralStringResource(Res.plurals.reader_removed_marks, marks, marks)
        bookmarks > 0 -> stringResource(Res.string.reader_removed_bookmark)
        else -> null
    }
}

/** Says what was deleted and offers to put it back; nothing is lost until it is sent away or the book closes. */
@Composable
internal fun RemovedRow(text: String, modifier: Modifier = Modifier) {
    MirroredRow(modifier.testTag("removed-row"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text, Modifier.weight(1f), color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
        T("Geri al", "removedRestore", primary = true, horizontalPadding = 10.dp, fontSize = 13)
        B("close", "Kapat", "removedDismiss", Modifier.size(48.dp), io = true)
    }
}
