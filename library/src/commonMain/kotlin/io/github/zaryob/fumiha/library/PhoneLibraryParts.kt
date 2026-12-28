package io.github.zaryob.fumiha.library

import io.github.zaryob.fumiha.core.ui.HeadButton
import io.github.zaryob.fumiha.library.resources.*
import io.github.zaryob.fumiha.core.ui.WholeTitle
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import io.github.zaryob.fumiha.core.ui.paleCloth
import io.github.zaryob.fumiha.core.ui.phoneLayout
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.EdgeReach
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.InkTertiary
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.SlidingMark
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.core.ui.clearOfHomeBar
import io.github.zaryob.fumiha.core.ui.drawIntoEdges
import io.github.zaryob.fumiha.core.ui.intoEdges
import io.github.zaryob.fumiha.core.ui.pressTone
import io.github.zaryob.fumiha.core.ui.rememberSlidingMark
import io.github.zaryob.fumiha.core.ui.risenEdge
import io.github.zaryob.fumiha.core.ui.slidingMark
import io.github.zaryob.fumiha.core.ui.slidingMarkRow
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.core.ui.eInkCell
import io.github.zaryob.fumiha.core.ui.buttonWeight
import io.github.zaryob.fumiha.core.ui.buttonGap
import io.github.zaryob.fumiha.core.ui.EInkSwitch
import io.github.zaryob.fumiha.core.ui.LeadsOn
import io.github.zaryob.fumiha.core.ui.LocalEInk
import kotlin.math.ceil

/*
 * What the phone's library screens are built from: their heads, rows, buttons and boxes to type in.
 */

/**
 * A phone, e-ink or not, held either way. The library has screens of its own there; a tablet keeps
 * the ones it has. [phoneLibraryOnSide] tells it lying down.
 */
@Composable
internal fun phoneLibrary(): Boolean = phoneLayout()

/** Text in the app's own face, with its size and the height of its line. */
@Composable
internal fun PhoneLibText(
    text: String,
    size: Number,
    line: Int,
    weight: FontWeight,
    modifier: Modifier = Modifier,
    color: Color = Ink,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    spacing: Double = 0.0,
    /** A book's own words, set in a serif. */
    quote: Boolean = false,
) {
    Text(
        text, modifier, color = color, fontSize = size.toFloat().sp, lineHeight = line.sp, fontWeight = weight,
        fontFamily = if (quote) FontFamily.Serif else UiFont, letterSpacing = spacing.sp, maxLines = maxLines, minLines = minLines, overflow = TextOverflow.Ellipsis,
    )
}

/** A picture alone that can be touched, with what it does said for those who hear the screen. */
@Composable
internal fun PhoneLibIconButton(icon: String, label: String, action: String, size: Dp = 22.dp, tag: String = "") {
    Box(
        Modifier.size(48.dp).then(if (tag.isEmpty()) Modifier else Modifier.testTag(tag)).semantics { contentDescription = label }
            .eInkAlone().action(action, role = Role.Button),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, Modifier.size(size), Ink) }
}

/** The arrow after a word that opens a list: a character of the word's own size, and a drawn sign on e-ink. */
@Composable
internal fun PhoneOpensWord(word: String, weight: FontWeight) {
    if (!LocalEInk.current) return PhoneLibText("$word ⌄", 15, 18, weight, maxLines = 1)
    MirroredRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PhoneLibText(word, 15, 18, FontWeight.Bold, maxLines = 1)
        Icon("down", Modifier.size(20.dp), Ink)
    }
}

/** The type of a page's name, as [PhoneLibText] sets it. */
@Composable
internal fun phoneTitle(size: Int, line: Int, weight: FontWeight, spacing: Double = 0.0) =
    TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, fontFamily = UiFont, letterSpacing = spacing.sp)

/** A page's name beside buttons; on e-ink, where those have frames, in smaller type rather than cut. */
@Composable
internal fun PhoneHeadTitle(text: String, size: Int, line: Int, weight: FontWeight, modifier: Modifier, spacing: Double = 0.0) =
    if (LocalEInk.current) WholeTitle(text, phoneTitle(size, line, weight, spacing), modifier)
    else PhoneLibText(text, size, line, weight, modifier, maxLines = 1, spacing = spacing)

/** The way to add a book, in an e-ink head. */
@Composable
internal fun addButton(word: String) = HeadButton(word, word, "home-add", plus = true, Modifier.action("sheet:add", role = Role.Button))

/** The open books, in an e-ink head. */
@Composable
internal fun openButton(count: Int) = HeadButton(
    stringResource(Res.string.phone_lib_open_count, count), pluralStringResource(Res.plurals.phone_lib_open_about, count, count), "home-open", plus = false,
    Modifier.action("sheet:open", role = Role.Button),
)

