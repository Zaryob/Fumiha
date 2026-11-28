package io.github.zaryob.fumiha

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class PrototypeTourTest(private val number: Int, private val screen: String, private val evidence: String) {
    @get:Rule val compose = createAndroidComposeRule<PrototypeActivity>()

    @Test fun rendersTourState() {
        compose.runOnIdle { compose.activity.selectTour(number) }
        compose.onNodeWithTag("prototype:$screen").assertIsDisplayed()
        val english = englishEvidence[number - 1]
        fun matches(label: String) = hasText(label, substring = true, ignoreCase = true) or
            hasContentDescription(label, substring = true, ignoreCase = true)
        val content = matches(evidence) or matches(english)
        val visible = compose.onAllNodes(content, useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue("Tour $number has no semantics containing $evidence", visible.any {
            it.boundsInRoot.width > 0 && it.boundsInRoot.height > 0
        })
    }

    companion object {
        private val englishEvidence = listOf(
            "Suç ve Ceza", "MB", "Folders", "Roman", "Tez okumaları", "Ascending", "Reading", "Rename",
            "Select all", "Highlights", "Daily reading time", "Hand preference", "Scanning", "Collapse",
            "Go to page", "Liman", "Font size", "Alignment", "Refresh mode", "Wavy line", "Next dictionary",
            "Go to footnotes", "Slow down", "Cell 5", "Zoom in", "Clear view", "Edit regions", "Bookmark",
            "Page 11", "Could not open this file", "Pen 1", "Clear page", "Handwriting", "Close split",
            "Contrast", "Quick toolbar", "Suç ve Ceza", "Pink",
        )

        @JvmStatic
        @Parameterized.Parameters(name = "tour {0} {2}")
        fun cases(): List<Array<Any>> = listOf(
            "library" to "Suç ve Ceza",
            "library" to "MB",
            "library" to "Klasörler",
            "library" to "Roman",
            "library" to "Tez okumaları",
            "library" to "Artan",
            "library" to "Okunuyor",
            "library" to "Yeniden adlandır",
            "library" to "Tümünü seç",
            "search" to "Vurgu",
            "stats" to "Günlük okuma süresi",
            "settings" to "El tercihi",
            "library" to "Taranıyor",
            "reader" to "Daralt",
            "reader" to "Sayfaya git",
            "reader" to "Liman",
            "reader" to "Yazı boyutu",
            "reader" to "Hizalama",
            "reader" to "Yenileme modu",
            "reader" to "Dalgalı çizgi",
            "reader" to "Sonraki sözlük",
            "reader" to "Dipnotlar bölümüne git",
            "reader" to "Yavaşlat",
            "zones" to "Hücre 5",
            "reader" to "Yakınlaştır",
            "reader" to "Net görünüm",
            "reader" to "Bölgeleri düzenle",
            "reader" to "Yer imi",
            "reader" to "Sayfa 11",
            "reader" to "Bu dosya açılamadı",
            "reader" to "Kalem 1",
            "reader" to "Sayfayı temizle",
            "reader" to "El yazısı",
            "reader" to "Bölmeyi kapat",
            "reader" to "Kontrast",
            "qbset" to "Hızlı çubuk",
            "library" to "Suç ve Ceza",
            "reader" to "Pembe",
        ).mapIndexed { index, (screen, text) -> arrayOf(index + 1, screen, text) }
    }
}

class PrototypeStylusTest {
    @get:Rule val compose = createAndroidComposeRule<PrototypeActivity>()

    @Test fun stylusStrokeCanBeUndone() {
        compose.runOnIdle { compose.activity.selectTour(32) }
        compose.onNodeWithTag("reader-pen-clear").performClick()
        if (compose.onAllNodes(hasTestTag("reader-pen-clear-confirm")).fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithTag("reader-pen-clear-confirm").performClick()
        }
        compose.onNode(
            hasContentDescription("Kalem 1") or hasContentDescription("Pen 1"),
        ).performClick()
        val undo = compose.onNode(
            hasText("Geri al") or hasText("Undo") or
                hasContentDescription("Geri al") or hasContentDescription("Undo"),
        )
        undo.assertIsNotEnabled()
        compose.runOnIdle {
            val activity = compose.activity
            val view = activity.window.decorView
            val props = MotionEvent.PointerProperties().apply {
                id = 0
                toolType = MotionEvent.TOOL_TYPE_STYLUS
            }
            val coords = MotionEvent.PointerCoords().apply {
                y = view.height * .28f
                pressure = 1f
                size = 1f
            }
            val start = SystemClock.uptimeMillis()
            val actions = listOf(
                MotionEvent.ACTION_DOWN,
                MotionEvent.ACTION_MOVE,
                MotionEvent.ACTION_UP,
            )
            actions.forEachIndexed { index, action ->
                coords.x = view.width * (.2f + .08f * index)
                val event = MotionEvent.obtain(
                    start, start + index * 10, action, 1, arrayOf(props), arrayOf(coords),
                    0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_STYLUS, 0,
                )
                try {
                    activity.dispatchTouchEvent(event)
                } finally {
                    event.recycle()
                }
            }
        }
        undo.assertIsEnabled().performClick()
        undo.assertIsNotEnabled()
    }
}
