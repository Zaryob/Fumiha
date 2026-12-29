package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.ChosenClothLine
import io.github.zaryob.fumiha.core.ui.FootSheet
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.HairlineStrong
import io.github.zaryob.fumiha.core.ui.HighlightAmber
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.LocalDispatch
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.PaperLift
import io.github.zaryob.fumiha.core.ui.PaperTint
import io.github.zaryob.fumiha.core.ui.SlidingMark
import io.github.zaryob.fumiha.core.ui.T
import io.github.zaryob.fumiha.core.ui.TitleFont
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.WholeWords
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.clothGround
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.currentLook
import io.github.zaryob.fumiha.core.ui.highlightGrey
import io.github.zaryob.fumiha.core.ui.highlightsInGrey
import io.github.zaryob.fumiha.core.ui.paleCloth
import io.github.zaryob.fumiha.core.ui.phoneLayout
import io.github.zaryob.fumiha.core.ui.pressTone
import io.github.zaryob.fumiha.core.ui.rememberSlidingMark
import io.github.zaryob.fumiha.core.ui.slidingMark
import io.github.zaryob.fumiha.core.ui.slidingMarkRow
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.ownTouchZones
import io.github.zaryob.fumiha.state.replacesOwnTouchZones
import io.github.zaryob.fumiha.state.touchZonePreset
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

/*
 * Where a touch on the page does what. The nine zones are drawn as a map on which neighbours that do
 * the same are one area. A phone shows the map as a small phone and gives the choice for a zone a
 * page of its own; a tablet has the map across the screen and the choice under it.
 */

private val zoneNames = listOf(
    Res.string.reader_zone_top_left, Res.string.reader_zone_top, Res.string.reader_zone_top_right,
    Res.string.reader_zone_left, Res.string.reader_zone_middle, Res.string.reader_zone_right,
    Res.string.reader_zone_bottom_left, Res.string.reader_zone_bottom, Res.string.reader_zone_bottom_right,
)

/** The sign of each thing a zone can do, in the order a phone lists them. */
internal val zoneSigns = linkedMapOf(
    "menu" to "menu", "next" to "right", "prev" to "left", "nextch" to "nextch", "prevch" to "prevch",
    "goto" to "goto", "backpos" to "undo", "toc" to "toc", "bm" to "bookmark", "notebook" to "notes",
    "tts" to "speak", "fplus" to "fplus", "fminus" to "fminus", "refresh" to "refresh", "none" to "nohand",
)

/** The ready-made layouts and the reader's own, with their names. */
private val zoneLayouts = listOf("classic" to "Klasik", "one" to "Tek el", "all" to "Hep ileri", "custom" to "Özel")

/** What the picture of the reader's own layout shows until there is one: the classic one with a corner changed. */

/** The nine zones as the areas they make: neighbours, beside or under each other, that do the same. */
internal fun zoneAreas(zones: List<String>): List<List<Int>> {
    val seen = mutableSetOf<Int>()
    return zones.indices.mapNotNull { first ->
        if (!seen.add(first)) return@mapNotNull null
        val area = mutableListOf(first)
        var next = 0
        while (next < area.size) {
            val at = area[next++]
            listOfNotNull(at - 3, (at - 1).takeIf { at % 3 > 0 }, (at + 1).takeIf { at % 3 < 2 }, at + 3)
                .filter { it in zones.indices && zones[it] == zones[at] && seen.add(it) }
                .forEach(area::add)
        }
        area.sorted()
    }
}

/** The one zone of each area that carries its name: the nearest to the middle, a row counting for more than a column. */
internal fun zoneNameCells(zones: List<String>): Set<Int> =
    zoneAreas(zones).map { area -> area.minBy { 2 * abs(it / 3 - 1) + abs(it % 3 - 1) } }.toSet()

/** The largest map of [shape], its width over its height, that fits in the room there is. */
internal fun zoneMapSize(width: Dp, height: Dp, shape: Float): DpSize = min(height, width / shape).let { DpSize(it * shape, it) }

