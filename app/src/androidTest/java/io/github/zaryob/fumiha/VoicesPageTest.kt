package io.github.zaryob.fumiha

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipeDown
import io.github.zaryob.fumiha.prototype.data.FakePrototypeRepository
import io.github.zaryob.fumiha.prototype.ui.PrototypeTheme
import java.util.Locale
import org.junit.Rule
import org.junit.Test

class VoicesPageTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    /** Scrolls through every language while the natural voice arrives, with [voices] on the device. */
    private fun browse(voices: List<OfflineVoice>) {
        var state by mutableStateOf(FakePrototypeRepository(compose.activity).initial().update(
            "r.tool.mode" to "voices", "r.tool.voices" to voices, "r.tool.voice" to DEVICE_VOICE, "r.voice.languages" to listOf("tr"),
            "r.voice.supported" to true, "r.voice.fetching" to true, "r.voice.megabytes" to 401, "r.voice.arrived" to 0,
        ))
        compose.setContent { PrototypeTheme(labels = false, leftHand = false, dispatch = {}) { VoicesPage(state) {} } }
        val more = hasText(compose.activity.getString(R.string.tools_voice_other_languages, voices.count { it.locale.language != "tr" }), substring = true)
        val list = compose.onNode(hasScrollAction())
        list.performScrollToNode(more)
        compose.onNode(more).performClick()
        repeat(24) { step ->
            compose.runOnIdle { state = state.update("r.voice.arrived" to step * 16, "r.voice.fetching" to (step < 20), "r.voice.installed" to (step >= 20)) }
            list.performTouchInput { if (step % 4 == 3) swipeDown() else swipeUp() }
        }
        compose.waitForIdle()
    }

    private val languages = listOf("tr-TR", "en-US", "en-GB", "de-DE", "fr-FR", "es-ES", "it-IT", "ja-JP", "ko-KR", "pt-BR", "ru-RU", "pl-PL", "nl-NL", "sv-SE")

    @Test fun everyLanguageCanBeBrowsedWhileTheNaturalVoiceArrives() =
        browse(languages.flatMap { tag -> List(6) { OfflineVoice("$tag-$it", Locale.forLanguageTag(tag)) } })

    @Test fun anEngineThatNamesTwoVoicesAlikeDoesNotCloseTheApp() =
        browse(languages.flatMap { tag -> List(4) { OfflineVoice("SMTf00", Locale.forLanguageTag(tag)) } })
}
