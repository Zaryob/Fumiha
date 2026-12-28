package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Icon
import io.github.zaryob.fumiha.core.ui.LocalLeftHand
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.action
import io.github.zaryob.fumiha.core.ui.stripTextSize
import io.github.zaryob.fumiha.core.ui.tr

/** Where the button that brings the pen bar stands while the bar is not open. */
internal enum class PenButtonPlace {
    /** The round button over the page. */
    ROUND,
    /** A word at the end of the line at the page's foot. */
    FOOT,
    /** Nowhere on the page: the pen is a word of the menu. */
    MENU,
}

/**
 * Where the pen's button stands. A phone whose foot line runs whole under the page ([footLine]) has
 * it there, so nothing lies over the words, and only in a book the pen has been used in
 * ([penUsed]). Without that line, or on a page that takes no ink ([takesInk] false), where the round
 * button opens the shortcuts, the round button stays.
 */
internal fun penButtonPlace(footLine: Boolean, takesInk: Boolean, penUsed: Boolean): PenButtonPlace = when {
    !footLine || !takesInk -> PenButtonPlace.ROUND
    penUsed -> PenButtonPlace.FOOT
    else -> PenButtonPlace.MENU
}

/** The pen at the end of a phone's foot line, behind a thin rule: one touch opens its bar. */
@Composable
internal fun PhoneFootPen(ink: Color) {
    val rule = Hairline
    // The line is turned round for the left hand, and the rule stays on the side of the menu.
    val leftHand = LocalLeftHand.current
    Row(
        Modifier.fillMaxHeight().testTag("reader-foot-pen").action("penStart", role = Role.Button)
            .drawBehind {
                val x = if (leftHand) size.width - .5.dp.toPx() else .5.dp.toPx()
                drawLine(rule, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
            }
            .padding(start = if (leftHand) 16.dp else 14.dp, end = if (leftHand) 14.dp else 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon("pen", Modifier.size(20.dp), ink)
        Text(tr("Kalem"), color = ink, fontSize = stripTextSize(14), lineHeight = stripTextSize(18), fontWeight = FontWeight.Bold,
            fontFamily = UiFont, maxLines = 1, softWrap = false)
    }
}