@Composable
internal fun ZonesScreen(state: UiState, modifier: Modifier) {
    val selected = (state.value("zsel") as? Number)?.toInt()?.takeIf { it in zoneNames.indices }
    val zones = state.strings("zones")
    Box(modifier.fillMaxSize().background(Paper).testTag("reader-zones")) {
        when {
            !phoneLayout() -> TabletZones(state, zones, selected)
            selected == null -> PhoneZones(state, zones)
            else -> PhoneZoneActions(state, zones, selected)
        }
        OwnZonesQuestion(asked = selected != null && state.s("zask").isNotEmpty())
    }
}

/** Asks before a change to a ready-made layout takes the place of the reader's own one. */
@Composable
private fun OwnZonesQuestion(asked: Boolean) {
    val dispatch = LocalDispatch.current
    val title = stringResource(Res.string.reader_zones_own_title)
    val body = stringResource(Res.string.reader_zones_own_body)
    val replace = stringResource(Res.string.reader_zones_own_replace)
    if (phoneLayout()) FootSheet(asked) {
        PhoneNotebookQuestion(title, body, replace, "zones-own", close = { dispatch("zask:no") }) {
            dispatch("zask:yes")
            // As after any other choice, the map shows what has become of it.
            dispatch("back")
        }
    } else if (asked) Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = .25f))
            .clickable(interactionSource = null, indication = null) { dispatch("zask:no") },
        contentAlignment = Alignment.Center,
    ) {
        ReaderQuestionCard(title, body, Modifier.consumeBackgroundTaps().testTag("zones-own-card")) {
            T(stringResource(Res.string.scrap_cancel), "zask:no")
            T(replace, "zask:yes", primary = true)
        }
    }
}

/** What [key] is called: a phone has room for whole phrases, one under the other. */
@Composable
private fun zoneActionName(key: String?, phone: Boolean): String = when {
    phone && key == "fplus" -> stringResource(Res.string.reader_zone_larger)
    phone && key == "fminus" -> stringResource(Res.string.reader_zone_smaller)
    phone && key == "refresh" -> stringResource(Res.string.reader_zone_refresh)
    phone && key == "none" -> stringResource(Res.string.reader_zone_nothing)
    else -> tr(zoneActions[key].orEmpty())
}

/** The ground of a zone: turning the page and the menu have a quiet one each, and anything else stands out. */
private fun zoneGround(key: String?, line: Color): Color = when (key) {
    "prev" -> Paper
    "menu" -> PaperTint
    "next" -> paleCloth(line).compositeOver(Paper)
    else -> if (highlightsInGrey) highlightGrey(2, currentLook.dark)
        // Light words stand on it at night, so there it is only a tinge.
        else if (currentLook.dark) HighlightAmber.copy(alpha = .35f).compositeOver(Paper) else HighlightAmber
}

/**
 * The grounds of the nine zones and the lines between them, [line] wide where two zones differ. Where
 * they do the same, [dashed] parts them with a thin broken line.
 */
@Composable
private fun ZoneFields(zones: List<String>, line: Dp, dashed: Dp?, modifier: Modifier, marked: Int? = null, frame: Dp? = null) {
    val colour = Accent
    Canvas(modifier) {
        val wide = size.width / 3
        val high = size.height / 3
        fun corner(index: Int) = Offset(index % 3 * wide, index / 3 * high)
        for (index in 0..8) {
            val ground = if (index == marked && frame == null) colour else zoneGround(zones.getOrNull(index), colour)
            drawRect(ground, corner(index), Size(wide, high))
        }
        fun parts(same: Boolean, draw: (from: Offset, to: Offset) -> Unit) {
            for (index in 0..8) {
                val at = corner(index)
                val end = Offset(at.x + wide, at.y + high)
                if (index % 3 < 2 && (zones.getOrNull(index) == zones.getOrNull(index + 1)) == same) draw(Offset(end.x, at.y), end)
                if (index < 6 && (zones.getOrNull(index) == zones.getOrNull(index + 3)) == same) draw(Offset(at.x, end.y), end)
            }
        }
        if (dashed != null) {
            val dashes = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
            parts(same = true) { from, to -> drawLine(HairlineStrong, from, to, dashed.toPx(), pathEffect = dashes) }
        }
        val thick = line.toPx()
        // Half a line longer at both ends, so that two of them close the corner where they meet.
        parts(same = false) { from, to ->
            drawRect(colour, Offset(from.x - thick / 2, from.y - thick / 2), Size(to.x - from.x + thick, to.y - from.y + thick))
        }
        if (marked != null && frame != null) {
            val edge = frame.toPx()
            drawRect(colour, corner(marked) + Offset(edge / 2, edge / 2), Size(wide - edge, high - edge), style = Stroke(edge))
        }
    }
}

