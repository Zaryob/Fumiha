package io.github.zaryob.fumiha.reader

import io.github.zaryob.fumiha.core.ui.WholeTitle
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.risesFromFoot
import io.github.zaryob.fumiha.core.ui.paleCloth
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.InkTertiary
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.TitleFont
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.footLine
import io.github.zaryob.fumiha.core.ui.rememberSlidingMark
import io.github.zaryob.fumiha.core.ui.roundCornerRoom
import io.github.zaryob.fumiha.core.ui.slidingMark
import io.github.zaryob.fumiha.core.ui.slidingMarkRow
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.core.ui.eInkCell
import io.github.zaryob.fumiha.core.ui.eInkCells
import io.github.zaryob.fumiha.core.ui.buttonWeight
import io.github.zaryob.fumiha.core.ui.eInkTouchSize
import io.github.zaryob.fumiha.core.ui.buttonGap
import io.github.zaryob.fumiha.core.ui.EInkSwitch
import io.github.zaryob.fumiha.core.ui.LeadsOn
import io.github.zaryob.fumiha.core.ui.eInkPress
import io.github.zaryob.fumiha.core.ui.LocalEInk
import io.github.zaryob.fumiha.reader.resources.*
import org.jetbrains.compose.resources.stringResource

// What the phone's notebook screens are put together from. A tablet and e-ink have none of it.

/** A touch without a mark of its own but on e-ink, as the rows and words of these screens take it. */
@Composable
internal fun Modifier.phoneTap(enabled: Boolean = true, role: Role = Role.Button, onClick: () -> Unit): Modifier =
    clickable(interactionSource = null, indication = eInkPress(), enabled = enabled, role = role, onClick = onClick)

/** The head of a page: the way back before its name, or the cross after it. */
@Composable
internal fun PhoneNotebookHead(title: String, back: (() -> Unit)? = null, close: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = if (back == null) 20.dp else 6.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(buttonGap(6.dp)),
    ) {
        if (back != null) PhoneSignButton("back", stringResource(Res.string.scrap_back), onClick = back)
        if (LocalEInk.current) WholeTitle(
            title, TextStyle(fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.4).sp, fontWeight = FontWeight.Black, fontFamily = TitleFont), Modifier.weight(1f),
        ) else Text(title, Modifier.weight(1f), color = Ink, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.4).sp,
            fontWeight = FontWeight.Black, fontFamily = TitleFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
        actions()
        if (close != null) PhoneSignButton("close", stringResource(Res.string.scrap_close), onClick = close)
    }
}

/** A sign alone that is a button. */
@Composable
internal fun PhoneSignButton(
    icon: String, label: String, modifier: Modifier = Modifier,
    /** Whether it stands alone; inside a field it has no frame of its own on e-ink. */
    alone: Boolean = true,
    onClick: () -> Unit,
) {
    Box(modifier.size(48.dp).semantics { contentDescription = label }.then(if (alone) Modifier.eInkAlone() else Modifier).phoneTap(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, Modifier.size(20.dp), Ink)
    }
}

/** A button at the foot of a page or a sheet: on the grey plane, or filled where it is the one to press. */
@Composable
internal fun PhoneNotebookButton(
    label: String, modifier: Modifier = Modifier, icon: String? = null, filled: Boolean = false, enabled: Boolean = true, onClick: () -> Unit,
) {
    val ink = if (!enabled) InkSecondary else if (filled) Paper else Ink
    Row(
        modifier.heightIn(min = 52.dp).background(if (filled && enabled) Ink else PaperTint).eInkAlone(disabled = !enabled, main = filled).phoneTap(enabled, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, Modifier.size(20.dp), ink)
        Text(label, color = ink, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = if (filled) FontWeight.ExtraBold else FontWeight.Bold,
            fontFamily = UiFont, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** What stays at the foot of a page while the rest scrolls under its edge. */
@Composable
internal fun PhoneNotebookFoot(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().risenEdge().background(Paper).consumeBackgroundTaps().padding(bottom = roundCornerRoom()), content = content)
}

/** The buttons of a foot or a sheet, sharing the width. */
@Composable
internal fun PhoneButtonRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

/** A sheet risen from the foot of the screen, inside a [FootSheet]; a touch anywhere else puts it away. */
@Composable
internal fun PhoneNotebookSheet(tag: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    PlatformBackHandler(showsBeneath = true, onBack = close)
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().phoneTap(onClick = close))
        Column(
            Modifier.align(Alignment.BottomCenter).risesFromFoot().fillMaxWidth().imePadding().risenEdge().background(Paper).consumeBackgroundTaps()
                .verticalScroll(rememberScrollState()).padding(bottom = roundCornerRoom()).testTag(tag),
            content = content,
        )
    }
}

/** The name of a sheet and the cross that shuts it. */
@Composable
internal fun PhoneSheetHead(title: String, close: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 20.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = Ink, fontSize = 20.sp, lineHeight = 25.sp, letterSpacing = (-0.2).sp,
            fontWeight = FontWeight.ExtraBold, fontFamily = TitleFont, maxLines = 2, overflow = TextOverflow.Ellipsis)
        PhoneSignButton("close", stringResource(Res.string.scrap_close), onClick = close)
    }
}

