package io.github.zaryob.fumiha.sample.notebook

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotebookSampleTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun aDragWritesOneStroke() {
        compose.onNodeWithTag("notebook-page").performTouchInput {
            swipe(
                start = center - Offset(120f, 0f),
                end = center + Offset(120f, 0f),
                durationMillis = 300,
            )
        }
        compose.onNodeWithTag("stroke-count").assertTextEquals("Strokes: 1")
    }
}