/** A layout as a small picture, [marked] filled where one zone is meant. */
@Composable
private fun ZoneSketch(zones: List<String>, width: Dp, height: Dp, marked: Int? = null, line: Dp = 1.5.dp, edge: Dp = 2.dp) {
    val shape = RoundedCornerShape(5.dp)
    Box(Modifier.size(width, height).clip(shape).border(edge, Accent, shape).padding(edge)) {
        ZoneFields(zones, line, null, Modifier.fillMaxSize(), marked)
    }
}

/** The map to touch: the nine zones over their grounds, each area with its sign and its name once. */
@Composable
private fun ZoneMap(
    zones: List<String>, phone: Boolean, line: Dp, dashed: Dp, sign: Dp, gap: Dp, type: Int, leading: Int,
    modifier: Modifier, selected: Int? = null,
) = Box(modifier) {
    ZoneFields(zones, line, dashed, Modifier.fillMaxSize(), selected, frame = 5.2.dp)
    val named = remember(zones) { zoneNameCells(zones) }
    Column(Modifier.fillMaxSize()) {
        repeat(3) { row ->
            Row(Modifier.weight(1f).fillMaxWidth()) {
                repeat(3) { column ->
                    val index = row * 3 + column
                    val key = zones.getOrNull(index)
                    val name = zoneActionName(key, phone)
                    val told = stringResource(zoneNames[index]) + ", " + name
                    Box(
                        Modifier.weight(1f).fillMaxHeight().testTag("zone-map-$index")
                            .semantics { contentDescription = told; this.selected = index == selected }
                            .action("zsel:$index", role = Role.Button),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (index in named) Column(Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(gap)) {
                            Icon(zoneSigns[key].orEmpty(), Modifier.size(sign), Ink)
                            WholeWords(name, Modifier.fillMaxWidth(), fontSize = type, fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center, leading = leading)
                        }
                        // The chosen zone says what it does itself, where its area's name stands in another.
                        else if (index == selected) WholeWords(name, Modifier.fillMaxWidth().padding(horizontal = 8.dp), fontSize = type,
                            fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, leading = leading)
                    }
                }
            }
        }
    }
}

/** The layout [key] as its picture shows it: the reader's own one as it is, once there is one. */
private fun layoutZones(state: UiState, key: String): List<String> =
    if (key == "custom") state.ownTouchZones() else touchZonePreset(key, state.leftHand)

@Composable
private fun PhoneZonesHeading(title: String, end: @Composable () -> Unit = {}) =
    MirroredRow(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val back = tr("Geri")
        Box(Modifier.size(48.dp).semantics { contentDescription = back }.eInkAlone().action("back"), contentAlignment = Alignment.Center) {
            Icon("back", Modifier.size(22.dp), Ink)
        }
        Text(title, Modifier.weight(1f), color = Ink, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.4).sp,
            fontWeight = FontWeight.Black, fontFamily = TitleFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
        end()
    }

@Composable
private fun PhoneZones(state: UiState, zones: List<String>) = Column(Modifier.fillMaxSize()) {
    PhoneZonesHeading(tr("Dokunma bölgeleri"))
    val window = LocalWindowLayout.current
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        // On its side a phone has no height for the layouts under the map: they stand beside it.
        if (window.isShortWindow && window.showsSideBySide) Row(Modifier.fillMaxSize()) {
            val size = zoneMapSize(this@BoxWithConstraints.maxWidth * .54f - 20.dp, this@BoxWithConstraints.maxHeight - 24.dp,
                window.widthDp.toFloat() / window.heightDp)
            Box(Modifier.padding(start = 20.dp).fillMaxHeight(), contentAlignment = Alignment.Center) { PhoneZoneMap(zones, size) }
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
                PhoneZonesHint()
                PhoneZoneLayouts(state)
            }
        } else {
            // Upright the map is a phone; an opened one is as wide for its height as the screen is.
            val shape = if (window.isPhoneWidth) 231f / 438f else window.widthDp.toFloat() / window.heightDp
            // What the hint, the heading and the layouts take, and no zone too small for a finger.
            val room = (maxHeight - 220.dp).coerceAtLeast(288.dp).let { if (window.isPhoneWidth) it.coerceAtMost(444.dp) else it }
            val size = zoneMapSize(maxWidth - 40.dp, room, shape)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
                PhoneZonesHint()
                PhoneZoneMap(zones, size, Modifier.align(Alignment.CenterHorizontally))
                PhoneZoneLayouts(state)
            }
        }
    }
}

