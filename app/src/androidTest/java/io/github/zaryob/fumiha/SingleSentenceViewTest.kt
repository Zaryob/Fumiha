package io.github.zaryob.fumiha

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zaryob.fumiha.prototype.data.initialCatalogState
import io.github.zaryob.fumiha.prototype.reader.SingleSentenceView
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The single-sentence view in vertical Japanese and in a horizontal line, drawn and kept as pictures to look at. */
@RunWith(AndroidJUnit4::class)
class SingleSentenceViewTest {
    @get:Rule val compose = createComposeRule()

    private fun draw(name: String, vararg fields: Pair<String, Any?>) {
        val state = initialCatalogState().update("r.tts" to true, "r.ttsSingle" to true, *fields)
        compose.setContent { Box(Modifier.fillMaxSize()) { SingleSentenceView(state, Modifier.fillMaxSize()) } }
        val picture = compose.onNodeWithTag("single-sentence").captureToImage().asAndroidBitmap()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getExternalFilesDir(null)!!.resolve("$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun verticalJapanese() = draw(
        "single-vertical",
        "r.ttsVertical" to true,
        "r.ttsPrev" to "雨は夜のうちにやんだ。",
        "r.ttsFull" to "春の朝、窓の外で小さな鳥が「おはよう」と鳴いたので、私は本を閉じて、しばらくその声を聞いていた……。",
    )

    @Test fun horizontalJapanese() = draw(
        "single-horizontal",
        "r.ttsPrev" to "雨は夜のうちにやんだ。",
        "r.ttsFull" to "春の朝、窓の外で小さな鳥が「おはよう」と鳴いた。",
    )
}
