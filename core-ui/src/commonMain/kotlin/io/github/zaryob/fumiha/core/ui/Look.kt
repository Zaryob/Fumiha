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
    /** Whether the ground is dark and the words on it light. */
    val dark: Boolean = false,
)

/**
 * What a colour e-ink screen shows: a warm black on the panel's own paper. The planes, the rules and
 * the grey words are dark ones, for this look tells things apart by them.
 */
val EInkClothLook = Look(
    ink = Color(0xFF1E1D1B),
    paper = Color(0xFFF6F4EF),
    lift = Color(0xFFFAF8F4),
    tint = Color(0xFFE4DFD3),
    deep = Color(0xFFCFC9BB),
    secondary = Color(0xFF4A4740),
    tertiary = Color(0xFF6B665D),
    hairline = Color(0xFF9A948A),
    hairlineStrong = Color(0xFF6B665D),
    shadows = false,
)

/** What a black-and-white e-ink screen shows: the same planes, in greys with nothing of the panel's warmth. */
val EInkMonoLook = Look(
    ink = Color(0xFF111111),
    paper = Color(0xFFFAFAFA),
    lift = Color(0xFFFFFFFF),
    tint = Color(0xFFE8E8E8),
    deep = Color(0xFFC9C9C9),
    secondary = Color(0xFF444444),
    tertiary = Color(0xFF666666),
    hairline = Color(0xFF999999),
    hairlineStrong = Color(0xFF666666),
    shadows = false,
    colours = false,
)

/** What every other screen shows: black on a white ground, with grey planes and rules. */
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
var currentLook: Look by mutableStateOf(EInkMonoLook)
    private set

/** What a phone shows around a book read on its sepia sheet: that paper, and an ink a shade browner. */
val SepiaLook = Look(
    ink = Color(0xFF3B3024),
    paper = Color(0xFFF6EFE2),
    lift = Color(0xFFFBF6EC),
    tint = Color(0xFFEDE3D2),
    deep = Color(0xFFDCCDB4),
    secondary = Color(0xFF6B5F4E),
    tertiary = Color(0xFF8B7F6C),
    hairline = Color(0xFFDCCDB4),
    hairlineStrong = Color(0xFFB3A489),
    shadows = true,
)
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

/** The same on a tablet, whose bars, panels and buttons are blue-black planes a shade apart. */
val TabletNightLook = Look(
    ink = Color(0xFFECEEF1),
    paper = Color(0xFF1B1E24),
    lift = Color(0xFF22262D),
    tint = Color(0xFF2B3038),
    deep = Color(0xFF363B45),
    secondary = Color(0xFFA9AEB8),
    tertiary = Color(0xFF7F8591),
    hairline = Color(0xFF363B45),
    hairlineStrong = Color(0xFF565C68),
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

/** The same on black-and-white e-ink at night: light words on the dark ground, all of them true greys. */
val EInkMonoNightLook = EInkNightLook.copy(
    ink = Color(0xFFF4F4F4),
    secondary = Color(0xFFC8C8C8),
    tertiary = Color(0xFFA0A0A0),
    hairline = Color(0xFF7A7A7A),
    hairlineStrong = Color(0xFFA0A0A0),
    colours = false,
)

/** What the screen is made of. */
var screenKindNow: ScreenKind by mutableStateOf(ScreenKind.MonoEInk)
    private set
private var nightNow = false
private var nightOnTablet = false
private var sepiaNow = false

/** The look for a screen of [kind]; at [night] a [tablet] that is not e-ink has its own. */
internal fun lookFor(kind: ScreenKind, night: Boolean, tablet: Boolean = false, sepia: Boolean = false): Look = when {
    // Sepia is a colour screen's own sheet; on e-ink the greys are what there is.
    kind == ScreenKind.Colour && sepia && !night -> SepiaLook
    kind == ScreenKind.Colour -> if (!night) ClothLook else if (tablet) TabletNightLook else NightLook
    night -> if (kind == ScreenKind.ColourEInk) EInkNightLook else EInkMonoNightLook
    kind == ScreenKind.ColourEInk -> EInkClothLook
    else -> EInkMonoLook
}

/** The look by day on this screen, whatever ground a book is read on now: what goes into a file is drawn in it. */
val lightLook: Look get() = lookFor(screenKindNow, night = false)

private fun settle() {
    val wanted = lookFor(screenKindNow, nightNow, nightOnTablet, sepiaNow)
    if (currentLook != wanted) currentLook = wanted
}

/** Takes the look for an e-ink screen, or the other one. On e-ink [colour] says whether the panel shows colours. */
fun useLook(eInk: Boolean, colour: Boolean = false) {
    screenKind(eInk, colour).let { if (screenKindNow != it) screenKindNow = it }
    settle()
}

/** Turns the night look on or off, on a [tablet] the tablet's own. */
fun useNight(on: Boolean, tablet: Boolean = false) {
    nightNow = on
    sepiaNow = false
    nightOnTablet = tablet
    settle()
}
/**
 * Takes the look of the ground the whole app is read and used on: light, sepia, or night. It is held
 * for the app, not for one page: what a reader chooses is the paper the library and the notebooks
 * stand on too, and a split's two pages are the same paper.
 */
fun useGround(ground: String, tablet: Boolean = false) {
    nightNow = ground == "night"
    sepiaNow = ground == "sepia"
    nightOnTablet = tablet
    settle()
}
