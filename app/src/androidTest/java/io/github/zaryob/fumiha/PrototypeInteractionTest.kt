package io.github.zaryob.fumiha

import android.view.KeyEvent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PrototypeInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<PrototypeActivity>()

    @Test fun pdfMenuOpensInShortWindow() {
        showTour(25)
        compose.onNodeWithTag("prototype:reader").assertIsDisplayed()
        text("İçindekiler", "Contents").assertIsDisplayed()
        text("Görünüm", "Appearance").assertIsDisplayed()
        // The menu's bar lies over the page; opening it must not move or resize what is being read.
        button("Kitaplık", "Library").assertIsDisplayed()
        val shell = compose.onNodeWithTag("prototype:reader").fetchSemanticsNode().boundsInRoot
        val page = compose.onNodeWithTag("reader").fetchSemanticsNode().boundsInRoot
        assertTrue(page.top == shell.top)
    }

    @Test fun keyboardPageTurnsStayAtLibraryBounds() {
        showTour(1)
        val pageNumber = compose.onNode(hasText("1 / ", substring = true))
            .fetchSemanticsNode().config[SemanticsProperties.Text].first().text
        val pages = pageNumber.substringAfter(" / ").toInt()
        repeat(pages + 2) { pressKey(KeyEvent.KEYCODE_DPAD_RIGHT) }
        compose.onNode(hasText("$pages / $pages")).assertIsDisplayed()
        pressKey(KeyEvent.KEYCODE_DPAD_LEFT)
        compose.onNode(hasText("${(pages - 1).coerceAtLeast(1)} / $pages")).assertIsDisplayed()
    }

    @Test fun leftHandMirrorsLibraryToolbarAndKeepsPagerDirection() {
        showTour(1)
        // Settings moved from the side rail into the top bar's "More" sheet; the top bar mirrors.
        val search = button("Ara", "Search")
        val more = button("Diğer", "More")
        assertTrue(more.centerX() > search.centerX())

        openSettings()
        text("Dokunma ve tuşlar", "Touch and buttons").performClick()
        text("Sol el", "Left hand").performClick()
        back()

        compose.onNodeWithTag("prototype:library").assertIsDisplayed()
        assertTrue(more.centerX() < search.centerX())
        val previous = button("Önceki", "Previous")
        val next = button("Sonraki", "Next")
        assertTrue(previous.centerX() < next.centerX())
        previous.assertIsNotEnabled()
        next.performClick()
        compose.onNode(hasText("2 / ", substring = true)).assertIsDisplayed()
        previous.performClick()
        compose.onNode(hasText("1 / ", substring = true)).assertIsDisplayed()
    }

    @Test fun buttonLabelSettingShowsExistingIconActionText() {
        showTour(1)
        button("Diğer", "More").assertIsDisplayed()
        text("Diğer", "More").assertDoesNotExist()

        openSettings()
        text("Ekran ve yenileme", "Display and refresh").performClick()
        text("İkon + etiket", "Icon + label").performClick()
        back()

        text("Diğer", "More").assertIsDisplayed()
        button("Ara", "Search").performClick()
        compose.onNodeWithTag("prototype:search").assertIsDisplayed()
    }

    @Test fun switchingHandMirrorsTheTouchMap() {
        showTour(12)
        text("Düzenle", "Edit").performClick()
        assertTouchActions(first = "Önceki sayfa" to "Previous page", last = "Sonraki sayfa" to "Next page")
        back()

        text("Sol el", "Left hand").performClick()
        text("Düzenle", "Edit").performClick()
        assertTouchActions(first = "Sonraki sayfa" to "Next page", last = "Önceki sayfa" to "Previous page")
    }

    @Test fun backClosesReaderLayersOneAtATime() {
        showTour(35)
        text("Kontrast", "Contrast").assertIsDisplayed()
        back()
        text("Kontrast", "Contrast").assertDoesNotExist()
        text("Yenileme modu", "Refresh mode").assertIsDisplayed()
        back()
        text("Sayfaya git", "Go to page").assertIsDisplayed()
        back()
        // With the menu closed only the folded pen button is left on the page.
        text("Işık", "Light").assertDoesNotExist()
        button("Kalem araç çubuğu", "Stylus toolbar").assertIsDisplayed()
        back()
        compose.onNodeWithTag("prototype:library").assertIsDisplayed()
    }

    @Test fun studyNotesWorkspaceAndBooxFloatingPenBarOperateTogether() {
        showTour(1)
        text("Defterler", "Notebooks").performClick()
        compose.onNodeWithTag("prototype:notes").assertIsDisplayed()
        text("Kâğıt · Noktalı", "Paper · Dotted").performClick()
        text("Noktalı", "Dotted").assertIsDisplayed()
        text("Kareli", "Grid").performClick()

        back()
        compose.onNodeWithTag("prototype:library").assertIsDisplayed()

        showTour(32)
        compose.onNodeWithTag("reader-pen-clear").performClick()
        if (compose.onAllNodes(hasTestTag("reader-pen-clear-confirm")).fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithTag("reader-pen-clear-confirm").performClick()
        }
        // The bar stays open beside the quick button, which has taken over folding it.
        button("Kalem 1", "Pen 1").assertIsDisplayed().assertWidthIsEqualTo(56.dp)
    }

    @Test fun workspaceShowsNotesBeforeEntryManagementActions() {
        showTour(1)
        text("Defterler", "Notebooks").performClick()
        button("Düşünce veya özet yaz…", "Write a thought or synthesis…").performTextInput("Fumiha note")
        text("Notu kaydet", "Save note").performClick()
        compose.onNode(hasText("Fumiha note")).assertIsDisplayed()
        text("Düzenle", "Edit").assertDoesNotExist()
        button("Not işlemleri", "Note actions").performClick()
        text("Düzenle", "Edit").assertIsDisplayed()
    }

    @Test fun notebooksMoreMenuClosesBeforeLeavingNotebooks() {
        showTour(1)
        text("Defterler", "Notebooks").performClick()
        button("Diğer", "More").performClick()
        text("Ayarlar", "Settings").assertIsDisplayed()

        back()
        compose.onNodeWithTag("prototype:notes").assertIsDisplayed()
        text("Ayarlar", "Settings").assertDoesNotExist()

        openSettings()
        compose.onNodeWithTag("prototype:settings").assertIsDisplayed()
    }

    @Test fun liveNoteCardTakesKeyboardTextBesideTheStylusPad() {
        showTour(20)
        button("Not ekle", "Add note").assertIsDisplayed()
        button("Not ekle", "Add note").performClick()
        text("Canlı Çalışma Notu", "Live Study Note").performClick()
        compose.onNodeWithTag("reader-live-note").assertIsDisplayed()
        // The card no longer switches modes: the keyboard field and the stylus pad are shown together.
        button("Alıntı üzerine düşünceni ekle…", "Add reflection or synthesis to this quote…")
            .assertIsDisplayed().performTextInput("Fumiha live note")
        compose.onNode(hasText("Fumiha live note")).assertIsDisplayed()
        text("Çalışma Notuna Kaydet", "Save to Notebook").performClick()
        compose.onNodeWithTag("reader-live-note").assertDoesNotExist()
    }

    private fun openSettings() {
        button("Diğer", "More").performClick()
        text("Ayarlar", "Settings").performClick()
    }

    private fun showTour(number: Int) {
        compose.runOnIdle { compose.activity.selectTour(number) }
    }

    private fun assertTouchActions(first: Pair<String, String>, last: Pair<String, String>) {
        compose.onNodeWithTag("zone-map-0").assert(hasContentDescription(first.first, substring = true) or hasContentDescription(first.second, substring = true))
        compose.onNodeWithTag("zone-map-2").assert(hasContentDescription(last.first, substring = true) or hasContentDescription(last.second, substring = true))
    }

    private fun back() {
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
    }

    private fun pressKey(code: Int) {
        compose.runOnIdle { compose.activity.onKeyDown(code, KeyEvent(KeyEvent.ACTION_DOWN, code)) }
    }

    private fun text(turkish: String, english: String): SemanticsNodeInteraction =
        compose.onNode(hasText(turkish) or hasText(english))

    private fun button(turkish: String, english: String): SemanticsNodeInteraction =
        compose.onNode(hasContentDescription(turkish) or hasContentDescription(english))

    private fun SemanticsNodeInteraction.centerX(): Float = fetchSemanticsNode().boundsInRoot.center.x
}
