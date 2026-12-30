package io.github.zaryob.fumiha.core.ui

import androidx.compose.ui.graphics.Color

/** How the sentence being read aloud is marked on a screen. */
enum class SpokenMark {
    /** A light ground laid behind the words, wherever the screen shows colours. */
    Wash,

    /** A line under them, on black-and-white e-ink, where a ground would turn to a grey over the letters. */
    Line,
}

/**
 * The mark the sentence read aloud takes on a screen of [kind]: a wash wherever colours are shown,
 * and a line on black-and-white e-ink, where the words would be lost on a ground of another grey.
 */
fun spokenMark(kind: ScreenKind): SpokenMark = if (kind == ScreenKind.MonoEInk) SpokenMark.Line else SpokenMark.Wash

/** The mark on the screen in use now. */
val spokenMarkNow: SpokenMark get() = spokenMark(screenKindNow)

/**
 * The ground laid behind the words read aloud: a warm light on a light page, which leaves the
 * paper's own colour about it, and the same amber kept dark on a night page, where the words are
 * light. It is laid thinly, so that a page drawn as a picture under it, as a PDF is, keeps its words.
 */
fun spokenWash(night: Boolean): Color = Color(if (night) SpokenWashNight else SpokenWashDay).copy(alpha = SpokenWashAlpha)

/** The same ground as the `#rrggbbaa` a book page's own style takes. */
fun spokenWashHex(night: Boolean): String = (if (night) SpokenWashNight else SpokenWashDay).let {
    "#" + (it and 0xFFFFFFL).toString(16).padStart(6, '0').uppercase() + SpokenWashAlphaHex
}

private const val SpokenWashDay = 0xFFFFF1C9
private const val SpokenWashNight = 0xFF4A3D1F
private const val SpokenWashAlpha = 0.55f
private const val SpokenWashAlphaHex = "8C"
