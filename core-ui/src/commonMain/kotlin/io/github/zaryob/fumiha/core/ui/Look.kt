package io.github.zaryob.fumiha.core.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * The colours the app is drawn in. An e-ink screen has its own, chosen on the panels themselves
 * and never changed with the rest; a phone or a colour tablet has the white ground.
 */
data class Look(
    val ink: Color,
    val paper: Color,
    val lift: Color,
    val tint: Color,
    val deep: Color,
    val secondary: Color,
    val tertiary: Color,
    val hairline: Color,
    val hairlineStrong: Color,
    /** Whether what lies on top of the page casts a shadow; on e-ink it is ruled off with a line. */
    val shadows: Boolean,
)

/** What an e-ink screen shows. These numbers are pinned by a test: they do not follow the other look. */
val EInkLook = Look(
    ink = Color(0xFF1E1D1B),
    paper = Color(0xFFF6F4EF),
    lift = Color(0xFFFAF8F4),
    tint = Color(0xFFEEEAE1),
    deep = Color(0xFFE4DFD3),
    secondary = Color(0xFF5B574F),
    tertiary = Color(0xFF8C867C),
    hairline = Color(0x1F1E1D1B),
    hairlineStrong = Color(0x381E1D1B),
    shadows = false,
)

/** What a phone and a colour tablet show: black on a white ground, with grey planes and rules. */
val ClothLook = Look(
    ink = Color(0xFF15171C),
    paper = Color(0xFFFFFFFF),
    lift = Color(0xFFFFFFFF),
    tint = Color(0xFFF1F2F4),
    deep = Color(0xFFDADCE1),
    secondary = Color(0xFF575B65),
    tertiary = Color(0xFF8B909B),
    hairline = Color(0xFFDADCE1),
    hairlineStrong = Color(0xFFA9AEB8),
    shadows = true,
)

/**
 * The look in use. One value for the whole app: the kind of screen does not change while it runs,
 * and the colours are read inside drawing code, where nothing handed down a composition can be read.
 * It starts as the e-ink one, so that whatever is drawn before the screen is known is safe on e-ink.
 */
var currentLook: Look by mutableStateOf(EInkLook)
    private set

/** What a phone shows around a book that is read on its night ground: the menus and sheets are as dark as the page. */
val NightLook = Look(
    ink = Color(0xFFE6E4DE),
    paper = Color(0xFF121212),
    lift = Color(0xFF1A1A1A),
    tint = Color(0xFF1E1E1E),
    deep = Color(0xFF2C2C2C),
    secondary = Color(0xFFA9A7A0),
    tertiary = Color(0xFF7C7A75),
    hairline = Color(0xFF2C2C2C),
    hairlineStrong = Color(0xFF4A4A4A),
    shadows = true,
)

private var eInkNow = true
private var nightNow = false

private fun settle() {
    val wanted = if (eInkNow) EInkLook else if (nightNow) NightLook else ClothLook
    if (currentLook != wanted) currentLook = wanted
}

/** Takes the look for an e-ink screen, or the other one. */
fun useLook(eInk: Boolean) {
    eInkNow = eInk
    settle()
}

/** Turns the night look on or off; an e-ink screen keeps its own whatever is asked. */
fun useNight(on: Boolean) {
    nightNow = on
    settle()
}
