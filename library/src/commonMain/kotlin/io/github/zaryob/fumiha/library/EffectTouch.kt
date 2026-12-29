package io.github.zaryob.fumiha.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.zaryob.fumiha.core.ui.PlayingEffects
import io.github.zaryob.fumiha.core.ui.seesPress

/** The library's effects that are playing now and end at a touch: covers opening and closing, a band taking its colour, a shelf in motion, the birds. */
internal object LibraryEffects {
    var playing by mutableIntStateOf(0)
        private set

    /** Runs [play] until it is done or the screen is touched; true where a touch cut it short. See [PlayingEffects.orTouch]. */
    suspend fun orTouch(play: suspend () -> Unit): Boolean {
        playing++
        try {
            return PlayingEffects.orTouch(play)
        } finally {
            playing--
        }
    }
}

/**
 * Sees the touches that end the library's effects, over the whole screen and only while one of them
 * plays. It takes none of them: what is under it answers as always.
 */
@Composable
internal fun LibraryEffectTouch() {
    if (LibraryEffects.playing > 0) Box(Modifier.fillMaxSize().seesPress(PlayingEffects::touched))
}