@Composable
private fun PhoneZonesHint() = Text(stringResource(Res.string.reader_zones_hint),
    Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 12.dp),
    color = Ink, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, fontFamily = UiFont)

@Composable
private fun PhoneZoneMap(zones: List<String>, size: DpSize, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    ZoneMap(zones, phone = true, line = 2.dp, dashed = 1.dp, sign = 28.dp, gap = 8.dp, type = 15, leading = 4,
        modifier = modifier.size(size).clip(shape).border(3.dp, Accent, shape).padding(3.dp))
}

@Composable
private fun PhoneZoneLayouts(state: UiState) {
    Text(stringResource(Res.string.reader_zones_layouts), Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 10.dp),
        color = Ink, fontSize = 16.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont)
    val mark = rememberSlidingMark(state.s("zp").takeIf { zp -> zoneLayouts.any { it.first == zp } })
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).slidingMarkRow(mark), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        zoneLayouts.forEach { (key, label) ->
            val chosen = state.s("zp") == key
            Column(
                Modifier.weight(1f).heightIn(min = 112.dp).zoneButton(mark, key, chosen, "set:zp:$key", Role.RadioButton).padding(horizontal = 4.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            ) {
                ZoneSketch(layoutZones(state, key), 37.dp, 64.dp)
                WholeWords(tr(label), Modifier.fillMaxWidth(), fontSize = 14,
                    fontWeight = if (chosen) FontWeight.ExtraBold else FontWeight.Medium, textAlign = TextAlign.Center)
            }
        }
    }
}

/** A grey plane to touch, on pale cloth over a line of it where it is chosen. */
@Composable
private fun Modifier.zoneButton(mark: SlidingMark, key: String, chosen: Boolean, action: String, role: Role): Modifier {
    val line = Accent
    return slidingMark(mark, key, chosen, ground = PaperTint) { clothGround(line) }
        .semantics { selected = chosen }.action(action, role = role)
}

