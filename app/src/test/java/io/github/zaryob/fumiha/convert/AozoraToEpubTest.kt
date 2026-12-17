package io.github.zaryob.fumiha.convert

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipFile

class AozoraToEpubTest {
    @get:Rule val temp = TemporaryFolder()

    private val sample = """
        草枕
        夏目漱石

        -------------------------------------------------------
        【テキスト中に現れる記号について】

        《》：ルビ
        （例）山路《やまみち》
        -------------------------------------------------------

        ［＃５字下げ］一［＃「一」は中見出し］

        　山路《やまみち》を登りながら、こう考えた。
        　智《ち》に働けば｜角が立つ《かどがたつ》。とかくに人の世は住みにくい。
        　これは大事［＃「大事」に傍点］なことだ。青空文庫［＃「青空」に「あおぞら」の注記］。
        　※［＃「てへん＋劣」、U+6369、12-3］じる。昭和20［＃「20」は縦中横］年。
        ［＃ここから２字下げ］
        引用の一行目。
        ［＃ここで字下げ終わり］
        ［＃地付き］（明治三十九年）
        ［＃改ページ］

        ［＃５字下げ］二［＃「二」は中見出し］

        　次の章である。［＃傍点］ここは強い［＃傍点終わり］。A < B & C。



        底本：「夏目漱石全集3」ちくま文庫、筑摩書房
        入力：柴田卓治
    """.trimIndent()

    @Test
    fun readsTheNamesAndLeavesTheListOfMarksOut() {
        val book = AozoraToEpub.read(sample)
        assertEquals("草枕", book.title)
        assertEquals("夏目漱石", book.author)
        assertEquals("草枕" to "夏目漱石", AozoraToEpub.names(sample))
        assertTrue(book.pages.first().startsWith("<h1>草枕</h1>"))
        assertFalse(book.pages.any { "記号について" in it || "（例）" in it })
    }

    @Test
    fun turnsTheMarksIntoFuriganaAndEmphasis() {
        val page = AozoraToEpub.read(sample).pages.first()
        assertTrue(page, "<p>　<ruby>山路<rt>やまみち</rt></ruby>を登りながら、こう考えた。</p>" in page)
        assertTrue(page, "<ruby>智<rt>ち</rt></ruby>に働けば<ruby>角が立つ<rt>かどがたつ</rt></ruby>。" in page)
        assertTrue(page, "これは<em class=\"dot\">大事</em>なことだ。<ruby>青空<rt>あおぞら</rt></ruby>文庫。" in page)
        assertTrue(page, "　捩じる。昭和<span class=\"tcy\">20</span>年。" in page)
        assertTrue(page, "<div style=\"margin-inline-start:2em\"><p>引用の一行目。</p></div>" in page)
        assertTrue(page, "<div class=\"foot\"" in page && "（明治三十九年）</div>" in page)
        assertFalse(page, "［＃" in page || "《" in page || "｜" in page)
    }

    @Test
    fun cutsPagesAtTheBreaksAndListsTheHeadings() {
        val book = AozoraToEpub.read(sample)
        assertEquals(3, book.pages.size)
        assertEquals(listOf("一" to "text/p0001.xhtml#h1", "二" to "text/p0002.xhtml#h2"), book.nav.map { it.title to it.href })
        assertTrue(book.pages[0], "<h3 id=\"h1\">一</h3>" in book.pages[0])
        assertTrue(book.pages[1], "<em class=\"dot\">ここは強い</em>。A &lt; B &amp; C。" in book.pages[1])
        assertTrue(book.pages[2], book.pages[2].startsWith("<div class=\"colophon\"><p>底本："))
    }

    @Test
    fun takesNoNamesFromTextThatIsNotInTheAozoraForm() {
        val text = "吾輩は猫である。\n名前はまだ無い。\n\nどこで生れたかとんと見当がつかぬ。"
        val book = AozoraToEpub.read(text)
        assertEquals("" to "", AozoraToEpub.names(text))
        assertEquals(1, book.pages.size)
        assertTrue(book.pages[0], book.pages[0].startsWith("<p>吾輩は猫である。</p><p>名前はまだ無い。</p>"))
    }

    @Test
    fun makesABookOfVerticalLines() {
        val out = File(temp.root, "kusamakura.epub")
        AozoraToEpub.convert(sample, out)
        val report = validateEpub(out)
        assertEquals(3, report.documents)
        assertEquals(emptyList<String>(), report.brokenLinks)
        assertTrue(report.text.contains("とかくに人の世は住みにくい"))
        ZipFile(out).use { zip ->
            val css = zip.getInputStream(zip.getEntry("OEBPS/styles/aozora.css")).reader().readText()
            assertTrue(css, Regex("html\\s*\\{[^}]*writing-mode:\\s*vertical-rl").containsMatchIn(css))
            val opf = zip.getInputStream(zip.getEntry("OEBPS/content.opf")).reader().readText()
            assertTrue(opf, "<dc:language>ja</dc:language>" in opf && "草枕" in opf && "夏目漱石" in opf)
        }
    }
}
