package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.PrototypeTheme
import io.github.zaryob.fumiha.core.ui.WindowLayout
import io.github.zaryob.fumiha.core.ui.useLook
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The card stays inside a phone, a tablet and a window whose system font is twice the usual size. It
 * is laid out under the reading surface, never over it, except on an upright phone, where it rises over the page.
 */
@OptIn(ExperimentalTestApi::class)
class TourScreenComposeTest {
    private fun ComposeUiTest.assertInside(width: Float, height: Float) {
        val card = onNodeWithTag("tour-card").getBoundsInRoot()
        assertTrue(card.left.value >= -0.5f, "card starts left of the window: $card")
        assertTrue(card.top.value >= -0.5f, "card starts above the window: $card")
        assertTrue(card.right.value <= width + 0.5f, "card runs past the right edge: $card")
        assertTrue(card.bottom.value <= height + 0.5f, "card runs past the bottom: $card")
    }

    private fun ComposeUiTest.assertClearOfThePage() {
        val surface = onNodeWithTag("tour-surface").getBoundsInRoot()
        val card = onNodeWithTag("tour-card").getBoundsInRoot()
        assertTrue(
            card.top.value >= surface.bottom.value - 0.5f,
            "card covers the page: card=$card page=$surface",
        )
    }

    private fun ComposeUiTest.walkAllSteps(width: Float, height: Float) {
        repeat(6) {
            assertClearOfThePage()
            assertInside(width, height)
            onNodeWithTag("tour-next").performClick()
            waitForIdle()
        }
        // The last card speaks of no page: it only has to stay in the window.
        assertInside(width, height)
        onNodeWithTag("tour-add").assertExists()
    }

    /** An upright phone's tour is shorter, and its card rises over the page. */
    private fun ComposeUiTest.walkThePhonesSteps(width: Float, height: Float) {
        repeat(3) {
            assertInside(width, height)
            onNodeWithTag("tour-next").performClick()
            waitForIdle()
        }
        assertInside(width, height)
        onNodeWithTag("tour-add").assertExists()
    }

    private fun upright(run: () -> Unit) {
        useLook(eInk = false)
        try { run() } finally { useLook(eInk = true) }
    }

    private fun ComposeUiTest.screen(width: Dp, height: Dp, fontScale: Float) {
        setContent {
            CompositionLocalProvider(
                LocalWindowLayout provides WindowLayout(widthDp = width.value.toInt(), heightDp = height.value.toInt()),
                LocalDensity provides Density(1f, fontScale),
            ) {
                PrototypeTheme(false, false, {}) {
                    Box(Modifier.size(width, height).testTag("tour-window")) {
                        // The host's reader is not here; a plain page of the same words stands in.
                        DemoTourScreen(onClose = { _, _ -> }, page = { page, pageModifier ->
                            Text(page.paragraphs.joinToString("\n\n"), pageModifier)
                        })
                    }
                }
            }
        }
    }

    @Test
    fun anUprightEInkPhoneKeepsThePhonesCardInside() = runComposeUiTest {
        screen(360.dp, 640.dp, 1f)
        walkThePhonesSteps(360f, 640f)
    }

    @Test
    fun aTabletKeepsTheCardInsideAndUnderThePage() = runComposeUiTest {
        screen(820.dp, 1180.dp, 1f)
        walkAllSteps(820f, 1180f)
    }

    @Test
    fun aPhoneOnItsSideKeepsTheCardInsideAndUnderThePage() = runComposeUiTest {
        screen(640.dp, 360.dp, 1f)
        walkAllSteps(640f, 360f)
    }

    @Test
    fun anUprightEInkPhoneWithALargeSystemFontKeepsThePhonesCardInside() = runComposeUiTest {
        screen(360.dp, 640.dp, 2f)
        walkThePhonesSteps(360f, 640f)
    }

    @Test
    fun aTabletWithALargeSystemFontKeepsTheCardInsideAndUnderThePage() = runComposeUiTest {
        screen(820.dp, 1180.dp, 2f)
        walkAllSteps(820f, 1180f)
    }

    @Test
    fun anUprightPhoneKeepsItsOwnCardInside() = upright {
        runComposeUiTest {
            screen(360.dp, 640.dp, 1f)
            walkThePhonesSteps(360f, 640f)
        }
    }

    @Test
    fun anUprightPhoneWithALargeSystemFontKeepsItsOwnCardInside() = upright {
        runComposeUiTest {
            screen(360.dp, 640.dp, 2f)
            walkThePhonesSteps(360f, 640f)
        }
    }
}