/** Which books are shown and how, in an e-ink head. */
@Composable
internal fun sourceButton(word: String) = HeadButton(word, word, "home-source", plus = false, Modifier.action("sheet:source", role = Role.Button))

/** A word in a page's head that does one thing. */
@Composable
internal fun PhoneLibHeadWord(label: String, action: String) {
    Box(Modifier.height(48.dp).eInkAlone().action(action, role = Role.Button).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        PhoneLibText(label, 15, 18, FontWeight.Bold, maxLines = 1)
    }
}

/** The head of a page that is shut with a cross: its name in heavy type, and what is done with the whole of it. */
@Composable
internal fun PhoneCloseHead(title: String, close: String, actions: @Composable () -> Unit = {}) {
    MirroredRow(Modifier.fillMaxWidth().height(60.dp).padding(start = 20.dp, end = 6.dp), horizontalArrangement = Arrangement.spacedBy(buttonGap(6.dp))) {
        PhoneHeadTitle(title, 24, 30, FontWeight.Black, Modifier.weight(1f), spacing = -0.4)
        actions()
        PhoneLibIconButton("close", tr("Kapat"), close, tag = "phone-close")
    }
}

/** The head of a page that leads back to the one it was opened from. */
@Composable
internal fun PhoneBackHead(title: String, back: String, heavy: Boolean = false, note: String = "", size: Number = 24, ruled: Boolean = false) {
    MirroredRow(
        Modifier.fillMaxWidth().height(60.dp).then(if (ruled) Modifier.bottomRule(1.dp, Hairline) else Modifier).padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PhoneLibIconButton("back", tr("Geri"), back, tag = "phone-back")
        PhoneLibText(title, size, 30, if (heavy) FontWeight.Black else FontWeight.ExtraBold, Modifier.weight(1f), maxLines = 1,
            spacing = if (heavy) -0.4 else 0.0)
        if (note.isNotEmpty()) PhoneLibText(note, 15, 18, FontWeight.Normal, Modifier.padding(end = 12.dp), maxLines = 1)
    }
}

/** What is on or off, as a switch that fills with the book's colour while it is on. */
@Composable
internal fun PhoneSwitch(on: Boolean) {
    if (LocalEInk.current) return EInkSwitch(on)
    val fill = if (on) Accent else InkTertiary
    Canvas(Modifier.size(width = 50.dp, height = 30.dp)) {
        drawRoundRect(fill, cornerRadius = CornerRadius(size.height / 2))
        drawCircle(Color.White, 12.dp.toPx(), Offset(if (on) size.width - size.height / 2 else size.height / 2, size.height / 2))
    }
}

/**
 * One row of a phone's list: a picture, its words with a line under them, and at its end what it
 * holds and the mark that it leads on. The chosen one lies on the book's colour.
 */
@Composable
internal fun PhoneLibRow(
    label: String,
    action: String,
    modifier: Modifier = Modifier,
    icon: String? = null,
    note: String = "",
    value: String = "",
    height: Dp = 54.dp,
    chosen: Boolean = false,
    leads: Boolean = true,
    /** A switch in the place of the mark; null where the row is not one. */
    on: Boolean? = null,
    last: Boolean = false,
    weight: FontWeight = FontWeight.SemiBold,
    onClick: (() -> Unit)? = null,
    lead: (@Composable () -> Unit)? = null,
) {
    val line = Accent
    val touch = if (onClick == null) Modifier.action(action, role = if (on == null) Role.Button else Role.Switch)
    else Modifier.clickable(interactionSource = null, indication = pressTone(), role = if (on == null) Role.Button else Role.Switch, onClick = onClick)
    MirroredRow(
        modifier.fillMaxWidth().heightIn(min = height)
            .then(if (last) Modifier else Modifier.bottomRule(1.dp, Hairline))
            .then(if (chosen) Modifier.drawBehind {
                drawRect(paleCloth(line))
                drawRect(line, size = Size(5.dp.toPx(), size.height))
            } else Modifier)
            .semantics { if (chosen || on == true) selected = true }
            .then(touch)
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (lead != null) lead() else if (icon != null) Icon(icon, Modifier.size(23.dp), Ink)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            PhoneLibText(label, 16, 21, if (chosen) FontWeight.Bold else weight, maxLines = 2)
            if (note.isNotEmpty()) PhoneLibText(note, 13, 18, FontWeight.Normal, maxLines = 3)
        }
        if (value.isNotEmpty()) PhoneLibText(value, 15, 18, FontWeight.Normal, maxLines = 1)
        when {
            on != null -> PhoneSwitch(on)
            chosen -> Icon("done", Modifier.size(22.dp), Ink)
            leads -> LeadsOn { PhoneLibText("›", 18, 18, FontWeight.Medium) }
        }
    }
}

