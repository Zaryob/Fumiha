package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.MirroredRow
import io.github.zaryob.fumiha.core.ui.SlidingMark
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.core.ui.slidingMarkRow
import io.github.zaryob.fumiha.core.ui.tr
import io.github.zaryob.fumiha.core.ui.eInkAlone
import io.github.zaryob.fumiha.reader.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * The search in a book on a phone on its side. The keyboard leaves room for little more than two
 * low rows there, so the box and the cross share one, and what was found begins right under them.
 */
@Composable
internal fun PhoneSideSearchHead(close: String, field: @Composable RowScope.() -> Unit) {
    val shut = tr("Kapat")
    MirroredRow(Modifier.fillMaxWidth().height(56.dp).padding(start = 16.dp, end = 6.dp).testTag("index-head"), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        field()
        Box(
            Modifier.size(48.dp).testTag("index-close").semantics { contentDescription = shut }.eInkAlone().action(close, role = Role.Button),
            contentAlignment = Alignment.Center,
        ) { Icon("close", Modifier.size(20.dp), Ink) }
    }
}

/** A line in the book's colour along the foot of a box while it is typed in. */
@Composable
internal fun Modifier.typingLine(): Modifier {
    val line = Accent
    var typing by remember { mutableStateOf(false) }
    return onFocusChanged { typing = it.hasFocus }.drawWithContent {
        drawContent()
        val thick = 4.dp.toPx()
        if (typing) drawRect(line, Offset(0f, size.height - thick), Size(size.width, thick))
    }
}

/** How many places were found, and beside it the choice of where the words are looked for. */
@Composable
internal fun PhoneSideFound(count: Int?, mark: SlidingMark, tabs: @Composable RowScope.() -> Unit) = MirroredRow(
    Modifier.fillMaxWidth().height(36.dp).padding(horizontal = 20.dp).slidingMarkRow(mark), horizontalArrangement = Arrangement.spacedBy(18.dp),
) {
    Text(if (count == null) "" else stringResource(Res.string.reader_search_count, count), Modifier.weight(1f).testTag("search-count"), color = Ink,
        fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, fontFamily = UiFont, maxLines = 1)
    tabs()
}

/** One place the words were found, on one line with its page at the end. */
@Composable
internal fun PhoneSideSearchRow(line: AnnotatedString, page: String, action: String) = MirroredRow(
    Modifier.fillMaxWidth().height(42.dp).bottomRule(1.dp, Hairline).action(action).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Text(line, Modifier.weight(1f), color = Ink, fontSize = 16.sp, lineHeight = 22.sp, fontFamily = FontFamily.Serif, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (page.isNotEmpty()) Text(page, color = Ink, fontSize = 14.sp, lineHeight = 18.sp, fontFamily = UiFont, maxLines = 1, softWrap = false)
}
