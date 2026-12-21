package io.github.zaryob.fumiha

import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.zaryob.fumiha.core.ui.FoldLine
import io.github.zaryob.fumiha.core.ui.FoldOrientation
import io.github.zaryob.fumiha.core.ui.LocalWindowLayout
import io.github.zaryob.fumiha.core.ui.ProvideWindowLayout
import io.github.zaryob.fumiha.core.ui.WindowPosture
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The fold a root feeds into `ProvideWindowLayout` reaches the layouts that read it. */
@RunWith(AndroidJUnit4::class)
class WindowFoldComposeTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun aTabletopPostureReachesTheLayout() {
        compose.setContent {
            ProvideWindowLayout(
                fold = FoldLine(400.dp, FoldOrientation.Horizontal, separatesWindow = true),
                posture = WindowPosture.Tabletop,
            ) {
                Text(
                    if (LocalWindowLayout.current.posture == WindowPosture.Tabletop) "split" else "single",
                    Modifier.testTag("layout"),
                )
            }
        }
        compose.onNodeWithTag("layout").assertTextEquals("split")
    }

    @Test
    fun theHingeBoundsReachTheLayout() {
        compose.setContent {
            ProvideWindowLayout(
                fold = FoldLine(
                    position = 400.dp,
                    orientation = FoldOrientation.Vertical,
                    separatesWindow = true,
                    start = 396.dp,
                    end = 404.dp,
                    occludes = true,
                ),
                posture = WindowPosture.Book,
            ) {
                val fold = LocalWindowLayout.current.fold
                Text(
                    "${fold?.position?.value?.toInt()}:${fold?.thickness?.value?.toInt()}:${fold?.occludes}",
                    Modifier.testTag("fold"),
                )
            }
        }
        compose.onNodeWithTag("fold").assertTextEquals("400:8:true")
    }

    @Test
    fun aWindowWithoutAFoldStaysFlat() {
        compose.setContent {
            ProvideWindowLayout {
                val window = LocalWindowLayout.current
                Text(
                    if (window.fold == null && window.posture == WindowPosture.Flat) "flat" else "folded",
                    Modifier.testTag("fold"),
                )
            }
        }
        compose.onNodeWithTag("fold").assertTextEquals("flat")
    }
}
