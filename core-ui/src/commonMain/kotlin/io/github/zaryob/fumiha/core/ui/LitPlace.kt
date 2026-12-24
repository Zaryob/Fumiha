package io.github.zaryob.fumiha.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay

/** The page has come to rest before the words on it light up. */
const val LIT_SETTLE_MS = 250L
/** How long the words stay lit: two soft blinks, or one still wash where the screen has no motion. */
const val LIT_BLINKS_MS = 1_500L
const val LIT_STILL_MS = 2_000L

/**
 * How strongly the words the reader has just gone to are lit, from 0 to 1: two blinks, or one still
 * wash on E Ink and where motion is turned down. [place] names the going there, a new one each time,
 * and null lights nothing. It is drawn over the page and kept nowhere, so a highlight under it is
 * after it as it was. [onOver] is told once it is out.
 */
@Composable
fun litStrength(place: Any?, onOver: () -> Unit): Float {
    val motion = LocalMotion.current
    val over by rememberUpdatedState(onOver)
    val strength = remember(place) { Animatable(0f) }
    LaunchedEffect(place) {
        if (place == null) return@LaunchedEffect
        delay(LIT_SETTLE_MS)
        if (motion) repeat(2) {
            strength.animateTo(1f, tween((LIT_BLINKS_MS / 5).toInt()))
            strength.animateTo(0f, tween((LIT_BLINKS_MS * 3 / 10).toInt()))
        } else {
            strength.snapTo(1f)
            delay(LIT_STILL_MS)
            strength.snapTo(0f)
        }
        over()
    }
    return if (place == null) 0f else strength.value
}
