package io.github.zaryob.fumiha.core.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * The colours the app is drawn in, and what the screen can do with them. E-ink has its own, chosen
 * on the panels themselves; every other screen has the white ground.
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
    /** Whether a colour is drawn as it is, or a grey stands for it; see [drawsColour]. */
    val colours: Boolean = true,
    /** Whether the app's own face, covers and cloths are worn; see [wearsCloth]. */
    val clothed: Boolean = true,
    /** Whether the ground is dark and the words on it light. */
    val dark: Boolean = false,
)

/** What an e-ink tablet shows. These numbers are pinned by a test: they do not follow the other look. */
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
    colours = false,
    clothed = false,
)

/**
 * What a phone with a colour e-ink screen shows: the ink and paper of e-ink. The planes, the rules and
 * the grey words are darker than on an e-ink tablet, for this look tells things apart by them.
 */
val EInkClothLook = EInkLook.copy(
    tint = Color(0xFFE4DFD3),
    deep = Color(0xFFCFC9BB),
    secondary = Color(0xFF4A4740),
    tertiary = Color(0xFF6B665D),
    hairline = Color(0xFF9A948A),
    hairlineStrong = Color(0xFF6B665D),
    colours = true,
    clothed = true,
)

/** What a phone with a black-and-white e-ink screen shows: the same, with greys for the colours. */
val EInkMonoLook = EInkClothLook.copy(colours = false)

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
    dark = true,
)

/** The same on e-ink, where only greys far enough apart are told from each other. */
val EInkNightLook = NightLook.copy(
    ink = Color(0xFFF6F4EF),
    tint = Color(0xFF2C2C2C),
    deep = Color(0xFF444444),
    secondary = Color(0xFFCFCBC2),
    tertiary = Color(0xFFA9A7A0),
    hairline = Color(0xFF7C7A75),
    hairlineStrong = Color(0xFFA9A7A0),
    shadows = false,
)

/** What the screen is made of, whatever its window wears. */
var screenKindNow: ScreenKind by mutableStateOf(ScreenKind.MonoEInk)
    private set
private var clothNow = false
private var nightNow = false

/** The look for a screen of [kind]; [cloth] says that its window has the app's own look, which an e-ink tablet does not. */
internal fun lookFor(kind: ScreenKind, cloth: Boolean, night: Boolean): Look = when {
    kind == ScreenKind.Colour -> if (night) NightLook else ClothLook
    !cloth -> EInkLook
    night -> EInkNightLook.copy(colours = kind == ScreenKind.ColourEInk)
    kind == ScreenKind.ColourEInk -> EInkClothLook
    else -> EInkMonoLook
}

private fun settle() {
    val wanted = lookFor(screenKindNow, clothNow, nightNow)
    if (currentLook != wanted) currentLook = wanted
}

/**
 * Takes the look for an e-ink screen, or the other one. On e-ink [colour] says whether the panel
 * shows colours, and [cloth] whether the window is one that has the app's own look there: a phone's.
 */
fun useLook(eInk: Boolean, colour: Boolean = false, cloth: Boolean = false) {
    screenKind(eInk, colour).let { if (screenKindNow != it) screenKindNow = it }
    clothNow = cloth
    settle()
}

/** Turns the night look on or off; an e-ink tablet keeps its own whatever is asked. */
fun useNight(on: Boolean) {
    nightNow = on
    settle()
}
