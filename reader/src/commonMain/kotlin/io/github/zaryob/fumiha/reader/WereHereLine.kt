package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.reader.resources.*
import io.github.zaryob.fumiha.state.CHAPTER_HEAD
import io.github.zaryob.fumiha.state.WereHere
import org.jetbrains.compose.resources.stringResource

/**
 * In the place of the chapter on the foot line, after a long break: that reading stopped here, and
 * underlined the way to the head of the chapter. [stacked] puts the two under each other, where the
 * line is short. Without a chapter the words stand alone and a touch on them opens the menu, as beside them.
 */
@Composable
internal fun WereHereLine(here: WereHere, ink: Color, size: TextUnit, stacked: Boolean, modifier: Modifier = Modifier) {
    val start = here.chapterPage
    Box(
        modifier.fillMaxHeight().testTag("reader-status-here").then(if (start != null) Modifier.action("$CHAPTER_HEAD:$start") else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        val said = @Composable {
            Text(stringResource(Res.string.reader_were_here), color = ink, fontSize = size, lineHeight = size * 1.25f, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            if (start != null) Text(stringResource(Res.string.reader_chapter_head), color = ink, fontSize = size, lineHeight = size * 1.25f,
                fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (stacked) Column(horizontalAlignment = Alignment.CenterHorizontally) { said() }
        else Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { said() }
    }
}
