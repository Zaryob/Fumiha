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

/** What the settings have to tell under one of their rows, and how. */
internal data class SettingsNews(val text: String, val failed: Boolean = false, val progress: Float? = null)

/**
 * The news that stands under a row of the open group, or none. The dictionaries have their own
 * [status] while one is read in, with how far it is ([percent]) for as long as it is [importing];
 * otherwise it is the app's [message]. Either is a failure when it is the one last [failed].
 */
internal fun settingsNews(status: String, message: String, failed: String, importing: Boolean, percent: Int): SettingsNews? {
    val text = status.ifEmpty { message }
    if (text.isEmpty()) return null
    return SettingsNews(
        text,
        failed = text == failed,
        progress = if (importing && status.isNotEmpty()) percent.coerceIn(0, 100) / 100f else null,
    )
}

/** The red of news that something failed. */
private val FailedLine = Color(0xFFB23A2B)

/**
 * News across the width under the row it belongs to: on pale cloth beside a line of it, and on pale
 * red beside a red line when something failed. Where no colour is drawn it is paper beside a line of ink.
 */
@Composable
internal fun SettingsNewsBand(news: SettingsNews) {
    val line = when {
        !drawsColour -> Ink
        news.failed -> FailedLine
        else -> Accent
    }
    val ground = when {
        !drawsColour -> Paper
        news.failed && !currentLook.dark -> Color(0xFFF8E0DC)
        news.failed -> FailedLine.copy(alpha = .3f).compositeOver(Paper)
        else -> paleCloth(line).compositeOver(Paper)
    }
    Column(
        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp)
            .drawBehind {
                drawRect(ground)
                drawRect(line, Offset.Zero, Size(4.3.dp.toPx(), size.height))
            }
            .padding(start = 20.2.dp, end = 16.2.dp, top = 13.9.dp, bottom = 13.9.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag(if (news.failed) "settings-news-failed" else "settings-news"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BasicText(news.text, style = settingsText(15f, 22f, FontWeight.SemiBold, Ink))
        if (news.progress != null) Box(
            Modifier.fillMaxWidth().height(7.9.dp).background(Paper).then(if (drawsColour) Modifier else Modifier.border(1.dp, Ink)),
        ) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(news.progress).background(line))
        }
    }
}
