package io.github.zaryob.fumiha.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.WindowLayout
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ReaderSideBarComposeTest {
    /**
     * A wide, low window puts one bar down its right edge; the page keeps the rest of the width
     * and all the height but the thin status line under it.
     */
    @Test
    fun aWideLowWindowPutsTheBarOnTheRightAndThePageBesideIt() = runComposeUiTest {
        val window = WindowLayout(widthDp = 850, heightDp = 390)
        setContent {
            CompositionLocalProvider(LocalWindowLayout provides window) {
                Box(Modifier.size(850.dp, 390.dp)) {
                    ReaderSideBarFrame(
                        sideBar = window.usesSideBar,
                        bar = { Box(Modifier.testTag("bar")) },
                        statusLine = { Box(Modifier.testTag("status")) },
                        page = { frame -> Box(frame.fillMaxSize().testTag("page")) },
                    )
                }
            }
        }

        val bar = onNodeWithTag("reader-side-bar").getBoundsInRoot()
        val page = onNodeWithTag("page").getBoundsInRoot()
        val status = onNodeWithTag("reader-side-status").getBoundsInRoot()

        assertEquals(850f, bar.right.value, 0.5f)
        assertEquals(SideBarWidth.value, (bar.right - bar.left).value, 0.5f)
        assertEquals(0f, page.left.value, 0.5f)
        assertEquals(850f - SideBarWidth.value, page.right.value, 0.5f)
        // The page is the window's height less the status line, and no more.
        assertEquals(390f - SideStatusHeight.value, (page.bottom - page.top).value, 0.5f)
        assertEquals(SideStatusHeight.value, (status.bottom - status.top).value, 0.5f)
        assertEquals(850f - SideBarWidth.value, status.right.value, 0.5f)
    }

    /** An upright window is left exactly as it was: no side bar, no reserved strip. */
    @Test
    fun anUprightWindowKeepsItsUsualBars() = runComposeUiTest {
        val window = WindowLayout(widthDp = 390, heightDp = 700)
        setContent {
            CompositionLocalProvider(LocalWindowLayout provides window) {
                Box(Modifier.size(390.dp, 700.dp)) {
                    ReaderSideBarFrame(
                        sideBar = window.usesSideBar,
                        bar = { Box(Modifier.testTag("bar")) },
                        statusLine = { Box(Modifier.testTag("status")) },
                        page = { frame -> Box(frame.fillMaxSize().testTag("page")) },
                    )
                }
            }
        }

        onNodeWithTag("reader-side-bar").assertDoesNotExist()
        onNodeWithTag("reader-side-status").assertDoesNotExist()
        val page = onNodeWithTag("page").getBoundsInRoot()
        assertEquals(390f, (page.right - page.left).value, 0.5f)
        assertEquals(700f, (page.bottom - page.top).value, 0.5f)
    }

    /** A right-to-left book keeps the system-like bar on the physical right edge. */
    @Test
    fun aRightToLeftBookKeepsTheBarOnTheRight() = runComposeUiTest {
        val window = WindowLayout(widthDp = 850, heightDp = 390)
        setContent {
            CompositionLocalProvider(
                LocalWindowLayout provides window,
                LocalLayoutDirection provides LayoutDirection.Rtl,
            ) {
                Box(Modifier.size(850.dp, 390.dp)) {
                    ReaderSideBarFrame(
                        sideBar = window.usesSideBar,
                        bar = { Box(Modifier.testTag("bar")) },
                        statusLine = { Box(Modifier.testTag("status")) },
                        page = { frame -> Box(frame.fillMaxSize().testTag("page")) },
                    )
                }
            }
        }

        val bar = onNodeWithTag("reader-side-bar").getBoundsInRoot()
        val page = onNodeWithTag("page").getBoundsInRoot()
        assertEquals(850f, bar.right.value, 0.5f)
        assertEquals(850f - SideBarWidth.value, bar.left.value, 0.5f)
        assertEquals(850f - SideBarWidth.value, page.right.value, 0.5f)
        assertEquals(0f, page.left.value, 0.5f)
    }
}
