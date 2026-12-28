package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.TitleFont
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.consumeBackgroundTaps
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.UiState
import org.jetbrains.compose.resources.stringResource

/** The head of a page that covers a phone's screen: the way back and the page's name. */
@Composable
internal fun PhoneCoverHead(title: String, back: () -> Unit) {
    val label = tr("Geri")
    MirroredRow(Modifier.fillMaxWidth().height(60.dp).background(Paper).padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(48.dp).semantics { contentDescription = label }.eInkAlone().clickable(role = Role.Button, onClick = back), contentAlignment = Alignment.Center) {
            Icon("back", Modifier.size(22.dp), Ink)
        }
        Text(title, Modifier.weight(1f), color = Ink, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.4).sp, fontWeight = FontWeight.Black,
            fontFamily = TitleFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * [text] as the paragraphs it is made of. A licence's lines are as long as a typewriter's: [joined],
 * a paragraph's own lines run on, so a narrow page breaks them only where it has to, and lines set
 * in the middle of the sheet stay lines. A row of equals signs, which parts a list's licences, is
 * wider than the page; the room between paragraphs says the same.
 */
internal fun licenceParagraphs(text: String, joined: Boolean): List<String> =
    text.replace("\r\n", "\n").replace(Regex("(?m)^={5,}[ \t]*$"), "").split(Regex("\n[ \t]*\n")).map { part ->
        if (!joined) part.trim('\n').trimEnd()
        else part.lines().fold("") { sum, line ->
            sum + (if (line.startsWith("          ")) "\n" else " ") + line.trim().replace(Regex(" {2,}"), " ")
        }.trim()
    }.filter { it.isNotBlank() }

/** A licence on a phone: a page to read down, its words as large as any other page's. */
@Composable
fun PhoneLicencePage(state: UiState, dispatch: (String) -> Unit) {
    val kind = state.s("r.tool.licenseKind")
    val own = kind == "fumiha"
    val given = state.s("r.tool.text")
    val text by produceState(given, kind, given) {
        value = given.ifBlank {
            runCatching { Res.readBytes("files/licenses/${if (own) "fumiha" else "third_party"}.txt").decodeToString() }.getOrDefault("")
        }
    }
    val paragraphs = remember(text, own) { licenceParagraphs(text, joined = own) }
    Column(Modifier.fillMaxSize().background(Paper).consumeBackgroundTaps().testTag("licence-page")) {
        PhoneCoverHead(stringResource(if (own) Res.string.tools_license_title else Res.string.tools_licenses_title)) { dispatch("dismissTool") }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Text(stringResource(if (own) Res.string.tools_license_fumiha else Res.string.tools_license_third_party), color = Ink,
                    fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = UiFont)
            }
            items(paragraphs) { Text(it, color = Ink, fontSize = 15.sp, lineHeight = 23.sp, fontWeight = FontWeight.Normal, fontFamily = UiFont) }
        }
    }
}
