package io.github.zaryob.fumiha

import io.github.zaryob.fumiha.state.UiState
import io.github.zaryob.fumiha.state.epubInkLayout
import io.github.zaryob.fumiha.state.initialCatalogState
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The preference string and the ink key must be byte for byte the ones the reader saved ink under
 * before the column setting was touched by the two-page work: auto, one and two columns, upright
 * and lying across, on a phone, a tablet, a BOOX-sized screen and with the notebook beside the
 * page. A reader who changes nothing must keep every drawing where it was.
 *
 * Every literal below was printed by HEAD's `shouldUseTwoColumns`, `epubPreferences` and
 * `epubInkLayout` for the state and view size on its line, then pasted here unchanged.
 */
class EpubLayoutCompatibilityTest {
    private val onePage = "EpubPreferences(backgroundColor=null, columnCount=ONE, " +
        "fontFamily=FontFamily(name=serif), fontSize=1.0, fontWeight=null, hyphens=true, " +
        "imageFilter=null, language=null, letterSpacing=null, ligatures=null, lineHeight=1.55, " +
        "pageMargins=1.0, paragraphIndent=null, paragraphSpacing=null, publisherStyles=false, " +
        "readingProgression=null, scroll=false, spread=null, textAlign=START, textColor=null, " +
        "textNormalization=null, theme=null, typeScale=null, verticalText=false, wordSpacing=null)"

    private val twoPages = "EpubPreferences(backgroundColor=null, columnCount=TWO, " +
        "fontFamily=FontFamily(name=serif), fontSize=1.0, fontWeight=null, hyphens=true, " +
        "imageFilter=null, language=null, letterSpacing=null, ligatures=null, lineHeight=1.55, " +
        "pageMargins=1.0, paragraphIndent=null, paragraphSpacing=null, publisherStyles=false, " +
        "readingProgression=null, scroll=false, spread=null, textAlign=START, textColor=null, " +
        "textNormalization=null, theme=null, typeScale=null, verticalText=false, wordSpacing=null)"

    /** The same, with the narrower margins a phone starts with. */
    private val onePagePhone = "EpubPreferences(backgroundColor=null, columnCount=ONE, " +
        "fontFamily=FontFamily(name=serif), fontSize=1.0, fontWeight=null, hyphens=true, " +
        "imageFilter=null, language=null, letterSpacing=null, ligatures=null, lineHeight=1.55, " +
        "pageMargins=0.42857142857142855, paragraphIndent=null, paragraphSpacing=null, " +
        "publisherStyles=false, readingProgression=null, scroll=false, spread=null, textAlign=START, " +
        "textColor=null, textNormalization=null, theme=null, typeScale=null, verticalText=false, " +
        "wordSpacing=null)"

    private val twoPagesPhone = "EpubPreferences(backgroundColor=null, columnCount=TWO, " +
        "fontFamily=FontFamily(name=serif), fontSize=1.0, fontWeight=null, hyphens=true, " +
        "imageFilter=null, language=null, letterSpacing=null, ligatures=null, lineHeight=1.55, " +
        "pageMargins=0.42857142857142855, paragraphIndent=null, paragraphSpacing=null, " +
        "publisherStyles=false, readingProgression=null, scroll=false, spread=null, textAlign=START, " +
        "textColor=null, textNormalization=null, theme=null, typeScale=null, verticalText=false, " +
        "wordSpacing=null)"

    private data class Case(
        val device: String,
        val setting: String,
        val columns: Int,
        val key: Int,
        val widthPx: Int,
        val heightPx: Int,
        val density: Float,
        val smallestWidthDp: Int,
        val phone: Boolean,
    )

    private val cases = listOf(
        Case("phone portrait", "auto", 1, 124, 1080, 2400, 3f, 360, true),
        Case("phone portrait", "1", 1, 124, 1080, 2400, 3f, 360, true),
        Case("phone portrait", "2", 2, 28, 1080, 2400, 3f, 360, true),
        Case("phone landscape", "auto", 1, 159, 2400, 1080, 3f, 360, true),
        Case("phone landscape", "1", 1, 159, 2400, 1080, 3f, 360, true),
        Case("phone landscape", "2", 2, 40, 2400, 1080, 3f, 360, true),
        Case("tablet portrait", "auto", 1, 123, 1600, 2560, 2f, 800, false),
        Case("tablet portrait", "1", 1, 123, 1600, 2560, 2f, 800, false),
        Case("tablet portrait", "2", 2, 53, 1600, 2560, 2f, 800, false),
        Case("tablet landscape", "auto", 2, 134, 2560, 1600, 2f, 800, false),
        Case("tablet landscape", "1", 1, 5, 2560, 1600, 2f, 800, false),
        Case("tablet landscape", "2", 2, 134, 2560, 1600, 2f, 800, false),
        Case("boox portrait", "auto", 1, 72, 1404, 1872, 2f, 702, false),
        Case("boox portrait", "1", 1, 72, 1404, 1872, 2f, 702, false),
        Case("boox portrait", "2", 2, 2, 1404, 1872, 2f, 702, false),
        Case("boox landscape", "auto", 2, 144, 1872, 1404, 2f, 702, false),
        Case("boox landscape", "1", 1, 191, 1872, 1404, 2f, 702, false),
        Case("boox landscape", "2", 2, 144, 1872, 1404, 2f, 702, false),
        Case("tablet landscape notebook", "auto", 2, 20, 1800, 1600, 2f, 800, false),
        Case("tablet landscape notebook", "1", 1, 67, 1800, 1600, 2f, 800, false),
        Case("tablet landscape notebook", "2", 2, 20, 1800, 1600, 2f, 800, false),
        Case("phone landscape notebook", "auto", 1, 106, 1320, 1080, 3f, 360, true),
        Case("phone landscape notebook", "1", 1, 106, 1320, 1080, 3f, 360, true),
        Case("phone landscape notebook", "2", 2, 10, 1320, 1080, 3f, 360, true),
    )

    /** The app's own defaults, as a reader who changes nothing has them saved. */
    private fun state(setting: String, phone: Boolean): UiState {
        var state = initialCatalogState()
        for ((key, value) in epubAppearanceDefaults(phone)) state = state.update(key to value)
        return state.update("r.a.cols" to setting)
    }

    @Test fun thePreferenceStringAndInkKeyMatchTheOnesSavedBeforeTheTwoPageWork() {
        for (case in cases) {
            val landscape = shouldUseTwoColumns(
                widthPx = case.widthPx,
                heightPx = case.heightPx,
                density = case.density,
                smallestScreenWidthDp = case.smallestWidthDp,
            )
            val preferences = epubPreferences(state(case.setting, case.phone), landscape = landscape)
            assertEquals(
                "${case.device} ${case.setting}",
                when {
                    case.columns == 2 && case.phone -> twoPagesPhone
                    case.columns == 2 -> twoPages
                    case.phone -> onePagePhone
                    else -> onePage
                },
                preferences.toString(),
            )
            assertEquals(
                "${case.device} ${case.setting}",
                case.key,
                epubInkLayout("$preferences|${case.widthPx}x${case.heightPx}"),
            )
        }
    }
}
