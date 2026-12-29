package io.github.zaryob.fumiha.library

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.zaryob.fumiha.core.ui.HighlightAmber
import io.github.zaryob.fumiha.core.ui.HighlightRose
import io.github.zaryob.fumiha.core.ui.HighlightSage
import io.github.zaryob.fumiha.core.ui.HighlightSlate
import io.github.zaryob.fumiha.state.profileAccent

/*
 * The colours a profile can take. The choice is kept by its name ("amber", "sage", "slate", "rose",
 * "paper"), never by its colour, so each screen is free to show the name in its own tone.
 */

/** A tablet's profile colours: full tones of their own, apart from the pale ones a highlight is drawn in. */
internal val ProfileAmber = Color(0xFFF4B928)
internal val ProfileSage = Color(0xFF1C6B45)
internal val ProfileSlate = Color(0xFF27304F)
internal val ProfileRose = Color(0xFFB23A2B)

/**
 * The colour of the profile choice named [key]. A [tablet] shows its own full tones and a phone
 * the pale ones; where no colour is drawn ([greys]) the five are greys apart, and the name tells
 * them apart. "paper" is the screen's own [tint], or its [lift] among the greys.
 */
internal fun profileColour(key: String, tablet: Boolean, greys: Boolean, tint: Color, lift: Color): Color =
    when (profileAccent(key)) {
        "sage" -> if (greys) Color(0xFFBBBBBB) else if (tablet) ProfileSage else HighlightSage
        "slate" -> if (greys) Color(0xFF999999) else if (tablet) ProfileSlate else HighlightSlate
        "rose" -> if (greys) Color(0xFF777777) else if (tablet) ProfileRose else HighlightRose
        "paper" -> if (greys) lift else tint
        else -> if (greys) Color(0xFFDDDDDD) else if (tablet) ProfileAmber else HighlightAmber
    }

/** What is written on a profile colour: white on a deep [ground], and dark on a light one whatever the look's [ink] is. */
internal fun wordsOnProfileColour(ground: Color, ink: Color): Color = when {
    ground.luminance() < 0.3f -> Color.White
    ink.luminance() < 0.5f -> ink
    else -> Color(0xFF15171C)
}