/** A button at the foot of a page or a sheet: on the grey plane, or filled where it is the one thing to do. */
@Composable
internal fun PhoneButton(
    label: String, action: String, modifier: Modifier = Modifier, icon: String? = null, filled: Boolean = false, disabled: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val ink = if (disabled) InkSecondary else if (filled) Paper else Ink
    val touch = if (onClick == null) Modifier.action(action, enabled = !disabled, role = Role.Button)
    else Modifier.clickable(interactionSource = null, indication = pressTone(), enabled = !disabled, role = Role.Button, onClick = onClick)
    MirroredRow(
        modifier.height(52.dp).background(if (filled && !disabled) Ink else PaperTint).eInkAlone(disabled = disabled, main = filled).then(touch).padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, Modifier.size(20.dp), ink)
        PhoneLibText(label, 16, 18, if (filled) FontWeight.ExtraBold else FontWeight.Bold, color = ink, maxLines = 1)
    }
}

/** The buttons in a row, as they stand at the end of a sheet. */
@Composable
internal fun PhoneButtonRow(modifier: Modifier = Modifier, buttons: @Composable RowScope.() -> Unit) {
    MirroredRow(modifier.fillMaxWidth().padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), content = buttons)
}

/** The foot of a page, lying over the list whose last rows go under its edge. */
@Composable
internal fun PhoneFoot(buttons: @Composable RowScope.() -> Unit) {
    PhoneButtonRow(Modifier.risenEdge().background(Paper).clearOfHomeBar(), buttons)
}

/** What a page says when it has nothing to list: a sentence in large type, one under it, and what can be done. */
@Composable
internal fun PhoneSaying(
    title: String, hint: String, modifier: Modifier = Modifier,
    /** How far above the middle it stands; less where a bar or a foot already takes room under it. */
    lift: Dp = 26.dp,
    more: @Composable () -> Unit = {},
) {
    Column(modifier.padding(start = 32.dp, end = 32.dp, bottom = lift), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
        PhoneLibText(title, 21, 27, FontWeight.Bold)
        if (hint.isNotEmpty()) PhoneLibText(hint, 15, 22, FontWeight.Normal)
        more()
    }
}

/**
 * A box to type in on the grey plane, with a line in the book's colour under it while it is typed
 * in, and a cross that empties it.
 */
@Composable
internal fun PhoneField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    icon: String? = "search",
    /** Ready to type in as soon as it is shown. */
    focused: Boolean = false,
    height: Dp = 52.dp,
    ime: ImeAction = ImeAction.Search,
    onDone: () -> Unit = {},
) {
    val focus = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    val line = Accent
    val clear = tr("Temizle")
    var typing by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    if (focused) LaunchedEffect(Unit) { requester.requestFocus() }
    fun take(next: TextFieldValue) {
        val changed = next.text != input.text
        input = next
        if (changed) onChange(next.text)
    }
    val style = TextStyle(color = Ink, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
    BasicTextField(
        input, ::take,
        modifier.fillMaxWidth().height(height).focusRequester(requester).onFocusChanged { typing = it.isFocused }.background(PaperTint)
            .drawBehind { if (typing) drawRect(line, Offset(0f, size.height - 4.dp.toPx()), Size(size.width, 4.dp.toPx())) }
            .semantics { contentDescription = label },
        textStyle = style,
        cursorBrush = SolidColor(Ink),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ime),
        keyboardActions = KeyboardActions(onSearch = { onDone(); focus.clearFocus() }, onDone = { onDone(); focus.clearFocus() }),
        decorationBox = { inner ->
            MirroredRow(Modifier.fillMaxSize().padding(start = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (icon != null) Icon(icon, Modifier.size(20.dp), Ink)
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (input.text.isEmpty()) PhoneLibText(label, 17, 24, FontWeight.Normal, color = InkSecondary, maxLines = 1)
                    inner()
                }
                if (input.text.isNotEmpty()) Box(
                    Modifier.size(44.dp, height).testTag("query-clear").semantics { contentDescription = clear }
                        .clickable(interactionSource = null, indication = pressTone(), role = Role.Button) { take(TextFieldValue("")) },
                    contentAlignment = Alignment.Center,
                ) { Icon("close", Modifier.size(18.dp), Ink) }
                else Spacer(Modifier.width(4.dp))
            }
        },
    )
}

