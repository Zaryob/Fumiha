package io.github.zaryob.fumiha.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zaryob.fumiha.core.ui.Accent
import io.github.zaryob.fumiha.core.ui.Hairline
import io.github.zaryob.fumiha.core.ui.Ink
import io.github.zaryob.fumiha.core.ui.InkSecondary
import io.github.zaryob.fumiha.core.ui.Paper
import io.github.zaryob.fumiha.core.ui.TitleFont
import io.github.zaryob.fumiha.core.ui.UiFont
import io.github.zaryob.fumiha.core.ui.bottomRule
import io.github.zaryob.fumiha.core.ui.currentLook
import io.github.zaryob.fumiha.core.ui.drawsColour
import io.github.zaryob.fumiha.core.ui.paleCloth
import io.github.zaryob.fumiha.core.ui.prototypeBodyTextStyle

/*
 * What a tablet's settings have besides their rows: the words that open a group, the news of
 * something under way under the row that started it, and the page that says nothing was found.
 */

@Composable
private fun settingsText(size: Float, leading: Float, weight: FontWeight, colour: Color, align: TextAlign = TextAlign.Start, title: Boolean = false) =
    TextStyle(
        color = colour, fontSize = size.sp, lineHeight = leading.sp, fontWeight = weight,
        fontFamily = if (title) TitleFont else UiFont, textAlign = align,
        platformStyle = prototypeBodyTextStyle().platformStyle,
    )

/** The words a group of settings opens with: plain, and no wider than they read well. */
@Composable
internal fun SettingsIntro(text: String) {
    Box(Modifier.fillMaxWidth().bottomRule(1.dp).padding(top = 10.2.dp, bottom = 15.2.dp)) {
        BasicText(text, Modifier.widthIn(max = 520.dp), style = settingsText(15f, 22f, FontWeight.Normal, Ink))
    }
}
