package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.TitleFont
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.LocalMotion
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.bookCloth
import io.github.zaryob.fumiha.core.ui.raisedBox
import io.github.zaryob.fumiha.core.ui.ruleColour
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.eInkCell
import io.github.zaryob.fumiha.core.ui.buttonWeight
import io.github.zaryob.fumiha.core.ui.eInkPress
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.core.ui.EInkTouch
import androidx.compose.foundation.layout.fillMaxHeight
import io.github.zaryob.fumiha.state.DemoBook
import kotlinx.coroutines.launch

/**
 * The open books in the title's place: the one being read large, with its chapter under it and its
 * cross, the others a touch away. What does not fit is a drag away, and an arrow at that end says
 * how many books are out of sight there: a row that only looked cut off was not known to move.
 */
@Composable
internal fun ReaderTabs(open: List<DemoBook>, reading: Int, detail: String, modifier: Modifier = Modifier) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val motion = LocalMotion.current
    // Where each tab lies in the row, by its book: its left edge and its width.
    val places = remember(open.map { it.id }) { mutableStateMapOf<Int, Pair<Float, Int>>() }
    var room by remember { mutableStateOf(0) }
    val hidden by remember(places) {
        derivedStateOf { hiddenTabs(places.values.map { it.first to it.second }, scroll.value, room) }
    }
    val eInk = LocalEInk.current
    val cloth = openTabCloth()
    val narrow = with(LocalDensity.current) { 260.dp.toPx() }
    // Between two arrows on a phone three letters of the book before took their room from this one.
    fun peek(room: Int): Float = if (room < narrow) 0f else room * PEEK
    // On a phone the row is narrower than a long title: the title gives way, never the cross after it.
    val titleRoom = with(LocalDensity.current) { (room - peek(room)).toDp() - (if (eInk) 62.dp else if (cloth != null) 72.dp else 58.dp) }.coerceIn(72.dp, 200.dp)
    val readingPlace = places[reading]
    // The book being read is whole in sight, with the edge of the one before it.
    // The row cannot be scrolled until its whole length is known: asked before that it stayed at its
    // head, and on a phone the bar named the other book.
    LaunchedEffect(reading, open.size, readingPlace, room > 0, scroll.maxValue in 1..<Int.MAX_VALUE) {
        val (left, width) = readingPlace ?: return@LaunchedEffect
        if (room <= 0) return@LaunchedEffect
        val shown = scroll.value
        if (left < shown || left + width > shown + room) scroll.scrollTo((left - peek(room)).toInt().coerceAtLeast(0))
    }
    fun move(by: Int) {
        scope.launch { (room * .7f * by).let { if (motion) scroll.animateScrollBy(it) else scroll.scrollBy(it) } }
    }
    MirroredRow(modifier.testTag("reader-tabs")) {
        if (hidden.first > 0) TabsArrow(hidden.first, before = true) { move(-1) }
        Box(Modifier.weight(1f).then(if (cloth != null) Modifier.clipToSides() else Modifier.clipToBounds()).onSizeChanged { room = it.width }) {
            MirroredRow(Modifier.horizontalScroll(scroll)) {
                open.forEachIndexed { index, book ->
                    val place = Modifier.onGloballyPositioned { places[book.id] = it.positionInParent().x to it.size.width }
                    ReaderTab(book, selected = book.id == reading, detail, titleRoom, first = index == 0, place)
                }
            }
        }
        if (hidden.second > 0) TabsArrow(hidden.second, before = false) { move(1) }
    }
}

/** How much of the row's width is kept for what stands before the book being read, in one with room for it. */
private const val PEEK = .12f

/**
 * How many of the [tabs], each its left edge and width, lie out of sight before and after the
 * [room] shown from [scrolled] on. One of which half or more is hidden counts as out of sight.
 */
internal fun hiddenTabs(tabs: List<Pair<Float, Int>>, scrolled: Int, room: Int): Pair<Int, Int> {
    if (room <= 0) return 0 to 0
    val middles = tabs.map { (left, width) -> left + width / 2f }
    return middles.count { it < scrolled } to middles.count { it > scrolled + room }
}