/** Everything the zone [selected] can do, one under the other. A touch chooses and goes back to the map. */
@Composable
private fun PhoneZoneActions(state: UiState, zones: List<String>, selected: Int) = Column(Modifier.fillMaxSize()) {
    PhoneZonesHeading(stringResource(zoneNames[selected])) {
        Box(Modifier.padding(horizontal = 14.dp)) { ZoneSketch(zones, 31.dp, 50.dp, marked = selected) }
    }
    val dispatch = LocalDispatch.current
    val accent = Accent
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).testTag("zone-actions")) {
        zoneSigns.forEach { (key, sign) ->
            val chosen = zones.getOrNull(selected) == key
            MirroredRow(
                Modifier.fillMaxWidth().heightIn(min = 48.5.dp)
                    .then(if (chosen) Modifier.drawBehind {
                        drawRect(paleCloth(accent))
                        drawRect(accent, size = Size(5.dp.toPx(), size.height))
                    } else Modifier)
                    .bottomRule(1.dp, Hairline)
                    .semantics { this.selected = chosen }
                    .clickable(interactionSource = null, indication = pressTone(), role = Role.Button) {
                        // What the zone does already changes nothing, so the layout keeps its name.
                        if (!chosen) dispatch("zset:$key")
                        // Where the change is asked about first, the list stays under the question.
                        if (!state.replacesOwnTouchZones(selected, key)) dispatch("back")
                    }
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(sign, Modifier.size(23.dp), Ink)
                Text(zoneActionName(key, phone = true), Modifier.weight(1f), color = Ink, fontSize = 16.sp, lineHeight = 21.sp,
                    fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium, fontFamily = UiFont, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (chosen) Icon("done", Modifier.size(22.dp), Ink)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TabletZones(state: UiState, zones: List<String>, selected: Int?) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val onSide = maxWidth > maxHeight
    val foot = maxHeight * .32f
    Column(Modifier.fillMaxSize()) {
        ReaderHeading(tr("Dokunma bölgeleri"))
        ZoneMap(zones, phone = false, line = 2.6.dp, dashed = 1.3.dp, sign = 40.dp, gap = 10.7.dp, type = 19, leading = 5,
            modifier = Modifier.weight(1f).fillMaxWidth(), selected = selected)
        Column(
            Modifier.fillMaxWidth().height(foot).background(PaperLift).topRule()
                .verticalScroll(rememberScrollState()).padding(horizontal = 20.9.dp, vertical = if (selected == null) 19.dp else 12.1.dp),
            verticalArrangement = Arrangement.spacedBy(if (onSide) 8.7.dp else 12.1.dp),
        ) {
            // Until a zone is chosen the foot has the room to say what to do and to show the layouts large.
            if (selected == null) Text(stringResource(Res.string.reader_zones_tablet_hint), color = Ink,
                fontSize = 15.7.sp, lineHeight = 21.7.sp, fontWeight = FontWeight.Normal, fontFamily = UiFont)
            val layoutMark = rememberSlidingMark(state.s("zp").takeIf { zp -> zoneLayouts.any { it.first == zp } })
            Row(Modifier.fillMaxWidth().slidingMarkRow(layoutMark), horizontalArrangement = Arrangement.spacedBy(10.7.dp)) {
                zoneLayouts.forEach { (key, label) ->
                    val chosen = state.s("zp") == key
                    val card = Modifier.weight(1f).zoneButton(layoutMark, key, chosen, "set:zp:$key", Role.RadioButton)
                    val name: @Composable (Modifier, TextAlign) -> Unit = { modifier, align ->
                        Text(tr(label), modifier, color = Ink, fontSize = 15.7.sp, lineHeight = 19.sp,
                            fontWeight = if (chosen) FontWeight.ExtraBold else FontWeight.Medium, fontFamily = UiFont,
                            textAlign = align, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    // The picture lies as the tablet does: above its name while nothing is chosen, small beside it after.
                    if (selected == null) Column(
                        card.heightIn(min = 132.2.dp).padding(horizontal = 8.dp, vertical = 12.5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(7.9.dp, Alignment.CenterVertically),
                    ) {
                        ZoneSketch(layoutZones(state, key), if (onSide) 91.dp else 61.dp, if (onSide) 70.dp else 80.dp,
                            line = 1.3.dp, edge = 1.85.dp)
                        name(Modifier.fillMaxWidth(), TextAlign.Center)
                    } else Row(
                        card.heightIn(min = 57.4.dp).padding(horizontal = 8.dp, vertical = ChosenClothLine),
                        horizontalArrangement = Arrangement.spacedBy(10.7.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ZoneSketch(layoutZones(state, key), if (onSide) 48.7.dp else 32.2.dp, if (onSide) 37.4.dp else 41.7.dp,
                            line = 1.3.dp, edge = 1.7.dp)
                        name(Modifier.weight(1f, fill = false), TextAlign.Start)
                    }
                }
            }
            if (selected == null) Text(stringResource(Res.string.reader_zones_left_hand), color = InkSecondary,
                fontSize = 13.9.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal, fontFamily = UiFont)
            if (selected != null) {
                Text(stringResource(Res.string.reader_zone_ask, stringResource(zoneNames[selected])), color = Ink,
                    fontSize = 15.7.sp, lineHeight = 21.7.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont)
                val actionMark = rememberSlidingMark(zones.getOrNull(selected), of = selected)
                FlowRow(Modifier.slidingMarkRow(actionMark), horizontalArrangement = Arrangement.spacedBy(7.8.dp), verticalArrangement = Arrangement.spacedBy(7.8.dp)) {
                    val actions = if (state.leftHand) zoneActions.keys.toList().asReversed() else zoneActions.keys
                    actions.forEach { key ->
                        val chosen = zones.getOrNull(selected) == key
                        Box(Modifier.heightIn(min = 43.6.dp).zoneButton(actionMark, key, chosen, "zset:$key", Role.Button).padding(horizontal = 13.9.dp),
                            contentAlignment = Alignment.Center) {
                            Text(zoneActionName(key, phone = false), color = Ink, fontSize = 14.8.sp, fontFamily = UiFont, maxLines = 1,
                                fontWeight = if (chosen) FontWeight.ExtraBold else FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}