/** The waves woven into a field of cloth: rows of round scales, each lying over the one above it. They go on as far past the field as it [reach]es. */
private fun DrawScope.clothWaves(cloth: Color, thread: Color, reach: EdgeReach) {
    val wide = 44.dp.toPx()
    val step = 11.dp.toPx()
    val line = Stroke(1.32.dp.toPx())
    // Thin and faint on the cloth: the words stand on it.
    val faint = thread.copy(alpha = 0.13f)
    var row = -ceil(reach.top / step).toInt()
    val before = ceil(reach.left / wide) * wide
    while (row * step - wide / 2 <= size.height + reach.bottom) {
        var x = (if (row % 2 == 0) 0f else wide / 2) - before
        while (x - wide / 2 <= size.width + reach.right) {
            val centre = Offset(x, row * step)
            drawCircle(cloth, wide / 2, centre)
            for (ring in listOf(22f, 14.96f, 7.92f)) drawCircle(faint, ring.dp.toPx(), centre, style = line)
            x += wide
        }
        row++
    }
}

/** The ground of a book's own colour, with the waves woven into it. Beside an iPhone's camera it goes on to the edge of the screen. */
internal fun Modifier.wovenCloth(cloth: Color, thread: Color): Modifier = drawIntoEdges { reach ->
    clipRect(-reach.left, -reach.top, size.width + reach.right, size.height + reach.bottom) {
        drawRect(cloth, Offset(-reach.left, -reach.top), Size(size.width + reach.left + reach.right, size.height + reach.top + reach.bottom))
        clothWaves(cloth, thread, reach)
    }
}.clipToBounds()

/** A page that takes the whole screen from what is behind it. */
@Composable
internal fun PhonePage(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(modifier.fillMaxSize().intoEdges(Paper).background(Paper), content = content)
}

/** The mark on a cover while books are being chosen: an empty box, or one filled with the book's colour. */
@Composable
internal fun PhoneChosenBox(chosen: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier.size(30.dp).then(if (chosen) Modifier.background(Accent) else Modifier.background(Paper).border(1.5.dp, InkSecondary)),
        contentAlignment = Alignment.Center,
    ) { if (chosen) Icon("done", Modifier.size(23.dp), Color.White) }
}

/** One of the ways between the library's own pages: its picture, its word, and what a touch on it does. */
internal class PhoneHomeWay(val icon: String, val label: String, val chosen: Boolean, val onTouch: () -> Unit)

/** The library, the notebooks, search, and everything used less often. */
@Composable
internal fun phoneHomeWays(chosen: String): List<PhoneHomeWay> {
    val dispatch = LocalDispatch.current
    // Tapping the one that is open does nothing, except for the library, whose long page goes back to its top.
    return listOf(
        PhoneHomeWay("books", tr("Kitaplık"), chosen == "library") { if (chosen == "library") shelfToTop() else dispatch("lib") },
        PhoneHomeWay("notes", tr("Defterler"), chosen == "notes") { if (chosen != "notes") dispatch("notesIndex") },
        PhoneHomeWay("search", tr("Ara"), chosen == "search") { if (chosen != "search") dispatch("go:search") },
        PhoneHomeWay("menu", tr("Diğer"), chosen == "more") {
            if (chosen != "more") {
                // It is a page of the library's, whichever screen it is asked for from.
                if (chosen != "library") dispatch("lib")
                dispatch("sheet:home")
            }
        },
    )
}

/** The bar along a phone's foot. */
@Composable
internal fun PhoneHomeBar(chosen: String) {
    val ways = phoneHomeWays(chosen)
    val mark = rememberSlidingMark(ways.firstOrNull { it.chosen }?.icon)
    MirroredRow(Modifier.fillMaxWidth().risenEdge().background(Paper).height(64.dp).slidingMarkRow(mark).testTag("phone-home-bar")) {
        ways.forEach { PhoneHomeTab(mark, it.icon, it.label, it.chosen, it.onTouch) }
    }
}

@Composable
private fun RowScope.PhoneHomeTab(mark: SlidingMark, icon: String, label: String, chosen: Boolean, onClick: () -> Unit) {
    val line = Accent
    Column(
        Modifier.weight(1f).fillMaxHeight()
            .semantics { selected = chosen }
            .eInkCell()
            .then(if (LocalEInk.current && chosen) Modifier.background(paleCloth(line)) else Modifier)
            .clickable(interactionSource = null, indication = pressTone(), role = Role.Tab, onClick = onClick)
            .slidingMark(mark, icon, chosen) {
                drawRect(line, Offset(16.dp.toPx(), 0f), Size(size.width - 32.dp.toPx(), 4.dp.toPx()))
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, Modifier.size(24.dp), Ink)
        PhoneLibText(label, 13, 16, if (chosen) FontWeight.Bold else buttonWeight(FontWeight.Medium), maxLines = 1)
    }
}