@Composable
private fun TabsArrow(count: Int, before: Boolean, onMove: () -> Unit) {
    val label = tr(if (before) "Önceki" else "Sonraki")
    val rule = ruleColour()
    Box(
        Modifier
            .widthIn(min = 44.dp)
            .height(48.dp)
            .padding(horizontal = 6.dp)
            .testTag(if (before) "reader-tabs-before" else "reader-tabs-after")
            // A rule on the row's side: the arrow stands beside the tabs, it is not one of them.
            .drawBehind {
                val x = if (before) size.width - 1.dp.toPx() else 0f
                drawRect(rule, Offset(x, 8.dp.toPx()), Size(1.dp.toPx(), size.height - 16.dp.toPx()))
            }
            .semantics { contentDescription = "$label: $count" }
            .combinedClickable(interactionSource = null, indication = eInkPress(), role = Role.Button, onClick = onMove),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (before) "‹ $count" else "$count ›", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun ReaderTab(book: DemoBook, selected: Boolean, detail: String, titleRoom: Dp, first: Boolean, modifier: Modifier) {
    val dispatch = LocalDispatch.current
    val close = "${tr("Kapat")}: ${book.t}"
    // A title cut short is shown whole while the tab is held.
    var whole by remember { mutableStateOf(false) }
    val line = io.github.zaryob.fumiha.core.ui.chosenLine(2.dp)
    val lineColor = io.github.zaryob.fumiha.core.ui.Accent
    // On a tablet the open book's tab lies on its cloth, and thin lines of the cloth part the others.
    val cloth = openTabCloth()
    // There a closed book is told by a stripe in its own colour, with its name in smaller type beside it.
    // On black-and-white e-ink a pale cloth such as saffron fades into the paper, so use secondary ink.
    val stripe = if (cloth != null && !selected) {
        if (io.github.zaryob.fumiha.core.ui.drawsColour) bookCloth(book.id).color else io.github.zaryob.fumiha.core.ui.InkSecondary
    } else null
    val width = if (selected) titleRoom else if (stripe != null) StripedTitle else 132.dp
    val ink = if (selected && cloth != null) cloth.words else Ink
    // On e-ink the open tab is a cell like the others, and keeps a cell's own edges.
    val onCloth = selected && cloth != null && !LocalEInk.current
    val parting = if (cloth != null) lineColor else Ink
    val eInk = LocalEInk.current
    MirroredRow(
        if (eInk) modifier.fillMaxHeight().eInkCell(selected && cloth == null, paper = if (selected && cloth != null) cloth.color else Paper)
        else modifier.height(52.dp).then(
            if (selected && cloth != null) Modifier.clothTab(cloth)
            else if (first) Modifier else Modifier.drawBehind {
                drawRect(parting.copy(alpha = .35f), Offset(0f, 12.dp.toPx()), Size(1.dp.toPx(), size.height - 24.dp.toPx()))
            },
        ),
    ) {
        Column(
            Modifier
                .height(52.dp)
                .widthIn(min = 64.dp)
                .semantics { this.selected = selected; contentDescription = book.t }
                .combinedClickable(
                    interactionSource = null, indication = eInkPress(), role = Role.Tab,
                    onLongClick = { whole = true },
                ) { if (!selected) dispatch("open:${book.id}") }
                .then(if (stripe != null) Modifier.tabStripe(stripe) else Modifier)
                .padding(
                    start = if (stripe != null || onCloth) TabTitleEdge else 10.dp,
                    end = if (selected) 2.dp else if (stripe != null) 8.dp else 10.dp,
                ),
            verticalArrangement = Arrangement.Center,
        ) {
            if (whole) Popup(onDismissRequest = { whole = false }) {
                Text(
                    book.t,
                    Modifier.widthIn(max = 320.dp).raisedBox().padding(horizontal = 12.dp, vertical = 8.dp),
                    color = Ink, fontFamily = TitleFont, fontSize = 16.sp, lineHeight = 21.sp,
                )
            }
            Text(
                book.t,
                Modifier.widthIn(max = width).then(if (selected) (if (cloth != null) Modifier else Modifier.bottomRule(line, lineColor)).padding(bottom = line) else Modifier),
                color = ink,
                fontFamily = TitleFont,
                fontWeight = if (selected) FontWeight.Bold else buttonWeight(if (stripe != null) FontWeight.SemiBold else FontWeight.Normal),
                fontSize = if (selected) 16.sp else if (stripe != null) 13.sp else 14.sp,
                lineHeight = if (selected) 20.sp else if (stripe != null) 16.sp else 17.sp,
                maxLines = if (selected) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (selected && detail.isNotEmpty()) Text(
                detail, Modifier.widthIn(max = width), color = ink, fontSize = 12.sp, lineHeight = 15.sp,
                fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected) Box(
            (if (eInk) Modifier.width(EInkTouch).fillMaxHeight().eInkCell(ink = ink, paper = null) else Modifier.padding(end = if (onCloth) 3.dp else 0.dp).size(44.dp, 48.dp))
                .semantics { contentDescription = close }
                .action("tabclose:${book.id}", role = Role.Button),
            contentAlignment = Alignment.Center,
        ) { Icon("close", Modifier.size(if (eInk) 24.dp else 14.dp), ink) }
    }
}