/**
 * One row of a sheet or a page: its sign, what it does or names, what stands under that, the
 * [value] it has now, and an arrow where it leads further. The chosen one of a list lies on a wash
 * of the book's colour with a tick at its end.
 */
@Composable
internal fun PhoneNotebookRow(
    label: String, modifier: Modifier = Modifier, icon: String? = null, note: String = "", value: String = "", leads: Boolean = false,
    chosen: Boolean = false, last: Boolean = false, onClick: () -> Unit,
) {
    val accent = Accent
    Row(
        modifier.fillMaxWidth().heightIn(min = 58.dp)
            .then(if (chosen) Modifier.background(paleCloth(accent)).drawBehind { drawRect(accent, size = Size(5.dp.toPx(), size.height)) } else Modifier)
            .then(if (last) Modifier else Modifier.bottomRule(1.dp, Hairline))
            .semantics { if (chosen) selected = true }
            .phoneTap(onClick = onClick).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (icon != null) Icon(icon, Modifier.size(23.dp), Ink)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, color = Ink, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = if (chosen) FontWeight.Bold else FontWeight.SemiBold,
                fontFamily = UiFont, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (note.isNotEmpty()) Text(note, color = Ink, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal,
                fontFamily = UiFont, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (value.isNotEmpty()) Text(value, color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal, fontFamily = UiFont,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (leads) LeadsOn { Text("›", color = Ink, fontSize = 18.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, fontFamily = UiFont) }
        if (chosen) Icon("done", Modifier.size(22.dp), Ink)
    }
}

/** One of a few, side by side on a grey plane. */
internal class PhonePart(val label: String, val chosen: Boolean, val tag: String, val pick: () -> Unit)

/** A choice of a few under its own name. */
@Composable
internal fun PhonePartRow(heading: String, parts: List<PhonePart>, last: Boolean = false) {
    val accent = Accent
    Column(
        Modifier.fillMaxWidth().then(if (last) Modifier else Modifier.bottomRule(1.dp, Hairline)).padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 13.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (heading.isNotEmpty()) Text(heading, color = Ink, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
        val mark = rememberSlidingMark(parts.firstOrNull { it.chosen }?.tag, of = parts.map { it.tag })
        Row(Modifier.fillMaxWidth().background(PaperTint).slidingMarkRow(mark).eInkCells().height(IntrinsicSize.Min)) {
            parts.forEach { part ->
                Box(
                    Modifier.weight(1f).fillMaxHeight().heightIn(min = eInkTouchSize(46.dp))
                        .slidingMark(mark, part.tag, part.chosen) {
                            drawRect(Paper)
                            drawRect(paleCloth(accent))
                            footLine(accent, 4.dp)
                        }
                        .eInkCell(part.chosen)
                        .testTag(part.tag).semantics { selected = part.chosen }.phoneTap(onClick = part.pick).padding(horizontal = 4.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(part.label, color = Ink, fontSize = 15.sp, lineHeight = 18.sp, fontFamily = UiFont, textAlign = TextAlign.Center,
                        fontWeight = if (part.chosen) FontWeight.ExtraBold else buttonWeight(FontWeight.Medium), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Something that is on or off, with a switch that fills with the book's colour while it is on. */
@Composable
internal fun PhoneNotebookSwitch(label: String, on: Boolean, tag: String, last: Boolean = false, onChange: (Boolean) -> Unit) {
    val fill = if (on) Accent else InkTertiary
    Row(
        Modifier.fillMaxWidth().heightIn(min = 58.dp).then(if (last) Modifier else Modifier.bottomRule(1.dp, Hairline)).testTag(tag)
            .semantics { stateDescription = if (on) "on" else "off" }
            .phoneTap(role = Role.Switch) { onChange(!on) }.padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(label, Modifier.weight(1f), color = Ink, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
        if (LocalEInk.current) EInkSwitch(on) else Canvas(Modifier.size(width = 50.dp, height = 30.dp)) {
            drawRoundRect(fill, cornerRadius = CornerRadius(size.height / 2))
            val middle = size.height / 2
            drawCircle(Color.White, middle - 3.dp.toPx(), Offset(if (on) size.width - middle else middle, middle))
        }
    }
}

/** A name to type on the grey plane, with the cross that empties it. */
@Composable
internal fun PhoneNameField(name: String, onName: (String) -> Unit, tag: String, modifier: Modifier = Modifier, focused: Boolean = false, onDone: () -> Unit = {}) {
    Row(modifier.heightIn(min = 52.dp).background(PaperTint).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            NameInput(name, { onName(it.take(NOTEBOOK_NAME_LENGTH)) }, stringResource(Res.string.scrap_notebook_name), tag, focused, onDone, Modifier.fillMaxWidth())
        }
        if (name.isNotEmpty()) PhoneSignButton("close", stringResource(Res.string.scrap_name_clear), alone = false) { onName("") }
        else Spacer(Modifier.width(14.dp))
    }
}
