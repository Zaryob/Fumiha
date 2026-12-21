package io.github.zaryob.fumiha.core.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class WindowLayoutComposeTest {
    /**
     * A layout that reads [LocalWindowLayout] switches on the same width as the old
     * `maxWidth >= 560.dp` check did: 559 dp is one, 560 dp is two.
     */
    @Test
    fun layoutSwitchesAtTheSameWidthAsBefore() = runComposeUiTest {
        var window by mutableStateOf(WindowLayout(widthDp = 559, heightDp = 800))
        setContent {
            CompositionLocalProvider(LocalWindowLayout provides window) {
                Text(
                    if (LocalWindowLayout.current.showsSideBySide) "two" else "one",
                    Modifier.testTag("layout"),
                )
            }
        }
        onNodeWithTag("layout").assertTextEquals("one")

        window = WindowLayout(widthDp = 560, heightDp = 800)
        onNodeWithTag("layout").assertTextEquals("two")
    }

    @Test
    fun phoneLayoutSwitchesAtFourHundredEighty() = runComposeUiTest {
        var window by mutableStateOf(WindowLayout(widthDp = 480, heightDp = 800))
        setContent {
            CompositionLocalProvider(LocalWindowLayout provides window) {
                Text(
                    if (LocalWindowLayout.current.isPhoneWidth) "phone" else "full",
                    Modifier.testTag("layout"),
                )
            }
        }
        onNodeWithTag("layout").assertTextEquals("full")

        window = WindowLayout(widthDp = 479, heightDp = 800)
        onNodeWithTag("layout").assertTextEquals("phone")
    }
}
