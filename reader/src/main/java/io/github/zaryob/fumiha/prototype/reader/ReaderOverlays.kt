package io.github.zaryob.fumiha.prototype.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.prototype.data.UiState
import io.github.zaryob.fumiha.prototype.data.liveReaderQuickTools
import io.github.zaryob.fumiha.prototype.ui.B
import io.github.zaryob.fumiha.prototype.ui.MirroredRow
import io.github.zaryob.fumiha.prototype.ui.T
import io.github.zaryob.fumiha.prototype.ui.Toggle
import io.github.zaryob.fumiha.prototype.ui.action
import io.github.zaryob.fumiha.prototype.ui.tr

internal val paperHighlight = Color(0xFFD0D0D0)

@Composable
internal fun SelectionBar(state: UiState, modifier: Modifier) {
    val style = state.s("r.sel") == "style"
    val actions = listOf(
        Tool("sel:style", "highlight", "Vurgula"), Tool("hl:line", "underline", "Altını çiz"),
        Tool("sel:note", "note", "Not ekle"), Tool("sel:dict", "dict", "Sözlük"),
        Tool("stub:Seçim panoya kopyalandı", "copy", "Kopyala"),
        Tool("findsel", "search", "Kitapta ara"),
        Tool("stub:Android paylaşım sayfası açılır", "share", "Paylaş"),
    )
    Column(modifier.fillMaxWidth().background(Color.White).border(2.dp, Color.Black).testTag("reader-selection")) {
        MirroredRow(Modifier.fillMaxWidth()) {
            actions.forEach { t ->
                B(t.icon, t.label, t.key, Modifier.weight(1f), io = true, selected = style && t.icon == "highlight")
            }
        }
        if (style && state.color) {
            MirroredRow(Modifier.fillMaxWidth().topRule(1.dp)) {
                highlightColors.forEachIndexed { idx, (label, fill, _) ->
                    val selected = state.i("r.hlc") == idx
                    MirroredRow(
                        Modifier.weight(1f).heightIn(min = 56.dp).background(if (selected) Color.Black else Color.White)
                            .semantics { this.selected = selected }
                            .action("set:r.hlc:$idx"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    ) {
                        Box(Modifier.size(16.dp).background(fill).border(1.dp, Color.Black))
                        Text(tr(label), color = if (selected) Color.White else Color.Black,
                            fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        if (style) {
            val color = if (state.color) state.highlightColors().third else Color.Black
            val fill = if (state.color) state.highlightColors().second else paperHighlight
            MirroredRow(Modifier.fillMaxWidth().topRule(1.dp)) {
                val looks = listOf("fill" to if (state.color) "Dolgu" else "Gri dolgu",
                    "line" to "Düz çizgi", "wave" to "Dalgalı çizgi", "box" to "Çerçeve")
                looks.forEach { (kind, label) ->
                    Box(Modifier.weight(1f).heightIn(min = 56.dp).action("hl:$kind"), contentAlignment = Alignment.Center) {
                        Box(when (kind) {
                            "fill" -> Modifier.background(fill)
                            "box" -> Modifier.border(2.dp, color)
                            "line" -> Modifier.drawWithContent {
                                drawContent()
                                val y = size.height - 1.dp.toPx()
                                drawLine(color, Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
                            }
                            else -> Modifier.drawWithContent {
                                drawContent()
                                val y = size.height - 1.dp.toPx()
                                val step = 4.dp.toPx()
                                val wave = Path().apply {
                                    moveTo(0f, y)
                                    var x = 0f
                                    while (x < size.width) {
                                        quadraticTo(x + step / 2, y - step, x + step, y)
                                        quadraticTo(x + step * 1.5f, y + step, minOf(size.width, x + step * 2), y)
                                        x += 2 * step
                                    }
                                }
                                drawPath(wave, color, style = Stroke(2.dp.toPx()))
                            }
                        }.padding(horizontal = 6.dp, vertical = 2.dp)) {
                            Text(tr(label), fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SelectionCard(state: UiState, modifier: Modifier) {
    val kind = state.s("r.sel")
    ReaderCard(modifier.testTag("reader-card-$kind")) {
        MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val title = when (kind) {
                "dict" -> tr("uyku · isim")
                "foot" -> tr("Dipnot 1")
                else -> stringResource(R.string.reader_note_title, state.i("r.page"))
            }
            Text(title.uppercase(), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = .7.sp)
            T(if (kind == "note") "Vazgeç" else "Kapat", "sel:")
        }
        when (kind) {
            "dict" -> {
                Text(stringResource(R.string.reader_dictionary_definition), fontSize = 17.sp, lineHeight = 25.sp, fontWeight = FontWeight.Medium)
                MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Caption(stringResource(R.string.reader_dictionary_source, 1, 2), Modifier.weight(1f))
                    T("Sonraki sözlük", "stub:Sonraki sözlük gösterilir")
                    T("Kitapta ara", "findsel")
                }
            }
            "foot" -> {
                Text(stringResource(R.string.reader_footnote), fontSize = 17.sp, lineHeight = 25.sp, fontWeight = FontWeight.Medium)
                MirroredRow(Modifier.fillMaxWidth()) { T("Dipnotlar bölümüne git", "jump:305") }
            }
            else -> {
                var note by remember(state.i("r.book"), state.i("r.page")) { mutableStateOf("") }
                Caption("“${stringResource(R.string.reader_sample_sentence)}”")
                ReaderField(note, { note = it }, "Notunu yaz", Modifier.fillMaxWidth())
                T("Kaydet", "hl:line")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ZonesScreen(state: UiState, modifier: Modifier) {
    val selected = (state.value("zsel") as? Number)?.toInt()
    val zones = state.strings("zones")
    BoxWithConstraints(modifier.fillMaxSize().background(Color.White).clipToBounds().testTag("reader-zones")) {
        val footerHeight = maxHeight * .32f
        FlowPage(state, Modifier.fillMaxSize(), preview = true)
        Column(Modifier.fillMaxSize().padding(top = 64.dp, bottom = footerHeight)) {
            repeat(3) { r ->
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    repeat(3) { c ->
                        val index = r * 3 + c
                        val active = index == selected
                        val localLabel = tr(zoneActions[zones.getOrNull(index)].orEmpty())
                        Box(Modifier.weight(1f).fillMaxHeight().testTag("zone-map-$index")
                            .semantics { this.selected = active }
                            .action("zsel:$index", role = Role.Button),
                            contentAlignment = Alignment.Center) {
                            Canvas(Modifier.fillMaxSize()) {
                                val w = 1.dp.toPx()
                                drawRect(Color.Black, Offset(w / 2, w / 2),
                                    Size(size.width - w, size.height - w),
                                    style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))))
                            }
                            Text(localLabel, Modifier.background(if (active) Color.Black else Color.White)
                                .border(2.dp, Color.Black).padding(horizontal = 10.dp, vertical = 6.dp),
                                fontSize = 17.sp, color = if (active) Color.White else Color.Black, fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
        ReaderHeading(tr("Dokunma bölgeleri"), Modifier.align(Alignment.TopCenter))
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(footerHeight)
            .background(Color.White).topRule().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Strong("Hazır mod")
                StateSegment(state, "zp", "classic" to "Klasik", "one" to "Tek el", "all" to "Her yer sonraki", "custom" to "Özel",
                    modifier = Modifier.weight(1f))
            }
            if (selected == null) {
                Caption(tr("Bir hücreye dokun, sonra o hücrenin eylemini seç. Sol el / sağ el ayarı haritayı aynalar."))
            } else {
                Text(stringResource(R.string.reader_zone_action, selected + 1).uppercase(), fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold, letterSpacing = .7.sp)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val actions = if (state.leftHand) zoneActions.entries.toList().asReversed() else zoneActions.entries
                    actions.forEach { (key, label) -> T(label, "zset:$key", selected = zones.getOrNull(selected) == key) }
                }
            }
        }
    }
}

@Composable
internal fun QuickSettings(state: UiState, modifier: Modifier) {
    val selected = state.strings("r.qb")
    val live = state.catalog != null
    val byId = remember { quickTools.associateBy { it.key } }
    val rows = when (state.s("dev")) { "6" -> 4; "7.8" -> 5; "13.3" -> 7; else -> 6 }
    Column(modifier.fillMaxSize().background(Color.White).testTag("reader-quick-settings")) {
        ReaderHeading(tr("Hızlı çubuk"), right = stringResource(R.string.reader_quick_buttons, selected.size))
        val body = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)
        Column(if (live) body.verticalScroll(rememberScrollState()) else body,
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (live) {
                SmallHeading("Çubuktakiler · çıkarmak için dokun")
                selected.mapNotNull(byId::get).forEachIndexed { index, tool ->
                    MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        T(tool.label, "qbt:${tool.key}", Modifier.weight(1f), icon = tool.icon)
                        T(stringResource(R.string.tools_quick_earlier), "qbm:${tool.key}:-1", disabled = index == 0)
                        T(stringResource(R.string.tools_quick_later), "qbm:${tool.key}:1", disabled = index == selected.lastIndex)
                    }
                }
            } else QuickToolSet("Çubuktakiler · çıkarmak için dokun", selected.mapNotNull(byId::get), rows, false)
            val available = quickTools.filter { it.key !in selected && (!live || it.key in liveReaderQuickTools) }
            QuickToolSet("Eklenebilecekler · eklemek için dokun", available, rows, selected.size >= 10)
        }
        Column(Modifier.fillMaxWidth().topRule().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MirroredRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Strong("Çubuğu göster", Modifier.width(128.dp))
                Toggle("r.quick", state.b("r.quick"))
                Spacer(Modifier.weight(1f))
                T("Varsayılana sıfırla", "qbreset")
            }
            LabeledSegment(state, "Görünüm stili", "r.qbStyle", "v" to "Dikey", "h" to "Yatay")
            LabeledSegment(state, "Boyut", "r.qbSize", "80" to "%80", "100" to "%100", "120" to "%120")
        }
    }
}

@Composable
private fun QuickToolSet(label: String, tools: List<Tool>, columns: Int, disabled: Boolean) {
    Column(Modifier.fillMaxWidth().border(2.dp, Color.Black).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallHeading(label)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            tools.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { B(it.icon, it.label, "qbt:${it.key}", Modifier.weight(1f), disabled = disabled) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
